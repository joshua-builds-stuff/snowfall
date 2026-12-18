package main

import (
	"bytes"
	"errors"
	"io"
	"os"
	"path/filepath"
	"strings"
	"time"
	"unsafe"

	"golang.org/x/sys/windows"
	updates "snowfall/update"
)

// Bind to the actual parent, never to a path or process ID from the command line.
func locate(current, edition string) (string, func() error, func(), error) {
	var elevated, n uint32
	err := windows.GetTokenInformation(windows.GetCurrentProcessToken(), windows.TokenElevation,
		(*byte)(unsafe.Pointer(&elevated)), 4, &n)
	if err != nil || n != 4 || elevated != 0 || edition != "windows" {
		return "", nil, nil, errors.New("requires a non-elevated Windows desktop session")
	}
	parent, err := windows.OpenProcess(windows.PROCESS_QUERY_LIMITED_INFORMATION|windows.SYNCHRONIZE, false, uint32(os.Getppid()))
	if err != nil {
		return "", nil, nil, err
	}
	target, err := parentImage(parent, current)
	if err != nil {
		windows.CloseHandle(parent)
		return "", nil, nil, err
	}
	wait := func() error { return waitForExit(parent, time.Now().Add(23*time.Hour), disabled) }
	return target, wait, func() { windows.CloseHandle(parent) }, nil
}

func parentImage(parent windows.Handle, current string) (string, error) {
	// A PID can be recycled before OpenProcess. Check the creation times and
	// keep the process handle open from here through the final wait.
	var p, child, exit, kernel, user windows.Filetime
	if err := windows.GetProcessTimes(parent, &p, &exit, &kernel, &user); err != nil {
		return "", err
	}
	if err := windows.GetProcessTimes(windows.CurrentProcess(), &child, &exit, &kernel, &user); err != nil {
		return "", err
	}
	if p.Nanoseconds() > child.Nanoseconds() {
		return "", errors.New("parent process was replaced")
	}
	buf := make([]uint16, 32768)
	n := uint32(len(buf))
	if err := windows.QueryFullProcessImageName(parent, 0, &buf[0], &n); err != nil {
		return "", err
	}
	target := windows.UTF16ToString(buf[:n])
	if !strings.EqualFold(filepath.Base(target), "Snowfall.exe") {
		return "", errors.New("unexpected parent process")
	}
	helper, err := os.Executable()
	if err != nil {
		return "", err
	}
	for _, path := range []string{target, helper} {
		if err := safePath(path); err != nil {
			return "", err
		}
		if file, err := os.Stat(path); err != nil || !file.Mode().IsRegular() || file.Size() > updates.MaxAsset {
			return "", errors.New("invalid Snowfall executable size")
		}
	}
	if _, err := signedImage(target); err != nil {
		return "", err
	}
	image, err := os.ReadFile(target)
	if err != nil {
		return "", err
	}
	if err := updates.CheckPE(image, current); err != nil {
		return "", err
	}
	if err := verifyResource(target, helper); err != nil {
		return "", err
	}
	if state, err := windows.WaitForSingleObject(parent, 0); err != nil || state != uint32(windows.WAIT_TIMEOUT) {
		return "", errors.New("Snowfall already exited during identification")
	}
	return target, nil
}

func verifyResource(target, helper string) error {
	// Treat the executable strictly as resource data. Never run its entry point.
	module, err := windows.LoadLibraryEx(target, 0, windows.LOAD_LIBRARY_AS_DATAFILE_EXCLUSIVE|windows.LOAD_LIBRARY_AS_IMAGE_RESOURCE)
	if err != nil {
		return err
	}
	defer windows.FreeLibrary(module)
	res, err := windows.FindResource(module, windows.ResourceID(102), windows.RT_RCDATA)
	if err != nil {
		return err
	}
	embedded, err := windows.LoadResourceData(module, res)
	if err != nil {
		return err
	}
	self, err := os.ReadFile(helper)
	if err != nil {
		return err
	}
	if len(embedded) == 0 || !bytes.Equal(embedded, self) {
		return errors.New("Snowfall helper mismatch")
	}
	return nil
}

func waitForExit(parent windows.Handle, deadline time.Time, cancelled func() bool) error {
	for time.Now().Before(deadline) && !cancelled() {
		status, err := windows.WaitForSingleObject(parent, 1000)
		if err != nil {
			return err
		}
		switch status {
		case windows.WAIT_OBJECT_0:
			if !cancelled() {
				return nil
			}
			return errors.New("automatic updates disabled")
		case uint32(windows.WAIT_TIMEOUT):
			continue
		default:
			return errors.New("unexpected Snowfall process state")
		}
	}
	return errors.New("automatic update cancelled or expired")
}

func lockFile(f *os.File) error {
	return windows.LockFileEx(windows.Handle(f.Fd()), windows.LOCKFILE_EXCLUSIVE_LOCK|windows.LOCKFILE_FAIL_IMMEDIATELY, 0, 1, 0, &windows.Overlapped{})
}

// Releases up to v1.5.0 are unsigned. Later ones may carry an Authenticode
// signature from the release publisher. Accept an image without a
// certificate table, or one whose embedded signature Windows verifies and
// whose signer is that publisher. Never strip or change trust: an unknown
// or damaged signature stops the update, and so does replacing a signed
// installation with an unsigned build.
func platformCheck(previous, next string) error {
	was, err := signedImage(previous)
	if err != nil {
		return err
	}
	now, err := signedImage(next)
	if err != nil {
		return err
	}
	if was && !now {
		return errors.New("refusing to replace a signed Snowfall with an unsigned build")
	}
	return nil
}

// Report whether an acceptable image is signed. Hold the file open without
// write sharing so Windows verifies the bytes that were inspected.
func signedImage(path string) (bool, error) {
	name, err := windows.UTF16PtrFromString(path)
	if err != nil {
		return false, err
	}
	h, err := windows.CreateFile(name, windows.GENERIC_READ, windows.FILE_SHARE_READ|windows.FILE_SHARE_DELETE, nil, windows.OPEN_EXISTING,
		windows.FILE_FLAG_OPEN_REPARSE_POINT, 0)
	if err != nil {
		return false, err
	}
	file := os.NewFile(uintptr(h), path)
	defer file.Close()
	data, err := io.ReadAll(io.LimitReader(file, updates.MaxAsset+1))
	if err != nil || len(data) > updates.MaxAsset {
		return false, errors.New("unreadable or oversized Windows image")
	}
	blob, err := updates.Signature(data)
	if err != nil {
		return false, errors.New("unsupported Windows image or certificate table")
	}
	if blob == nil {
		return false, nil
	}
	signer, err := updates.Signer(blob)
	if err != nil {
		return false, err
	}
	if signer != publisher {
		return false, errors.New("unexpected Authenticode publisher")
	}
	return true, verifyTrust(name, h)
}

// Tests substitute a publisher that signed a file on the test machine.
var publisher = updates.WindowsPublisher

// Ask Windows to verify the embedded signature, its hash of the image and
// its certificate chain. No prompts and no revocation downloads.
func verifyTrust(path *uint16, file windows.Handle) error {
	info := windows.WinTrustFileInfo{FilePath: path, File: file}
	info.Size = uint32(unsafe.Sizeof(info))
	data := windows.WinTrustData{
		UIChoice:                        windows.WTD_UI_NONE,
		RevocationChecks:                windows.WTD_REVOKE_NONE,
		UnionChoice:                     windows.WTD_CHOICE_FILE,
		FileOrCatalogOrBlobOrSgnrOrCert: unsafe.Pointer(&info),
		StateAction:                     windows.WTD_STATEACTION_VERIFY,
		ProvFlags:                       windows.WTD_REVOCATION_CHECK_NONE | windows.WTD_DISABLE_MD2_MD4,
	}
	data.Size = uint32(unsafe.Sizeof(data))
	err := windows.WinVerifyTrustEx(windows.InvalidHWND, &windows.WINTRUST_ACTION_GENERIC_VERIFY_V2, &data)
	data.StateAction = windows.WTD_STATEACTION_CLOSE
	windows.WinVerifyTrustEx(windows.InvalidHWND, &windows.WINTRUST_ACTION_GENERIC_VERIFY_V2, &data)
	if err != nil {
		return errors.Join(errors.New("Authenticode verification failed"), err)
	}
	return nil
}

var errUnsafePath = errors.New("requires a private, local Windows user profile path")

func safePath(path string) error {
	token, err := windows.OpenCurrentProcessToken()
	if err != nil {
		return err
	}
	defer token.Close()
	home, err := token.GetUserProfileDirectory()
	if err != nil {
		return err
	}
	user, err := token.GetTokenUser()
	if err != nil {
		return err
	}
	rel, err := filepath.Rel(home, path)
	if err != nil || !filepath.IsAbs(path) || len(filepath.VolumeName(path)) != 2 ||
		path != filepath.Clean(path) || !filepath.IsLocal(rel) || strings.Contains(path[2:], ":") {
		return errUnsafePath
	}
	root := path[:3]
	drive, err := windows.UTF16PtrFromString(root)
	if err != nil || windows.GetDriveType(drive) != windows.DRIVE_FIXED {
		return errUnsafePath
	}
	var fs [32]uint16
	if windows.GetVolumeInformation(drive, nil, 0, nil, nil, nil, &fs[0], uint32(len(fs))) != nil || windows.UTF16ToString(fs[:]) != "NTFS" {
		return errUnsafePath
	}
	// Inspect ancestors from the volume down, before traversing each one.
	prefix := root
	for _, part := range strings.Split(path[3:], `\`) {
		if part == "" || strings.HasSuffix(part, " ") || strings.HasSuffix(part, ".") {
			return errUnsafePath
		}
		prefix = filepath.Join(prefix, part)
		if err := checkComponent(prefix, len(prefix) >= len(home), user.User.Sid); err != nil {
			return err
		}
	}
	return nil
}

func checkComponent(path string, private bool, user *windows.SID) error {
	name, err := windows.UTF16PtrFromString(path)
	if err != nil {
		return err
	}
	h, err := windows.CreateFile(name, windows.FILE_READ_ATTRIBUTES|windows.READ_CONTROL,
		windows.FILE_SHARE_READ|windows.FILE_SHARE_WRITE|windows.FILE_SHARE_DELETE, nil, windows.OPEN_EXISTING,
		windows.FILE_FLAG_OPEN_REPARSE_POINT|windows.FILE_FLAG_BACKUP_SEMANTICS, 0)
	if err != nil {
		return err
	}
	defer windows.CloseHandle(h)
	var info windows.ByHandleFileInformation
	if err := windows.GetFileInformationByHandle(h, &info); err != nil {
		return err
	}
	if info.FileAttributes&windows.FILE_ATTRIBUTE_REPARSE_POINT != 0 ||
		(info.FileAttributes&windows.FILE_ATTRIBUTE_DIRECTORY == 0 && info.NumberOfLinks != 1) {
		return errUnsafePath
	}
	if !private {
		return nil
	}
	sd, err := windows.GetSecurityInfo(h, windows.SE_FILE_OBJECT, windows.OWNER_SECURITY_INFORMATION|windows.DACL_SECURITY_INFORMATION)
	if err != nil {
		return err
	}
	return privateSecurity(sd, user)
}

func privateSecurity(sd *windows.SECURITY_DESCRIPTOR, user *windows.SID) error {
	trusted := func(sid *windows.SID) bool {
		return sid != nil && (sid.Equals(user) || sid.IsWellKnown(windows.WinLocalSystemSid) || sid.IsWellKnown(windows.WinBuiltinAdministratorsSid))
	}
	owner, _, err := sd.Owner()
	if err != nil || !trusted(owner) {
		return errUnsafePath
	}
	acl, _, err := sd.DACL()
	if err != nil || acl == nil {
		return errUnsafePath
	}
	const deleteChild = 0x40
	const modify = windows.FILE_WRITE_DATA | windows.FILE_APPEND_DATA | windows.FILE_WRITE_ATTRIBUTES | windows.FILE_WRITE_EA |
		deleteChild | windows.DELETE | windows.WRITE_DAC | windows.WRITE_OWNER | windows.GENERIC_WRITE | windows.GENERIC_ALL
	for i := uint32(0); i < uint32(acl.AceCount); i++ {
		var ace *windows.ACCESS_ALLOWED_ACE
		if err := windows.GetAce(acl, i, &ace); err != nil {
			return err
		}
		if ace.Header.AceType == windows.ACCESS_DENIED_ACE_TYPE || ace.Header.AceFlags&windows.INHERIT_ONLY_ACE != 0 {
			continue
		}
		if ace.Header.AceType != windows.ACCESS_ALLOWED_ACE_TYPE {
			return errUnsafePath
		}
		// The desktop client grants OWNER RIGHTS on its private cache.
		// We have already established that this object's owner is trusted.
		sid := (*windows.SID)(unsafe.Pointer(&ace.SidStart))
		if ace.Mask&modify != 0 && !trusted(sid) && !sid.IsWellKnown(windows.WinCreatorOwnerRightsSid) {
			return errUnsafePath
		}
	}
	return nil
}

// Keep the live path in place until the final same-volume NTFS rename.
// Move the verified payload aside in the private staging directory, then
// flush the previous bytes to the caller's rollback path before committing.
// Never delete the live file, copy across volumes or queue a move for reboot.
func swap(target, staged string) (err error) {
	for _, path := range []string{target, staged} {
		if err := safePath(path); err != nil {
			return err
		}
	}
	original, err := os.Stat(target)
	if err != nil {
		return err
	}
	incoming, err := os.Stat(staged)
	if err != nil {
		return err
	}
	if !original.Mode().IsRegular() || !incoming.Mode().IsRegular() || os.SameFile(original, incoming) ||
		!strings.EqualFold(filepath.VolumeName(target), filepath.VolumeName(staged)) {
		return errUnsafePath
	}
	tmp, err := os.CreateTemp(filepath.Dir(staged), ".incoming-*")
	if err != nil {
		return err
	}
	next := tmp.Name()
	if err := tmp.Close(); err != nil {
		os.Remove(next)
		return err
	}
	if err := os.Rename(staged, next); err != nil {
		os.Remove(next)
		return err
	}
	defer func() {
		// Also preserve the caller's rollback bytes if this was a rollback.
		if err != nil {
			err = errors.Join(err, os.Rename(next, staged))
		}
	}()
	if err := savePrevious(target, staged); err != nil {
		return err
	}
	from, err := windows.UTF16PtrFromString(next)
	if err != nil {
		return err
	}
	to, err := windows.UTF16PtrFromString(target)
	if err != nil {
		return err
	}
	return windows.MoveFileEx(from, to, windows.MOVEFILE_REPLACE_EXISTING|windows.MOVEFILE_WRITE_THROUGH)
}

func savePrevious(target, staged string) error {
	src, err := os.Open(target)
	if err != nil {
		return err
	}
	defer src.Close()
	dst, err := os.OpenFile(staged, os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0600)
	if err != nil {
		return err
	}
	_, err = io.Copy(dst, src)
	if err == nil {
		err = dst.Sync()
	}
	return errors.Join(err, dst.Close())
}
func configBase() (string, error) { return windows.KnownFolderPath(windows.FOLDERID_RoamingAppData, 0) }

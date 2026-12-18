package main

import (
	"encoding/binary"
	"os"
	"os/exec"
	"path/filepath"
	"testing"
	"time"
	"unsafe"

	"golang.org/x/sys/windows"
	updates "snowfall/update"
)

func TestWindowsNoUnrelatedParent(t *testing.T) {
	if _, _, cleanup, err := locate("1.2.0", "windows"); err == nil {
		cleanup()
		t.Fatal("accepted a test runner as Snowfall")
	}
}

func TestWindowsWait(t *testing.T) {
	event, err := windows.CreateEvent(nil, 1, 0, nil)
	if err != nil {
		t.Fatal(err)
	}
	defer windows.CloseHandle(event)
	enabled := func() bool { return false }
	deadline := time.Now().Add(time.Minute)
	if waitForExit(event, time.Now(), enabled) == nil || waitForExit(event, deadline, func() bool { return true }) == nil {
		t.Fatal("expired or disabled update allowed")
	}
	if err := windows.SetEvent(event); err != nil {
		t.Fatal(err)
	}
	if err := waitForExit(event, deadline, enabled); err != nil {
		t.Fatal(err)
	}
	calls := 0
	if waitForExit(event, deadline, func() bool { calls++; return calls > 1 }) == nil {
		t.Fatal("missed opt-out at process exit")
	}
}

func TestWindowsExclusiveLock(t *testing.T) {
	path := filepath.Join(t.TempDir(), "update.lock")
	open := func() *os.File {
		f, err := os.OpenFile(path, os.O_CREATE|os.O_RDWR, 0600)
		if err != nil {
			t.Fatal(err)
		}
		t.Cleanup(func() { f.Close() })
		return f
	}
	first, second := open(), open()
	if err := lockFile(first); err != nil {
		t.Fatal(err)
	}
	if lockFile(second) == nil {
		t.Fatal("concurrent update allowed")
	}
	if err := first.Close(); err != nil {
		t.Fatal(err)
	}
	if err := lockFile(second); err != nil {
		t.Fatal(err)
	}
}

func TestWindowsPrivatePaths(t *testing.T) {
	// Match the private directory created by src/windows_updates.hpp, and
	// check the inherited file ACL in a disposable state directory.
	dir := filepath.Join(t.TempDir(), ".config")
	sd, err := windows.SecurityDescriptorFromString("D:P(A;OICI;FA;;;SY)(A;OICI;FA;;;OW)")
	if err != nil {
		t.Fatal(err)
	}
	attributes := windows.SecurityAttributes{SecurityDescriptor: sd}
	attributes.Length = uint32(unsafe.Sizeof(attributes))
	name, err := windows.UTF16PtrFromString(dir)
	if err != nil {
		t.Fatal(err)
	}
	if err := windows.CreateDirectory(name, &attributes); err != nil {
		t.Fatal(err)
	}
	file := filepath.Join(dir, "Snowfall.exe")
	if err := os.WriteFile(file, []byte("fixture"), 0600); err != nil {
		t.Fatal(err)
	}
	for _, path := range []string{dir, file} {
		if err := safePath(path); err != nil {
			t.Fatalf("fixture %s: %v", path, err)
		}
	}
	for _, path := range []string{"Snowfall.exe", `\\?\` + file, `\\host\share\Snowfall.exe`, file + ":ads", file + ".", file + " ", filepath.VolumeName(dir) + `\`, dir + `\.\Snowfall.exe`} {
		if safePath(path) == nil {
			t.Fatalf("allowed %s", path)
		}
	}
	link := filepath.Join(dir, "alias.exe")
	if err := os.Link(file, link); err != nil {
		t.Fatal(err)
	}
	if safePath(link) == nil || safePath(file) == nil {
		t.Fatal("accepted multiple hard links")
	}
	if err := os.Remove(link); err != nil {
		t.Fatal(err)
	}
	if err := os.Symlink(file, link); err == nil {
		if safePath(link) == nil {
			t.Fatal("followed a reparse point")
		}
	} else {
		t.Log("symlink unavailable", err)
	}
}

func TestWindowsSwapAndRollback(t *testing.T) {
	target := filepath.Join(t.TempDir(), "Snowfall.exe")
	staged := filepath.Join(t.TempDir(), "candidate")
	for path, value := range map[string]string{target: "old", staged: "new"} {
		if err := os.WriteFile(path, []byte(value), 0600); err != nil {
			t.Fatal(err)
		}
	}
	check := func(a, b string) {
		t.Helper()
		for path, want := range map[string]string{target: a, staged: b} {
			got, err := os.ReadFile(path)
			if err != nil || string(got) != want {
				t.Fatalf("wanted %s at %s, got %q (%v)", want, path, got, err)
			}
		}
	}
	if swap(target, target) == nil {
		t.Fatal("swapped a file with itself")
	}
	// A non-delete-sharing handle prevents the final rename, like another
	// copy of Snowfall still running from the same installation.
	busy, err := os.Open(target)
	if err != nil {
		t.Fatal(err)
	}
	err = swap(target, staged)
	busy.Close()
	if err == nil {
		t.Fatal("locked target was overwritten")
	}
	check("old", "new")
	if err := swap(target, staged); err != nil {
		t.Fatal(err)
	}
	check("new", "old")
	if err := swap(target, staged); err != nil {
		t.Fatal(err)
	}
	check("old", "new")
}

func TestWindowsPublisherPolicy(t *testing.T) {
	self, err := os.Executable()
	if err != nil {
		t.Fatal(err)
	}
	if signed, err := signedImage(self); err != nil || signed {
		t.Fatalf("unsigned image: signed=%v %v", signed, err)
	}
	if err := platformCheck(self, self); err != nil {
		t.Fatal(err)
	}
	data, err := os.ReadFile(self)
	if err != nil {
		t.Fatal(err)
	}
	// Mark the test PE32+ image with a certificate directory. Even a
	// malformed signature must keep the updater from replacing it.
	header := binary.LittleEndian.Uint32(data[0x3c:]) + 4 + 20
	binary.LittleEndian.PutUint32(data[header+112+4*8:], uint32(len(data)))
	marked := filepath.Join(t.TempDir(), "signed.exe")
	if err := os.WriteFile(marked, data, 0600); err != nil {
		t.Fatal(err)
	}
	if platformCheck(marked, self) == nil || platformCheck(self, marked) == nil {
		t.Fatal("allowed publisher change")
	}
	if verifyResource(self, marked) == nil {
		t.Fatal("accepted a parent without resource 102")
	}
}

// Find an x64 program on this machine with an embedded Authenticode
// signature, and the name of its signer.
func signedProgram(t *testing.T) (string, string) {
	t.Helper()
	candidates := []string{`C:\Program Files\PowerShell\7\pwsh.exe`, `C:\Program Files\Git\cmd\git.exe`, `C:\Program Files\Git\bin\bash.exe`,
		`C:\Windows\explorer.exe`, `C:\Windows\System32\ntoskrnl.exe`, `C:\Windows\System32\kernel32.dll`}
	for _, name := range []string{"pwsh.exe", "git.exe", "gh.exe", "node.exe", "7z.exe"} {
		if path, err := exec.LookPath(name); err == nil {
			candidates = append(candidates, path)
		}
	}
	for _, path := range candidates {
		data, err := os.ReadFile(path)
		if err != nil {
			continue
		}
		if blob, err := updates.Signature(data); err == nil && blob != nil {
			if signer, err := updates.Signer(blob); err == nil {
				return path, signer
			}
		}
	}
	if os.Getenv("GITHUB_ACTIONS") == "true" {
		// The release runner must exercise Windows verification, not skip it.
		t.Fatal("no embedded Authenticode signature found on the runner")
	}
	t.Skip("no embedded Authenticode signature found on this machine")
	return "", ""
}

func TestWindowsSignedImage(t *testing.T) {
	self, err := os.Executable()
	if err != nil {
		t.Fatal(err)
	}
	path, signer := signedProgram(t)
	t.Logf("using %s signed by %q", path, signer)
	// A valid signature from someone else is not ours.
	if signer == publisher {
		t.Fatal("unexpected release publisher on a system program")
	}
	if _, err := signedImage(path); err == nil {
		t.Fatal("accepted another publisher")
	}
	if platformCheck(self, path) == nil || platformCheck(path, self) == nil {
		t.Fatal("allowed a publisher change")
	}
	// Stand in for the release publisher to exercise Windows verification.
	defer func(saved string) { publisher = saved }(publisher)
	publisher = signer
	if signed, err := signedImage(path); err != nil || !signed {
		t.Fatalf("signed image: signed=%v %v", signed, err)
	}
	if err := platformCheck(self, path); err != nil {
		t.Fatalf("unsigned to signed: %v", err)
	}
	if err := platformCheck(path, path); err != nil {
		t.Fatalf("signed to signed: %v", err)
	}
	if platformCheck(path, self) == nil {
		t.Fatal("replaced a signed image with an unsigned one")
	}
	// One changed byte in the signed part: the signer still reads as the
	// publisher, so only Windows verification can catch it.
	data, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	data[len(data)/4] ^= 1
	changed := filepath.Join(t.TempDir(), "changed.exe")
	if err := os.WriteFile(changed, data, 0600); err != nil {
		t.Fatal(err)
	}
	if _, err := signedImage(changed); err == nil {
		t.Fatal("accepted a modified signed image")
	}
	if platformCheck(self, changed) == nil {
		t.Fatal("accepted a modified signed image in an update")
	}
}

func TestWindowsPrivateACL(t *testing.T) {
	user, err := windows.GetCurrentProcessToken().GetTokenUser()
	if err != nil {
		t.Fatal(err)
	}
	for _, tc := range []struct {
		sddl    string
		private bool
	}{
		{"O:" + user.User.Sid.String() + "D:P(A;OICI;FA;;;SY)(A;OICI;FA;;;OW)", true},
		{"O:SYD:(A;;FR;;;WD)(A;;FA;;;BA)", true},
		{"O:SYD:(A;;FW;;;WD)", false},
		{"O:SYD:(A;;0x40;;;BU)", false},
		{"O:WDD:(A;;FA;;;SY)", false},
		{"O:SY", false},
	} {
		sd, err := windows.SecurityDescriptorFromString(tc.sddl)
		if err != nil {
			t.Fatal(err)
		}
		if got := privateSecurity(sd, user.User.Sid) == nil; got != tc.private {
			t.Fatalf("private=%v for %s", got, tc.sddl)
		}
	}
}

func TestWindowsEmbeddedHelper(t *testing.T) {
	root := os.Getenv("SNOWFALL_TEST_FIXTURES")
	if root == "" {
		t.Skip("native packages required")
	}
	for _, version := range []string{"1.2.0", "1.2.1"} {
		dir := filepath.Join(root, "fixture-"+version)
		if err := verifyResource(filepath.Join(dir, "release", "Snowfall.exe"), filepath.Join(dir, "build", "snowfall-update.exe")); err != nil {
			t.Fatal(err)
		}
	}
}

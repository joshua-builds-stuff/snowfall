package main

import (
	"crypto/ed25519"
	"crypto/sha256"
	"errors"
	"fmt"
	"io"
	"io/fs"
	"maps"
	"os"
	"path/filepath"
	"runtime"
	"runtime/debug"
	"strings"
	"time"

	updates "snowfall/update"
)

func run(target, sku string, key ed25519.PublicKey, wait func() error) error {
	dir, err := config()
	if err != nil {
		return err
	}
	if err = ensureDir(dir); err != nil {
		return err
	}
	lock, err := acquire(dir, target)
	if err != nil {
		return err
	}
	defer lock.Close()
	info, err := lock.Stat()
	if err != nil {
		return err
	}
	if elapsed := time.Since(info.ModTime()); info.Size() > 0 && elapsed >= 0 && elapsed < 23*time.Hour {
		return nil
	}
	if disabled() {
		return nil
	}
	if _, err = lock.WriteAt([]byte{1}, 0); err != nil {
		return err
	}
	return check(target, sku, updates.Version(), key, updates.Fetch, wait, disabled)
}

func ensureDir(dir string) error {
	if _, err := os.Lstat(dir); errors.Is(err, os.ErrNotExist) {
		if err = ensureDir(filepath.Dir(dir)); err != nil {
			return err
		}
		if err = os.Mkdir(dir, 0700); err != nil && !os.IsExist(err) {
			return err
		}
	}
	return safePath(dir)
}

func acquire(dir, target string) (*os.File, error) {
	if runtime.GOOS == "windows" {
		target = strings.ToLower(target)
	}
	path := filepath.Join(dir, fmt.Sprintf("update-%x.lock", sha256.Sum256([]byte(target))))
	f, err := os.OpenFile(path, os.O_RDWR|os.O_CREATE|os.O_EXCL, 0600)
	if errors.Is(err, os.ErrExist) {
		if err = safePath(path); err != nil {
			return nil, err
		}
		f, err = os.OpenFile(path, os.O_RDWR, 0)
	}
	if err != nil {
		return nil, err
	}
	if err = safePath(path); err == nil {
		err = lockFile(f)
	}
	if err != nil {
		f.Close()
		return nil, err
	}
	return f, nil
}

type fetchFunc func(string, int64) ([]byte, error)

func check(target, sku, current string, key ed25519.PublicKey, fetch fetchFunc, wait func() error, cancel func() bool) error {
	if cancel() {
		return errors.New("disabled")
	}
	if err := safePath(target); err != nil {
		return err
	}
	b, err := fetch(updates.Source+"latest/download/"+updates.ManifestName, updates.MaxManifest)
	if err != nil {
		return err
	}
	release, err := updates.Verify(b, key)
	if err != nil {
		return err
	}
	asset, err := release.Next(current, sku)
	if err != nil {
		return err
	}
	original, err := snapshot(target, sku, current)
	if err != nil {
		return err
	}
	if cancel() {
		return errors.New("disabled")
	}
	data, err := fetch(updates.Source+"download/v"+release.Version+"/"+asset.Name, asset.Size)
	if err != nil {
		return err
	}
	if updates.Describe(asset.Name, data) != asset {
		return errors.New("release asset mismatch")
	}
	files, err := updates.Unpack(sku, release.Version, data)
	if err != nil {
		return err
	}
	return apply(target, sku, current, release.Version, original, files, wait, cancel, platformCheck)
}

func save(path string, data []byte, mode fs.FileMode) error {
	f, err := os.OpenFile(path, os.O_WRONLY|os.O_CREATE|os.O_EXCL, mode)
	if err != nil {
		return err
	}
	_, err = f.Write(data)
	if err == nil {
		err = f.Sync()
	}
	return errors.Join(err, f.Close())
}

func stage(target, sku string, files updates.Files) error {
	if sku == "windows" {
		return save(target, files["Snowfall.exe"], 0700)
	}
	if err := os.Mkdir(target, 0755); err != nil {
		return err
	}
	for name, executable := range updates.Layout(sku) {
		if _, ok := files[name]; !ok && updates.Optional(sku, name) {
			continue
		}
		path := filepath.Join(target, filepath.FromSlash(name))
		if err := os.MkdirAll(filepath.Dir(path), 0755); err != nil {
			return err
		}
		mode := fs.FileMode(0644)
		if executable {
			mode = 0755
		}
		if err := save(path, files[name], mode); err != nil {
			return err
		}
	}
	return nil
}

// Inspect the complete managed tree. An extra file, unsafe link or unexpected
// executable invalidates the transaction, even if added during the exit wait.
type fingerprint map[string][sha256.Size]byte

func digest(files updates.Files) fingerprint {
	d := fingerprint{}
	for name, data := range files {
		d[name] = sha256.Sum256(data)
	}
	return d
}
func snapshot(target, sku, v string) (fingerprint, error) {
	files := updates.Files{}
	layout := updates.Layout(sku)
	total := int64(0)
	err := filepath.WalkDir(target, func(path string, entry fs.DirEntry, err error) error {
		if err != nil {
			return err
		}
		if err = safePath(path); err != nil {
			return err
		}
		info, err := entry.Info()
		if err != nil {
			return err
		}
		if info.Mode()&0200 == 0 {
			return errors.New("read-only installation")
		}
		name, err := filepath.Rel(target, path)
		if err != nil {
			return err
		}
		name = filepath.ToSlash(name)
		if sku == "windows" {
			name = "Snowfall.exe"
		}
		if entry.IsDir() {
			if name == "." {
				return nil
			}
			for k := range layout {
				if strings.HasPrefix(k, name+"/") {
					return nil
				}
			}
			return errors.New("unmanaged directory")
		}
		executable, ok := layout[name]
		if !ok || !info.Mode().IsRegular() || info.Size() > updates.MaxFile ||
			(runtime.GOOS != "windows" && executable != (info.Mode()&0100 != 0)) {
			return errors.New("unmanaged file or mode")
		}
		total += info.Size()
		if total > updates.MaxExpanded {
			return errors.New("oversized install")
		}
		f, err := os.Open(path)
		if err != nil {
			return err
		}
		defer f.Close()
		b, err := io.ReadAll(io.LimitReader(f, info.Size()+1))
		if err != nil || int64(len(b)) != info.Size() {
			return errors.New("install changed")
		}
		files[name] = b
		return nil
	})
	if err != nil {
		return nil, err
	}
	if err := updates.Validate(files, sku, v); err != nil {
		return nil, err
	}
	return digest(files), nil
}
func unchanged(path, sku, v string, want fingerprint) error {
	files, err := snapshot(path, sku, v)
	if err != nil {
		return err
	}
	if !maps.Equal(files, want) {
		return errors.New("installation changed")
	}
	return nil
}

func apply(target, sku, current, next string, original fingerprint, files updates.Files, wait func() error, cancel func() bool, trust func(string, string) error) error {
	dir, err := os.MkdirTemp(filepath.Dir(target), ".snowfall-update-"+current+"-")
	if err != nil {
		return err
	}
	keep := false
	defer func() {
		if !keep {
			os.RemoveAll(dir)
		}
	}()
	staged := filepath.Join(dir, filepath.Base(target))
	if err = stage(staged, sku, files); err != nil {
		return err
	}
	if err = trust(target, staged); err != nil {
		return err
	}
	incoming := digest(files)
	// The wait can last hours. Release archives and decoded binaries first.
	files = nil
	debug.FreeOSMemory()
	if err = wait(); err != nil {
		return err
	}
	if err = unchanged(target, sku, current, original); err != nil {
		return err
	}
	if err = unchanged(staged, sku, next, incoming); err != nil {
		return err
	}
	if err = trust(target, staged); err != nil {
		return err
	}
	if cancel() {
		return errors.New("automatic updates disabled")
	}
	// At every interruption point the live path is either the original or the
	// verified candidate. Keep the previous install even if recovery fails.
	candidate, err := identity(staged)
	if err != nil {
		return err
	}
	if err = swap(target, staged); err != nil {
		return err
	}
	keep = true
	if err = unchanged(target, sku, next, incoming); err == nil {
		err = trust(staged, target)
	}
	if err != nil {
		// A different installer may have taken over. Never revert its work
		// or restore modified backup bytes.
		live, statErr := identity(target)
		if statErr != nil || !os.SameFile(candidate, live) {
			return errors.Join(err, errors.New("target replaced during verification"))
		}
		if backupErr := unchanged(staged, sku, current, original); backupErr != nil {
			return errors.Join(err, backupErr)
		}
		if rollback := swap(target, staged); rollback != nil {
			return errors.Join(err, rollback)
		}
		return errors.Join(err, unchanged(target, sku, current, original))
	}
	return nil
}

// Record file IDs while the handle is open. On Windows, Lstat can defer
// the ID lookup until after the rename, when paths have changed places.
func identity(path string) (os.FileInfo, error) {
	f, err := os.Open(path)
	if err != nil {
		return nil, err
	}
	defer f.Close()
	return f.Stat()
}

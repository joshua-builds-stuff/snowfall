package main

import (
	"bytes"
	"errors"
	"golang.org/x/sys/unix"
	"os/exec"
	"path/filepath"
)

func installPath(exe, sku string) (string, error) {
	app := filepath.Dir(filepath.Dir(filepath.Dir(exe)))
	if sku != "mac" || filepath.Ext(app) != ".app" || exe != filepath.Join(app, "Contents/Helpers/snowfall-update") {
		return "", errors.New("unknown Mac client")
	}
	return app, nil
}
func swap(target, staged string) error { return unix.RenamexNp(target, staged, unix.RENAME_SWAP) }
func platformCheck(target, staged string) error {
	for _, app := range []string{target, staged} {
		if err := exec.Command("/usr/bin/codesign", "--verify", "--deep", "--strict", app).Run(); err != nil {
			return err
		}
		b, err := exec.Command("/usr/bin/codesign", "-dv", "--verbose=4", app).CombinedOutput()
		if err != nil || !bytes.Contains(b, []byte("\nSignature=adhoc\n")) {
			return errors.New("unsupported signing identity")
		}
	}
	return nil
}

package main

import (
	"bytes"
	"errors"
	"golang.org/x/sys/unix"
	"os/exec"
	"path/filepath"

	updates "snowfall/update"
)

func installPath(exe, sku string) (string, error) {
	app := filepath.Dir(filepath.Dir(filepath.Dir(exe)))
	if sku != "mac" || filepath.Ext(app) != ".app" || exe != filepath.Join(app, "Contents/Helpers/snowfall-update") {
		return "", errors.New("unknown Mac client")
	}
	return app, nil
}
func swap(target, staged string) error { return unix.RenamexNp(target, staged, unix.RENAME_SWAP) }

// Releases up to v1.5.0 are ad hoc signed. Later ones may be signed with the
// release publisher's Developer ID. Accept either after a strict check of
// the whole bundle, and nothing else. Never replace a Developer ID
// installation with an ad hoc build.
func platformCheck(previous, next string) error {
	was, err := developerID(previous)
	if err != nil {
		return err
	}
	now, err := developerID(next)
	if err != nil {
		return err
	}
	if was && !now {
		return errors.New("refusing to replace a Developer ID Snowfall with an ad hoc build")
	}
	return nil
}

var requirement = updates.MacRequirement

// Report whether a valid bundle is Developer ID signed (true) or ad hoc
// signed (false). A stapled notarization ticket does not change the answer.
func developerID(app string) (bool, error) {
	const codesign = "/usr/bin/codesign"
	if err := exec.Command(codesign, "--verify", "--deep", "--strict", app).Run(); err != nil {
		return false, err
	}
	b, err := exec.Command(codesign, "-dv", "--verbose=4", app).CombinedOutput()
	if err != nil {
		return false, err
	}
	if bytes.Contains(b, []byte("\nSignature=adhoc\n")) {
		return false, nil
	}
	if err := exec.Command(codesign, "--verify", "--deep", "--strict", "-R="+requirement, app).Run(); err != nil {
		return false, errors.New("unsupported signing identity")
	}
	return true, nil
}

package main

import (
	"errors"
	"golang.org/x/sys/unix"
	"path/filepath"
	"runtime"
)

func installPath(exe, sku string) (string, error) {
	arch := map[string]string{"amd64": "x86_64", "arm64": "aarch64"}[runtime.GOARCH]
	if arch == "" || (sku != "standard" && sku != "rune") || filepath.Base(exe) != "snowfall-update-"+arch {
		return "", errors.New("unknown Linux client")
	}
	return filepath.Dir(exe), nil
}
func swap(target, staged string) error {
	return unix.Renameat2(unix.AT_FDCWD, target, unix.AT_FDCWD, staged, unix.RENAME_EXCHANGE)
}
func platformCheck(target, staged string) error { return nil }

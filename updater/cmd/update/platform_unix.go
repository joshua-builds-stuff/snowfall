//go:build linux || darwin

package main

import (
	"errors"
	"os"
	"path/filepath"
	"strings"
	"syscall"
	"time"

	"golang.org/x/sys/unix"
)

func safePath(path string) error {
	if !filepath.IsAbs(path) || filepath.Clean(path) != path || os.Geteuid() == 0 || os.Geteuid() != os.Getuid() || os.Getegid() != os.Getgid() {
		return errors.New("unsafe process or path")
	}
	p := "/"
	for _, part := range strings.Split(path[1:], "/") {
		p = filepath.Join(p, part)
		info, err := os.Lstat(p)
		if err != nil {
			return err
		}
		stat := info.Sys().(*syscall.Stat_t)
		mode := info.Mode()
		if (stat.Uid != uint32(os.Getuid()) && (stat.Uid != 0 || p == path)) ||
			!(mode.IsRegular() || mode.IsDir()) || mode&(os.ModeSetuid|os.ModeSetgid) != 0 ||
			(mode.IsRegular() && stat.Nlink != 1) ||
			(mode.Perm()&0022 != 0 && !(p != path && mode.IsDir() && mode&os.ModeSticky != 0 && stat.Uid == 0)) {
			return errors.New("unsafe owner, mode or link")
		}
	}
	return nil
}
func lockFile(f *os.File) error { return unix.Flock(int(f.Fd()), unix.LOCK_EX|unix.LOCK_NB) }
func locate(current, sku string) (string, func() error, func(), error) {
	exe, err := os.Executable()
	if err != nil {
		return "", nil, nil, err
	}
	if err := safePath(exe); err != nil {
		return "", nil, nil, err
	}
	target, err := installPath(exe, sku)
	if err != nil || strings.Contains(target, "/.snowfall-update-") {
		return "", nil, nil, errors.New("unknown install")
	}
	pid := os.Getppid()
	wait := func() error {
		deadline := time.Now().Add(23 * time.Hour)
		for os.Getppid() == pid && pid > 1 {
			if disabled() || time.Now().After(deadline) {
				return errors.New("update cancelled or expired")
			}
			time.Sleep(time.Second)
		}
		return nil
	}
	return target, wait, func() {}, nil
}
func configBase() (string, error) { return os.UserConfigDir() }

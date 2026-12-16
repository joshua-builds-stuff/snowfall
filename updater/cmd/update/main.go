package main

import (
	"errors"
	"os"
	"path/filepath"
	"runtime"
	"strings"

	updates "snowfall/update"
)

var edition = "snowfall-updater:windows"

func config() (string, error) {
	dir, err := configBase()
	if err != nil || !filepath.IsAbs(dir) {
		return "", errors.New("no user settings")
	}
	name := "Snowfall"
	if runtime.GOOS == "linux" {
		name = "snowfall"
	}
	return filepath.Join(dir, name), nil
}
func disabled() bool {
	dir, err := config()
	if err != nil {
		return true
	}
	_, err = os.Lstat(filepath.Join(dir, "updates-disabled"))
	return !errors.Is(err, os.ErrNotExist)
}
func main() {
	if len(os.Args) != 2 || os.Args[1] != "auto" || disabled() {
		return
	}
	key, err := updates.PublicKey()
	if err != nil {
		return
	}
	sku := strings.TrimPrefix(edition, "snowfall-updater:")
	if runtime.GOOS == "darwin" {
		sku = "mac"
	}
	target, wait, close, err := locate(updates.Version(), sku)
	if err != nil {
		return
	}
	defer close()
	_ = run(target, sku, key, wait)
}

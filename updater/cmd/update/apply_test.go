package main

import (
	"crypto/ed25519"
	"crypto/rand"
	"errors"
	"os"
	"path/filepath"
	"runtime"
	updates "snowfall/update"
	"strings"
	"testing"
)

func private(t *testing.T) string {
	t.Helper()
	d, err := filepath.EvalSymlinks(t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	if err = safePath(d); err != nil {
		t.Fatalf("test requires private non-root temp directory: %v", err)
	}
	return d
}
func TestLockAndInterruptedStage(t *testing.T) {
	dir := private(t)
	target := filepath.Join(dir, "Snowfall.exe")
	first, err := acquire(dir, target)
	if err != nil {
		t.Fatal(err)
	}
	if other, err := acquire(dir, target); err == nil {
		other.Close()
		t.Fatal("concurrent writer")
	}
	first.Close()
	second, err := acquire(dir, target)
	if err != nil {
		t.Fatal(err)
	}
	defer second.Close()
	if err = save(target, []byte("original"), 0600); err != nil {
		t.Fatal(err)
	}
	if err = save(target, []byte("partial"), 0600); err == nil {
		t.Fatal("overwrote original")
	}
	if err = swap(target, filepath.Join(dir, "missing")); err == nil {
		t.Fatal("accepted missing candidate")
	}
	if data, _ := os.ReadFile(target); string(data) != "original" {
		t.Fatal("damaged original")
	}
}
func TestLinkRejected(t *testing.T) {
	dir := private(t)
	p := filepath.Join(dir, "original")
	if err := save(p, []byte("keep"), 0600); err != nil {
		t.Fatal(err)
	}
	if err := os.Link(p, p+"2"); err != nil {
		t.Fatal(err)
	}
	if safePath(p) == nil {
		t.Fatal("hardlink accepted")
	}
	if err := os.Symlink(p, p+"3"); err == nil && safePath(p+"3") == nil {
		t.Fatal("symlink accepted")
	}
}
func TestSwap(t *testing.T) {
	dir := private(t)
	a, b := filepath.Join(dir, "current"), filepath.Join(dir, "staged")
	for path, val := range map[string]string{a: "current", b: "new"} {
		if err := save(path, []byte(val), 0600); err != nil {
			t.Fatal(err)
		}
	}
	for _, want := range []string{"new", "current"} {
		if err := swap(a, b); err != nil {
			t.Fatal(err)
		}
		if v, _ := os.ReadFile(a); string(v) != want {
			t.Fatal("incorrect swap")
		}
	}
}

// Exercise the production archive, trust checks, SHA-256, wait, rollback,
// and swap on disposable installs only. No network or release keys.
func TestTransition(t *testing.T) {
	root := os.Getenv("SNOWFALL_TEST_FIXTURES")
	if root == "" {
		t.Skip("two local builds required")
	}
	sku := map[string]string{"linux": "standard", "windows": "windows", "darwin": "mac"}[runtime.GOOS]
	if runtime.GOOS == "linux" && os.Getenv("SNOWFALL_TEST_RUNE") == "1" {
		sku = "rune"
	}
	old, next := "1.2.0", "1.2.1"
	if v := strings.Split(os.Getenv("SNOWFALL_TEST_VERSIONS"), ","); len(v) == 2 {
		old, next = v[0], v[1]
	}
	load := func(v string) (updates.Files, []byte) {
		b, err := os.ReadFile(filepath.Join(root, "fixture-"+v, "release", updates.Names[sku]))
		if err != nil {
			t.Fatal(err)
		}
		files, err := updates.Unpack(sku, v, b)
		if err != nil {
			t.Fatalf("unpack %s: %v", v, err)
		}
		return files, b
	}
	original, _ := load(old)
	updated, payload := load(next)
	dir := private(t)
	base := map[string]string{"windows": "Snowfall.exe", "mac": "Snowfall.app", "standard": "Snowfall-Omarchy", "rune": "Snowfall-Rune"}[sku]
	target := filepath.Join(dir, base)
	if err := stage(target, sku, original); err != nil {
		t.Fatal(err)
	}
	pub, priv, _ := ed25519.GenerateKey(rand.Reader)
	r := updates.Release{Version: next}
	for _, k := range updates.Editions {
		r.Assets = append(r.Assets, updates.Describe(updates.Names[k], payload))
	}
	manifest, err := updates.Sign(r, priv)
	if err != nil {
		t.Fatal(err)
	}
	if os.Getenv("SNOWFALL_TEST_SIGNED") == "1" {
		pub, err = updates.PublicKey()
		if err != nil {
			t.Fatal(err)
		}
		manifest, err = os.ReadFile(filepath.Join(root, "fixture-"+next, "release", updates.ManifestName))
		if err != nil {
			t.Fatal(err)
		}
	}
	fetch := func(url string, limit int64) ([]byte, error) {
		switch url {
		case updates.Source + "latest/download/" + updates.ManifestName:
			return manifest, nil
		case updates.Source + "download/v" + next + "/" + updates.Names[sku]:
			if int64(len(payload)) == limit {
				return payload, nil
			}
		}
		return nil, errors.New("unexpected URL or size")
	}
	noop := func() error { return nil }
	no := func() bool { return false }
	before := func() {
		t.Helper()
		if err := unchanged(target, sku, old, digest(original)); err != nil {
			t.Fatal(err)
		}
	}
	before()
	if _, err := updates.Unpack(sku, next, mustRead(t, filepath.Join(root, "fixture-"+old, "release", updates.Names[sku]))); err == nil {
		t.Fatal("older binary accepted as new")
	}
	offline := errors.New("offline")
	if err := check(target, sku, old, pub, func(string, int64) ([]byte, error) { return nil, offline }, noop, no); !errors.Is(err, offline) {
		t.Fatal("did not fail offline")
	}
	if err := check(target, sku, old, pub, func(url string, limit int64) ([]byte, error) {
		if limit != updates.MaxManifest {
			return nil, offline
		}
		return fetch(url, limit)
	}, noop, no); !errors.Is(err, offline) {
		t.Fatal("missing asset accepted")
	}
	before()
	interrupted := errors.New("interrupted")
	if err := check(target, sku, old, pub, fetch, func() error { return interrupted }, no); !errors.Is(err, interrupted) {
		t.Fatalf("did not reach exit wait: %v", err)
	}
	before()
	payload[0] ^= 1
	if check(target, sku, old, pub, fetch, noop, no) == nil {
		t.Fatal("tamper accepted")
	}
	payload[0] ^= 1
	before()
	cancel := false
	if check(target, sku, old, pub, fetch, func() error { cancel = true; return nil }, func() bool { return cancel }) == nil {
		t.Fatal("opt-out ignored")
	}
	before()
	failed := false
	postFail := func(a, b string) error {
		if b == target {
			failed = true
			return interrupted
		}
		return platformCheck(a, b)
	}
	if err := apply(target, sku, old, next, digest(original), updated, noop, no, postFail); !errors.Is(err, interrupted) || !failed {
		t.Fatalf("post-swap fault injection failed: %v", err)
	}
	before()
	if sku != "windows" {
		extra := filepath.Join(target, "my-file")
		if err := save(extra, []byte("personal"), 0600); err != nil {
			t.Fatal(err)
		}
		if check(target, sku, old, pub, fetch, noop, no) == nil {
			t.Fatal("unmanaged file displaced")
		}
		if err := os.Remove(extra); err != nil {
			t.Fatal(err)
		}
	}
	if err := check(target, sku, old, pub, fetch, noop, no); err != nil {
		t.Fatal(err)
	}
	if err := unchanged(target, sku, next, digest(updated)); err != nil {
		t.Fatal(err)
	}
	if check(target, sku, old, pub, fetch, noop, no) == nil {
		t.Fatal("stale helper accepted")
	}

	// If the backup changes or another installer replaces the new target
	// between swap and post-check, we must never swap over it blindly.
	for _, replaceLive := range []bool{false, true} {
		loc := filepath.Join(private(t), base)
		if err := stage(loc, sku, original); err != nil {
			t.Fatal(err)
		}
		fault := func(backup, live string) error {
			if live != loc {
				return platformCheck(backup, live)
			}
			change := backup
			if replaceLive {
				change = live
			}
			if err := os.Rename(change, change+".moved"); err != nil {
				t.Fatal(err)
			}
			if replaceLive {
				if err := stage(change, sku, updated); err != nil {
					t.Fatal(err)
				}
			} else if err := save(change, []byte("bad backup"), 0600); err != nil {
				t.Fatal(err)
			}
			return interrupted
		}
		if err := apply(loc, sku, old, next, digest(original), updated, noop, no, fault); !errors.Is(err, interrupted) {
			t.Fatal(err)
		}
		if err := unchanged(loc, sku, next, digest(updated)); err != nil {
			t.Fatal("unsafe recovery", err)
		}
	}
}
func mustRead(t *testing.T, path string) []byte {
	t.Helper()
	b, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	return b
}

// Check a real signed release build against the unsigned or ad hoc build it
// replaces: both upgrade directions that must work, and the downgrade that
// must not. The release workflow runs this before anything is published.
func TestSignedRelease(t *testing.T) {
	unsigned, signed := os.Getenv("SNOWFALL_TEST_UNSIGNED"), os.Getenv("SNOWFALL_TEST_SIGNED")
	if unsigned == "" || signed == "" || runtime.GOOS == "linux" {
		t.Skip("an unsigned and a signed Windows or Mac build required")
	}
	if err := platformCheck(unsigned, unsigned); err != nil {
		t.Fatalf("unsigned build: %v", err)
	}
	if err := platformCheck(unsigned, signed); err != nil {
		t.Fatalf("unsigned to signed: %v", err)
	}
	if err := platformCheck(signed, signed); err != nil {
		t.Fatalf("signed to signed: %v", err)
	}
	if platformCheck(signed, unsigned) == nil {
		t.Fatal("replaced a signed build with an unsigned one")
	}
}

func TestStageOptionalTicket(t *testing.T) {
	files := updates.Files{}
	for name := range updates.Layout("mac") {
		files[name] = []byte(name)
	}
	ticket := filepath.FromSlash(updates.MacTicket)
	stapled := filepath.Join(private(t), "Snowfall.app")
	if err := stage(stapled, "mac", files); err != nil {
		t.Fatal(err)
	}
	if b, err := os.ReadFile(filepath.Join(stapled, ticket)); err != nil || string(b) != updates.MacTicket {
		t.Fatalf("ticket not staged: %v", err)
	}
	delete(files, updates.MacTicket)
	plain := filepath.Join(private(t), "Snowfall.app")
	if err := stage(plain, "mac", files); err != nil {
		t.Fatal(err)
	}
	if _, err := os.Lstat(filepath.Join(plain, ticket)); !errors.Is(err, os.ErrNotExist) {
		t.Fatal("staged a ticket that the package does not have")
	}
	if _, err := os.Lstat(filepath.Join(plain, filepath.FromSlash(updates.MacApp))); err != nil {
		t.Fatal(err)
	}
}

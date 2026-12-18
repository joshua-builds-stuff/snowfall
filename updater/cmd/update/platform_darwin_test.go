package main

import (
	"os"
	"os/exec"
	"path/filepath"
	"testing"

	updates "snowfall/update"
)

// A throwaway ad hoc bundle around this test binary.
func adhocBundle(t *testing.T) string {
	t.Helper()
	app := filepath.Join(t.TempDir(), "Fixture.app")
	exe := filepath.Join(app, "Contents", "MacOS", "fixture")
	if err := os.MkdirAll(filepath.Dir(exe), 0755); err != nil {
		t.Fatal(err)
	}
	self, err := os.Executable()
	if err != nil {
		t.Fatal(err)
	}
	image, err := os.ReadFile(self)
	if err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(exe, image, 0755); err != nil {
		t.Fatal(err)
	}
	plist := `<?xml version="1.0" encoding="UTF-8"?><plist version="1.0"><dict>` +
		`<key>CFBundleIdentifier</key><string>` + updates.MacIdentifier + `</string>` +
		`<key>CFBundleExecutable</key><string>fixture</string><key>CFBundlePackageType</key><string>APPL</string></dict></plist>`
	if err := os.WriteFile(filepath.Join(app, "Contents", "Info.plist"), []byte(plist), 0644); err != nil {
		t.Fatal(err)
	}
	if out, err := exec.Command("/usr/bin/codesign", "--force", "--sign", "-", app).CombinedOutput(); err != nil {
		t.Fatalf("codesign: %v %s", err, out)
	}
	return app
}

func TestMacPublisherPolicy(t *testing.T) {
	adhoc := adhocBundle(t)
	if signed, err := developerID(adhoc); err != nil || signed {
		t.Fatalf("ad hoc bundle: signed=%v %v", signed, err)
	}
	if err := platformCheck(adhoc, adhoc); err != nil {
		t.Fatal(err)
	}
	// A bundle from another publisher is neither ad hoc nor ours.
	const apple = "/System/Applications/Calculator.app"
	if _, err := os.Stat(apple); err != nil {
		t.Skip("no Apple-signed application to compare with")
	}
	if _, err := developerID(apple); err == nil {
		t.Fatal("accepted another publisher")
	}
	if platformCheck(adhoc, apple) == nil || platformCheck(apple, adhoc) == nil {
		t.Fatal("allowed a publisher change")
	}
	// Stand in for the release identity to exercise the signed branch.
	defer func(saved string) { requirement = saved }(requirement)
	requirement = "anchor apple"
	if signed, err := developerID(apple); err != nil || !signed {
		t.Fatalf("signed bundle: signed=%v %v", signed, err)
	}
	if err := platformCheck(adhoc, apple); err != nil {
		t.Fatalf("ad hoc to signed: %v", err)
	}
	if err := platformCheck(apple, apple); err != nil {
		t.Fatalf("signed to signed: %v", err)
	}
	if platformCheck(apple, adhoc) == nil {
		t.Fatal("replaced a signed bundle with an ad hoc build")
	}
	// A changed executable breaks the seal whoever signed it.
	exe := filepath.Join(adhoc, "Contents", "MacOS", "fixture")
	f, err := os.OpenFile(exe, os.O_WRONLY|os.O_APPEND, 0)
	if err != nil {
		t.Fatal(err)
	}
	f.Write([]byte("tampered"))
	f.Close()
	if _, err := developerID(adhoc); err == nil {
		t.Fatal("accepted a modified bundle")
	}
	if platformCheck(adhoc, apple) == nil || platformCheck(apple, adhoc) == nil {
		t.Fatal("accepted a modified bundle in an update")
	}
}

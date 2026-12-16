package updates

import (
	"archive/tar"
	"archive/zip"
	"bytes"
	"compress/gzip"
	"crypto/ed25519"
	"crypto/rand"
	"net/http"
	"net/url"
	"testing"
)

func sample() Release {
	r := Release{Version: "1.10.0"}
	for _, sku := range Editions {
		r.Assets = append(r.Assets, Describe(Names[sku], []byte(sku)))
	}
	return r
}
func TestRelease(t *testing.T) {
	pub, key, _ := ed25519.GenerateKey(rand.Reader)
	other, _, _ := ed25519.GenerateKey(rand.Reader)
	raw, err := Sign(sample(), key)
	if err != nil {
		t.Fatal(err)
	}
	r, err := Verify(raw, pub)
	if err != nil {
		t.Fatal(err)
	}
	for _, sku := range Editions {
		a, err := r.Next("1.9.99", sku)
		if err != nil || a != Describe(Names[sku], []byte(sku)) {
			t.Fatal(sku)
		}
	}
	for _, version := range []string{"2.0.0", "1.10.0", "65536.0.0", "1.2.03", "1.2.0-rc1", "v1.0.0", "../1.0.0", "1.2", "-1.2.3"} {
		if _, err := r.Next(version, "mac"); err == nil {
			t.Fatal(version)
		}
	}
	if _, err := r.Next("1.2.0", "browser"); err == nil {
		t.Fatal("wrong platform")
	}
	if _, err := Verify(raw, other); err == nil {
		t.Fatal("wrong key")
	}
	for _, test := range [][]byte{nil, raw[:len(raw)-1], append(bytes.Clone(raw), ' '), bytes.Repeat([]byte("x"), MaxManifest+1), bytes.Replace(raw, []byte("1.10.0"), []byte("1.11.0"), 1), bytes.Replace(raw, []byte("Snowfall.exe"), []byte("Snowball.exe"), 1), append([]byte("{\"Release\":{},"), raw[1:]...)} {
		if _, err := Verify(test, pub); err == nil {
			t.Fatal("accepted malformed manifest")
		}
	}
	for _, edit := range []func(*Release){
		func(r *Release) { r.Assets = r.Assets[1:] },
		func(r *Release) { r.Assets[0] = r.Assets[1] },
		func(r *Release) { r.Assets[0].Name = "../Snowfall.exe" },
		func(r *Release) { r.Assets[0].Size = MaxAsset + 1 },
		func(r *Release) { r.Assets[0].SHA256 = "broken" },
		func(r *Release) { r.Version = "1.0.0+testing" },
	} {
		r := sample()
		edit(&r)
		if _, err := Sign(r, key); err == nil {
			t.Fatal("signed invalid release")
		}
	}
}
func TestRedirectAndBounds(t *testing.T) {
	for _, s := range []string{"http://github.com/", "https://github.com.example.com/", "file:///etc/hosts", "https://other@github.com/", "https://localhost/", "https://github.com:443/"} {
		u, _ := url.Parse(s)
		if redirect(&http.Request{URL: u}, nil) == nil {
			t.Fatal(s)
		}
	}
	u, _ := url.Parse("https://release-assets.githubusercontent.com/asset")
	if !allowed(u) || redirect(&http.Request{URL: u}, make([]*http.Request, 6)) == nil {
		t.Fatal("redirect policy")
	}
	if _, err := bounded(bytes.NewReader([]byte("oversize")), 7); err == nil {
		t.Fatal("size limit")
	}
}
func TestRejectArchives(t *testing.T) {
	for _, sku := range Editions {
		for _, b := range [][]byte{nil, {1, 2, 3}, []byte("MZ"), []byte("PK")} {
			if _, err := Unpack(sku, Version(), b); err == nil {
				t.Fatal("malformed " + sku)
			}
		}
	}
	for _, name := range []string{"Snowfall-Omarchy/../../other", "/absolute", "Snowfall-Rune/snowfall", "Snowfall-Omarchy/README.txt"} {
		var buf bytes.Buffer
		gz := gzip.NewWriter(&buf)
		w := tar.NewWriter(gz)
		for i := 0; i < 2; i++ {
			if err := w.WriteHeader(&tar.Header{Name: name, Size: 3, Mode: 0644}); err != nil {
				t.Fatal(err)
			}
			w.Write([]byte("abc"))
		}
		w.Close()
		gz.Close()
		if _, err := Unpack("standard", Version(), buf.Bytes()); err == nil {
			t.Fatal(name)
		}
	}
	var buf bytes.Buffer
	z := zip.NewWriter(&buf)
	w, _ := z.Create("Snowfall.app/Contents/../../other")
	w.Write([]byte("abc"))
	z.Close()
	if _, err := Unpack("mac", Version(), buf.Bytes()); err == nil {
		t.Fatal("zip traversal")
	}
}

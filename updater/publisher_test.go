package updates

import (
	"bytes"
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/rand"
	"crypto/x509"
	"crypto/x509/pkix"
	"encoding/asn1"
	"encoding/binary"
	"math/big"
	"testing"
	"time"
)

func tlv(t *testing.T, class, tag int, parts ...[]byte) []byte {
	t.Helper()
	b, err := asn1.Marshal(asn1.RawValue{Class: class, Tag: tag, IsCompound: tag != asn1.TagInteger, Bytes: bytes.Join(parts, nil)})
	if err != nil {
		t.Fatal(err)
	}
	return b
}

// An unsigned stand-in with the shape of an Authenticode SignedData blob:
// one certificate, optional CRLs and one signer that names it.
func signedData(t *testing.T, name string, serial int64, crls bool) []byte {
	t.Helper()
	key, err := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	if err != nil {
		t.Fatal(err)
	}
	template := &x509.Certificate{SerialNumber: big.NewInt(0xa1b2c3), Subject: pkix.Name{CommonName: name, Organization: []string{name}},
		NotBefore: time.Now().Add(-time.Hour), NotAfter: time.Now().Add(time.Hour)}
	der, err := x509.CreateCertificate(rand.Reader, template, template, &key.PublicKey, key)
	if err != nil {
		t.Fatal(err)
	}
	cert, err := x509.ParseCertificate(der)
	if err != nil {
		t.Fatal(err)
	}
	u, c := asn1.ClassUniversal, asn1.ClassContextSpecific
	number := func(n int64) []byte { return tlv(t, u, asn1.TagInteger, big.NewInt(n).Bytes()) }
	signer := tlv(t, u, asn1.TagSequence, number(1), tlv(t, u, asn1.TagSequence, cert.RawIssuer, number(serial)), tlv(t, u, asn1.TagOctetString, []byte("signature")))
	fields := [][]byte{number(1), tlv(t, u, asn1.TagSet), tlv(t, u, asn1.TagSequence), tlv(t, c, 0, der)}
	if crls {
		fields = append(fields, tlv(t, c, 1, tlv(t, u, asn1.TagSequence)))
	}
	fields = append(fields, tlv(t, u, asn1.TagSet, signer))
	oid, err := asn1.Marshal(oidSignedData)
	if err != nil {
		t.Fatal(err)
	}
	return tlv(t, u, asn1.TagSequence, oid, tlv(t, c, 0, tlv(t, u, asn1.TagSequence, fields...)))
}

func TestSigner(t *testing.T) {
	for _, crls := range []bool{false, true} {
		blob := signedData(t, WindowsPublisher, 0xa1b2c3, crls)
		if name, err := Signer(blob); err != nil || name != WindowsPublisher {
			t.Fatalf("signer %q: %v", name, err)
		}
		if name, err := Signer(append(bytes.Clone(blob), 0, 0, 0)); err != nil || name != WindowsPublisher {
			t.Fatal("rejected alignment padding")
		}
		for _, bad := range [][]byte{nil, blob[:len(blob)-1], append(bytes.Clone(blob), 1), bytes.Replace(blob, []byte{0x2a, 0x86, 0x48, 0x86, 0xf7, 0x0d, 0x01, 0x07, 0x02}, []byte{0x2a, 0x86, 0x48, 0x86, 0xf7, 0x0d, 0x01, 0x07, 0x01}, 1)} {
			if _, err := Signer(bad); err == nil {
				t.Fatal("accepted a malformed signature")
			}
		}
	}
	// The name must come from the certificate the signer refers to.
	if _, err := Signer(signedData(t, WindowsPublisher, 7, false)); err == nil {
		t.Fatal("accepted a signer without its certificate")
	}
	if name, _ := Signer(signedData(t, "Another Publisher", 0xa1b2c3, false)); name != "Another Publisher" {
		t.Fatal(name)
	}
}

// The smallest x64 image debug/pe reads: headers and one 512-byte section.
func image() []byte {
	b := make([]byte, 1024)
	copy(b, "MZ")
	binary.LittleEndian.PutUint32(b[0x3c:], 64)
	copy(b[64:], "PE\x00\x00")
	coff := b[68:]
	binary.LittleEndian.PutUint16(coff, 0x8664)
	binary.LittleEndian.PutUint16(coff[2:], 1)
	binary.LittleEndian.PutUint16(coff[16:], 240)
	binary.LittleEndian.PutUint16(coff[18:], 0x22)
	optional := coff[20:]
	binary.LittleEndian.PutUint16(optional, 0x20b)
	binary.LittleEndian.PutUint16(optional[68:], 2)
	binary.LittleEndian.PutUint32(optional[108:], 16)
	section := optional[240:]
	copy(section, ".text")
	binary.LittleEndian.PutUint32(section[8:], 512)
	binary.LittleEndian.PutUint32(section[12:], 4096)
	binary.LittleEndian.PutUint32(section[16:], 512)
	binary.LittleEndian.PutUint32(section[20:], 512)
	return b
}

const securityDirectory = 68 + 20 + 112 + 4*8

// Append a certificate table the way signtool does and point the header at it.
func sign(b, blob []byte) []byte {
	b = bytes.Clone(b)
	start, length := len(b), 8+len(blob)
	entry := make([]byte, (length+7)&^7)
	binary.LittleEndian.PutUint32(entry, uint32(length))
	binary.LittleEndian.PutUint16(entry[4:], 0x0200)
	binary.LittleEndian.PutUint16(entry[6:], 2)
	copy(entry[8:], blob)
	binary.LittleEndian.PutUint32(b[securityDirectory:], uint32(start))
	binary.LittleEndian.PutUint32(b[securityDirectory+4:], uint32(len(entry)))
	return append(b, entry...)
}

func TestCertificateTable(t *testing.T) {
	plain := image()
	if blob, err := Signature(plain); err != nil || blob != nil {
		t.Fatalf("unsigned image: %v", err)
	}
	want := signedData(t, WindowsPublisher, 0xa1b2c3, false)
	signed := sign(plain, want)
	blob, err := Signature(signed)
	if err != nil || !bytes.Equal(blob, want) {
		t.Fatalf("signed image: %v", err)
	}
	if name, err := Signer(blob); err != nil || name != WindowsPublisher {
		t.Fatalf("signer %q: %v", name, err)
	}
	edit := func(change func(b []byte) []byte) []byte { return change(bytes.Clone(signed)) }
	put := func(offset int, value uint32) func([]byte) []byte {
		return func(b []byte) []byte { binary.LittleEndian.PutUint32(b[offset:], value); return b }
	}
	for name, bad := range map[string][]byte{
		"data after the table":   edit(func(b []byte) []byte { return append(b, make([]byte, 8)...) }),
		"truncated table":        signed[:len(signed)-8],
		"table inside a section": edit(put(securityDirectory, 512)),
		"address without a size": edit(put(securityDirectory+4, 0)),
		"misaligned table":       edit(put(securityDirectory, 1028)),
		"second entry":           edit(put(1024, 16)),
		"unknown revision":       edit(func(b []byte) []byte { b[1024+5] = 1; return b }),
		"not PKCS #7":            edit(func(b []byte) []byte { b[1024+6] = 1; return b }),
		"32-bit image":           edit(func(b []byte) []byte { binary.LittleEndian.PutUint16(b[68:], 0x14c); return b }),
		"not an image":           []byte("MZ"),
	} {
		if _, err := Signature(bad); err == nil {
			t.Fatal("accepted " + name)
		}
	}
}

func TestOptionalTicket(t *testing.T) {
	files := Files{}
	for name := range Layout("mac") {
		files[name] = []byte("x")
	}
	if !Optional("mac", MacTicket) || !complete(files, "mac") {
		t.Fatal("rejected a stapled bundle")
	}
	delete(files, MacTicket)
	if !complete(files, "mac") {
		t.Fatal("rejected a bundle without a ticket")
	}
	files[MacTicket] = nil
	if complete(files, "mac") {
		t.Fatal("accepted an empty ticket")
	}
	delete(files, MacTicket)
	files["Contents/embedded.provisionprofile"] = []byte("x")
	if complete(files, "mac") {
		t.Fatal("accepted an unmanaged file")
	}
	delete(files, "Contents/embedded.provisionprofile")
	delete(files, MacApp)
	if complete(files, "mac") || complete(Files{}, "browser") {
		t.Fatal("accepted an incomplete package")
	}
	for _, sku := range Editions {
		for name := range Layout(sku) {
			if Optional(sku, name) != (sku == "mac" && name == MacTicket) {
				t.Fatal(sku, name)
			}
		}
	}
}

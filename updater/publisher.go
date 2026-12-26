package updates

import (
	"bytes"
	"crypto/x509"
	"encoding/asn1"
	"errors"
)

// The publisher identities of official signed builds. A helper accepts an
// unsigned or ad hoc build as before, and a signed build only from these.
// It never replaces a signed installation with an unsigned one.
const (
	// Authenticode subject common name. SignPath Foundation holds the
	// certificate and signs builds of this repository after a manual approval.
	WindowsPublisher = "SignPath Foundation"
	// Apple Developer ID team identifier.
	MacTeam = "W9U4FBUB9Q"
	// Bundle identifier of the auto-updated Mac app.
	MacIdentifier = "local.snowfall.desktop"
)

// MacRequirement is the code requirement a Developer ID build must satisfy:
// Apple's Developer ID chain, this team and this bundle identifier.
const MacRequirement = `anchor apple generic and identifier "` + MacIdentifier + `"` +
	` and certificate 1[field.1.2.840.113635.100.6.2.6] exists` +
	` and certificate leaf[field.1.2.840.113635.100.6.1.13] exists` +
	` and certificate leaf[subject.OU] = "` + MacTeam + `"`

var oidSignedData = asn1.ObjectIdentifier{1, 2, 840, 113549, 1, 7, 2}

// Split the contents of a DER SEQUENCE or SET into its elements. RawValue
// ignores field tags, so optional members are located by hand below.
func elements(b []byte) ([]asn1.RawValue, error) {
	var all []asn1.RawValue
	for len(b) > 0 {
		var e asn1.RawValue
		rest, err := asn1.Unmarshal(b, &e)
		if err != nil {
			return nil, err
		}
		all, b = append(all, e), rest
	}
	return all, nil
}

// Signer returns the subject common name of the certificate that produced
// the signature in a PKCS #7 SignedData blob, as Authenticode embeds it.
// It only identifies the signer. Verifying the signature and its chain is
// left to the operating system.
func Signer(pkcs7 []byte) (string, error) {
	bad := errors.New("unreadable Authenticode signature")
	var info struct {
		Type    asn1.ObjectIdentifier
		Content asn1.RawValue
	}
	rest, err := asn1.Unmarshal(pkcs7, &info)
	if err != nil || len(bytes.TrimRight(rest, "\x00")) != 0 || !info.Type.Equal(oidSignedData) ||
		info.Content.Class != asn1.ClassContextSpecific || info.Content.Tag != 0 {
		return "", bad
	}
	// SignedData: version, digest algorithms, content, [0] certificates,
	// optional [1] CRLs, signer infos.
	outer, err := elements(info.Content.Bytes)
	if err != nil || len(outer) != 1 || outer[0].Tag != asn1.TagSequence {
		return "", bad
	}
	fields, err := elements(outer[0].Bytes)
	if err != nil || len(fields) < 5 {
		return "", bad
	}
	var certs []*x509.Certificate
	for _, f := range fields[3 : len(fields)-1] {
		if f.Class == asn1.ClassContextSpecific && f.Tag == 0 && certs == nil {
			if certs, err = x509.ParseCertificates(f.Bytes); err != nil {
				return "", bad
			}
		}
	}
	last := fields[len(fields)-1]
	signers, err := elements(last.Bytes)
	if err != nil || last.Class != asn1.ClassUniversal || last.Tag != asn1.TagSet || len(signers) != 1 {
		return "", bad
	}
	// SignerInfo: version, issuer and serial number, then the signature.
	signer, err := elements(signers[0].Bytes)
	if err != nil || len(signer) < 2 {
		return "", bad
	}
	id, err := elements(signer[1].Bytes)
	if err != nil || len(id) != 2 || id[1].Tag != asn1.TagInteger {
		return "", bad
	}
	for _, c := range certs {
		if bytes.Equal(c.RawIssuer, id[0].FullBytes) && bytes.Equal(c.SerialNumber.Bytes(), bytes.TrimLeft(id[1].Bytes, "\x00")) && c.Subject.CommonName != "" {
			return c.Subject.CommonName, nil
		}
	}
	return "", bad
}

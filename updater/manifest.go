// Package updates defines the stable Snowfall update channel shared by
// the release signer and the native clients.
package updates

import (
	"bytes"
	"crypto/ed25519"
	"crypto/sha256"
	_ "embed"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"strconv"
	"strings"
)

//go:embed VERSION
var version string

//go:embed public-key.txt
var publicKey string

const ManifestName = "Snowfall-update.json"
const MaxManifest = 8192
const MaxAsset = 96 << 20
const domain = "joshua-builds-stuff/snowfall/stable/v1\n"

var Editions = []string{"windows", "mac", "standard", "rune"}
var Names = map[string]string{
	"windows": "Snowfall.exe", "mac": "Snowfall-macOS-arm64.zip",
	"standard": "Snowfall-Omarchy.tar.gz", "rune": "Snowfall-Rune.tar.gz",
}

func Version() string { return strings.TrimSpace(version) }
func PublicKey() (ed25519.PublicKey, error) {
	key, err := base64.StdEncoding.Strict().DecodeString(strings.TrimSpace(publicKey))
	if err != nil || len(key) != ed25519.PublicKeySize || bytes.Equal(key, make([]byte, 32)) {
		return nil, errors.New("no release trust key configured")
	}
	return key, nil
}

// Stable versions use the same three unsigned 16-bit numbers as the PE resource.
func Number(v string) (uint64, error) {
	var n uint64
	parts := strings.Split(v, ".")
	if len(parts) != 3 {
		return 0, errors.New("invalid version")
	}
	for _, s := range parts {
		v, err := strconv.ParseUint(s, 10, 16)
		if err != nil || strconv.FormatUint(v, 10) != s {
			return 0, errors.New("invalid version")
		}
		n = n<<16 | v
	}
	return n, nil
}

type Asset struct {
	Name   string
	Size   int64
	SHA256 string
}
type Release struct {
	Version string
	Assets  []Asset
}
type envelope struct {
	Release   Release
	Signature []byte
}

func Describe(name string, b []byte) Asset {
	return Asset{name, int64(len(b)), fmt.Sprintf("%x", sha256.Sum256(b))}
}
func (r Release) message() ([]byte, error) {
	if _, err := Number(r.Version); err != nil {
		return nil, err
	}
	if len(r.Assets) != len(Editions) {
		return nil, errors.New("incomplete release")
	}
	for i, a := range r.Assets {
		digest, err := hex.DecodeString(a.SHA256)
		if a.Name != Names[Editions[i]] || a.Size <= 0 || a.Size > MaxAsset || err != nil || len(digest) != sha256.Size {
			return nil, errors.New("invalid asset")
		}
	}
	b, err := json.Marshal(r)
	return append([]byte(domain), b...), err
}
func Sign(r Release, key ed25519.PrivateKey) ([]byte, error) {
	msg, err := r.message()
	if err != nil {
		return nil, err
	}
	return json.Marshal(envelope{r, ed25519.Sign(key, msg)})
}
func Verify(data []byte, key ed25519.PublicKey) (Release, error) {
	var env envelope
	if len(data) > MaxManifest || len(key) != ed25519.PublicKeySize || json.Unmarshal(data, &env) != nil {
		return Release{}, errors.New("bad manifest")
	}
	canonical, err := json.Marshal(env)
	if err != nil || !bytes.Equal(data, canonical) {
		return Release{}, errors.New("noncanonical manifest")
	}
	msg, err := env.Release.message()
	if err != nil || !ed25519.Verify(key, msg, env.Signature) {
		return Release{}, errors.New("untrusted release")
	}
	return env.Release, nil
}
func (r Release) Next(current, edition string) (Asset, error) {
	old, err := Number(current)
	if err != nil {
		return Asset{}, err
	}
	next, err := Number(r.Version)
	if err != nil || next <= old {
		return Asset{}, errors.New("no newer stable version")
	}
	for _, a := range r.Assets {
		if a.Name == Names[edition] {
			return a, nil
		}
	}
	return Asset{}, errors.New("unsupported edition")
}

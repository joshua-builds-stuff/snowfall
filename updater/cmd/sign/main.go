// Command sign validates the four native artifacts before signing their
// canonical manifest. No helper accepts a user-selected update URL or key.
package main

import (
	"crypto/ed25519"
	"crypto/rand"
	"encoding/base64"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strings"

	updates "snowfall/update"
)

func main() {
	if err := run(os.Args[1:]); err != nil {
		fmt.Fprintln(os.Stderr, err)
		os.Exit(1)
	}
}
func writeNew(path string, b []byte) error {
	f, err := os.OpenFile(path, os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0600)
	if err != nil {
		return err
	}
	_, err = f.Write(b)
	return errors.Join(err, f.Close())
}
func run(args []string) error {
	if len(args) == 2 && args[0] == "keygen" {
		pub, key, err := ed25519.GenerateKey(rand.Reader)
		if err != nil {
			return err
		}
		if err = writeNew(args[1], []byte(base64.StdEncoding.EncodeToString(key.Seed())+"\n")); err != nil {
			return err
		}
		fmt.Println(base64.StdEncoding.EncodeToString(pub))
		return nil
	}
	check := len(args) == 2 && args[0] == "check"
	if !check && !(len(args) == 3 && args[0] == "sign" && args[2] == "v"+updates.Version()) {
		return errors.New("usage: sign check DIR | sign sign DIR vX.Y.Z (matching VERSION) | sign keygen NEW_PRIVATE_FILE")
	}
	dir := args[1]
	r := updates.Release{Version: updates.Version()}
	for _, sku := range updates.Editions {
		name := updates.Names[sku]
		path := filepath.Join(dir, name)
		info, err := os.Lstat(path)
		if err != nil || !info.Mode().IsRegular() || info.Size() > updates.MaxAsset {
			return fmt.Errorf("missing or oversized %s", name)
		}
		data, err := os.ReadFile(path)
		if err != nil {
			return err
		}
		if _, err = updates.Unpack(sku, r.Version, data); err != nil {
			return fmt.Errorf("%s: %w", name, err)
		}
		r.Assets = append(r.Assets, updates.Describe(name, data))
	}
	var pub ed25519.PublicKey
	var key ed25519.PrivateKey
	var err error
	if check {
		pub, key, err = ed25519.GenerateKey(rand.Reader)
		if err != nil {
			return err
		}
	} else {
		pub, err = updates.PublicKey()
		if err != nil {
			return err
		}
		seed, err := base64.StdEncoding.Strict().DecodeString(strings.TrimSpace(os.Getenv("SNOWFALL_SIGNING_SEED")))
		if err != nil || len(seed) != ed25519.SeedSize {
			return errors.New("missing or invalid signing seed")
		}
		key = ed25519.NewKeyFromSeed(seed)
		if !pub.Equal(key.Public()) {
			return errors.New("signer does not match embedded public key")
		}
	}
	b, err := updates.Sign(r, key)
	if err != nil {
		return err
	}
	if _, err = updates.Verify(b, pub); err != nil {
		return err
	}
	if !check {
		return writeNew(filepath.Join(dir, updates.ManifestName), b)
	}
	fmt.Println("Verified all four native packages and a disposable signature")
	return nil
}

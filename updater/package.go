package updates

import (
	"archive/tar"
	"archive/zip"
	"bytes"
	"compress/gzip"
	"debug/buildinfo"
	"debug/elf"
	"debug/macho"
	"debug/pe"
	"encoding/binary"
	"errors"
	"fmt"
	"io"
	"os"
	"strings"
)

type Files map[string][]byte

const MaxExpanded = 192 << 20
const MaxFile = 64 << 20
const MacHelper = "Contents/Helpers/snowfall-update"
const MacApp = "Contents/MacOS/Snowfall"

// MacTicket is the notarization ticket that `stapler staple` adds to a
// Developer ID build. Ad hoc builds have none.
const MacTicket = "Contents/CodeResources"

var badPackage = errors.New("unexpected Snowfall package contents")

// Exact relative names and executable bits. No archive path or mode is ever
// used directly to create a file.
func Layout(sku string) map[string]bool {
	switch sku {
	case "windows":
		return map[string]bool{"Snowfall.exe": true}
	case "mac":
		return map[string]bool{MacHelper: true, MacApp: true, "Contents/Info.plist": false, "Contents/Resources/Snowfall.icns": false, "Contents/_CodeSignature/CodeResources": false, MacTicket: false}
	case "standard", "rune":
		prefix := "snowfall-"
		if sku == "rune" {
			prefix += "rune-"
		}
		layout := map[string]bool{"snowfall": true, "README.txt": false, ".snowfall-version": false}
		for _, arch := range []string{"x86_64", "aarch64"} {
			layout[prefix+arch] = true
			layout["snowfall-update-"+arch] = true
		}
		return layout
	}
	return nil
}

// Optional reports a Layout entry that a complete package may leave out.
func Optional(sku, name string) bool { return sku == "mac" && name == MacTicket }

func Unpack(sku, v string, b []byte) (Files, error) {
	if len(b) > MaxAsset {
		return nil, badPackage
	}
	files := Files{}
	layout := Layout(sku)
	remaining := int64(MaxExpanded)
	take := func(full string, mode os.FileMode, size int64, r io.Reader) error {
		root := map[string]string{"mac": "Snowfall.app", "standard": "Snowfall-Omarchy", "rune": "Snowfall-Rune"}[sku] + "/"
		if !strings.HasPrefix(full, root) {
			return badPackage
		}
		name := strings.TrimPrefix(full, root)
		if mode.IsDir() && size == 0 && (name == "" || strings.HasSuffix(name, "/")) {
			for k := range layout {
				if strings.HasPrefix(k, name) {
					return nil
				}
			}
		}
		exec, ok := layout[name]
		if !ok || !mode.IsRegular() || (mode&0100 != 0) != exec || size < 1 || size > MaxFile || size > remaining || files[name] != nil {
			return fmt.Errorf("%w: %q", badPackage, name)
		}
		data, err := bounded(r, size)
		if err != nil || int64(len(data)) != size {
			return badPackage
		}
		remaining -= size
		files[name] = data
		return nil
	}
	switch sku {
	case "windows":
		files["Snowfall.exe"] = b
	case "mac":
		z, err := zip.NewReader(bytes.NewReader(b), int64(len(b)))
		if err != nil || len(z.File) > 20 {
			return nil, badPackage
		}
		for _, f := range z.File {
			r, err := f.Open()
			if err != nil {
				return nil, err
			}
			err = take(f.Name, f.Mode(), int64(f.UncompressedSize64), r)
			r.Close()
			if err != nil {
				return nil, err
			}
		}
	case "standard", "rune":
		source := bytes.NewReader(b)
		gz, err := gzip.NewReader(source)
		if err != nil {
			return nil, err
		}
		defer gz.Close()
		gz.Multistream(false)
		stream := &io.LimitedReader{R: gz, N: MaxExpanded + 65536}
		t := tar.NewReader(stream)
		for {
			h, err := t.Next()
			if err == io.EOF {
				break
			}
			if err != nil || (h.Typeflag != tar.TypeReg && h.Typeflag != tar.TypeDir) {
				return nil, badPackage
			}
			if err = take(h.Name, h.FileInfo().Mode(), h.Size, t); err != nil {
				return nil, err
			}
		}
		tail, err := bounded(stream, 65536)
		if err != nil || stream.N == 0 || source.Len() != 0 || len(bytes.Trim(tail, "\x00")) != 0 {
			return nil, badPackage
		}
	default:
		return nil, badPackage
	}
	return files, Validate(files, sku, v)
}

func helper(image []byte, os, arch, sku, v string) bool {
	info, err := buildinfo.Read(bytes.NewReader(image))
	if err != nil || info.Path != "snowfall/update/cmd/update" || !bytes.Contains(image, []byte(publicKey)) || !bytes.Contains(image, []byte(v+"\n")) {
		return false
	}
	settings := map[string]string{}
	for _, s := range info.Settings {
		settings[s.Key] = s.Value
	}
	return settings["GOOS"] == os && settings["GOARCH"] == arch && (os != "linux" || bytes.Contains(image, []byte("snowfall-updater:"+sku)))
}

// Every file belongs to the layout, and every required entry is present.
func complete(files Files, sku string) bool {
	layout := Layout(sku)
	for path := range files {
		if _, ok := layout[path]; !ok {
			return false
		}
	}
	for path := range layout {
		if _, ok := files[path]; !ok && Optional(sku, path) {
			continue
		}
		if len(files[path]) == 0 || len(files[path]) > MaxFile {
			return false
		}
	}
	return len(layout) > 0
}

func Validate(files Files, sku, v string) error {
	if _, err := Number(v); err != nil {
		return err
	}
	if !complete(files, sku) {
		return badPackage
	}
	switch sku {
	case "windows":
		return CheckPE(files["Snowfall.exe"], v)
	case "mac":
		plist := string(files["Contents/Info.plist"])
		for key, value := range map[string]string{"CFBundleIdentifier": "local.snowfall.desktop", "CFBundleExecutable": "Snowfall", "CFBundleShortVersionString": v} {
			needle := "<key>" + key + "</key>"
			if strings.Count(plist, needle) != 1 || !strings.Contains(plist, needle+"<string>"+value+"</string>") {
				return badPackage
			}
		}
		image, err := macho.NewFile(bytes.NewReader(files[MacApp]))
		if err != nil || image.Cpu != macho.CpuArm64 || image.Type != macho.TypeExec || !helper(files[MacHelper], "darwin", "arm64", sku, v) {
			return badPackage
		}
	case "standard", "rune":
		if string(files[".snowfall-version"]) != sku+" "+v+"\n" {
			return badPackage
		}
		prefix := "snowfall-"
		if sku == "rune" {
			prefix += "rune-"
		}
		for a, machine := range map[string]elf.Machine{"x86_64": elf.EM_X86_64, "aarch64": elf.EM_AARCH64} {
			arch := map[string]string{"x86_64": "amd64", "aarch64": "arm64"}[a]
			b := files[prefix+a]
			image, err := elf.NewFile(bytes.NewReader(b))
			if err != nil || image.Machine != machine || image.Class != elf.ELFCLASS64 || image.Data != elf.ELFDATA2LSB || (image.Type != elf.ET_DYN && image.Type != elf.ET_EXEC) ||
				!bytes.Contains(b, []byte("snowfall-client:"+sku)) || !bytes.Contains(files["snowfall"], []byte("./"+prefix+a)) ||
				!helper(files["snowfall-update-"+a], "linux", arch, sku, v) {
				return badPackage
			}
		}
	}
	return nil
}
func CheckPE(data []byte, v string) error {
	n, err := Number(v)
	if err != nil {
		return err
	}
	p, err := pe.NewFile(bytes.NewReader(data))
	if err != nil || p.Machine != pe.IMAGE_FILE_MACHINE_AMD64 || p.Section(".rsrc") == nil {
		return badPackage
	}
	h, ok := p.OptionalHeader.(*pe.OptionalHeader64)
	if !ok || h.Subsystem != pe.IMAGE_SUBSYSTEM_WINDOWS_GUI {
		return badPackage
	}
	// An Authenticode signature is allowed here. The Windows helper decides
	// whether its publisher is acceptable before it replaces anything.
	if _, err := certificates(data, p, h); err != nil {
		return badPackage
	}
	// Locate actual VERSIONINFO and RCDATA resources, without loading code.
	res, err := p.Section(".rsrc").Data()
	if err != nil {
		return badPackage
	}
	ver := resource(res, p.Section(".rsrc").VirtualAddress, 16, 1)
	exe := resource(res, p.Section(".rsrc").VirtualAddress, 10, 102)
	var fixed bytes.Buffer
	for _, word := range []uint32{0xfeef04bd, 0x10000, uint32(n >> 16), uint32(n << 16), uint32(n >> 16), uint32(n << 16)} {
		binary.Write(&fixed, binary.LittleEndian, word)
	}
	if !bytes.Contains(ver, fixed.Bytes()) || !bytes.Contains(ver, []byte("S\x00n\x00o\x00w\x00f\x00a\x00l\x00l\x00.\x00e\x00x\x00e\x00")) || !helper(exe, "windows", "amd64", "windows", v) {
		return badPackage
	}
	return nil
}

// Signature returns the PKCS #7 blob of an embedded Authenticode signature,
// or nil for an x64 image without a certificate table. It checks structure
// only. It does not verify the signature.
func Signature(data []byte) ([]byte, error) {
	p, err := pe.NewFile(bytes.NewReader(data))
	if err != nil {
		return nil, badPackage
	}
	h, ok := p.OptionalHeader.(*pe.OptionalHeader64)
	if !ok || p.Machine != pe.IMAGE_FILE_MACHINE_AMD64 {
		return nil, badPackage
	}
	return certificates(data, p, h)
}

// The certificate table sits outside every section, at the very end of the
// file, so the signed bytes cannot hide data after it. Accept exactly one
// PKCS #7 entry of the kind signtool and SignPath write.
func certificates(data []byte, p *pe.File, h *pe.OptionalHeader64) ([]byte, error) {
	if h.NumberOfRvaAndSizes <= pe.IMAGE_DIRECTORY_ENTRY_SECURITY {
		return nil, badPackage
	}
	dir := h.DataDirectory[pe.IMAGE_DIRECTORY_ENTRY_SECURITY]
	if dir == (pe.DataDirectory{}) {
		return nil, nil
	}
	start, size, total := uint64(dir.VirtualAddress), uint64(dir.Size), uint64(len(data))
	if start%8 != 0 || size < 16 || start+size != total {
		return nil, badPackage
	}
	for _, s := range p.Sections {
		if uint64(s.Offset)+uint64(s.Size) > start {
			return nil, badPackage
		}
	}
	entry := data[start:]
	length := uint64(binary.LittleEndian.Uint32(entry))
	const revision2, pkcsSignedData = 0x0200, 0x0002
	if length <= 8 || (length+7)&^7 != size || binary.LittleEndian.Uint16(entry[4:]) != revision2 ||
		binary.LittleEndian.Uint16(entry[6:]) != pkcsSignedData {
		return nil, badPackage
	}
	return entry[8:length], nil
}

func resource(b []byte, base uint32, kind, id int) []byte {
	u16 := func(i int) int { return int(binary.LittleEndian.Uint16(b[i:])) }
	u32 := func(i int) int { return int(binary.LittleEndian.Uint32(b[i:])) }
	off := 0
	for level, want := range []int{kind, id, -1} {
		if off+16 > len(b) {
			return nil
		}
		count := u16(off+12) + u16(off+14)
		start := off + 16
		if start+8*count > len(b) || (level == 2 && count != 1) {
			return nil
		}
		off = -1
		for j := start; j < start+8*count; j += 8 {
			if want < 0 || u32(j) == want {
				ptr := u32(j + 4)
				if (ptr>>31 == 1) != (level < 2) {
					return nil
				}
				off = ptr & 0x7fffffff
				break
			}
		}
		if off < 0 {
			return nil
		}
	}
	if off+16 > len(b) {
		return nil
	}
	start, size := u32(off)-int(base), u32(off+4)
	if start < 0 || start+size > len(b) {
		return nil
	}
	return b[start : start+size]
}

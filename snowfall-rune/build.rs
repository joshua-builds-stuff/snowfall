// Give the Windows executable the same product name and version as every
// other Snowfall binary of a release. Code signing reads these fields, and
// so does the Details tab in File Explorer. Other systems need nothing here.
fn main() {
    println!("cargo:rerun-if-changed=build.rs");
    #[cfg(windows)]
    if std::env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("windows") {
        // The file and product versions come from the package version.
        winresource::WindowsResource::new()
            .set("ProductName", "Snowfall")
            .set("FileDescription", "Snowfall Rune GPU desktop snow")
            .set("CompanyName", "Joshua Gardiner")
            .set("LegalCopyright", "Copyright (c) 2026 Joshua Gardiner")
            .set("InternalName", "snowfall-rune")
            .set("OriginalFilename", "Snowfall-Rune-Windows-x64.exe")
            .compile()
            .expect("embed the Windows version resource");
    }
}

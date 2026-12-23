//! Embeds the app icon and version info into the Windows executable. The UI locale files are
//! checked by the build script of `crates/guard-core`, which every build goes through.
fn main() {
    println!("cargo:rerun-if-changed=icons/icon.ico");
    if std::env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("windows") {
        let mut res = winresource::WindowsResource::new();
        res.set_icon("icons/icon.ico");
        res.set("ProductName", "WWM Patch Guard");
        res.set("FileDescription", "WWM Patch Guard");
        res.compile().expect("embed Windows resources");
    }
}

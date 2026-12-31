//! Checks the UI locale files (`app/locales/*.json`) against each other and against the code of
//! every crate in the workspace. It lives here because every build, desktop or Android, goes
//! through this crate.
mod locales;

use std::fs;
use std::path::{Path, PathBuf};

/// The workspace root (`app/`), seen from this crate.
const ROOT: &str = "../..";

fn main() {
    let locales = Path::new(ROOT).join("locales");
    println!("cargo:rerun-if-changed=build");
    println!("cargo:rerun-if-changed={}", locales.display());
    let load = |name: &str| -> locales::Table {
        let path = locales.join(format!("{name}.json"));
        let text = fs::read_to_string(&path).unwrap_or_else(|e| panic!("{}: {e}", path.display()));
        serde_json::from_str(&text)
            .unwrap_or_else(|e| panic!("{}: JSON tidak valid: {e}", path.display()))
    };
    let (id, en) = (load("id"), load("en"));

    let mut files = Vec::new();
    // The folder itself too, or a newly added crate would go unchecked until another change.
    println!("cargo:rerun-if-changed={}", Path::new(ROOT).join("crates").display());
    for dir in source_dirs() {
        println!("cargo:rerun-if-changed={}", dir.display());
        rs_files(&dir, &mut files);
    }
    let sources: Vec<(String, String)> = files
        .iter()
        .map(|p| {
            let shown = p.strip_prefix(ROOT).unwrap_or(p).display().to_string();
            (shown, fs::read_to_string(p).unwrap_or_default())
        })
        .collect();

    let found = locales::check(&id, &en, &sources);
    for k in &found.unused {
        println!("cargo:warning=locales: key \"{k}\" tidak dipakai di kode");
    }
    if !found.errors.is_empty() {
        panic!("pemeriksaan locale gagal:\n  {}", found.errors.join("\n  "));
    }
}

/// `app/src` and the `src` folder of every crate under `app/crates`.
fn source_dirs() -> Vec<PathBuf> {
    let root = Path::new(ROOT);
    let mut out = vec![root.join("src")];
    for e in fs::read_dir(root.join("crates")).into_iter().flatten().flatten() {
        let src = e.path().join("src");
        if src.is_dir() {
            out.push(src);
        }
    }
    out.sort();
    out
}

fn rs_files(dir: &Path, out: &mut Vec<PathBuf>) {
    let Ok(rd) = fs::read_dir(dir) else { return };
    for e in rd.flatten() {
        let p = e.path();
        if p.is_dir() {
            rs_files(&p, out);
        } else if p.extension().is_some_and(|x| x == "rs") {
            out.push(p);
        }
    }
}

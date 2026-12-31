//! On-disk state in one data folder (Windows: `%LOCALAPPDATA%\com.oratakashi.wwm\`) — never inside the game folder,
//! because NetEase's patcher deletes files it does not know there.
//!
//! ```text
//! config.json      folders to guard + switches
//! history.json     what the guard did (shown on the History page)
//! state.json       which build is cached per file, which original each path had
//! hashes.json      sha256 per file + the size/times it was computed for (skip re-hashing)
//! patched/<sha>    cached patched builds, content-addressed
//! originals/<sha>  files the guard replaced, content-addressed (for "restore original")
//! updates/         a downloaded, signed Patch Guard update (desktop only, see `update.rs`)
//! ```
use crate::i18n::Lang;
use crate::model::{FileEntry, LogLine, Profile};
use serde::{Deserialize, Serialize, de::DeserializeOwned};
use sha2::{Digest, Sha256};
use std::collections::BTreeMap;
use std::fs;
use std::io::{self, Read, Write};
use std::path::{Path, PathBuf};

#[derive(Serialize, Deserialize, Clone, PartialEq, Eq, Debug)]
pub struct GuardDir {
    pub profile: Profile,
    pub path: PathBuf,
}

fn yes() -> bool {
    true
}

#[derive(Serialize, Deserialize, Clone, Debug)]
pub struct Config {
    #[serde(default)]
    pub dirs: Vec<GuardDir>,
    /// Install a newer translation build when one is published for the same game files.
    #[serde(default = "yes")]
    pub auto_update: bool,
    #[serde(default)]
    pub paused: bool,
    /// Download new Patch Guard versions in the background and offer to restart.
    #[serde(default = "yes")]
    pub auto_update_app: bool,
    /// Install a downloaded update on quit / the next start without asking. Off by default:
    /// otherwise only "Restart sekarang" (window or tray) installs it.
    #[serde(default)]
    pub auto_install_app: bool,
    /// UI language; a config from before v0.6 has none and gets Indonesian.
    #[serde(default)]
    pub language: Lang,
}

impl Default for Config {
    fn default() -> Self {
        Config {
            dirs: Vec::new(),
            auto_update: true,
            paused: false,
            auto_update_app: true,
            auto_install_app: false,
            language: Lang::Id,
        }
    }
}

#[derive(Serialize, Deserialize, Clone, Default, Debug)]
pub struct State {
    /// `"<profile>/<file name>"` -> the build whose patched file sits in `patched/`.
    #[serde(default)]
    pub entries: BTreeMap<String, FileEntry>,
    /// Full path of a guarded file -> sha256 of the last non-patched content replaced there.
    #[serde(default)]
    pub backups: BTreeMap<String, String>,
    /// Full path of a guarded file -> sha256 of the patched build last put (or found) there.
    /// Tells "an older build of ours" apart from a file the guard knows nothing about.
    #[serde(default)]
    pub installed: BTreeMap<String, String>,
    /// Profile key -> signing time (unix secs) of the newest release manifest used. Never
    /// goes down, so an older signed manifest is refused (anti-rollback).
    #[serde(default)]
    pub manifest_signed_at: BTreeMap<String, u64>,
}

/// A file's sha256 as last computed, and the metadata it was computed for. Kept in
/// `hashes.json`, so a start (autostart at login) does not re-read every 50–85 MB file.
#[derive(Serialize, Deserialize, Clone, PartialEq, Eq, Debug)]
pub struct HashEntry {
    pub len: u64,
    /// Last write / creation time, nanoseconds since the Unix epoch (negative before it). The
    /// creation time changes when a file is replaced by a rename, even if the size and write
    /// time stay the same.
    pub modified: Option<i128>,
    pub created: Option<i128>,
    /// Inode change time, same unit. Only Unix has it; Windows leaves it out of the file.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub changed: Option<i128>,
    pub sha256: String,
}

impl HashEntry {
    /// Whether `other` was computed for a file with the same size and times.
    pub fn matches(&self, other: &HashEntry) -> bool {
        (self.len, self.modified, self.created, self.changed)
            == (other.len, other.modified, other.created, other.changed)
    }
}

/// Full path -> [`HashEntry`].
pub type HashCache = BTreeMap<String, HashEntry>;

pub fn entry_key(profile: Profile, name: &str) -> String {
    format!("{}/{}", profile.key(), name)
}

#[derive(Clone, Debug)]
pub struct Store {
    base: PathBuf,
}

impl Store {
    pub fn new(base: impl Into<PathBuf>) -> io::Result<Store> {
        let base = base.into();
        fs::create_dir_all(base.join("patched"))?;
        fs::create_dir_all(base.join("originals"))?;
        Ok(Store { base })
    }

    /// The data folder itself.
    pub fn base(&self) -> &Path {
        &self.base
    }

    pub fn patched_path(&self, sha: &str) -> PathBuf {
        self.base.join("patched").join(sha)
    }

    pub fn original_path(&self, sha: &str) -> PathBuf {
        self.base.join("originals").join(sha)
    }

    /// Scratch path for a download in progress.
    pub fn download_path(&self, sha: &str) -> PathBuf {
        self.base.join("patched").join(format!("{sha}.part"))
    }

    /// Downloaded release zip, kept only for the check pass that needed it.
    pub fn archive_path(&self, sha: &str) -> PathBuf {
        self.base.join("archives").join(format!("{sha}.zip"))
    }

    /// Drop every downloaded release zip: what they held is in `patched/` by now.
    pub fn clear_archives(&self) {
        let _ = fs::remove_dir_all(self.base.join("archives"));
    }

    pub fn load_config(&self) -> Config {
        self.load("config.json")
    }

    /// Like [`load_config`](Self::load_config), plus `Some` when `config.json` exists but
    /// cannot be parsed (the defaults are used until the next save): where its copy was kept,
    /// or why the copy could not be written.
    pub fn load_config_checked(&self) -> (Config, Option<io::Result<PathBuf>>) {
        self.load_checked("config.json")
    }

    pub fn save_config(&self, c: &Config) -> io::Result<()> {
        self.save("config.json", c)
    }

    /// Entries whose hashes are not plain sha256 are dropped: those hashes are used as file
    /// names under `patched/` and `originals/`.
    pub fn load_state(&self) -> State {
        let mut s: State = self.load("state.json");
        s.entries
            .retain(|_, e| is_sha256_hex(&e.original_sha256) && is_sha256_hex(&e.patched_sha256));
        s.backups.retain(|_, sha| is_sha256_hex(sha));
        s.installed.retain(|_, sha| is_sha256_hex(sha));
        s
    }

    pub fn save_state(&self, s: &State) -> io::Result<()> {
        self.save("state.json", s)
    }

    /// Entries with a hash that is not plain sha256 are dropped.
    pub fn load_hashes(&self) -> HashCache {
        let mut h: HashCache = self.load("hashes.json");
        h.retain(|_, e| is_sha256_hex(&e.sha256));
        h
    }

    pub fn save_hashes(&self, h: &HashCache) -> io::Result<()> {
        self.save("hashes.json", h)
    }

    pub fn load_history(&self) -> Vec<LogLine> {
        self.load("history.json")
    }

    pub fn save_history(&self, log: &[LogLine]) -> io::Result<()> {
        self.save_with("history.json", &log, false)
    }

    /// Drop cached files nothing in `state` refers to any more.
    pub fn prune(&self, state: &State) {
        let keep_patched: Vec<&str> =
            state.entries.values().map(|e| e.patched_sha256.as_str()).collect();
        let keep_orig: Vec<&str> = state.backups.values().map(String::as_str).collect();
        for (dir, keep) in [("patched", keep_patched), ("originals", keep_orig)] {
            let Ok(rd) = fs::read_dir(self.base.join(dir)) else { continue };
            for f in rd.flatten() {
                let name = f.file_name().to_string_lossy().into_owned();
                if !keep.contains(&name.as_str()) {
                    let _ = fs::remove_file(f.path());
                }
            }
        }
    }

    fn load<T: DeserializeOwned + Default>(&self, name: &str) -> T {
        self.load_checked(name).0
    }

    /// A missing file gives the defaults. A file that exists but does not parse gives them
    /// too, and is first copied to `<name>.bad`: the next save replaces it, and what it held
    /// must not be lost without a trace. Then the second value is `Some` — the copy's path, or
    /// the error that kept it from being written (the broken file is reported either way).
    fn load_checked<T: DeserializeOwned + Default>(
        &self,
        name: &str,
    ) -> (T, Option<io::Result<PathBuf>>) {
        let path = self.base.join(name);
        let Ok(bytes) = fs::read(&path) else { return (T::default(), None) };
        match serde_json::from_slice(&bytes) {
            Ok(v) => (v, None),
            Err(_) => {
                let bad = self.base.join(format!("{name}.bad"));
                (T::default(), Some(fs::write(&bad, &bytes).map(|()| bad)))
            }
        }
    }

    /// Write through a temp file that is flushed to disk before the rename, so a power cut
    /// leaves the old file or the new one, never an empty one.
    fn save<T: Serialize>(&self, name: &str, v: &T) -> io::Result<()> {
        self.save_with(name, v, true)
    }

    /// Another file of the data folder, written like the state.
    pub fn save_json<T: Serialize>(&self, name: &str, v: &T) -> io::Result<()> {
        self.save_with(name, v, true)
    }

    /// `durable`: flush to disk before the rename. History skips it: losing the last lines in
    /// a power cut is fine, and an fsync can stall for seconds on a disk busy with game files.
    fn save_with<T: Serialize>(&self, name: &str, v: &T, durable: bool) -> io::Result<()> {
        let dest = self.base.join(name);
        let tmp = self.base.join(format!("{name}.tmp"));
        let data = serde_json::to_vec_pretty(v).map_err(io::Error::other)?;
        let mut f = fs::File::create(&tmp)?;
        f.write_all(&data)?;
        if durable {
            f.sync_all()?;
        }
        drop(f);
        fs::rename(&tmp, &dest)
    }
}

pub fn sha256_file(path: &Path) -> io::Result<String> {
    let mut f = fs::File::open(path)?;
    let mut h = Sha256::new();
    let mut buf = vec![0u8; 4 << 20];
    loop {
        let n = f.read(&mut buf)?;
        if n == 0 {
            break;
        }
        h.update(&buf[..n]);
    }
    Ok(hex(&h.finalize()))
}

/// sha256 of bytes already in memory, as lowercase hex.
pub fn sha256_bytes(data: &[u8]) -> String {
    hex(&Sha256::digest(data))
}

/// A writer that hashes what goes through it, so a download or an extraction needs no second
/// read of the finished file to know its sha256.
pub struct HashingWriter<W: Write> {
    inner: W,
    hash: Sha256,
}

impl<W: Write> HashingWriter<W> {
    pub fn new(inner: W) -> Self {
        HashingWriter { inner, hash: Sha256::new() }
    }

    /// sha256 (lowercase hex) of everything written successfully so far.
    pub fn finish(self) -> String {
        hex(&self.hash.finalize())
    }
}

impl<W: Write> Write for HashingWriter<W> {
    fn write(&mut self, buf: &[u8]) -> io::Result<usize> {
        let n = self.inner.write(buf)?;
        self.hash.update(&buf[..n]);
        Ok(n)
    }

    fn flush(&mut self) -> io::Result<()> {
        self.inner.flush()
    }
}

fn hex(digest: &[u8]) -> String {
    digest.iter().map(|b| format!("{b:02x}")).collect()
}

/// A sha256 as this app writes it: 64 lowercase hex digits. Hashes from the manifest and from
/// `state.json` become file names under the data folder, so nothing else is accepted.
pub fn is_sha256_hex(s: &str) -> bool {
    s.len() == 64 && s.bytes().all(|b| matches!(b, b'0'..=b'9' | b'a'..=b'f'))
}

/// [`copy_atomic`] for a cached original: `dest` is replaced only by a copy that hashes to `sha`,
/// with the data on disk before the rename. `false`: the copy held something else and `dest` is
/// as it was (folders with the same original share it). Not for game files, the flush can stall
/// for seconds.
pub fn copy_durable(src: &Path, dest: &Path, sha: &str) -> io::Result<bool> {
    let tmp = temp_path(dest);
    let res = fs::File::create(&tmp).and_then(|mut out| {
        io::copy(&mut fs::File::open(src)?, &mut out)?;
        out.sync_all()?;
        drop(out);
        if sha256_file(&tmp)? != sha {
            return Ok(false);
        }
        fs::rename(&tmp, dest).map(|()| true)
    });
    if !matches!(res, Ok(true)) {
        let _ = fs::remove_file(&tmp);
    }
    res
}

/// The temp file [`copy_atomic`] writes next to `dest`: `.<name>.wwmpg-tmp`.
pub fn temp_path(dest: &Path) -> PathBuf {
    let name = dest.file_name().unwrap_or_default().to_string_lossy();
    dest.with_file_name(format!(".{name}.wwmpg-tmp"))
}

/// Copy `src` over `dest` through a temp file in `dest`'s folder, so a reader never sees a
/// half-written file. Fails (leaving `dest` untouched) while another process holds `dest`
/// open without delete sharing — the caller retries later.
pub fn copy_atomic(src: &Path, dest: &Path) -> io::Result<()> {
    let tmp = temp_path(dest);
    let res = copy_shared(src, &tmp).and_then(|()| fs::rename(&tmp, dest));
    if res.is_err() {
        let _ = fs::remove_file(&tmp);
    }
    res
}

#[cfg(not(unix))]
fn copy_shared(src: &Path, dest: &Path) -> io::Result<()> {
    fs::copy(src, dest).map(|_| ())
}

/// On Android the game runs as another user, and our own files are private to us. The folder
/// decides who gets here.
#[cfg(unix)]
fn copy_shared(src: &Path, dest: &Path) -> io::Result<()> {
    use std::os::unix::fs::PermissionsExt;
    // Not `fs::copy`: it changes the mode as well, which the shared storage of Android 7-9
    // refuses to an app.
    let mut out = fs::File::create(dest)?;
    io::copy(&mut fs::File::open(src)?, &mut out)?;
    match out.set_permissions(fs::Permissions::from_mode(0o666)) {
        // That storage opens every file to the game's group by itself.
        Err(_) if out.metadata()?.permissions().mode() & 0o060 == 0o060 => Ok(()),
        r => r,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn config_without_language_is_indonesian_and_english_is_kept() {
        let c: Config = serde_json::from_str(r#"{"dirs": [], "paused": false}"#).unwrap();
        assert_eq!(c.language, Lang::Id);
        assert!(c.auto_update && c.auto_update_app);
        assert!(!c.auto_install_app, "installing without asking is opt-in");
        let tmp = tempfile::tempdir().unwrap();
        let s = Store::new(tmp.path()).unwrap();
        s.save_config(&Config { language: Lang::En, ..Config::default() }).unwrap();
        assert_eq!(s.load_config().language, Lang::En);
    }

    #[test]
    fn a_broken_config_is_kept_aside_not_lost() {
        let tmp = tempfile::tempdir().unwrap();
        let s = Store::new(tmp.path()).unwrap();
        assert!(s.load_config_checked().1.is_none(), "no file is not an error");
        fs::write(tmp.path().join("config.json"), b"{\"dirs\": [ broken").unwrap();
        let (c, bad) = s.load_config_checked();
        assert!(c.dirs.is_empty());
        let bad = bad.expect("broken config reported").expect("copy written");
        assert_eq!(fs::read(&bad).unwrap(), b"{\"dirs\": [ broken");
        // Saving the defaults replaces config.json; the copy stays.
        s.save_config(&c).unwrap();
        assert!(s.load_config_checked().1.is_none());
        assert!(bad.is_file());
        assert!(!tmp.path().join("config.json.tmp").exists());
    }

    #[test]
    fn a_broken_config_is_reported_even_when_its_copy_fails() {
        let tmp = tempfile::tempdir().unwrap();
        let s = Store::new(tmp.path()).unwrap();
        fs::write(tmp.path().join("config.json"), b"not json").unwrap();
        // A folder where the copy would go: it cannot be written.
        fs::create_dir(tmp.path().join("config.json.bad")).unwrap();
        let (_, bad) = s.load_config_checked();
        assert!(bad.expect("broken config reported").is_err());
    }

    fn entry(o: &str, p: &str) -> FileEntry {
        FileEntry {
            name: "f".into(),
            original_sha256: o.into(),
            original_size: 1,
            patched_sha256: p.into(),
            patched_size: 1,
        }
    }

    #[test]
    fn hashes_that_are_not_sha256_are_dropped_on_load() {
        let tmp = tempfile::tempdir().unwrap();
        let s = Store::new(tmp.path()).unwrap();
        let (a, b) = ("a".repeat(64), "b".repeat(64));
        let mut st = State::default();
        st.entries.insert("good".into(), entry(&a, &b));
        st.entries.insert("bad".into(), entry(&a, "../../config.json"));
        st.backups.insert("good".into(), a.clone());
        st.backups.insert("bad".into(), "..".into());
        st.installed.insert("bad".into(), "A".repeat(64));
        s.save_state(&st).unwrap();
        let st = s.load_state();
        assert_eq!(st.entries.keys().collect::<Vec<_>>(), ["good"]);
        assert_eq!(st.backups.keys().collect::<Vec<_>>(), ["good"]);
        assert!(st.installed.is_empty());
    }

    #[test]
    fn pruning_keeps_only_what_the_state_names() {
        let tmp = tempfile::tempdir().unwrap();
        let s = Store::new(tmp.path()).unwrap();
        let (a, b, old) = ("a".repeat(64), "b".repeat(64), "c".repeat(64));
        for p in
            [s.patched_path(&b), s.patched_path(&old), s.original_path(&a), s.original_path(&old)]
        {
            fs::write(p, b"x").unwrap();
        }
        let mut st = State::default();
        st.entries.insert("e".into(), entry(&a, &b));
        st.backups.insert("p".into(), a.clone());
        s.prune(&st);
        assert!(s.patched_path(&b).is_file() && s.original_path(&a).is_file());
        assert!(!s.patched_path(&old).exists() && !s.original_path(&old).exists());
    }

    #[test]
    fn a_failed_copy_leaves_the_file_and_no_temp() {
        let tmp = tempfile::tempdir().unwrap();
        let dest = tmp.path().join("translate_words_map_en");
        fs::write(&dest, b"game file").unwrap();
        assert!(copy_atomic(&tmp.path().join("missing"), &dest).is_err());
        assert_eq!(fs::read(&dest).unwrap(), b"game file");
        assert_eq!(temp_path(&dest), tmp.path().join(".translate_words_map_en.wwmpg-tmp"));
        assert!(!temp_path(&dest).exists());
        let src = tmp.path().join("src");
        fs::write(&src, b"patched").unwrap();
        #[cfg(unix)]
        fs::set_permissions(&src, std::os::unix::fs::PermissionsExt::from_mode(0o600)).unwrap();
        copy_atomic(&src, &dest).unwrap();
        #[cfg(unix)]
        assert_eq!(
            std::os::unix::fs::PermissionsExt::mode(&fs::metadata(&dest).unwrap().permissions())
                & 0o777,
            0o666
        );
        assert_eq!(fs::read(&dest).unwrap(), b"patched");
        assert!(!temp_path(&dest).exists());
    }

    #[test]
    fn hashes_agree_however_they_are_computed() {
        const ABC: &str = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        let tmp = tempfile::tempdir().unwrap();
        let f = tmp.path().join("f");
        let mut w = HashingWriter::new(fs::File::create(&f).unwrap());
        w.write_all(b"a").unwrap();
        w.write_all(b"bc").unwrap();
        assert_eq!(w.finish(), ABC);
        assert_eq!(sha256_file(&f).unwrap(), ABC);
        assert_eq!(sha256_bytes(b"abc"), ABC);
        assert!(is_sha256_hex(ABC));
        assert!(
            !is_sha256_hex(&ABC.to_uppercase()) && !is_sha256_hex(&ABC[1..]) && !is_sha256_hex("")
        );
    }

    /// `hashes.json` of the PC app must stay as it is: no new field, old files still load.
    #[test]
    fn the_change_time_is_optional_in_the_saved_hashes() {
        let old = r#"{"len":1,"modified":2,"created":3,"sha256":"x"}"#;
        let e: HashEntry = serde_json::from_str(old).unwrap();
        assert_eq!(e.changed, None);
        assert_eq!(serde_json::to_string(&e).unwrap(), old);
        let unix = HashEntry { created: None, changed: Some(4), ..e };
        let back: HashEntry = serde_json::from_str(&serde_json::to_string(&unix).unwrap()).unwrap();
        assert_eq!(back, unix);
    }

    #[test]
    fn a_saved_hash_counts_only_for_the_same_size_and_times() {
        let e = HashEntry {
            len: 1,
            modified: Some(2),
            created: Some(3),
            changed: Some(4),
            sha256: "x".into(),
        };
        assert!(
            e.matches(&HashEntry { sha256: String::new(), ..e.clone() }),
            "the hash is not compared"
        );
        assert!(!e.matches(&HashEntry { len: 9, ..e.clone() }));
        assert!(!e.matches(&HashEntry { modified: Some(9), ..e.clone() }));
        assert!(!e.matches(&HashEntry { created: None, ..e.clone() }));
        assert!(!e.matches(&HashEntry { changed: Some(9), ..e.clone() }));
    }
}

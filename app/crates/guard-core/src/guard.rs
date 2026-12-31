//! The decision logic: given the hash of an installed locale file, what may be done to it.
//!
//! | installed file is…                         | action                                   |
//! |--------------------------------------------|------------------------------------------|
//! | the cached patched build                   | nothing (or install a newer translation) |
//! | the original that build was made from      | reinstall from cache ("restored")        |
//! | the original of the latest release         | download, verify, install                |
//! | anything else                              | leave it alone, wait for a release       |
//!
//! `original_sha256` in the release manifest is the only proof that a build belongs to a
//! given game file, so nothing is ever installed over a file whose hash is unknown —
//! except on an explicit, user-confirmed force install.
use crate::host::Host;
use crate::i18n::{self, Lang};
use crate::model::{
    Client, DirReport, Event, FileEntry, FileReport, Manifest, Profile, Stage, Status, percent,
};
use crate::remote::{Remote, extract};
use crate::store::{
    Config, GuardDir, HashCache, HashEntry, State, Store, copy_atomic, copy_durable, entry_key,
    sha256_file, temp_path,
};
use std::collections::{HashMap, HashSet};
use std::fs;
use std::io;
use std::path::{Path, PathBuf};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

/// How often to look for a newer translation while everything is patched.
const UPDATE_TTL: Duration = Duration::from_secs(6 * 3600);
/// How often to look for a matching release while a file is unknown.
const UNKNOWN_TTL: Duration = Duration::from_secs(10 * 60);
/// A failed manifest fetch (offline, release mid-update) is retried this soon, whatever the
/// TTL of a good one.
const ERROR_TTL: Duration = Duration::from_secs(60);
/// A file modified more recently than this may still be mid-write by the patcher.
const SETTLE: Duration = Duration::from_secs(2);
/// A failed manifest fetch is retried after `error_ttl`, then twice as long each time it fails
/// again, up to this (offline for hours = one attempt every 10 min, not every minute).
const ERROR_TTL_MAX: Duration = Duration::from_secs(10 * 60);
/// A game file the game or patcher keeps open is retried after this, doubling while it stays
/// locked...
const LOCKED_RETRY: Duration = Duration::from_secs(5);
/// ...up to this. Nothing is copied while it is locked.
const LOCKED_RETRY_MAX: Duration = Duration::from_secs(5 * 60);

#[derive(Clone, Copy, Default, Debug)]
pub struct Opts {
    pub paused: bool,
    pub auto_update: bool,
    /// Ignore the cached release manifest (the user pressed "check now").
    pub force_remote: bool,
}

/// See [`Guard::record`]. Both are sha256.
#[derive(Clone, PartialEq, Eq, Default, Debug)]
pub struct FileRecord {
    /// The patched build last put (or found) there.
    pub installed: Option<String>,
    /// The original it replaced.
    pub backup: Option<String>,
}

type Outcome = (Status, String, Option<Event>);

/// Gets every stage of a download / install as it happens (the "Aktivitas" card).
pub type OnProgress = Box<dyn FnMut(Profile, &Stage)>;

pub struct Guard<R: Remote> {
    store: Store,
    pub(crate) remote: R,
    host: Box<dyn Host>,
    state: State,
    dirty: bool,
    /// sha256 per path (`hashes.json`), so neither a poll nor a restart re-reads a file whose
    /// size and times did not change.
    hashes: HashCache,
    hashes_dirty: bool,
    /// Path -> sha256 of what the guard last wrote there. A file with exactly that content is
    /// complete, so it needs no time to settle.
    wrote: HashMap<String, String>,
    /// The file being checked changed between its hash and the write that was about to happen.
    replaced: bool,
    /// The last manifest fetch per profile, when it happened, and the language a failure was
    /// phrased in (a failure is not reused after a language switch).
    manifests: HashMap<Profile, (Instant, Result<Manifest, String>, Lang)>,
    /// Failed manifest fetches in a row per profile (the retry backs off).
    manifest_failures: HashMap<Profile, u32>,
    /// A game file was locked in this pass / in this many passes in a row.
    locked_now: bool,
    locked_streak: u32,
    pub(crate) settle: Duration,
    pub(crate) error_ttl: Duration,
    progress: Option<OnProgress>,
    /// Profiles that reported a stage in this pass, and the outcome each ends the pass with.
    touched: HashSet<Profile>,
    outcome: HashMap<Profile, Stage>,
}

impl<R: Remote> Guard<R> {
    pub fn new(store: Store, remote: R, host: impl Host + 'static) -> Guard<R> {
        let state = store.load_state();
        let hashes = store.load_hashes();
        Guard {
            store,
            remote,
            host: Box::new(host),
            state,
            dirty: false,
            hashes,
            hashes_dirty: false,
            wrote: HashMap::new(),
            replaced: false,
            manifests: HashMap::new(),
            manifest_failures: HashMap::new(),
            locked_now: false,
            locked_streak: 0,
            settle: SETTLE,
            error_ttl: ERROR_TTL,
            progress: None,
            touched: HashSet::new(),
            outcome: HashMap::new(),
        }
    }

    /// Report every download / install stage to `f` while a pass runs. A pass that only
    /// looks at files reports nothing.
    pub fn on_progress(&mut self, f: impl FnMut(Profile, &Stage) + 'static) {
        self.progress = Some(Box::new(f));
    }

    pub fn remote(&self) -> &R {
        &self.remote
    }

    /// Leave a file alone for this long after it was last written (default 2 s).
    pub fn set_settle(&mut self, settle: Duration) {
        self.settle = settle;
    }

    /// What the guard remembers about the game file at `path`.
    pub fn record(&self, path: &Path) -> FileRecord {
        let key = path_key(path);
        FileRecord {
            installed: self.state.installed.get(&key).cloned(),
            backup: self.state.backups.get(&key).cloned(),
        }
    }

    fn report(&mut self, profile: Profile, stage: Stage) {
        self.touched.insert(profile);
        if let Some(f) = self.progress.as_mut() {
            f(profile, &stage);
        }
    }

    /// Record how this pass ends for `profile`: a failure wins over a file still waiting,
    /// which wins over done. Reported once the pass is over.
    fn finish(&mut self, profile: Profile, stage: Stage) {
        let rank = |s: &Stage| match s {
            Stage::Failed { .. } => 3,
            Stage::Waiting => 2,
            _ => 1,
        };
        if self.outcome.get(&profile).is_none_or(|old| rank(&stage) >= rank(old)) {
            self.outcome.insert(profile, stage);
        }
    }

    /// Check every guarded file once. `force_dir`: install the latest release into that
    /// folder even over files whose hash is unknown.
    pub fn check_all(
        &mut self,
        cfg: &Config,
        mut opts: Opts,
        force_dir: Option<&Path>,
    ) -> (Vec<DirReport>, Vec<Event>) {
        opts.paused = cfg.paused;
        opts.auto_update = cfg.auto_update;
        if opts.force_remote {
            self.manifests.clear();
            self.manifest_failures.clear();
        }
        self.locked_now = false;
        self.touched.clear();
        self.outcome.clear();
        let mut reports = Vec::new();
        let mut events = Vec::new();
        for d in &cfg.dirs {
            let force = force_dir == Some(d.path.as_path());
            let mut files = Vec::new();
            for name in d.profile.files() {
                // Left behind when the app quit or crashed mid-copy (no copy is running now:
                // only this thread writes game files).
                let _ = fs::remove_file(temp_path(&d.path.join(name)));
                let (status, detail, ev) = self.check_file(d.profile, &d.path, name, opts, force);
                events.extend(ev);
                files.push(FileReport { name: name.to_string(), status, detail });
            }
            reports.push(DirReport {
                profile: d.profile,
                client: Client::of(&d.path),
                path: d.path.to_string_lossy().into_owned(),
                files,
            });
        }
        let mut ends: Vec<(Profile, Stage)> = self.outcome.drain().collect();
        ends.sort_by_key(|(p, _)| *p);
        for (profile, stage) in ends {
            self.report(profile, stage);
        }
        // The zip only serves the files fetched in this pass (both come from one download).
        self.store.clear_archives();
        self.locked_streak = if self.locked_now { self.locked_streak + 1 } else { 0 };
        self.flush();
        (reports, events)
    }

    /// How soon to look again because a game file was locked: 5 s, doubling each pass it stays
    /// locked, at most 5 min. `None` when nothing was locked in the last pass.
    pub fn locked_retry(&self) -> Option<Duration> {
        let n = self.locked_streak.checked_sub(1)?;
        Some(LOCKED_RETRY.saturating_mul(1 << n.min(16)).min(LOCKED_RETRY_MAX))
    }

    /// Put back whatever each guarded file held before the guard replaced it. A file that is
    /// not our patch any more (a game update replaced it) is left alone, without an error.
    /// Returns what was restored and what could not be.
    pub fn uninstall(&mut self, dirs: &[GuardDir]) -> (Vec<Event>, Vec<String>) {
        let (events, errors, _) = self.restore(dirs);
        (events, errors)
    }

    /// [`uninstall`](Self::uninstall), plus whether trying again could restore more. It cannot
    /// for a damaged or lost cached original: only the game's launcher repairs that file.
    fn restore(&mut self, dirs: &[GuardDir]) -> (Vec<Event>, Vec<String>, bool) {
        let mut events = Vec::new();
        let mut errors = Vec::new();
        let mut retry = false;
        for d in dirs {
            for name in d.profile.files() {
                let path = d.path.join(name);
                let pkey = path_key(&path);
                let Some(backup) = self.state.backups.get(&pkey).cloned() else { continue };
                let src = self.store.original_path(&backup);
                // Hashed before the game file is looked at, so nothing slow sits between that
                // look and the copy.
                let held = sha256_file(&src);
                // A file missing from a folder that is still there is put back too (the backup
                // is the only copy of it); a folder that is gone (game uninstalled) has nothing
                // to restore.
                if path.is_file() {
                    match sha256_file(&path) {
                        // Only a patch is replaced. Anything else is already the game's own
                        // file, maybe newer than the backup (an update not patched yet).
                        Ok(cur) if cur == backup || !self.is_ours(d.profile, name, &pkey, &cur) => {
                            continue;
                        }
                        Ok(_) => {}
                        Err(e) => {
                            errors.push(format!("{}: {e}", path.display()));
                            retry = true;
                            continue;
                        }
                    }
                } else if !d.path.is_dir() {
                    continue;
                }
                match held {
                    Ok(sha) if sha == backup => {}
                    // There, but unreadable right now (an antivirus scan).
                    Err(e) if e.kind() != io::ErrorKind::NotFound => {
                        errors.push(format!("{}: {e}", src.display()));
                        retry = true;
                        continue;
                    }
                    _ => {
                        errors.push(format!("{}: {}", path.display(), t!("guard.backup_damaged")));
                        continue;
                    }
                }
                // Asked for every file: the game may be opened while the first one is copied.
                if !self.host.replaceable(&path) {
                    errors.push(format!("{}: {}", path.display(), t!("guard.file_is_in_use")));
                    retry = true;
                    continue;
                }
                match copy_atomic(&src, &path) {
                    Ok(()) => {
                        self.note_written(&path, &backup);
                        self.state.installed.remove(&pkey);
                        self.dirty = true;
                        events.push(Event::Uninstalled {
                            profile: d.profile,
                            name: name.to_string(),
                        });
                    }
                    Err(e) => {
                        errors.push(format!("{}: {e}", path.display()));
                        retry = true;
                    }
                }
            }
        }
        self.flush();
        (events, errors, retry)
    }

    /// Whether `sha`, the content of a guarded file, is a patch: the build last installed
    /// there or, when the state has no such record for the path, the cached build.
    fn is_ours(&self, profile: Profile, name: &str, pkey: &str, sha: &str) -> bool {
        match self.state.installed.get(pkey) {
            Some(s) => s == sha,
            None => {
                let entry = self.state.entries.get(&entry_key(profile, name));
                entry.is_some_and(|e| e.patched_sha256 == sha)
            }
        }
    }

    /// Stop guarding `dir`: put its originals back, then forget everything kept for it
    /// (backups, installed builds, hashes), so the cached originals are pruned. When a file
    /// cannot be restored yet (the game holds it) nothing is forgotten: the folder must stay
    /// guarded until it can be. Returns the events, the errors and whether it was removed; it is,
    /// despite errors, when no retry could fix them.
    pub fn remove_dir(&mut self, dir: &GuardDir) -> (Vec<Event>, Vec<String>, bool) {
        let (events, errors, retry) = self.restore(std::slice::from_ref(dir));
        if !retry {
            self.forget_dir(dir);
        }
        (events, errors, !retry)
    }

    /// Forget everything kept for `dir` without touching the folder: the game moved its files
    /// elsewhere, and putting the old originals back would only leave stale copies there.
    pub fn forget_dir(&mut self, dir: &GuardDir) {
        for name in dir.profile.files() {
            let path = dir.path.join(name);
            let pkey = path_key(&path);
            self.dirty |= self.state.backups.remove(&pkey).is_some();
            self.dirty |= self.state.installed.remove(&pkey).is_some();
            self.forget_hash(&path);
        }
        self.flush();
    }

    /// Persist the state. A failed write keeps it dirty, so the next pass tries again (the
    /// rollback checkpoint and the backups must not be lost); the cache is only pruned against
    /// a state that is on disk.
    fn flush(&mut self) {
        if self.dirty && self.store.save_state(&self.state).is_ok() {
            self.dirty = false;
            self.store.prune(&self.state);
        }
        if self.hashes_dirty {
            // Forget files that are gone (a removed folder, a pruned cache copy): the map must
            // not grow over months of running.
            self.hashes.retain(|p, _| Path::new(p).is_file());
            if self.store.save_hashes(&self.hashes).is_ok() {
                self.hashes_dirty = false;
            }
        }
    }

    fn check_file(
        &mut self,
        profile: Profile,
        dir: &Path,
        name: &str,
        opts: Opts,
        force_install: bool,
    ) -> Outcome {
        self.replaced = false;
        let path = dir.join(name);
        let meta = match fs::metadata(&path) {
            Ok(m) if m.is_file() => m,
            _ => return (Status::Missing, t!("guard.file_not_in_this").into(), None),
        };
        if let Ok(age) = meta.modified().and_then(|t| t.elapsed().map_err(io::Error::other))
            && age < self.settle
            && !self.is_own_write(&path, &meta)
        {
            return (Status::Busy, t!("guard.being_written_checking_again").into(), None);
        }
        let sha = match self.hash(&path, &meta) {
            Ok(s) => s,
            Err(e) => return (Status::Busy, tf!("guard.cannot_be_read_yet", e = e), None),
        };
        let pkey = path_key(&path);
        let local = self.state.entries.get(&entry_key(profile, name)).cloned();

        if !force_install {
            if let Some(l) = &local {
                if sha == l.patched_sha256 {
                    return self.maybe_update(profile, &path, &sha, l, opts);
                }
                if sha == l.original_sha256 {
                    if opts.paused {
                        return (Status::Original, t!("guard.game_s_original_file").into(), None);
                    }
                    if self.cached(&l.patched_sha256).is_some() {
                        return match self.install(profile, &path, &sha, l) {
                            Ok(()) => (
                                Status::Patched,
                                t!("guard.patch_reinstalled").into(),
                                Some(Event::Restored { profile, name: name.to_string() }),
                            ),
                            Err(f) => f,
                        };
                    }
                }
            }
            if opts.paused {
                let ours = self.state.installed.get(&pkey) == Some(&sha);
                return if ours {
                    (Status::Patched, t!("guard.older_build").into(), None)
                } else {
                    (Status::Unknown, t!("guard.not_checked_guard_paused").into(), None)
                };
            }
        }

        let r = match self.remote_entry(profile, name, UNKNOWN_TTL) {
            Ok(Some(r)) => r,
            Ok(None) => {
                return (Status::Unknown, t!("guard.the_latest_release_does").into(), None);
            }
            Err(e) => return (Status::Unknown, tf!("guard.cannot_check_the_release", e = e), None),
        };
        if sha == r.patched_sha256 {
            // Installed by hand (or by an earlier run): adopt it and keep a cached copy.
            if self.cached(&r.patched_sha256).is_none() {
                let _ = copy_atomic(&path, &self.store.patched_path(&r.patched_sha256));
            }
            self.state.entries.insert(entry_key(profile, name), r.clone());
            self.state.installed.insert(pkey, r.patched_sha256);
            self.dirty = true;
            return (Status::Patched, String::new(), None);
        }
        if sha == r.original_sha256 || force_install {
            return match self.fetch_and_install(profile, &path, &sha, &r) {
                Ok(()) => (
                    Status::Patched,
                    t!("guard.patch_installed").into(),
                    Some(Event::Installed { profile, name: name.to_string() }),
                ),
                Err(f) => f,
            };
        }
        if self.state.installed.get(&pkey) == Some(&sha) {
            return (Status::Patched, t!("guard.older_build_the_game").into(), None);
        }
        (Status::Unknown, t!("guard.file_version_does_not").into(), None)
    }

    /// The file is the cached patched build: install a newer translation of the same
    /// original if there is one.
    fn maybe_update(
        &mut self,
        profile: Profile,
        path: &Path,
        sha: &str,
        local: &FileEntry,
        opts: Opts,
    ) -> Outcome {
        self.state.installed.entry(path_key(path)).or_insert_with(|| {
            self.dirty = true;
            sha.to_string()
        });
        if opts.paused || !opts.auto_update {
            return (Status::Patched, String::new(), None);
        }
        let Ok(Some(r)) = self.remote_entry(profile, &local.name, UPDATE_TTL) else {
            return (Status::Patched, String::new(), None);
        };
        if r.original_sha256 != local.original_sha256 || r.patched_sha256 == local.patched_sha256 {
            return (Status::Patched, String::new(), None);
        }
        match self.fetch_and_install(profile, path, sha, &r) {
            Ok(()) => (
                Status::Patched,
                t!("guard.translation_updated").into(),
                Some(Event::Installed { profile, name: local.name.clone() }),
            ),
            // Not our patch any more: saying "patched" would be a lie.
            Err(f) if self.replaced => f,
            Err((_, why, _)) => {
                (Status::Patched, tf!("guard.translation_update_failed", why = why), None)
            }
        }
    }

    fn fetch_and_install(
        &mut self,
        profile: Profile,
        path: &Path,
        cur_sha: &str,
        r: &FileEntry,
    ) -> Result<(), Outcome> {
        if self.cached(&r.patched_sha256).is_none() {
            let cache = self.store.patched_path(&r.patched_sha256);
            let part = self.store.download_path(&r.patched_sha256);
            let got = self
                .fetch_archive(profile)
                .and_then(|zip| {
                    self.report(profile, Stage::Verifying);
                    extract(&zip, &r.name, r.patched_size, &part)
                })
                .and_then(|sha| {
                    if sha == r.patched_sha256 {
                        fs::rename(&part, &cache).map_err(|e| e.to_string())
                    } else {
                        Err(t!("guard.zip_content_does_not").to_string())
                    }
                });
            if let Err(e) = got {
                let _ = fs::remove_file(&part);
                self.store.clear_archives();
                self.manifests.remove(&profile);
                // The row already says "Gagal:"; the folder card keeps the longer text.
                self.finish(profile, Stage::Failed { error: e.clone() });
                return Err((Status::Error, tf!("guard.download_failed", e = e), None));
            }
        }
        self.install(profile, path, cur_sha, r)?;
        self.state.entries.insert(entry_key(profile, &r.name), r.clone());
        Ok(())
    }

    /// The release zip of the cached manifest, downloaded once per check pass.
    fn fetch_archive(&mut self, profile: Profile) -> Result<PathBuf, String> {
        let archive = match self.manifests.get(&profile) {
            Some((_, Ok(m), _)) => m.archive.clone(),
            _ => return Err(t!("guard.release_manifest_not_loaded").into()),
        };
        let zip = self.store.archive_path(&archive.sha256);
        if zip.is_file() {
            return Ok(zip);
        }
        if let Some(dir) = zip.parent() {
            fs::create_dir_all(dir).map_err(|e| e.to_string())?;
        }
        let part = zip.with_extension("part");
        self.report(profile, Stage::Downloading { percent: 0 });
        let progress = &mut self.progress;
        let mut last = 0u8;
        let got = self
            .remote
            .download(profile, &archive, &part, &mut |n| {
                let p = percent(n, archive.size);
                if p != last {
                    last = p;
                    if let Some(f) = progress.as_mut() {
                        f(profile, &Stage::Downloading { percent: p });
                    }
                }
            })
            .and_then(|sha| {
                if sha == archive.sha256 {
                    fs::rename(&part, &zip).map_err(|e| e.to_string())
                } else {
                    // The rolling release can be replaced mid-download: just retry later.
                    Err(t!("guard.download_does_not_match").to_string())
                }
            });
        if got.is_err() {
            let _ = fs::remove_file(&part);
        }
        got.map(|()| zip)
    }

    /// Replace `path` (currently `cur_sha`) with the cached patched build of `entry`.
    fn install(
        &mut self,
        profile: Profile,
        path: &Path,
        cur_sha: &str,
        entry: &FileEntry,
    ) -> Result<(), Outcome> {
        // Held open by the game or the patcher: the final rename would fail anyway, so do not
        // copy 50-85 MB just to throw it away (that happened every 5 s while the game ran).
        if !self.host.replaceable(path) {
            self.locked_now = true;
            // Shown only when this pass downloaded something: a reinstall that keeps waiting
            // for the game to close is not news every few seconds.
            if self.touched.contains(&profile) {
                self.finish(profile, Stage::Waiting);
            }
            return Err((Status::Busy, t!("guard.file_is_in_use").into(), None));
        }
        self.report(profile, Stage::Installing);
        let res = self.install_now(path, cur_sha, entry);
        let end = match &res {
            Ok(()) => Stage::Done,
            // "Waiting" means for the game to close; a replaced file may have no release yet.
            Err((Status::Busy, _, _)) if !self.replaced => Stage::Waiting,
            Err((_, why, _)) => Stage::Failed { error: why.clone() },
        };
        self.finish(profile, end);
        res
    }

    fn install_now(
        &mut self,
        path: &Path,
        cur_sha: &str,
        entry: &FileEntry,
    ) -> Result<(), Outcome> {
        let pkey = path_key(path);
        let ours = self.state.installed.get(&pkey).is_some_and(|s| s == cur_sha);
        if !ours && cur_sha != entry.patched_sha256 {
            let backup = self.store.original_path(cur_sha);
            // One that is already there may be damaged (disk error, power cut).
            if !sha256_file(&backup).is_ok_and(|sha| sha == cur_sha)
                && !copy_durable(path, &backup, cur_sha).map_err(write_failure)?
            {
                return Err(self.file_replaced(path));
            }
            self.state.backups.insert(pkey.clone(), cur_sha.to_string());
            self.dirty = true;
        }
        // Last check before the game folder is touched: never install a damaged cache. The
        // memoized digest is dropped first, so this really re-reads it.
        self.forget_hash(&self.store.patched_path(&entry.patched_sha256));
        let Some(src) = self.cached(&entry.patched_sha256) else {
            return Err((Status::Error, t!("guard.cached_patch_copy_is").into(), None));
        };
        // Which original belongs here must be on disk before the patch is: killed in between,
        // the next run would find the patch without knowing what to restore.
        if self.dirty {
            if let Err(e) = self.store.save_state(&self.state) {
                return Err((Status::Error, tf!("guard.cannot_save_state", e = e), None));
            }
            self.dirty = false;
        }
        // The download and the backup took a while: the patcher may have replaced the file since
        // it was hashed. Read it again, never from the cache.
        // shortcut: a write between this read and the rename still slips through; closing that
        // needs a lock on the game file held across both.
        if !sha256_file(path).is_ok_and(|now| now == cur_sha) {
            return Err(self.file_replaced(path));
        }
        if let Err(e) = copy_atomic(&src, path) {
            self.locked_now = true;
            return Err(write_failure(e));
        }
        // Forget the old digest; the next look re-reads what is really on disk. Recording the
        // patched hash here would pair it with metadata read after the rename, and another
        // writer could replace the file in between. An install is rare (once per game update),
        // so one extra read is the price.
        self.note_written(path, &entry.patched_sha256);
        self.state.installed.insert(pkey, entry.patched_sha256.clone());
        self.dirty = true;
        Ok(())
    }

    /// `path` no longer holds what it was judged by (or cannot be read): write nothing, the next
    /// pass looks again.
    fn file_replaced(&mut self, path: &Path) -> Outcome {
        self.replaced = true;
        self.forget_hash(path);
        (Status::Busy, t!("guard.file_changed").into(), None)
    }

    fn remote_entry(
        &mut self,
        profile: Profile,
        name: &str,
        max_age: Duration,
    ) -> Result<Option<FileEntry>, String> {
        let fails = self.manifest_failures.get(&profile).copied().unwrap_or(0);
        let error_ttl = self
            .error_ttl
            .saturating_mul(1 << fails.saturating_sub(1).min(16))
            .min(ERROR_TTL_MAX.max(self.error_ttl));
        let lang = i18n::get();
        let fresh = self.manifests.get(&profile).is_some_and(|(at, m, phrased)| match m {
            Ok(_) => at.elapsed() < max_age,
            Err(_) => *phrased == lang && at.elapsed() < max_age.min(error_ttl),
        });
        if !fresh {
            let m = self.remote.manifest(profile).and_then(|m| self.not_older(profile, m));
            if m.is_ok() {
                self.manifest_failures.remove(&profile);
            } else {
                *self.manifest_failures.entry(profile).or_insert(0) += 1;
            }
            self.manifests.insert(profile, (Instant::now(), m, lang));
        }
        match &self.manifests[&profile].1 {
            Ok(m) => Ok(m.entry(name).cloned()),
            Err(e) => Err(e.clone()),
        }
    }

    /// Refuse a manifest signed before the newest one this profile already used (an old
    /// signed release served again); remember a newer one.
    fn not_older(&mut self, profile: Profile, m: Manifest) -> Result<Manifest, String> {
        let seen = self.state.manifest_signed_at.entry(profile.key().to_string()).or_insert(0);
        if m.signed_at < *seen {
            return Err(t!("guard.manifest_is_older").into());
        }
        if m.signed_at > *seen {
            // The checkpoint must be on disk before anything from this manifest is installed,
            // or a restart could accept an older one again. When it cannot be written the
            // manifest is refused (and retried on the next pass, like any failed fetch):
            // a disk that cannot take a small state.json cannot take an 85 MB install either,
            // so nothing that would have worked is lost.
            let old = std::mem::replace(seen, m.signed_at);
            if let Err(e) = self.store.save_state(&self.state) {
                self.state.manifest_signed_at.insert(profile.key().to_string(), old);
                return Err(tf!("guard.cannot_save_state", e = e));
            }
        }
        Ok(m)
    }

    /// The cached patched build `sha`, if it is there and still has that hash. A damaged copy
    /// (disk error, antivirus) is deleted so the next install downloads it again.
    fn cached(&mut self, sha: &str) -> Option<PathBuf> {
        let p = self.store.patched_path(sha);
        let meta = fs::metadata(&p).ok().filter(|m| m.is_file())?;
        match self.hash(&p, &meta) {
            Ok(h) if h == sha => Some(p),
            Ok(_) => {
                let _ = fs::remove_file(&p);
                self.forget_hash(&p);
                None
            }
            Err(_) => None,
        }
    }

    /// sha256 of `path`, recomputed only when its size or one of its times changed
    /// (the files are 50-85 MB and this runs on every poll). A copy keeps the write time of
    /// its source, so the creation time (Android: the change time) tells a replaced file apart.
    fn hash(&mut self, path: &Path, meta: &fs::Metadata) -> io::Result<String> {
        let key = path_key(path);
        let now = stamp(meta);
        // Without a write time there is nothing reliable to compare: always re-read.
        if let Some(e) = self.hashes.get(&key)
            && now.modified.is_some()
            && now.matches(e)
        {
            return Ok(e.sha256.clone());
        }
        let sha = sha256_file(path)?;
        self.hashes.insert(key, HashEntry { sha256: sha.clone(), ..now });
        self.hashes_dirty = true;
        Ok(sha)
    }

    /// The guard itself just put a file with this content at `path`.
    fn note_written(&mut self, path: &Path, sha: &str) {
        self.forget_hash(path);
        self.wrote.insert(path_key(path), sha.to_string());
    }

    /// Whether `path` still holds what the guard wrote there. Judged by content: size and times
    /// cannot tell a write by somebody else apart for certain.
    fn is_own_write(&mut self, path: &Path, meta: &fs::Metadata) -> bool {
        let Some(sha) = self.wrote.get(&path_key(path)).cloned() else { return false };
        self.hash(path, meta).is_ok_and(|now| now == sha)
    }

    fn forget_hash(&mut self, path: &Path) {
        if self.hashes.remove(&path_key(path)).is_some() {
            self.hashes_dirty = true;
        }
    }
}

/// What `meta` says about a file's content, as an entry without its sha256.
fn stamp(meta: &fs::Metadata) -> HashEntry {
    HashEntry {
        len: meta.len(),
        modified: meta.modified().ok().map(signed_nanos),
        created: meta.created().ok().map(signed_nanos),
        changed: changed(meta),
        sha256: String::new(),
    }
}

/// The inode change time. Android has no creation time, and there this is what tells a file
/// apart that was replaced by one of the same size and write time.
#[cfg(unix)]
fn changed(meta: &fs::Metadata) -> Option<i128> {
    use std::os::unix::fs::MetadataExt;
    Some(i128::from(meta.ctime()) * 1_000_000_000 + i128::from(meta.ctime_nsec()))
}

#[cfg(not(unix))]
fn changed(_: &fs::Metadata) -> Option<i128> {
    None
}

/// Nanoseconds since the Unix epoch, negative before it, so every distinct time stays distinct.
fn signed_nanos(t: SystemTime) -> i128 {
    match t.duration_since(UNIX_EPOCH) {
        Ok(d) => d.as_nanos() as i128,
        Err(e) => -(e.duration().as_nanos() as i128),
    }
}

fn path_key(path: &Path) -> String {
    path.to_string_lossy().into_owned()
}

/// A failed write is almost always the game or the patcher holding the file: retry.
fn write_failure(e: io::Error) -> Outcome {
    (Status::Busy, tf!("guard.cannot_be_written_yet", e = e), None)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::host::DesktopHost;
    use crate::model::{Archive, MANIFEST_SCHEMA};
    use crate::remote::zip_of;
    use sha2::{Digest, Sha256};
    use std::cell::{Cell, RefCell};

    const NAME: &str = "translate_words_map_en";

    fn sha(b: &[u8]) -> String {
        Sha256::digest(b).iter().map(|x| format!("{x:02x}")).collect()
    }

    #[derive(Default)]
    struct Fake {
        /// (original, patched) the "release" was built from; None = no manifest published.
        build: RefCell<Option<(Vec<u8>, Vec<u8>)>>,
        /// What the download actually returns (to simulate a corrupt/replaced asset).
        served: RefCell<Option<Vec<u8>>>,
        downloads: Cell<u32>,
        fetches: Cell<u32>,
        /// The signing time the next manifest carries.
        signed_at: Cell<u64>,
        /// Written to a game file while the download runs (the patcher is faster).
        during: RefCell<Option<(PathBuf, Vec<u8>)>>,
    }

    impl Fake {
        fn publish(&self, original: &[u8], patched: &[u8]) {
            *self.build.borrow_mut() = Some((original.to_vec(), patched.to_vec()));
            *self.served.borrow_mut() = Some(zip_of(&[(NAME, patched)]));
        }
    }

    impl Remote for Fake {
        fn manifest(&self, _: Profile) -> Result<Manifest, String> {
            self.fetches.set(self.fetches.get() + 1);
            let b = self.build.borrow();
            let (o, p) = b.as_ref().ok_or(t!("common.release_no_manifest"))?;
            let zip = zip_of(&[(NAME, p)]);
            Ok(Manifest {
                schema: MANIFEST_SCHEMA,
                profile: "global".into(),
                commit: String::new(),
                built_at: String::new(),
                archive: Archive {
                    name: "wwm-indonesian-patch.zip".into(),
                    sha256: sha(&zip),
                    size: zip.len() as u64,
                },
                files: vec![FileEntry {
                    name: NAME.into(),
                    original_sha256: sha(o),
                    original_size: o.len() as u64,
                    patched_sha256: sha(p),
                    patched_size: p.len() as u64,
                }],
                signed_at: self.signed_at.get(),
            })
        }

        fn download(
            &self,
            _: Profile,
            _: &Archive,
            dest: &Path,
            on_progress: &mut dyn FnMut(u64),
        ) -> Result<String, String> {
            self.downloads.set(self.downloads.get() + 1);
            if let Some((path, data)) = self.during.borrow_mut().take() {
                fs::write(path, data).unwrap();
            }
            let data = self.served.borrow().clone().unwrap();
            // Two chunks, so the test sees a percentage in between.
            on_progress(data.len() as u64 / 2);
            on_progress(data.len() as u64);
            fs::write(dest, &data).map_err(|e| e.to_string())?;
            Ok(sha(&data))
        }
    }

    struct Rig {
        _tmp: tempfile::TempDir,
        guard: Guard<Fake>,
        cfg: Config,
        file: PathBuf,
    }

    impl Rig {
        fn new(installed: &[u8]) -> Rig {
            let tmp = tempfile::tempdir().unwrap();
            let game = tmp.path().join("locale");
            fs::create_dir_all(&game).unwrap();
            let file = game.join(NAME);
            fs::write(&file, installed).unwrap();
            let store = Store::new(tmp.path().join("data")).unwrap();
            let mut guard = Guard::new(store, Fake::default(), DesktopHost);
            guard.settle = Duration::ZERO;
            let cfg = Config {
                dirs: vec![GuardDir { profile: Profile::Global, path: game }],
                ..Config::default()
            };
            Rig { _tmp: tmp, guard, cfg, file }
        }

        /// Status + detail of the main file, and the events of one check.
        fn check(&mut self) -> (Status, Vec<Event>) {
            self.check_with(Opts { force_remote: true, ..Opts::default() }, false)
        }

        fn check_with(&mut self, opts: Opts, force: bool) -> (Status, Vec<Event>) {
            let dir = self.cfg.dirs[0].path.clone();
            let (reps, evs) = self.guard.check_all(&self.cfg, opts, force.then_some(dir.as_path()));
            (reps[0].files[0].status, evs)
        }

        fn content(&self) -> Vec<u8> {
            fs::read(&self.file).unwrap()
        }

        /// The patcher overwrites the file. Bump mtime so the hash cache sees it even on
        /// filesystems with coarse timestamps.
        fn overwrite(&self, data: &[u8]) {
            fs::write(&self.file, data).unwrap();
            let f = fs::File::options().write(true).open(&self.file).unwrap();
            f.set_modified(SystemTime::now() - Duration::from_secs(data.len() as u64 + 60))
                .unwrap();
        }
    }

    fn installed() -> Event {
        Event::Installed { profile: Profile::Global, name: NAME.into() }
    }

    #[test]
    fn original_matching_release_is_patched() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        assert_eq!(r.check(), (Status::Patched, vec![installed()]));
        assert_eq!(r.content(), b"patched-v1");
        // Nothing more to do on the next pass.
        assert_eq!(r.check(), (Status::Patched, vec![]));
        assert_eq!(r.guard.remote.downloads.get(), 1);
    }

    #[test]
    fn a_newer_manifest_is_not_used_until_its_checkpoint_is_saved() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.signed_at.set(2000);
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        // state.json cannot be written: a folder sits where the file goes.
        let state = r.guard.store.base().join("state.json");
        fs::create_dir_all(&state).unwrap();
        assert!(r.guard.remote_entry(Profile::Global, NAME, Duration::ZERO).is_err());
        assert_eq!(r.content(), b"orig-v1", "nothing installed from it");
        assert_eq!(r.guard.state.manifest_signed_at.get("global"), Some(&0));
        // Once the disk takes it, the same manifest is used.
        fs::remove_dir(&state).unwrap();
        assert!(r.guard.remote_entry(Profile::Global, NAME, Duration::ZERO).is_ok());
        assert!(r.guard.store.load_state().manifest_signed_at.get("global") == Some(&2000));
    }

    #[test]
    fn an_older_signed_manifest_is_refused() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.signed_at.set(2000);
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        assert_eq!(r.check().0, Status::Patched);
        // The release is swapped for an older signed build with another translation.
        r.guard.remote.signed_at.set(1000);
        r.guard.remote.publish(b"orig-v1", b"patched-v0");
        r.check();
        assert_eq!(r.content(), b"patched-v1", "no rollback");
        // Even after a restart (the time is kept in state.json).
        let store = r.guard.store.clone();
        let mut g = Guard::new(store, Fake::default(), DesktopHost);
        g.remote.signed_at.set(1000);
        g.remote.publish(b"orig-v1", b"patched-v0");
        assert!(g.remote_entry(Profile::Global, NAME, Duration::ZERO).is_err());
        // A newer one is fine.
        g.remote.signed_at.set(3000);
        assert!(g.remote_entry(Profile::Global, NAME, Duration::ZERO).is_ok());
    }

    #[test]
    fn reverted_file_is_restored_from_cache_without_network() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        r.overwrite(b"orig-v1");
        *r.guard.remote.build.borrow_mut() = None; // release unreachable
        let fetches = r.guard.remote.fetches.get();
        let (status, evs) = r.check_with(Opts::default(), false);
        assert_eq!(status, Status::Patched);
        assert_eq!(evs, vec![Event::Restored { profile: Profile::Global, name: NAME.into() }]);
        assert_eq!(r.content(), b"patched-v1");
        assert_eq!(r.guard.remote.downloads.get(), 1);
        assert_eq!(r.guard.remote.fetches.get(), fetches);
    }

    #[test]
    fn unknown_file_is_never_touched() {
        let mut r = Rig::new(b"orig-v2-new-game-version");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        assert_eq!(r.check(), (Status::Unknown, vec![]));
        assert_eq!(r.content(), b"orig-v2-new-game-version");
        assert_eq!(r.guard.remote.downloads.get(), 0);
    }

    #[test]
    fn missing_manifest_leaves_file_alone() {
        let mut r = Rig::new(b"orig-v1");
        assert_eq!(r.check(), (Status::Unknown, vec![]));
        assert_eq!(r.content(), b"orig-v1");
    }

    #[test]
    fn new_game_version_waits_for_matching_release() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        r.overwrite(b"orig-v2");
        assert_eq!(r.check(), (Status::Unknown, vec![]));
        assert_eq!(r.content(), b"orig-v2", "a stale patch must not be installed");
        r.guard.remote.publish(b"orig-v2", b"patched-v2");
        assert_eq!(r.check(), (Status::Patched, vec![installed()]));
        assert_eq!(r.content(), b"patched-v2");
    }

    #[test]
    fn hand_installed_patch_is_adopted_and_then_guarded() {
        let mut r = Rig::new(b"patched-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        assert_eq!(r.check(), (Status::Patched, vec![]));
        assert_eq!(r.guard.remote.downloads.get(), 0);
        r.overwrite(b"orig-v1");
        let (status, evs) = r.check();
        assert_eq!((status, evs.len()), (Status::Patched, 1));
        assert_eq!(r.content(), b"patched-v1");
        assert_eq!(r.guard.remote.downloads.get(), 0, "restored from the adopted copy");
    }

    /// Every stage the guard reports, in order.
    fn record(r: &mut Rig) -> std::rc::Rc<RefCell<Vec<Stage>>> {
        let seen = std::rc::Rc::new(RefCell::new(Vec::new()));
        let s = seen.clone();
        r.guard.on_progress(move |p, stage| {
            assert_eq!(p, Profile::Global);
            s.borrow_mut().push(stage.clone());
        });
        seen
    }

    #[test]
    fn an_install_reports_download_verify_install_done() {
        let mut r = Rig::new(b"orig-v1");
        let seen = record(&mut r);
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        assert_eq!(
            *seen.borrow(),
            [
                Stage::Downloading { percent: 0 },
                Stage::Downloading { percent: 50 },
                Stage::Downloading { percent: 100 },
                Stage::Verifying,
                Stage::Installing,
                Stage::Done,
            ]
        );
        // A pass with nothing to do reports nothing.
        seen.borrow_mut().clear();
        r.check();
        assert!(seen.borrow().is_empty(), "{:?}", seen.borrow());
        // The patcher puts the original back: reinstalled from the cache, no download.
        r.overwrite(b"orig-v1");
        r.check();
        assert_eq!(*seen.borrow(), [Stage::Installing, Stage::Done]);
    }

    #[test]
    fn a_failed_download_is_reported_with_its_reason() {
        let mut r = Rig::new(b"orig-v1");
        let seen = record(&mut r);
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        *r.guard.remote.served.borrow_mut() = Some(zip_of(&[(NAME, b"something else")]));
        r.check();
        let seen = seen.borrow();
        assert_eq!(seen.first(), Some(&Stage::Downloading { percent: 0 }));
        assert!(matches!(seen.last(), Some(Stage::Failed { .. })), "{seen:?}");
        assert!(!seen.contains(&Stage::Installing));
    }

    #[test]
    fn corrupt_download_is_rejected() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        *r.guard.remote.served.borrow_mut() = Some(zip_of(&[(NAME, b"something else")]));
        assert_eq!(r.check(), (Status::Error, vec![]));
        assert_eq!(r.content(), b"orig-v1");
        // Fixed on the server: the next pass succeeds.
        *r.guard.remote.served.borrow_mut() = Some(zip_of(&[(NAME, b"patched-v1")]));
        assert_eq!(r.check(), (Status::Patched, vec![installed()]));
    }

    #[test]
    fn failed_manifest_fetch_is_retried_soon() {
        let mut r = Rig::new(b"orig-v1");
        // Offline: the first pass fails to fetch the manifest.
        assert_eq!(r.check_with(Opts::default(), false).0, Status::Unknown);
        assert_eq!(r.guard.remote.fetches.get(), 1);
        // Within the error TTL nothing is fetched again…
        assert_eq!(r.check_with(Opts::default(), false).0, Status::Unknown);
        assert_eq!(r.guard.remote.fetches.get(), 1);
        // …after it, the next pass tries again and installs (not 10 min / 6 h later).
        r.guard.error_ttl = Duration::ZERO;
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        assert_eq!(r.check_with(Opts::default(), false), (Status::Patched, vec![installed()]));
        assert_eq!(r.guard.remote.fetches.get(), 2);
    }

    #[test]
    fn damaged_cache_is_downloaded_again_not_installed() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        let cache = r.guard.store.patched_path(&sha(b"patched-v1"));
        fs::write(&cache, b"bit rot").unwrap();
        r.overwrite(b"orig-v1");
        assert_eq!(r.check(), (Status::Patched, vec![installed()]));
        assert_eq!(r.content(), b"patched-v1");
        assert_eq!(r.guard.remote.downloads.get(), 2, "the damaged copy was fetched again");
        assert_eq!(fs::read(&cache).unwrap(), b"patched-v1");
    }

    #[test]
    fn cache_damaged_without_a_size_or_mtime_change_is_caught_at_install() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        // Same length, same mtime: the memoized digest alone would still call it good.
        let cache = r.guard.store.patched_path(&sha(b"patched-v1"));
        let mtime = fs::metadata(&cache).unwrap().modified().unwrap();
        fs::write(&cache, b"PATCHED-V1").unwrap();
        fs::File::options().write(true).open(&cache).unwrap().set_modified(mtime).unwrap();
        // On Unix the change time gives it away, so the memo is made to match there too.
        let now = stamp(&fs::metadata(&cache).unwrap());
        r.guard.hashes.insert(path_key(&cache), HashEntry { sha256: sha(b"patched-v1"), ..now });
        r.overwrite(b"orig-v1");
        assert_eq!(r.check_with(Opts::default(), false).0, Status::Error);
        assert_eq!(r.content(), b"orig-v1", "the damaged copy is not installed");
        assert!(!cache.exists(), "and it is deleted");
        assert_eq!(r.check(), (Status::Patched, vec![installed()]));
        assert_eq!(r.content(), b"patched-v1");
    }

    #[test]
    fn a_failed_fetch_is_not_reused_after_a_language_switch() {
        let mut r = Rig::new(b"orig-v1");
        i18n::set(Lang::Id);
        r.check_with(Opts::default(), false);
        assert_eq!(r.guard.remote.fetches.get(), 1);
        i18n::set(Lang::En);
        r.check_with(Opts::default(), false);
        assert_eq!(r.guard.remote.fetches.get(), 2, "fetched again, phrased in English");
        r.check_with(Opts::default(), false);
        assert_eq!(r.guard.remote.fetches.get(), 2, "same language: the error TTL holds");
        i18n::set(Lang::Id);
    }

    #[test]
    fn release_zip_is_not_kept_after_the_pass() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        assert_eq!(r.check(), (Status::Patched, vec![installed()]));
        let archives = r._tmp.path().join("data").join("archives");
        assert!(!archives.exists(), "zip left behind in {}", archives.display());
    }

    #[test]
    fn newer_translation_is_installed_only_with_auto_update() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        r.guard.remote.publish(b"orig-v1", b"patched-v1-more-lines");
        r.cfg.auto_update = false;
        assert_eq!(r.check(), (Status::Patched, vec![]));
        assert_eq!(r.content(), b"patched-v1");
        r.cfg.auto_update = true;
        assert_eq!(r.check(), (Status::Patched, vec![installed()]));
        assert_eq!(r.content(), b"patched-v1-more-lines");
    }

    #[test]
    fn paused_guard_only_reports() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        r.overwrite(b"orig-v1");
        r.cfg.paused = true;
        assert_eq!(r.check(), (Status::Original, vec![]));
        assert_eq!(r.content(), b"orig-v1");
    }

    #[test]
    fn uninstall_puts_the_original_back() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        let (evs, errs) = r.guard.uninstall(&r.cfg.dirs);
        assert_eq!((evs.len(), errs.len()), (1, 0));
        assert_eq!(r.content(), b"orig-v1");
        // A second uninstall has nothing to do.
        assert_eq!(r.guard.uninstall(&r.cfg.dirs).0.len(), 0);
    }

    #[test]
    fn removing_a_folder_restores_it_and_drops_its_backup() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        let backup = r.guard.store.original_path(&sha(b"orig-v1"));
        assert!(backup.is_file());
        let dir = r.cfg.dirs[0].clone();
        let (evs, errs, _) = r.guard.remove_dir(&dir);
        assert_eq!((evs.len(), errs.len()), (1, 0));
        assert_eq!(r.content(), b"orig-v1");
        let key = path_key(&r.file);
        let saved = r.guard.store.load_state();
        assert!(!saved.backups.contains_key(&key) && !saved.installed.contains_key(&key));
        assert!(!r.guard.store.load_hashes().contains_key(&key));
        assert!(!backup.exists(), "the cached original is pruned");
    }

    #[test]
    fn removing_a_folder_puts_back_a_file_that_went_missing() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        fs::remove_file(&r.file).unwrap();
        let dir = r.cfg.dirs[0].clone();
        let (evs, errs, _) = r.guard.remove_dir(&dir);
        assert_eq!((evs.len(), errs.len()), (1, 0));
        assert_eq!(r.content(), b"orig-v1");
    }

    #[test]
    fn removing_a_folder_that_is_gone_just_forgets_it() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        let dir = r.cfg.dirs[0].clone();
        fs::remove_dir_all(&dir.path).unwrap();
        let (evs, errs, _) = r.guard.remove_dir(&dir);
        assert_eq!((evs.len(), errs.len()), (0, 0));
        assert!(!dir.path.exists(), "a removed game folder is not created again");
        assert!(r.guard.store.load_state().backups.is_empty());
    }

    #[test]
    fn forgetting_a_moved_folder_writes_nothing_into_it() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        r.check(); // the second look stores the installed file's hash
        let key = path_key(&r.file);
        let backup = r.guard.store.original_path(&sha(b"orig-v1"));
        assert!(backup.is_file() && r.guard.store.load_hashes().contains_key(&key));
        // The game update took the files away; the folder itself is still there.
        fs::remove_file(&r.file).unwrap();
        let dir = r.cfg.dirs[0].clone();
        r.guard.forget_dir(&dir);
        assert_eq!(fs::read_dir(&dir.path).unwrap().count(), 0, "nothing put back");
        let saved = r.guard.store.load_state();
        assert!(saved.backups.is_empty() && saved.installed.is_empty());
        assert!(!r.guard.store.load_hashes().contains_key(&key));
        assert!(!backup.exists(), "the old original is pruned");
        // The cached build stays: the new folder may hold the same original.
        assert!(r.guard.store.patched_path(&sha(b"patched-v1")).is_file());
        assert_eq!(saved.entries.len(), 1);
    }

    #[test]
    fn the_record_follows_installs_and_removal() {
        let mut r = Rig::new(b"orig-v1");
        let file = r.file.clone();
        assert_eq!(r.guard.record(&file), FileRecord::default());
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        let want =
            FileRecord { installed: Some(sha(b"patched-v1")), backup: Some(sha(b"orig-v1")) };
        assert_eq!(r.guard.record(&file), want);
        r.guard.uninstall(&r.cfg.dirs);
        assert_eq!(r.guard.record(&file).installed, None);
    }

    #[test]
    fn a_leftover_temp_copy_is_removed_on_the_next_pass() {
        let mut r = Rig::new(b"orig-v1");
        let tmp = temp_path(&r.file);
        fs::write(&tmp, b"half a copy").unwrap();
        r.check();
        assert!(!tmp.exists());
    }

    #[test]
    fn uninstall_after_game_update_restores_the_newest_original() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        r.overwrite(b"orig-v2");
        r.guard.remote.publish(b"orig-v2", b"patched-v2");
        r.check();
        r.guard.uninstall(&r.cfg.dirs);
        assert_eq!(r.content(), b"orig-v2");
    }

    #[test]
    fn uninstall_leaves_a_newer_original_alone() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        // A game update with no matching release yet: the guard only waits.
        r.overwrite(b"orig-v2");
        assert_eq!(r.check().0, Status::Unknown);
        assert_eq!(r.guard.uninstall(&r.cfg.dirs), (vec![], vec![]));
        assert_eq!(r.content(), b"orig-v2", "the old original is not put over it");
    }

    #[test]
    fn removing_a_folder_leaves_a_newer_original_alone() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        r.overwrite(b"orig-v2");
        let dir = r.cfg.dirs[0].clone();
        assert_eq!(r.guard.remove_dir(&dir), (vec![], vec![], true));
        assert_eq!(r.content(), b"orig-v2");
        let saved = r.guard.store.load_state();
        assert!(saved.backups.is_empty() && saved.installed.is_empty(), "still forgotten");
    }

    #[test]
    fn uninstall_restores_a_patch_missing_from_an_old_state() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        r.guard.state.installed.clear();
        let (evs, errs) = r.guard.uninstall(&r.cfg.dirs);
        assert_eq!((evs.len(), errs.len()), (1, 0));
        assert_eq!(r.content(), b"orig-v1");
    }

    #[test]
    fn force_install_overrides_an_unknown_file_and_keeps_a_backup() {
        let mut r = Rig::new(b"old patch installed by hand");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        assert_eq!(r.check().0, Status::Unknown);
        let (status, evs) = r.check_with(Opts { force_remote: true, ..Opts::default() }, true);
        assert_eq!((status, evs), (Status::Patched, vec![installed()]));
        assert_eq!(r.content(), b"patched-v1");
        r.guard.uninstall(&r.cfg.dirs);
        assert_eq!(r.content(), b"old patch installed by hand");
    }

    /// The patcher puts `orig-v2` there while the next download runs.
    fn replace_during_download(r: &Rig) {
        *r.guard.remote.during.borrow_mut() = Some((r.file.clone(), b"orig-v2".to_vec()));
    }

    /// Every cached original still holds what its name says.
    fn backups_are_sound(r: &Rig) {
        let dir = r.guard.store.base().join("originals");
        for f in fs::read_dir(dir).into_iter().flatten().flatten() {
            assert_eq!(sha(&fs::read(f.path()).unwrap()), f.file_name().to_string_lossy());
        }
    }

    #[test]
    fn a_file_replaced_during_the_download_is_not_overwritten() {
        let mut r = Rig::new(b"orig-v1");
        let seen = record(&mut r);
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        replace_during_download(&r);
        assert_eq!(r.check(), (Status::Busy, vec![]));
        assert_eq!(r.content(), b"orig-v2");
        assert!(matches!(seen.borrow().last(), Some(Stage::Failed { .. })), "not \"waiting\"");
        backups_are_sound(&r);
        // The new file is judged like any other on the next pass.
        r.guard.remote.publish(b"orig-v2", b"patched-v2");
        assert_eq!(r.check(), (Status::Patched, vec![installed()]));
        assert_eq!(r.content(), b"patched-v2");
    }

    #[test]
    fn a_translation_update_does_not_overwrite_a_replaced_file() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        r.guard.remote.publish(b"orig-v1", b"patched-v1b");
        replace_during_download(&r);
        assert_eq!(r.check(), (Status::Busy, vec![]));
        assert_eq!(r.content(), b"orig-v2");
        backups_are_sound(&r);
    }

    #[test]
    fn a_force_install_does_not_overwrite_a_replaced_file() {
        let mut r = Rig::new(b"unknown file");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        replace_during_download(&r);
        let (status, events) = r.check_with(Opts { force_remote: true, ..Opts::default() }, true);
        assert_eq!((status, events), (Status::Busy, vec![]));
        assert_eq!(r.content(), b"orig-v2");
        backups_are_sound(&r);
    }

    /// Patched, then the cached original is damaged.
    fn with_damaged_backup() -> (Rig, PathBuf) {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        let backup = r.guard.store.original_path(&sha(b"orig-v1"));
        fs::write(&backup, b"").unwrap();
        (r, backup)
    }

    #[test]
    fn a_damaged_or_lost_backup_is_never_written_into_the_game() {
        let (mut r, backup) = with_damaged_backup();
        for lost in [false, true] {
            if lost {
                fs::remove_file(&backup).unwrap();
            }
            let (events, errors) = r.guard.uninstall(&r.cfg.dirs);
            assert_eq!((events.len(), errors.len()), (0, 1), "lost: {lost}");
            assert_eq!(r.content(), b"patched-v1");
        }
    }

    #[test]
    fn a_damaged_backup_is_no_error_when_nothing_needs_restoring() {
        let (mut r, _) = with_damaged_backup();
        r.overwrite(b"orig-v2");
        let (events, errors) = r.guard.uninstall(&r.cfg.dirs);
        assert_eq!((events.len(), errors.len()), (0, 0));
        assert_eq!(r.content(), b"orig-v2");
    }

    #[test]
    fn a_folder_with_a_damaged_backup_can_still_be_removed() {
        let (mut r, _) = with_damaged_backup();
        let dir = r.cfg.dirs[0].clone();
        let out = r.guard.remove_dir(&dir);
        assert_eq!((out.0.len(), out.1.len()), (0, 1));
        assert!(!r.guard.store.load_state().backups.contains_key(&path_key(&r.file)));
        assert_eq!(r.content(), b"patched-v1");
    }

    #[test]
    fn a_damaged_backup_is_made_again_from_the_original() {
        let (mut r, backup) = with_damaged_backup();
        r.overwrite(b"orig-v1");
        assert_eq!(r.check().0, Status::Patched);
        assert_eq!(fs::read(backup).unwrap(), b"orig-v1");
    }

    /// Folders with the same original share one cached copy: a new copy that turns out to hold
    /// something else must not cost them the old one.
    #[test]
    fn a_copy_that_does_not_match_leaves_the_cached_original() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        let backup = r.guard.store.original_path(&sha(b"orig-v1"));
        fs::create_dir_all(backup.parent().unwrap()).unwrap();
        // Stands for a copy another folder relies on that does not read right just now.
        fs::write(&backup, b"kept").unwrap();
        replace_during_download(&r);
        assert_eq!(r.check().0, Status::Busy);
        assert_eq!(fs::read(&backup).unwrap(), b"kept");
        assert!(!temp_path(&backup).exists());
    }

    #[test]
    fn state_survives_a_restart() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        r.overwrite(b"orig-v1");
        let mut again = Guard::new(r.guard.store.clone(), Fake::default(), DesktopHost);
        again.settle = Duration::ZERO;
        let (reps, evs) = again.check_all(&r.cfg, Opts::default(), None);
        assert_eq!((reps[0].files[0].status, evs.len()), (Status::Patched, 1));
        assert_eq!(r.content(), b"patched-v1");
    }

    #[test]
    fn recently_modified_file_is_left_to_settle() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.guard.settle = Duration::from_secs(3600);
        assert_eq!(r.check(), (Status::Busy, vec![]));
        assert_eq!(r.content(), b"orig-v1");
    }

    #[test]
    fn a_file_the_guard_just_wrote_needs_no_settling() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        r.guard.settle = Duration::from_secs(3600);
        assert_eq!(r.check().0, Status::Patched, "seconds old, but our own");
        r.guard.uninstall(&r.cfg.dirs);
        assert_eq!(fs::read(&r.file).unwrap(), b"orig-v1");
        assert_eq!(r.check().0, Status::Patched, "so is a restored original");
        fs::write(&r.file, b"orig-v1 half writ").unwrap();
        assert_eq!(r.check().0, Status::Busy, "somebody else's write still settles");
    }

    #[test]
    fn a_write_right_after_the_guards_own_still_settles() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.guard.settle = Duration::from_secs(3600);
        // A patch and a restored original, each overwritten before the guard looked at its own
        // file again: by something shorter, and by something of the same size and write time.
        for (ours, theirs) in
            [("patched-v1", "patch"), ("patched-v1", "PATCHED-V1"), ("orig-v1", "ORIG-V1")]
        {
            fs::write(&r.file, ours).unwrap();
            let at = fs::metadata(&r.file).unwrap().modified().unwrap();
            fs::write(&r.file, theirs).unwrap();
            fs::File::options().write(true).open(&r.file).unwrap().set_modified(at).unwrap();
            r.guard.note_written(&r.file, &sha(ours.as_bytes()));
            assert_eq!(r.check().0, Status::Busy, "{theirs}");
        }
    }

    #[test]
    fn nothing_is_installed_while_its_backup_cannot_be_recorded() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        // A folder where the temp file of state.json goes: saving fails.
        let blocker = r.guard.store.base().join("state.json.tmp");
        fs::create_dir(&blocker).unwrap();
        assert_eq!((r.check().0, r.content()), (Status::Error, b"orig-v1".to_vec()));
        fs::remove_dir(&blocker).unwrap();
        assert_eq!((r.check().0, r.content()), (Status::Patched, b"patched-v1".to_vec()));
    }

    #[test]
    fn restoring_asks_for_every_file() {
        struct No;
        impl Host for No {
            fn replaceable(&self, _: &Path) -> bool {
                false
            }
        }
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        r.guard.host = Box::new(No);
        let (events, errors) = r.guard.uninstall(&r.cfg.dirs);
        assert_eq!((events.len(), errors.len(), r.content()), (0, 1, b"patched-v1".to_vec()));
        // Putting back a missing file needs the same permission.
        fs::remove_file(&r.file).unwrap();
        let (events, errors) = r.guard.uninstall(&r.cfg.dirs);
        assert_eq!((events.len(), errors.len(), r.file.exists()), (0, 1, false));
        r.guard.host = Box::new(DesktopHost);
        assert_eq!(r.guard.uninstall(&r.cfg.dirs).0.len(), 1, "still restorable afterwards");
    }

    #[cfg(windows)]
    #[test]
    fn file_held_by_the_game_is_retried_not_broken() {
        use std::os::windows::fs::OpenOptionsExt;
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        // FILE_SHARE_READ only: readable, but it cannot be replaced.
        let held = fs::File::options().read(true).share_mode(1).open(&r.file).unwrap();
        assert_eq!(r.check(), (Status::Busy, vec![]));
        assert_eq!(r.content(), b"orig-v1");
        // Nothing was copied into the game folder just to fail (no temp file left behind).
        let dir = r.file.parent().unwrap().to_path_buf();
        let tmp = fs::read_dir(&dir)
            .unwrap()
            .flatten()
            .any(|e| e.file_name().to_string_lossy().ends_with(".wwmpg-tmp"));
        assert!(!tmp);
        // While it stays locked the retry backs off: 5 s, 10 s, 20 s…
        assert_eq!(r.guard.locked_retry(), Some(Duration::from_secs(5)));
        r.check();
        assert_eq!(r.guard.locked_retry(), Some(Duration::from_secs(10)));
        r.check();
        assert_eq!(r.guard.locked_retry(), Some(Duration::from_secs(20)));
        drop(held);
        assert_eq!(r.check(), (Status::Patched, vec![installed()]));
        assert_eq!(r.content(), b"patched-v1");
        assert_eq!(r.guard.locked_retry(), None, "back to the normal poll");
    }

    #[test]
    fn times_before_1970_stay_distinct() {
        let before = |s| UNIX_EPOCH - Duration::from_secs(s);
        assert_ne!(signed_nanos(before(1)), signed_nanos(before(2)));
        assert_eq!(signed_nanos(before(1)), -1_000_000_000);
        assert_eq!(signed_nanos(UNIX_EPOCH + Duration::from_secs(1)), 1_000_000_000);
    }

    #[test]
    fn hashes_survive_a_restart() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        // The install drops the file's cached hash; the next pass reads it once and keeps it.
        let key = r.file.to_string_lossy().into_owned();
        assert!(!r.guard.store.load_hashes().contains_key(&key));
        r.check();
        let saved = r.guard.store.load_hashes();
        assert_eq!(saved.get(&key).map(|e| e.sha256.as_str()), Some(sha(b"patched-v1").as_str()));
        // A fresh guard (the next start) takes the stored hash instead of reading the file: a
        // planted entry for the current size and times is believed as is.
        let mut fake = saved.clone();
        fake.get_mut(&key).unwrap().sha256 = "0".repeat(64);
        r.guard.store.save_hashes(&fake).unwrap();
        let mut g = Guard::new(r.guard.store.clone(), Fake::default(), DesktopHost);
        let meta = fs::metadata(&r.file).unwrap();
        assert_eq!(g.hash(&r.file, &meta).unwrap(), "0".repeat(64));
        // Entries for files that are gone are dropped when saved.
        g.hashes.insert(
            r.file.with_file_name("gone").to_string_lossy().into_owned(),
            saved[&key].clone(),
        );
        g.hashes_dirty = true;
        g.flush();
        assert_eq!(r.guard.store.load_hashes().len(), saved.len());
    }

    #[test]
    fn an_offline_release_is_retried_less_and_less_often() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.error_ttl = Duration::from_secs(60);
        for _ in 0..4 {
            // No manifest: every forced fetch fails.
            *r.guard.remote.build.borrow_mut() = None;
            let _ = r.guard.remote_entry(Profile::Global, NAME, Duration::from_secs(3600));
            r.guard.manifests.get_mut(&Profile::Global).unwrap().0 =
                Instant::now() - Duration::from_secs(3600);
        }
        assert_eq!(r.guard.manifest_failures[&Profile::Global], 4);
        // After 4 failures the next attempt waits 8 min (60 s doubled three times)…
        r.guard.manifests.get_mut(&Profile::Global).unwrap().0 =
            Instant::now() - Duration::from_secs(7 * 60);
        let fetches = r.guard.remote.fetches.get();
        let _ = r.guard.remote_entry(Profile::Global, NAME, Duration::from_secs(3600));
        assert_eq!(r.guard.remote.fetches.get(), fetches, "not yet");
        // …and a success resets it.
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.guard.manifests.get_mut(&Profile::Global).unwrap().0 =
            Instant::now() - Duration::from_secs(9 * 60);
        assert!(r.guard.remote_entry(Profile::Global, NAME, Duration::from_secs(3600)).is_ok());
        assert!(!r.guard.manifest_failures.contains_key(&Profile::Global));
    }

    /// A host that says what the test tells it to, e.g. "the game is running" on Android.
    #[derive(Clone, Default)]
    struct FakeHost {
        busy: std::rc::Rc<Cell<bool>>,
        asked: std::rc::Rc<RefCell<Vec<PathBuf>>>,
    }

    impl Host for FakeHost {
        fn replaceable(&self, path: &Path) -> bool {
            self.asked.borrow_mut().push(path.to_path_buf());
            !self.busy.get()
        }
    }

    fn with_host(installed: &[u8]) -> (Rig, FakeHost) {
        let mut r = Rig::new(installed);
        let host = FakeHost::default();
        r.guard = Guard::new(r.guard.store.clone(), Fake::default(), host.clone());
        r.guard.settle = Duration::ZERO;
        (r, host)
    }

    #[test]
    fn nothing_is_installed_while_the_host_says_no() {
        let (mut r, host) = with_host(b"orig-v1");
        let seen = record(&mut r);
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        host.busy.set(true);
        assert_eq!(r.check(), (Status::Busy, vec![]));
        assert_eq!(r.content(), b"orig-v1");
        assert_eq!(seen.borrow().last(), Some(&Stage::Waiting));
        assert!(!seen.borrow().contains(&Stage::Installing));
        assert!(r.guard.locked_retry().is_some(), "looked at again soon");
        // The game is closed: installed from the copy downloaded before.
        host.busy.set(false);
        assert_eq!(r.check(), (Status::Patched, vec![installed()]));
        assert_eq!(r.content(), b"patched-v1");
        assert_eq!(r.guard.remote.downloads.get(), 1);
        assert_eq!(r.guard.locked_retry(), None);
    }

    #[test]
    fn a_reverted_file_waits_for_the_host_too() {
        let (mut r, host) = with_host(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        r.overwrite(b"orig-v1");
        host.busy.set(true);
        assert_eq!(r.check(), (Status::Busy, vec![]), "no event before it is really back");
        assert_eq!(r.content(), b"orig-v1");
        host.busy.set(false);
        assert_eq!(
            r.check().1,
            vec![Event::Restored { profile: Profile::Global, name: NAME.into() }]
        );
        assert_eq!(r.content(), b"patched-v1");
    }

    #[test]
    fn the_host_is_asked_only_about_a_file_to_be_replaced() {
        let (mut r, host) = with_host(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        r.check();
        assert_eq!(*host.asked.borrow(), [r.file.clone()]);
        r.check();
        assert_eq!(host.asked.borrow().len(), 1, "a patched file needs nothing");
        r.overwrite(b"orig-v2");
        r.check();
        assert_eq!(host.asked.borrow().len(), 1, "an unknown file is not touched");
    }

    #[test]
    fn the_locked_retry_never_waits_more_than_five_minutes() {
        let (mut r, host) = with_host(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        host.busy.set(true);
        let mut last = Duration::ZERO;
        for _ in 0..40 {
            r.check();
            let wait = r.guard.locked_retry().unwrap();
            assert!(wait >= last && wait <= LOCKED_RETRY_MAX);
            last = wait;
        }
        assert_eq!(last, LOCKED_RETRY_MAX);
    }

    #[test]
    fn a_missing_file_is_reported_and_not_created() {
        let mut r = Rig::new(b"orig-v1");
        r.guard.remote.publish(b"orig-v1", b"patched-v1");
        fs::remove_file(&r.file).unwrap();
        assert_eq!(r.check(), (Status::Missing, vec![]));
        assert!(!r.file.exists());
        assert_eq!(r.guard.remote.downloads.get(), 0);
    }

    /// Android has no creation time: the change time must catch a file swapped for another of
    /// the same size and write time.
    #[cfg(unix)]
    #[test]
    fn a_swapped_file_with_the_same_size_and_mtime_is_noticed() {
        let mut r = Rig::new(b"orig-v1");
        let before = fs::metadata(&r.file).unwrap();
        assert_eq!(r.guard.hash(&r.file.clone(), &before).unwrap(), sha(b"orig-v1"));
        std::thread::sleep(Duration::from_millis(20));
        let other = r.file.with_file_name("other");
        fs::write(&other, b"ORIG-V1").unwrap();
        let f = fs::File::options().write(true).open(&other).unwrap();
        f.set_modified(before.modified().unwrap()).unwrap();
        fs::rename(&other, &r.file).unwrap();
        let after = fs::metadata(&r.file).unwrap();
        assert_eq!(
            (after.len(), after.modified().unwrap()),
            (before.len(), before.modified().unwrap())
        );
        assert_eq!(r.guard.hash(&r.file.clone(), &after).unwrap(), sha(b"ORIG-V1"));
    }
}

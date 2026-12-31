//! The background threads: the guard thread watches the guarded folders and runs the guard
//! whenever a file changes, on a slow poll (in case a change notification is lost), and on
//! request; the update thread looks for a newer Patch Guard and downloads it (see `update.rs`).
use crate::guard::{Guard, Opts};
use crate::host::DesktopHost;
use crate::i18n::{self, Lang};
use crate::locations::{self, Move};
use crate::model::{DirReport, Event, LogLine, LogMsg, Stage, Status, Task, TaskKind};
use crate::remote::HttpRemote;
use crate::store::{Config, Store};
use crate::update::{self, Pending, Updates};
use notify::{RecommendedWatcher, RecursiveMode, Watcher};
use serde::Serialize;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::mpsc::{self, Receiver, RecvTimeoutError, Sender};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

/// Sent with every request to the release server.
const USER_AGENT: &str = concat!("wwm-patch-guard/", env!("CARGO_PKG_VERSION"));
/// Fallback poll. Costs one `metadata` call per file: hashes are cached by size + mtime.
const POLL: Duration = Duration::from_secs(30);
/// Re-check sooner while a file is still being written or is locked.
const RETRY: Duration = Duration::from_secs(5);
/// After a change notification, wait for the folder to go quiet…
const DEBOUNCE: Duration = Duration::from_secs(2);
/// …but not forever, if the patcher keeps writing other files there.
const DEBOUNCE_MAX: Duration = Duration::from_secs(30);
/// A config write is attempted this many times, this far apart, before it is reported.
const CONFIG_TRIES: u32 = 3;
const CONFIG_RETRY: Duration = Duration::from_millis(300);
/// Shortest time between two window refreshes caused by download percentages.
const PROGRESS_TICK: Duration = Duration::from_millis(100);
/// History lines kept (and saved to `history.json`).
const LOG_MAX: usize = 500;
/// First app-update check after start (let the guard's first pass go first)…
const UPDATE_FIRST: Duration = Duration::from_secs(20);
/// …then this often.
const UPDATE_EVERY: Duration = Duration::from_secs(6 * 60 * 60);

type OnChange = Arc<dyn Fn(&[Event]) + Send + Sync>;

pub enum Msg {
    /// Something changed in a watched folder.
    Fs,
    Check {
        force_remote: bool,
    },
    /// Install the latest release into this folder even over unknown files.
    ForceInstall(PathBuf),
    /// Put the original files back (the caller pauses the guard first).
    Uninstall,
    /// Stop guarding this folder: restore its originals, forget its backups and drop it from
    /// the config. A folder whose files cannot be restored yet stays guarded.
    RemoveFolder(PathBuf),
    /// The config changed: re-watch folders and re-check.
    Reload,
}

#[derive(Serialize, Clone, Default, Debug)]
pub struct Snapshot {
    pub dirs: Vec<DirReport>,
    pub paused: bool,
    pub auto_update: bool,
    /// The window shows "checking" (passes the user or a file change asked for).
    pub checking: bool,
    /// A pass is running, routine polls included: it may be writing game files. This, not
    /// `checking`, is what quitting waits for.
    pub running: bool,
    pub last_check: Option<u64>,
    /// Shared, so a snapshot copy per progress tick does not clone up to `LOG_MAX` lines.
    pub log: Arc<Vec<LogLine>>,
    /// Self-update switch (`Config::auto_update_app`).
    pub auto_update_app: bool,
    /// Install it on quit / next start without asking (`Config::auto_install_app`).
    pub auto_install_app: bool,
    /// A newer Patch Guard is downloaded, verified and waiting: its version.
    pub app_update: Option<String>,
    pub app_update_checking: bool,
    /// Outcome of the last app-update check, for the Settings page.
    pub app_update_note: Option<AppNote>,
    /// The language the dirs' details were last phrased in.
    pub lang: Lang,
    /// Downloads / installs running or just finished (the Home "Aktivitas" card).
    pub tasks: Vec<Task>,
}

impl Snapshot {
    /// Put `kind`'s row at `stage` (one row per profile, one for the app update).
    fn set_task(&mut self, kind: TaskKind, stage: Stage) {
        let at = unix_now();
        let same = |t: &Task| match (&t.kind, &kind) {
            (TaskKind::AppUpdate { .. }, TaskKind::AppUpdate { .. }) => true,
            (a, b) => a == b,
        };
        match self.tasks.iter_mut().find(|t| same(t)) {
            Some(t) => *t = Task { kind, stage, at },
            None => self.tasks.push(Task { kind, stage, at }),
        }
    }

    fn drop_app_task(&mut self) {
        self.tasks.retain(|t| !matches!(t.kind, TaskKind::AppUpdate { .. }));
    }
}

/// The outcome of an app-update check, phrased when shown (so it follows a language switch).
#[derive(Serialize, Clone, Debug, PartialEq, Eq)]
pub enum AppNote {
    Downloaded(String),
    UpToDate,
    /// The error text (from the network or the release check).
    CheckFailed(String),
    /// This version's installer failed before; not fetched again automatically.
    SkippedFailed(String),
    InstallFailed {
        version: String,
        code: Option<i32>,
    },
}

impl Snapshot {
    /// Copy the Settings switches from the saved config.
    fn show_switches(&mut self, cfg: &Config) {
        self.paused = cfg.paused;
        self.auto_update = cfg.auto_update;
        self.auto_update_app = cfg.auto_update_app;
        self.auto_install_app = cfg.auto_install_app;
    }
}

impl AppNote {
    pub fn text(&self) -> String {
        match self {
            AppNote::Downloaded(v) => {
                tf!("engine.version_is_downloaded_and", v = v)
            }
            AppNote::UpToDate => {
                let v = update::CURRENT;
                tf!("engine.you_have_the_latest", v = v)
            }
            AppNote::CheckFailed(e) => tf!("engine.check_failed", e = e),
            AppNote::SkippedFailed(v) => tf!("engine.updating_to_v_failed", v = v),
            AppNote::InstallFailed { version, code } => {
                LogMsg::AppUpdateFailed { version: version.clone(), code: *code }.text()
            }
        }
    }
}

pub struct Engine {
    tx: Sender<Msg>,
    update_tx: Sender<()>,
    updates: Arc<Updates>,
    config: Arc<Mutex<Config>>,
    shared: Arc<Mutex<Snapshot>>,
    persist: Persister,
    /// `config.json` could not be read at start (see [`Engine::config_error`]).
    config_error: Option<String>,
}

impl Engine {
    /// `on_change` runs on the engine thread after every pass, with what the guard did.
    /// `first_pass_after`: how long to wait before the first pass (autostart at login waits a
    /// little, so the guard does not add disk and network load while Windows is starting).
    pub fn start(
        store: Store,
        first_pass_after: Duration,
        on_change: impl Fn(&[Event]) + Send + Sync + 'static,
    ) -> Engine {
        let on_change: OnChange = Arc::new(on_change);
        let (cfg, bad) = store.load_config_checked();
        // Before any thread phrases a status detail or a history line.
        i18n::set(cfg.language);
        let config_error = bad.map(|kept| match kept {
            Ok(p) => tf!("engine.config_was_unreadable", path = p.display()),
            Err(e) => tf!("engine.config_was_unreadable_not_kept", e = e),
        });
        let shared = Arc::new(Mutex::new(Snapshot {
            lang: cfg.language,
            paused: cfg.paused,
            auto_update: cfg.auto_update,
            checking: !cfg.dirs.is_empty() && first_pass_after.is_zero(),
            log: Arc::new(store.load_history()),
            auto_update_app: cfg.auto_update_app,
            auto_install_app: cfg.auto_install_app,
            ..Snapshot::default()
        }));
        let config = Arc::new(Mutex::new(cfg));
        let persist =
            Persister::start(store.clone(), config.clone(), shared.clone(), on_change.clone());
        let (tx, rx) = mpsc::channel();
        let worker = Worker {
            rx,
            tx: tx.clone(),
            store: store.clone(),
            config: config.clone(),
            shared: shared.clone(),
            persist: persist.clone(),
            first_pass_after,
        };
        let guard_change = on_change.clone();
        thread::Builder::new()
            .name("guard".into())
            .spawn(move || worker.run(guard_change))
            .expect("spawn guard thread");

        let updates = Arc::new(Updates::new(store.base()));
        let (update_tx, update_rx) = mpsc::channel();
        let updater = Updater {
            rx: update_rx,
            updates: updates.clone(),
            config: config.clone(),
            shared: shared.clone(),
            persist: persist.clone(),
        };
        thread::Builder::new()
            .name("app-update".into())
            .spawn(move || updater.run(&*on_change))
            .expect("spawn update thread");
        if let Some(e) = &config_error {
            push_log(&mut shared.lock().unwrap(), e.clone(), None);
            persist.history();
        }
        Engine { tx, update_tx, updates, config, shared, persist, config_error }
    }

    /// Set when `config.json` existed but could not be read at start: the defaults are in
    /// use and the old file was copied to `config.json.bad`. Shown once in the window.
    pub fn config_error(&self) -> Option<String> {
        self.config_error.clone()
    }

    /// Look for a newer Patch Guard now (also when automatic updates are off).
    pub fn check_app_update(&self) {
        let _ = self.update_tx.send(());
    }

    /// The downloaded update waiting to be installed, if any.
    pub fn pending_update(&self) -> Option<Pending> {
        self.updates.pending()
    }

    /// The guard is in the middle of a pass (it may be writing game files).
    pub fn busy(&self) -> bool {
        // A queued config / history write counts too: quitting must not cut it short.
        self.lock_shared().running || self.persist.pending()
    }

    /// Just the waiting update's version (what the tray needs, without copying the history).
    pub fn app_update(&self) -> Option<String> {
        self.lock_shared().app_update.clone()
    }

    pub fn snapshot(&self) -> Snapshot {
        self.lock_shared().clone()
    }

    /// The snapshot lock, for the UI thread. Debug builds print when waiting for it took long:
    /// that is the "Not Responding" symptom (something holds the lock across slow I/O).
    fn lock_shared(&self) -> std::sync::MutexGuard<'_, Snapshot> {
        #[cfg(debug_assertions)]
        {
            let t = Instant::now();
            let g = self.shared.lock().unwrap();
            if t.elapsed() > Duration::from_millis(50) {
                eprintln!("[wwm-perf] waited {:?} for the snapshot lock", t.elapsed());
            }
            g
        }
        #[cfg(not(debug_assertions))]
        self.shared.lock().unwrap()
    }

    pub fn config(&self) -> Config {
        self.config.lock().unwrap().clone()
    }

    pub fn send(&self, msg: Msg) {
        let _ = self.tx.send(msg);
    }

    pub fn clear_log(&self) {
        Arc::make_mut(&mut self.shared.lock().unwrap().log).clear();
        self.persist.history();
    }

    /// Change the config, persist it and make the engine pick it up.
    /// The switches in the snapshot follow at once (the window refreshes from it right after),
    /// not only when the next guard pass ends.
    pub fn update_config(&self, f: impl FnOnce(&mut Config)) -> Result<(), String> {
        let mut cfg = self.config.lock().unwrap();
        f(&mut cfg);
        // Published while the config is still locked. Lock order everywhere: config, then
        // snapshot — so the guard thread, which publishes the same way, cannot slip an older
        // config in between.
        self.shared.lock().unwrap().show_switches(&cfg);
        drop(cfg);
        // The disk write (with an fsync) happens on the persist thread: this runs on the UI
        // thread, and the disk may be busy copying game files. A failed write is logged there.
        self.persist.config();
        self.send(Msg::Reload);
        Ok(())
    }
}

/// History lines of a pass: the text, and what it says if the language changes.
type Lines = Vec<(String, Option<LogMsg>)>;

#[derive(Default)]
struct Batch {
    fs: bool,
    force_remote: bool,
    force_dir: Option<PathBuf>,
    uninstall: bool,
    remove: Vec<PathBuf>,
    reload: bool,
}

impl Batch {
    /// Nothing asked for this pass: the poll timer ran out.
    fn is_routine(&self) -> bool {
        !(self.fs
            || self.force_remote
            || self.force_dir.is_some()
            || self.uninstall
            || !self.remove.is_empty()
            || self.reload)
    }

    fn absorb(&mut self, m: Msg) {
        match m {
            Msg::Fs => self.fs = true,
            Msg::Check { force_remote } => self.force_remote |= force_remote,
            Msg::ForceInstall(dir) => {
                self.force_remote = true;
                self.force_dir = Some(dir);
            }
            Msg::Uninstall => self.uninstall = true,
            Msg::RemoveFolder(dir) => {
                if !self.remove.contains(&dir) {
                    self.remove.push(dir);
                }
            }
            Msg::Reload => self.reload = true,
        }
    }
}

struct Worker {
    rx: Receiver<Msg>,
    tx: Sender<Msg>,
    store: Store,
    config: Arc<Mutex<Config>>,
    shared: Arc<Mutex<Snapshot>>,
    persist: Persister,
    first_pass_after: Duration,
}

impl Worker {
    fn run(self, on_change: OnChange) {
        // Automatic passes (a file change, the poll) stay out of the game's way; a pass the
        // user asked for runs at normal priority so it finishes quickly (switched per pass).
        background_priority(true);
        let mut bg = true;
        let mut guard = Guard::new(self.store.clone(), HttpRemote::new(USER_AGENT), DesktopHost);
        self.report_progress(&mut guard, on_change.clone());
        let mut watcher = self.watcher();
        let mut watched: Vec<PathBuf> = Vec::new();
        let mut first = true;
        let mut wait = self.first_pass_after;
        loop {
            let Some(mut batch) = self.next_batch(wait, first) else { return };
            first = false;

            let mut cfg = self.config.lock().unwrap().clone();
            // Looked at on every pass, not only at start: a game update can move the locale
            // folder while the app runs. A few metadata calls, with no lock held.
            let moved = locations::moves(&cfg.dirs);
            // Every pass counts as running (quitting waits for it); only a routine poll skips the
            // "checking" flash and the wake-up of the window before it (most polls change
            // nothing and cost a few metadata calls).
            let routine = batch.is_routine() && moved.is_empty();
            self.begin_pass(routine);
            // Before anything below restores files: an uninstall would put the old originals
            // back into the folder the game no longer uses.
            if !moved.is_empty() {
                cfg = self.follow(&mut guard, &moved, &mut batch);
            }
            if batch.reload || !moved.is_empty() {
                rewatch(watcher.as_mut(), &mut watched, &cfg);
            }
            if !routine {
                on_change(&[]);
            }

            let mut lines = Lines::new();
            let remove = std::mem::take(&mut batch.remove);
            let (mut events, removed) =
                self.release(&mut guard, &mut cfg, batch.uninstall, remove, &mut lines);
            if removed {
                rewatch(watcher.as_mut(), &mut watched, &cfg);
            }
            let user_asked = batch.force_remote || batch.force_dir.is_some();
            if bg == user_asked {
                bg = !user_asked;
                background_priority(bg);
            }
            let opts = Opts { force_remote: batch.force_remote, ..Opts::default() };
            let (dirs, ev) = guard.check_all(&cfg, opts, batch.force_dir.as_deref());
            events.extend(ev);
            lines.extend(events.iter().map(|e| {
                let m = LogMsg::from(e);
                (m.text(), Some(m))
            }));

            let busy = dirs.iter().flat_map(|d| &d.files).any(|f| f.status == Status::Busy);
            // A file the game keeps open is retried less and less often (nothing is copied
            // meanwhile); one still being written, soon.
            wait = guard.locked_retry().unwrap_or(if busy { RETRY } else { POLL });

            self.publish(dirs, lines);
            on_change(&events);
        }
    }

    /// Show what the guard is doing while a pass runs.
    fn report_progress(&self, guard: &mut Guard<HttpRemote>, change: OnChange) {
        let shared = self.shared.clone();
        let mut last_tick: Option<Instant> = None;
        guard.on_progress(move |profile, stage| {
            shared.lock().unwrap().set_task(TaskKind::Patch { profile }, stage.clone());
            // Download percentages arrive faster than the window needs them; the snapshot
            // above is always current, so only the wake-up of the window is rationed.
            // Every other stage change is shown at once.
            if matches!(stage, Stage::Downloading { percent } if *percent != 0 && *percent < 100) {
                if last_tick.is_some_and(|t| t.elapsed() < PROGRESS_TICK) {
                    return;
                }
                last_tick = Some(Instant::now());
            }
            change(&[]);
        });
    }

    fn watcher(&self) -> Option<RecommendedWatcher> {
        let tx = self.tx.clone();
        notify::recommended_watcher(move |res: notify::Result<notify::Event>| {
            // Our own temp copies (`.<name>.wwmpg-tmp`) are not news; the rename onto the real
            // name still is.
            if res.is_ok_and(|e| !e.paths.iter().all(|p| is_own_temp(p))) {
                let _ = tx.send(Msg::Fs);
            }
        })
        .ok()
    }

    /// Wait for a message or for `wait` to pass, then collect what arrives with it (file events
    /// come in bursts). `None`: the engine is gone.
    fn next_batch(&self, wait: Duration, reload: bool) -> Option<Batch> {
        let mut batch = Batch { reload, ..Batch::default() };
        match self.rx.recv_timeout(wait) {
            Ok(m) => batch.absorb(m),
            Err(RecvTimeoutError::Timeout) => {}
            Err(RecvTimeoutError::Disconnected) => return None,
        }
        let started = Instant::now();
        loop {
            let quiet = if batch.fs && started.elapsed() < DEBOUNCE_MAX {
                DEBOUNCE
            } else {
                Duration::ZERO
            };
            match self.rx.recv_timeout(quiet) {
                Ok(m) => batch.absorb(m),
                Err(RecvTimeoutError::Timeout) => return Some(batch),
                Err(RecvTimeoutError::Disconnected) => return None,
            }
        }
    }

    fn begin_pass(&self, routine: bool) {
        let mut s = self.shared.lock().unwrap();
        s.running = true;
        s.checking |= !routine;
        // A pass someone asked for starts with a clean list; a row still waiting for the game
        // to close stays.
        if !routine {
            s.tasks.retain(|t| {
                !matches!(t.kind, TaskKind::Patch { .. })
                    || !matches!(t.stage, Stage::Done | Stage::Failed { .. })
            });
        }
    }

    /// Put originals back: everywhere (`uninstall`), and in the folders to stop guarding,
    /// which leave the config once that worked. Returns the events and whether one left.
    fn release(
        &self,
        guard: &mut Guard<HttpRemote>,
        cfg: &mut Config,
        uninstall: bool,
        remove: Vec<PathBuf>,
        lines: &mut Lines,
    ) -> (Vec<Event>, bool) {
        let not_restored = |e| (tf!("engine.could_not_restore", e = e), None);
        let mut events = Vec::new();
        if uninstall {
            let (ev, errs) = guard.uninstall(&cfg.dirs);
            events.extend(ev);
            lines.extend(errs.into_iter().map(not_restored));
        }
        let mut removed = false;
        for path in remove {
            let Some(dir) = cfg.dirs.iter().find(|d| d.path == path).cloned() else { continue };
            let (ev, errs, gone) = guard.remove_dir(&dir);
            events.extend(ev);
            lines.extend(errs.into_iter().map(not_restored));
            if !gone {
                lines.push((tf!("engine.folder_still_guarded", path = path.display()), None));
                continue;
            }
            // Changed in memory under the lock, written by the persist thread.
            let mut live = self.config.lock().unwrap();
            live.dirs.retain(|d| d.path != path);
            *cfg = live.clone();
            drop(live);
            self.persist.config();
            removed = true;
        }
        (events, removed)
    }

    /// The end of a pass: the reports and history lines go into the snapshot.
    fn publish(&self, dirs: Vec<DirReport>, mut lines: Lines) {
        // The switches as saved now, not as they were when this pass started: a setting
        // changed meanwhile must not be shown with its old value again. The config stays
        // locked until they are published (lock order: config, then snapshot, as in
        // `Engine::update_config`), so no newer save can land in between.
        let latest = self.config.lock().unwrap();
        let mut s = self.shared.lock().unwrap();
        // The details are phrased in the current language: right after a switch every
        // known problem would look new, so that pass logs none.
        let lang = i18n::get();
        lines.extend(problem_lines(&s.dirs, s.lang, &dirs, lang).into_iter().map(|t| (t, None)));
        s.lang = lang;
        let now = unix_now();
        let log_changed = !lines.is_empty();
        if log_changed {
            let log = Arc::make_mut(&mut s.log);
            log.extend(lines.into_iter().map(|(text, msg)| LogLine::new(now, text, msg)));
            let extra = log.len().saturating_sub(LOG_MAX);
            log.drain(..extra);
        }
        s.dirs = dirs;
        s.show_switches(&latest);
        s.checking = false;
        // Queued before the pass counts as finished, under the lock: `busy()` must never
        // see "idle" while this pass's history is still unwritten (quitting waits on it).
        if log_changed {
            self.persist.history();
        }
        s.running = false;
        s.last_check = Some(now);
    }

    /// Guard the folders the game moved its files to instead of the old ones. Returns the
    /// config as it is after that.
    fn follow(&self, guard: &mut Guard<HttpRemote>, moved: &[Move], batch: &mut Batch) -> Config {
        for m in moved {
            guard.forget_dir(&m.from);
        }
        // Applied to the live config, which may have changed since the pass copied it. Only
        // memory is touched under the locks (order: config, then snapshot); the persist
        // thread writes the file.
        let mut live = self.config.lock().unwrap();
        locations::apply_moves(&mut live.dirs, moved);
        let cfg = live.clone();
        // The window shows the new paths now, not only after a pass that may download first.
        move_reports(&mut self.shared.lock().unwrap().dirs, moved);
        drop(live);
        self.persist.config();
        // "Stop guarding" pressed on the old folder means the game's folder, wherever it is.
        // A force install is not carried over: it was confirmed for the file that was there.
        for p in &mut batch.remove {
            if let Some(m) = moved.iter().find(|m| m.from.path == *p) {
                let now = cfg.dirs.iter().find(|d| locations::same_path(&d.path, &m.to));
                *p = now.map_or_else(|| m.to.clone(), |d| d.path.clone());
            }
        }
        cfg
    }
}

/// [`locations::apply_moves`] for the reports of the last pass.
fn move_reports(dirs: &mut Vec<DirReport>, moved: &[Move]) {
    for m in moved {
        let Some(i) = dirs.iter().position(|d| Path::new(&d.path) == m.from.path) else { continue };
        if dirs.iter().any(|d| locations::same_path(Path::new(&d.path), &m.to)) {
            dirs.remove(i);
        } else {
            dirs[i].path = m.to.to_string_lossy().into_owned();
        }
    }
}

struct Updater {
    rx: Receiver<()>,
    updates: Arc<Updates>,
    config: Arc<Mutex<Config>>,
    shared: Arc<Mutex<Snapshot>>,
    persist: Persister,
}

impl Updater {
    fn run(self, on_change: &dyn Fn(&[Event])) {
        background_priority(true);
        let remote = HttpRemote::new(USER_AGENT);
        // A download from an earlier run may still be waiting.
        self.shared.lock().unwrap().app_update = self.updates.pending().map(|p| p.info.version);
        // A version whose installer failed: not downloaded again automatically, only when
        // the user presses "Periksa update".
        // Kept in `update-failed.json`, so it survives restarts.
        let mut failed_version: Option<String> = self.updates.failed_version();
        if let Some(r) = self.updates.take_result() {
            let msg = if r.ok {
                failed_version = None;
                self.updates.set_failed_version(None);
                LogMsg::AppUpdated { version: r.version.clone() }
            } else {
                failed_version = Some(r.version.clone());
                self.updates.set_failed_version(Some(&r.version));
                LogMsg::AppUpdateFailed { version: r.version.clone(), code: r.code }
            };
            let mut s = self.shared.lock().unwrap();
            if !r.ok {
                s.app_update_note =
                    Some(AppNote::InstallFailed { version: r.version, code: r.code });
            }
            push_log(&mut s, msg.text(), Some(msg));
            // Queued under the lock, so `busy()` never misses this write (as in the guard pass).
            self.persist.history();
            drop(s);
            on_change(&[]);
        }
        let mut wait = UPDATE_FIRST;
        // The last automatic failure: logged once, not every six hours while offline.
        let mut last_error: Option<String> = None;
        loop {
            let manual = match self.rx.recv_timeout(wait) {
                Ok(()) => true,
                Err(RecvTimeoutError::Timeout) => false,
                Err(RecvTimeoutError::Disconnected) => return,
            };
            wait = UPDATE_EVERY;
            if !manual && !self.config.lock().unwrap().auto_update_app {
                continue;
            }
            if manual && failed_version.take().is_some() {
                self.updates.set_failed_version(None);
            }
            {
                let mut s = self.shared.lock().unwrap();
                s.app_update_checking = true;
                s.drop_app_task();
            }
            on_change(&[]);

            let mut skipped = None;
            let res = update::check(&remote).and_then(|found| match found {
                Some(rel) if failed_version.as_deref() == Some(rel.info.version.as_str()) => {
                    skipped = Some(rel.info.version);
                    Ok(None)
                }
                Some(rel) => {
                    let kind = TaskKind::AppUpdate { version: rel.info.version.clone() };
                    self.updates
                        .fetch(&remote, &rel, &mut |stage| {
                            self.shared.lock().unwrap().set_task(kind.clone(), stage);
                            on_change(&[]);
                        })
                        .map(Some)
                }
                None => Ok(None),
            });
            let mut line: Option<(String, Option<LogMsg>)> = None;
            let (ready, note) = match res {
                // Not downloaded again, but an installer already here and verified (its helper
                // could not be started) stays offered: "Restart sekarang" can still install it.
                Ok(None) if skipped.is_some() => {
                    last_error = None;
                    (
                        self.updates.pending().map(|p| p.info.version),
                        AppNote::SkippedFailed(skipped.unwrap_or_default()),
                    )
                }
                Ok(Some(p)) => {
                    last_error = None;
                    let v = p.info.version;
                    (Some(v.clone()), AppNote::Downloaded(v))
                }
                Ok(None) => {
                    last_error = None;
                    (None, AppNote::UpToDate)
                }
                Err(e) => {
                    if manual || last_error.as_deref() != Some(e.as_str()) {
                        line = Some((tf!("engine.could_not_check_for", e = e), None));
                    }
                    last_error = Some(e.clone());
                    (self.updates.pending().map(|p| p.info.version), AppNote::CheckFailed(e))
                }
            };
            let mut s = self.shared.lock().unwrap();
            // A finished download is shown by the "siap dipasang" bar instead; a failed one
            // stays in the list with its reason.
            match (&note, s.tasks.iter().find(|t| matches!(t.kind, TaskKind::AppUpdate { .. }))) {
                (AppNote::CheckFailed(e), Some(t)) => {
                    let kind = t.kind.clone();
                    s.set_task(kind, Stage::Failed { error: e.clone() });
                }
                _ => s.drop_app_task(),
            }
            if let Some(v) = ready.as_ref().filter(|v| s.app_update.as_ref() != Some(*v)) {
                let m = LogMsg::AppUpdateReady { version: v.clone() };
                line = Some((m.text(), Some(m)));
            }
            s.app_update = ready;
            s.app_update_checking = false;
            s.app_update_note = Some(note);
            if let Some((text, msg)) = line {
                push_log(&mut s, text, msg);
                self.persist.history();
            }
            drop(s);
            on_change(&[]);
        }
    }
}

/// Append one history line, keep the last `LOG_MAX`, persist.
/// The caller writes it with [`persist_history`] after releasing the snapshot lock.
fn push_log(s: &mut Snapshot, text: String, msg: Option<LogMsg>) {
    let log = Arc::make_mut(&mut s.log);
    log.push(LogLine::new(unix_now(), text, msg));
    let extra = log.len().saturating_sub(LOG_MAX);
    log.drain(..extra);
}

enum Job {
    Config,
    History,
}

/// Writes `config.json` and `history.json` on its own thread, so neither the UI thread nor
/// the guard thread waits for a disk that is busy copying game files. Each write takes the
/// state as it is when it runs (latest wins), and a burst of requests becomes one write.
#[derive(Clone)]
struct Persister {
    tx: Sender<Job>,
    pending: Arc<AtomicUsize>,
}

impl Persister {
    fn start(
        store: Store,
        config: Arc<Mutex<Config>>,
        shared: Arc<Mutex<Snapshot>>,
        on_change: OnChange,
    ) -> Persister {
        let (tx, rx) = mpsc::channel::<Job>();
        let pending = Arc::new(AtomicUsize::new(0));
        let counter = pending.clone();
        thread::Builder::new()
            .name("persist".into())
            .spawn(move || {
                while let Ok(first) = rx.recv() {
                    let (mut cfg, mut hist, mut n) = (false, false, 0);
                    for job in std::iter::once(first).chain(rx.try_iter()) {
                        n += 1;
                        match job {
                            Job::Config => cfg = true,
                            Job::History => hist = true,
                        }
                    }
                    let mut failed = false;
                    if cfg {
                        // The state as it is now; a write that fails (an antivirus scan holding
                        // the file, say) is tried again a few times before it is reported.
                        let mut res = Ok(());
                        for attempt in 0..CONFIG_TRIES {
                            if attempt > 0 {
                                thread::sleep(CONFIG_RETRY);
                            }
                            let c = config.lock().unwrap().clone();
                            res = store.save_config(&c);
                            if res.is_ok() {
                                break;
                            }
                        }
                        if let Err(e) = res {
                            let mut s = shared.lock().unwrap();
                            push_log(&mut s, tf!("engine.could_not_save_config", e = e), None);
                            hist = true;
                            failed = true;
                        }
                    }
                    if hist {
                        let log = shared.lock().unwrap().log.clone();
                        let _ = store.save_history(&log);
                    }
                    counter.fetch_sub(n, Ordering::AcqRel);
                    if failed {
                        // The window shows the new history line (the lock is released).
                        on_change(&[]);
                    }
                }
            })
            .expect("spawn persist thread");
        Persister { tx, pending }
    }

    fn send(&self, job: Job) {
        self.pending.fetch_add(1, Ordering::AcqRel);
        if self.tx.send(job).is_err() {
            self.pending.fetch_sub(1, Ordering::AcqRel);
        }
    }

    fn config(&self) {
        self.send(Job::Config);
    }

    fn history(&self) {
        self.send(Job::History);
    }

    /// A write is queued or running.
    fn pending(&self) -> bool {
        self.pending.load(Ordering::Acquire) > 0
    }
}

fn rewatch(watcher: Option<&mut RecommendedWatcher>, watched: &mut Vec<PathBuf>, cfg: &Config) {
    let Some(w) = watcher else { return };
    for p in watched.drain(..) {
        let _ = w.unwatch(&p);
    }
    for d in &cfg.dirs {
        if w.watch(&d.path, RecursiveMode::NonRecursive).is_ok() {
            watched.push(d.path.clone());
        }
    }
}

/// New problems worth a history line. On the pass right after a language switch every detail
/// is phrased anew, so a changed detail alone does not count then; new files and status
/// changes still do.
fn problem_lines(old: &[DirReport], old_lang: Lang, new: &[DirReport], lang: Lang) -> Vec<String> {
    new_problems(old, new, old_lang == lang)
}

/// Log a file the first time it turns unknown or fails, not on every poll. `same_lang`: also
/// log when only the detail changed (after a language switch every detail is re-phrased, so
/// then only a new file or a status change counts).
fn new_problems(old: &[DirReport], new: &[DirReport], same_lang: bool) -> Vec<String> {
    let mut out = Vec::new();
    for d in new {
        for f in &d.files {
            if !matches!(f.status, Status::Unknown | Status::Error) {
                continue;
            }
            let before = old
                .iter()
                .find(|o| o.path == d.path)
                .and_then(|o| o.files.iter().find(|x| x.name == f.name));
            if before.is_none_or(|b| b.status != f.status || (same_lang && b.detail != f.detail)) {
                out.push(format!("{}: {}", f.name, f.detail));
            }
        }
    }
    out
}

/// `.<name>.wwmpg-tmp`, the temp file `store::copy_atomic` writes next to a game file.
fn is_own_temp(p: &std::path::Path) -> bool {
    p.file_name()
        .and_then(|n| n.to_str())
        .is_some_and(|n| n.starts_with('.') && n.ends_with(".wwmpg-tmp"))
}

/// Run this thread at background priority (CPU and disk I/O), so hashing and copying 85 MB
/// files never competes with the game.
fn background_priority(on: bool) {
    #[cfg(windows)]
    unsafe {
        use windows::Win32::System::Threading::{
            GetCurrentThread, SetThreadPriority, THREAD_MODE_BACKGROUND_BEGIN,
            THREAD_MODE_BACKGROUND_END,
        };
        let mode = if on { THREAD_MODE_BACKGROUND_BEGIN } else { THREAD_MODE_BACKGROUND_END };
        let _ = SetThreadPriority(GetCurrentThread(), mode);
    }
    #[cfg(not(windows))]
    let _ = on;
}

fn unix_now() -> u64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_secs()).unwrap_or(0)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::model::{Client, FileReport, Profile};

    fn dirs(detail: &str) -> Vec<DirReport> {
        vec![DirReport {
            profile: Profile::Global,
            client: Client::Launcher,
            path: r"C:\game\locale".into(),
            files: vec![FileReport {
                name: "translate_words_map_en".into(),
                status: Status::Unknown,
                detail: detail.into(),
            }],
        }]
    }

    #[test]
    fn a_problem_is_logged_once_and_not_again_after_a_language_switch() {
        let (old, new) = (dirs("versi tidak cocok"), dirs("versi tidak cocok"));
        assert_eq!(problem_lines(&[], Lang::Id, &old, Lang::Id).len(), 1, "new problem: logged");
        assert!(
            problem_lines(&old, Lang::Id, &new, Lang::Id).is_empty(),
            "same problem: not again"
        );
        let en = dirs("version does not match");
        assert!(problem_lines(&old, Lang::Id, &en, Lang::En).is_empty(), "only re-phrased");
        assert_eq!(problem_lines(&en, Lang::En, &dirs("other"), Lang::En).len(), 1);
    }

    #[test]
    fn a_status_change_during_a_language_switch_is_still_logged() {
        let mut patched = dirs("");
        patched[0].files[0].status = Status::Patched;
        let unknown = dirs("version does not match");
        assert_eq!(problem_lines(&patched, Lang::Id, &unknown, Lang::En).len(), 1);
        // A file not seen before counts as new too.
        assert_eq!(problem_lines(&[], Lang::Id, &unknown, Lang::En).len(), 1);
    }

    #[test]
    fn own_temp_files_and_routine_polls() {
        // Built with `join`, so the test means the same on every host.
        let dir = std::path::Path::new("game").join("locale");
        assert!(is_own_temp(&dir.join(".translate_words_map_en.wwmpg-tmp")));
        assert!(!is_own_temp(&dir.join("translate_words_map_en")));
        assert!(Batch::default().is_routine());
        let mut b = Batch::default();
        b.absorb(Msg::Fs);
        assert!(!b.is_routine());
        assert!(!Batch { reload: true, ..Batch::default() }.is_routine());
    }

    fn wait_idle(engine: &Engine) {
        let t = Instant::now();
        while engine.busy() {
            assert!(t.elapsed() < Duration::from_secs(10), "persist thread never went idle");
            thread::sleep(Duration::from_millis(10));
        }
    }

    #[test]
    fn update_config_returns_at_once_and_is_written_by_the_persist_thread() {
        let tmp = tempfile::tempdir().unwrap();
        let store = Store::new(tmp.path()).unwrap();
        let engine = Engine::start(store.clone(), Duration::from_secs(3600), |_| {});
        assert!(!store.load_config().paused);
        engine.update_config(|c| c.paused = true).unwrap();
        // The window sees the switch immediately, whatever the disk is doing.
        assert!(engine.snapshot().paused);
        wait_idle(&engine);
        assert!(store.load_config().paused, "written after the call returned");
    }

    #[test]
    fn a_burst_of_writes_ends_with_the_latest_state() {
        let tmp = tempfile::tempdir().unwrap();
        let store = Store::new(tmp.path()).unwrap();
        let engine = Engine::start(store.clone(), Duration::from_secs(3600), |_| {});
        for i in 0..50 {
            engine.update_config(|c| c.paused = i % 2 == 0).unwrap();
        }
        engine.update_config(|c| c.paused = false).unwrap();
        wait_idle(&engine);
        assert!(!store.load_config().paused);
        engine.clear_log();
        wait_idle(&engine);
        assert!(store.load_history().is_empty());
    }

    /// A paused engine (so no network) guarding a launcher copy from before game v2.5, with a
    /// backup kept for its locale file. Returns (engine, store, old folder, v2 folder).
    fn engine_before_v2_5(tmp: &Path) -> (Engine, Store, PathBuf, PathBuf) {
        use crate::model::{OVERLAY_LOCALE, OVERLAY_LOCALE_V2};
        let game = tmp.join("wwm_lite");
        let (old, v2) = (game.join(OVERLAY_LOCALE), game.join(OVERLAY_LOCALE_V2));
        std::fs::create_dir_all(&old).unwrap();
        std::fs::write(old.join(EN), b"patched").unwrap();
        let store = Store::new(tmp.join("data")).unwrap();
        let sha = "a".repeat(64);
        std::fs::write(store.original_path(&sha), b"original").unwrap();
        let mut state = crate::store::State::default();
        let key = old.join(EN).to_string_lossy().into_owned();
        state.backups.insert(key.clone(), sha.clone());
        state.installed.insert(key, sha);
        store.save_state(&state).unwrap();
        let dir = crate::store::GuardDir { profile: Profile::Global, path: old.clone() };
        store.save_config(&Config { dirs: vec![dir], paused: true, ..Config::default() }).unwrap();
        let engine = Engine::start(store.clone(), Duration::ZERO, |_| {});
        wait_for(|| engine.snapshot().last_check.is_some());
        assert_eq!(engine.config().dirs[0].path, old);
        (engine, store, old, v2)
    }

    const EN: &str = "translate_words_map_en";

    fn wait_for(done: impl Fn() -> bool) {
        let t = Instant::now();
        while !done() {
            assert!(t.elapsed() < Duration::from_secs(30), "timed out");
            thread::sleep(Duration::from_millis(10));
        }
    }

    /// What the v2.5 update does to the launcher's folders.
    fn game_update(old: &Path, v2: &Path) {
        std::fs::create_dir_all(v2).unwrap();
        std::fs::write(v2.join(EN), b"new original").unwrap();
        std::fs::write(old.join("patch_version.json"), b"1").unwrap();
        std::fs::remove_file(old.join(EN)).unwrap();
    }

    #[test]
    fn a_folder_moved_by_a_game_update_is_followed_while_running() {
        let tmp = tempfile::tempdir().unwrap();
        let (engine, store, old, v2) = engine_before_v2_5(tmp.path());
        game_update(&old, &v2);
        // "Restore originals" must not bring the old file back.
        engine.send(Msg::Uninstall);
        let v2_text = v2.to_string_lossy().into_owned();
        wait_for(|| {
            let s = engine.snapshot();
            !s.running
                && s.dirs.len() == 1
                && s.dirs[0].path == v2_text
                && s.dirs[0].files[0].status != Status::Missing
        });
        wait_idle(&engine);
        let saved = store.load_config();
        assert_eq!(saved.dirs.len(), 1);
        assert_eq!(saved.dirs[0].path, v2);
        assert!(saved.paused, "the rest of the config is kept");
        let state = store.load_state();
        assert!(state.backups.is_empty() && state.installed.is_empty());
        assert!(!old.join(EN).exists(), "nothing written into the old folder");
        assert_eq!(std::fs::read(v2.join(EN)).unwrap(), b"new original");
    }

    #[test]
    fn stopping_a_folder_that_just_moved_stops_the_new_one() {
        let tmp = tempfile::tempdir().unwrap();
        let (engine, store, old, v2) = engine_before_v2_5(tmp.path());
        game_update(&old, &v2);
        engine.send(Msg::RemoveFolder(old.clone()));
        wait_for(|| engine.config().dirs.is_empty());
        wait_idle(&engine);
        assert!(store.load_config().dirs.is_empty());
        assert!(!old.join(EN).exists());
        assert_eq!(std::fs::read(v2.join(EN)).unwrap(), b"new original");
    }

    #[test]
    fn moved_reports_are_renamed_not_doubled() {
        let from =
            crate::store::GuardDir { profile: Profile::Global, path: r"C:\game\locale".into() };
        let moved = [Move { from, to: r"C:\game\v2\locale".into() }];
        let mut one = dirs("x");
        move_reports(&mut one, &moved);
        assert_eq!(one[0].path, r"C:\game\v2\locale");
        let mut two = dirs("x");
        two.extend(one.clone());
        move_reports(&mut two, &moved);
        assert_eq!(two.len(), 1);
        assert_eq!(two[0].path, r"C:\game\v2\locale");
    }

    #[test]
    fn app_notes_follow_the_language() {
        let n = AppNote::Downloaded("0.6.0".into());
        i18n::set(Lang::Id);
        assert!(n.text().contains("sudah diunduh"));
        i18n::set(Lang::En);
        assert!(n.text().contains("downloaded"));
        assert!(
            AppNote::InstallFailed { version: "0.6.0".into(), code: None }
                .text()
                .contains("did not start")
        );
        i18n::set(Lang::Id);
    }
}

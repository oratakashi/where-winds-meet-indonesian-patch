//! The guard loop: the only thread that owns the [`Guard`] and writes files.
use crate::events::{FileState, Incidents};
use crate::game::{self, GameState};
use crate::proto::{Cmd, CmdResult, PROTO, Refusal, Snapshot, TaskView};
use crate::server::Shared;
use crate::system::System;
use crate::{GAME_PACKAGE, VERSION, log, unix_now};
use serde_json::{Value, json};
use std::collections::BTreeMap;
use std::fs;
use std::path::{Path, PathBuf};
use std::sync::mpsc::{Receiver, RecvTimeoutError};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};
use wwm_guard_core::guard::{FileRecord, Guard, Opts};
use wwm_guard_core::host::Host;
use wwm_guard_core::i18n;
use wwm_guard_core::model::{DirReport, Event, FileReport, LogLine, LogMsg, Profile, Status};
use wwm_guard_core::remote::Remote;
use wwm_guard_core::store::{Config, GuardDir, Store};

const POLL: Duration = Duration::from_secs(30);
/// While the game runs or a file is still being written.
const POLL_BUSY: Duration = Duration::from_secs(5);
/// Android does not lock files, so give the updater more time than on a PC to finish one.
const SETTLE: Duration = Duration::from_secs(10);
/// Look at the release again after this much *wall clock* time: the guard's own timers stand
/// still while the device sleeps.
const RELEASE_EVERY: u64 = 6 * 3600;
/// Go back to an older folder layout only when the current one stayed empty this long; an
/// updater that is replacing the file must not send the guard to a leftover copy.
const FALL_BACK: Duration = Duration::from_secs(10 * 60);
const APP_CHECK: Duration = Duration::from_secs(10 * 60);
/// The app must be missing this many checks in a row before the daemon cleans up after it.
const APP_MISSES: u32 = 3;
const STOP_GAME_WAIT: Duration = Duration::from_secs(10);
const HISTORY_MAX: usize = 300;
const EVENTS_JSON: &str = "events.json";

pub type Reply = Box<dyn FnOnce(CmdResult) + Send>;

pub enum Msg {
    Cmd(Cmd, Reply),
    /// The game was opened or closed.
    GameChanged,
    Quit,
}

#[derive(PartialEq, Eq, Debug)]
pub enum Exit {
    Shutdown,
    /// Continue as this binary.
    Reexec(PathBuf),
    /// The app was uninstalled: delete the daemon's data too.
    AppRemoved,
}

/// "Can this file be replaced now?" on Android: only while the game is closed. Remembers which
/// files it said no to in this pass.
struct GameHost {
    system: Arc<dyn System>,
    denied: Arc<Mutex<Vec<PathBuf>>>,
}

impl Host for GameHost {
    fn replaceable(&self, path: &Path) -> bool {
        let free = self.system.game_state() == GameState::Closed;
        if !free {
            self.denied.lock().unwrap_or_else(|e| e.into_inner()).push(path.to_path_buf());
        }
        free
    }
}

pub struct Settings {
    pub store: Store,
    /// `/storage/emulated/0`
    pub storage: PathBuf,
    /// Keep running although the app is not installed (testing over ADB).
    pub standalone: bool,
}

pub struct Runner<R: Remote> {
    guard: Guard<R>,
    set: Settings,
    cfg: Config,
    system: Arc<dyn System>,
    shared: Arc<Shared>,
    denied: Arc<Mutex<Vec<PathBuf>>>,
    incidents: Incidents,
    history: Vec<LogLine>,
    empty_since: Option<Instant>,
    release_at: u64,
    busy: bool,
    app_checked: Instant,
    app_misses: u32,
    /// Incidents (id, rev) the app was woken for.
    told: Vec<(u64, u32)>,
}

/// The snapshot before the first pass.
pub fn first_snapshot(cfg: &Config) -> Snapshot {
    Snapshot {
        proto: PROTO,
        version: VERSION.into(),
        game: GameState::Unknown,
        dir: cfg.dirs.first().map(|d| d.path.to_string_lossy().into_owned()),
        files: Vec::new(),
        paused: cfg.paused,
        auto_update: cfg.auto_update,
        lang: cfg.language,
        task: None,
        incidents: Vec::new(),
        last_check: 0,
        app_release: None,
    }
}

impl<R: Remote + Clone + Send + 'static> Runner<R> {
    pub fn new(
        set: Settings,
        cfg: Config,
        remote: R,
        system: Arc<dyn System>,
        shared: Arc<Shared>,
    ) -> Runner<R> {
        let denied = Arc::new(Mutex::new(Vec::new()));
        let host = GameHost { system: system.clone(), denied: denied.clone() };
        let mut guard = Guard::new(set.store.clone(), remote, host);
        guard.set_settle(SETTLE);
        let s = shared.clone();
        guard.on_progress(move |_, stage| {
            let task = TaskView { stage: stage.clone(), text: stage.text() };
            s.update(|x| x.task = Some(task));
        });
        let incidents = fs::read(set.store.base().join(EVENTS_JSON))
            .ok()
            .and_then(|b| serde_json::from_slice(&b).ok())
            .unwrap_or_default();
        let history = set.store.load_history();
        Runner {
            guard,
            set,
            cfg,
            system,
            shared,
            denied,
            incidents,
            history,
            empty_since: None,
            release_at: 0,
            busy: false,
            app_checked: Instant::now(),
            app_misses: 0,
            told: Vec::new(),
        }
    }

    pub fn run(mut self, rx: &Receiver<Msg>) -> Exit {
        self.pass(false, None);
        loop {
            match rx.recv_timeout(if self.busy { POLL_BUSY } else { POLL }) {
                Ok(Msg::Cmd(cmd, reply)) => {
                    if let Some(exit) = self.command(cmd, reply) {
                        return exit;
                    }
                }
                Ok(Msg::GameChanged) => self.pass(false, None),
                Err(RecvTimeoutError::Timeout) => {
                    self.pass(false, None);
                    if self.app_is_gone() {
                        return Exit::AppRemoved;
                    }
                }
                Ok(Msg::Quit) | Err(RecvTimeoutError::Disconnected) => return Exit::Shutdown,
            }
        }
    }

    fn command(&mut self, cmd: Cmd, reply: Reply) -> Option<Exit> {
        let res = match cmd {
            // Answered by the connection itself.
            Cmd::Snapshot | Cmd::Subscribe | Cmd::ReadLog | Cmd::SetGame { .. } => {
                Ok(self.shared.snapshot())
            }
            Cmd::CheckNow => {
                self.pass(true, None);
                Ok(self.shared.snapshot())
            }
            Cmd::Verify => {
                self.pass(false, None);
                Ok(self.shared.snapshot())
            }
            Cmd::AckEvents { up_to } => {
                self.incidents.ack(up_to);
                self.publish_incidents();
                Ok(Value::Null)
            }
            Cmd::SetConfig { paused, auto_update, lang } => {
                let mut c = self.cfg.clone();
                c.paused = paused.unwrap_or(c.paused);
                c.auto_update = auto_update.unwrap_or(c.auto_update);
                c.language = lang.unwrap_or(c.language);
                let res = self.configure(c);
                if res.is_ok() {
                    // Answer first: the pass may download a new build.
                    reply(res);
                    self.pass(false, None);
                    return None;
                }
                res
            }
            Cmd::ForceInstall { dir } => self.force_install(Path::new(&dir)),
            Cmd::Restore => self.restore(),
            Cmd::CloseGameAndInstall => self.close_game_and_install(),
            Cmd::History => Ok(json!(
                self.history
                    .iter()
                    .map(|l| json!({"at": l.at, "text": l.display()}))
                    .collect::<Vec<_>>()
            )),
            Cmd::ClearHistory => self.clear_history(),
            Cmd::Reexec => match self.system.new_binary() {
                Some(p) => {
                    reply(Ok(Value::Null));
                    return Some(Exit::Reexec(p));
                }
                None => Err(Refusal::new("app_not_found", t!("guardd.app_not_found"))),
            },
            Cmd::Shutdown => {
                reply(Ok(Value::Null));
                return Some(Exit::Shutdown);
            }
        };
        reply(res);
        None
    }

    /// Save `c`, then use it.
    fn configure(&mut self, c: Config) -> CmdResult {
        if let Err(e) = self.set.store.save_config(&c) {
            return Err(Refusal::new("save_failed", tf!("guard.cannot_save_state", e = e)));
        }
        i18n::set(c.language);
        self.cfg = c;
        let (paused, auto_update, lang) =
            (self.cfg.paused, self.cfg.auto_update, self.cfg.language);
        self.shared.update(|s| (s.paused, s.auto_update, s.lang) = (paused, auto_update, lang));
        Ok(Value::Null)
    }

    fn game_found(&self) -> Result<(), Refusal> {
        if self.cfg.dirs.is_empty() {
            return Err(Refusal::new("game_not_found", t!("guardd.game_not_found")));
        }
        Ok(())
    }

    fn force_install(&mut self, dir: &Path) -> CmdResult {
        self.locate();
        self.game_found()?;
        // The user confirmed other files than the ones the game uses now.
        if self.cfg.dirs[0].path != dir {
            self.pass(false, None);
            return Err(Refusal::new("folder_changed", t!("guardd.folder_changed")));
        }
        self.pass(true, Some(dir));
        Ok(self.shared.snapshot())
    }

    fn restore(&mut self) -> CmdResult {
        // First, or originals would go into a folder the game has just left.
        self.locate();
        self.game_found()?;
        if self.system.game_state() != GameState::Closed {
            return Err(Refusal::new("game_running", t!("guardd.game_is_open")));
        }
        // Paused first, or the next pass would install the patch again.
        self.configure(Config { paused: true, ..self.cfg.clone() })?;
        self.clear_denied();
        let (events, errors) = self.guard.uninstall(&self.cfg.dirs);
        let opened = !self.denied.lock().unwrap_or_else(|e| e.into_inner()).is_empty();
        // It may also have been opened during the last copy.
        let restart_game = self.system.game_state() != GameState::Closed;
        self.note(&events);
        self.incidents.drop_open();
        self.pass(false, None);
        if !errors.is_empty() && events.is_empty() {
            let code = if opened { "game_running" } else { "restore_failed" };
            return Err(Refusal::new(code, errors.join("\n")));
        }
        // Empty: there was no backup to put back. The app must not claim otherwise.
        let names: Vec<&str> = events
            .iter()
            .map(
                |(Event::Restored { name, .. }
                 | Event::Installed { name, .. }
                 | Event::Uninstalled { name, .. })| { name.as_str() },
            )
            .collect();
        Ok(json!({
            "restored": names,
            // Only some: why the others were not.
            "failed": errors,
            "restart_game": restart_game && !names.is_empty(),
        }))
    }

    fn close_game_and_install(&mut self) -> CmdResult {
        self.game_found()?;
        if self.cfg.paused {
            return Err(Refusal::new("paused", t!("guardd.guard_is_paused")));
        }
        log::line("closing the game on request");
        self.system.stop_game();
        let until = Instant::now() + STOP_GAME_WAIT;
        while self.system.game_state() != GameState::Closed {
            if Instant::now() >= until {
                return Err(Refusal::new("cannot_close_game", t!("guardd.cannot_close_game")));
            }
            std::thread::sleep(Duration::from_millis(200));
        }
        self.pass(false, None);
        Ok(self.shared.snapshot())
    }

    /// Follow the game's files: they moved once already (game v2.5).
    fn locate(&mut self) {
        let dirs = game::candidates(&self.set.storage, GAME_PACKAGE);
        let cur = self.cfg.dirs.first().map(|d| d.path.clone());
        let cur_at = cur.as_ref().and_then(|c| dirs.iter().position(|d| d == c));
        let Some(best) = dirs.iter().position(|d| game::holds_files(d)) else { return };
        if cur_at == Some(best) {
            self.empty_since = None;
            return;
        }
        if cur_at.is_some_and(|c| best > c)
            && self.empty_since.get_or_insert_with(Instant::now).elapsed() < FALL_BACK
        {
            return;
        }
        self.empty_since = None;
        let to = GuardDir { profile: Profile::Global, path: dirs[best].clone() };
        let old = std::mem::replace(&mut self.cfg.dirs, vec![to]);
        let mut patched = Profile::Global.files().to_vec();
        patched.retain(|n| {
            old.first().is_some_and(|o| self.guard.record(&o.path.join(n)).installed.is_some())
        });
        // Not moved until both files are on disk, and the config last: stopped in between, the
        // next run still has the old folder and starts the move over.
        self.incidents.set_moved(patched.iter().map(|n| n.to_string()));
        let saved = self.save_incidents()
            && match self.set.store.save_config(&self.cfg) {
                Ok(()) => true,
                Err(e) => {
                    log::line(&format!("config.json: {e}"));
                    false
                }
            };
        if !saved {
            self.cfg.dirs = old;
            patched.iter().for_each(|n| self.incidents.move_done(n));
            return;
        }
        log::line(&format!("guarding {}", self.cfg.dirs[0].path.display()));
    }

    /// Drop the records of a folder the game has left once its files are gone too. Until then
    /// they stay: the game may come back to the patched copies there, and only the records
    /// know their originals.
    fn forget_left_folders(&mut self) {
        let Some(cur) = self.cfg.dirs.first().map(|d| d.path.clone()) else { return };
        for path in game::candidates(&self.set.storage, GAME_PACKAGE) {
            let names = Profile::Global.files();
            let known =
                names.iter().any(|n| self.guard.record(&path.join(n)) != FileRecord::default());
            if path != cur && known && !names.iter().any(|n| path.join(n).exists()) {
                self.guard.forget_dir(&GuardDir { profile: Profile::Global, path });
            }
        }
    }

    fn clear_denied(&self) {
        self.denied.lock().unwrap_or_else(|e| e.into_inner()).clear();
    }

    /// Look at both files once and do what the rules say.
    /// `force`: install into that folder even over unknown files, if it is still the one.
    pub(crate) fn pass(&mut self, force_remote: bool, force: Option<&Path>) {
        let now = unix_now();
        self.locate();
        self.forget_left_folders();
        let before: BTreeMap<&str, FileRecord> = match self.cfg.dirs.first() {
            Some(d) => Profile::Global
                .files()
                .iter()
                .map(|n| (*n, self.guard.record(&d.path.join(n))))
                .collect(),
            None => BTreeMap::new(),
        };
        self.clear_denied();
        // Also when the clock went backwards.
        let release_due = now < self.release_at || now - self.release_at >= RELEASE_EVERY;
        if release_due || force_remote {
            self.release_at = now;
        }
        let opts = Opts { force_remote: force_remote || release_due, ..Opts::default() };
        let dir = self.cfg.dirs.first().map(|d| d.path.clone());
        let (reports, events) = self.guard.check_all(&self.cfg, opts, force);
        if opts.force_remote {
            self.look_for_app();
        }
        let game = self.system.game_state();
        let files = reports.into_iter().next().map(|r: DirReport| r.files).unwrap_or_default();
        self.note(&events);
        self.incidents.begin_pass();
        for f in &files {
            self.observe(now, f, &before[f.name.as_str()], &events, game);
        }
        if game == GameState::Closed {
            self.incidents.game_closed(now);
        }
        self.busy = game != GameState::Closed || files.iter().any(|f| f.status == Status::Busy);
        self.save_incidents();
        let list = self.incidents.list().to_vec();
        self.shared.update(|s| {
            s.game = game;
            s.dir = dir.map(|d| d.to_string_lossy().into_owned());
            s.files = files;
            s.task = None;
            s.incidents = list;
            s.last_check = now;
        });
        self.tell_app();
    }

    /// Beside the guard: on a bad network this takes minutes, and it is only news.
    fn look_for_app(&self) {
        let (remote, shared) = (self.guard.remote().clone(), self.shared.clone());
        std::thread::spawn(move || {
            if let Some(app) = remote.android_app() {
                shared.update(|s| s.app_release = Some(app));
            }
        });
    }

    /// Turn what the pass found for one file into an incident, if the user has to know: only
    /// for a file that had our patch, never for a first install or a newer translation.
    fn observe(
        &mut self,
        now: u64,
        f: &FileReport,
        before: &FileRecord,
        events: &[Event],
        game: GameState,
    ) {
        let pending = self.incidents.is_pending(&f.name);
        let moved = self.incidents.is_moved(&f.name);
        if !(before.installed.is_some() || pending || moved) {
            return;
        }
        let path = self.cfg.dirs[0].path.join(&f.name);
        let denied = self.denied.lock().unwrap_or_else(|e| e.into_inner()).contains(&path);
        // Judged now, unless it is still being written or missing.
        if moved && (denied || !matches!(f.status, Status::Busy | Status::Missing)) {
            self.incidents.move_done(&f.name);
        }
        let state = match f.status {
            Status::Patched => {
                let wrote = events.iter().find_map(|e| match e {
                    Event::Restored { name, .. } if *name == f.name => Some(true),
                    // A new backup means it was not our own older build that got replaced.
                    Event::Installed { name, .. } if *name == f.name => {
                        Some(self.guard.record(&path).backup != before.backup)
                    }
                    _ => None,
                });
                match wrote {
                    Some(replaced) if !(replaced || pending || moved) => return,
                    // The game may have been opened between the check and the rename.
                    Some(_) if game != GameState::Closed => FileState::RestartGame,
                    Some(_) => FileState::Installed,
                    None if pending && game != GameState::Closed => return,
                    None if pending => FileState::Installed,
                    None => return,
                }
            }
            Status::Busy if denied => FileState::WaitingForGame,
            Status::Original | Status::Unknown if self.cfg.paused => FileState::Paused,
            Status::Unknown => FileState::NoMatch,
            Status::Error => FileState::Failed,
            // Being written, or gone for a moment: the next pass knows more.
            Status::Busy | Status::Missing | Status::Original => return,
        };
        let detail = if matches!(state, FileState::NoMatch | FileState::Failed) {
            f.detail.as_str()
        } else {
            ""
        };
        if self.incidents.set(now, &f.name, state, detail) {
            log::line(&format!("{}: {state:?} {detail}", f.name));
            if !detail.is_empty() {
                self.remember(LogLine::new(now, format!("{}: {detail}", f.name), None));
            }
        }
    }

    fn note(&mut self, events: &[Event]) {
        for e in events {
            let msg = LogMsg::from(e);
            log::line(&format!("{e:?}"));
            self.remember(LogLine::new(unix_now(), msg.text(), Some(msg)));
        }
    }

    fn remember(&mut self, l: LogLine) {
        self.history.push(l);
        let extra = self.history.len().saturating_sub(HISTORY_MAX);
        self.history.drain(..extra);
        if let Err(e) = self.set.store.save_history(&self.history) {
            log::line(&format!("history.json: {e}"));
        }
    }

    fn clear_history(&mut self) -> CmdResult {
        if let Err(e) = self.set.store.save_history(&[]) {
            return Err(Refusal::new("save_failed", tf!("guard.cannot_save_state", e = e)));
        }
        self.history.clear();
        Ok(Value::Null)
    }

    /// Whether everything is on disk now.
    fn save_incidents(&mut self) -> bool {
        if !self.incidents.is_dirty() {
            return true;
        }
        match self.set.store.save_json(EVENTS_JSON, &self.incidents) {
            Ok(()) => {
                self.incidents.saved();
                true
            }
            Err(e) => {
                // Still marked as changed: the next pass tries again.
                log::line(&format!("{EVENTS_JSON}: {e}"));
                false
            }
        }
    }

    /// Wake the app for every incident that is new or changed. After the snapshot was updated,
    /// so the app finds what it is woken for.
    fn tell_app(&mut self) {
        let now: Vec<(u64, u32)> = self.incidents.list().iter().map(|i| (i.id, i.rev)).collect();
        if now.iter().any(|i| !self.told.contains(i)) {
            self.system.tell_app();
        }
        self.told = now;
    }

    fn publish_incidents(&mut self) {
        self.save_incidents();
        let list = self.incidents.list().to_vec();
        self.shared.update(|s| s.incidents = list);
    }

    fn app_is_gone(&mut self) -> bool {
        if self.set.standalone || self.app_checked.elapsed() < APP_CHECK {
            return false;
        }
        self.app_checked = Instant::now();
        self.count_app_check(self.system.app_installed())
    }

    fn count_app_check(&mut self, installed: Option<bool>) -> bool {
        match installed {
            Some(false) => self.app_misses += 1,
            Some(true) => self.app_misses = 0,
            None => {}
        }
        self.app_misses >= APP_MISSES
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::system::MIN_FREE;
    use crate::test_rig::{DIFF, MAIN, Rig};
    use std::sync::mpsc::channel;

    /// (state of the incident, how many files) for every incident.
    fn incidents(r: &Rig) -> Vec<(String, usize)> {
        let s = r.shared.snapshot();
        let list = s["incidents"].as_array().unwrap();
        list.iter()
            .map(|i| (i["state"].as_str().unwrap().into(), i["files"].as_object().unwrap().len()))
            .collect()
    }

    fn one(state: &str, files: usize) -> Vec<(String, usize)> {
        vec![(state.to_string(), files)]
    }

    fn run<T: Remote + Clone + Send + 'static>(r: &mut Runner<T>, cmd: Cmd) -> CmdResult {
        let (tx, rx) = channel();
        assert_eq!(r.command(cmd, Box::new(move |x| tx.send(x).unwrap())), None);
        rx.recv().unwrap()
    }

    fn code(r: CmdResult) -> String {
        r.unwrap_err().code
    }

    #[test]
    fn a_first_install_is_no_incident() {
        let r = Rig::new();
        r.patched();
        assert!(incidents(&r).is_empty());
        let s = r.shared.snapshot();
        assert_eq!(s["files"][0]["status"], "patched");
        assert_eq!((s["game"].as_str(), s["task"].is_null()), (Some("closed"), true));
        assert_eq!(r.store().load_history().len(), 2, "but it is in the history");
    }

    #[test]
    fn a_replaced_patch_comes_back_and_is_reported_once() {
        let r = Rig::new();
        let mut d = r.patched();
        r.write(0, MAIN, "orig");
        r.write(0, DIFF, "diff orig");
        d.pass(false, None);
        assert_eq!((r.read(MAIN).as_str(), r.read(DIFF).as_str()), ("patched", "diff patched"));
        assert_eq!(incidents(&r), one("installed", 2), "one notification for both files");
        d.pass(false, None);
        assert_eq!(incidents(&r).len(), 1);
        // The next time is another incident.
        r.write(0, MAIN, "orig");
        d.pass(false, None);
        assert_eq!(incidents(&r).len(), 2);
    }

    #[test]
    fn the_app_is_woken_once_per_change() {
        let r = Rig::new();
        let mut d = r.patched();
        let calls = || *r.device.told.lock().unwrap();
        assert_eq!(calls(), 0, "a first install is no news");
        r.write(0, MAIN, "orig");
        r.game(GameState::Running);
        d.pass(false, None);
        d.pass(false, None);
        assert_eq!(calls(), 1, "still waiting for the same game");
        r.game(GameState::Closed);
        d.pass(false, None);
        assert_eq!(calls(), 2);
        run(&mut d, Cmd::AckEvents { up_to: 99 }).unwrap();
        d.pass(false, None);
        assert_eq!(calls(), 2, "an acknowledged incident is no news either");
    }

    #[test]
    fn nothing_is_written_until_the_game_is_closed() {
        let r = Rig::new();
        let mut d = r.patched();
        for state in [GameState::Running, GameState::Unknown] {
            r.write(0, MAIN, "orig");
            r.game(state);
            d.pass(false, None);
            assert_eq!(r.read(MAIN), "orig");
            assert_eq!(incidents(&r).last().unwrap().0, "waiting_for_game");
            assert!(d.busy, "looks again soon");
            let rev =
                r.shared.snapshot()["incidents"].as_array().unwrap().last().unwrap()["rev"].clone();
            d.pass(false, None);
            assert_eq!(
                r.shared.snapshot()["incidents"].as_array().unwrap().last().unwrap()["rev"],
                rev
            );
            r.game(GameState::Closed);
            d.pass(false, None);
            assert_eq!(r.read(MAIN), "patched");
            assert_eq!(incidents(&r).last().unwrap().0, "installed");
        }
        assert_eq!(incidents(&r).len(), 2);
    }

    #[test]
    fn a_game_opened_during_the_install_must_be_restarted() {
        let r = Rig::new();
        let mut d = r.patched();
        r.write(0, MAIN, "orig");
        // Closed when the guard asks before writing, open when it looks again.
        *r.device.then.lock().unwrap() = Some((1, GameState::Running));
        d.pass(false, None);
        assert_eq!(r.read(MAIN), "patched");
        assert_eq!(incidents(&r), one("restart_game", 1));
        d.pass(false, None);
        assert_eq!(incidents(&r), one("restart_game", 1), "stays until the game is closed");
        r.game(GameState::Closed);
        d.pass(false, None);
        assert_eq!(incidents(&r), one("installed", 1));
    }

    #[test]
    fn the_app_on_the_release_never_holds_up_a_pass_and_is_remembered_while_offline() {
        let r = Rig::new();
        // The thread that looks holds a third one.
        let looked = || {
            while Arc::strong_count(&r.release.0) > 2 {
                std::thread::sleep(Duration::from_millis(5));
            }
        };
        let slow = r.release.1.lock().unwrap();
        let mut d = r.patched();
        assert_eq!(r.shared.snapshot()["app_release"], json!(null));
        drop(slow);
        looked();
        let offer = json!({"version_code": 4, "version": "0.3.0-beta"});
        assert_eq!(r.shared.snapshot()["app_release"], offer);
        *r.release.0.lock().unwrap() = None;
        d.pass(true, None);
        looked();
        assert_eq!(r.shared.snapshot()["app_release"], offer);
    }

    #[test]
    fn a_new_game_version_waits_for_its_release() {
        let r = Rig::new();
        let mut d = r.patched();
        r.write(0, MAIN, "orig of v2");
        d.pass(false, None);
        assert_eq!(r.read(MAIN), "orig of v2");
        assert_eq!(incidents(&r), one("no_match", 1));
        assert!(
            !r.shared.snapshot()["incidents"][0]["files"][MAIN]["detail"]
                .as_str()
                .unwrap()
                .is_empty()
        );
        r.release
            .publish(&[(MAIN, "orig of v2", "patched v2"), (DIFF, "diff orig", "diff patched")]);
        run(&mut d, Cmd::CheckNow).unwrap();
        assert_eq!(r.read(MAIN), "patched v2");
        assert_eq!(incidents(&r), one("installed", 1));
    }

    #[test]
    fn an_update_whose_release_is_already_out_is_reported_a_newer_translation_is_not() {
        let r = Rig::new();
        let mut d = r.patched();
        r.release.publish(&[(MAIN, "orig", "patched better"), (DIFF, "diff orig", "diff patched")]);
        d.pass(true, None);
        assert_eq!(r.read(MAIN), "patched better");
        assert!(incidents(&r).is_empty(), "only our own older build was replaced");
        r.release
            .publish(&[(MAIN, "orig of v2", "patched v2"), (DIFF, "diff orig", "diff patched")]);
        r.write(0, MAIN, "orig of v2");
        d.pass(true, None);
        assert_eq!(r.read(MAIN), "patched v2");
        assert_eq!(incidents(&r), one("installed", 1));
    }

    #[test]
    fn a_paused_guard_reports_but_does_not_write() {
        let r = Rig::new();
        let mut d = r.patched();
        run(&mut d, Cmd::SetConfig { paused: Some(true), auto_update: None, lang: None }).unwrap();
        r.write(0, MAIN, "orig");
        d.pass(false, None);
        assert_eq!((r.read(MAIN).as_str(), incidents(&r)), ("orig", one("paused", 1)));
        run(&mut d, Cmd::SetConfig { paused: Some(false), auto_update: None, lang: None }).unwrap();
        assert_eq!((r.read(MAIN).as_str(), incidents(&r)), ("patched", one("installed", 1)));
    }

    #[test]
    fn settings_are_saved_and_the_rest_stays() {
        let r = Rig::new();
        let mut d = r.patched();
        run(
            &mut d,
            Cmd::SetConfig { paused: None, auto_update: Some(false), lang: Some(i18n::Lang::En) },
        )
        .unwrap();
        let c = r.store().load_config();
        assert_eq!(
            (c.auto_update, c.language, c.paused, c.dirs.len()),
            (false, i18n::Lang::En, false, 1)
        );
        let s = r.shared.snapshot();
        assert_eq!((s["auto_update"].as_bool(), s["lang"].as_str()), (Some(false), Some("en")));
        i18n::set(i18n::Lang::Id);
    }

    #[test]
    fn restore_puts_the_originals_back_and_stays_paused() {
        let r = Rig::new();
        let mut d = r.patched();
        r.game(GameState::Running);
        assert_eq!(code(run(&mut d, Cmd::Restore)), "game_running");
        assert_eq!(r.read(MAIN), "patched");
        r.game(GameState::Closed);
        let res = run(&mut d, Cmd::Restore).unwrap();
        assert_eq!(res["restored"].as_array().unwrap().len(), 2);
        d.pass(false, None);
        assert_eq!((r.read(MAIN).as_str(), r.read(DIFF).as_str()), ("orig", "diff orig"));
        assert!(incidents(&r).is_empty(), "the user did this");
        // Again: nothing left to put back, and it says so.
        assert_eq!(run(&mut d, Cmd::Restore).unwrap()["restored"].as_array().unwrap().len(), 0);
        // Unpausing installs it again, which is not news either.
        run(&mut d, Cmd::SetConfig { paused: Some(false), auto_update: None, lang: None }).unwrap();
        assert_eq!((r.read(MAIN).as_str(), incidents(&r).len()), ("patched", 0));
    }

    #[test]
    fn closing_the_game_on_request_installs_at_once() {
        let r = Rig::new();
        let mut d = r.patched();
        r.write(0, MAIN, "orig");
        r.game(GameState::Running);
        d.pass(false, None);
        run(&mut d, Cmd::CloseGameAndInstall).unwrap();
        assert_eq!((r.read(MAIN).as_str(), incidents(&r)), ("patched", one("installed", 1)));
        run(&mut d, Cmd::SetConfig { paused: Some(true), auto_update: None, lang: None }).unwrap();
        r.game(GameState::Running);
        assert_eq!(code(run(&mut d, Cmd::CloseGameAndInstall)), "paused");
        assert_eq!(*r.device.game.lock().unwrap(), GameState::Running, "not closed for nothing");
    }

    #[test]
    fn without_the_game_commands_are_refused() {
        let r = Rig::new();
        let mut d = r.runner();
        d.pass(false, None);
        assert!(r.shared.snapshot()["dir"].is_null());
        for cmd in [Cmd::ForceInstall { dir: "/x".into() }, Cmd::Restore, Cmd::CloseGameAndInstall]
        {
            assert_eq!(code(run(&mut d, cmd)), "game_not_found");
        }
        assert_eq!(code(run(&mut d, Cmd::Reexec)), "app_not_found");
    }

    #[test]
    fn force_install_goes_over_an_unknown_file() {
        let r = Rig::new();
        let mut d = r.patched();
        r.write(0, MAIN, "somebody else's mod");
        d.pass(false, None);
        assert_eq!(r.read(MAIN), "somebody else's mod");
        // Confirmed for the folder the game has left since.
        let old = Cmd::ForceInstall { dir: r.dir(1).to_string_lossy().into_owned() };
        assert_eq!(code(run(&mut d, old)), "folder_changed");
        assert_eq!(r.read(MAIN), "somebody else's mod");
        run(&mut d, Cmd::ForceInstall { dir: r.dir(0).to_string_lossy().into_owned() }).unwrap();
        assert_eq!((r.read(MAIN).as_str(), incidents(&r)), ("patched", one("installed", 1)));
    }

    #[test]
    fn a_full_device_is_reported_and_retried() {
        let r = Rig::new();
        let mut d = r.patched();
        *r.device.free.lock().unwrap() = Some(MIN_FREE - 1);
        r.release
            .publish(&[(MAIN, "orig of v2", "patched v2"), (DIFF, "diff orig", "diff patched")]);
        r.write(0, MAIN, "orig of v2");
        d.pass(true, None);
        assert_eq!((r.read(MAIN).as_str(), incidents(&r)), ("orig of v2", one("failed", 1)));
        assert!(
            r.shared.snapshot()["incidents"][0]["files"][MAIN]["detail"]
                .as_str()
                .unwrap()
                .contains("299 MB")
        );
        *r.device.free.lock().unwrap() = Some(MIN_FREE);
        d.pass(true, None);
        assert_eq!((r.read(MAIN).as_str(), incidents(&r)), ("patched v2", one("installed", 1)));
    }

    #[test]
    fn a_file_still_being_written_is_left_alone() {
        let r = Rig::new();
        let mut d = r.patched();
        fs::write(r.dir(0).join(MAIN), "orig").unwrap();
        d.pass(false, None);
        assert_eq!((r.read(MAIN).as_str(), incidents(&r).len(), d.busy), ("orig", 0, true));
    }

    #[test]
    fn the_guard_follows_the_game_to_the_v2_folder() {
        let r = Rig::new();
        r.release.publish(&[(MAIN, "orig", "patched")]);
        r.write(1, MAIN, "orig");
        let mut d = r.runner();
        d.pass(false, None);
        assert_eq!(fs::read_to_string(r.dir(1).join(MAIN)).unwrap(), "patched");
        // The update puts a fresh copy into the new folder; the old one is left behind.
        r.write(0, MAIN, "orig");
        d.pass(false, None);
        assert_eq!(r.read(MAIN), "patched");
        assert_eq!(r.store().load_config().dirs[0].path, r.dir(0));
        assert_eq!(incidents(&r), one("installed", 1), "the game did lose its patch");
    }

    #[test]
    fn a_new_folder_still_being_written_is_reported_later() {
        let r = Rig::new();
        r.release.publish(&[(MAIN, "orig", "patched")]);
        r.write(1, MAIN, "orig");
        let mut d = r.runner();
        d.pass(false, None);
        fs::create_dir_all(r.dir(0)).unwrap();
        fs::write(r.dir(0).join(MAIN), "ori").unwrap();
        d.pass(false, None);
        assert_eq!((r.read(MAIN).as_str(), incidents(&r).len()), ("ori", 0));
        // Not forgotten by a restart either.
        drop(d);
        let mut d = r.runner();
        d.pass(false, None);
        r.write(0, MAIN, "orig");
        d.pass(false, None);
        assert_eq!((r.read(MAIN).as_str(), incidents(&r)), ("patched", one("installed", 1)));
        d.pass(false, None);
        assert_eq!(incidents(&r).len(), 1);
    }

    #[test]
    fn a_left_folder_stays_restorable_while_its_files_are_there() {
        let r = Rig::new();
        r.release.publish(&[(MAIN, "orig", "patched")]);
        r.write(1, MAIN, "orig");
        let mut d = r.runner();
        d.pass(false, None);
        let old = r.dir(1).join(MAIN);
        // The move is not made while either half of it cannot be saved.
        r.write(0, MAIN, "orig");
        for file in ["config.json.tmp", "events.json.tmp"] {
            let blocker = r.tmp.path().join("data").join(file);
            fs::create_dir(&blocker).unwrap();
            d.pass(false, None);
            assert_eq!(
                (d.cfg.dirs[0].path.clone(), r.read(MAIN).as_str()),
                (r.dir(1), "orig"),
                "{file}"
            );
            // A restart at that point starts the move over, without losing the notice.
            drop(d);
            d = r.runner();
            fs::remove_dir(&blocker).unwrap();
        }
        d.pass(false, None);
        assert_eq!((d.cfg.dirs[0].path.clone(), r.read(MAIN).as_str()), (r.dir(0), "patched"));
        assert_eq!(incidents(&r), one("installed", 1));
        assert!(d.guard.record(&old).backup.is_some());
        fs::remove_file(&old).unwrap();
        d.pass(false, None);
        assert_eq!(d.guard.record(&old), FileRecord::default(), "nothing left to restore");
    }

    #[test]
    fn restore_does_not_fill_the_folder_the_game_has_left() {
        let r = Rig::new();
        r.release.publish(&[(MAIN, "orig", "patched")]);
        r.write(1, MAIN, "orig");
        let mut d = r.runner();
        d.pass(false, None);
        // Moved since the last pass.
        fs::remove_file(r.dir(1).join(MAIN)).unwrap();
        r.write(0, MAIN, "orig");
        run(&mut d, Cmd::Restore).unwrap();
        assert!(!r.dir(1).join(MAIN).exists());
        assert_eq!((r.read(MAIN).as_str(), incidents(&r).len()), ("orig", 0));
    }

    #[test]
    fn a_game_opened_during_a_restore_stops_it() {
        let r = Rig::new();
        let mut d = r.patched();
        // Asked once by the command and once per file: open from the second file on.
        *r.device.then.lock().unwrap() = Some((2, GameState::Running));
        let res = run(&mut d, Cmd::Restore).unwrap();
        assert_eq!(
            (res["restored"][0].as_str(), res["restored"].as_array().unwrap().len()),
            (Some(MAIN), 1)
        );
        assert_eq!(
            (res["failed"].as_array().unwrap().len(), res["restart_game"].as_bool()),
            (1, Some(true))
        );
        assert_eq!((r.read(MAIN).as_str(), r.read(DIFF).as_str()), ("orig", "diff patched"));
        assert!(d.cfg.paused);
        // Opened only after both were written.
        r.game(GameState::Closed);
        *r.device.then.lock().unwrap() = Some((2, GameState::Running));
        let res = run(&mut d, Cmd::Restore).unwrap();
        assert_eq!(
            (res["restart_game"].as_bool(), r.read(DIFF).as_str()),
            (Some(true), "diff orig")
        );
        assert!(res["failed"].as_array().unwrap().is_empty());
        // Opened before the first one: nothing was done.
        let r = Rig::new();
        let mut d = r.patched();
        *r.device.then.lock().unwrap() = Some((1, GameState::Running));
        assert_eq!(code(run(&mut d, Cmd::Restore)), "game_running");
        assert_eq!((r.read(MAIN).as_str(), r.read(DIFF).as_str()), ("patched", "diff patched"));
    }

    #[test]
    fn incidents_that_could_not_be_saved_are_saved_later() {
        let r = Rig::new();
        let mut d = r.patched();
        let blocker = r.tmp.path().join("data/events.json.tmp");
        fs::create_dir(&blocker).unwrap();
        r.write(0, MAIN, "orig");
        d.pass(false, None);
        fs::remove_dir(&blocker).unwrap();
        d.pass(false, None);
        drop(d);
        r.runner().pass(false, None);
        assert_eq!(incidents(&r), one("installed", 1));
    }

    #[test]
    fn a_file_missing_for_a_moment_does_not_send_the_guard_back() {
        let r = Rig::new();
        let mut d = r.patched();
        r.write(1, MAIN, "orig");
        fs::remove_file(r.dir(0).join(MAIN)).unwrap();
        d.pass(false, None);
        assert_eq!(
            fs::read_to_string(r.dir(1).join(MAIN)).unwrap(),
            "orig",
            "the leftover is not patched"
        );
        assert_eq!(d.cfg.dirs[0].path, r.dir(0));
        r.write(0, MAIN, "orig");
        d.pass(false, None);
        assert_eq!((r.read(MAIN).as_str(), incidents(&r)), ("patched", one("installed", 1)));
        // Gone for good: then the old folder is what the game uses.
        fs::remove_file(r.dir(0).join(MAIN)).unwrap();
        d.pass(false, None);
        d.empty_since = Instant::now().checked_sub(FALL_BACK);
        if d.empty_since.is_some() {
            d.pass(false, None);
            assert_eq!(d.cfg.dirs[0].path, r.dir(1));
        }
    }

    #[test]
    fn open_incidents_survive_a_restart() {
        let r = Rig::new();
        let mut d = r.patched();
        r.write(0, MAIN, "orig");
        r.game(GameState::Running);
        d.pass(false, None);
        drop(d);
        let mut d = r.runner();
        r.game(GameState::Closed);
        d.pass(false, None);
        assert_eq!((r.read(MAIN).as_str(), incidents(&r)), ("patched", one("installed", 1)));
        run(&mut d, Cmd::AckEvents { up_to: 1 }).unwrap();
        assert!(incidents(&r).is_empty());
        assert_eq!(run(&mut d, Cmd::History).unwrap().as_array().unwrap().len(), 3);
    }

    #[test]
    fn clearing_the_history_keeps_open_incidents() {
        let r = Rig::new();
        let mut d = r.patched();
        r.write(0, MAIN, "orig");
        r.game(GameState::Running);
        d.pass(false, None);
        run(&mut d, Cmd::ClearHistory).unwrap();
        assert_eq!(run(&mut d, Cmd::History).unwrap(), json!([]));
        assert_eq!(incidents(&r), one("waiting_for_game", 1));
        drop(d);
        assert_eq!(run(&mut r.runner(), Cmd::History).unwrap(), json!([]), "also after a restart");
    }

    #[test]
    fn a_history_that_cannot_be_cleared_stays() {
        let r = Rig::new();
        let mut d = r.patched();
        // `history.json` is written through this name.
        fs::create_dir(r.store().base().join("history.json.tmp")).unwrap();
        assert_eq!(code(run(&mut d, Cmd::ClearHistory)), "save_failed");
        assert_eq!(run(&mut d, Cmd::History).unwrap().as_array().unwrap().len(), 2);
    }

    #[test]
    fn only_a_repeated_clear_answer_means_the_app_is_gone() {
        let r = Rig::new();
        let mut d = r.runner();
        assert!(!d.count_app_check(Some(false)) && !d.count_app_check(Some(false)));
        assert!(!d.count_app_check(Some(true)), "an app update in between");
        assert!(!d.count_app_check(Some(false)) && !d.count_app_check(Some(false)));
        assert!(!d.count_app_check(None), "could not ask");
        assert!(d.count_app_check(Some(false)));
    }

    #[test]
    fn the_loop_ends_as_asked() {
        let exit = |cmd: Option<Cmd>| {
            let r = Rig::new();
            *r.device.binary.lock().unwrap() = Some("/new".into());
            let (tx, rx) = channel();
            tx.send(cmd.map_or(Msg::Quit, |c| Msg::Cmd(c, Box::new(|r| assert!(r.is_ok())))))
                .unwrap();
            r.runner().run(&rx)
        };
        assert_eq!(exit(None), Exit::Shutdown);
        assert_eq!(exit(Some(Cmd::Shutdown)), Exit::Shutdown);
        assert_eq!(exit(Some(Cmd::Reexec)), Exit::Reexec("/new".into()));
    }
}

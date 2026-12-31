//! Starting, replacing and ending the daemon process (Unix only).
//!
//! - `start`: run by the app over ADB. One JSON line on stdin, one on stdout; stdout is closed
//!   once the daemon is on its own, so end-of-file tells the app it may drop the connection.
//!   With `--in-app <data folder>` the app runs it as its own child instead (Android 7-10, where
//!   the storage permission opens the game's folder); it ends with the app.
//! - `resume <fd>`: the same process after `exec` into a newer binary ([`reexec`]); port, keys
//!   and lock carry over, so the app stays connected to the same daemon.
use crate::auth::{PrivateKey, PublicKey};
use crate::proto::PROTO;
use crate::runner::{Exit, Msg, Runner, Settings, first_snapshot};
use crate::server::{Server, Shared};
use crate::system::{AppGame, SpaceChecked, System, watch_game};
use crate::{APP_PACKAGE, GAME_PACKAGE, USER_AGENT, VERSION, game, log};
use base64::Engine as _;
use base64::engine::general_purpose::STANDARD;
use serde::{Deserialize, Serialize};
use std::fs::{self, File};
use std::io::{self, BufRead, Read, Seek, Write};
use std::net::TcpListener;
use std::os::fd::{AsRawFd, FromRawFd, IntoRawFd, RawFd};
use std::os::unix::ffi::OsStrExt;
use std::os::unix::fs::{DirBuilderExt, PermissionsExt};
use std::os::unix::process::CommandExt;
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};
use std::sync::Arc;
use std::sync::mpsc::{Sender, channel};
use std::time::{Duration, Instant};
use wwm_guard_core::i18n::{self, Lang};
use wwm_guard_core::remote::HttpRemote;
use wwm_guard_core::store::Store;

/// `shell`: what ADB runs commands as.
const SHELL_UID: u32 = 2000;
/// Android gives apps the user IDs from here on.
const FIRST_APP_UID: u32 = 10_000;
/// A replaced daemon gets this long to finish the file it is writing. After that it is killed,
/// which is safe: game files are only ever replaced by a rename.
const TAKE_OVER: Duration = Duration::from_secs(20);

#[derive(Deserialize)]
struct Start {
    /// The app's public key, see `auth`.
    app_pub: String,
    lang: Option<Lang>,
}

#[derive(Serialize)]
struct Started<'a> {
    proto: u32,
    port: u16,
    daemon_pub: String,
    version: &'a str,
}

/// What `exec` carries over, through a pipe: the private key never touches the disk.
#[derive(Serialize, Deserialize)]
struct Handover {
    key: String,
    app_pub: String,
    lock: RawFd,
    listener: RawFd,
    standalone: bool,
}

struct Daemon {
    key: PrivateKey,
    app: PublicKey,
    lock: File,
    listener: TcpListener,
    standalone: bool,
    /// Running as the app itself, which tells it about the game.
    in_app: Option<Arc<AppGame>>,
}

pub fn main(args: Vec<String>) -> i32 {
    let args: Vec<&str> = args.iter().map(String::as_str).collect();
    let res = match args[..] {
        ["start"] => check_uid().and_then(|()| start(places().0, false, None)),
        // Without the app installed, for tests over ADB.
        ["start", "--standalone"] => check_uid().and_then(|()| start(places().0, true, None)),
        ["start", "--in-app", data] => {
            check_app_uid().and_then(|()| start(data.into(), false, Some(Arc::default())))
        }
        ["resume", fd] => fd.parse().map_err(|_| "resume: bad fd".to_string()).and_then(resume),
        ["--version"] => {
            println!("{VERSION}");
            return 0;
        }
        _ => {
            eprintln!("usage: wwm-guardd start [--standalone | --in-app <data folder>]");
            return 2;
        }
    };
    match res {
        Ok(()) => 0,
        Err(e) => {
            log::line(&format!("stopped: {e}"));
            println!("{}", serde_json::json!({"error": e}));
            1
        }
    }
}

/// The data folder and `/storage/emulated/0`. Tests on a Linux host choose their own.
fn places() -> (PathBuf, PathBuf) {
    #[cfg(not(target_os = "android"))]
    if let (Some(d), Some(s)) =
        (std::env::var_os("WWM_GUARDD_DATA"), std::env::var_os("WWM_GUARDD_STORAGE"))
    {
        return (d.into(), s.into());
    }
    ("/data/local/tmp/wwm-patch-guard".into(), "/storage/emulated/0".into())
}

fn check_uid() -> Result<(), String> {
    let uid = unsafe { libc::getuid() };
    if cfg!(target_os = "android") && uid != SHELL_UID {
        return Err(format!("must run as shell (uid {SHELL_UID}), not {uid}"));
    }
    Ok(())
}

fn check_app_uid() -> Result<(), String> {
    let uid = unsafe { libc::getuid() };
    if cfg!(target_os = "android") && uid < FIRST_APP_UID {
        return Err(format!("--in-app must run as an app, not as uid {uid}"));
    }
    Ok(())
}

fn start(data: PathBuf, standalone: bool, in_app: Option<Arc<AppGame>>) -> Result<(), String> {
    let mut line = String::new();
    io::stdin().lock().take(4096).read_line(&mut line).map_err(|e| e.to_string())?;
    let req: Start = serde_json::from_str(&line).map_err(|e| format!("start request: {e}"))?;
    let app = PublicKey::from_base64(&req.app_pub)?;

    let (mut answered, answering) = io::pipe().map_err(|e| format!("pipe: {e}"))?;
    // Closed by hand: an error is printed after this function has returned.
    let answering = answering.into_raw_fd();
    // Before any thread exists. The child answers.
    match unsafe { libc::fork() } {
        -1 => return Err(format!("fork: {}", io::Error::last_os_error())),
        0 => drop(answered),
        _ => {
            // The app's Java runtime closes our output once this process ends, so that waits for
            // the answer, or for the child to give up. ADB does not need it.
            unsafe { libc::close(answering) };
            if in_app.is_some() {
                let _ = answered.read(&mut [0]);
            }
            unsafe { libc::_exit(0) }
        }
    }
    unsafe {
        libc::setsid();
        libc::signal(libc::SIGHUP, libc::SIG_IGN);
        libc::umask(0o077);
    }
    let _ = std::env::set_current_dir("/");
    // Before the lock tells our pid: a newer start may end us from then on, and this one still
    // has to answer its caller. The signal waits until `run` looks for it.
    let term = block_sigterm();

    // Next to the data folder, not in it: the folder is deleted when the app is uninstalled,
    // and a lock on a deleted file would not keep the next daemon out.
    let lock = take_lock(&data.with_extension("lock"))?;
    let store = open_data(&data)?;
    let listener = TcpListener::bind(("127.0.0.1", 0)).map_err(|e| format!("bind: {e}"))?;
    let port = listener.local_addr().map_err(|e| e.to_string())?.port();
    let key = PrivateKey::generate()?;
    if let Some(lang) = req.lang {
        let mut c = store.load_config();
        c.language = lang;
        store.save_config(&c).map_err(|e| format!("config.json: {e}"))?;
    }
    let started =
        Started { proto: PROTO, port, daemon_pub: key.public().to_base64(), version: VERSION };
    println!("{}", serde_json::to_string(&started).map_err(|e| e.to_string())?);
    let _ = io::stdout().flush();
    detach_stdio().map_err(|e| format!("/dev/null: {e}"))?;
    unsafe { libc::close(answering) };
    log::line(&format!("started {VERSION}, port {port}"));
    run(Daemon { key, app, lock, listener, standalone, in_app }, store, term)
}

fn resume(fd: RawFd) -> Result<(), String> {
    check_uid()?;
    let term = block_sigterm();
    unsafe { libc::umask(0o077) };
    let mut text = String::new();
    // The pipe and both descriptors below were left open for us by `reexec`.
    unsafe { File::from_raw_fd(fd) }
        .take(64 << 10)
        .read_to_string(&mut text)
        .map_err(|e| e.to_string())?;
    let h: Handover = serde_json::from_str(&text).map_err(|e| format!("handover: {e}"))?;
    let key = STANDARD.decode(h.key).map_err(|_| "handover: key".to_string())?;
    keep_on_exec(h.lock, false);
    keep_on_exec(h.listener, false);
    let d = Daemon {
        key: PrivateKey::from_pkcs8(&key)?,
        app: PublicKey::from_base64(&h.app_pub)?,
        lock: unsafe { File::from_raw_fd(h.lock) },
        listener: unsafe { TcpListener::from_raw_fd(h.listener) },
        standalone: h.standalone,
        in_app: None,
    };
    let store = open_data(&places().0)?;
    log::line(&format!("continuing as {VERSION}"));
    run(d, store, term)
}

fn open_data(data: &Path) -> Result<Store, String> {
    let fail = |e: io::Error| format!("{}: {e}", data.display());
    match fs::DirBuilder::new().mode(0o700).create(data) {
        Err(e) if e.kind() != io::ErrorKind::AlreadyExists => return Err(fail(e)),
        _ => {}
    }
    // Not through a link someone else put there.
    if !fs::symlink_metadata(data).map_err(fail)?.is_dir() {
        return Err(format!("{}: not a folder", data.display()));
    }
    fs::set_permissions(data, fs::Permissions::from_mode(0o700)).map_err(fail)?;
    log::open(data.join("daemon.log"));
    std::panic::set_hook(Box::new(|info| {
        log::line(&format!("panic: {info}"));
        // Never limp on without one of the threads; the app starts a fresh daemon.
        std::process::exit(101);
    }));
    Store::new(data).map_err(fail)
}

/// One daemon at a time: the new one ends the old one and takes its place.
fn take_lock(path: &Path) -> Result<File, String> {
    let mut f = File::options()
        .read(true)
        .write(true)
        .create(true)
        .truncate(false)
        .open(path)
        .map_err(|e| format!("daemon.lock: {e}"))?;
    let begun = Instant::now();
    let (mut asked, mut killed) = (false, false);
    while unsafe { libc::flock(f.as_raw_fd(), libc::LOCK_EX | libc::LOCK_NB) } != 0 {
        // Whoever holds the lock wrote its pid, so this cannot hit a stranger.
        let mut pid = String::new();
        let _ = f.rewind().and_then(|()| f.read_to_string(&mut pid));
        let pid: i32 = pid.trim().parse().unwrap_or(0);
        if pid > 1 && !asked {
            asked = unsafe { libc::kill(pid, libc::SIGTERM) } == 0;
        }
        if pid > 1 && !killed && begun.elapsed() > TAKE_OVER {
            killed = unsafe { libc::kill(pid, libc::SIGKILL) } == 0;
        }
        if begun.elapsed() > TAKE_OVER + Duration::from_secs(5) {
            return Err("another daemon does not stop".into());
        }
        std::thread::sleep(Duration::from_millis(50));
    }
    let write = |f: &mut File| {
        f.set_len(0)?;
        f.rewind()?;
        write!(f, "{}", std::process::id())
    };
    write(&mut f).map_err(|e| format!("daemon.lock: {e}"))?;
    Ok(f)
}

fn detach_stdio() -> io::Result<()> {
    let null = File::options().read(true).write(true).open("/dev/null")?;
    for fd in 0..3 {
        if unsafe { libc::dup2(null.as_raw_fd(), fd) } < 0 {
            return Err(io::Error::last_os_error());
        }
    }
    if null.as_raw_fd() < 3 {
        let _ = null.into_raw_fd(); // it is one of them
    }
    Ok(())
}

fn run(d: Daemon, store: Store, term: libc::sigset_t) -> Result<(), String> {
    let (tx, rx) = channel();
    stop_on_sigterm(term, tx.clone())?;
    let cfg = store.load_config();
    i18n::set(cfg.language);
    let data = store.base().to_path_buf();
    let system: Arc<dyn System> = match &d.in_app {
        Some(game) => Arc::new(InApp { data: data.clone(), game: game.clone() }),
        None => Arc::new(Device { data: data.clone() }),
    };
    let shared = Arc::new(Shared::new(first_snapshot(&cfg)));
    let port = d.listener.local_addr().map_err(|e| e.to_string())?.port();
    let pkcs8 = d.key.pkcs8().to_vec();
    let app_pub = d.app.to_base64();
    let mut server = Server::new(d.key, d.app, port, shared.clone(), tx.clone());
    server.game = d.in_app.clone();
    let server = Arc::new(server);
    let listener = d.listener.try_clone().map_err(|e| e.to_string())?;
    spawn("accept", move || server.serve(listener))?;
    let sys = system.clone();
    spawn("game", move || watch_game(sys, tx))?;

    // An uninstalled app takes a daemon of its own along.
    let set =
        Settings { store, storage: places().1, standalone: d.standalone || d.in_app.is_some() };
    let remote = SpaceChecked { inner: HttpRemote::new(USER_AGENT), system: system.clone() };
    let exit = Runner::new(set, cfg, remote, system, shared).run(&rx);
    // Let the last answer reach the app.
    std::thread::sleep(Duration::from_millis(300));
    match exit {
        Exit::Shutdown => log::line("stopped on request"),
        Exit::AppRemoved => {
            // Only the daemon's own folder; the patched game files stay. The lock is still held.
            let _ = fs::remove_dir_all(&data);
        }
        Exit::Reexec(binary) => {
            let h = Handover {
                key: STANDARD.encode(pkcs8),
                app_pub,
                lock: d.lock.as_raw_fd(),
                listener: d.listener.as_raw_fd(),
                standalone: d.standalone,
            };
            return Err(reexec(&binary, &h));
        }
    }
    drop(d.lock);
    Ok(())
}

fn spawn(name: &str, f: impl FnOnce() + Send + 'static) -> Result<(), String> {
    std::thread::Builder::new()
        .name(name.into())
        .spawn(f)
        .map(|_| ())
        .map_err(|e| format!("{name}: {e}"))
}

/// Hold SIGTERM back. Done before other threads exist, so all of them inherit it and only the
/// thread that waits for the signal gets it.
fn block_sigterm() -> libc::sigset_t {
    unsafe {
        let mut set = std::mem::zeroed::<libc::sigset_t>();
        libc::sigemptyset(&mut set);
        libc::sigaddset(&mut set, libc::SIGTERM);
        libc::pthread_sigmask(libc::SIG_BLOCK, &set, std::ptr::null_mut());
        set
    }
}

/// SIGTERM ends the loop after the file it is working on.
fn stop_on_sigterm(set: libc::sigset_t, tx: Sender<Msg>) -> Result<(), String> {
    spawn("signal", move || {
        let mut sig = 0;
        while unsafe { libc::sigwait(&set, &mut sig) } != 0 {}
        let _ = tx.send(Msg::Quit);
    })
}

fn keep_on_exec(fd: RawFd, keep: bool) {
    unsafe { libc::fcntl(fd, libc::F_SETFD, if keep { 0 } else { libc::FD_CLOEXEC }) };
}

/// Become `binary`, keeping pid, port, keys and lock. Only returns when that failed.
fn reexec(binary: &Path, h: &Handover) -> String {
    let mut last = String::new();
    // The old binary still runs although the update deleted its file: better than no daemon.
    for exe in [binary, Path::new("/proc/self/exe")] {
        let mut p = [0; 2];
        if unsafe { libc::pipe(p.as_mut_ptr()) } != 0 {
            return format!("pipe: {}", io::Error::last_os_error());
        }
        let (read, mut write) = unsafe { (File::from_raw_fd(p[0]), File::from_raw_fd(p[1])) };
        // Far smaller than a pipe's buffer, so this never blocks.
        if let Err(e) = serde_json::to_writer(&mut write, h) {
            return format!("handover: {e}");
        }
        drop(write);
        for fd in [read.as_raw_fd(), h.lock, h.listener] {
            keep_on_exec(fd, true);
        }
        let e = Command::new(exe).arg("resume").arg(read.as_raw_fd().to_string()).exec();
        last = format!("exec {}: {e}", exe.display());
        log::line(&last);
    }
    last
}

/// The real device.
struct Device {
    data: PathBuf,
}

impl Device {
    /// The APK path `pm path` prints, or whether the package is certainly not there.
    fn apk(&self, package: &str) -> Result<Option<PathBuf>, ()> {
        let out = Command::new("/system/bin/pm")
            .args(["path", package])
            .stdin(Stdio::null())
            .output()
            .map_err(|_| ())?;
        parse_pm_path(out.status.code(), &out.stdout, &out.stderr)
    }
}

/// `pm path` prints `package:<apk>` lines; for an unknown package it prints nothing and exits
/// with 1. Anything else (the package service is restarting) proves nothing.
fn parse_pm_path(code: Option<i32>, stdout: &[u8], stderr: &[u8]) -> Result<Option<PathBuf>, ()> {
    let text = String::from_utf8_lossy(stdout);
    if code == Some(0) {
        let base = text
            .lines()
            .filter_map(|l| l.trim().strip_prefix("package:"))
            .find(|p| p.ends_with("/base.apk"));
        return base.map(|p| Some(p.into())).ok_or(());
    }
    if code == Some(1) && text.trim().is_empty() && stderr.is_empty() { Ok(None) } else { Err(()) }
}

/// Where the installer unpacks the daemon next to `apk`.
fn binary_of(apk: &Path) -> Option<PathBuf> {
    let abi = if cfg!(target_arch = "aarch64") { "arm64" } else { "x86_64" };
    // Only the system writes there.
    let dir = apk.starts_with("/data/app").then(|| apk.parent())??;
    Some(dir.join("lib").join(abi).join("libwwmguardd.so"))
}

impl System for Device {
    fn game_state(&self) -> game::GameState {
        game::state(Path::new("/proc"), GAME_PACKAGE, || {
            // Takes 30 ms, and is only asked while a small process of the game exists.
            let out = Command::new("/system/bin/dumpsys")
                .args(["-t", "5", "activity", "activities"])
                .stdin(Stdio::null())
                .output()
                .ok()?;
            game::listed_activity(&String::from_utf8_lossy(&out.stdout), GAME_PACKAGE)
        })
    }

    fn stop_game(&self) {
        let res = Command::new("/system/bin/am")
            .args(["force-stop", GAME_PACKAGE])
            .stdin(Stdio::null())
            .stdout(Stdio::null())
            .stderr(Stdio::null())
            .status();
        if let Err(e) = res {
            log::line(&format!("am: {e}"));
        }
    }

    fn app_installed(&self) -> Option<bool> {
        // `android` is always there: when even that is missing, `pm` is confused.
        if self.apk("android") == Ok(None) {
            return None;
        }
        self.apk(APP_PACKAGE).ok().map(|p| p.is_some())
    }

    fn new_binary(&self) -> Option<PathBuf> {
        #[cfg(not(target_os = "android"))]
        if let Some(b) = std::env::var_os("WWM_GUARDD_BINARY") {
            return Some(b.into());
        }
        binary_of(&self.apk(APP_PACKAGE).ok()??).filter(|p| p.is_file())
    }

    fn tell_app(&self) {
        // Takes about a second, which the guard loop should not wait for.
        let _ = spawn("tell", || {
            let res = Command::new("/system/bin/am")
                .args([
                    "broadcast",
                    "--user",
                    "0",
                    "--receiver-foreground",
                    "--include-stopped-packages",
                ])
                .args(["-a", &format!("{APP_PACKAGE}.EVENT")])
                .args(["-n", &format!("{APP_PACKAGE}/.background.DaemonEventReceiver")])
                .stdin(Stdio::null())
                .stdout(Stdio::null())
                .stderr(Stdio::null())
                .status();
            if let Err(e) = res {
                log::line(&format!("am: {e}"));
            }
        });
    }

    fn free_space(&self) -> Option<u64> {
        free_space(&self.data)
    }
}

/// The device as an app sees it. What an app may do only in Kotlin, the app does itself.
struct InApp {
    data: PathBuf,
    game: Arc<AppGame>,
}

impl System for InApp {
    fn game_state(&self) -> game::GameState {
        self.game.get()
    }

    /// The app closes the game before it asks for the installation.
    fn stop_game(&self) {}

    fn app_installed(&self) -> Option<bool> {
        Some(true)
    }

    /// An update ends the app and this daemon with it.
    fn new_binary(&self) -> Option<PathBuf> {
        None
    }

    /// The app stays connected.
    fn tell_app(&self) {}

    fn free_space(&self) -> Option<u64> {
        free_space(&self.data)
    }
}

fn free_space(dir: &Path) -> Option<u64> {
    let path = std::ffi::CString::new(dir.as_os_str().as_bytes()).ok()?;
    let mut s = unsafe { std::mem::zeroed::<libc::statvfs>() };
    if unsafe { libc::statvfs(path.as_ptr(), &mut s) } != 0 {
        return None;
    }
    // The field types differ per platform.
    #[allow(clippy::unnecessary_cast)]
    Some((s.f_bavail as u64).saturating_mul(s.f_frsize as u64))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn pm_path_tells_missing_from_confused() {
        let apk = "/data/app/~~x==/com.oratakashi.wwm.guard-y==/base.apk";
        let out = format!("package:{apk}\npackage:/data/app/x/split_config.id.apk\n");
        assert_eq!(parse_pm_path(Some(0), out.as_bytes(), b""), Ok(Some(apk.into())));
        assert_eq!(parse_pm_path(Some(1), b"", b""), Ok(None));
        assert_eq!(parse_pm_path(Some(20), b"", b"cmd: Can't find service: package"), Err(()));
        assert_eq!(parse_pm_path(Some(1), b"", b"Failure"), Err(()));
        assert_eq!(parse_pm_path(None, b"", b""), Err(()));
    }

    #[test]
    fn the_new_binary_only_comes_from_the_installed_app() {
        assert!(
            binary_of(Path::new("/data/app/a/b/base.apk")).unwrap().ends_with("libwwmguardd.so")
        );
        assert_eq!(binary_of(Path::new("/sdcard/base.apk")), None);
        assert_eq!(binary_of(Path::new("/data/appx/base.apk")), None);
    }
}

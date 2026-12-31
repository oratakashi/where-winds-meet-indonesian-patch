//! The real binary as a process: start over a pipe, take-over, continue after `exec`, shutdown.
//! No game files exist here, so nothing goes to the network.
#![cfg(all(unix, not(target_os = "android")))]
use serde_json::{Value, json};
use std::io::Write;
use std::path::Path;
use std::process::{Command, Stdio};
use std::time::{Duration, Instant};
use wwm_guardd::auth::{PrivateKey, PublicKey};
use wwm_guardd::client::Client;

const EXE: &str = env!("CARGO_BIN_EXE_wwm-guardd");

fn start(dir: &Path, request: &str) -> Value {
    start_as(dir, &["--standalone"], request)
}

fn start_as(dir: &Path, mode: &[&str], request: &str) -> Value {
    let mut p = Command::new(EXE)
        .arg("start")
        .args(mode)
        .env("WWM_GUARDD_DATA", dir.join("data"))
        .env("WWM_GUARDD_STORAGE", dir.join("storage"))
        .env("WWM_GUARDD_BINARY", EXE)
        .stdin(Stdio::piped())
        .stdout(Stdio::piped())
        .spawn()
        .unwrap();
    writeln!(p.stdin.take().unwrap(), "{request}").unwrap();
    // Returns only when the daemon has let go of stdout: that is what the app waits for.
    let out = p.wait_with_output().unwrap();
    serde_json::from_slice(&out.stdout).unwrap()
}

fn connect(key: &PrivateKey, started: &Value) -> std::io::Result<Client> {
    let port = started["port"].as_u64().unwrap() as u16;
    let daemon = PublicKey::from_base64(started["daemon_pub"].as_str().unwrap()).unwrap();
    let c = Client::connect(([127, 0, 0, 1], port).into(), port, key, &daemon)?;
    c.stream.set_read_timeout(Some(Duration::from_secs(10)))?;
    Ok(c)
}

fn ask(c: &mut Client, cmd: &str) -> Value {
    c.send(&json!({"id": 1, "cmd": cmd})).unwrap();
    c.receive().unwrap()
}

fn pid(dir: &Path) -> String {
    std::fs::read_to_string(dir.join("data.lock")).unwrap()
}

fn wait_for(what: &str, mut f: impl FnMut() -> bool) {
    let begun = Instant::now();
    while !f() {
        assert!(begun.elapsed() < Duration::from_secs(15), "{what}");
        std::thread::sleep(Duration::from_millis(50));
    }
}

#[test]
fn a_daemon_lives_is_replaced_continues_and_stops() {
    let tmp = tempfile::tempdir().unwrap();
    let dir = tmp.path();
    let key = PrivateKey::generate().unwrap();
    let request = json!({"app_pub": key.public().to_base64(), "lang": "en"}).to_string();

    let first = start(dir, &request);
    let snapshot = ask(&mut connect(&key, &first).unwrap(), "snapshot");
    assert_eq!(snapshot["ok"]["lang"], "en");
    let mode = std::os::unix::fs::PermissionsExt::mode(
        &std::fs::metadata(dir.join("data")).unwrap().permissions(),
    );
    assert_eq!(mode & 0o777, 0o700);

    // A second start takes over: the first is gone, with its keys.
    let first_pid = pid(dir);
    let second = start(dir, &request);
    assert_ne!(first["daemon_pub"], second["daemon_pub"]);
    assert_ne!(first_pid, pid(dir));
    assert!(connect(&key, &first).is_err());

    // Into the "new" binary: same process, port and keys.
    let second_pid = pid(dir);
    assert!(ask(&mut connect(&key, &second).unwrap(), "reexec").get("ok").is_some());
    let log = || std::fs::read_to_string(dir.join("data/daemon.log")).unwrap();
    wait_for("no exec", || log().contains("continuing as"));
    wait_for("not back after exec", || connect(&key, &second).is_ok());
    assert_eq!(pid(dir), second_pid);
    // Still the one holding the lock: a third start has to end it first.
    start(dir, &request);
    assert_ne!(pid(dir), second_pid);
    assert!(connect(&key, &second).is_err());

    // Two starts at once: both callers get an answer, and one daemon is left.
    let (a, b) = std::thread::scope(|s| {
        let (a, b) = (s.spawn(|| start(dir, &request)), s.spawn(|| start(dir, &request)));
        (a.join().unwrap(), b.join().unwrap())
    });
    assert!(a["port"].is_u64() && b["port"].is_u64(), "{a} {b}");
    wait_for("not exactly one daemon", || connect(&key, &a).is_ok() != connect(&key, &b).is_ok());
    let last = if connect(&key, &a).is_ok() { a } else { b };

    ask(&mut connect(&key, &last).unwrap(), "shutdown");
    wait_for("does not stop", || connect(&key, &last).is_err());
    assert!(log().contains("stopped on request"));
    assert!(!log().contains(&key.public().to_base64()), "no keys in the log");
}

#[test]
fn a_daemon_of_the_app_itself_knows_only_what_the_app_says() {
    let tmp = tempfile::tempdir().unwrap();
    let key = PrivateKey::generate().unwrap();
    let request = json!({"app_pub": key.public().to_base64()}).to_string();
    let data = tmp.path().join("own");
    let started = start_as(tmp.path(), &["--in-app", data.to_str().unwrap()], &request);
    let mut c = connect(&key, &started).unwrap();
    assert!(data.is_dir() && !tmp.path().join("data").exists());
    assert_eq!(ask(&mut c, "verify")["ok"]["game"], "unknown");
    c.send(&json!({"id": 1, "cmd": "set_game", "state": "closed"})).unwrap();
    assert!(c.receive().unwrap().get("ok").is_some());
    assert_eq!(ask(&mut c, "verify")["ok"]["game"], "closed");
    assert_eq!(ask(&mut c, "reexec")["error"]["code"], "app_not_found");
    ask(&mut c, "shutdown");
}

#[test]
fn a_bad_start_request_is_answered() {
    let tmp = tempfile::tempdir().unwrap();
    for bad in ["not json", r#"{"app_pub":"AAAA"}"#] {
        assert!(start(tmp.path(), bad)["error"].is_string());
    }
    assert!(!tmp.path().join("data").exists());
}

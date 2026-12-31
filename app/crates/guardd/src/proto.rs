//! The wire format between app and daemon: frames of `u32` little-endian length + UTF-8 JSON.
//!
//! No message carries a path, URL, package name or shell text: an app that somehow got past the
//! handshake can install or remove the patch and close the game, nothing else.
use crate::events::Incident;
use crate::game::GameState;
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};
use std::io::{self, Read, Write};
use wwm_guard_core::i18n::Lang;
use wwm_guard_core::model::FileReport;
use wwm_guard_core::remote::AppRelease;

/// Newest protocol this build speaks. The app may be one version older or newer: an app update
/// does not restart the daemon by itself.
pub const PROTO: u32 = 1;
pub const PROTO_MIN: u32 = 1;
pub const MAX_FRAME: usize = 256 << 10;
/// Before the other side has proven who it is.
pub const MAX_HANDSHAKE_FRAME: usize = 4 << 10;

pub fn write_frame(w: &mut impl Write, body: &[u8]) -> io::Result<()> {
    if body.len() > MAX_FRAME {
        return Err(io::Error::new(io::ErrorKind::InvalidInput, "frame too large"));
    }
    // One write, so a small frame is one packet.
    let mut out = Vec::with_capacity(4 + body.len());
    out.extend_from_slice(&(body.len() as u32).to_le_bytes());
    out.extend_from_slice(body);
    w.write_all(&out)?;
    w.flush()
}

/// The next frame, or `None` when the other side closed between two frames.
pub fn read_frame(r: &mut impl Read, max: usize) -> io::Result<Option<Vec<u8>>> {
    let mut len = [0; 4];
    let mut got = 0;
    while got < len.len() {
        match r.read(&mut len[got..]) {
            Ok(0) if got == 0 => return Ok(None),
            Ok(0) => return Err(io::ErrorKind::UnexpectedEof.into()),
            Ok(n) => got += n,
            Err(e) if e.kind() == io::ErrorKind::Interrupted => {}
            Err(e) => return Err(e),
        }
    }
    let len = u32::from_le_bytes(len) as usize;
    if len > max {
        return Err(io::Error::new(io::ErrorKind::InvalidData, "frame too large"));
    }
    let mut body = vec![0; len];
    r.read_exact(&mut body)?;
    Ok(Some(body))
}

pub fn write_json(w: &mut impl Write, v: &impl Serialize) -> io::Result<()> {
    write_frame(w, &serde_json::to_vec(v).map_err(io::Error::other)?)
}

/// app -> daemon, first message.
#[derive(Serialize, Deserialize, Debug)]
pub struct Hello {
    pub v: u32,
    pub nonce: String,
}

/// daemon -> app: the version both speak, and the daemon's proof.
#[derive(Serialize, Deserialize, Debug)]
pub struct Challenge {
    pub v: u32,
    pub nonce: String,
    pub sig: String,
}

/// app -> daemon: the app's proof. Requests may follow at once.
#[derive(Serialize, Deserialize, Debug)]
pub struct Proof {
    pub sig: String,
}

#[derive(Serialize, Deserialize, Clone, PartialEq, Eq, Debug)]
#[serde(tag = "cmd", rename_all = "snake_case")]
pub enum Cmd {
    Snapshot,
    /// Answers with a snapshot, then pushes one on every change.
    Subscribe,
    /// Look at the release again, whatever is cached.
    CheckNow,
    /// One ordinary pass, answered when it is over (the scheduled worker).
    Verify,
    /// Incidents up to this id were shown.
    AckEvents {
        up_to: u64,
    },
    /// Fields left out stay as they are.
    SetConfig {
        #[serde(default)]
        paused: Option<bool>,
        #[serde(default)]
        auto_update: Option<bool>,
        #[serde(default)]
        lang: Option<Lang>,
    },
    /// Install over a file of an unknown version. The app asks the user first.
    /// `dir`: the folder the user was shown when they confirmed.
    ForceInstall {
        dir: String,
    },
    /// Pause, then put the originals back.
    Restore,
    CloseGameAndInstall,
    /// What the app knows about the game, for a daemon that may not look itself (`start --in-app`).
    /// Has to be repeated, see `system::AppGame`.
    SetGame {
        state: GameState,
    },
    History,
    /// Open incidents stay.
    ClearHistory,
    ReadLog,
    /// Continue as the binary of the installed app version.
    Reexec,
    Shutdown,
}

#[derive(Serialize, Deserialize, Debug)]
pub struct Request {
    pub id: u64,
    #[serde(flatten)]
    pub cmd: Cmd,
}

/// Why a command was not carried out: `code` for the app's logic, `message` for the user.
#[derive(Serialize, Deserialize, Clone, PartialEq, Eq, Debug)]
pub struct Refusal {
    pub code: String,
    pub message: String,
}

impl Refusal {
    pub fn new(code: &str, message: impl Into<String>) -> Refusal {
        Refusal { code: code.into(), message: message.into() }
    }
}

pub type CmdResult = Result<Value, Refusal>;

/// `{"id":1,"ok":…}` or `{"id":1,"error":{"code":…,"message":…}}`
pub fn answer(id: u64, r: &CmdResult) -> Vec<u8> {
    let v = match r {
        Ok(v) => json!({"id": id, "ok": v}),
        Err(e) => json!({"id": id, "error": e}),
    };
    let body = v.to_string().into_bytes();
    if body.len() <= MAX_FRAME {
        return body;
    }
    json!({"id": id, "error": Refusal::new("too_large", "answer too large")})
        .to_string()
        .into_bytes()
}

/// What the guard is doing right now, with its text in the daemon's language.
#[derive(Serialize, Clone, PartialEq, Eq, Debug)]
pub struct TaskView {
    #[serde(flatten)]
    pub stage: wwm_guard_core::model::Stage,
    pub text: String,
}

#[derive(Serialize, Clone, Debug)]
pub struct Snapshot {
    pub proto: u32,
    pub version: String,
    pub game: GameState,
    /// The guarded folder; `None` while the game's files were not found.
    pub dir: Option<String>,
    pub files: Vec<FileReport>,
    pub paused: bool,
    pub auto_update: bool,
    pub lang: Lang,
    pub task: Option<TaskView>,
    /// Oldest first.
    pub incidents: Vec<Incident>,
    /// Unix seconds of the last pass, 0 before the first. Not worth a push on its own.
    pub last_check: u64,
    /// The app on the release, newer or not; `None` until it was read once.
    pub app_release: Option<AppRelease>,
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn frames_round_trip() {
        let mut buf = Vec::new();
        write_frame(&mut buf, b"one").unwrap();
        write_frame(&mut buf, b"").unwrap();
        assert_eq!(&buf[..7], b"\x03\0\0\0one");
        let mut r = &buf[..];
        assert_eq!(read_frame(&mut r, 10).unwrap().unwrap(), b"one");
        assert_eq!(read_frame(&mut r, 10).unwrap().unwrap(), b"");
        assert!(read_frame(&mut r, 10).unwrap().is_none(), "closed between frames");
    }

    #[test]
    fn broken_frames_are_errors() {
        assert!(read_frame(&mut &b"\x03\0"[..], 10).is_err(), "cut in the length");
        assert!(read_frame(&mut &b"\x03\0\0\0on"[..], 10).is_err(), "cut in the body");
        // The length alone must not make the daemon allocate 4 GB.
        assert!(read_frame(&mut &b"\xff\xff\xff\xff"[..], MAX_FRAME).is_err());
        assert!(read_frame(&mut &b"\x0b\0\0\0"[..], 10).is_err());
        assert!(write_frame(&mut Vec::new(), &vec![0; MAX_FRAME + 1]).is_err());
    }

    fn cmd(json: &str) -> Result<Cmd, String> {
        serde_json::from_str::<Request>(json).map(|r| r.cmd).map_err(|e| e.to_string())
    }

    #[test]
    fn commands_have_stable_names() {
        assert_eq!(cmd(r#"{"id":1,"cmd":"check_now"}"#), Ok(Cmd::CheckNow));
        assert_eq!(
            cmd(r#"{"id":1,"cmd":"ack_events","up_to":4}"#),
            Ok(Cmd::AckEvents { up_to: 4 })
        );
        assert_eq!(cmd(r#"{"id":1,"cmd":"close_game_and_install"}"#), Ok(Cmd::CloseGameAndInstall));
        assert_eq!(
            cmd(r#"{"id":1,"cmd":"set_config","lang":"en"}"#),
            Ok(Cmd::SetConfig { paused: None, auto_update: None, lang: Some(Lang::En) })
        );
        assert_eq!(
            cmd(r#"{"id":1,"cmd":"set_game","state":"closed"}"#),
            Ok(Cmd::SetGame { state: GameState::Closed })
        );
        assert!(cmd(r#"{"id":1,"cmd":"set_game","state":"asleep"}"#).is_err());
        // A newer app may send a field this daemon does not know.
        assert_eq!(cmd(r#"{"id":1,"cmd":"verify","new":1}"#), Ok(Cmd::Verify));
        assert!(cmd(r#"{"id":1,"cmd":"run_shell"}"#).is_err());
        assert!(cmd(r#"{"cmd":"verify"}"#).is_err(), "no id");
    }

    #[test]
    fn answers_never_exceed_a_frame() {
        assert_eq!(answer(7, &Ok(json!(1))), br#"{"id":7,"ok":1}"#);
        let big = answer(7, &Ok(json!("x".repeat(MAX_FRAME))));
        assert!(big.len() < 200 && String::from_utf8(big).unwrap().contains("too_large"));
    }

    /// The same file is read by the Android app's tests.
    #[test]
    fn a_snapshot_looks_the_way_the_app_reads_it() {
        use crate::events::{FileState, IncidentFile};
        use wwm_guard_core::model::{Stage, Status};
        let all: Value = serde_json::from_str(include_str!("../testdata/contract.json")).unwrap();
        let file = |name: &str, status, detail: &str| FileReport {
            name: name.into(),
            status,
            detail: detail.into(),
        };
        let s = Snapshot {
            proto: PROTO,
            version: "0.1.0".into(),
            game: GameState::Running,
            dir: Some("/storage/emulated/0/Android/data/x".into()),
            files: vec![
                file("translate_words_map_en", Status::Patched, ""),
                file("translate_words_map_en_diff", Status::Busy, "why"),
            ],
            paused: false,
            auto_update: true,
            lang: Lang::Id,
            task: Some(TaskView {
                stage: Stage::Downloading { percent: 40 },
                text: "Mengunduh 40%".into(),
            }),
            incidents: vec![Incident {
                id: 3,
                rev: 2,
                at: 1798073700,
                updated_at: 1798073774,
                state: FileState::WaitingForGame,
                files: [
                    ("translate_words_map_en", FileState::NoMatch, "why"),
                    ("translate_words_map_en_diff", FileState::WaitingForGame, ""),
                ]
                .map(|(n, state, d)| (n.to_string(), IncidentFile { state, detail: d.into() }))
                .into(),
            }],
            last_check: 1798073774,
            app_release: Some(AppRelease { version_code: 4, version: "0.3.0-beta".into() }),
        };
        assert_eq!(json!(s), all["snapshot"]);
        for name in all["commands"].as_array().unwrap() {
            let mut request = json!({"id": 1});
            request.as_object_mut().unwrap().extend(name.as_object().unwrap().clone());
            assert!(cmd(&request.to_string()).is_ok(), "{name}");
        }
    }
}

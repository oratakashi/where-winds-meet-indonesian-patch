//! Types shared by every backend module, plus the release manifest written by
//! `tools/make_manifest.py`.
use serde::{Deserialize, Serialize};
use std::path::Path;

/// 2: the release carries one zip (`archive`) instead of every file as its own asset.
pub const MANIFEST_SCHEMA: u32 = 2;

#[derive(Serialize, Deserialize, Clone, Copy, PartialEq, Eq, Hash, PartialOrd, Ord, Debug)]
#[serde(rename_all = "lowercase")]
pub enum Profile {
    Global,
    Cn,
}

impl Profile {
    pub const ALL: [Profile; 2] = [Profile::Global, Profile::Cn];

    pub fn key(self) -> &'static str {
        match self {
            Profile::Global => "global",
            Profile::Cn => "cn",
        }
    }

    /// Rolling GitHub release that carries this profile's build.
    pub fn release_tag(self) -> &'static str {
        match self {
            Profile::Global => "latest",
            Profile::Cn => "cn-latest",
        }
    }

    /// Files the patch replaces. The CN `*_diff` files are left alone (see README).
    pub fn files(self) -> &'static [&'static str] {
        match self {
            Profile::Global => &["translate_words_map_en", "translate_words_map_en_diff"],
            Profile::Cn => &["translate_words_map_zh_cn", "translate_words_map_zh_cn__small"],
        }
    }

    /// Locale folders worth guarding, relative to a game folder (`wwm_lite`, `yysls_fast`,
    /// or the Steam install folder).
    ///
    /// On Steam only `Package` holds: the in-game patcher re-downloads the `LocalData\Patch`
    /// overlay on every launch, so guarding it would only fight the patcher.
    ///
    /// Game v2.5 moved the files into a `v2` folder; the old folders stay listed for copies
    /// not updated yet. Only a folder that holds a locale file is ever picked.
    pub fn locale_dirs(self, client: Client) -> &'static [&'static str] {
        match (self, client) {
            (Profile::Global, Client::Steam) => &[PACKAGE_LOCALE_V2, PACKAGE_LOCALE],
            (Profile::Global, Client::Launcher) => {
                &[OVERLAY_LOCALE_V2, OVERLAY_LOCALE, PACKAGE_LOCALE_V2, PACKAGE_LOCALE]
            }
            (Profile::Cn, Client::Launcher) => &[r"LocalData\Patch\HD\v2\locale"],
            (Profile::Cn, Client::Steam) => &[],
            (Profile::Global, Client::Android) => &[ANDROID_LOCALE_V2, ANDROID_LOCALE],
            (Profile::Cn, Client::Android) => &[],
        }
    }
}

/// The hot-patch overlay: what the official launcher's client loads (up to game v2.3).
pub const OVERLAY_LOCALE: &str = r"LocalData\Patch\HD\oversea\locale";
/// The packaged copy: the only one that holds on Steam.
pub const PACKAGE_LOCALE: &str = r"Package\HD\oversea\locale";
/// Where game v2.5 moved the overlay to. The old folder is still there, without locale files.
pub const OVERLAY_LOCALE_V2: &str = r"LocalData\Patch\HD\oversea\v2\locale";
/// The same move for the packaged copy. Not seen on a real install yet (Steam was not checked
/// on v2.5), so it only counts when it holds the files.
pub const PACKAGE_LOCALE_V2: &str = r"Package\HD\oversea\v2\locale";

/// The overlay on Android, relative to `Android/data/<package>/files` (same move as on the PC).
pub const ANDROID_LOCALE: &str = "LocalData/Patch/HD/oversea/locale";
pub const ANDROID_LOCALE_V2: &str = "LocalData/Patch/HD/oversea/v2/locale";

/// Which client installed the game. It decides which locale folders are worth guarding.
#[derive(Serialize, Deserialize, Clone, Copy, PartialEq, Eq, Debug)]
#[serde(rename_all = "lowercase")]
pub enum Client {
    Steam,
    Launcher,
    Android,
}

impl Client {
    /// Steam games live under `<library>\steamapps\common\`; anything else is a launcher install.
    /// An Android build only ever sees the Android game.
    pub fn of(path: &Path) -> Client {
        if cfg!(target_os = "android") {
            return Client::Android;
        }
        let steam = path
            .components()
            .any(|c| c.as_os_str().to_string_lossy().eq_ignore_ascii_case("steamapps"));
        if steam { Client::Steam } else { Client::Launcher }
    }
}

#[derive(Serialize, Deserialize, Clone, PartialEq, Eq, Debug)]
pub struct FileEntry {
    pub name: String,
    pub original_sha256: String,
    pub original_size: u64,
    pub patched_sha256: String,
    pub patched_size: u64,
}

/// The release zip: every patched file of `Manifest::files`, stored flat by name.
#[derive(Serialize, Deserialize, Clone, PartialEq, Eq, Debug)]
pub struct Archive {
    pub name: String,
    pub sha256: String,
    pub size: u64,
}

#[derive(Serialize, Deserialize, Clone, Debug)]
pub struct Manifest {
    pub schema: u32,
    pub profile: String,
    #[serde(default)]
    pub commit: String,
    #[serde(default)]
    pub built_at: String,
    pub archive: Archive,
    pub files: Vec<FileEntry>,
    /// When CI signed this manifest (unix seconds, from the signature's trusted comment, not
    /// from the JSON). The guard never goes back to an older one: an old signed release served
    /// again cannot roll the translation back.
    #[serde(skip)]
    pub signed_at: u64,
}

impl Manifest {
    pub fn entry(&self, name: &str) -> Option<&FileEntry> {
        self.files.iter().find(|f| f.name == name)
    }
}

#[derive(Serialize, Clone, Copy, PartialEq, Eq, Debug)]
#[serde(rename_all = "lowercase")]
pub enum Status {
    /// Installed file is the known patched build.
    Patched,
    /// Installed file is the game's original and the guard did not touch it (paused).
    Original,
    /// Installed file matches no build we know: left untouched.
    Unknown,
    Missing,
    /// Still being written, or locked by the game/patcher. Retried shortly.
    Busy,
    Error,
}

#[derive(Serialize, Clone, Debug)]
pub struct FileReport {
    pub name: String,
    pub status: Status,
    pub detail: String,
}

#[derive(Serialize, Clone, Debug)]
pub struct DirReport {
    pub profile: Profile,
    pub client: Client,
    pub path: String,
    pub files: Vec<FileReport>,
}

/// One line of the history shown in the window.
#[derive(Serialize, Deserialize, Clone, Debug)]
pub struct LogLine {
    /// Unix seconds.
    pub at: u64,
    /// The line as written (in the language of that moment). Shown as is when `msg` is
    /// absent: history from before v0.6, and free-form errors carrying OS/network text.
    pub text: String,
    /// What happened, so the line is shown in the current language.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub msg: Option<LogMsg>,
}

impl LogLine {
    pub fn new(at: u64, text: String, msg: Option<LogMsg>) -> LogLine {
        LogLine { at, text, msg }
    }

    /// The line in the current language.
    pub fn display(&self) -> String {
        self.msg.as_ref().map_or_else(|| self.text.clone(), LogMsg::text)
    }
}

/// A history line the app can phrase in any language.
#[derive(Serialize, Deserialize, Clone, PartialEq, Eq, Debug)]
#[serde(tag = "kind", rename_all = "snake_case")]
pub enum LogMsg {
    Restored { name: String },
    Installed { name: String },
    Uninstalled { name: String },
    AppUpdateReady { version: String },
    AppUpdated { version: String },
    AppUpdateFailed { version: String, code: Option<i32> },
}

impl LogMsg {
    pub fn text(&self) -> String {
        match self {
            LogMsg::Restored { name } => tf!("log.overwritten_by_the_patcher", name = name),
            LogMsg::Installed { name } => {
                tf!("log.latest_build_installed", name = name)
            }
            LogMsg::Uninstalled { name } => {
                tf!("log.original_file_restored", name = name)
            }
            LogMsg::AppUpdateReady { version } => {
                tf!("log.patch_guard_v_downloaded", version = version)
            }
            LogMsg::AppUpdated { version } => {
                tf!("log.patch_guard_updated_to", version = version)
            }
            LogMsg::AppUpdateFailed { version, code } => {
                let code = code
                    .map_or_else(|| t!("log.code_did_not_start").to_string(), |c| c.to_string());
                tf!("log.updating_patch_guard_to", version = version, code = code)
            }
        }
    }
}

impl From<&Event> for LogMsg {
    fn from(e: &Event) -> LogMsg {
        match e {
            Event::Restored { name, .. } => LogMsg::Restored { name: name.clone() },
            Event::Installed { name, .. } => LogMsg::Installed { name: name.clone() },
            Event::Uninstalled { name, .. } => LogMsg::Uninstalled { name: name.clone() },
        }
    }
}

/// What a row of the Home "Aktivitas" card is about.
#[derive(Serialize, Clone, PartialEq, Eq, Debug)]
#[serde(tag = "kind", rename_all = "snake_case")]
pub enum TaskKind {
    /// The translation patch of one profile (its release zip, then its files).
    Patch { profile: Profile },
    /// A newer Patch Guard being downloaded.
    AppUpdate { version: String },
}

/// Where a download / install stands, shown as text ("Mengunduh 25%", "Memasang").
#[derive(Serialize, Clone, PartialEq, Eq, Debug)]
#[serde(tag = "stage", rename_all = "snake_case")]
pub enum Stage {
    Downloading {
        percent: u8,
    },
    /// Hash / signature checks and extraction.
    Verifying,
    Installing,
    /// Downloaded, but the game file is in use: installed once it is free.
    Waiting,
    Done,
    Failed {
        error: String,
    },
}

impl Stage {
    /// No more progress is coming for this pass.
    pub fn is_final(&self) -> bool {
        matches!(self, Stage::Waiting | Stage::Done | Stage::Failed { .. })
    }

    pub fn text(&self) -> String {
        match self {
            Stage::Downloading { percent } => tf!("task.downloading", percent = percent),
            Stage::Verifying => t!("task.verifying").into(),
            Stage::Installing => t!("task.installing").into(),
            Stage::Waiting => t!("task.waiting").into(),
            Stage::Done => t!("task.done").into(),
            Stage::Failed { error } => tf!("task.failed", error = error),
        }
    }
}

/// `done` of `total` bytes as a whole percentage, never above 100.
pub fn percent(done: u64, total: u64) -> u8 {
    (done.min(total) * 100).checked_div(total).unwrap_or(0) as u8
}

/// One row of the "Aktivitas" card.
#[derive(Serialize, Clone, PartialEq, Eq, Debug)]
pub struct Task {
    pub kind: TaskKind,
    pub stage: Stage,
    /// Unix seconds of the last change.
    pub at: u64,
}

/// Something the guard did, worth a log line and a notification.
#[derive(Clone, PartialEq, Eq, Debug)]
pub enum Event {
    /// The patcher put the original back; the cached patched build was reinstalled.
    Restored { profile: Profile, name: String },
    /// A build was downloaded and installed (new game version or new translation).
    Installed { profile: Profile, name: String },
    /// The original/previous file was put back on request.
    Uninstalled { profile: Profile, name: String },
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::i18n::{self, Lang};

    #[test]
    fn percent_is_whole_and_capped() {
        assert_eq!(percent(0, 0), 0);
        assert_eq!(percent(1, 3), 33);
        assert_eq!(percent(3, 3), 100);
        // The download reads one byte past the expected size to catch an oversized asset.
        assert_eq!(percent(4, 3), 100);
    }

    #[test]
    fn stage_texts_follow_the_language() {
        i18n::set(Lang::En);
        assert_eq!(Stage::Downloading { percent: 25 }.text(), "Downloading 25%");
        i18n::set(Lang::Id);
        assert_eq!(Stage::Downloading { percent: 25 }.text(), "Mengunduh 25%");
        assert_eq!(Stage::Installing.text(), "Memasang");
        assert!(Stage::Done.is_final() && !Stage::Verifying.is_final());
    }

    #[test]
    fn old_history_lines_still_load_and_show_their_text() {
        let l: LogLine =
            serde_json::from_str(r#"{"at": 5, "text": "file asli dikembalikan"}"#).unwrap();
        assert_eq!((l.msg.as_ref(), l.display().as_str()), (None, "file asli dikembalikan"));
    }

    #[test]
    fn structured_lines_are_shown_in_the_current_language() {
        let m = LogMsg::Restored { name: "translate_words_map_en".into() };
        let l = LogLine::new(1, m.text(), Some(m));
        let json = serde_json::to_string(&l).unwrap();
        assert!(json.contains(r#""kind":"restored""#), "{json}");
        let back: LogLine = serde_json::from_str(&json).unwrap();
        i18n::set(Lang::En);
        assert!(back.display().contains("reinstalled"), "{}", back.display());
        i18n::set(Lang::Id);
        assert!(back.display().contains("dipasang kembali"));
    }

    #[test]
    fn each_client_has_its_own_folders() {
        let dirs = |c| Profile::Global.locale_dirs(c);
        // Steam re-downloads the overlay on every launch: only the package is guarded there.
        assert!(dirs(Client::Steam).iter().all(|d| d.starts_with("Package")));
        // The v2.5 folder is tried before the one it replaced.
        assert_eq!(dirs(Client::Launcher)[..2], [OVERLAY_LOCALE_V2, OVERLAY_LOCALE]);
        assert_eq!(dirs(Client::Android), [ANDROID_LOCALE_V2, ANDROID_LOCALE]);
        assert!(Profile::Cn.locale_dirs(Client::Android).is_empty());
    }

    #[test]
    fn android_folders_are_the_overlay_with_forward_slashes() {
        assert_eq!(ANDROID_LOCALE, OVERLAY_LOCALE.replace('\\', "/"));
        assert_eq!(ANDROID_LOCALE_V2, OVERLAY_LOCALE_V2.replace('\\', "/"));
    }

    #[cfg(windows)]
    #[test]
    fn a_steam_library_is_told_apart_by_its_folder() {
        assert_eq!(Client::of(Path::new(r"D:\Games\SteamApps\common\wwm")), Client::Steam);
        assert_eq!(Client::of(Path::new(r"D:\Games\wwm_lite")), Client::Launcher);
        assert_eq!(Client::of(Path::new(r"D:\my steamapps backup\wwm")), Client::Launcher);
    }

    #[test]
    fn names_in_saved_files_do_not_change() {
        for (c, s) in
            [(Client::Steam, "steam"), (Client::Launcher, "launcher"), (Client::Android, "android")]
        {
            assert_eq!(serde_json::to_value(c).unwrap(), s);
        }
        for p in Profile::ALL {
            assert_eq!(serde_json::to_value(p).unwrap(), p.key());
        }
    }

    #[test]
    fn events_become_history_lines() {
        let e = Event::Restored { profile: Profile::Global, name: "f".into() };
        assert_eq!(LogMsg::from(&e), LogMsg::Restored { name: "f".into() });
        let e = Event::Uninstalled { profile: Profile::Cn, name: "g".into() };
        assert_eq!(LogMsg::from(&e), LogMsg::Uninstalled { name: "g".into() });
    }
}

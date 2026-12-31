//! Finding the game: its process and its locale folder.
use serde::{Deserialize, Serialize};
use std::fs;
use std::path::{Path, PathBuf};
use wwm_guard_core::model::{Client, Profile};

#[derive(Serialize, Deserialize, Clone, Copy, PartialEq, Eq, Debug)]
#[serde(rename_all = "lowercase")]
pub enum GameState {
    Closed,
    Running,
    /// The process list could not be read. Treated like running: nothing is written.
    Unknown,
}

/// A process of the game that never used more memory than this did not load the game itself.
/// Measured on a Tab A11+: 129 MB for a background job, over 280 MB two seconds into the splash
/// screen.
const BACKGROUND_MAX_KB: u64 = 200 << 10;

/// Looks for a process named exactly `package`. `com.netease.yysls:PushService` lives on after
/// the game is closed and does not count.
///
/// Android also starts a process with the game's very name for scheduled jobs (seen: Google's
/// statistics upload, minutes after the game was closed and right after a force-stop). It counts
/// as closed only when it stayed small *and* `has_screen` is sure that the game has no activity.
pub fn state(proc_root: &Path, package: &str, has_screen: impl Fn() -> Option<bool>) -> GameState {
    // Without the right to see other users' processes, /proc looks fine but has no init: "no
    // game found" would then be a guess.
    if !proc_root.join("1").is_dir() {
        return GameState::Unknown;
    }
    let Ok(rd) = fs::read_dir(proc_root) else { return GameState::Unknown };
    for e in rd.flatten() {
        let name = e.file_name();
        if !name.to_string_lossy().bytes().all(|b| b.is_ascii_digit()) {
            continue;
        }
        // A process may end while we look.
        let Ok(cmdline) = fs::read(e.path().join("cmdline")) else { continue };
        if cmdline.split(|b| *b == 0).next() != Some(package.as_bytes()) {
            continue;
        }
        let small = peak_memory_kb(&e.path()).is_some_and(|kb| kb < BACKGROUND_MAX_KB);
        if !(small && has_screen() == Some(false)) {
            return GameState::Running;
        }
    }
    GameState::Closed
}

fn peak_memory_kb(process: &Path) -> Option<u64> {
    let status = fs::read_to_string(process.join("status")).ok()?;
    let line = status.lines().find_map(|l| l.strip_prefix("VmHWM:"))?;
    line.trim().strip_suffix("kB")?.trim().parse().ok()
}

/// Whether `package` has an activity in the output of `dumpsys activity activities`. `None` if
/// that is not such a list.
pub fn listed_activity(dump: &str, package: &str) -> Option<bool> {
    if !dump.starts_with("ACTIVITY MANAGER ACTIVITIES") || !dump.contains("ActivityRecord{") {
        return None;
    }
    let component = format!(" {package}/");
    // `source=` is the screen rotation history: it names activities that are long gone.
    let mut lines = dump.lines().filter(|l| !l.trim_start().starts_with("source="));
    Some(lines.any(|l| l.contains("ActivityRecord{") && l.contains(&component)))
}

/// The locale folders the game may use, best first. `storage` is `/storage/emulated/0`.
pub fn candidates(storage: &Path, package: &str) -> Vec<PathBuf> {
    let files = storage.join("Android/data").join(package).join("files");
    Profile::Global.locale_dirs(Client::Android).iter().map(|d| files.join(d)).collect()
}

/// Whether `dir` really holds the main locale file. The folder alone proves nothing: game v2.5
/// left the old one behind, and leftovers such as `<name>.bak` may sit in it.
pub fn holds_files(dir: &Path) -> bool {
    dir.join(Profile::Global.files()[0]).is_file()
}

#[cfg(test)]
mod tests {
    use super::*;

    const GAME: &str = "com.netease.yysls";

    fn proc_with(list: &[(&str, &[u8])]) -> tempfile::TempDir {
        let t = tempfile::tempdir().unwrap();
        for (pid, cmdline) in list {
            fs::create_dir(t.path().join(pid)).unwrap();
            fs::write(t.path().join(pid).join("cmdline"), cmdline).unwrap();
        }
        t
    }

    #[test]
    fn only_the_exact_process_name_counts() {
        let run =
            |c: &[u8]| state(proc_with(&[("1", b"init\0"), ("77", c)]).path(), GAME, || Some(true));
        assert_eq!(run(b"com.netease.yysls\0"), GameState::Running);
        // Android pads the name of an app process with zeros.
        assert_eq!(run(b"com.netease.yysls\0\0\0\0"), GameState::Running);
        assert_eq!(run(b"com.netease.yysls:PushService\0"), GameState::Closed);
        assert_eq!(run(b"com.netease.yysls.helper\0"), GameState::Closed);
        assert_eq!(run(b"logcat\0com.netease.yysls\0"), GameState::Closed);
        assert_eq!(run(b""), GameState::Closed);
    }

    #[test]
    fn a_background_job_of_the_game_is_not_the_game() {
        let run = |status: &str, screen: Option<bool>| {
            let t = proc_with(&[("1", b"init\0"), ("77", b"com.netease.yysls\0")]);
            fs::write(t.path().join("77/status"), status).unwrap();
            state(t.path(), GAME, || screen)
        };
        let (job, game) = ("Name:\tx\nVmHWM:\t  129148 kB\n", "VmHWM:\t  381732 kB\n");
        assert_eq!(run(job, Some(false)), GameState::Closed);
        assert_eq!(run(job, Some(true)), GameState::Running, "the game is just starting");
        assert_eq!(run(job, None), GameState::Running, "not sure");
        assert_eq!(run(game, Some(false)), GameState::Running, "still has the old files loaded");
        assert_eq!(run("Name:\tx\n", Some(false)), GameState::Running, "not sure");
    }

    #[test]
    fn activities_are_read_from_the_real_list() {
        let list =
            |l: &str| format!("ACTIVITY MANAGER ACTIVITIES (dumpsys activity activities)\n{l}\n");
        let game = "  * Hist  #0: ActivityRecord{63420195 u0 com.netease.yysls/com.netease.game.MessiahNativeActivity t46}";
        let other = "  * Hist  #0: ActivityRecord{1 u0 com.android.settings/.Settings t1}";
        // Stays behind after the game is closed.
        let task =
            "  mLastFocusedRootTask=Task{4dcc22a #46 type=standard A=10367:com.netease.yysls}";
        assert_eq!(listed_activity(&list(&format!("{other}\n{game}")), GAME), Some(true));
        assert_eq!(listed_activity(&list(&format!("{other}\n{task}")), GAME), Some(false));
        let rotation = "        source=ActivityRecord{207902254 u0 com.netease.yysls/com.netease.ntunisdk.external.protocol.ProtocolLauncher t52} SCREEN_ORIENTATION_SENSOR_LANDSCAPE";
        assert_eq!(listed_activity(&list(&format!("{other}\n{rotation}")), GAME), Some(false));
        assert_eq!(listed_activity(&list(""), GAME), None, "there is always a launcher");
        assert_eq!(listed_activity("Can't find service: activity", GAME), None);
    }

    #[test]
    fn a_process_list_that_hides_others_is_unknown() {
        assert_eq!(
            state(proc_with(&[("77", b"wwm-guardd\0")]).path(), GAME, || Some(true)),
            GameState::Unknown
        );
        assert_eq!(state(Path::new("/no/such/proc"), GAME, || Some(false)), GameState::Unknown);
    }

    #[test]
    fn the_v2_folder_comes_first_and_needs_the_real_file() {
        let t = tempfile::tempdir().unwrap();
        let dirs = candidates(t.path(), GAME);
        assert!(dirs[0].ends_with(
            "Android/data/com.netease.yysls/files/LocalData/Patch/HD/oversea/v2/locale"
        ));
        assert!(dirs[1].ends_with("LocalData/Patch/HD/oversea/locale"));
        fs::create_dir_all(&dirs[0]).unwrap();
        fs::write(dirs[0].join("translate_words_map_en.bak"), b"x").unwrap();
        assert!(!holds_files(&dirs[0]));
        fs::write(dirs[0].join("translate_words_map_en"), b"x").unwrap();
        assert!(holds_files(&dirs[0]));
    }
}

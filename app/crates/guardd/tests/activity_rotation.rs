use wwm_guardd::GAME_PACKAGE;
use wwm_guardd::game::listed_activity;

const HEADER: &str = "ACTIVITY MANAGER ACTIVITIES";
const LAUNCHER: &str = "  ActivityRecord{1 u0 com.example.launcher/.Home t1}";
const GAME: &str = "  ActivityRecord{2 u0 com.netease.yysls/.Game t2}";

#[test]
fn rotation_history_does_not_hide_a_real_game_activity() {
    let dump = format!(
        "{HEADER}\n{LAUNCHER}\n    source=ActivityRecord{{3 u0 com.netease.yysls/.Old t3}}\n{GAME}"
    );
    assert_eq!(listed_activity(&dump, GAME_PACKAGE), Some(true));
}

#[test]
fn rotation_history_alone_is_not_a_running_game() {
    let dump =
        format!("{HEADER}\n{LAUNCHER}\n\t source=ActivityRecord{{3 u0 com.netease.yysls/.Old t3}}");
    assert_eq!(listed_activity(&dump, GAME_PACKAGE), Some(false));
}

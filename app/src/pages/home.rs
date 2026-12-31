//! Home: the current status, and the folders being guarded ("active directories") together
//! with the game folders found on this machine that are not guarded yet.
use super::{client_title, clock, profile_title};
use crate::fluent::{
    Button, ButtonStyle, Tone, caption, card, card_row, divider, glyph, group, group_title,
    info_bar, status_icon, status_label, subtitle, theme,
};
use crate::model::{Client, DirReport, FileReport, Profile, Stage, Status, Task, TaskKind};
use crate::state::{AppState, Confirm, Found};
use gpui::prelude::*;
use gpui::{AnyElement, App, Div, Entity, SharedString, div, px};
use std::path::PathBuf;
use std::rc::Rc;

pub fn render(state: &Entity<AppState>, cx: &mut App) -> Vec<AnyElement> {
    let s = state.read(cx);
    let dirs = s.snap.dirs.clone();
    let pending: Vec<Found> = s.found.iter().filter(|f| !f.guarded).cloned().collect();
    // Picking a folder by hand is the fallback: prominent only when nothing was detected.
    let nothing_found = s.found.is_empty();
    let no_dirs = dirs.is_empty();

    let app_update = s.snap.app_update.clone();
    let mut out: Vec<AnyElement> = Vec::new();
    if let Some(v) = app_update {
        let restart = state.clone();
        out.push(
            info_bar(
                "app-update",
                false,
                tf!("home.patch_guard_v_is", v = v),
                if s.snap.auto_install_app {
                    t!("home.downloaded_and_verified_patch")
                } else {
                    t!("home.downloaded_and_verified_manual")
                }
                .into(),
                Button::new("app-update-restart", t!("home.restart_now"))
                    .style(ButtonStyle::Accent)
                    .on_click(move |_, _, cx| restart.update(cx, |s, cx| s.restart_for_update(cx))),
                cx,
            )
            .into_any_element(),
        );
    }
    out.push(hero(state, cx).into_any_element());
    let tasks = state.read(cx).snap.tasks.clone();
    if !tasks.is_empty() {
        out.push(
            group(group_title(t!("home.activity"))).child(activity(tasks, cx)).into_any_element(),
        );
    }

    let rescan = state.clone();
    let pick = state.clone();
    let header = div()
        .flex()
        .items_center()
        .gap(px(8.))
        .child(group_title(t!("home.active_folders")).flex_1())
        .child(
            Button::new("rescan", t!("home.detect_again"))
                .icon(glyph::REFRESH)
                .style(ButtonStyle::Subtle)
                .on_click(move |_, _, cx| rescan.update(cx, |s, cx| s.rescan(cx))),
        )
        .child(
            Button::new("pick", t!("home.choose_folder_manually"))
                .icon(glyph::ADD)
                .style(if nothing_found { ButtonStyle::Accent } else { ButtonStyle::Standard })
                .on_click(move |_, _, cx| pick.update(cx, |s, cx| s.add_folder(cx))),
        );
    let mut folders = group(header);
    if no_dirs {
        let (title, hint) = if nothing_found {
            (t!("home.game_not_found_automatically"), t!("home.choose_the_where_winds"))
        } else {
            (t!("home.not_set_up"), t!("home.no_game_folder_is"))
        };
        folders = folders.child(card(cx).child(card_row(glyph::FOLDER, title, hint, cx)));
    }
    for (i, d) in dirs.into_iter().enumerate() {
        folders = folders.child(dir_card(i, d, state, cx));
    }
    out.push(folders.into_any_element());
    if !pending.is_empty() {
        out.push(detected(pending, state, cx).into_any_element());
    }
    out
}

/// Status summary, like the banner at the top of Windows Update.
fn hero(state: &Entity<AppState>, cx: &App) -> Div {
    let t = theme(cx).clone();
    let s = state.read(cx);
    let u = &s.snap;
    let files = || u.dirs.iter().flat_map(|d| &d.files);
    let working = u.tasks.iter().any(|t| !t.stage.is_final());
    let (g, tone, title, sub) = if u.dirs.is_empty() {
        (glyph::ADD, Tone::Muted, t!("home.not_set_up"), t!("home.no_game_folder_is"))
    } else if u.paused {
        (glyph::PAUSE, Tone::Warning, t!("home.guard_paused"), t!("home.game_files_are_left"))
    } else if working {
        (glyph::SYNC, Tone::Info, t!("home.updating"), t!("home.see_activity_below"))
    } else if files().any(|f| f.status == Status::Error) {
        (
            glyph::STATUS_ERROR,
            Tone::Error,
            t!("home.something_needs_attention"),
            t!("home.see_history_for_details"),
        )
    } else if files().any(|f| f.status == Status::Busy) {
        (
            glyph::SYNC,
            Tone::Info,
            t!("home.waiting_for_game_files"),
            t!("home.files_are_being_written"),
        )
    } else if files().any(|f| f.status == Status::Unknown) {
        (
            glyph::STATUS_WARNING,
            Tone::Warning,
            t!("home.waiting_for_a_new"),
            t!("home.this_game_file_version"),
        )
    } else {
        (
            glyph::STATUS_SUCCESS,
            Tone::Success,
            t!("home.patch_guarded"),
            t!("home.reinstalled_automatically_if_overwritten"),
        )
    };
    let last = u.last_check.map(|at| {
        let c = clock(at);
        tf!("common.last_checked", c = c)
    });
    let checking = u.checking;
    let disabled = u.checking || u.dirs.is_empty();
    let check = state.clone();
    card(cx)
        .flex_row()
        .items_center()
        .gap(px(16.))
        .px(px(16.))
        .py(px(20.))
        .child(status_icon(g, tone, 40., cx))
        .child(
            div()
                .flex()
                .flex_col()
                .flex_1()
                .min_w_0()
                .child(subtitle(title, cx))
                .child(div().text_color(t.muted_fg).child(sub))
                .children(last.map(|l| caption(l, cx))),
        )
        .child(
            Button::new(
                "check",
                if checking { t!("common.checking") } else { t!("common.check_now") },
            )
            .disabled(disabled)
            .on_click(move |_, _, cx| check.update(cx, |s, cx| s.check_now(cx))),
        )
}

/// What is being downloaded / installed, one row each, like the update list of Windows
/// Update: a name and a line of status text ("Mengunduh 25%", "Memasang", "Selesai").
fn activity(tasks: Vec<Task>, cx: &App) -> Div {
    let mut c = card(cx);
    for (i, task) in tasks.into_iter().enumerate() {
        let title: SharedString = match &task.kind {
            TaskKind::Patch { profile } => profile_title(*profile).into(),
            TaskKind::AppUpdate { version } => tf!("home.task_app_update", v = version).into(),
        };
        let (g, tone) = match task.stage {
            Stage::Done => (glyph::STATUS_SUCCESS, Tone::Success),
            Stage::Failed { .. } => (glyph::STATUS_ERROR, Tone::Error),
            _ => (glyph::SYNC, Tone::Info),
        };
        let status = match task.stage {
            Stage::Done | Stage::Failed { .. } => {
                let c = clock(task.at);
                format!("{} · {c}", task.stage.text())
            }
            _ => task.stage.text(),
        };
        if i > 0 {
            c = c.child(divider(cx));
        }
        c = c.child(
            div()
                .flex()
                .items_center()
                .gap(px(12.))
                .px(px(16.))
                .py(px(10.))
                .child(status_icon(g, tone, 16., cx))
                .child(
                    div()
                        .flex()
                        .flex_col()
                        .flex_1()
                        .min_w_0()
                        .child(title)
                        .child(caption(status, cx)),
                ),
        );
    }
    c
}

/// `Global · Steam`: which game, and which client it belongs to.
fn game_title(p: Profile, c: Client) -> String {
    format!("{} · {}", profile_title(p), client_title(c))
}

/// Game folders found on this machine that are not guarded yet.
fn detected(pending: Vec<Found>, state: &Entity<AppState>, cx: &App) -> Div {
    let all: Vec<PathBuf> = pending.iter().map(|f| f.path.clone()).collect();
    let many = all.len() > 1;
    let header = div()
        .flex()
        .items_center()
        .gap(px(8.))
        .child(
            div()
                .flex_1()
                .min_w_0()
                .child(group_title(t!("home.games_detected")))
                .child(caption(t!("home.found_on_this_pc"), cx)),
        )
        .when(many, |el| {
            let st = state.clone();
            el.child(
                Button::new("guard-all", t!("home.guard_all")).style(ButtonStyle::Accent).on_click(
                    move |_, _, cx| {
                        let all = all.clone();
                        st.update(cx, |s, cx| s.add_detected(all, cx))
                    },
                ),
            )
        });
    let mut out = group(header);
    for (i, f) in pending.into_iter().enumerate() {
        let st = state.clone();
        let path = f.path.clone();
        let title = game_title(f.profile, f.client);
        out = out.child(
            card(cx).child(
                card_row(glyph::FOLDER, title, f.path.display().to_string(), cx).child(
                    Button::new(("guard", i), t!("home.guard"))
                        .style(if many { ButtonStyle::Standard } else { ButtonStyle::Accent })
                        .on_click(move |_, _, cx| {
                            let p = vec![path.clone()];
                            st.update(cx, |s, cx| s.add_detected(p, cx))
                        }),
                ),
            ),
        );
    }
    out
}

fn file_status(s: Status) -> (&'static str, Tone, &'static str) {
    match s {
        Status::Patched => (glyph::STATUS_SUCCESS, Tone::Success, t!("home.status.installed")),
        Status::Original => (glyph::STATUS_WARNING, Tone::Warning, t!("home.status.original")),
        Status::Unknown => (glyph::STATUS_WARNING, Tone::Warning, t!("home.status.unknown")),
        Status::Missing => (glyph::STATUS_INFO, Tone::Muted, t!("home.status.missing")),
        Status::Busy => (glyph::SYNC, Tone::Info, t!("home.status.waiting")),
        Status::Error => (glyph::STATUS_ERROR, Tone::Error, t!("home.status.failed")),
    }
}

/// A guarded folder: its actions at the end of the header, its files under it (`SettingsExpander`).
fn dir_card(i: usize, dir: DirReport, state: &Entity<AppState>, cx: &App) -> Div {
    let has_unknown = dir.files.iter().any(|f| f.status == Status::Unknown);
    let path = PathBuf::from(&dir.path);
    let force_state = state.clone();
    let force_path = path.clone();
    let remove_state = state.clone();
    let title = game_title(dir.profile, dir.client);
    let header = card_row(glyph::FOLDER, title, dir.path, cx).child(
        Button::new(("remove", i), t!("home.stop_guarding")).on_click(move |_, _, cx| {
            let p = path.clone();
            remove_state.update(cx, |s, cx| {
                s.ask(
                    Confirm {
                        title: t!("home.stop_guarding_title").into(),
                        body: t!("home.stop_guarding_body").into(),
                        primary: t!("home.stop_guarding").into(),
                        action: Rc::new(move |s, cx| s.remove_folder(p.clone(), cx)),
                    },
                    cx,
                )
            })
        }),
    );
    let mut c = card(cx).child(header);
    for f in dir.files {
        c = c.child(divider(cx)).child(file_row(f, cx));
    }
    c.when(has_unknown, |c| {
        let force =
            Button::new(("force", i), t!("home.force_install")).on_click(move |_, _, cx| {
                let path = force_path.clone();
                force_state.update(cx, |s, cx| {
                    s.ask(
                        Confirm {
                            title: t!("home.force_install_title").into(),
                            body: t!("home.force_install_body").into(),
                            primary: t!("home.force_install").into(),
                            action: Rc::new(move |s, cx| s.force_install(path.clone(), cx)),
                        },
                        cx,
                    )
                })
            });
        c.child(divider(cx)).child(div().flex().justify_end().px(px(16.)).py(px(12.)).child(force))
    })
}

fn file_row(file: FileReport, cx: &App) -> Div {
    let (g, tone, label) = file_status(file.status);
    let detail: Option<SharedString> = (!file.detail.is_empty()).then(|| file.detail.into());
    div()
        .flex()
        .items_center()
        .gap(px(16.))
        // In line with the title above: past its icon.
        .pl(px(52.))
        .pr(px(16.))
        .py(px(12.))
        .child(
            div()
                .flex()
                .flex_col()
                .flex_1()
                .min_w_0()
                .child(file.name)
                .children(detail.map(|d| caption(d, cx))),
        )
        .child(status_label(g, tone, label, cx))
}

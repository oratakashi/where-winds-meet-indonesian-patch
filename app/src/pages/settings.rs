//! Settings: language, autostart, translation and app updates, pause, and putting the
//! original files back. One card per setting, grouped as in Windows Settings.
use crate::fluent::{Button, Radio, Toggle, caption, card, card_row, glyph, group, group_title};
use crate::i18n::{self, Lang};
use crate::model::TaskKind;
use crate::state::{AppState, Confirm};
use gpui::prelude::*;
use gpui::{AnyElement, App, Context, Div, Entity, div, px};
use std::rc::Rc;

pub fn render(state: &Entity<AppState>, cx: &mut App) -> Vec<AnyElement> {
    let s = state.read(cx);
    let no_dirs = s.snap.dirs.is_empty();
    let app_checking = s.snap.app_update_checking;
    // A download running now: its stage, as on Home.
    let downloading = s.snap.tasks.iter().find_map(|t| match &t.kind {
        TaskKind::AppUpdate { version } => Some(format!("v{version}: {}", t.stage.text())),
        _ => None,
    });
    let update_note = match (downloading, &s.snap.app_update, &s.snap.app_update_note) {
        (Some(d), _, _) => d,
        (None, Some(v), _) => tf!("settings.version_is_ready_to", v = v),
        (None, None, Some(n)) => n.text(),
        (None, None, None) => t!("settings.updates_are_checked_automatically").to_string(),
    };
    let version = {
        let v = env!("CARGO_PKG_VERSION");
        tf!("common.version", v = v)
    };

    let (restore, check) = (state.clone(), state.clone());
    vec![
        group(group_title(t!("settings.group.general")))
            .child(language(state, cx))
            .child(switch(
                state,
                "autostart",
                glyph::POWER,
                t!("settings.run_when_windows_starts"),
                t!("settings.start_in_the_tray"),
                s.autostart,
                AppState::set_autostart,
                cx,
            ))
            .child(caption(t!("settings.closing_this_window_hides"), cx).pt(px(4.)))
            .into_any_element(),
        group(group_title(t!("settings.group.guard")))
            .child(switch(
                state,
                "auto-update",
                glyph::SYNC,
                t!("settings.update_the_translation_automatically"),
                t!("settings.install_new_translation_builds"),
                s.snap.auto_update,
                AppState::set_auto_update,
                cx,
            ))
            .child(switch(
                state,
                "paused",
                glyph::PAUSE,
                t!("settings.pause_the_guard"),
                t!("settings.only_watch_never_change"),
                s.snap.paused,
                AppState::set_paused,
                cx,
            ))
            .child(
                card(cx).child(
                    card_row(
                        glyph::UNDO,
                        t!("settings.restore.row"),
                        t!("settings.restore.hint"),
                        cx,
                    )
                    .child(
                        Button::new("restore", t!("settings.restore.button"))
                            .disabled(no_dirs)
                            .on_click(move |_, _, cx| {
                                restore.update(cx, |s, cx| {
                                    s.ask(
                                        Confirm {
                                            title: t!("settings.restore.title").into(),
                                            body: t!("settings.restore.body").into(),
                                            primary: t!("settings.restore.button").into(),
                                            action: Rc::new(|s, cx| s.restore_originals(cx)),
                                        },
                                        cx,
                                    )
                                })
                            }),
                    ),
                ),
            )
            .into_any_element(),
        group(group_title("Patch Guard"))
            .child(switch(
                state,
                "auto-update-app",
                glyph::DOWNLOAD,
                t!("settings.update_patch_guard_automatically"),
                t!("settings.download_new_versions_in"),
                s.snap.auto_update_app,
                AppState::set_auto_update_app,
                cx,
            ))
            .child(switch(
                state,
                "auto-install-app",
                glyph::PACKAGE,
                t!("settings.install_updates_automatically"),
                t!("settings.install_when_quitting_or_starting"),
                s.snap.auto_install_app,
                AppState::set_auto_install_app,
                cx,
            ))
            .child(
                card(cx).child(
                    card_row(glyph::INFO, version, update_note, cx).child(
                        Button::new(
                            "check-app-update",
                            if app_checking {
                                t!("common.checking")
                            } else {
                                t!("settings.check_for_updates")
                            },
                        )
                        .disabled(app_checking)
                        .on_click(move |_, _, cx| check.update(cx, |s, cx| s.check_app_update(cx))),
                    ),
                ),
            )
            .into_any_element(),
    ]
}

/// "Bahasa / Language": the label is bilingual so it can be found whichever language is on.
fn language(state: &Entity<AppState>, cx: &App) -> Div {
    let current = i18n::get();
    let mut choices = div().flex().flex_none().gap(px(24.));
    for lang in Lang::ALL {
        let st = state.clone();
        choices = choices.child(Radio::new(
            ("lang", lang as usize),
            i18n::text_in(lang, "lang.name"),
            lang == current,
            move |_, _, cx| st.update(cx, |s, cx| s.set_language(lang, cx)),
        ));
    }
    card(cx).child(
        card_row(glyph::GLOBE, t!("settings.language.title"), t!("settings.language.hint"), cx)
            .child(choices),
    )
}

#[allow(clippy::too_many_arguments)]
fn switch(
    state: &Entity<AppState>,
    id: &'static str,
    glyph: &'static str,
    title: &'static str,
    hint: &'static str,
    on: bool,
    set: fn(&mut AppState, bool, &mut Context<AppState>),
    cx: &App,
) -> Div {
    let state = state.clone();
    card(cx).child(
        card_row(glyph, title, hint, cx).child(
            Toggle::new(id, title, on)
                .on_change(move |v, _, cx| state.update(cx, |s, cx| set(s, v, cx))),
        ),
    )
}

//! A small WinUI 3 (Fluent) look-alike on top of plain GPUI: just the controls the window
//! needs. Colours come from [`Theme`]; text uses Segoe UI Variable and icons are glyphs of the
//! system icon font (Segoe Fluent Icons / Segoe MDL2 Assets), so no assets are bundled.
//!
//! Text follows the WinUI type ramp: Caption 12/16, Body 14/20, Body Strong (semibold),
//! Subtitle 20/28, Title 28/36. No other size, weight or typeface.
pub mod theme;

pub use theme::{Theme, theme};

use gpui::prelude::*;
use gpui::{
    App, ClickEvent, Div, ElementId, FocusHandle, FontWeight, Hsla, Role, SharedString, Stateful,
    Toggled, Window, div, px,
};
use std::rc::Rc;

/// Segoe Fluent Icons code points.
pub mod glyph {
    pub const HOME: &str = "\u{E80F}";
    pub const SETTINGS: &str = "\u{E713}";
    pub const HISTORY: &str = "\u{E81C}";
    pub const ADD: &str = "\u{E710}";
    pub const PAUSE: &str = "\u{E769}";
    pub const SYNC: &str = "\u{E895}";
    pub const REFRESH: &str = "\u{E72C}";
    pub const FOLDER: &str = "\u{E8B7}";
    pub const DELETE: &str = "\u{E74D}";
    pub const CANCEL: &str = "\u{E711}";
    pub const INFO: &str = "\u{E946}";
    pub const GLOBE: &str = "\u{E774}";
    pub const POWER: &str = "\u{E7E8}";
    pub const DOWNLOAD: &str = "\u{E896}";
    pub const UNDO: &str = "\u{E7A7}";
    pub const PACKAGE: &str = "\u{E7B8}";
    /// Marks made to sit inside a filled circle, drawn at the circle's size.
    pub const STATUS_WARNING: &str = "\u{F13C}";
    pub const STATUS_ERROR: &str = "\u{F13D}";
    pub const STATUS_SUCCESS: &str = "\u{F13E}";
    pub const STATUS_INFO: &str = "\u{F13F}";
}

pub type Handler = Rc<dyn Fn(&ClickEvent, &mut Window, &mut App)>;
type ToggleHandler = Rc<dyn Fn(bool, &mut Window, &mut App)>;

pub fn icon(glyph: &'static str, size: f32, color: Hsla, cx: &App) -> Div {
    div()
        .flex_none()
        .font_family(theme(cx).icon_font.clone())
        .text_size(px(size))
        .line_height(px(size))
        .text_color(color)
        .child(glyph)
}

pub fn caption(text: impl Into<SharedString>, cx: &App) -> Div {
    div().text_size(px(12.)).line_height(px(16.)).text_color(theme(cx).muted_fg).child(text.into())
}

pub fn page_title(text: &'static str, cx: &App) -> Stateful<Div> {
    div()
        .id(text)
        .font_family(theme(cx).display_font.clone())
        .text_size(px(28.))
        .line_height(px(36.))
        .font_weight(FontWeight::SEMIBOLD)
        .role(Role::Heading)
        .aria_level(1)
        .child(text)
}

pub fn body_strong(text: impl Into<SharedString>) -> Div {
    div().font_weight(FontWeight::SEMIBOLD).child(text.into())
}

pub fn subtitle(text: impl Into<SharedString>, cx: &App) -> Div {
    div()
        .font_family(theme(cx).display_font.clone())
        .text_size(px(20.))
        .line_height(px(28.))
        .font_weight(FontWeight::SEMIBOLD)
        .child(text.into())
}

/// Heading of a group of cards.
pub fn group_title(text: impl Into<SharedString>) -> Stateful<Div> {
    let text = text.into();
    body_strong(text.clone()).id(text).role(Role::Heading).aria_level(2)
}

/// A group of cards under one heading, stacked like the cards of Windows Settings.
pub fn group(header: impl IntoElement) -> Div {
    div().flex().flex_col().gap(px(4.)).pt(px(16.)).child(div().pb(px(4.)).child(header))
}

/// A layer card (`CardBackgroundFillColorDefault` + `CardStrokeColorDefault`).
pub fn card(cx: &App) -> Div {
    let t = theme(cx);
    div()
        .flex()
        .flex_col()
        .bg(t.card)
        .border_1()
        .border_color(t.border)
        .rounded(px(4.))
        .overflow_hidden()
}

/// Icon, title and description of a card, with room for a control at the end: the
/// `SettingsCard` of the Windows Community Toolkit.
pub fn card_row(
    g: &'static str,
    title: impl Into<SharedString>,
    hint: impl Into<SharedString>,
    cx: &App,
) -> Div {
    div()
        .flex()
        .items_center()
        .gap(px(16.))
        .min_h(px(68.))
        .px(px(16.))
        .py(px(12.))
        .child(icon(g, 20., theme(cx).foreground, cx))
        .child(
            div()
                .flex()
                .flex_col()
                .flex_1()
                .min_w_0()
                .child(div().child(title.into()))
                .child(caption(hint, cx)),
        )
}

pub fn divider(cx: &App) -> Div {
    div().h(px(1.)).w_full().flex_none().bg(theme(cx).border)
}

/// The focus handle a control keeps between frames, and whether to draw its focus ring
/// (keyboard only, like `UseSystemFocusVisuals`).
pub fn focus_state(id: &ElementId, window: &mut Window, cx: &mut App) -> (FocusHandle, bool) {
    let state = window.use_keyed_state(ElementId::from((id.clone(), "focus")), cx, |_, cx| {
        cx.focus_handle().tab_stop(true)
    });
    let handle = state.read(cx).clone();
    let ring = handle.is_focused(window) && window.last_input_was_keyboard();
    (handle, ring)
}

/// Drawn around the control, so it shows on any fill and nothing moves.
pub fn focus_ring(radius: f32, cx: &App) -> Div {
    div()
        .absolute()
        .top(px(-4.))
        .left(px(-4.))
        .right(px(-4.))
        .bottom(px(-4.))
        .rounded(px(radius + 3.))
        .border_2()
        .border_color(theme(cx).foreground)
}

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum ButtonStyle {
    Accent,
    Standard,
    Subtle,
}

#[derive(IntoElement)]
pub struct Button {
    id: ElementId,
    label: SharedString,
    glyph: Option<&'static str>,
    icon_only: bool,
    style: ButtonStyle,
    wide: bool,
    disabled: bool,
    on_click: Option<Handler>,
}

impl Button {
    pub fn new(id: impl Into<ElementId>, label: impl Into<SharedString>) -> Self {
        Button {
            id: id.into(),
            label: label.into(),
            glyph: None,
            icon_only: false,
            style: ButtonStyle::Standard,
            wide: false,
            disabled: false,
            on_click: None,
        }
    }
    pub fn icon(mut self, glyph: &'static str) -> Self {
        self.glyph = Some(glyph);
        self
    }
    /// The label is only read out.
    pub fn icon_only(mut self) -> Self {
        self.icon_only = true;
        self
    }
    pub fn style(mut self, style: ButtonStyle) -> Self {
        self.style = style;
        self
    }
    /// Share the row's width with the other wide buttons (dialog footers).
    pub fn wide(mut self) -> Self {
        self.wide = true;
        self
    }
    pub fn disabled(mut self, disabled: bool) -> Self {
        self.disabled = disabled;
        self
    }
    pub fn on_click(mut self, f: impl Fn(&ClickEvent, &mut Window, &mut App) + 'static) -> Self {
        self.on_click = Some(Rc::new(f));
        self
    }
}

impl RenderOnce for Button {
    fn render(self, window: &mut Window, cx: &mut App) -> impl IntoElement {
        let t = theme(cx).clone();
        let transparent = gpui::transparent_black();
        let (mut bg, hover, pressed, mut fg, border) = match self.style {
            ButtonStyle::Accent => {
                (t.accent, t.accent_hover, t.accent_pressed, t.accent_fg, transparent)
            }
            ButtonStyle::Standard => {
                (t.control, t.control_hover, t.control_pressed, t.foreground, t.control_border)
            }
            ButtonStyle::Subtle => {
                (transparent, t.subtle_hover, t.subtle_pressed, t.foreground, transparent)
            }
        };
        if self.disabled {
            fg = t.disabled_fg;
            if self.style == ButtonStyle::Accent {
                bg = t.control_pressed;
            }
        }
        let (focus, ring) = focus_state(&self.id, window, cx);
        let mut el = div()
            .id(self.id)
            .relative()
            .flex()
            .when(self.wide, |el| el.flex_1())
            .when(!self.wide, |el| el.flex_none())
            .items_center()
            .justify_center()
            .gap(px(8.))
            .h(px(32.))
            .px(px(if self.icon_only { 7. } else { 11. }))
            .rounded(px(4.))
            .border_1()
            .border_color(border)
            .bg(bg)
            .text_color(fg)
            .whitespace_nowrap()
            .role(Role::Button)
            .aria_label(self.label.clone());
        if let Some(g) = self.glyph {
            el = el.child(icon(g, 16., fg, cx));
        }
        if !self.icon_only {
            el = el.child(self.label);
        }
        if self.disabled {
            return el;
        }
        el = el
            .track_focus(&focus)
            .hover(move |s| s.bg(hover))
            .active(move |s| s.bg(pressed))
            .when(ring, |el| el.child(focus_ring(4., cx)));
        if let Some(f) = self.on_click {
            el = el.on_click(move |e, w, cx| f(e, w, cx));
        }
        el
    }
}

/// WinUI `ToggleSwitch`, with its state in words before it as in Windows Settings.
#[derive(IntoElement)]
pub struct Toggle {
    id: ElementId,
    label: SharedString,
    on: bool,
    on_change: Option<ToggleHandler>,
}

impl Toggle {
    pub fn new(id: impl Into<ElementId>, label: impl Into<SharedString>, on: bool) -> Self {
        Toggle { id: id.into(), label: label.into(), on, on_change: None }
    }
    pub fn on_change(mut self, f: impl Fn(bool, &mut Window, &mut App) + 'static) -> Self {
        self.on_change = Some(Rc::new(f));
        self
    }
}

impl RenderOnce for Toggle {
    fn render(self, window: &mut Window, cx: &mut App) -> impl IntoElement {
        let t = theme(cx).clone();
        let on = self.on;
        let hover = if on { t.accent_hover } else { t.subtle_hover };
        let (focus, ring) = focus_state(&self.id, window, cx);
        let mut el = div()
            .id(self.id)
            .group("toggle")
            .flex()
            .flex_none()
            .items_center()
            .gap(px(12.))
            .track_focus(&focus)
            .role(Role::Switch)
            .aria_label(self.label)
            .aria_toggled(if on { Toggled::True } else { Toggled::False })
            .child(if on { t!("settings.on") } else { t!("settings.off") })
            .child(
                div()
                    .relative()
                    .flex()
                    .items_center()
                    .w(px(40.))
                    .h(px(20.))
                    .px(px(3.))
                    .rounded_full()
                    .border_1()
                    .border_color(if on { t.accent } else { t.switch_border })
                    .bg(if on { t.accent } else { gpui::transparent_black() })
                    .group_hover("toggle", move |s| s.bg(hover))
                    .when(on, |el| el.justify_end())
                    .child(div().size(px(12.)).rounded_full().bg(if on {
                        t.accent_fg
                    } else {
                        t.switch_knob
                    }))
                    .when(ring, |el| el.child(focus_ring(10., cx))),
            );
        if let Some(f) = self.on_change {
            el = el.on_click(move |_, w, cx| f(!on, w, cx));
        }
        el
    }
}

/// WinUI `RadioButton`: one of a few choices that all fit on screen.
#[derive(IntoElement)]
pub struct Radio {
    id: ElementId,
    label: SharedString,
    selected: bool,
    on_click: Handler,
}

impl Radio {
    pub fn new(
        id: impl Into<ElementId>,
        label: impl Into<SharedString>,
        selected: bool,
        on_click: impl Fn(&ClickEvent, &mut Window, &mut App) + 'static,
    ) -> Self {
        Radio { id: id.into(), label: label.into(), selected, on_click: Rc::new(on_click) }
    }
}

impl RenderOnce for Radio {
    fn render(self, window: &mut Window, cx: &mut App) -> impl IntoElement {
        let t = theme(cx).clone();
        let on = self.selected;
        let hover = if on { t.accent_hover } else { t.subtle_hover };
        let (focus, ring) = focus_state(&self.id, window, cx);
        let f = self.on_click;
        div()
            .id(self.id)
            .group("radio")
            .relative()
            .flex()
            .flex_none()
            .items_center()
            .gap(px(8.))
            .h(px(32.))
            .track_focus(&focus)
            .role(Role::RadioButton)
            .aria_label(self.label.clone())
            .aria_toggled(if on { Toggled::True } else { Toggled::False })
            .child(
                div()
                    .flex()
                    .flex_none()
                    .items_center()
                    .justify_center()
                    .size(px(20.))
                    .rounded_full()
                    .border_1()
                    .border_color(if on { t.accent } else { t.switch_border })
                    .bg(if on { t.accent } else { gpui::transparent_black() })
                    .group_hover("radio", move |s| s.bg(hover))
                    .when(on, |el| el.child(div().size(px(10.)).rounded_full().bg(t.accent_fg))),
            )
            .child(self.label)
            .when(ring, |el| el.child(focus_ring(4., cx)))
            .on_click(move |e, w, cx| f(e, w, cx))
    }
}

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum Tone {
    Success,
    Warning,
    Info,
    Muted,
    Error,
}

impl Tone {
    fn color(self, t: &Theme) -> Hsla {
        match self {
            Tone::Success => t.success,
            Tone::Warning => t.warning,
            Tone::Info => t.info,
            Tone::Muted => t.muted_fg,
            Tone::Error => t.destructive,
        }
    }
}

/// A filled circle with a mark in it, as in `InfoBar` and Windows Update.
pub fn status_icon(g: &'static str, tone: Tone, size: f32, cx: &App) -> Div {
    let t = theme(cx);
    // The status marks bring their own margin; any other glyph needs one.
    let mark = if ("\u{F13C}"..="\u{F13F}").contains(&g) { size } else { size / 2. };
    div()
        .flex()
        .flex_none()
        .items_center()
        .justify_center()
        .size(px(size))
        .rounded_full()
        .bg(tone.color(t))
        .child(icon(g, mark, t.accent_fg, cx))
}

/// The state of one thing: mark and word.
pub fn status_label(g: &'static str, tone: Tone, label: impl Into<SharedString>, cx: &App) -> Div {
    div()
        .flex()
        .flex_none()
        .items_center()
        .gap(px(8.))
        .child(status_icon(g, tone, 16., cx))
        .child(label.into())
}

/// WinUI `InfoBar`; `end` is its action or close button.
pub fn info_bar(
    id: &'static str,
    error: bool,
    title: impl Into<SharedString>,
    message: SharedString,
    end: Button,
    cx: &App,
) -> Stateful<Div> {
    let t = theme(cx);
    let (g, tone, bg, role) = if error {
        (glyph::STATUS_ERROR, Tone::Error, t.destructive_bg, Role::Alert)
    } else {
        (glyph::STATUS_INFO, Tone::Info, t.info_bg, Role::Status)
    };
    div()
        .id(id)
        .flex()
        .items_start()
        .gap(px(12.))
        .px(px(16.))
        .py(px(8.))
        .rounded(px(4.))
        .border_1()
        .border_color(t.border)
        .bg(bg)
        .role(role)
        .child(status_icon(g, tone, 16., cx).mt(px(8.)))
        .child(
            div()
                .flex()
                .flex_col()
                .flex_1()
                .min_w_0()
                .py(px(6.))
                .child(body_strong(title))
                .child(message),
        )
        .child(end)
}

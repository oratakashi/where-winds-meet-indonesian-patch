//! WWM Patch Guard — keeps the Indonesian patch installed after NetEase's patcher puts the
//! original locale files back. The rules are in `crates/guard-core` (shared with Android);
//! `core/` holds the background engine (no UI), `shell/` the OS integration (tray, single instance, autostart); `fluent/` + `pages/` the
//! GPUI window, `app.rs` ties it together.
#[macro_use]
extern crate wwm_guard_core;

pub mod app;
pub mod core;
pub mod fluent;
pub mod pages;
pub mod shell;
pub mod state;

pub use core::{engine, locations, update};
pub use wwm_guard_core::{guard, host, i18n, model, remote, signature, store};

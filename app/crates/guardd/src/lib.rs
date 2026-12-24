//! `wwm-guardd`, the Android side of Patch Guard. The app starts it over ADB, so it runs as the
//! `shell` user (UID 2000) and may write the game's files under `Android/data`. On Android 7-10
//! it runs as a child of the app instead (`start --in-app`). It keeps the
//! patch installed with the rules of `wwm-guard-core` and takes orders only from the app that
//! started it (`auth`, `server`). Design: `docs/Patch-Guard-Android-Plan.md`, sections 5-7.
//!
//! Only `bootstrap` needs Unix; everything else also builds and is tested on Windows.
#[macro_use]
extern crate wwm_guard_core;

pub mod auth;
#[cfg(unix)]
pub mod bootstrap;
pub mod client;
pub mod events;
pub mod game;
pub mod log;
pub mod proto;
pub mod runner;
pub mod server;
pub mod system;
#[cfg(test)]
mod test_rig;

/// The game packages the daemon may touch. Never taken from the app.
pub const GAME_PACKAGE: &str = "com.netease.yysls";
/// The app this daemon belongs to.
pub const APP_PACKAGE: &str = "com.oratakashi.wwm.guard";
pub const VERSION: &str = env!("CARGO_PKG_VERSION");
/// Sent with every request to the release server.
pub const USER_AGENT: &str = concat!("wwm-patch-guard-android/", env!("CARGO_PKG_VERSION"));

pub fn unix_now() -> u64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map_or(0, |d| d.as_secs())
}

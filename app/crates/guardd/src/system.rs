//! Everything the daemon asks the device for, behind a trait so the rules run in tests.
use crate::game::GameState;
use crate::runner::Msg;
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::sync::mpsc::Sender;
use std::time::Duration;
use wwm_guard_core::model::{Archive, Manifest, Profile};
use wwm_guard_core::remote::{AppRelease, Remote};

pub trait System: Send + Sync {
    fn game_state(&self) -> GameState;
    /// `am force-stop`; only ever on the user's tap.
    fn stop_game(&self);
    /// `None`: could not be found out.
    fn app_installed(&self) -> Option<bool>;
    /// This daemon's binary in the app version installed now.
    fn new_binary(&self) -> Option<PathBuf>;
    /// Wake the app: there is something to tell the user. Must not block, and carries no
    /// details; the app asks for them over the authenticated connection.
    fn tell_app(&self);
    /// Free bytes where the daemon keeps its data.
    fn free_space(&self) -> Option<u64>;
}

/// Tell the guard loop when the game opens or closes: a patch waiting for that must not sit
/// through a long retry.
pub fn watch_game(system: Arc<dyn System>, tx: Sender<Msg>) {
    let mut last = system.game_state();
    loop {
        let pause = if last == GameState::Closed { 10 } else { 3 };
        std::thread::sleep(Duration::from_secs(pause));
        let now = system.game_state();
        if now != last {
            last = now;
            if tx.send(Msg::GameChanged).is_err() {
                return;
            }
        }
    }
}

/// Free space a download needs: zip, unpacked files, backups and the copy being written.
pub const MIN_FREE: u64 = 300 << 20;

/// Refuses a download the device has no room for, before it fills up.
#[derive(Clone)]
pub struct SpaceChecked<R> {
    pub inner: R,
    pub system: Arc<dyn System>,
}

impl<R: Remote> Remote for SpaceChecked<R> {
    fn manifest(&self, profile: Profile) -> Result<Manifest, String> {
        self.inner.manifest(profile)
    }

    fn download(
        &self,
        profile: Profile,
        archive: &Archive,
        dest: &Path,
        on_progress: &mut dyn FnMut(u64),
    ) -> Result<String, String> {
        if let Some(free) = self.system.free_space().filter(|f| *f < MIN_FREE) {
            return Err(tf!("guardd.not_enough_space", free = free >> 20, need = MIN_FREE >> 20));
        }
        self.inner.download(profile, archive, dest, on_progress)
    }

    fn android_app(&self) -> Option<AppRelease> {
        self.inner.android_app()
    }
}

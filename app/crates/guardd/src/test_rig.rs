//! A device made of a temp folder: fake game files, a fake release and a fake game process.
use crate::game::GameState;
use crate::runner::{Runner, Settings, first_snapshot};
use crate::server::Shared;
use crate::system::{SpaceChecked, System};
use std::collections::BTreeMap;
use std::fs;
use std::io::{Cursor, Write};
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};
use std::time::{Duration, SystemTime};
use wwm_guard_core::model::{Archive, FileEntry, MANIFEST_SCHEMA, Manifest, Profile};
use wwm_guard_core::remote::{AppRelease, Remote};
use wwm_guard_core::store::{Store, sha256_bytes};

pub const MAIN: &str = "translate_words_map_en";
pub const DIFF: &str = "translate_words_map_en_diff";

/// What the device answers; tests change it while the daemon runs.
pub struct Device {
    pub game: Mutex<GameState>,
    /// What `stop_game` leaves behind.
    pub after_stop: Mutex<GameState>,
    /// The game state from the n-th question on, for races inside one pass.
    pub then: Mutex<Option<(u32, GameState)>>,
    pub free: Mutex<Option<u64>>,
    pub binary: Mutex<Option<PathBuf>>,
    /// How often the app was woken.
    pub told: Mutex<u32>,
}

impl System for Device {
    fn game_state(&self) -> GameState {
        let mut then = self.then.lock().unwrap();
        if let Some((left, state)) = *then {
            if left == 0 {
                *self.game.lock().unwrap() = state;
                *then = None;
            } else {
                *then = Some((left - 1, state));
            }
        }
        *self.game.lock().unwrap()
    }

    fn stop_game(&self) {
        *self.game.lock().unwrap() = *self.after_stop.lock().unwrap();
    }

    fn app_installed(&self) -> Option<bool> {
        Some(true)
    }

    fn new_binary(&self) -> Option<PathBuf> {
        self.binary.lock().unwrap().clone()
    }

    fn tell_app(&self) {
        *self.told.lock().unwrap() += 1;
    }

    fn free_space(&self) -> Option<u64> {
        *self.free.lock().unwrap()
    }
}

/// name -> (original, patched)
type Build = BTreeMap<&'static str, (Vec<u8>, Vec<u8>)>;

/// `1`: held by a test, looking for the app takes that long.
#[derive(Clone, Default)]
pub struct Release(pub Arc<Mutex<Option<Build>>>, pub Arc<Mutex<()>>);

impl Release {
    pub fn publish(&self, files: &[(&'static str, &str, &str)]) {
        let b = files
            .iter()
            .map(|(n, o, p)| (*n, (o.as_bytes().to_vec(), p.as_bytes().to_vec())))
            .collect();
        *self.0.lock().unwrap() = Some(b);
    }

    fn zip(b: &Build) -> Vec<u8> {
        let mut z = zip::ZipWriter::new(Cursor::new(Vec::new()));
        for (n, (_, p)) in b {
            z.start_file(*n, zip::write::SimpleFileOptions::default()).unwrap();
            z.write_all(p).unwrap();
        }
        z.finish().unwrap().into_inner()
    }
}

impl Remote for Release {
    fn manifest(&self, _: Profile) -> Result<Manifest, String> {
        let b = self.0.lock().unwrap();
        let b = b.as_ref().ok_or("offline")?;
        let zip = Release::zip(b);
        Ok(Manifest {
            schema: MANIFEST_SCHEMA,
            profile: "global".into(),
            commit: String::new(),
            built_at: String::new(),
            archive: Archive {
                name: "p.zip".into(),
                sha256: sha256_bytes(&zip),
                size: zip.len() as u64,
            },
            files: b
                .iter()
                .map(|(n, (o, p))| FileEntry {
                    name: n.to_string(),
                    original_sha256: sha256_bytes(o),
                    original_size: o.len() as u64,
                    patched_sha256: sha256_bytes(p),
                    patched_size: p.len() as u64,
                })
                .collect(),
            signed_at: 0,
        })
    }

    fn download(
        &self,
        _: Profile,
        _: &Archive,
        dest: &Path,
        _: &mut dyn FnMut(u64),
    ) -> Result<String, String> {
        let zip = Release::zip(self.0.lock().unwrap().as_ref().ok_or("offline")?);
        fs::write(dest, &zip).map_err(|e| e.to_string())?;
        Ok(sha256_bytes(&zip))
    }

    fn android_app(&self) -> Option<AppRelease> {
        let _slow = self.1.lock().unwrap();
        self.0
            .lock()
            .unwrap()
            .as_ref()
            .map(|_| AppRelease { version_code: 4, version: "0.3.0-beta".into() })
    }
}

pub struct Rig {
    pub tmp: tempfile::TempDir,
    pub device: Arc<Device>,
    pub release: Release,
    pub shared: Arc<Shared>,
}

impl Rig {
    pub fn new() -> Rig {
        let tmp = tempfile::tempdir().unwrap();
        let store = Store::new(tmp.path().join("data")).unwrap();
        let device = Device {
            game: Mutex::new(GameState::Closed),
            after_stop: Mutex::new(GameState::Closed),
            then: Mutex::new(None),
            free: Mutex::new(None),
            binary: Mutex::new(None),
            told: Mutex::new(0),
        };
        let shared = Arc::new(Shared::new(first_snapshot(&store.load_config())));
        Rig { tmp, device: Arc::new(device), release: Release::default(), shared }
    }

    pub fn store(&self) -> Store {
        Store::new(self.tmp.path().join("data")).unwrap()
    }

    /// A daemon on this device; a second call is a restart.
    pub fn runner(&self) -> Runner<SpaceChecked<Release>> {
        let set = Settings {
            store: self.store(),
            storage: self.tmp.path().join("storage"),
            standalone: true,
        };
        let cfg = set.store.load_config();
        let remote = SpaceChecked { inner: self.release.clone(), system: self.device.clone() };
        Runner::new(set, cfg, remote, self.device.clone(), self.shared.clone())
    }

    /// 0 = the v2 folder, 1 = the one before game v2.5.
    pub fn dir(&self, n: usize) -> PathBuf {
        crate::game::candidates(&self.tmp.path().join("storage"), crate::GAME_PACKAGE)[n].clone()
    }

    /// The game (or its updater) writes a file, long enough ago to be settled.
    pub fn write(&self, dir: usize, name: &str, data: &str) {
        fs::create_dir_all(self.dir(dir)).unwrap();
        let p = self.dir(dir).join(name);
        fs::write(&p, data).unwrap();
        let f = fs::File::options().write(true).open(&p).unwrap();
        f.set_modified(SystemTime::now() - Duration::from_secs(60 + data.len() as u64)).unwrap();
    }

    /// Let both files look long settled, for a daemon that did not write them itself.
    pub fn age(&self) {
        for n in [MAIN, DIFF] {
            self.write(0, n, &self.read(n));
        }
    }

    pub fn read(&self, name: &str) -> String {
        fs::read_to_string(self.dir(0).join(name)).unwrap()
    }

    pub fn game(&self, s: GameState) {
        *self.device.game.lock().unwrap() = s;
    }

    /// Both files patched, nothing to report.
    pub fn patched(&self) -> Runner<SpaceChecked<Release>> {
        self.release.publish(&[(MAIN, "orig", "patched"), (DIFF, "diff orig", "diff patched")]);
        self.write(0, MAIN, "orig");
        self.write(0, DIFF, "diff orig");
        let mut r = self.runner();
        r.pass(false, None);
        assert_eq!(
            (self.read(MAIN).as_str(), self.read(DIFF).as_str()),
            ("patched", "diff patched")
        );
        r
    }
}

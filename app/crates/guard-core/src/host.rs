//! What differs between platforms when a game file is about to be replaced.
use std::path::Path;

pub trait Host {
    /// Whether the game file at `path` can be replaced (or put back, if it is missing) right now. While it cannot, the guard
    /// copies nothing, reports the file as busy and tries again later.
    fn replaceable(&self, path: &Path) -> bool;
}

/// A desktop PC: the game keeps its files open, so the file itself tells whether it is in use.
#[derive(Clone, Copy, Default, Debug)]
pub struct DesktopHost;

impl Host for DesktopHost {
    /// Opened for delete access with full sharing, which fails while another process holds the
    /// file open without delete sharing (the game, the patcher). Only Windows locks files like
    /// that; elsewhere a file can always be replaced.
    fn replaceable(&self, path: &Path) -> bool {
        #[cfg(windows)]
        {
            use std::os::windows::fs::OpenOptionsExt;
            const DELETE: u32 = 0x0001_0000;
            const SHARE_ALL: u32 = 0x1 | 0x2 | 0x4;
            match std::fs::OpenOptions::new().access_mode(DELETE).share_mode(SHARE_ALL).open(path) {
                Ok(_) => true,
                Err(e) => e.kind() == std::io::ErrorKind::NotFound,
            }
        }
        #[cfg(not(windows))]
        {
            let _ = path;
            true
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_free_file_can_be_replaced() {
        let tmp = tempfile::tempdir().unwrap();
        let f = tmp.path().join("f");
        std::fs::write(&f, b"x").unwrap();
        assert!(DesktopHost.replaceable(&f));
        assert_eq!(std::fs::read(&f).unwrap(), b"x", "asking does not change the file");
    }

    #[cfg(windows)]
    #[test]
    fn a_file_held_without_delete_sharing_cannot() {
        use std::os::windows::fs::OpenOptionsExt;
        let tmp = tempfile::tempdir().unwrap();
        let f = tmp.path().join("f");
        std::fs::write(&f, b"x").unwrap();
        let held = std::fs::File::options().read(true).share_mode(1).open(&f).unwrap();
        assert!(!DesktopHost.replaceable(&f));
        drop(held);
        assert!(DesktopHost.replaceable(&f));
    }
}

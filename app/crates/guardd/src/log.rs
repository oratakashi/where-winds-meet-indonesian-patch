//! `daemon.log`, for bug reports. Never holds keys or anything the app sent.
use std::fs;
use std::io::Write;
use std::path::PathBuf;
use std::sync::Mutex;

/// The log moves to `daemon.log.old` at this size, so both together stay below 1 MB.
const MAX: u64 = 512 << 10;

static FILE: Mutex<Option<PathBuf>> = Mutex::new(None);

pub fn open(path: PathBuf) {
    *FILE.lock().unwrap_or_else(|e| e.into_inner()) = Some(path);
}

pub fn line(text: &str) {
    let file = FILE.lock().unwrap_or_else(|e| e.into_inner());
    if let Some(path) = &*file {
        write(path, text);
    }
}

fn write(path: &PathBuf, text: &str) {
    if fs::metadata(path).is_ok_and(|m| m.len() > MAX) {
        let _ = fs::rename(path, path.with_extension("log.old"));
    }
    if let Ok(mut f) = fs::File::options().create(true).append(true).open(path) {
        let _ = writeln!(f, "{} {}", crate::unix_now(), text.replace('\n', " | "));
    }
}

/// The last `max` bytes, from the start of a line.
pub fn tail(max: usize) -> String {
    let file = FILE.lock().unwrap_or_else(|e| e.into_inner());
    file.as_ref().map_or_else(String::new, |p| tail_of(&fs::read(p).unwrap_or_default(), max))
}

fn tail_of(all: &[u8], max: usize) -> String {
    if all.len() <= max {
        return String::from_utf8_lossy(all).into_owned();
    }
    let cut = &all[all.len() - max..];
    let start = cut.iter().position(|b| *b == b'\n').map_or(0, |i| i + 1);
    String::from_utf8_lossy(&cut[start..]).into_owned()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_tail_starts_at_a_line() {
        assert_eq!(tail_of(b"one\ntwo\n", 100), "one\ntwo\n");
        assert_eq!(tail_of(b"one\ntwo\nthree\n", 8), "three\n");
    }

    #[test]
    fn a_full_log_is_moved_aside() {
        let t = tempfile::tempdir().unwrap();
        let p = t.path().join("daemon.log");
        fs::write(&p, vec![b'x'; MAX as usize + 1]).unwrap();
        write(&p, "a\nb");
        let text = fs::read_to_string(&p).unwrap();
        assert!(text.ends_with(" a | b\n") && text.lines().count() == 1);
        assert!(t.path().join("daemon.log.old").is_file());
    }
}

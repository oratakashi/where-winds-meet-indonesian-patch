use std::fs;
use wwm_guard_core::store::{copy_atomic, temp_path};

#[test]
#[cfg(unix)]
fn replacement_is_accessible_to_the_game_even_if_source_is_private() {
    use std::os::unix::fs::PermissionsExt;
    let dir = tempfile::tempdir().unwrap();
    let source = dir.path().join("source");
    let dest = dir.path().join("dest");
    fs::write(&source, b"new patch").unwrap();
    fs::set_permissions(&source, fs::Permissions::from_mode(0o600)).unwrap();
    fs::write(&dest, b"old patch").unwrap();

    copy_atomic(&source, &dest).unwrap();
    assert_eq!(fs::read(&dest).unwrap(), b"new patch");
    assert_eq!(fs::metadata(&dest).unwrap().permissions().mode() & 0o777, 0o666);
    assert_eq!(fs::metadata(&source).unwrap().permissions().mode() & 0o777, 0o600);
    assert!(!temp_path(&dest).exists());
}

#[test]
fn failed_replacement_cleans_up_the_temporary_file() {
    let dir = tempfile::tempdir().unwrap();
    let source = dir.path().join("source");
    let dest = dir.path().join("directory");
    fs::write(&source, b"patch").unwrap();
    fs::create_dir(&dest).unwrap();

    assert!(copy_atomic(&source, &dest).is_err());
    assert!(dest.is_dir());
    assert!(!temp_path(&dest).exists());
}

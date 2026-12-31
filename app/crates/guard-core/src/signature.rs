//! Minisign signatures of the release assets (cargo-packager's format): every file Patch Guard
//! downloads and trusts is signed by CI with one of [`KEYS`].
use base64::Engine as _;
use base64::engine::general_purpose::STANDARD;

/// The minisign public keys a release may be signed with (cargo-packager format: base64 of the
/// `.pub` text). The first is the one CI signs with today; the backup's private key is kept
/// offline, so a leaked or lost active key can be replaced without reinstalling every copy:
/// sign the next release with the backup and ship a build whose list no longer has the old
/// key (that is the revocation). See `Obsidian-Vault/knowladge/Patch-Guard.md`.
const KEYS: [&str; 2] = [
    include_str!("../../../signing/patch-guard.pub"),
    include_str!("../../../signing/patch-guard-backup.pub"),
];

/// What a valid signature vouches for besides the bytes: its trusted comment, which minisign's
/// global signature covers. cargo-packager writes `timestamp:<unix secs>\tfile:<file name>`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Signed {
    /// When CI signed it (unix seconds): only ever goes up from one release to the next.
    pub at: u64,
}

/// Check a cargo-packager / minisign signature (`.sig` content) of `data` against the
/// built-in keys, and that it was made for a file called `file` (so one signed release asset
/// cannot be passed off as another). Debug builds accept `WWM_PATCH_GUARD_PUBKEY` instead
/// (local testing).
pub fn verify(data: &[u8], sig: &str, file: &str) -> Result<Signed, String> {
    #[cfg(debug_assertions)]
    if let Ok(k) = std::env::var("WWM_PATCH_GUARD_PUBKEY") {
        if !k.trim().is_empty() {
            return verify_with(&[k.trim()], data, sig, file);
        }
    }
    verify_with(&KEYS, data, sig, file)
}

fn verify_with(keys: &[&str], data: &[u8], sig_b64: &str, file: &str) -> Result<Signed, String> {
    let text = |b64: &str| -> Result<String, String> {
        let raw = STANDARD.decode(b64.trim()).map_err(|_| t!("update.not_base64").to_string())?;
        String::from_utf8(raw).map_err(|_| t!("update.not_text").to_string())
    };
    let sig = minisign_verify::Signature::decode(&text(sig_b64)?)
        .map_err(|e| tf!("update.signature_is_damaged", e = e))?;
    let mut ok = false;
    for key in keys {
        let pk = minisign_verify::PublicKey::decode(&text(key)?)
            .map_err(|e| tf!("update.public_key_is_damaged", e = e))?;
        if pk.verify(data, &sig, false).is_ok() {
            ok = true;
            break;
        }
    }
    if !ok {
        return Err(t!("update.signature_does_not_match").to_string());
    }
    let tc = sig.trusted_comment();
    let field = |key: &str| tc.split('\t').find_map(|kv| kv.strip_prefix(key)?.strip_prefix(':'));
    match field("file") {
        Some(f) if f == file => {}
        other => {
            let signed = other.unwrap_or("?");
            return Err(tf!("update.signature_for_another_file", file = signed));
        }
    }
    let at = field("timestamp").and_then(|t| t.parse::<u64>().ok());
    at.map(|at| Signed { at }).ok_or_else(|| t!("update.signature_without_timestamp").to_string())
}

/// Throwaway keys, for this crate's tests and (feature `test-util`) those of its users.
#[cfg(any(test, feature = "test-util"))]
pub mod test_util {
    use super::*;
    use std::io::Cursor;

    /// A throwaway key pair: (public key, sign fn) in cargo-packager's base64 format. The
    /// sign fn writes cargo-packager's trusted comment for `file`, at timestamp 1000.
    pub fn test_key() -> (String, impl Fn(&[u8], &str) -> String) {
        let (pk, sign) = test_key_raw();
        (pk, move |data: &[u8], file: &str| sign(data, &format!("timestamp:1000\tfile:{file}")))
    }

    /// Like [`test_key`], with the trusted comment given verbatim.
    pub fn test_key_raw() -> (String, impl Fn(&[u8], &str) -> String) {
        let kp = minisign::KeyPair::generate_unencrypted_keypair().unwrap();
        let pk = STANDARD.encode(kp.pk.to_box().unwrap().to_string());
        let sk = kp.sk;
        let sign = move |data: &[u8], comment: &str| {
            let b = minisign::sign(None, &sk, Cursor::new(data), Some(comment), None).unwrap();
            STANDARD.encode(b.to_string())
        };
        (pk, sign)
    }

    /// [`verify`] against `keys` instead of the built-in ones.
    pub fn verify_with(
        keys: &[&str],
        data: &[u8],
        sig: &str,
        file: &str,
    ) -> Result<Signed, String> {
        super::verify_with(keys, data, sig, file)
    }
}

#[cfg(test)]
mod tests {
    use super::test_util::{test_key, test_key_raw};
    use super::*;

    #[test]
    fn built_in_keys_decode_and_differ() {
        let texts: Vec<String> = KEYS
            .iter()
            .map(|k| {
                let text = String::from_utf8(STANDARD.decode(k.trim()).unwrap()).unwrap();
                minisign_verify::PublicKey::decode(&text).unwrap();
                text
            })
            .collect();
        assert_ne!(texts[0], texts[1], "the backup key must be another key");
    }

    #[test]
    fn signature_checks() {
        let (pk, sign) = test_key();
        let sig = sign(b"hello", "a.json");
        assert_eq!(verify_with(&[&pk], b"hello", &sig, "a.json"), Ok(Signed { at: 1000 }));
        assert!(verify_with(&[&pk], b"hellO", &sig, "a.json").is_err());
        let (other, _) = test_key();
        assert!(verify_with(&[&other], b"hello", &sig, "a.json").is_err());
        // Any key of the list will do: the backup key keeps working after a rotation.
        assert!(verify_with(&[&other, &pk], b"hello", &sig, "a.json").is_ok());
        assert!(verify_with(&[&pk], b"hello", "not base64!", "a.json").is_err());
        assert!(verify_with(&[&pk], b"hello", "", "a.json").is_err());
    }

    #[test]
    fn a_signature_is_bound_to_its_file_name_and_has_a_time() {
        let (pk, sign) = test_key();
        // manifest.json's signature cannot vouch for an installer with the same bytes.
        let sig = sign(b"x", "manifest.json");
        let e = verify_with(&[&pk], b"x", &sig, "setup.exe").unwrap_err();
        assert!(e.contains("manifest.json"), "{e}");
        let (pk, raw) = test_key_raw();
        assert!(verify_with(&[&pk], b"x", &raw(b"x", "t"), "x").is_err(), "no file, no time");
        assert!(verify_with(&[&pk], b"x", &raw(b"x", "file:x"), "x").is_err(), "no time");
        assert!(verify_with(&[&pk], b"x", &raw(b"x", "timestamp:9\tfile:x\tother:1"), "x").is_ok());
    }

    #[test]
    fn the_built_in_keys_refuse_a_stranger() {
        let (_, sign) = test_key();
        assert!(verify(b"x", &sign(b"x", "manifest.json"), "manifest.json").is_err());
    }
}

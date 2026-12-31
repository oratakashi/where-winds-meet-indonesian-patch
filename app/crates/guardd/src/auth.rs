//! Who is on the other end of the loopback connection. Any app on the device can connect to the
//! daemon's port (or squat on it), so both sides sign a transcript of the connection with an
//! ECDSA P-256 key whose public half the other side got over ADB.
//!
//! Formats are the ones Java speaks: public keys as X.509 SubjectPublicKeyInfo, signatures as
//! ASN.1 DER (`SHA256withECDSA`), both base64 on the wire.
use base64::Engine as _;
use base64::engine::general_purpose::STANDARD;
use ring::rand::{SecureRandom, SystemRandom};
use ring::signature::{
    ECDSA_P256_SHA256_ASN1, ECDSA_P256_SHA256_ASN1_SIGNING, EcdsaKeyPair, KeyPair,
    UnparsedPublicKey,
};
use sha2::{Digest, Sha256};

pub const NONCE_LEN: usize = 32;
pub type Nonce = [u8; NONCE_LEN];

/// DER in front of every uncompressed P-256 point in a SubjectPublicKeyInfo.
const SPKI_PREFIX: [u8; 26] = [
    0x30, 0x59, 0x30, 0x13, 0x06, 0x07, 0x2a, 0x86, 0x48, 0xce, 0x3d, 0x02, 0x01, 0x06, 0x08, 0x2a,
    0x86, 0x48, 0xce, 0x3d, 0x03, 0x01, 0x07, 0x03, 0x42, 0x00,
];
const POINT_LEN: usize = 65;

/// Whose signature it is, so one side's cannot be sent back as the other's.
#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Role {
    App,
    Daemon,
}

#[derive(Clone, PartialEq, Eq, Debug)]
pub struct PublicKey {
    spki: Vec<u8>,
}

impl PublicKey {
    pub fn from_base64(text: &str) -> Result<PublicKey, String> {
        let spki =
            STANDARD.decode(text.trim()).map_err(|_| "public key: not base64".to_string())?;
        let point = spki.strip_prefix(&SPKI_PREFIX[..]);
        if !point.is_some_and(|p| p.len() == POINT_LEN && p[0] == 4) {
            return Err("public key: not an uncompressed P-256 key".into());
        }
        Ok(PublicKey { spki })
    }

    pub fn to_base64(&self) -> String {
        STANDARD.encode(&self.spki)
    }

    pub fn verify(&self, message: &[u8], signature: &[u8]) -> bool {
        UnparsedPublicKey::new(&ECDSA_P256_SHA256_ASN1, &self.spki[SPKI_PREFIX.len()..])
            .verify(message, signature)
            .is_ok()
    }
}

pub struct PrivateKey {
    pair: EcdsaKeyPair,
    pkcs8: Vec<u8>,
    public: PublicKey,
}

impl PrivateKey {
    pub fn generate() -> Result<PrivateKey, String> {
        let doc =
            EcdsaKeyPair::generate_pkcs8(&ECDSA_P256_SHA256_ASN1_SIGNING, &SystemRandom::new())
                .map_err(|_| "cannot generate a key".to_string())?;
        PrivateKey::from_pkcs8(doc.as_ref())
    }

    pub fn from_pkcs8(pkcs8: &[u8]) -> Result<PrivateKey, String> {
        let pair =
            EcdsaKeyPair::from_pkcs8(&ECDSA_P256_SHA256_ASN1_SIGNING, pkcs8, &SystemRandom::new())
                .map_err(|e| format!("private key: {e}"))?;
        let mut spki = SPKI_PREFIX.to_vec();
        spki.extend_from_slice(pair.public_key().as_ref());
        Ok(PrivateKey { pair, pkcs8: pkcs8.to_vec(), public: PublicKey { spki } })
    }

    /// Only for handing the key to the next version of the daemon (`bootstrap::reexec`).
    pub fn pkcs8(&self) -> &[u8] {
        &self.pkcs8
    }

    pub fn public(&self) -> &PublicKey {
        &self.public
    }

    pub fn sign(&self, message: &[u8]) -> Result<Vec<u8>, String> {
        let sig =
            self.pair.sign(&SystemRandom::new(), message).map_err(|_| "cannot sign".to_string())?;
        Ok(sig.as_ref().to_vec())
    }
}

pub fn nonce() -> Result<Nonce, String> {
    let mut n = [0; NONCE_LEN];
    SystemRandom::new().fill(&mut n).map_err(|_| "no randomness".to_string())?;
    Ok(n)
}

/// Everything a connection is bound to. `port` is the daemon's port: the app puts in the one it
/// dialled, so a handshake relayed from another port does not verify.
pub struct Transcript<'a> {
    pub port: u16,
    pub nonce_app: &'a Nonce,
    pub nonce_daemon: &'a Nonce,
    pub app: &'a PublicKey,
    pub daemon: &'a PublicKey,
}

impl Transcript<'_> {
    /// `"wwm-guard-ipc-v1" 0 role 0 | port (u16 BE) | nonce_app | nonce_daemon
    /// | sha256(app key) | sha256(daemon key)`
    pub fn bytes(&self, role: Role) -> Vec<u8> {
        let mut t = b"wwm-guard-ipc-v1\0".to_vec();
        t.extend_from_slice(match role {
            Role::App => b"app\0".as_slice(),
            Role::Daemon => b"daemon\0",
        });
        t.extend_from_slice(&self.port.to_be_bytes());
        t.extend_from_slice(self.nonce_app);
        t.extend_from_slice(self.nonce_daemon);
        t.extend_from_slice(&Sha256::digest(&self.app.spki));
        t.extend_from_slice(&Sha256::digest(&self.daemon.spki));
        t
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_key_survives_its_text_and_pkcs8_forms() {
        let k = PrivateKey::generate().unwrap();
        let public = PublicKey::from_base64(&k.public().to_base64()).unwrap();
        assert_eq!(&public, k.public());
        let again = PrivateKey::from_pkcs8(k.pkcs8()).unwrap();
        assert!(public.verify(b"x", &again.sign(b"x").unwrap()));
        assert!(!public.verify(b"y", &again.sign(b"x").unwrap()));
        assert!(!public.verify(b"x", b"junk") && !public.verify(b"x", b""));
    }

    #[test]
    fn other_kinds_of_keys_are_refused() {
        let good = STANDARD.decode(PrivateKey::generate().unwrap().public().to_base64()).unwrap();
        let bad = |b: &[u8]| PublicKey::from_base64(&STANDARD.encode(b)).is_err();
        assert!(PublicKey::from_base64("not base64!").is_err());
        assert!(bad(b"") && bad(&good[..90]) && bad(&good[26..]));
        assert!(bad(&[&good[..], &[0]].concat()));
        let mut curve = good.clone();
        curve[20] ^= 1; // another curve
        assert!(bad(&curve));
    }

    #[test]
    fn every_part_of_the_transcript_counts() {
        let (a, d) = (PrivateKey::generate().unwrap(), PrivateKey::generate().unwrap());
        let (n1, n2) = ([1; NONCE_LEN], [2; NONCE_LEN]);
        let t = |port, na, nd, app, daemon, role| {
            Transcript { port, nonce_app: na, nonce_daemon: nd, app, daemon }.bytes(role)
        };
        let base = t(1000, &n1, &n2, a.public(), d.public(), Role::App);
        for other in [
            t(1000, &n1, &n2, a.public(), d.public(), Role::Daemon),
            t(1001, &n1, &n2, a.public(), d.public(), Role::App),
            t(1000, &n2, &n2, a.public(), d.public(), Role::App),
            t(1000, &n1, &n1, a.public(), d.public(), Role::App),
            t(1000, &n1, &n2, d.public(), d.public(), Role::App),
            t(1000, &n1, &n2, a.public(), a.public(), Role::App),
        ] {
            assert_ne!(base, other);
        }
    }

    /// The same file is read by the Android app's tests.
    #[test]
    fn the_transcript_is_the_one_the_app_signs() {
        let all: serde_json::Value =
            serde_json::from_str(include_str!("../testdata/contract.json")).unwrap();
        let text = |k: &str| all["handshake"][k].as_str().unwrap().to_string();
        let nonce = |k: &str| -> Nonce { STANDARD.decode(text(k)).unwrap().try_into().unwrap() };
        let (app, daemon) = (
            PublicKey::from_base64(&text("app_pub")).unwrap(),
            PublicKey::from_base64(&text("daemon_pub")).unwrap(),
        );
        let (nonce_app, nonce_daemon) = (nonce("nonce_app"), nonce("nonce_daemon"));
        let port = all["handshake"]["port"].as_u64().unwrap() as u16;
        let t = Transcript {
            port,
            nonce_app: &nonce_app,
            nonce_daemon: &nonce_daemon,
            app: &app,
            daemon: &daemon,
        };
        for (role, who, key) in [(Role::App, "app", &app), (Role::Daemon, "daemon", &daemon)] {
            let bytes = t.bytes(role);
            let hex: String = bytes.iter().map(|b| format!("{b:02x}")).collect();
            assert_eq!(hex, text(&format!("transcript_{who}")));
            assert!(key.verify(&bytes, &STANDARD.decode(text(&format!("sig_{who}"))).unwrap()));
        }
    }
}

//! The app's side of the connection, in Rust: for the tests and for driving a daemon by hand
//! (`examples/ctl.rs`). The Kotlin client does the same.
use crate::auth::{PrivateKey, PublicKey, Role, Transcript, nonce};
use crate::proto::{Challenge, Hello, MAX_FRAME, PROTO, Proof, read_frame, write_json};
use crate::server::{next, parse_nonce};
use base64::Engine as _;
use base64::engine::general_purpose::STANDARD;
use serde_json::Value;
use std::io;
use std::net::{SocketAddr, TcpStream};
use std::time::Duration;

/// How long to wait for the daemon. Tests share a busy machine.
const PATIENCE: Duration = Duration::from_secs(if cfg!(test) { 30 } else { 3 });

pub struct Client {
    pub stream: TcpStream,
}

impl Client {
    /// `port`: the daemon's own port. It differs from the one in `addr` only behind
    /// `adb forward`.
    pub fn connect(
        addr: SocketAddr,
        port: u16,
        key: &PrivateKey,
        daemon: &PublicKey,
    ) -> io::Result<Client> {
        let bad = |m: &str| io::Error::new(io::ErrorKind::PermissionDenied, m.to_string());
        let mut stream = TcpStream::connect_timeout(&addr, PATIENCE)?;
        stream.set_read_timeout(Some(PATIENCE))?;
        let nonce_app = nonce().map_err(io::Error::other)?;
        write_json(&mut stream, &Hello { v: PROTO, nonce: STANDARD.encode(nonce_app) })?;
        let c: Challenge = next(&mut stream)?;
        let nonce_daemon = parse_nonce(&c.nonce).ok_or_else(|| bad("nonce"))?;
        let t = Transcript {
            port,
            nonce_app: &nonce_app,
            nonce_daemon: &nonce_daemon,
            app: key.public(),
            daemon,
        };
        let sig = STANDARD.decode(&c.sig).map_err(|_| bad("signature"))?;
        if !daemon.verify(&t.bytes(Role::Daemon), &sig) {
            return Err(bad("this is not the daemon"));
        }
        let sig = key.sign(&t.bytes(Role::App)).map_err(io::Error::other)?;
        write_json(&mut stream, &Proof { sig: STANDARD.encode(sig) })?;
        stream.set_read_timeout(None)?;
        Ok(Client { stream })
    }

    pub fn send(&mut self, request: &Value) -> io::Result<()> {
        write_json(&mut self.stream, request)
    }

    /// The next message: an answer or a pushed snapshot.
    pub fn receive(&mut self) -> io::Result<Value> {
        let body = read_frame(&mut self.stream, MAX_FRAME)?.ok_or(io::ErrorKind::UnexpectedEof)?;
        serde_json::from_slice(&body).map_err(io::Error::other)
    }
}

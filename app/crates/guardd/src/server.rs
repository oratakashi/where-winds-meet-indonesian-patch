//! The loopback server. A connection has to prove it is the app before anything it says is read
//! as a request; snapshots and answers share one writer thread per connection.
use crate::auth::{NONCE_LEN, Nonce, PrivateKey, PublicKey, Role, Transcript, nonce};
use crate::proto::{
    Challenge, Cmd, Hello, MAX_FRAME, MAX_HANDSHAKE_FRAME, PROTO, PROTO_MIN, Proof, Refusal,
    Request, Snapshot, answer, read_frame, write_frame, write_json,
};
use crate::runner::Msg;
use crate::system::AppGame;
use base64::Engine as _;
use base64::engine::general_purpose::STANDARD;
use serde_json::{Value, json};
use std::collections::VecDeque;
use std::io::{self, Read};
use std::net::{Shutdown, TcpListener, TcpStream};
use std::sync::atomic::{AtomicU64, AtomicUsize, Ordering};
use std::sync::mpsc::{Sender, SyncSender, TrySendError, sync_channel};
use std::sync::{Arc, Mutex, MutexGuard};
use std::time::{Duration, Instant};

/// The whole handshake has to be over in this time.
const HANDSHAKE: Duration = Duration::from_secs(3);
const WRITE: Duration = Duration::from_secs(5);
/// Connections that have not proven anything yet, counted apart from the app's own. When there
/// are more, the oldest one goes: the app needs milliseconds to prove itself, so sockets that
/// just sit there cannot keep it out.
const MAX_PENDING: usize = 32;
/// Threads in a handshake, with the dropped ones that have not ended yet.
const MAX_HANDSHAKES: usize = MAX_PENDING * 2;
const MAX_CLIENTS: usize = 4;
/// Messages waiting for a slow client before it is dropped (it reconnects).
const QUEUE: usize = 64;

struct Sub {
    conn: u64,
    out: SyncSender<Vec<u8>>,
    stream: TcpStream,
}

struct Inner {
    snapshot: Snapshot,
    /// The snapshot as last pushed, without `last_check`.
    pushed: String,
    subs: Vec<Sub>,
}

/// The state every thread sees. The lock is never held during I/O.
pub struct Shared(Mutex<Inner>);

impl Shared {
    pub fn new(snapshot: Snapshot) -> Shared {
        let pushed = comparable(&snapshot);
        Shared(Mutex::new(Inner { snapshot, pushed, subs: Vec::new() }))
    }

    fn lock(&self) -> MutexGuard<'_, Inner> {
        self.0.lock().unwrap_or_else(|e| e.into_inner())
    }

    pub fn snapshot(&self) -> Value {
        json!(self.lock().snapshot)
    }

    /// Change the snapshot and push it if that made a difference to the user.
    pub fn update(&self, f: impl FnOnce(&mut Snapshot)) {
        let mut s = self.lock();
        f(&mut s.snapshot);
        let now = comparable(&s.snapshot);
        if now == s.pushed {
            return;
        }
        s.pushed = now;
        let body = json!({"snapshot": s.snapshot}).to_string().into_bytes();
        s.subs.retain(|sub| post(&sub.out, &sub.stream, body.clone()));
    }

    /// Subscribe and answer in one step, so no change falls in between.
    fn subscribe(&self, id: u64, sub: Sub) {
        let mut s = self.lock();
        s.subs.retain(|x| x.conn != sub.conn);
        if post(&sub.out, &sub.stream, answer(id, &Ok(json!(s.snapshot)))) {
            s.subs.push(sub);
        }
    }

    fn unsubscribe(&self, conn: u64) {
        self.lock().subs.retain(|x| x.conn != conn);
    }
}

/// Queue a message without waiting. A client too slow to take it is disconnected: missing an
/// answer or a snapshot would leave it waiting, or with an old state, for good.
fn post(out: &SyncSender<Vec<u8>>, stream: &TcpStream, body: Vec<u8>) -> bool {
    match out.try_send(body) {
        Ok(()) => true,
        Err(TrySendError::Disconnected(_)) => false,
        Err(TrySendError::Full(_)) => {
            let _ = stream.shutdown(Shutdown::Both);
            false
        }
    }
}

fn comparable(s: &Snapshot) -> String {
    json!(Snapshot { last_check: 0, ..s.clone() }).to_string()
}

pub struct Server {
    pub key: PrivateKey,
    pub app: PublicKey,
    pub port: u16,
    pub shared: Arc<Shared>,
    pub tx: Sender<Msg>,
    /// Set where the app has to say whether the game is open.
    pub game: Option<Arc<AppGame>>,
    /// Oldest first.
    pending: Mutex<VecDeque<(u64, TcpStream)>>,
    handshakes: AtomicUsize,
    /// The most handshakes there ever were at a time.
    #[cfg(test)]
    most: AtomicUsize,
    clients: AtomicUsize,
    next_conn: AtomicU64,
}

/// A place in one of the counters, given back on drop.
struct Slot<'a>(&'a AtomicUsize);

impl<'a> Slot<'a> {
    fn take(n: &'a AtomicUsize, max: usize) -> Option<Slot<'a>> {
        n.try_update(Ordering::SeqCst, Ordering::SeqCst, |v| (v < max).then_some(v + 1)).ok()?;
        Some(Slot(n))
    }
}

impl Drop for Slot<'_> {
    fn drop(&mut self) {
        self.0.fetch_sub(1, Ordering::SeqCst);
    }
}

impl Server {
    pub fn new(
        key: PrivateKey,
        app: PublicKey,
        port: u16,
        shared: Arc<Shared>,
        tx: Sender<Msg>,
    ) -> Server {
        Server {
            key,
            app,
            port,
            shared,
            tx,
            game: None,
            pending: Mutex::new(VecDeque::new()),
            handshakes: AtomicUsize::new(0),
            #[cfg(test)]
            most: AtomicUsize::new(0),
            clients: AtomicUsize::new(0),
            next_conn: AtomicU64::new(1),
        }
    }

    pub fn serve(self: Arc<Self>, listener: TcpListener) {
        loop {
            let Ok((stream, _)) = listener.accept() else {
                // Out of file descriptors, for example: do not spin.
                std::thread::sleep(Duration::from_millis(200));
                continue;
            };
            let Ok(handle) = stream.try_clone() else { continue };
            let conn = self.next_conn.fetch_add(1, Ordering::SeqCst);
            {
                let mut p = self.pending();
                p.push_back((conn, handle));
                if p.len() > MAX_PENDING
                    && let Some((_, oldest)) = p.pop_front()
                {
                    // Its thread wakes up from reading and ends.
                    let _ = oldest.shutdown(Shutdown::Both);
                }
            }
            // A dropped connection's thread ends at once (on Unix), so this hardly ever waits.
            while self.handshakes.load(Ordering::SeqCst) >= MAX_HANDSHAKES {
                std::thread::sleep(Duration::from_millis(1));
            }
            let _before = self.handshakes.fetch_add(1, Ordering::SeqCst);
            #[cfg(test)]
            self.most.fetch_max(_before + 1, Ordering::SeqCst);
            let me = self.clone();
            let started = std::thread::Builder::new().name("ipc".into()).spawn(move || {
                // Errors only mean this connection is over.
                let _ = me.connection(conn, stream);
            });
            if started.is_err() {
                self.handshakes.fetch_sub(1, Ordering::SeqCst);
                self.pending().retain(|(c, _)| *c != conn);
            }
        }
    }

    fn pending(&self) -> MutexGuard<'_, VecDeque<(u64, TcpStream)>> {
        self.pending.lock().unwrap_or_else(|e| e.into_inner())
    }

    fn connection(&self, conn: u64, stream: TcpStream) -> io::Result<()> {
        let handshake = Slot(&self.handshakes);
        let _ = stream.set_nodelay(true);
        let proven = stream.set_write_timeout(Some(WRITE)).and_then(|()| self.handshake(&stream));
        self.pending().retain(|(c, _)| *c != conn);
        drop(handshake);
        proven?;
        let Some(_slot) = Slot::take(&self.clients, MAX_CLIENTS) else { return Ok(()) };
        stream.set_read_timeout(None)?;
        let (out, queue) = sync_channel::<Vec<u8>>(QUEUE);
        let mut w = stream.try_clone()?;
        std::thread::Builder::new().name("ipc-out".into()).spawn(move || {
            for body in queue {
                if write_frame(&mut w, &body).is_err() {
                    let _ = w.shutdown(Shutdown::Both);
                    return;
                }
            }
        })?;
        let res = self.requests(&stream, conn, &out);
        self.shared.unsubscribe(conn);
        res
    }

    fn requests(&self, stream: &TcpStream, conn: u64, out: &SyncSender<Vec<u8>>) -> io::Result<()> {
        let mut r = stream;
        while let Some(body) = read_frame(&mut r, MAX_FRAME)? {
            let req: Request = match serde_json::from_slice(&body) {
                Ok(r) => r,
                Err(_) => {
                    // Answer under its id if it has one: a newer app may know more commands.
                    let v: Value = serde_json::from_slice(&body).unwrap_or_default();
                    let id = v.get("id").and_then(Value::as_u64).unwrap_or(0);
                    let e = Refusal::new("bad_request", "unknown or malformed request");
                    send(out, answer(id, &Err(e)))?;
                    continue;
                }
            };
            let id = req.id;
            match req.cmd {
                Cmd::Snapshot => send(out, answer(id, &Ok(self.shared.snapshot())))?,
                Cmd::ReadLog => send(out, answer(id, &Ok(json!(crate::log::tail(64 << 10)))))?,
                Cmd::Subscribe => self
                    .shared
                    .subscribe(id, Sub { conn, out: out.clone(), stream: stream.try_clone()? }),
                // Not by the guard loop: it may be waiting for exactly this.
                Cmd::SetGame { state } => {
                    let told = self.game.as_ref().map(|g| g.set(state));
                    let e =
                        || Refusal::new("not_supported", "this daemon looks for the game itself");
                    send(out, answer(id, &told.map(|()| Value::Null).ok_or_else(e)))?
                }
                cmd => {
                    let (out, stream) = (out.clone(), stream.try_clone()?);
                    let reply = Box::new(move |r| {
                        post(&out, &stream, answer(id, &r));
                    });
                    self.tx.send(Msg::Cmd(cmd, reply)).map_err(|_| io::ErrorKind::BrokenPipe)?;
                }
            }
        }
        Ok(())
    }

    /// The daemon proves itself first; the app then sends its own proof.
    fn handshake(&self, stream: &TcpStream) -> io::Result<()> {
        let bad = |m: &str| io::Error::new(io::ErrorKind::PermissionDenied, m.to_string());
        let mut r = Deadline { stream, until: Instant::now() + HANDSHAKE };
        let mut w = stream;
        let hello: Hello = next(&mut r)?;
        let v = hello.v.min(PROTO);
        if v < PROTO_MIN {
            return Err(bad("protocol too old"));
        }
        let nonce_app = parse_nonce(&hello.nonce).ok_or_else(|| bad("nonce"))?;
        let nonce_daemon = nonce().map_err(io::Error::other)?;
        let t = Transcript {
            port: self.port,
            nonce_app: &nonce_app,
            nonce_daemon: &nonce_daemon,
            app: &self.app,
            daemon: self.key.public(),
        };
        let sig = self.key.sign(&t.bytes(Role::Daemon)).map_err(io::Error::other)?;
        write_json(
            &mut w,
            &Challenge { v, nonce: STANDARD.encode(nonce_daemon), sig: STANDARD.encode(sig) },
        )?;
        let proof: Proof = next(&mut r)?;
        let sig = STANDARD.decode(proof.sig).map_err(|_| bad("signature"))?;
        if !self.app.verify(&t.bytes(Role::App), &sig) {
            return Err(bad("signature"));
        }
        Ok(())
    }
}

/// Wait for room: the client itself asked for this.
fn send(out: &SyncSender<Vec<u8>>, body: Vec<u8>) -> io::Result<()> {
    out.send(body).map_err(|_| io::ErrorKind::BrokenPipe.into())
}

pub(crate) fn parse_nonce(text: &str) -> Option<Nonce> {
    STANDARD.decode(text).ok().filter(|n| n.len() == NONCE_LEN)?.try_into().ok()
}

pub(crate) fn next<T: serde::de::DeserializeOwned>(r: &mut impl Read) -> io::Result<T> {
    let body = read_frame(r, MAX_HANDSHAKE_FRAME)?.ok_or(io::ErrorKind::UnexpectedEof)?;
    serde_json::from_slice(&body).map_err(io::Error::other)
}

/// Reads until a fixed moment, however slowly the bytes drip in.
struct Deadline<'a> {
    stream: &'a TcpStream,
    until: Instant,
}

impl Read for Deadline<'_> {
    fn read(&mut self, buf: &mut [u8]) -> io::Result<usize> {
        let left = self.until.saturating_duration_since(Instant::now());
        if left.is_zero() {
            return Err(io::ErrorKind::TimedOut.into());
        }
        self.stream.set_read_timeout(Some(left))?;
        let mut s = self.stream;
        s.read(buf)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::client::Client;
    use crate::game::GameState;
    use crate::test_rig::{MAIN, Rig};
    use std::net::SocketAddr;
    use std::sync::mpsc::channel;

    struct Net {
        rig: Rig,
        addr: SocketAddr,
        app: PrivateKey,
        daemon: PublicKey,
        server: Arc<Server>,
    }

    /// A served daemon whose guard loop runs on its own thread.
    fn net() -> Net {
        let rig = Rig::new();
        rig.patched();
        rig.age();
        let (app, key) = (PrivateKey::generate().unwrap(), PrivateKey::generate().unwrap());
        let daemon = key.public().clone();
        let l = TcpListener::bind(("127.0.0.1", 0)).unwrap();
        let addr = l.local_addr().unwrap();
        let (tx, rx) = channel();
        let server =
            Arc::new(Server::new(key, app.public().clone(), addr.port(), rig.shared.clone(), tx));
        let s = server.clone();
        std::thread::spawn(move || s.serve(l));
        // The runner is not `Send` (it reports progress through a plain closure): build it there.
        let (set, cfg) = (
            crate::runner::Settings {
                store: rig.store(),
                storage: rig.tmp.path().join("storage"),
                standalone: true,
            },
            rig.store().load_config(),
        );
        let (release, device, shared) =
            (rig.release.clone(), rig.device.clone(), rig.shared.clone());
        std::thread::spawn(move || {
            crate::runner::Runner::new(set, cfg, release, device, shared).run(&rx)
        });
        Net { rig, addr, app, daemon, server }
    }

    impl Net {
        fn connect(&self) -> Client {
            let c = Client::connect(self.addr, self.addr.port(), &self.app, &self.daemon).unwrap();
            c.stream.set_read_timeout(Some(Duration::from_secs(10))).unwrap();
            c
        }
    }

    /// Whether the daemon carries out a request on this connection.
    fn works(c: &mut Client) -> bool {
        let _ = c.stream.set_read_timeout(Some(Duration::from_secs(5)));
        c.send(&json!({"id": 1, "cmd": "snapshot"})).and_then(|()| c.receive()).is_ok()
    }

    #[test]
    fn the_app_gets_answers_under_its_ids() {
        let n = net();
        let mut c = n.connect();
        c.send(&json!({"id": 5, "cmd": "verify"})).unwrap();
        let a = c.receive().unwrap();
        assert_eq!(
            (a["id"].as_u64(), a["ok"]["files"][0]["status"].as_str()),
            (Some(5), Some("patched"))
        );
        c.send(&json!({"id": 6, "cmd": "from_the_future"})).unwrap();
        let a = c.receive().unwrap();
        assert_eq!((a["id"].as_u64(), a["error"]["code"].as_str()), (Some(6), Some("bad_request")));
        assert!(works(&mut c), "the connection survives that");
    }

    #[test]
    fn only_a_daemon_that_cannot_look_itself_is_told_about_the_game() {
        let n = net();
        let mut c = n.connect();
        c.send(&json!({"id": 1, "cmd": "set_game", "state": "closed"})).unwrap();
        assert_eq!(c.receive().unwrap()["error"]["code"], "not_supported");
    }

    #[test]
    fn a_subscriber_sees_every_change() {
        let n = net();
        let (mut watch, mut ctl) = (n.connect(), n.connect());
        watch.send(&json!({"id": 1, "cmd": "subscribe"})).unwrap();
        assert!(watch.receive().unwrap()["ok"].is_object());
        n.rig.game(GameState::Running);
        n.rig.write(0, MAIN, "orig");
        ctl.send(&json!({"id": 1, "cmd": "verify"})).unwrap();
        // The daemon's first pass may push something of its own in between; no push at all ends
        // in a read timeout.
        let mut sees = |state: &str| {
            (0..20).any(|_| watch.receive().unwrap()["snapshot"]["incidents"][0]["state"] == state)
        };
        assert!(sees("waiting_for_game"));
        ctl.receive().unwrap();
        ctl.send(&json!({"id": 2, "cmd": "close_game_and_install"})).unwrap();
        assert!(sees("installed"));
        assert_eq!(n.rig.read(MAIN), "patched");
    }

    #[test]
    fn a_stranger_is_turned_away() {
        let n = net();
        let other = PrivateKey::generate().unwrap();
        // Its own key: the daemon hangs up without answering.
        let mut c = Client::connect(n.addr, n.addr.port(), &other, &n.daemon);
        assert!(!c.as_mut().is_ok_and(works));
        // Requests without a handshake.
        let mut raw = Client { stream: TcpStream::connect(n.addr).unwrap() };
        assert!(!works(&mut raw));
        assert!(works(&mut n.connect()), "the app itself still gets in");
    }

    #[test]
    fn a_fake_daemon_or_a_relayed_port_is_noticed_by_the_app() {
        let n = net();
        let other = PrivateKey::generate().unwrap();
        assert!(Client::connect(n.addr, n.addr.port(), &n.app, other.public()).is_err());
        assert!(Client::connect(n.addr, n.addr.port() ^ 1, &n.app, &n.daemon).is_err());
    }

    /// Hello, then `proof` made from the daemon's challenge. Whether requests work afterwards.
    fn with_proof(n: &Net, proof: impl FnOnce(&Nonce, &Nonce, Vec<u8>) -> Vec<u8>) -> bool {
        let mut c = Client { stream: TcpStream::connect(n.addr).unwrap() };
        let mine = nonce().unwrap();
        write_json(&mut c.stream, &Hello { v: 1, nonce: STANDARD.encode(mine) }).unwrap();
        let ch: Challenge = next(&mut c.stream).unwrap();
        let theirs = parse_nonce(&ch.nonce).unwrap();
        let sig = proof(&mine, &theirs, STANDARD.decode(ch.sig).unwrap());
        write_json(&mut c.stream, &Proof { sig: STANDARD.encode(sig) }).unwrap();
        works(&mut c)
    }

    #[test]
    fn only_a_fresh_proof_in_the_apps_role_counts() {
        let n = net();
        let t = |a: &Nonce, d: &Nonce, port, role| {
            let t = Transcript {
                port,
                nonce_app: a,
                nonce_daemon: d,
                app: n.app.public(),
                daemon: &n.daemon,
            };
            n.app.sign(&t.bytes(role)).unwrap()
        };
        let port = n.addr.port();
        assert!(with_proof(&n, |a, d, _| t(a, d, port, Role::App)));
        assert!(!with_proof(&n, |_, _, sig| sig), "the daemon's own signature sent back");
        assert!(!with_proof(&n, |a, d, _| t(a, d, port, Role::Daemon)));
        assert!(!with_proof(&n, |a, d, _| t(a, d, port ^ 1, Role::App)));
        assert!(!with_proof(&n, |a, _, _| t(a, &[0; NONCE_LEN], port, Role::App)), "an old nonce");
        assert!(!with_proof(&n, |_, _, _| Vec::new()));
    }

    #[test]
    fn broken_hellos_are_dropped() {
        let n = net();
        for hello in [
            json!({"v": 0, "nonce": STANDARD.encode([1; 32])}),
            json!({"v": 1, "nonce": "AAAA"}),
            json!(7),
        ] {
            let mut c = Client { stream: TcpStream::connect(n.addr).unwrap() };
            c.send(&hello).unwrap();
            assert!(c.receive().is_err(), "{hello}");
        }
        // A newer app is answered with the version this daemon speaks.
        let mut c = Client { stream: TcpStream::connect(n.addr).unwrap() };
        c.send(&json!({"v": PROTO + 1, "nonce": STANDARD.encode([1; 32])})).unwrap();
        assert_eq!(c.receive().unwrap()["v"], PROTO);
    }

    #[test]
    fn silent_strangers_do_not_lock_the_app_out() {
        let n = net();
        let idle: Vec<_> =
            (0..MAX_PENDING * 2).map(|_| TcpStream::connect(n.addr).unwrap()).collect();
        let begun = Instant::now();
        // Accepted in order, so all of them are in before the app is.
        assert!(works(&mut n.connect()), "with every place taken");
        assert!(n.server.pending().len() <= MAX_PENDING);
        // They are cut off after the handshake time.
        while !n.server.pending().is_empty() {
            assert!(begun.elapsed() < HANDSHAKE * 3, "pending connections are never dropped");
            std::thread::sleep(Duration::from_millis(50));
        }
        drop(idle);
    }

    #[test]
    fn a_flood_of_connections_is_bounded() {
        let n = net();
        let begun = Instant::now();
        // Kept open, so only the daemon ends them.
        let flood: Vec<_> = std::thread::scope(|s| {
            let threads: Vec<_> = (0..4)
                .map(|_| {
                    s.spawn(|| (0..30).map(|_| TcpStream::connect(n.addr)).collect::<Vec<_>>())
                })
                .collect();
            threads.into_iter().map(|t| t.join().unwrap()).collect()
        });
        assert!(works(&mut n.connect()));
        // The app gets in without waiting for anybody's handshake time to run out: `shutdown`
        // wakes the thread of a dropped connection. (Not on Windows, where only tests run.)
        if cfg!(unix) {
            assert!(begun.elapsed() < HANDSHAKE, "{:?}", begun.elapsed());
        }
        // All of the flood was accepted before the app was.
        let most = n.server.most.load(Ordering::SeqCst);
        assert!((1..=MAX_HANDSHAKES).contains(&most), "{most}");
        drop(flood);
        let begun = Instant::now();
        while n.server.handshakes.load(Ordering::SeqCst) > 0 {
            assert!(begun.elapsed() < HANDSHAKE * 5, "threads are left over");
            std::thread::sleep(Duration::from_millis(20));
        }
    }

    #[test]
    fn a_closed_client_gives_its_place_back() {
        let n = net();
        for _ in 0..MAX_CLIENTS * 3 {
            assert!(works(&mut n.connect()));
            let begun = Instant::now();
            while n.server.clients.load(Ordering::SeqCst) > 0
                && begun.elapsed() < Duration::from_secs(5)
            {
                std::thread::sleep(Duration::from_millis(5));
            }
        }
    }

    #[test]
    fn last_check_alone_is_not_pushed() {
        let rig = Rig::new();
        let l = TcpListener::bind(("127.0.0.1", 0)).unwrap();
        let stream = TcpStream::connect(l.local_addr().unwrap()).unwrap();
        let (out, queue) = sync_channel(QUEUE);
        rig.shared.subscribe(1, Sub { conn: 1, out, stream });
        queue.try_recv().expect("the answer");
        rig.shared.update(|s| s.last_check = 99);
        assert!(queue.try_recv().is_err());
        rig.shared.update(|s| s.paused = true);
        let v: Value = serde_json::from_slice(&queue.try_recv().unwrap()).unwrap();
        assert_eq!(
            (v["snapshot"]["paused"].as_bool(), v["snapshot"]["last_check"].as_u64()),
            (Some(true), Some(99))
        );
        // An answer that does not fit ends the connection instead of getting lost.
        let (full, _queue) = sync_channel(1);
        let mut client = TcpStream::connect(l.local_addr().unwrap()).unwrap();
        l.accept().unwrap(); // the other end of `stream` above, still pending
        let (served, _) = l.accept().unwrap();
        assert!(post(&full, &served, vec![1]) && !post(&full, &served, vec![2]));
        client.set_read_timeout(Some(Duration::from_secs(5))).unwrap();
        assert!(matches!(client.read(&mut [0; 1]), Ok(0)));
        // A client that stops reading is cut off instead of keeping an old state.
        for i in 0..=QUEUE {
            rig.shared.update(|s| s.version = i.to_string());
        }
        assert!(rig.shared.lock().subs.is_empty());
    }
}

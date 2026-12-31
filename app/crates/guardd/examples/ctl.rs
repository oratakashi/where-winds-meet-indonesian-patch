//! Drive a daemon from a PC, for tests on a real device. Not shipped.
//!
//! ```text
//! ctl key <file>                                 make the app key, print its public half
//! ctl <file> <daemon_pub> <local port> <device port> '<request json>' [seconds to listen]
//! ```
//! `adb forward tcp:<local port> tcp:<device port>` first.
use std::time::{Duration, Instant};
use wwm_guardd::auth::{PrivateKey, PublicKey};
use wwm_guardd::client::Client;

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let a: Vec<String> = std::env::args().skip(1).collect();
    if a.len() == 2 && a[0] == "key" {
        let k = PrivateKey::generate()?;
        std::fs::write(&a[1], k.pkcs8())?;
        println!("{}", k.public().to_base64());
        return Ok(());
    }
    let [file, daemon, local, device, request, rest @ ..] = &a[..] else {
        return Err("see examples/ctl.rs".into());
    };
    let key = PrivateKey::from_pkcs8(&std::fs::read(file)?)?;
    let addr = format!("127.0.0.1:{local}").parse()?;
    let mut c = Client::connect(addr, device.parse()?, &key, &PublicKey::from_base64(daemon)?)?;
    c.send(&serde_json::from_str(request)?)?;
    println!("{}", c.receive()?);
    if let Some(s) = rest.first() {
        let until = Instant::now() + Duration::from_secs(s.parse()?);
        while let Some(left) = until.checked_duration_since(Instant::now()).filter(|l| !l.is_zero())
        {
            c.stream.set_read_timeout(Some(left))?;
            match c.receive() {
                Ok(v) => println!("{v}"),
                Err(_) => break,
            }
        }
    }
    Ok(())
}

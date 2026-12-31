// HttpRemote and signature verification accept local overrides only in debug builds.
#![cfg(debug_assertions)]

use base64::{Engine as _, engine::general_purpose::STANDARD};
use std::io::{Cursor, Read, Write};
use std::net::TcpListener;
use std::thread;
use std::time::{Duration, Instant};
use wwm_guard_core::remote::{AppRelease, HttpRemote, Remote};

fn response(status: &str, body: &[u8]) -> Vec<u8> {
    let mut response =
        format!("HTTP/1.1 {status}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n", body.len())
            .into_bytes();
    response.extend_from_slice(body);
    response
}

#[test]
fn android_release_requires_a_valid_named_signature_and_small_assets() {
    let key = minisign::KeyPair::generate_unencrypted_keypair().unwrap();
    let public = STANDARD.encode(key.pk.to_box().unwrap().to_string());
    let sign = |bytes: &[u8], file: &str| {
        let comment = format!("timestamp:1000\tfile:{file}");
        STANDARD.encode(
            minisign::sign(None, &key.sk, Cursor::new(bytes), Some(&comment), None)
                .unwrap()
                .to_string(),
        )
    };
    let json = br#"{"version_code":5,"version":"0.4.0-beta"}"#;
    let valid_sig = sign(json, "patch-guard-android.json");
    let wrong_file_sig = sign(json, "manifest.json");
    let malformed = br#"{"version_code":"five","version":"0.4"}"#;
    let malformed_sig = sign(malformed, "patch-guard-android.json");
    let ok = |body: &[u8]| response("200 OK", body);
    let missing = || response("404 Not Found", b"");
    let cases = vec![
        (
            vec![ok(json), ok(valid_sig.as_bytes())],
            Some(AppRelease { version_code: 5, version: "0.4.0-beta".into() }),
        ),
        (vec![ok(br#"{"version_code":6,"version":"0.4.0-beta"}"#), ok(valid_sig.as_bytes())], None),
        (vec![ok(json), ok(wrong_file_sig.as_bytes())], None),
        (vec![ok(malformed), ok(malformed_sig.as_bytes())], None),
        (vec![missing()], None),
        (vec![ok(&vec![b'x'; 4097])], None),
        (vec![ok(json), missing()], None),
        (vec![ok(json), ok(&vec![b'x'; 4097])], None),
    ];

    // This integration-test binary contains one test, so no other test can read these overrides.
    unsafe { std::env::set_var("WWM_PATCH_GUARD_PUBKEY", &public) };
    for (responses, expected) in cases {
        let listener = TcpListener::bind("127.0.0.1:0").unwrap();
        listener.set_nonblocking(true).unwrap();
        let base = format!("http://{}", listener.local_addr().unwrap());
        let server = thread::spawn(move || {
            let mut requests = Vec::new();
            for response in responses {
                let deadline = Instant::now() + Duration::from_secs(3);
                let mut stream = loop {
                    match listener.accept() {
                        Ok((stream, _)) => break stream,
                        Err(e)
                            if e.kind() == std::io::ErrorKind::WouldBlock
                                && Instant::now() < deadline =>
                        {
                            thread::sleep(Duration::from_millis(5))
                        }
                        Err(e) => panic!("waiting for request: {e}"),
                    }
                };
                // On Windows it takes this over from the listener.
                stream.set_nonblocking(false).unwrap();
                stream.set_read_timeout(Some(Duration::from_secs(3))).unwrap();
                let mut request = Vec::new();
                let mut buf = [0; 1024];
                while !request.windows(4).any(|w| w == b"\r\n\r\n") {
                    let n = stream.read(&mut buf).unwrap();
                    assert!(n > 0);
                    request.extend_from_slice(&buf[..n]);
                }
                requests.push(String::from_utf8(request).unwrap());
                let _ = stream.write_all(&response);
            }
            requests
        });
        unsafe { std::env::set_var("WWM_PATCH_GUARD_BASE_URL", &base) };
        let actual = HttpRemote::new("test").android_app();
        let requests = server.join().unwrap();
        assert_eq!(actual, expected);
        assert!(requests[0].starts_with("GET /latest/patch-guard-android.json "));
        if requests.len() == 2 {
            assert!(requests[1].starts_with("GET /latest/patch-guard-android.json.sig "));
        }
    }
    unsafe {
        std::env::remove_var("WWM_PATCH_GUARD_BASE_URL");
        std::env::remove_var("WWM_PATCH_GUARD_PUBKEY");
    }
}

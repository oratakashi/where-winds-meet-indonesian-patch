#[cfg(unix)]
fn main() {
    std::process::exit(wwm_guardd::bootstrap::main(std::env::args().skip(1).collect()));
}

#[cfg(not(unix))]
fn main() {
    eprintln!("wwm-guardd {} only runs on Android", wwm_guardd::VERSION);
    std::process::exit(2);
}

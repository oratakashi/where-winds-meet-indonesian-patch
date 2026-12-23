//! UI-free backend of the desktop app: the watcher thread, game folder detection and the
//! self-update. The guard rules and the on-disk state live in `crates/guard-core`.
pub mod engine;
pub mod locations;
pub mod update;

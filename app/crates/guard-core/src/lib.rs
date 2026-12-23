//! The part of Patch Guard that is the same on every platform: which build may be written over
//! which file (`guard`), the on-disk state (`store`), release download (`remote`) and signature
//! checks (`signature`), plus the UI texts (`i18n`). No UI and no OS integration: what differs
//! per platform comes in through [`host::Host`].
#[macro_use]
pub mod i18n;
pub mod guard;
pub mod host;
pub mod model;
pub mod remote;
pub mod signature;
pub mod store;

/// The locale scanner of the build script, compiled again so its rules can be unit-tested.
#[cfg(test)]
#[path = "../build/locales.rs"]
mod locales_check;

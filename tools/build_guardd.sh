#!/bin/sh
# Build Patch Guard's Android daemon (app/crates/guardd) with the Android NDK.
#   sh tools/build_guardd.sh [cargo args, e.g. --release]
# Needs the NDK (r28+, for 16 KB pages) in ANDROID_NDK_HOME, or unpacked in D:/Android/ndk, and
# `rustup target add aarch64-linux-android`. No cargo-ndk needed.
set -e
API=30
TARGET=aarch64-linux-android
NDK=${ANDROID_NDK_HOME:-$(ls -d /d/Android/ndk/android-ndk-r* 2>/dev/null | grep -v '\.zip$' | tail -n1)}
[ -d "$NDK" ] || { echo "NDK not found: set ANDROID_NDK_HOME" >&2; exit 1; }
BIN=$(ls -d "$NDK"/toolchains/llvm/prebuilt/*/bin | head -n1)
EXE=; CMD=
[ -f "$BIN/clang.exe" ] && { EXE=.exe; CMD=.cmd; BIN=$(cygpath -m "$BIN"); }
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$BIN/$TARGET$API-clang$CMD"
export CC_aarch64_linux_android="$BIN/clang$EXE"
export CFLAGS_aarch64_linux_android="--target=$TARGET$API"
export AR_aarch64_linux_android="$BIN/llvm-ar$EXE"
cd "$(dirname "$0")/../app"
cargo build -p wwm-guardd --target "$TARGET" "$@"

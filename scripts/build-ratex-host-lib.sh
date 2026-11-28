#!/usr/bin/env bash
# Builds libratex_ffi for the host JVM so unit tests can run RaTeX without an emulator or device.
#
# The published io.github.erweixin:ratex-android AAR only ships Android ABIs. Upstream compiles the JNI bridge
# (Java_io_ratex_RaTeXEngine_*) only for target_os = "android", so this script builds the same release tag for
# Linux with the bridge enabled. The patch touches only the two cfg gates; the output is a test-only artifact and
# is never packaged into the app.
#
# Output: app/build/ratex-host/lib/libratex_ffi.so (read by the unit test tasks through java.library.path).
#
# Requirements: git, cargo (Rust toolchain).
# Usage: scripts/build-ratex-host-lib.sh [RATEX_TAG]   (default: v0.1.16, the version in gradle/libs.versions.toml)

set -euo pipefail

TAG="${1:-v0.1.16}"
PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
WORK_DIR="$PROJECT_DIR/app/build/ratex-host"
SRC_DIR="$WORK_DIR/src"
LIB_DIR="$WORK_DIR/lib"

if ! command -v cargo >/dev/null 2>&1; then
    echo "cargo not found. Install the Rust toolchain first." >&2
    exit 1
fi

rm -rf "$SRC_DIR"
mkdir -p "$WORK_DIR" "$LIB_DIR"
git clone --depth 1 --branch "$TAG" https://github.com/erweixin/RaTeX.git "$SRC_DIR"

# Enable the JNI module and its dependency on Linux as well as Android.
sed -i 's/#\[cfg(target_os = "android")\]/#[cfg(any(target_os = "android", target_os = "linux"))]/' \
    "$SRC_DIR/crates/ratex-ffi/src/lib.rs"
sed -i "s/\[target.'cfg(target_os = \"android\")'.dependencies\]/[target.'cfg(any(target_os = \"android\", target_os = \"linux\"))'.dependencies]/" \
    "$SRC_DIR/crates/ratex-ffi/Cargo.toml"

grep -q 'pub mod jni;' "$SRC_DIR/crates/ratex-ffi/src/lib.rs"
grep -q 'target_os = "linux"' "$SRC_DIR/crates/ratex-ffi/Cargo.toml"

(cd "$SRC_DIR" && cargo build --release -p ratex-ffi)

cp "$SRC_DIR/target/release/libratex_ffi.so" "$LIB_DIR/"
nm -D "$LIB_DIR/libratex_ffi.so" | grep -q Java_io_ratex_RaTeXEngine_nativeParseAndLayout
echo "Host RaTeX library ($TAG) written to $LIB_DIR/libratex_ffi.so"

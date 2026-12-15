#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_DIR="$ROOT_DIR/rust"
IOS_DIR="$ROOT_DIR/ios"
GEN_DIR="$IOS_DIR/DraftTrim/Generated"
FW_DIR="$IOS_DIR/Frameworks"
HEADERS_TMP="$RUST_DIR/target/ios-headers"

cd "$RUST_DIR"

rustup target add aarch64-apple-ios aarch64-apple-ios-sim >/dev/null 2>&1 || true

echo "Building maritime-ffi staticlib for iOS device (aarch64-apple-ios)..."
cargo build --release -p maritime-ffi --target aarch64-apple-ios

echo "Building maritime-ffi staticlib for iOS Simulator (aarch64-apple-ios-sim)..."
cargo build --release -p maritime-ffi --target aarch64-apple-ios-sim

SIM_LIB="$RUST_DIR/target/aarch64-apple-ios-sim/release/libmaritime_ffi.a"
if rustup target add x86_64-apple-ios >/dev/null 2>&1 && cargo build --release -p maritime-ffi --target x86_64-apple-ios; then
  mkdir -p "$RUST_DIR/target/ios-sim-universal"
  lipo -create \
    "$RUST_DIR/target/aarch64-apple-ios-sim/release/libmaritime_ffi.a" \
    "$RUST_DIR/target/x86_64-apple-ios/release/libmaritime_ffi.a" \
    -output "$RUST_DIR/target/ios-sim-universal/libmaritime_ffi.a"
  SIM_LIB="$RUST_DIR/target/ios-sim-universal/libmaritime_ffi.a"
  echo "Built universal iOS Simulator staticlib (arm64 + x86_64)."
else
  echo "Skipping x86_64-apple-ios simulator slice (arm64-only SDK such as Xcode 27)."
fi

echo "Generating Swift UniFFI bindings..."
rm -rf "$GEN_DIR" "$HEADERS_TMP"
mkdir -p "$GEN_DIR" "$HEADERS_TMP"

cargo run -p maritime-ffi --features bindgen-cli --bin uniffi-bindgen -- \
  generate --library "$RUST_DIR/target/aarch64-apple-ios/release/libmaritime_ffi.a" \
  --language swift \
  --config "$RUST_DIR/crates/maritime-ffi/uniffi.toml" \
  --out-dir "$GEN_DIR"

cp "$GEN_DIR"/*.h "$HEADERS_TMP/"
cp "$GEN_DIR"/*.modulemap "$HEADERS_TMP/module.modulemap"
rm -f "$GEN_DIR"/*.h "$GEN_DIR"/*.modulemap

echo "Creating MaritimeFfiFFI.xcframework..."
rm -rf "$FW_DIR/MaritimeFfiFFI.xcframework"
mkdir -p "$FW_DIR"
xcodebuild -create-xcframework \
  -library "$RUST_DIR/target/aarch64-apple-ios/release/libmaritime_ffi.a" \
  -headers "$HEADERS_TMP" \
  -library "$SIM_LIB" \
  -headers "$HEADERS_TMP" \
  -output "$FW_DIR/MaritimeFfiFFI.xcframework"

echo "iOS Rust XCFramework build complete:"
ls -la "$GEN_DIR" "$FW_DIR/MaritimeFfiFFI.xcframework"

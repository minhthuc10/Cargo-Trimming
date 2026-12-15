#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_DIR="$ROOT_DIR/rust"
JNILIBS_DIR="$ROOT_DIR/app/src/main/jniLibs"
KT_OUT_DIR="$ROOT_DIR/app/src/main/kotlin"

# Detect Android NDK
NDK_HOME="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-${ANDROID_NDK_LATEST_HOME:-}}}"
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"
if [[ -z "$NDK_HOME" && -d "$SDK_ROOT/ndk" ]]; then
  NDK_HOME="$(ls -d "$SDK_ROOT"/ndk/* 2>/dev/null | sort -V | tail -n 1 || true)"
fi
if [[ -z "$NDK_HOME" || ! -d "$NDK_HOME" ]]; then
  echo "ERROR: Android NDK not found. Set ANDROID_NDK_HOME or install NDK via sdkmanager." >&2
  exit 1
fi

HOST_OS="$(uname -s | tr '[:upper:]' '[:lower:]')"
case "$HOST_OS" in
  linux*) HOST_TAG="linux-x86_64" ;;
  darwin*) HOST_TAG="darwin-x86_64" ;;
  *) echo "Unsupported host OS: $HOST_OS" >&2; exit 1 ;;
esac

TOOLCHAIN="$NDK_HOME/toolchains/llvm/prebuilt/$HOST_TAG/bin"
API_LEVEL="${ANDROID_API_LEVEL:-24}"

# Default targets (can override via ANDROID_RUST_TARGETS="aarch64-linux-android")
IFS=' ' read -r -a TARGETS <<< "${ANDROID_RUST_TARGETS:-aarch64-linux-android armv7-linux-androideabi x86_64-linux-android}"

echo "Using Android NDK: $NDK_HOME (API $API_LEVEL)"
cd "$RUST_DIR"

mkdir -p "$JNILIBS_DIR"
for target in "${TARGETS[@]}"; do
  rustup target add "$target" >/dev/null 2>&1 || true
  case "$target" in
    aarch64-linux-android)
      ABI="arm64-v8a"
      CC_BIN="$TOOLCHAIN/aarch64-linux-android${API_LEVEL}-clang"
      LINKER_ENV="CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER"
      ;;
    armv7-linux-androideabi)
      ABI="armeabi-v7a"
      CC_BIN="$TOOLCHAIN/armv7a-linux-androideabi${API_LEVEL}-clang"
      LINKER_ENV="CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER"
      ;;
    x86_64-linux-android)
      ABI="x86_64"
      CC_BIN="$TOOLCHAIN/x86_64-linux-android${API_LEVEL}-clang"
      LINKER_ENV="CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER"
      ;;
    *)
      echo "Unsupported Android target: $target" >&2
      exit 1
      ;;
  esac

  echo "Building maritime-ffi for $target ($ABI)..."
  env \
    "$LINKER_ENV=$CC_BIN" \
    "CC_${target//-/_}=$CC_BIN" \
    "AR_${target//-/_}=$TOOLCHAIN/llvm-ar" \
    cargo build --release -p maritime-ffi --target "$target"

  mkdir -p "$JNILIBS_DIR/$ABI"
  cp "$RUST_DIR/target/$target/release/libmaritime_ffi.so" "$JNILIBS_DIR/$ABI/libmaritime_ffi.so"
done

# Generate Kotlin UniFFI bindings from the first built Android .so
FIRST_TARGET="${TARGETS[0]}"
echo "Generating Kotlin UniFFI bindings..."
cargo run -p maritime-ffi --features bindgen-cli --bin uniffi-bindgen -- \
  generate --library "$RUST_DIR/target/$FIRST_TARGET/release/libmaritime_ffi.so" \
  --language kotlin \
  --config "$RUST_DIR/crates/maritime-ffi/uniffi.toml" \
  --out-dir "$KT_OUT_DIR"

echo "Android Rust build complete:"
ls -lh "$JNILIBS_DIR"/*/libmaritime_ffi.so

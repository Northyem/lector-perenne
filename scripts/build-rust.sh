#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
JNILIBS_DIR="$REPO_ROOT/android/app/src/main/jniLibs"

NDK_HOME="${ANDROID_NDK_HOME:-}"
if [ -z "$NDK_HOME" ]; then
    if [ -d "${ANDROID_HOME:-/opt/android-sdk}/ndk" ]; then
        NDK_HOME="$(find "${ANDROID_HOME:-/opt/android-sdk}/ndk" -maxdepth 1 -mindepth 1 -type d | sort -V | tail -n 1)"
    fi
fi

if [ -z "$NDK_HOME" ] || [ ! -d "$NDK_HOME" ]; then
    echo "ERROR: Android NDK not found. Set ANDROID_NDK_HOME." >&2
    exit 1
fi

HOST_TAG="linux-x86_64"
TOOLCHAIN_BIN="$NDK_HOME/toolchains/llvm/prebuilt/$HOST_TAG/bin"
API_LEVEL=26

if [ ! -d "$TOOLCHAIN_BIN" ]; then
    echo "ERROR: NDK LLVM toolchain not found at $TOOLCHAIN_BIN" >&2
    exit 1
fi

echo "Using NDK: $NDK_HOME"
mkdir -p "$JNILIBS_DIR/arm64-v8a" "$JNILIBS_DIR/x86_64"

# Android NDK bundles pthread inside libc.so; provide an empty libpthread.a stub for unrar_sys.
ANDROID_STUBS_DIR="$REPO_ROOT/target/android-stubs"
mkdir -p "$ANDROID_STUBS_DIR"
rm -f "$ANDROID_STUBS_DIR/libpthread.a"
"$TOOLCHAIN_BIN/llvm-ar" rcs "$ANDROID_STUBS_DIR/libpthread.a"

# arm64-v8a (modern physical Android devices)
echo "Building lumen-jni for aarch64-linux-android (arm64-v8a)..."
CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$TOOLCHAIN_BIN/aarch64-linux-android${API_LEVEL}-clang" \
CC_aarch64_linux_android="$TOOLCHAIN_BIN/aarch64-linux-android${API_LEVEL}-clang" \
CXX_aarch64_linux_android="$TOOLCHAIN_BIN/aarch64-linux-android${API_LEVEL}-clang++" \
AR_aarch64_linux_android="$TOOLCHAIN_BIN/llvm-ar" \
CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS="-L native=$ANDROID_STUBS_DIR -C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-lc++_static -C link-arg=-lc++abi" \
cargo build --manifest-path "$REPO_ROOT/Cargo.toml" -p lumen-jni --target aarch64-linux-android --release

cp "$REPO_ROOT/target/aarch64-linux-android/release/liblumen_jni.so" "$JNILIBS_DIR/arm64-v8a/liblumen_jni.so"

# x86_64 (Android emulators)
echo "Building lumen-jni for x86_64-linux-android (x86_64)..."
CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER="$TOOLCHAIN_BIN/x86_64-linux-android${API_LEVEL}-clang" \
CC_x86_64_linux_android="$TOOLCHAIN_BIN/x86_64-linux-android${API_LEVEL}-clang" \
CXX_x86_64_linux_android="$TOOLCHAIN_BIN/x86_64-linux-android${API_LEVEL}-clang++" \
AR_x86_64_linux_android="$TOOLCHAIN_BIN/llvm-ar" \
CARGO_TARGET_X86_64_LINUX_ANDROID_RUSTFLAGS="-L native=$ANDROID_STUBS_DIR -C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-lc++_static -C link-arg=-lc++abi" \
cargo build --manifest-path "$REPO_ROOT/Cargo.toml" -p lumen-jni --target x86_64-linux-android --release

cp "$REPO_ROOT/target/x86_64-linux-android/release/liblumen_jni.so" "$JNILIBS_DIR/x86_64/liblumen_jni.so"

ls -lh "$JNILIBS_DIR/arm64-v8a/liblumen_jni.so" "$JNILIBS_DIR/x86_64/liblumen_jni.so"
echo "Native Rust libraries built and copied successfully."

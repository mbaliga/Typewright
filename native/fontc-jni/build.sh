#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
#
# Builds the app's own font compiler, fontc: a JNI library for Android and the desktop, and for iOS a static library
# with the C functions of include/candlepunch_fontc.h.
#
#   native/fontc-jni/build.sh android [--optional]   out/android/<abi>/, for every phone the app supports
#   native/fontc-jni/build.sh desktop [--optional]   out/desktop/, for this computer
#   native/fontc-jni/build.sh ios                    out/ios/<sdk>/, for iphoneos and iphonesimulator (Apple silicon)
#
# Needs Rust (rustup reads rust-toolchain.toml) and, for android, the Android NDK (ANDROID_NDK_HOME, or the newest one
# under ANDROID_HOME/ndk). With --optional a machine without them gets a warning and no library, and the app says it
# has no compiler; without it that is an error. A build that starts and fails is always an error.
# CANDLEPUNCH_FONTC_ABIS narrows the phones ("x86_64" for an emulator) and CANDLEPUNCH_FONTC_SDKS the Apple SDKs.
set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
kind="${1:-}"
optional="${2:-}"
lib=libcandlepunch_fontc.so
min_api=31 # gradle/libs.versions.toml, android-minSdk
page=16384 # Google Play refuses a native library that is not aligned to 16 KB pages

cannot() {
  if [ "$optional" = "--optional" ]; then
    echo "warning: fontc was not built: $1. This build has no compiler of its own." >&2
    exit 0
  fi
  echo "error: fontc cannot be built: $1." >&2
  exit 1
}

command -v cargo >/dev/null || cannot "cargo was not found (install Rust from https://rustup.rs)"
cd "$here"

case "$kind" in
  desktop)
    cargo build --release --locked --lib
    case "$(uname -s)" in
      Darwin) lib=libcandlepunch_fontc.dylib ;;
      MINGW* | MSYS* | CYGWIN*) lib=candlepunch_fontc.dll ;;
    esac
    mkdir -p out/desktop
    cp "${CARGO_TARGET_DIR:-target}/release/$lib" out/desktop/
    ls -l out/desktop
    ;;
  android)
    ndk="${ANDROID_NDK_HOME:-}"
    if [ -z "$ndk" ] && [ -d "${ANDROID_HOME:-/nonexistent}/ndk" ]; then
      ndk="$ANDROID_HOME/ndk/$(ls "$ANDROID_HOME/ndk" | sort -V | tail -1)"
    fi
    [ -d "$ndk" ] || cannot "the Android NDK was not found (set ANDROID_NDK_HOME)"
    command -v rustup >/dev/null || cannot "rustup was not found, which adds the phone targets"
    bin="$(echo "$ndk"/toolchains/llvm/prebuilt/*/bin)"
    for abi in ${CANDLEPUNCH_FONTC_ABIS:-arm64-v8a armeabi-v7a x86_64}; do
      case "$abi" in
        arm64-v8a) target=aarch64-linux-android clang=aarch64-linux-android ;;
        armeabi-v7a) target=armv7-linux-androideabi clang=armv7a-linux-androideabi ;;
        x86_64) target=x86_64-linux-android clang=x86_64-linux-android ;;
        *) echo "error: unknown ABI $abi" >&2; exit 1 ;;
      esac
      rustup target add "$target"
      upper="$(echo "$target" | tr 'a-z-' 'A-Z_')"
      export "CARGO_TARGET_${upper}_LINKER=$bin/$clang$min_api-clang"
      export "CARGO_TARGET_${upper}_RUSTFLAGS=-C link-arg=-Wl,-z,max-page-size=$page -C link-arg=-Wl,-z,common-page-size=$page"
      export "CC_${target//-/_}=$bin/$clang$min_api-clang" "AR_${target//-/_}=$bin/llvm-ar"
      cargo build --release --locked --lib --target "$target"
      mkdir -p "out/android/$abi"
      cp "${CARGO_TARGET_DIR:-target}/$target/release/$lib" "out/android/$abi/"
    done
    python3 -I "$here/check_elf.py" $(find out/android -name "$lib" | sort)
    ;;
  ios)
    command -v rustup >/dev/null || cannot "rustup was not found, which adds the iPhone targets"
    # Xcode points these at the iPhone SDK, and Cargo's own build scripts are programs for the computer it runs on.
    unset SDKROOT LIBRARY_PATH
    export IPHONEOS_DEPLOYMENT_TARGET=16.0 # app-ios/iosApp/project.yml
    for sdk in ${CANDLEPUNCH_FONTC_SDKS:-iphoneos iphonesimulator}; do
      case "$sdk" in
        iphoneos) target=aarch64-apple-ios ;;
        iphonesimulator) target=aarch64-apple-ios-sim ;;
        *) echo "error: unknown SDK $sdk" >&2; exit 1 ;;
      esac
      rustup target add "$target"
      cargo rustc --release --locked --lib --crate-type staticlib --target "$target"
      mkdir -p "out/ios/$sdk"
      cp "${CARGO_TARGET_DIR:-target}/$target/release/libcandlepunch_fontc.a" "out/ios/$sdk/"
      ls -l "out/ios/$sdk"
    done
    ;;
  *)
    echo "usage: $0 android|desktop [--optional] | ios" >&2
    exit 2
    ;;
esac

#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build
: "${BLOOD_BIN:?Set BLOOD_BIN to the absolute path of Blood v0.0.23 compiler}"
: "${BLOOD_STD_STORE:?Set BLOOD_STD_STORE to its std-store directory}"
NDK_BIN=${NDK_BIN:-"$PWD/toolchain/android-ndk-r27c/toolchains/llvm/prebuilt/linux-x86_64/bin"}
export BLOOD_CC="$NDK_BIN/aarch64-linux-android28-clang" BLOOD_LLVM_BIN="$NDK_BIN" BLOOD_CACHE_DIR=${BLOOD_CACHE_DIR:-/tmp/leafviewer-blood-cache}
(cd native && "$BLOOD_BIN" test --engine vm && "$BLOOD_BIN" build leafcsv --target android-arm64 --emit cdylib --emit-header leafcsv.h --opt z -o ../build/libleafcsv_core.so)
"$BLOOD_CC" -O2 -fPIC -shared -fvisibility=hidden -Wl,--gc-sections -Wl,--no-undefined -Wl,-z,max-page-size=16384 -Wl,-soname,libleafcsv.so -I native native/jni.c -L build -lleafcsv_core -o build/libleafcsv.so
"$NDK_BIN/llvm-strip" --strip-unneeded build/libleafcsv.so

#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT=${LEAF_TOOLCHAIN_DIR:-"$PWD/toolchain/release"};mkdir -p "$ROOT";ROOT="$(realpath "$ROOT")"
fetch(){
 local url="$1" file="$2" sum="$3" alg="$4";local dest="$ROOT/$file"
 if [[ ! -f "$dest" ]] || ! printf '%s  %s\n' "$sum" "$dest" | "${alg}sum" -c - --status;then
  curl -fL --retry 2 --connect-timeout 30 "$url" -o "$dest.part"
  printf '%s  %s\n' "$sum" "$dest.part" | "${alg}sum" -c -
  mv "$dest.part" "$dest"
 fi
 printf '%s  %s\n' "$sum" "$dest" | "${alg}sum" -c -
}
fetch https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.40.0/ecj-3.40.0.jar ecj.jar 05cc22a24e7982970f63a405fc6c820bc80b806f27f3c5a6236fc475f8f7152b sha256
fetch https://dl.google.com/android/repository/platform-30_r03.zip platform.zip e7c6280901dcfa511af098d67dd88c4dfcbc6ea2 sha1
fetch https://dl.google.com/android/repository/build-tools_r34-linux.zip buildtools.zip d6d58e0c6925a9e4d9a541e84cd1f405c2f9d2a9 sha1
fetch https://dl.google.com/android/repository/android-ndk-r27c-linux.zip ndk.zip 090e8083a715fdb1a3e402d0763c388abb03fb4e sha1
fetch https://github.com/anomalyco/blood/releases/download/v0.0.23/blood-0.0.23-linux-x86_64.tar.gz blood.tar.gz 22bc7b4896607dfc0d69dab91db54416b94367b81646e77d12054f682866ec9a sha256
mkdir -p "$ROOT/sdk" "$ROOT/blood"
[[ -f "$ROOT/sdk/android-11/android.jar" ]] || unzip -q "$ROOT/platform.zip" -d "$ROOT/sdk"
[[ -x "$ROOT/sdk/android-14/aapt2" ]] || unzip -q "$ROOT/buildtools.zip" -d "$ROOT/sdk"
[[ -x "$ROOT/android-ndk-r27c/ndk-build" ]] || unzip -q "$ROOT/ndk.zip" -d "$ROOT"
[[ -x "$ROOT/blood/blood" && -d "$ROOT/blood/std-store" ]] || tar -xzf "$ROOT/blood.tar.gz" -C "$ROOT/blood"

#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT="${LEAF_TOOLCHAIN_DIR:-$PWD/toolchain/release}"
BT="$ROOT/sdk/android-14"
version=$(sed -n 's/^VERSION_NAME=//p' version.properties)
[[ "${GITHUB_REF_NAME:-}" == "v$version" ]]
if [[ -z "${LEAF_RELEASE_KEY_B64:-}" && -z "${LEAF_RELEASE_PASSWORD:-}" ]];then
 echo "Unsigned preview: Android requires signing before installation." > dist/UNSIGNED-NOTICE.txt
else
 : "${LEAF_RELEASE_KEY_B64:?Missing key}" "${LEAF_RELEASE_PASSWORD:?Missing password}"
 umask 077;key=$(mktemp -t leaf-key.XXXXXX.p12);trap 'rm -f "$key"' EXIT
 printf '%s' "$LEAF_RELEASE_KEY_B64" | base64 -d > "$key";unset LEAF_RELEASE_KEY_B64
 unsigned="dist/Leaf-$version-arm64-v8a-unsigned.apk";apk="dist/Leaf-$version-arm64-v8a.apk"
 "$BT/apksigner" sign --ks "$key" --ks-type PKCS12 --ks-key-alias leaf-release --ks-pass env:LEAF_RELEASE_PASSWORD --key-pass env:LEAF_RELEASE_PASSWORD --out "$apk" "$unsigned"
 "$BT/apksigner" verify --verbose --print-certs "$apk" > dist/APK-SIGNATURE.txt
 "$BT/zipalign" -c -p 4 "$apk";rm -f "$unsigned" "$apk.idsig"
fi
(cd dist;rm -f SHA256SUMS.txt;sha256sum ./* > ../build/checksums;mv ../build/checksums SHA256SUMS.txt)

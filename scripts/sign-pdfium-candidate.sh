#!/usr/bin/env bash
# Sign *only* an unpublished candidate with the existing release key;
# reject a different signer, absent key or unexpected branch.
set -euo pipefail
cd "$(dirname "$0")/.."
[[ "${GITHUB_REF:-}" == refs/heads/qa/word-document-fidelity-release ]]
: "${LEAF_RELEASE_KEY_B64:?Missing release key}" "${LEAF_RELEASE_PASSWORD:?Missing release password}"
version=$(sed -n 's/^VERSION_NAME=//p' version.properties)
[[ "$version" == 0.18.1 ]]
version_code=$(sed -n 's/^VERSION_CODE=//p' version.properties)
[[ "$version_code" == 180005 ]]
root="${LEAF_TOOLCHAIN_DIR:-$PWD/toolchain/release}"
bt="$root/sdk/android-14";out=dist/pdfium-candidate
key=$(mktemp -t leaf-production-candidate.XXXXXX.p12)
umask 077
trap 'rm -f "$key"' EXIT
printf '%s' "$LEAF_RELEASE_KEY_B64" | base64 -d > "$key"
unset LEAF_RELEASE_KEY_B64
unsigned="$out/Leaf-$version-arm64-v8a-unsigned.apk"
signed="$out/Leaf-$version-arm64-v8a.apk"
"$bt/apksigner" sign --ks "$key" --ks-type PKCS12 --ks-key-alias leaf-release --ks-pass env:LEAF_RELEASE_PASSWORD --key-pass env:LEAF_RELEASE_PASSWORD --out "$signed" "$unsigned"
"$bt/apksigner" verify --verbose --print-certs "$signed" > "$out/APK-SIGNATURE.txt"
EXPECTED='d78cb7dc4f3f0450fd46e8f7af462017a3be7a2efad488f305429d32fb125bae'
[[ "$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' "$out/APK-SIGNATURE.txt")" == "$EXPECTED" ]] || { rm -f "$signed"; echo 'Signer mismatch: candidate blocked.' >&2; exit 1; }
grep -Fx 'Number of signers: 1' "$out/APK-SIGNATURE.txt"
"$bt/zipalign" -c 16384 "$signed"
python3 tools/verify-16k-native.py "$signed"
"$bt/aapt2" dump badging "$signed" | grep -F "package: name='org.leafreader.office' versionCode='$version_code' versionName='$version'"
rm -f "$unsigned" "$signed.idsig"
(cd "$out";rm -f SHA256SUMS.txt;sha256sum ./* > ../../build/pdf-candidate-checksums;mv ../../build/pdf-candidate-checksums SHA256SUMS.txt)

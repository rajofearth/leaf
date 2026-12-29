#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT="$(realpath "${LEAF_TOOLCHAIN_DIR:-$PWD/toolchain/release}")"
export ECJ_JAR="$ROOT/ecj.jar" SDK_PLATFORM="$ROOT/sdk/android-11" BUILD_TOOLS="$ROOT/sdk/android-14"
export BLOOD_BIN="$ROOT/blood/blood" BLOOD_STD_STORE="$ROOT/blood/std-store" NDK_BIN="$ROOT/android-ndk-r27c/toolchains/llvm/prebuilt/linux-x86_64/bin"
# Blood explicitly rejects caches inside the source checkout.
export BLOOD_CACHE_DIR="$(mktemp -d -t leaf-blood.XXXXXX)"
trap 'rm -rf "$BLOOD_CACHE_DIR"' EXIT
mkdir -p build/classes build/dex dist
bash scripts/test-office.sh
bash build-native.sh
python3 tools/version-manifest.py build/AndroidManifest.xml
"$BUILD_TOOLS/aapt2" compile --dir app/src/main/res -o build/res.zip
"$BUILD_TOOLS/aapt2" link -I "$SDK_PLATFORM/android.jar" --manifest build/AndroidManifest.xml -A app/src/main/assets -o build/base.apk build/res.zip
java -jar "$ECJ_JAR" -1.8 -proc:none -bootclasspath "$SDK_PLATFORM/android.jar:$BUILD_TOOLS/core-lambda-stubs.jar" -d build/classes $(find app/src/main/java -name '*.java'|sort)
"$BUILD_TOOLS/d8" --min-api 28 --lib "$SDK_PLATFORM/android.jar" --output build/dex $(find build/classes -name '*.class'|sort)
python3 - <<'PY'
import glob,os,zipfile
with zipfile.ZipFile('build/base.apk') as src,zipfile.ZipFile('build/unaligned.apk','w') as out:
 for e in src.infolist():out.writestr(e,src.read(e.filename))
 for d in sorted(glob.glob('build/dex/classes*.dex')):out.write(d,os.path.basename(d),compress_type=zipfile.ZIP_DEFLATED)
 for n in ('libleafcsv.so','libleafcsv_core.so'):out.write('build/'+n,'lib/arm64-v8a/'+n,compress_type=zipfile.ZIP_STORED)
PY
version=$(sed -n 's/^VERSION_NAME=//p' version.properties)
if [[ "${GITHUB_REF_TYPE:-}" == tag ]];then [[ "$GITHUB_REF_NAME" == "v$version" ]];fi
apk="dist/Leaf-$version-arm64-v8a-unsigned.apk"
"$BUILD_TOOLS/zipalign" -f -p 4 build/unaligned.apk "$apk"
"$BUILD_TOOLS/zipalign" -c -p 4 "$apk"
"$BUILD_TOOLS/aapt2" dump badging "$apk" > dist/APK-BADGING.txt
"$BUILD_TOOLS/aapt2" dump permissions "$apk" > dist/APK-PERMISSIONS.txt
grep -q "package: name='org.leafreader.office'" dist/APK-BADGING.txt
grep -q "native-code: 'arm64-v8a'" dist/APK-BADGING.txt
! grep -q '^uses-permission:' dist/APK-PERMISSIONS.txt
python3 - "$apk" <<'PY'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as z:
 assert z.testzip() is None
 assert sorted(n for n in z.namelist() if n.startswith('lib/'))==['lib/arm64-v8a/libleafcsv.so','lib/arm64-v8a/libleafcsv_core.so']
 assert not any('mupdf' in n.lower() for n in z.namelist())
 assert not any(b'com/artifex/mupdf' in z.read(n) or b'android/graphics/pdf/PdfRenderer' in z.read(n) for n in z.namelist() if n.startswith('classes') and n.endswith('.dex'))
PY
git archive --format=tar.gz --prefix="Leaf-$version/" HEAD > "dist/Leaf-$version-source.tar.gz"
(cd dist;rm -f SHA256SUMS.txt;sha256sum ./* > ../build/checksums;mv ../build/checksums SHA256SUMS.txt)

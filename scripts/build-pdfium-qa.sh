#!/usr/bin/env bash
# Build isolated PDFium QA by default, or unsigned production-format RC with LEAF_PDF_PRODUCTION=1. Never signs or publishes.
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT="$(realpath "${LEAF_TOOLCHAIN_DIR:-$PWD/toolchain/release}")"
PDFIUM="$(realpath "${LEAF_PDFIUM_DIR:-$PWD/toolchain/pdfium-android}")"
export ECJ_JAR="$ROOT/ecj.jar" SDK_PLATFORM="$ROOT/sdk/android-11" BUILD_TOOLS="$ROOT/sdk/android-14"
export BLOOD_BIN="$ROOT/blood/blood" BLOOD_STD_STORE="$ROOT/blood/std-store" NDK_BIN="$ROOT/android-ndk-r27c/toolchains/llvm/prebuilt/linux-x86_64/bin"
export BLOOD_CACHE_DIR="$(mktemp -d -t leaf-blood.XXXXXX)"
trap 'rm -rf "$BLOOD_CACHE_DIR"' EXIT
mode=qa; app_id=org.leafreader.readerqa; version=0.18.0-readerqa.1; out=dist/pdfium-qa
if [[ "${LEAF_PDF_PRODUCTION:-0}" == 1 ]]; then
    mode=production; app_id=org.leafreader.office; version=$(sed -n 's/^VERSION_NAME=//p' version.properties); out=dist/pdfium-candidate
fi
mkdir -p build/pdf-classes build/pdf-dex "$out"
bash experiments/pdfium/fetch.sh android "$PDFIUM"
bash scripts/test-office.sh
java -jar "$ECJ_JAR" -17 -proc:none -d build/model app/src/main/java/org/leafreader/BoundedInputCopy.java tests/BoundedInputCopyTest.java
java -Xmx64m -cp build/model org.leafreader.BoundedInputCopyTest
java -jar "$ECJ_JAR" -17 -proc:none -d build/model app/src/main/java/org/leafreader/ReaderInput.java tests/ReaderInputTest.java
java -Xmx64m -cp build/model org.leafreader.ReaderInputTest
java -jar "$ECJ_JAR" -17 -proc:none -d build/model app/src/main/java/org/leafreader/ReaderChromeModel.java tests/ReaderChromeModelTest.java
java -Xmx64m -cp build/model org.leafreader.ReaderChromeModelTest
java -jar "$ECJ_JAR" -17 -proc:none -d build/model app/src/main/java/org/leafreader/ReaderPalette.java tests/ReaderPaletteTest.java
java -Xmx64m -cp build/model org.leafreader.ReaderPaletteTest
java -jar "$ECJ_JAR" -17 -proc:none -d build/model app/src/main/java/org/leafreader/PdfViewport.java tests/PdfViewportTest.java
java -Xmx64m -cp build/model org.leafreader.PdfViewportTest
bash build-native.sh
"$NDK_BIN/aarch64-linux-android28-clang" -Os -fPIC -shared -fvisibility=hidden -Wall -Wextra -Werror \
    -Wl,--gc-sections -Wl,--no-undefined -Wl,-z,max-page-size=16384 -Wl,-soname,libleafpdf.so \
    -I "$PDFIUM/include" -I experiments/pdfium experiments/pdfium/leaf_pdf.c experiments/pdfium/jni.c \
    -L "$PDFIUM/lib" -lpdfium -ljnigraphics -o build/libleafpdf.so
"$NDK_BIN/llvm-strip" --strip-unneeded build/libleafpdf.so
python3 tools/pdfium-manifest.py build/PdfiumManifest.xml "$mode"
mkdir -p build/pdf-assets
cp -a app/src/main/assets/. build/pdf-assets/
mkdir -p build/pdf-assets/licenses/pdfium
# Preserve every notice verbatim, including the long Rust library HTML.
cp -a "$PDFIUM/LICENSE" "$PDFIUM/licenses" "$PDFIUM/VERSION" "$PDFIUM/args.gn" "$PDFIUM/revinfo.json" build/pdf-assets/licenses/pdfium/
"$BUILD_TOOLS/aapt2" compile --dir app/src/main/res -o build/pdf-res.zip
"$BUILD_TOOLS/aapt2" link -I "$SDK_PLATFORM/android.jar" --manifest build/PdfiumManifest.xml -A build/pdf-assets -o build/pdf-base.apk build/pdf-res.zip
java -jar "$ECJ_JAR" -1.8 -proc:none -bootclasspath "$SDK_PLATFORM/android.jar:$BUILD_TOOLS/core-lambda-stubs.jar" -d build/pdf-classes $(find app/src/main/java -name '*.java'|sort)
"$BUILD_TOOLS/d8" --min-api 28 --lib "$SDK_PLATFORM/android.jar" --output build/pdf-dex $(find build/pdf-classes -name '*.class'|sort)
# Opt-in source-build preflight only: fixed APK ZIP entry times, attributes and ordering.
# The existing release assembly remains unchanged unless explicitly selected.
if [[ "${LEAF_REPRODUCIBLE_ZIP:-0}" == 1 ]];then
    rm -f build/pdf-unaligned.apk
    python3 tools/reproducible-apk.py assemble build/pdf-base.apk build/pdf-dex build "$PDFIUM" build/pdf-unaligned.apk
else
python3 - "$PDFIUM" <<'PY'
import glob,os,sys,zipfile
with zipfile.ZipFile('build/pdf-base.apk') as src,zipfile.ZipFile('build/pdf-unaligned.apk','w') as out:
    for e in src.infolist():out.writestr(e,src.read(e.filename))
    for d in sorted(glob.glob('build/pdf-dex/classes*.dex')):out.write(d,os.path.basename(d),compress_type=zipfile.ZIP_DEFLATED,compresslevel=9)
    for n in ('libleafcsv.so','libleafcsv_core.so','libleafpdf.so'):out.write('build/'+n,'lib/arm64-v8a/'+n,compress_type=zipfile.ZIP_STORED)
    out.write(sys.argv[1]+'/lib/libpdfium.so','lib/arm64-v8a/libpdfium.so',compress_type=zipfile.ZIP_STORED)
PY
fi
apk="$out/Leaf-$version-arm64-v8a-unsigned.apk"
input=build/pdf-unaligned.apk
if [[ "${LEAF_RECOMPRESS_APK:-0}" == 1 ]];then
    rm -f build/pdf-production-recompressed.apk
    python3 tools/recompress-qa-apk.py "$input" build/pdf-production-recompressed.apk
    input=build/pdf-production-recompressed.apk
fi
# r34 zipalign lacks -P 16. Align every stored entry to 16 KiB (including all .so files).
"$BUILD_TOOLS/zipalign" -f 16384 "$input" "$apk"
"$BUILD_TOOLS/zipalign" -c 16384 "$apk"
python3 tools/verify-16k-native.py "$apk"
"$BUILD_TOOLS/aapt2" dump badging "$apk" > "$out/APK-BADGING.txt"
"$BUILD_TOOLS/aapt2" dump permissions "$apk" > "$out/APK-PERMISSIONS.txt"
"$BUILD_TOOLS/aapt2" dump xmltree "$apk" --file AndroidManifest.xml > "$out/APK-MANIFEST.txt"
grep -Fq 'org.leafreader.PDFIUM_ENABLED' "$out/APK-MANIFEST.txt"
grep -q "package: name='$app_id'" "$out/APK-BADGING.txt"
grep -q "native-code: 'arm64-v8a'" "$out/APK-BADGING.txt"
! grep -q '^uses-permission:' "$out/APK-PERMISSIONS.txt"
python3 - "$apk" "$PDFIUM" "$out" <<'PY'
import hashlib,json,os,pathlib,sys,zipfile
apk=pathlib.Path(sys.argv[1]);payload=pathlib.Path(sys.argv[2])
with zipfile.ZipFile(apk) as z:
    assert z.testzip() is None
    assert sorted(n for n in z.namelist() if n.startswith("lib/"))==["lib/arm64-v8a/"+n for n in ("libleafcsv.so","libleafcsv_core.so","libleafpdf.so","libpdfium.so")]
    assert all(z.getinfo(n).compress_type==zipfile.ZIP_STORED for n in z.namelist() if n.startswith("lib/"))
    assert not any(b"android/graphics/pdf/PdfRenderer" in z.read(n) or b"com/artifex/mupdf" in z.read(n) for n in z.namelist() if n.endswith(".dex"))
    files=[payload/"LICENSE",payload/"VERSION",payload/"args.gn",payload/"revinfo.json"]+list((payload/"licenses").rglob("*"))
    for f in files:
        if f.is_file(): assert z.read("assets/licenses/pdfium/"+str(f.relative_to(payload)))==f.read_bytes(), f
    assert z.read("lib/arm64-v8a/libpdfium.so")== (payload/"lib/libpdfium.so").read_bytes()
    result={"unsigned_apk_bytes":apk.stat().st_size,"under_10m_decimal_apk_only":apk.stat().st_size<10_000_000,
            "installed_size_measured":False,"native_bytes":sum(e.file_size for e in z.infolist() if e.filename.startswith("lib/")),
            "all_notice_bytes_preserved":True,"extractNativeLibs":False}
    (pathlib.Path(sys.argv[3])/"SIZE.json").write_text(json.dumps(result,indent=2)+"\n")
    print(json.dumps(result))
PY
# No release signing or tag publication. Include a separate copy of source credits/notices.
tar -czf "$out/PDFIUM-NOTICES.tar.gz" -C build/pdf-assets/licenses/pdfium .
(cd "$out"; rm -f SHA256SUMS.txt; sha256sum ./* > ../../build/pdf-checksums; mv ../../build/pdf-checksums SHA256SUMS.txt)

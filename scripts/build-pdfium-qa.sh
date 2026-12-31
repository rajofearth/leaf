#!/usr/bin/env bash
# Build only the separate PDFium QA APK. Never signs with release keys or publishes a release.
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT="$(realpath "${LEAF_TOOLCHAIN_DIR:-$PWD/toolchain/release}")"
PDFIUM="$(realpath "${LEAF_PDFIUM_DIR:-$PWD/toolchain/pdfium-android}")"
export ECJ_JAR="$ROOT/ecj.jar" SDK_PLATFORM="$ROOT/sdk/android-11" BUILD_TOOLS="$ROOT/sdk/android-14"
export BLOOD_BIN="$ROOT/blood/blood" BLOOD_STD_STORE="$ROOT/blood/std-store" NDK_BIN="$ROOT/android-ndk-r27c/toolchains/llvm/prebuilt/linux-x86_64/bin"
export BLOOD_CACHE_DIR="$(mktemp -d -t leaf-blood.XXXXXX)"
trap 'rm -rf "$BLOOD_CACHE_DIR"' EXIT
mkdir -p build/pdf-classes build/pdf-dex dist/pdfium-qa
bash experiments/pdfium/fetch.sh android "$PDFIUM"
bash scripts/test-office.sh
java -jar "$ECJ_JAR" -17 -proc:none -d build/model app/src/main/java/org/leafreader/BoundedInputCopy.java tests/BoundedInputCopyTest.java
java -Xmx64m -cp build/model org.leafreader.BoundedInputCopyTest
java -jar "$ECJ_JAR" -17 -proc:none -d build/model app/src/main/java/org/leafreader/PdfViewport.java tests/PdfViewportTest.java
java -Xmx64m -cp build/model org.leafreader.PdfViewportTest
bash build-native.sh
"$NDK_BIN/aarch64-linux-android28-clang" -Os -fPIC -shared -fvisibility=hidden -Wall -Wextra -Werror \
    -Wl,--gc-sections -Wl,--no-undefined -Wl,-z,max-page-size=16384 -Wl,-soname,libleafpdf.so \
    -I "$PDFIUM/include" -I experiments/pdfium experiments/pdfium/leaf_pdf.c experiments/pdfium/jni.c \
    -L "$PDFIUM/lib" -lpdfium -ljnigraphics -o build/libleafpdf.so
"$NDK_BIN/llvm-strip" --strip-unneeded build/libleafpdf.so
python3 tools/pdfium-manifest.py build/PdfiumManifest.xml
mkdir -p build/pdf-assets
cp -a app/src/main/assets/. build/pdf-assets/
mkdir -p build/pdf-assets/licenses/pdfium
# Preserve every notice verbatim, including the long Rust library HTML.
cp -a "$PDFIUM/LICENSE" "$PDFIUM/licenses" "$PDFIUM/VERSION" "$PDFIUM/args.gn" "$PDFIUM/revinfo.json" build/pdf-assets/licenses/pdfium/
"$BUILD_TOOLS/aapt2" compile --dir app/src/main/res -o build/pdf-res.zip
"$BUILD_TOOLS/aapt2" link -I "$SDK_PLATFORM/android.jar" --manifest build/PdfiumManifest.xml -A build/pdf-assets -o build/pdf-base.apk build/pdf-res.zip
java -jar "$ECJ_JAR" -1.8 -proc:none -bootclasspath "$SDK_PLATFORM/android.jar:$BUILD_TOOLS/core-lambda-stubs.jar" -d build/pdf-classes $(find app/src/main/java -name '*.java'|sort)
"$BUILD_TOOLS/d8" --min-api 28 --lib "$SDK_PLATFORM/android.jar" --output build/pdf-dex $(find build/pdf-classes -name '*.class'|sort)
python3 - "$PDFIUM" <<'PY'
import glob,os,sys,zipfile
with zipfile.ZipFile('build/pdf-base.apk') as src,zipfile.ZipFile('build/pdf-unaligned.apk','w') as out:
    for e in src.infolist():out.writestr(e,src.read(e.filename))
    for d in sorted(glob.glob('build/pdf-dex/classes*.dex')):out.write(d,os.path.basename(d),compress_type=zipfile.ZIP_DEFLATED,compresslevel=9)
    for n in ('libleafcsv.so','libleafcsv_core.so','libleafpdf.so'):out.write('build/'+n,'lib/arm64-v8a/'+n,compress_type=zipfile.ZIP_STORED)
    out.write(sys.argv[1]+'/lib/libpdfium.so','lib/arm64-v8a/libpdfium.so',compress_type=zipfile.ZIP_STORED)
PY
apk="dist/pdfium-qa/Leaf-0.18.0-pdfiumqa.2-arm64-v8a-unsigned.apk"
"$BUILD_TOOLS/zipalign" -f -p 4 build/pdf-unaligned.apk "$apk"
"$BUILD_TOOLS/zipalign" -c -p 4 "$apk"
"$BUILD_TOOLS/aapt2" dump badging "$apk" > dist/pdfium-qa/APK-BADGING.txt
"$BUILD_TOOLS/aapt2" dump permissions "$apk" > dist/pdfium-qa/APK-PERMISSIONS.txt
grep -q "package: name='org.leafreader.pdfcandidatefd'" dist/pdfium-qa/APK-BADGING.txt
grep -q "native-code: 'arm64-v8a'" dist/pdfium-qa/APK-BADGING.txt
! grep -q '^uses-permission:' dist/pdfium-qa/APK-PERMISSIONS.txt
python3 - "$apk" "$PDFIUM" <<'PY'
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
    pathlib.Path("dist/pdfium-qa/SIZE.json").write_text(json.dumps(result,indent=2)+"\n")
    print(json.dumps(result))
PY
# No release signing or tag publication. Include a separate copy of source credits/notices.
tar -czf dist/pdfium-qa/PDFIUM-NOTICES.tar.gz -C build/pdf-assets/licenses/pdfium .
(cd dist/pdfium-qa; rm -f SHA256SUMS.txt; sha256sum ./* > ../../build/pdf-checksums; mv ../../build/pdf-checksums SHA256SUMS.txt)

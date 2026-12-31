# Leaf PDFium QA candidate (not a release)

This isolated candidate keeps the Office source and its native UI while introducing
a separate application ID `org.leafreader.pdfcandidate` (visible as Leaf PDF QA).
It does not replace or sign a stable Office installation. The default Office
package is still Office-only; PDF selection is enabled only for the candidate.

## Native engine and provenance

- Prebuilt non-V8/non-XFA PDFium `162.0.8244.0`, PDFium source
  [2be387ab2df44893ceeafda0a692c20c48bad941](https://pdfium.googlesource.com/pdfium/+/2be387ab2df44893ceeafda0a692c20c48bad941).
- Reproducible dependency inputs are pinned to the immutable
  [bblanchon/pdfium-binaries chromium/8244 release](https://github.com/bblanchon/pdfium-binaries/releases/tag/chromium%2F8244).
  This upstream build project is not affiliated with Google or Foxit.
- ARM64 package SHA-256 `96d482a85ab289643cc9ca611ac29087f0148857928ac3642d22d00bd70d0446`;
  Linux x64 package SHA-256 `ad5d71bf468039425f6022ddcb1e4e30059dba4f5b72c65a22cd1f9b4d9aff44`.
- Upstream packaging license MIT, PDFium BSD-style, bundled constituent
  notices include MIT, Apache-2.0/LLVM exceptions, BSD-style, ICU/Unicode,
  FreeType and other permissive notices. The script copies the complete original
  LICENSE, all third-party notices (including Rust standard-library HTML),
  args.gn, VERSION and revinfo.json into the APK and a separate notice archive,
  and checks every file byte-for-byte. No MuPDF, AGPL code, platform PdfRenderer,
  V8 or XFA is linked. No script execution, interactive PDF forms or PDF editing.
- Android PDFium library is 6,732,416 bytes; ELF LOAD segments aligned to 16 KiB,
  requires Android system libc/libdl/libm, no separate C++ runtime dependency.
  Candidate APK ZIP alignment verified for standard 4 KiB page devices;
  full 16 KiB page Android installation compatibility is unverified.

## Implementation

The original document picker and native Leaf shell route valid PDF magic to
a private JNI wrapper. One current PDFium page is cached; native calls are
serialized across activities by a Java lock. The continuous canvas viewport
requests only visible 256-pixel RGBA tiles, with a 6 MiB raster cache and at most
eight pending tile jobs. Resolution is reduced only as necessary to keep the
visible raster below its cache budget on large screens. Page geometry preserves
aspect ratio. Page jump, swipe, pinch and fit width are available. Search scans
the PDF text layer in eight-page batches so render jobs can interleave, supports
case-insensitive queries and navigate-to-matching-page. It caps per-page hits;
search errors and partial results are labeled. No OCR, exact match highlight,
text selection, interactive forms, encryption unlock or annotation editing yet.
PDFs with over 10,000 pages or extreme invalid dimensions are explicitly rejected.
The output tile/cache budget is not a guarantee of the decoder's total resident
memory; a whole embedded raster may still be decoded internally.

## Run the host core tests

```sh
bash experiments/pdfium/fetch.sh host toolchain/pdfium-host
PDFIUM="$PWD/toolchain/pdfium-host"
cc -O2 -fPIC -shared -Wall -Wextra -Werror -I "$PDFIUM/include" \
  experiments/pdfium/leaf_pdf.c -L "$PDFIUM/lib" -lpdfium \
  -Wl,-rpath,"$PDFIUM/lib" -o /tmp/libleafpdfhost.so
curl -fL 'https://essp.larc.nasa.gov/EVI-5/pdf_files/NASA-SP-2016-6105-Rev2.pdf' -o /tmp/nasa-se-handbook.pdf
echo 'f464a17e43d0078668be7550dff1045d02b2dbfd962a85b31323137e0a489fb1  /tmp/nasa-se-handbook.pdf' | sha256sum -c
python3 experiments/pdfium/host_test.py /tmp/libleafpdfhost.so /tmp/nasa-se-handbook.pdf
python3 experiments/pdfium/host_stress_test.py /tmp/libleafpdfhost.so /tmp/4k-fixture.pdf
```

The actual NASA Systems Engineering Handbook, SP-2016-6105 Rev 2,
356 pages, 4,210,670 bytes, is a [public-use-permitted NASA document](https://ntrs.nasa.gov/search.jsp?R=20170001761).
It is downloaded separately, not committed or bundled. The 4K stress fixture is
synthetic colored imagery, generated in a separate process, not claimed as real
document fidelity.

### Measured host results (Linux x64; 2026-12-31)

- PDF load 1.48 ms; 5 sampled single 512² renders 4.64–47.04 ms.
- Direct render versus assembled four 256² tiles differed by 5, 258, 104,
  345 and 150 pixels respectively out of 262,144 (<0.132% maximum).
  This is a numerical raster comparison, not a visual fidelity claim against
  another rendering engine. A highly zoomed 4096 × 5300 virtual page also rendered
  a bounded visible 256² tile.
- "systems engineering": 611 occurrences, all 356 pages (includes repeated title
  headers/footers); 3.606 s in the logged run. Earlier run: 600 ms under different
  concurrent load; timings not directly comparable.
- "configuration management": 69 occurrences in 45 pages, 663.55 ms.
  Unique absent token: zero hits across all pages.
- Peak Python + PDFium process RSS 30,180 KiB for the real PDF test.
- Synthetic 3840 × 2160 RGB image: three unique expected RGBA colors verified,
  262,144 bytes for each output tile, 103.56 ms cold and 1.45/0.37 ms warm reads;
  peak reader-process RSS 39,944 KiB excluding fixture generation.
- 48 geometry/visible cache assertions passed across 720p, 1080p, 1440p,
  landscape, extreme aspect and zoom cases. Existing 26 synthetic XLSX search
  checks and Office/DTD suites passed; Blood VM 4/4 tests passed.

## Build the candidate

```sh
bash scripts/fetch-toolchain.sh
bash scripts/build-pdfium-qa.sh
```

The existing checksum-pinned SDK30, build-tools34, NDK r27c, ECJ and Blood
toolchain is used. The script never invokes the release signing workflow.
It verifies the separate package name, ARM64 native entries, absence of
app permissions, ZIP alignment, the exact PDFium library and every notice byte.
The unsigned artifact is in `dist/pdfium-qa/` together with SHA-256,
size, APK badging and the separate notice archive.

### Exact built size and release gate

- Built on Linux with Android API30 Java compilation, D8, native ARM64 cross-compile,
  all source-model gates and packaging gates passed.
- Unsigned QA APK: **9,976,819 bytes**. Native libraries total 6,805,128 bytes,
  stored uncompressed, manifest extractNativeLibs=false. No permissions.
- A separately signed disposable QA-only APK verified by apksigner (v3) and
  zipalign -p -c: **9,990,714 bytes**, SHA-256
  `37e0b4b18cc50c235c64ae992be95bdec7fbbc852b4464bf64c83e823695e7de`.
  Certificate subject CN=Leaf PDF QA only. Do not use this disposable certificate
  or package as a production release. The test key was not retained.
- Signed APK file is 9,286 bytes below 10,000,000 decimal bytes. This does **not**
  establish installed footprint under 10 MB; Android ART compilation, OS metadata,
  application data and caches add to the APK size.

Physical Android handset was subsequently tested (see results below).
Before promotion: install the distinct candidate only; verify Settings -> App info
-> Storage app size/data/cache before and after opening the NASA PDF, repeated
zoom/scroll/page jumps, sparse query matches, absent query, corrupted/encrypted
input and Office regressions. Measure process memory with adb dumpsys meminfo
and responsiveness on the actual Android 11 handset. Inspect real UI captures,
test text search navigation and lifecycle/reopen while a search is running.
No production signature, tag, release or app overwrite until device results and
the installed-size target are verified. If installed size exceeds 10 MB, optimize
the native build/packaging without dropping license notices or Office fidelity.

## Physical Android QA results

Actual OPPO A16e CPH2421, Android 11, arm64-v8a, 720 × 1600. The exact disposable-signed QA APK above was installed independently. The NASA fixture was SHA-256 verified and opened through the normal ACTION_VIEW content-URI path using a separate permission-free, fixture-only provider with a scoped read grant. The helper was removed after the test; this was not a synthetic rendering harness.

- Cold Activity launch: 2.137 s (not a time-to-first-render benchmark). The cover and table-of-contents rendered correctly, 356 pages recognized.
- `configuration management`: **69 hits on 45 pages**, matching the host count; next-match navigation moved page 4 to page 6. Unique absent query returned “No text-layer matches. Scanned images require OCR.”
- Vertical scrolling advanced from page 6 to page 7 with successive pages visible. Pinch zoom was not verified; a double-tap did not visibly enlarge the page. The fit control returned to page-fit position.
- Post-search process snapshot: 60,624 KiB PSS, 140,882 KiB RSS and 5,798 KiB swap PSS. After scrolling: 75,611 KiB PSS, 154,283 KiB RSS and 8,009 KiB swap PSS. These are point-in-time samples, not peaks or controlled competitor measurements.
- Android Settings before opening: 10.0 MB app/total, zero data/cache. Installed code directory `du`: 9,779 KiB (10,013,696 decimal bytes, excluding inaccessible ART/OAT), therefore already above a strict 10,000,000-byte limit.
- While the document was open: **14.2 MB total**, 10.0 MB app, 4 KB data, 4.1 MB cache. On normal document close: **10.1 MB total**, 10.0 MB app, 4 KB data, 132 KB cache. The temporary input copy was removed on close, but full-document staging causes storage to scale with the open PDF.
- Result: PDF render/search/scroll PASS; strict installed and in-use storage budget FAIL; pinch, long-document Android stress, corrupt/encrypted Android UI and full Office regression pending. Do not promote to production. The next candidate must avoid staging seekable content, provide a bounded fallback for non-seekable content, and reduce the native+Office installed footprint with full notices retained.

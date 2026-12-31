# Leaf PDFium granted-descriptor QA candidate 0.18.0-pdfiumqa.2

This is a separate test application ID `org.leafreader.pdfcandidatefd`. It does not replace the Office release.

## Fix
Incoming seekable regular-file descriptors granted by the content provider are duplicated using F_DUPFD_CLOEXEC. PDFium uses FPDF_LoadCustomDocument and bounded positioned reads; no /proc/self/fd path reopening, permission bypass, or document staging for seekable PDFs. The original PFD closes immediately after native duplication. The native document owns the duplicate until FPDF_CloseDocument completes. Bounds, offset overflow, short reads, EINTR, EOF and I/O failures are handled. Nonseekable/unknown-length input follows the existing bounded temporary import (up to 256 MiB); the copy is removed on document close. Office behavior remains intact. Underlying PDFium binary and all constituent notices are unchanged.

## Test results (2026-12-31)
- Host real NASA 356-page fixture SHA-256 f464a17e43d0078668be7550dff1045d02b2dbfd962a85b31323137e0a489fb1: five identical raster tiles compared with path-open, identical search counts across all 356 pages, 69 occurrences on 45 pages, absent query zero. Original descriptor offset unchanged and native duplicate works after original closes; also succeeds after fixture pathname is unlinked. 32 partial-search/close/reopen cycles: zero descriptor leaks. Pipe, invalid FD, corrupt input rejected by FD path. Positioned-read fault injection passed (EINTR, short-read, range/overflow, shared position, null, EOF, EIO, truncation). Bounded input copy 7/7 checks, existing model/Office/DTD suites and 48 viewport checks passed; Blood 4/4.
- Android API30 compilation, native ARM64 link and strip, D8, ZIP alignment, signature and all notice bytes verified.
- Lossless recompression with Zopfli 0.4.0 reduced unsigned APK from 9,976,819 to 9,849,843 bytes aligned. Exact disposable signed APK 9,863,738 bytes, SHA256 22d42c090329f7055fc26bdf804fdca9797c9c049eb5a833f0ab07a3df50e230 (126,976 fewer bytes than QA .1). Every original archive entry (including fonts and notices) was verified byte-identical after decompression. No production signing key used. The disposable key was deleted.
- Real Android 11 OPPO A16e (CPH2421): separate test provider granted the same licensed NASA fixture in seekable and nonseekable pipe modes to the actual app ACTION_VIEW entry point. The seekable PDF rendered cover and recognized 356 pages. Search produced the expected **69 hits / 45 pages**. Settings while open: 9.9 MB app, 10.0 MB total (4 KB data, 132 KB cache) versus QA .1 14.2 MB total. Installed code directory 9,655 KiB (9,886,720 bytes, excluding inaccessible ART/OAT); previous 9,779 KiB. Full source copy no longer created for the seekable provider. Post-search snapshot 64,120 KiB PSS, 152,507 KiB RSS, 365 KiB swap PSS, not a peak/controlled benchmark.
- Nonseekable pipe cold open/render passed. Settings while open: 14.0 MB total, 4.1 MB cache; after normal close: 10.0 MB total, 132 KB cache. Temporary input removed. A warm external reopen attempted once returned to home instead of opening the second fixture; needs lifecycle investigation/regression. Pinch zoom, large document Android stress and full device Office fidelity remain pending. The initial fresh-storage screenshot incorrectly showed the old package and is excluded.
- Owner permits ~14 MB footprint, so strict <10,000,000-byte total is no longer a release blocker. Nonetheless the measured total is rounded 10.0 MB for seekable input and unseekable fallback scales with input size; do not claim strict <10 MB or bounded app-total bytes for every document.
- QA .1, QA .2 and both fixture helpers verified absent after uninstall; exact publicly downloadable fixture removed after matching SHA. Stable app data untouched.

## Reproducible tests
```sh
bash experiments/pdfium/fetch.sh host toolchain/pdfium-host
curl -fL 'https://essp.larc.nasa.gov/EVI-5/pdf_files/NASA-SP-2016-6105-Rev2.pdf' -o toolchain/nasa.pdf
echo 'f464a17e43d0078668be7550dff1045d02b2dbfd962a85b31323137e0a489fb1  toolchain/nasa.pdf' | sha256sum -c
PDFIUM="$PWD/toolchain/pdfium-host"
mkdir -p build/fd-test
cc -O2 -fPIC -shared -Wall -Wextra -Werror -I "$PDFIUM/include" experiments/pdfium/leaf_pdf.c -L "$PDFIUM/lib" -lpdfium -Wl,-rpath,"$PDFIUM/lib" -o build/fd-test/libleafpdfhost.so
cc -O2 -Wall -Wextra -Werror -I "$PDFIUM/include" -I experiments/pdfium experiments/pdfium/fd_read_test.c experiments/pdfium/leaf_pdf.c -L "$PDFIUM/lib" -lpdfium -Wl,-rpath,"$PDFIUM/lib" -Wl,--wrap=pread -o build/fd-test/fd_read_test
build/fd-test/fd_read_test
python3 experiments/pdfium/fd_test.py "$PWD/build/fd-test/libleafpdfhost.so" toolchain/nasa.pdf
bash scripts/fetch-toolchain.sh
bash scripts/build-pdfium-qa.sh
python3 -m pip install --no-deps --target toolchain/zopfli zopfli==0.4.0
PYTHONPATH="$PWD/toolchain/zopfli" python3 tools/recompress-qa-apk.py build/pdf-unaligned.apk build/pdf-recompressed.apk
toolchain/release/sdk/android-14/zipalign -f -p 4 build/pdf-recompressed.apk dist/pdfium-qa/Leaf-0.18.0-pdfiumqa.2-arm64-v8a-lossless-unsigned.apk
```

## Native size investigation

At pinned [PDFium revision 2be387a](https://pdfium.googlesource.com/pdfium/+/2be387ab2df44893ceeafda0a692c20c48bad941/pdfium.gni), Rust and Rust CXX are mandatory; disabling them is not viable. [Upstream defaults](https://pdfium.googlesource.com/pdfium/+/2be387ab2df44893ceeafda0a692c20c48bad941/build_overrides/pdfium.gni) already use AGG with FreeType, disable Skia, Fontations, Rust BMP/JPEG. The 6.73 MB ARM64 binary has roughly 3.91 MB text, 2.10 MB rodata, and ~0.57 MB unwind metadata; manual section stripping would be unsafe. Lossless TTC pooling of all 12 original fonts saved only 17,577 raw-Deflate compressed bytes; rejected to avoid changing font access/fidelity and unnecessary runtime behavior. Retained all original font bytes and used lossless Deflate optimization instead. No untested source-built minimal engine or altered native binary is claimed.

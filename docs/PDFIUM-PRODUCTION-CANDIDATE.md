# Leaf 0.18.0-rc.1 production-format candidate (unpublished)

Candidate branch `qa/pdfium-production`, package `org.leafreader.office`, version code 180003. It is intentionally not tagged, merged, or released. The still-published stable APK is v0.17.0-office.2 (version 170002). The new branch retains the independently tested granted-FD PDF engine, no licensing change, native Office, and all original font and notice bytes. The owner explicitly relaxed the 10 MB target; approximately 14 MB is acceptable, so functionality and compatibility take priority.

## Lifecycle and interaction fixes

- Single-task reader Activity routes a new valid local ACTION_VIEW URI to the existing reader instead of creating overlapping activities that could conflict over the input-copy cache. Initial and new intents share URI validation; restoring a saved home state no longer reopens stale view intents. Deferred worker close/open uses generation counters as before.
- Pinch cancels the tap/fling recognizer and reserves the complete multi-pointer sequence until final pointer up; double-tap zoom is owned by the GestureDetector (quick-scale disabled). Focal math is extracted for JVM tests. Explicit Zoom in, Zoom out and Fit width menu controls are available regardless of pinch gesture precision.
- Native code uses 16 KiB ELF LOAD alignment and APK ZIP alignment, including the pre-existing CSV JNI wrapper that previously had only 4 KiB LOAD alignment. A new static verifier checks each shared library's ELF program headers and ZIP local payload offset. Static alignment does not imply tested runtime compatibility on 16 KiB hardware.
- PDF backend enablement is manifest-metadata gated, not an application ID hardcode. Original Office-only build remains without the PDF feature flag. Candidate package is ARM64 only, Android API28+; no permission requests; no new script execution or network access.

## Tests and release gates

Prior physical Android 11 QA of the isolated .2 build verified actual granted-FD seekable PDF render and 69/45 search, nonseekable fallback render and cache cleanup, no stable replacement. See [PDFIUM-FD-QA.md](PDFIUM-FD-QA.md). The production-format change adds lifecycle/interaction/alignment code; the exact candidate is **not yet handset-verified**. The prior warm external-open attempt failed once; this code is a targeted fix, not a demonstrated handset pass. Pinch zoom remains unverified on a real device; a host focal/viewport test is not a substitute.

Host input route 7/7, focal/viewport/cache 58 assertions, bounded-copy 7/7. The pinned real NASA host FD regression covers 356 pages, exact search parity, five byte-identical raster tiles, 32 close/reopen cycles, short-read/EINTR/EOF/range fault injection and no descriptor leak. The complete model/Office/DTD and Blood suites remain part of the candidate build.

Rebuild locally on a Linux x64 host:
```sh
bash scripts/test-pdfium-fd.sh
bash scripts/fetch-toolchain.sh
python3 -m pip install --no-deps --require-hashes --only-binary=:all: --target toolchain/zopfli -r requirements-pdfium-qa.txt
PYTHONPATH="$PWD/toolchain/zopfli" LEAF_PDF_PRODUCTION=1 LEAF_RECOMPRESS_APK=1 bash scripts/build-pdfium-qa.sh
```

Signing is intentionally restricted to GitHub Actions on the production-candidate branch using the existing repository release key; output is a workflow artifact only. The public stable release APK SHA-256 dc980eef205ca61aafc170398ad8f8b6427ac52167864095b983ccf7bc8dfec4 was independently downloaded and its signer verified as:

```
CN=Leaf Reader, O=Leaf Reader
SHA-256 certificate d78cb7dc4f3f0450fd46e8f7af462017a3be7a2efad488f305429d32fb125bae
```

CI refuses missing signing credentials, a non-matching certificate, package/version mismatch, or alignment failure. No new release key, no release tag, no GitHub release on this workflow. The disposable QA certificate was verified to differ from the stable cert and cannot be considered an update-compatible signer.

### Next authorized handset verification (not performed in current pass)

Build the fixture-only helper from source using `bash tests/android-fixture/build.sh toolchain/nasa.pdf`. Do not touch stable/production user data without authorization. For an explicitly approved test candidate installed on the device, start the helper with:
```sh
adb shell am start -W -n org.leafreader.qafixturefd/.OpenFixture --es target org.leafreader.office
# Keep Leaf running, reset only helper, and request a different URI using normal read grant:
adb shell am force-stop org.leafreader.qafixturefd
adb shell am start -W -n org.leafreader.qafixturefd/.OpenFixture --es target org.leafreader.office --ez pipe true
```
For the separate QA package, substitute target `org.leafreader.pdfcandidatefd`. Confirm second PDF filename, first page render and 356-page count; verify search cancellation/reopen, real two-finger pinch, explicit zoom controls, fit width, page jump, scroll, repeated open/close, corrupt/encrypted UI, Office fixtures and final Settings storage. Inspect both positive and absent search. Do not present any as passed until observed. Remove only the test helper and synthetic fixture artifacts afterward; do not remove a user's existing stable app/data.

Release remains blocked until exact signed candidate passes warm reopen, pinch/zoom, and physical regression of critical features; then explicitly approve promotion and use the same verified certificate.

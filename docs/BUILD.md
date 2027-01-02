# Build Leaf

Linux x86-64, Java 21, Python 3, Bash, Git, unzip and curl. The current build pins Android 11 SDK, build-tools 34, NDK r27c, ECJ 3.40.0, Blood 0.0.23, and PDFium chromium/8244. The current toolchain and PDFium archives are checksum-verified; this is not yet an all-source reproducible F-Droid build.

## PDF + Office (the current public 0.18.2 format)

```sh
bash scripts/fetch-toolchain.sh
python3 -m pip install --no-deps --require-hashes --only-binary=:all: --target toolchain/zopfli -r requirements-pdfium-qa.txt
PYTHONPATH="$PWD/toolchain/zopfli" LEAF_PDF_PRODUCTION=1 LEAF_RECOMPRESS_APK=1 bash scripts/build-pdfium-qa.sh
```

The output is an **unsigned** production-format ARM64 APK in `dist/pdfium-candidate/`, not a publishable release. Always start from a clean checkout. The build runs Office/native and PDF viewport regression checks; `scripts/test-pdfium-fd.sh` adds the pinned host descriptor/render test. Public releases are signed only with the existing persistent release key by the candidate release flow. The v0.18.2 tag matches the verified signed candidate from [CI run 53146687309](https://github.com/rajofearth/leaf/actions/runs/53146687309); do not substitute a local test key or rebuild and relabel an already published release.

## Office-only development build

```sh
bash scripts/fetch-toolchain.sh
bash scripts/build-office.sh
```

This older development path still intentionally excludes PDF; its native payload contains only Leaf's two CSV libraries. The output is in `dist/`. Ordinary `main`/PR CI currently exercises this path, while the independent PDF candidate workflow gates the PDF + Office build. The next public release needs explicit PDF candidate validation and review of the older auto-tag release workflow before any new tag is made.

## Distribution and dependencies

See [F-Droid preflight](https://github.com/rajofearth/leaf/blob/64d73845f991c626d5a33892af358c6329a4d756/docs/FDROID-PREFLIGHT.md) for the remaining source-build and reproducibility gates. No change to the existing package ID, signer or release tag is required for these preflight checks. Blood upstream source: [v0.0.23 commit](https://github.com/anomalyco/blood/tree/f3fc22cb0beab5bef698feaf274a7d472deb61af). Original MIT and third-party licenses are retained. PDFium supplies its own notices. F-Droid acceptance is unverified.

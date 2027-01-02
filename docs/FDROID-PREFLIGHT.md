# F-Droid source-build preflight

**Status: packaging preflight passed; full source rebuild and inclusion are not ready.** Leaf's GitHub 0.18.2 release remains available and unchanged. Do not re-tag or ask existing users to reinstall.

## Evidence from the released APK (2027-01-02)

The [public APK](https://github.com/rajofearth/leaf/releases/download/v0.18.2/Leaf-0.18.2-arm64-v8a.apk) was independently downloaded and compared byte-for-byte with the signed candidate from [CI run 53146687309](https://github.com/rajofearth/leaf/actions/runs/53146687309), source commit `5ddd172beaa863fdd46b1dc01cc7897911c0162c`. CI artifact 18404044479's SHA-256 was `8405f8394e6714adf534705d6585d082c9f10da6fb9b2630817f3087ddb349b3`; all internal checksum entries verified.

| Gate | Observed |
|---|---|
| Signed APK | 9,914,244 bytes; SHA-256 `9e29efcaab814f37743eb267cee0a002248ca06a20db095b97b15d740fe83c5c` |
| Package | `org.leafreader.office`, version 0.18.2 / code 180006, ARM64, min API 28, target 34 (CI badging) |
| Permission | No `uses-permission` in CI permission output |
| Signature | CI apksigner reported a valid v3 signature, one RSA 3072-bit signer; cert `d78cb7dc4f3f0450fd46e8f7af462017a3be7a2efad488f305429d32fb125bae` |
| Native payload | Four stored ARM64 libraries, 6,806,680 bytes collectively; all passed existing ELF and ZIP 16 KiB alignment verification |
| Notices | 32 license/notice paths; CI compared embedded PDFium notice bytes with the supplied archive |
| Reproducibility gap | 65 of 73 ZIP entries used the fixed 1980 timestamp; eight retained real build/archive times (including all four native libs). v3 signs these bytes, so copying current source files into the same archive is not sufficient. |

Runtime compatibility on 16 KiB devices is not implied by static ZIP/ELF alignment. The public release notes confirm the signed in-place upgrade, real Android 11 PDF pinch and DOCX smoke; this preflight did not rerun handset tests.

## Dependency locks and unresolved build provenance

F-Droid's [inclusion rules](https://f-droid.org/docs/Inclusion_Policy/) primarily require source-built application dependencies or approved freely licensed sources; there can be exceptions for particular build tools, not blanket approval for arbitrary native prebuilt libraries. Its [reproducible-build documentation](https://f-droid.org/docs/Reproducible_Builds/) explains preserving upstream APK signatures through verification. The accepted [MJ PDF 6104 build](https://monitor.f-droid.org/builds/log/com.gitlab.mudlej.MjPdfReader/6104) is a concrete precedent for a PDFium source build with pinned depot_tools, source revision, GN and Ninja; its selected PDFium and NDK versions differ from Leaf's. Do not copy its build files or assume that its approval transfers to Leaf.

| Input | Existing route | Source-build gate |
|---|---|---|
| PDFium 162.0.8244.0 | [bblanchon archive](https://github.com/bblanchon/pdfium-binaries/releases/tag/chromium%2F8244), SHA-256 `96d482a85ab289643cc9ca611ac29087f0148857928ac3642d22d00bd70d0446`; bundled `.so` is not compiled by Leaf | Rebuild `libpdfium.so` from exact [PDFium revision](https://pdfium.googlesource.com/pdfium/+/2be387ab2df44893ceeafda0a692c20c48bad941) with source dependency lock, ARM64, non-V8/non-XFA, full notices. |
| Blood 0.0.23 | [MIT compiler source](https://github.com/anomalyco/blood/tree/f3fc22cb0beab5bef698feaf274a7d472deb61af) and pinned Linux x86-64 tarball SHA-256 `22bc7b4896607dfc0d69dab91db54416b94367b81646e77d12054f682866ec9a` | Self-hosting compiler requires bootstrap review. Upstream [seed lock](https://github.com/anomalyco/blood/blob/f3fc22cb0beab5bef698feaf274a7d472deb61af/.github/release/seed.json) pins v0.0.22, Linux x86-64 SHA-256 `f2189452575967f00d754e8a9c67dc6a915f9d8e8110b65514dcf52547e20b7b`. Upstream [Linux source release script](https://github.com/anomalyco/blood/blob/f3fc22cb0beab5bef698feaf274a7d472deb61af/tools/build-linux-compiler-release.sh) builds with a seed, Clang and controlled sysroot. Follow documented stages and separately resolve the original bootstrap trust root or reviewer-approved compiler exception. |
| Android SDK/NDK | SDK 30 r03, build-tools 34, NDK r27c, exact checksums in `scripts/fetch-toolchain.sh`; SDK/NDK used for Leaf JNI and Java | Use official permitted SDK distribution or F-Droid-managed equivalents with same versions. PDFium's own dependency lock uses Chromium toolchain fetches; audit these separately. |
| ECJ / Python Zopfli | ECJ 3.40.0 from Maven Central; Zopfli 0.4.0 hash-pinned Linux wheel (build only) | Prefer Debian-packaged approved equivalents when byte-compatible; confirm ECJ/SDK/NDK/Zopfli licensing and versions. Do not silently change toolchains. The F-Droid build recipe must also audit all native and font notices. |

The APK supplied `args.gn`, `revinfo.json` and `VERSION` are preserved byte-for-byte in [`experiments/pdfium/source-lock`](../experiments/pdfium/source-lock/). The pinned depot_tools revision is `881ff4938c26c8932052db90070dc5af6f1924bd`; the lock includes Git revisions plus pinned CIPD/Google Storage toolchain packages. `enable_rust = true` is part of the actual released configuration, not an optional assumption. Those toolchain origins (including Chromium's Clang/Rust artifacts) still require review. An alternate non-Rust configuration is a new candidate, not the existing binary.

## Bounded packaging check (implemented)

The historical build uses Python `ZipFile.write()` for DEX/native files, which records filesystem metadata. `tools/reproducible-apk.py` adds a candidate-only deterministic archive stage with stable order, entry timestamps, permissions, and compression. Existing default release assembly is unchanged. `LEAF_REPRODUCIBLE_ZIP=1` in `scripts/build-pdfium-qa.sh` enables the new stage before the existing Zopfli recompression and zipalign steps, for a **future** unsigned candidate. It does not fix native compiler output, embedded timestamps/build paths, source dependency provenance, or the signing block. The opt-in stage has only been tested in isolation, not in a full Android build.

Run these small offline checks with Python 3.11+:

```sh
python3 tests/test-reproducible-apk.py
python3 tools/reproducible-apk.py audit /path/to/Leaf-0.18.2-arm64-v8a.apk \
  --expected-sha256 9e29efcaab814f37743eb267cee0a002248ca06a20db095b97b15d740fe83c5c
python3 tests/test-reproducible-apk.py --reference /path/to/Leaf-0.18.2-arm64-v8a.apk
```

Six tests passed: identical archive bytes from independent staging directories despite different input order, file timestamps and permissions; changed content flagged; metadata-only drift flagged; unexpected native input in resource APK rejected; existing output protected; and a second repeatability check using the 73 real public release entry bytes as a fixed corpus. Fixed-corpus unsigned, unaligned packaging SHA-256: `0ece7d80674df11ff2e66b78ac9a6fad9f552b74f2797682b6acf5d750ff51a2` (same Python 3.12 environment). This proves only the assembly step, **not** two source builds, full recompression alignment, a runnable updated APK or reproduction of the existing v3 signature. The historical APK correctly fails the optional `--require-canonical` gate.

`compare` returns failure for any difference in the two supplied unsigned APK byte streams, even if their decompressed payload hashes equal. `audit` is read-only, verifies expected entry types and source lock bytes, and does not verify a signing certificate. Use the Android build-tools and F-Droid verification tooling for signature checks.

## Next independent source-build pilot

1. Use a clean Linux x86-64 builder with adequate disk and memory, not a user's phone/laptop. Stage only the exact pinned PDFium revision and dependencies. Verify every Git revision and toolchain package against the archived `revinfo.json`. Keep `DEPOT_TOOLS_UPDATE=0`; restrict jobs (e.g. `-j2`). Generate GN using the recorded args and build the PDFium shared library with Ninja. Compare exports, ARM64 ELF alignment, native size and license manifest against the existing artifact. Do not bypass provenance by silently falling back to the third-party archive. `gn gen` and `ninja ... pdfium` are the proven general approach, not a completed Leaf build recipe; Leaf's shared-library wrapper and flags must be tested on its pinned revision.
2. Build Blood 0.0.23 from the pinned upstream source and bootstrap seed under its own reviewed build environment. Verify source provenance, `blood --version`, regenerated std-store and `blood test --engine vm`. Document any approved seed exception. Leaf's existing staging scripts unconditionally fetch the binary dependencies; isolate a source-staged input path (no prebuilt application-library fallback) before a final build recipe.
3. Build twice from independent clean source checkouts with pinned toolchains and deterministic ZIP stage enabled. Record build metadata, compare the resulting unsigned APKs by raw SHA-256 (`python3 tools/reproducible-apk.py compare A.apk B.apk`), verify the existing 16 KiB gate, no permissions, ABI/package/version, all notices, APK-size target, PDF/Office host suites and then physical smoke (PDF zoom, open/search, DOCX, upgrade). Use a temporary or hosted builder only; the currently shared cloud environment is unsuitable for parallel PDFium and Blood compiles (upstream Blood release script alone budgets ~8 GiB at two jobs). No source compiler build was launched during this audit.
4. With matching independently rebuilt unsigned bytes, run trusted F-Droid verification e.g. `apksigcopier compare --unsigned signed.apk rebuilt-unsigned.apk` with `apksigner`. Verify the expected signer and same version/package. Historical 0.18.2 ZIP metadata differs by design from the new canonical stage, so do not relabel it or expect signature copying to succeed. A new release candidate with an incremented version code may be required; its existing-release-key signature must be made reproducible before asking F-Droid to publish upstream-signed binaries (`AllowedAPKSigningKeys` and `Binaries`/`binary` recipe fields). Do not handle private signing keys for preflight. F-Droid's own signing key alone would not update an existing GitHub installation in place.
5. Check the policy's public-development history/user adoption criteria (normally six months of active public work, with specific exceptions), maintainability, application ID uniqueness and all upstream licensing. Fastlane text/changelog and real prior-QA screenshot assets are staged now; refresh screenshots from the actual production candidate before listing, with the [existing OGL attribution](screenshots/README.md). Add source recipe metadata only after source and signer verification, and seek review rather than claiming eligibility. No submission, public release or signer/ID change has occurred.

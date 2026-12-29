# Reproduce and release

Linux x86-64, Java 21, Python 3, Bash, Git, unzip and curl. The official pinned Android 11 SDK/build-tools 34, NDK r27c, ECJ 3.40.0 and Blood 0.0.23 compiler archives are individually checksum-verified.

```sh
bash scripts/fetch-toolchain.sh
bash scripts/build-office.sh
```

Host regression checks use generated Office fixtures. Native Blood compiler tests run before native ARM64 compile. The Android APK is assembled from sources and verified to contain only the two Leaf CSV native libraries; no PDF engine. Build artifacts, source archive and SHA256SUMS are in dist/. Native handset QA of this exact Office-only package is separate.

GitHub Actions builds every main push and PR. For a release update version.properties (monotonically increasing VERSION_CODE), release notes, commit, then push matching annotated tag, e.g. v0.17.0-office.1. The release workflow publishes APK, source and checksums. Signing requires dedicated persistent PKCS12 key alias leaf-release, repository Actions secrets LEAF_RELEASE_KEY_B64 and LEAF_RELEASE_PASSWORD. Without both secrets the workflow publishes explicitly non-installable unsigned preview; never substitutes an ephemeral key. Keep key/backup privately outside Git. F-Droid acceptance unverified.

Blood upstream source: [v0.0.23](https://github.com/anomalyco/blood/tree/f3fc22cb0beab5bef698feaf274a7d472deb61af). Original MIT-licensed source and third-party licenses retained. Private historical combined-engine experiment stays outside this public repository; this is a scoped retrospective Office-only source snapshot, not a reconstruction of the entire private Git object history.

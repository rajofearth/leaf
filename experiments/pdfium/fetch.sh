#!/usr/bin/env bash
# Immutable, checksum-pinned non-V8/non-XFA PDFium builds; never committed as application source.
set -euo pipefail
kind=${1:?host or android}; dest=${2:?destination}
case "$kind" in
  host) artifact=pdfium-linux-x64.tgz; sha=ad5d71bf468039425f6022ddcb1e4e30059dba4f5b72c65a22cd1f9b4d9aff44 ;;
  android) artifact=pdfium-android-arm64.tgz; sha=96d482a85ab289643cc9ca611ac29087f0148857928ac3642d22d00bd70d0446 ;;
  *) exit 2 ;;
esac
mkdir -p "$dest"
archive="$dest/$artifact"
if ! printf '%s  %s\n' "$sha" "$archive" | sha256sum -c --status; then
  curl -fL --retry 2 "https://github.com/bblanchon/pdfium-binaries/releases/download/chromium%2F8244/$artifact" -o "$archive.part"
  printf '%s  %s\n' "$sha" "$archive.part" | sha256sum -c
  mv "$archive.part" "$archive"
fi
printf '%s  %s\n' "$sha" "$archive" | sha256sum -c
tar -xzf "$archive" -C "$dest"
grep -Fx 'pdf_enable_v8 = false' "$dest/args.gn"
grep -Fx 'pdf_enable_xfa = false' "$dest/args.gn"
test -f "$dest/LICENSE" && test -d "$dest/licenses"

## Leaf 0.18.0

A native, offline, read-only Android document viewer for PDF and Office formats.

- Native PDFium reader with direct seekable descriptor access, bounded fallback for nonseekable document providers, paginated continuous scrolling, viewport tile caching, search, fit and zoom.
- Minimal native reader chrome: remove the persistent bottom bar in PDF, Word and presentations; tap to hide or reveal the top controls; scroll immersively; jump to a page or slide. Actual Material vector icons, system typography and accessible control targets.
- Android 12+ system-generated dynamic tonal palette; Android 11 and older use only system wallpaper color metadata, with a grayscale fallback. No wallpaper image access, storage permission, internet permission or new app permissions.
- XLSX chart drawing remains clipped to its anchor. Missing internal chart caches can be read from bounded local worksheet references without executing formulas or following external links.
- ARM64, Android 9+ (API 28), target API 34; stable signing certificate retained, versionCode 180004.

### Verification

GitHub Actions [signed build 52978916626](https://github.com/rajofearth/leaf/actions/runs/52978916626) passed native FD, Office/DTD, viewport, chart-cache, input routing, accessibility-aware chrome, color contrast, and Blood host checks. The exact signed APK was installed on an OPPO CPH2421 (Android 11), with its on-device base APK hash verified. On that phone, the wallpaper-derived chrome, tap reveal, auto-hide, PDF scroll, two-finger pinch, search (20 matches across 16 pages for “aerospace” in a public 356-page NASA PDF), page 179 jump, warm seekable/nonseekable provider reopening, DOCX/PPTX continuous scrolling, XLSX cells and recovered chart (1180 and 400), and second worksheet (780) passed in the same running app process. Post-use Android Settings reported **10.1 MB total, 10.0 MB app, 4 KB data, 136 KB cache**. This is a device observation, not a universal installed-size guarantee.

The tested APK is **9,914,244 bytes**, SHA-256:

`6a5cfefa6a715fb4bab686bd9991397339dcd9c8940e4f7b12072e81cc186adc`

Source commit: [584ae9034c7c55b3bab92da5ff520c6fe71d979f](https://github.com/rajofearth/leaf/commit/584ae9034c7c55b3bab92da5ff520c6fe71d979f). The release contains the exact signed artifact tested on the phone, not a rebuilt APK. See bundled PDFium and Material Icons notices and checksum file.

### Scope

Leaf is a compact viewer rather than a complete Office editor. Complex Office documents and charts can differ from desktop Office; not all spreadsheet formulas or drawing types are evaluated. Android 12+ system color behavior has host/source-level verification but was not physically tested on the Android 11 handset. ARM64 only. The earlier Office-only release remains available.

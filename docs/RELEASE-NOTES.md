# Leaf 0.18.1

A source-first Word reader polish update for the native Android app.

- Word, PDF and the other document readers now reserve space for visible
  controls, so the title and first lines are never covered. Swipe to read
  fullscreen; tap to show the controls again.
- Word's Cambria body text now uses the already-bundled Liberation Serif
  substitute rather than a device-dependent generic font. No new font payload.
- Approximate reflow mode preserves explicit run/text and highlight colors and
  available cell fills instead of inventing a green table-header treatment.
- No new permissions, network dependency or native engine; PDFium stays enabled.

The isolated Android QA build passed real-device opening of the 30-page
comparison document and the two-page synthetic mixed-font/color/table/image
fixture, with title visible on first open, page breaks, and PDF chrome taps.
Word layout remains approximate; complex documents and substituted font metrics
can differ from Word or LibreOffice. Production-format signature and physical
upgrade verification are required before publishing the exact signed candidate.

ARM64 Android API 28+, package org.leafreader.office. Release certificate
SHA-256 d78cb7dc4f3f0450fd46e8f7af462017a3be7a2efad488f305429d32fb125bae.

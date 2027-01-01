# Leaf 0.18.2

A responsive PDF pinch-zoom update for the native Android app.

- Previously cached PDF imagery stays visible and correctly positioned throughout
  pinch zoom instead of disappearing while fresh raster tiles are rendered.
- Bounded low-resolution page previews fill missing regions. New visible tiles
  refine the image from the center outward; obsolete work is discarded.
- Stable raster levels during pinch reduce unnecessary render changes; final
  stationary output uses the full-quality bounded tile path.
- No new permissions, font payload, network dependency or native renderer.
  Word fidelity and reader controls from 0.18.1 remain unchanged.

On the physical OPPO A16e, the isolated QA build retained visible NASA handbook
cover content during the same 40-step two-pointer pinch (~1.1 s) that caused the
published version's upper page to go blank. Both were clear in the sampled final
frame about 0.8 s later. No claim about FPS or final-render speed is made. Host
viewport tests passed 83 assertions. Production-format signed upgrade and smoke
checks are required before publishing the exact candidate.

ARM64, Android API 28+, package org.leafreader.office. Release certificate
SHA-256 d78cb7dc4f3f0450fd46e8f7af462017a3be7a2efad488f305429d32fb125bae.

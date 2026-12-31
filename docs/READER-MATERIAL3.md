# Reader redesign candidate

This branch is isolated from `qa/pdfium-production` and uses `org.leafreader.readerqa`, not the stable package. The existing verified signed 0.18.0 RC is unchanged.

## Interaction and design

- Native Android controls, system Roboto, muted tonal surfaces, official vector Material Icons (see READER-ICONS.md), 48 dp minimum targets, content descriptions, tooltips and keyboard focus.
- The PDF, Word, and presentation readers have no permanent bottom controls. Pages stay in a continuous scroll surface. A top overlay starts visible, auto-hides on scroll, and toggles on tap. Its visibility does not reflow document pages. Search and touch exploration retain their controls.
- The reader title's secondary line displays the current page/slide. Tap it or use the overflow menu for page/slide jump; overflow retains explicit zoom and fit controls. Reflow text retains text-size control. Sheets retain sheet navigation and bounded row-window controls because those are content-specific.
- Recent files display format-specific icons, file name, and secondary metadata; the file picker stays in the top bar. Search uses a tonal input field. No replacement of the underlying PDFium renderer.
- Spreadsheet fix: embedded charts are clipped to their actual anchor rectangle on the canvas. A missing chart cache can be reconstructed from bounded simple one-dimensional references to internal worksheet cells. Cached values are never overwritten; formulas are not evaluated, external links are not followed, and invalid/oversized references are ignored.

## References

- Material 3 app bars: https://m3.material.io/components/app-bars/guidelines
- Material 3 icon buttons: https://m3.material.io/components/icon-buttons/guidelines
- Material 3 typography: https://m3.material.io/styles/typography/fonts
- Android accessibility: https://developer.android.com/guide/topics/ui/accessibility/views/apps-views
- MuPDF mini reading interaction reference (no code copied): https://github.com/ArtifexSoftware/mupdf-android-viewer-mini/blob/master/README

## Validation and limitation

The previous production RC was tested on OPPO CPH2421, Android 11: actual multi-touch zoom, explicit zoom and fit, 69 search matches across 45 pages in a 356-page NASA document, page jump and scroll, warm external document reopen, seekable and nonseekable providers, repeated Office document transitions and corrupt/encrypted file errors. After use the handset Settings showed 10.1 MB total; that number belongs to the previous RC, not this redesign.

New branch: host checks cover 15 reader chrome/accessibility/page-jump cases, 58 viewport geometry cases, 19 internal chart reference/cache/anchor cases, 26 spreadsheet model and search checks, Office parsing/DTD protection, input routes and bounded copy (7+7), and four Blood tests. The chart reference suite includes a reproducible openpyxl-produced workbook with missing caches; it resolves values 1180 and 400. Native Android build and APK structure are tested separately. The layout preview is explicitly illustrative, using native visual tokens and rendered pages of NASA's Systems Engineering Handbook. It is not a device screenshot. No phone/emulator runtime was used for this redesign; cold/warm opening, overlay z-order, actual touch and accessibility behavior, and physical rendering of charts must be checked before promotion.

## System colors

Android 12+ uses the system-generated accent and neutral tonal resources, looked up at runtime so API 30 compilation remains supported. Android 11 and earlier read only WallpaperManager FLAG_SYSTEM color metadata on a separate worker; they do not read wallpaper pixels or request storage access. The neutral fallback is grayscale. The initial screen uses a bounded 220 ms wait; a late or changed palette applies on the next screen rather than destroying an active document session. Foreground resumes check for wallpaper changes. Contrast is guarded at 4.5:1 for primary and secondary text, accent, and primary-button labels. The host suite exercises 100 palette assertions (light/dark, unavailable seed, and a range of colors). Native Android runtime colors and a physical Android 11 fixture are a separate test gate.

Official references: https://developer.android.com/design/ui/mobile/guides/styles/color and https://developer.android.com/reference/android/app/WallpaperManager

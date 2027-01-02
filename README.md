# Leaf

**A small, offline document reader for Android.** Read PDF and Office files without an account, advertising, network access or broad storage permission. The native Java interface and Blood-powered CSV engine keep the app focused on reading.

[Download Leaf 0.18.2](https://github.com/rajofearth/leaf/releases/tag/v0.18.2) · [Build from source](docs/BUILD.md) · [MIT license](LICENSE)

**9.91 MB signed APK** · Android 9+ · ARM64 · Progressive PDF zoom

<p align="center">
<img src="docs/screenshots/word.png" width="38%" alt="Actual paginated Word preview on Android"/>
<img src="docs/screenshots/spreadsheet.png" width="38%" alt="Actual spreadsheet chart preview on Android"/>
</p>
<p align="center"><sub>Actual Android QA captures of the Office reader; not current-version mockups.</sub></p>

| Format | What Leaf reads |
|---|---|
| PDF | Native PDFium pages, scrolling, search and progressive pinch zoom. |
| DOCX / ODT | Paginated read-only text, tables and embedded images, with partial layout fidelity. |
| DOC | Simple binary Word documents paginate; structurally complex documents use labeled reflow fallback. |
| XLSX / XLS / ODS / CSV / TSV | Native grid, sheet navigation, search and supported charts. |
| PPTX / PPT / ODP | Native slide previews with partial styles; no animation playback or editing. |

Leaf is a reader, not a full Office editing suite. Complex layouts, fonts, forms and charts may render differently from the original editor. Android's file picker grants access to the selected document. The public package is `org.leafreader.office`.

The current GitHub release bundles PDFium and retains its notices, alongside the original MIT license, Blood and font notices. [F-Droid source-build preflight](https://github.com/rajofearth/leaf/blob/64d73845f991c626d5a33892af358c6329a4d756/docs/FDROID-PREFLIGHT.md) is in preparation; Leaf is not currently listed on F-Droid.

[Actual screenshot and slide rendering attribution](docs/screenshots/README.md).

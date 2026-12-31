# Leaf

> **PDFium QA branch:** optional separate Android PDF candidate; not a release. See [native PDF QA results and build instructions](docs/PDFIUM-QA.md). The normal Office package remains separate.

**A lightweight offline Office document reader for Android.** Native Java interface with a Blood-powered CSV engine. No account, no network permission, no telemetry, no WebView.

[Releases](https://github.com/rajofearth/Leaf/releases) · [Build from source](docs/BUILD.md) · [MIT license](LICENSE)

<p align="center">
<img src="docs/screenshots/word.png" width="38%" alt="Actual paginated Word preview on Android"/>
<img src="docs/screenshots/spreadsheet.png" width="38%" alt="Actual spreadsheet chart preview on Android"/>
</p>
<p align="center"><sub>Real Android interface captures, system status bars cropped. Prior QA interface, retained in the Office build.</sub></p>

| Format | Preview |
|---|---|
| DOCX / ODT | Paginated read-only text, tables and embedded images, with partial layout fidelity. |
| DOC | Simple binary Word documents paginate; structurally complex documents use labeled reflow fallback. |
| XLSX / XLS / ODS / CSV / TSV | Native grid, sheet navigation, search, supported charts. |
| PPTX / PPT / ODP | Native slide previews with partial styles; no animation playback or editing. |

This Office-only preview deliberately excludes PDF viewing, printing, books and standalone image reading. It is not a full Office suite or F-Droid listing. Some complex forms, styles, charts and layout are incomplete.

**Android 9+ ARM64.** Public package `org.leafreader.office`, separate from private QA builds. Releases are built on matching version tags, signed with a dedicated key if configured, or explicitly labeled unsigned. Preserve the original MIT notice, Blood license and font notices. No linked PDF engine is bundled.

[Actual slide rendering and screenshot attribution](docs/screenshots/README.md).

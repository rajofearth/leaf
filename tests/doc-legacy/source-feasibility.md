# Next Leaf milestone: native legacy Word binary layout

QA13 is frozen; this is a scoped source feasibility study, not an APK or a claimed implementation. Current DOC code reconstructs main-story piece text then replaces structural paragraph/page/cell separators with plain text. It never creates a WordSpec, so actual font/style/margins/pagination are absent. Existing native WordPageLayout/WordFlow, WordSpec section/format/table/part models and DocumentEngine.Run/Block are reusable; no giant Office dependency required.

## Actual source evidence
Three true CFB Word binary documents downloaded from official public archived government attachments, not converted or synthetic test inputs:
- [2013 PHE template letter, original DOC](https://assets.publishing.service.gov.uk/media/5a7c691240f0b626628abdc1/Template_letter_for_parents_of_children_over_18_months_with_no_previous_MMR.doc), SHA256 4f39911514e1c2ef6cf329cd67b7276c1cb46d1d674bfb166eb9d6fec403ea54. Historical fixture only.
- [2013 Civil Society Challenge Fund annual report, original DOC](https://assets.publishing.service.gov.uk/media/5a7c8dc540f0b62aff6c27bb/cscf-annual-report-template.doc), SHA256 48d5a2caff35a0b06c8155b6d16dd55742e37f29eab4ef91828432d1a124944e.
- [2013 EFA confidentiality agreement, original DOC](https://assets.publishing.service.gov.uk/media/5a7cb729ed915d63cc65c697/2013_EFA_Contractors_Framework_Template_Confidentiality_Agreement_Sector_South.doc), SHA256 8e239aedcfce6a3e6f9da2a90300788c15115c724d6b6973b2c288a977945a12. Withdrawn historical fixture, not legal advice.

Fresh local LibreOffice Writer exports and independent xlrd/struct DOC CFB stream inventory:
 
| Source | Main story chars | Text pieces | Styles | CHPX runs* | PAPX runs* | Cell marks | LO pages |
|---|---:|---:|---:|---:|---:|---:|---:|
| Agency letter | 2,405 | 1 | 32 | 93 | 36 | 0 | 2 |
| Annual report | 32,443 | 52 | 41 | 4,191 | 1,489 | 1,276 | 16 |
| Contract | 11,607 | 3 | 61 | 326 | 194 | 63 | 7 |

*Total FKP entry inventory includes non-main stories. Three fixtures all had zero complex CLX PRM records and main-piece PRM zero (test a future positive PRM holdout separately). Annual report has four source sections, 526 inline object characters and 528 field-start markers; contract has field/control and table markers. Letter contains 24 paragraph marks, no table marks/fields; first useful exact render gate. Source Letter dimension 612×792 pt, four 72pt margins, matching 2-page LO export. Annual report A4, first section margins 90/77.95/35.45/49.65pt, later 72pt. Contract A4, left/right/top/bottom 72/55.3/53.85/71.9pt. LO exports ~595.304×841.890pt. Source section end CP can include auxiliary stories; clamp to ccpText.

## Bounded implementation sequence (separate QA14 branch)
1. Retain CP↔FC pieces and physical story boundaries. Read FIB pairs 1 stylesheet, 6 section, 11 headers, 12 character FKP, 13 paragraph FKP, 15 font table, 16 main fields, 33 CLX; reject encryption and malformed boundaries. Source formatting uses FC rather than CP, so preserve original mapping across pieces and byte-width.
2. Parse 512-byte FKP CHPX and PAPX uses, group/operand length checks, signed twip metrics, style inheritance and default font table. Implement source-section page size/margins, paragraph alignment, line/paragraph spacing, keep/page breaks, character font/size/bold/italic/underline/color, tabs, simple lists. Respect source property order and distinguish missing vs explicit false. Map to DocumentEngine.Block/Run and WordSpec.Format/Section rather than plain text. Bound records, style recursion, image references, text and total model; no macro or OLE execution.
3. First gate: **actual 2-page Agency Letter**, not a made-up test, compare source text including line breaks, line positions/fonts against fresh LO output, page count/orientation, headers/footer handling. Independent binary section/paragraph/style oracle should match the reconstructed model; actual Android API30 native Canvas must render the document with searchable main text and meaningful geometry. If this gate cannot pass, do not switch DOC route or sign a QA14 package.
4. Contract real holdout: 7 pages, lists, tables, field results, header story. Map table markers and row TAPX/TC/merge structure into WordSpec.Row (no flat cell concatenation). Preserve external-link data as inert text, not external lookups. Annual-report stress holdout: 16 pages, piece ordering, sections, tables, hundreds of fields/inline markers. Distinguish rendered field result vs instruction; support only tested features, mark unsupported rather than producing silently incorrect fidelity.
5. Fallback old text preview only with explicit unsupported notice on malformed/oversize/feature beyond first subset. Run QA13 legacy PPT/PPTX/ODP and PDF tile regressions plus actual native DOCX/ODT controls. Reuse verified Android API30 offline runtime; no physical phone. Do not produce intermediate signed build until real render gate passes; user wants feature parity, not release churn. Full DOC conformance remains substantially larger than first milestone (field result resolution, nested tables, section columns, footnotes, revisions, floating drawings/OfficeArt, codepages, style/list semantics).

## Normative sources
- [MS-DOC binary format](https://learn.microsoft.com/en-us/openspecs/office_file_formats/ms-doc/)
- [FIB field directory](https://learn.microsoft.com/en-us/openspecs/office_file_formats/ms-doc/0c9df81f-98d0-454e-ad84-b612cd05b1a4)
- [PlcfSed](https://learn.microsoft.com/en-us/openspecs/office_file_formats/ms-doc/68a959a6-11e0-4f3e-9a99-76ca8cc4dddc), [section modifiers](https://learn.microsoft.com/en-us/openspecs/office_file_formats/ms-doc/46c3ec54-53ff-4c0a-b0d6-07ad15d2546e)
- [CHPX FKP](https://learn.microsoft.com/en-us/openspecs/office_file_formats/ms-doc/f5f10f04-d4cc-4ebd-86df-0de6d227675c), [PAPX FKP](https://learn.microsoft.com/en-us/openspecs/office_file_formats/ms-doc/34aaeaf3-9578-41af-a3f5-c12f6f66bf1b), [PapxInFkp](https://learn.microsoft.com/en-us/openspecs/office_file_formats/ms-doc/580510b8-df7a-467e-a51c-0d71eb15c7cd)
- [Formatting property resolution](https://learn.microsoft.com/en-us/openspecs/office_file_formats/ms-doc/d8b66123-1a3d-4e06-94c5-5ab16e9b6417), [style inheritance](https://learn.microsoft.com/en-us/openspecs/office_file_formats/ms-doc/9258b41c-ff0a-4c96-a3a9-610664dabbeb), [paragraph modifiers](https://learn.microsoft.com/en-us/openspecs/office_file_formats/ms-doc/484822ee-a9d9-4af4-8423-29fda67a6a58).

Source inventory script is a research tool for these real documents; FKP count/section metrics verified, not comprehensive SPRM fidelity or app layout. This is a feasible concrete next milestone: section + styled paginated paragraphs, then source-backed tables and fields. A one-day arbitrary full MS-DOC engine remains unrealistic.

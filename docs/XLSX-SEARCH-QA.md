# XLSX cached cell search and rich text

The display model and search formerly used separate SAX handlers. The first
rendered a formatted amount such as `1,180`, but searching that exact visible
value produced zero results, because the second handler only inspected
`1180`. Both handlers also appended phonetic hints (`rPh`) to the visible
shared or inline rich text.

The shared streaming cell decoder now provides raw and typed cached values
to both callers. Search considers the cached value and the same display
formatter used by the grid, adds at most one result per cell, and never
executes or searches formula source. Phonetic hints are not rendered as part
of the cell value. The existing expansion, page and search-result bounds
remain. Unsupported display formats still fall back to cached raw values.

## Validation

Run the usual host suite, which now includes a new synthetic XLSX search
fixture:

```sh
ECJ_JAR=/path/to/ecj.jar bash scripts/test-office.sh
```

Optional repeat against the two exact published UK Planning Inspectorate
workbooks fetched by the existing `tests/fetch_office_real.sh` (the source
script records URLs and SHA-256 checksums; do not redistribute fixtures):

```sh
java -Xmx256m -cp build/model org.leafreader.XlsxSearchTest \
  tests/fixtures/xlsx-search.xlsx \
  tests/real-fixtures/planning-apr2021.xlsx \
  tests/real-fixtures/planning-jan2026.xlsx
```

Reproduced failure on Office 0.17.0-office.2: visible 1,180 returned zero
matches. Fixed host suite: 26 synthetic search assertions plus 8 real
workbook assertions, 34 total; existing Office model and hostile XML checks
passed. These exercise the same page/search model called by MainActivity;
they do not validate a physical Android installation, frame rate, full
Excel number-format support or UI behavior. No PDF engine or APK release is
changed.

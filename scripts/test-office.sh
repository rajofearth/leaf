#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ECJ_JAR:?}"
python3 tests/fixtures.py
mkdir -p build/model
src=app/src/main/java/org/leafreader
java -jar "$ECJ_JAR" -17 -proc:none -d build/model "$src"/{DocumentEngine,OdsReader,OdtReader,OfficePaths,WordSpec,RichDocx,LegacyOffice,CompoundFile,LegacyDocLayout,LegacyDocPictures,LegacyDocLists,WordNumbering,SheetStyles,SheetLayout,WorkbookCharts,ExcelDisplayFormat,CsvWorkbook,LegacyWorkbook,BiffStyles}.java tests/EngineTest.java tests/odt/OdtSecurityTest.java tests/XlsxSearchTest.java tests/ChartReferenceTest.java
java -Xmx256m -cp build/model org.leafreader.EngineTest tests/fixtures
java -Xmx256m -cp build/model org.leafreader.OdtSecurityTest
java -Xmx256m -cp build/model org.leafreader.XlsxSearchTest tests/fixtures/xlsx-search.xlsx
java -Xmx256m -cp build/model org.leafreader.ChartReferenceTest tests/fixtures/chart-ref.xlsx
java -jar "$ECJ_JAR" -17 -proc:none -cp build/model -d build/model tests/WordFidelityFixtureTest.java
java -Xmx64m -cp build/model org.leafreader.WordFidelityFixtureTest tests/word-fidelity/fidelity-stress.docx

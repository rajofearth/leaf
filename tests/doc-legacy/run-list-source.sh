#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ECJ_JAR:?Provide verified ECJ compiler jar}"
mkdir -p build/qa17-source/classes
src=app/src/main/java/org/leafreader
java -jar "$ECJ_JAR" -17 -proc:none -d build/qa17-source/classes "$src"/{DocumentEngine,OdsReader,OdtReader,OfficePaths,WordSpec,RichDocx,LegacyOffice,CompoundFile,LegacyDocLayout,LegacyDocPictures,LegacyDocLists,WordNumbering,SheetStyles,SheetLayout,WorkbookCharts,ExcelDisplayFormat}.java tests/doc-legacy/LegacyDocListSourceTest.java
java -cp build/qa17-source/classes org.leafreader.LegacyDocListSourceTest build/qa17-source
python3 tests/doc-legacy/compare-lists.py contract-template --strict
python3 tests/doc-legacy/compare-lists.py annual-report

#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ECJ_JAR:?Eclipse Java compiler path}"
mkdir -p build/excel-host/classes
src=app/src/main/java/org/leafreader
java -jar "$ECJ_JAR" -1.8 -proc:none -d build/excel-host/classes \
 "$src"/{DocumentEngine,OdsReader,OdtReader,OfficePaths,WordSpec,RichDocx,LegacyOffice,CompoundFile,WordNumbering,SheetStyles,SheetLayout,WorkbookCharts,ExcelDisplayFormat}.java tests/excel-fidelity/ExcelFidelityTest.java
java -cp build/excel-host/classes org.leafreader.ExcelFidelityTest tests/real-fixtures/planning-apr2021.xlsx tests/real-fixtures/planning-jan2026.xlsx build/excel-host/model.tsv

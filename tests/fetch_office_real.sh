#!/usr/bin/env bash
# Exact public UK government documents, downloaded separately, not redistributed in source.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p tests/real-fixtures reference
fetch(){ curl -fsSL --retry 1 --max-time 120 "$1" -o "tests/real-fixtures/$2"; echo "$3  tests/real-fixtures/$2" | sha256sum -c -; }
fetch 'https://assets.publishing.service.gov.uk/media/6ae09936e4367e5c8b046774/PCO_Annual_Report_2025-26__HTML_.docx' procurement-annual-2025-26.docx a9f741608264e5f7e10046c488dc535a3158427d9cd747a4b8bba94333d20baf
fetch 'https://assets.publishing.service.gov.uk/media/608024d4e90e076aaca7d61f/Planning_Inspectorate_Statistical_Release_April_2021_FINAL.docx' planning-apr2021.docx 69f98ddea49e598351b0052e99167805e3076068bf587d0aacaa266369c43bad
fetch 'https://assets.publishing.service.gov.uk/media/6246fa0b8fa8f527785ed195/Data_tables_and_charts_-_April_2021.xlsx' planning-apr2021.xlsx 8dc193e7d8b0aeafc47dc2ac51533b06fa56d6d3ec101477fcefe2dcb568645e
fetch 'https://assets.publishing.service.gov.uk/media/6970dd75f88ad0be09b9ef77/Data_tables_and_charts_January_2026_-_to_send_Rachel.xlsx' planning-jan2026.xlsx aaf970aa46701ee878fd221d3ca0a86c44550d5cdb6c661e248b475b3eb41973
# Local exact DOCX conversion; never compare alternate published PDF editions as if identical.
soffice --headless --version
soffice --headless --convert-to pdf --outdir reference tests/real-fixtures/procurement-annual-2025-26.docx tests/real-fixtures/planning-apr2021.docx

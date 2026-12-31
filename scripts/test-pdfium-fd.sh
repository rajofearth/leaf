#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
PDFIUM="$PWD/toolchain/pdfium-host"
mkdir -p "$PDFIUM" build/fd-test
bash experiments/pdfium/fetch.sh host "$PDFIUM"
fixture="$PWD/toolchain/nasa.pdf"
if ! printf '%s  %s\n' 'f464a17e43d0078668be7550dff1045d02b2dbfd962a85b31323137e0a489fb1' "$fixture" | sha256sum -c --status;then
    curl -fL --retry 2 'https://essp.larc.nasa.gov/EVI-5/pdf_files/NASA-SP-2016-6105-Rev2.pdf' -o "$fixture.part"
    printf '%s  %s\n' 'f464a17e43d0078668be7550dff1045d02b2dbfd962a85b31323137e0a489fb1' "$fixture.part" | sha256sum -c
    mv "$fixture.part" "$fixture"
fi
cc -O2 -fPIC -shared -Wall -Wextra -Werror -I "$PDFIUM/include" experiments/pdfium/leaf_pdf.c -L "$PDFIUM/lib" -lpdfium -Wl,-rpath,"$PDFIUM/lib" -o build/fd-test/libleafpdfhost.so
cc -O2 -Wall -Wextra -Werror -I "$PDFIUM/include" -I experiments/pdfium experiments/pdfium/fd_read_test.c experiments/pdfium/leaf_pdf.c -L "$PDFIUM/lib" -lpdfium -Wl,-rpath,"$PDFIUM/lib" -Wl,--wrap=pread -o build/fd-test/fd_read_test
build/fd-test/fd_read_test
python3 experiments/pdfium/fd_test.py "$PWD/build/fd-test/libleafpdfhost.so" "$fixture"

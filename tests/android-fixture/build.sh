#!/usr/bin/env bash
# Optional fixture helper. Never contains private files, accesses only the fixed public asset.
set -euo pipefail
cd "$(dirname "$0")/../.."
fixture=$(realpath "${1:?Path to the separately downloaded public NASA handbook}")
echo "f464a17e43d0078668be7550dff1045d02b2dbfd962a85b31323137e0a489fb1  $fixture" | sha256sum -c
ROOT="${LEAF_TOOLCHAIN_DIR:-$PWD/toolchain/release}"; BT="$ROOT/sdk/android-14"; PL="$ROOT/sdk/android-11/android.jar"
F="$PWD/build/fixture-next"; mkdir -p "$F"/{assets,classes,dex}
cp "$fixture" "$F/assets/nasa-se-handbook.pdf"
java -jar "$ROOT/ecj.jar" -1.8 -proc:none -bootclasspath "$PL:$BT/core-lambda-stubs.jar" -d "$F/classes" $(find tests/android-fixture/src -name '*.java')
"$BT/d8" --min-api 28 --lib "$PL" --output "$F/dex" $(find "$F/classes" -name '*.class')
"$BT/aapt2" link -I "$PL" --manifest tests/android-fixture/AndroidManifest.xml -A "$F/assets" -o "$F/base.apk"
python3 - "$F" <<'PY'
import copy,hashlib,pathlib,sys,zipfile
p=pathlib.Path(sys.argv[1])
with zipfile.ZipFile(p/'base.apk') as src,zipfile.ZipFile(p/'unsigned.apk','w') as dst:
    assert hashlib.sha256(src.read('assets/nasa-se-handbook.pdf')).hexdigest()=='f464a17e43d0078668be7550dff1045d02b2dbfd962a85b31323137e0a489fb1'
    for e in src.infolist():dst.writestr(copy.copy(e),src.read(e.filename))
    dst.write(p/'dex/classes.dex','classes.dex',compress_type=zipfile.ZIP_DEFLATED)
PY
"$BT/zipalign" -f 4 "$F/unsigned.apk" "$F/aligned.apk"
"$BT/aapt2" dump permissions "$F/aligned.apk" | tee "$F/permissions.txt"
! grep -q '^uses-permission:' "$F/permissions.txt"
key=$(mktemp -t leaf-fixture.XXXXXX.p12);rm -f "$key"
trap 'rm -f "$key"' EXIT
keytool -genkeypair -alias fixture -keyalg RSA -keysize 2048 -validity 365 -keystore "$key" -storetype PKCS12 -storepass publicfixtureqa -keypass publicfixtureqa -dname 'CN=Leaf public fixture QA only' >/dev/null 2>&1
"$BT/apksigner" sign --ks "$key" --ks-key-alias fixture --ks-pass pass:publicfixtureqa --key-pass pass:publicfixtureqa --out "$F/Leaf-Public-Fixture-QA.apk" "$F/aligned.apk"
"$BT/apksigner" verify "$F/Leaf-Public-Fixture-QA.apk"

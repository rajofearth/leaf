import re,sys,xml.etree.ElementTree as ET
from pathlib import Path
v=dict(x.split('=',1) for x in Path('version.properties').read_text().splitlines() if x)
assert re.fullmatch(r'[0-9]+\.[0-9]+\.[0-9]+(?:-[0-9A-Za-z.-]+)?',v['VERSION_NAME'])
assert 0<int(v['VERSION_CODE'])<=2100000000
A='{http://schemas.android.com/apk/res/android}';ET.register_namespace('android',A[1:-1])
t=ET.parse('app/src/main/AndroidManifest.xml');r=t.getroot()
assert r.get('package')=='org.leafreader.office' and r.find('uses-permission') is None
r.set(A+'versionName',v['VERSION_NAME']);r.set(A+'versionCode',v['VERSION_CODE'])
assert 'application/pdf' not in ET.tostring(r).decode()
t.write(sys.argv[1],encoding='utf-8',xml_declaration=True)

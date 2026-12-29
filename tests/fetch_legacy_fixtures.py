"""Optional public Apache POI test fixtures, fetched from official project; not app assets."""
from pathlib import Path
import hashlib,urllib.request
p=Path(__file__).parent/'legacy-fixtures';p.mkdir(exist_ok=True)
FILES={
'simple.doc':('https://raw.githubusercontent.com/apache/poi/trunk/test-data/document/simple.doc','4876e828e62d490fa188c7c4e47013e2e0dfdf02f5903dfd374bc0d2b2049ca1'),
'Simple.xls':('https://raw.githubusercontent.com/apache/poi/trunk/test-data/spreadsheet/Simple.xls','2b5ec8298bacffdca61c50f6f7607da0a4e63cf76fa011c62f203e6a66bc072a'),
'basic_test_ppt_file.ppt':('https://raw.githubusercontent.com/apache/poi/trunk/test-data/slideshow/basic_test_ppt_file.ppt','e8fd4c38ad72ce3735acbca0b60dd5870fb60f819c169e3947d166f4f1bcc79d'),
}
for name,(url,sha) in FILES.items():
 data=urllib.request.urlopen(url,timeout=30).read()
 if hashlib.sha256(data).hexdigest()!=sha:raise ValueError("Fixture checksum changed: "+name)
 (p/name).write_bytes(data)

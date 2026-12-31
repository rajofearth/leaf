"""Generate the isolated QA package, never overwrite the Office application ID."""
import sys,xml.etree.ElementTree as ET
from pathlib import Path
A='{http://schemas.android.com/apk/res/android}'
ET.register_namespace('android',A[1:-1])
tree=ET.parse('app/src/main/AndroidManifest.xml')
r=tree.getroot()
assert r.get('package')=='org.leafreader.office' and r.find('uses-permission') is None
production=len(sys.argv)>2 and sys.argv[2]=='production'
if production:
    version=dict(line.split('=',1) for line in Path('version.properties').read_text().splitlines() if line)
    r.set(A+'versionName',version['VERSION_NAME']);r.set(A+'versionCode',version['VERSION_CODE'])
else:
    r.set('package','org.leafreader.pdfcandidatefd');r.set(A+'versionName','0.18.0-pdfiumqa.3')
    r.set(A+'versionCode','180003')
app=r.find('application')
app.set(A+'label','Leaf' if production else 'Leaf PDF FD QA')
ET.SubElement(app,'meta-data',{A+'name':'org.leafreader.PDFIUM_ENABLED',A+'value':'true'})
for intent in app.find('activity').findall('intent-filter'):
    if intent.find('action').get(A+'name')=='android.intent.action.VIEW':
        ET.SubElement(intent,'data',{A+'mimeType':'application/pdf'})
tree.write(sys.argv[1],encoding='utf-8',xml_declaration=True)

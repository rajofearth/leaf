"""Generate the isolated QA package, never overwrite the Office application ID."""
import sys,xml.etree.ElementTree as ET
A='{http://schemas.android.com/apk/res/android}'
ET.register_namespace('android',A[1:-1])
tree=ET.parse('app/src/main/AndroidManifest.xml')
r=tree.getroot()
assert r.get('package')=='org.leafreader.office' and r.find('uses-permission') is None
r.set('package','org.leafreader.pdfcandidatefd');r.set(A+'versionName','0.18.0-pdfiumqa.2')
r.set(A+'versionCode','180002')
app=r.find('application');app.set(A+'label','Leaf PDF FD QA')
for intent in app.find('activity').findall('intent-filter'):
    if intent.find('action').get(A+'name')=='android.intent.action.VIEW':
        ET.SubElement(intent,'data',{A+'mimeType':'application/pdf'})
tree.write(sys.argv[1],encoding='utf-8',xml_declaration=True)

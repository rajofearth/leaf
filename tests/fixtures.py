from pathlib import Path
import zipfile, csv
out=Path(__file__).parent/'fixtures';out.mkdir(exist_ok=True)
def archive(name,parts):
    with zipfile.ZipFile(out/name,'w',compression=zipfile.ZIP_DEFLATED) as z:
        for k,v in parts.items():z.writestr(k,v)
w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'
s='http://schemas.openxmlformats.org/spreadsheetml/2006/main'
rels='http://schemas.openxmlformats.org/package/2006/relationships'
r='http://schemas.openxmlformats.org/officeDocument/2006/relationships'
paras=['<w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Field report</w:t></w:r></w:p>']
for i in range(5000):paras.append(f'<w:p><w:r><w:t>Record {i+1}: representative study note, observations and measurements. This document is synthetic.</w:t></w:r></w:p>')
archive('large-report.docx',{'word/document.xml':f'<w:document xmlns:w="{w}"><w:body>{"".join(paras)}</w:body></w:document>'})
rows=[]
for i in range(1,10001):
    cells=''.join(f'<c r="{chr(65+j)}{i}"><v>{i*20+j}</v></c>' for j in range(20))
    if i==1:cells='<c r="A1" t="s"><v>0</v></c>'+cells[cells.index('</c>')+4:]
    rows.append(f'<row r="{i}">{cells}</row>')
archive('large-workbook.xlsx',{
    'xl/workbook.xml':f'<workbook xmlns="{s}" xmlns:r="{r}"><sheets><sheet name="Measurements" sheetId="1" r:id="rId1"/><sheet name="Summary" sheetId="2" r:id="rId2"/></sheets></workbook>',
    'xl/_rels/workbook.xml.rels':f'<Relationships xmlns="{rels}"><Relationship Id="rId1" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Target="worksheets/sheet2.xml"/></Relationships>',
    'xl/worksheets/sheet1.xml':f'<worksheet xmlns="{s}"><sheetData>{"".join(rows)}</sheetData></worksheet>',
    'xl/worksheets/sheet2.xml':f'<worksheet xmlns="{s}"><sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>Summary</t></is></c></row></sheetData></worksheet>',
    'xl/sharedStrings.xml':f'<sst xmlns="{s}"><si><t>Header A</t></si></sst>'})
archive('presentation.pptx',{'ppt/presentation.xml':'<p:presentation xmlns:p="urn:p"/>','ppt/slides/slide10.xml':'<p:sld xmlns:p="urn:p" xmlns:a="urn:a"><a:t>Last slide</a:t></p:sld>','ppt/slides/slide2.xml':'<p:sld xmlns:p="urn:p" xmlns:a="urn:a"><a:t>First slide</a:t></p:sld>'})
archive('document.odt',{'content.xml':'<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"><office:body><office:text><text:h>Heading</text:h><text:p>Body content.</text:p></office:text></office:body></office:document-content>'})
archive('sheet.ods',{'content.xml':'<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"><office:body><office:spreadsheet><table:table table:name="One"><table:table-row><table:table-cell><text:p>Value</text:p></table:table-cell><table:table-cell table:number-columns-repeated="3"><text:p>Repeat</text:p></table:table-cell></table:table-row><table:table-row table:number-rows-repeated="200"><table:table-cell><text:p>Next</text:p></table:table-cell></table:table-row></table:table></office:spreadsheet></office:body></office:document-content>'})
archive('bad-xxe.docx',{'word/document.xml':'<?xml version="1.0"?><!DOCTYPE x [<!ENTITY remote SYSTEM "file:///etc/passwd">]><x>&remote;</x>'})
with open(out/'large.csv','w',newline='',encoding='utf8') as f:
    wr=csv.writer(f);wr.writerow(['Name','Notes','Result']);wr.writerow(['Quoted','line one\nline two','a"b'])
    for i in range(100000):wr.writerow([f'Row {i}',f'Observation, {i}',i*17])

# Rich strings, display-formatted numeric values and cached formulas; no formulas executed.
archive('xlsx-search.xlsx',{
    'xl/workbook.xml':f'<workbook xmlns="{s}" xmlns:r="{r}"><sheets><sheet name="Search" sheetId="1" r:id="rId1"/></sheets></workbook>',
    'xl/_rels/workbook.xml.rels':f'<Relationships xmlns="{rels}"><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>',
    'xl/styles.xml':f'<styleSheet xmlns="{s}"><cellXfs count="4"><xf numFmtId="0"/><xf numFmtId="3"/><xf numFmtId="17"/><xf numFmtId="10"/></cellXfs></styleSheet>',
    'xl/sharedStrings.xml':f'<sst xmlns="{s}"><si><r><t>東京</t></r><r><t>都</t></r><rPh sb="0" eb="3"><t>とうきょう</t></rPh></si></sst>',
    'xl/worksheets/sheet1.xml':f'<worksheet xmlns="{s}"><sheetData><row r="1"><c r="A1" s="1"><v>1180</v></c><c r="B1" s="2"><v>44256</v></c><c r="C1" s="3"><v>0.1234</v></c><c r="D1" t="s"><v>0</v></c><c r="E1" t="inlineStr"><is><r><t>京都</t></r><r><t>府</t></r><rPh sb="0" eb="3"><t>きょうと</t></rPh></is></c><c r="F1" t="b"><v>1</v></c><c r="G1" t="str"><f>"cached string"</f><v>cached string</v></c><c r="H1" t="inlineStr"><is><t>1,180</t></is></c><c r="I1" t="e"><f>1/0</f><v>#DIV/0!</v></c><c r="J1" s="1"><f>590*2</f><v>1180</v></c></row></sheetData></worksheet>'})

for p in sorted(out.iterdir()):print(p.name,p.stat().st_size)
# A chart referencing local stored values without its own chart cache.
xdr='http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing'
ch='http://schemas.openxmlformats.org/drawingml/2006/chart'
a='http://schemas.openxmlformats.org/drawingml/2006/main'
archive('chart-ref.xlsx',{
 'xl/workbook.xml':f'<workbook xmlns="{s}" xmlns:r="{r}"><sheets><sheet name="Metrics" sheetId="1" r:id="rId1"/></sheets></workbook>',
 'xl/_rels/workbook.xml.rels':f'<Relationships xmlns="{rels}"><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>',
 'xl/styles.xml':f'<styleSheet xmlns="{s}"><cellXfs count="2"><xf numFmtId="0"/><xf numFmtId="3"/></cellXfs></styleSheet>',
 'xl/worksheets/sheet1.xml':f'<worksheet xmlns="{s}" xmlns:r="{r}"><sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>Metric</t></is></c><c r="B1" t="inlineStr"><is><t>Value</t></is></c></row><row r="2"><c r="A2" t="inlineStr"><is><t>Revenue</t></is></c><c r="B2" s="1"><v>1180</v></c></row><row r="3"><c r="A3" t="inlineStr"><is><t>Costs</t></is></c><c r="B3" s="1"><v>400</v></c></row></sheetData><drawing r:id="draw1"/></worksheet>',
 'xl/worksheets/_rels/sheet1.xml.rels':f'<Relationships xmlns="{rels}"><Relationship Id="draw1" Target="/xl/drawings/drawing1.xml"/></Relationships>',
 'xl/drawings/drawing1.xml':f'<xdr:wsDr xmlns:xdr="{xdr}" xmlns:c="{ch}" xmlns:r="{r}"><xdr:oneCellAnchor><xdr:from><xdr:col>3</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>2</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:from><xdr:ext cx="5000000" cy="3000000"/><c:chart r:id="chart1"/><xdr:clientData/></xdr:oneCellAnchor></xdr:wsDr>',
 'xl/drawings/_rels/drawing1.xml.rels':f'<Relationships xmlns="{rels}"><Relationship Id="chart1" Target="/xl/charts/chart1.xml"/></Relationships>',
 'xl/charts/chart1.xml':f'<c:chartSpace xmlns:c="{ch}" xmlns:a="{a}"><c:chart><c:title><a:t>Synthetic metrics</a:t></c:title><c:plotArea><c:barChart><c:barDir val="col"/><c:ser><c:tx><c:strRef><c:f>\'Metrics\'!B1</c:f></c:strRef></c:tx><c:cat><c:numRef><c:f>\'Metrics\'!$A$2:$A$3</c:f></c:numRef></c:cat><c:val><c:numRef><c:f>\'Metrics\'!$B$2:$B$3</c:f></c:numRef></c:val></c:ser></c:barChart></c:plotArea></c:chart></c:chartSpace>'
})

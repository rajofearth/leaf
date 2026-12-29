"""Independent public DOCX source XML vs Java canvas command output; not page-count oracle."""
import sys,zipfile,xml.etree.ElementTree as ET,re
docx,tsv=sys.argv[1:3]
ns={'w':'http://schemas.openxmlformats.org/wordprocessingml/2006/main','wp':'http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing','a':'http://schemas.openxmlformats.org/drawingml/2006/main','r':'http://schemas.openxmlformats.org/officeDocument/2006/relationships','rel':'http://schemas.openxmlformats.org/package/2006/relationships'}
with zipfile.ZipFile(docx) as z:
 root=ET.fromstring(z.read('word/document.xml'))
 rel=ET.fromstring(z.read('word/_rels/document.xml.rels'))
 paths={r.get('Id'):'word/'+r.get('Target') for r in rel}
 margin=float(root.find('.//w:sectPr/w:pgMar',ns).get('{'+ns['w']+'}left'))/20
 expected={}
 for a in root.findall('.//wp:anchor',ns):
  blip=a.find('.//a:blip',ns);path=paths[blip.get('{'+ns['r']+'}embed')]
  h=a.find('wp:positionH',ns);v=a.find('wp:positionV',ns);e=a.find('wp:extent',ns)
  assert v.get('relativeFrom')=='page'
  x=float(h.find('wp:posOffset',ns).text)/12700+(margin if h.get('relativeFrom')=='margin' else 0)
  y=float(v.find('wp:posOffset',ns).text)/12700
  expected[path]=(x,y,float(e.get('cx'))/12700,float(e.get('cy'))/12700)
observed={}
for line in open(tsv):
 if not line.startswith('word/media/'):continue
 p,*_=line.split('\t')
 observed[p]=tuple(float(re.search(r'\b'+axis+r'=(-?[\d.]+)',line).group(1)) for axis in ('x','y','w','h'))
assert expected.keys()==observed.keys(), (expected.keys(),observed.keys())
err=max(abs(a-b) for k in expected for a,b in zip(expected[k],observed[k]))
print('Independent XML source geometry:',len(expected),'images; max error',err,'pt')
assert err<.001

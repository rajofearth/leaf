#!/usr/bin/env python3
"""Independent ODF body text/cell source oracle. Print counts only, no document reproduction."""
import base64,zipfile,xml.etree.ElementTree as E,re,json,argparse
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('odt');p.add_argument('model');a=p.parse_args()
NS={'office':'urn:oasis:names:tc:opendocument:xmlns:office:1.0','text':'urn:oasis:names:tc:opendocument:xmlns:text:1.0','table':'urn:oasis:names:tc:opendocument:xmlns:table:1.0'}
tag=lambda x:x.tag.split('}')[-1]
def attr(e,name,ns='text',default='1'):return e.get('{'+NS[ns]+'}'+name,default)
def value(n):
 if tag(n) in ('frame','soft-page-break','annotation','note') or tag(n).startswith('bookmark'):return ''
 if tag(n)=='s':return ' '*int(attr(n,'c'))
 if tag(n)=='tab':return '\t'
 if tag(n)=='line-break':return '\n'
 s=n.text or ''
 for c in n:s+=value(c)+(c.tail or '')
 return s
paras=[];rows=[]
with zipfile.ZipFile(a.odt) as z:
 root=E.fromstring(z.read('content.xml'));body=root.find('office:body/office:text',NS)
 def visit(n):
  t=tag(n)
  if t in ('p','h'):
   v=value(n)
   if v or not n.findall('.//{urn:oasis:names:tc:opendocument:xmlns:drawing:1.0}frame'):paras.append(v)
  elif t=='table':
   for row in n.findall('.//table:table-row',NS):
    r=[]
    for cell in row:
     if tag(cell) not in ('table-cell','covered-table-cell'):continue
     v='\n'.join(value(x) for x in cell if tag(x) in ('p','h'))
     r += [v]*int(attr(cell,'number-columns-repeated','table'))
    rows.extend([r]*int(attr(row,'number-rows-repeated','table')))
  else:
   for c in n:visit(c)
 visit(body)
actualp=[];actualr=[]
for line in Path(a.model).read_text().splitlines():
 f=line.split('\t')
 if f[0]=='PARA':actualp.append(base64.b64decode(f[2]).decode())
 elif f[0]=='ROW':actualr.append([base64.b64decode(v).decode() for v in f[1:]])
# List labels are generated from source ODF numbering; compare exact text suffix per source paragraph.
# Empty image anchors may be emitted separately by the reader; find ordered source texts.
idx=0;matched=0
for source in (x for x in paras if x.strip()):
 found=None
 for i in range(idx,len(actualp)):
  if actualp[i]==source or ('\t' in actualp[i] and actualp[i].split('\t',1)[1]==source):found=i;break
 assert found is not None,('Missing nonempty paragraph',matched)
 idx=found+1;matched+=1
assert len(rows)==len(actualr),(len(rows),len(actualr))
cells=0
for x,y in zip(rows,actualr):
 assert x==y,(len(x),len(y),sum(v!=w for v,w in zip(x,y)))
 cells+=len(x)
print(json.dumps({'body_nonempty_paragraphs_exact_in_order':matched,'body_table_rows':len(rows),'exact_positional_cells_including_covered':cells},indent=2))

#!/usr/bin/env python3
"""Independent namespace-aware source XML oracle; compare exact anchored geometry, visible non-continuation cell strings."""
import argparse,base64,json,zipfile,xml.etree.ElementTree as E
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('pptx');p.add_argument('dump');a=p.parse_args()
NS={'p':'http://schemas.openxmlformats.org/presentationml/2006/main','a':'http://schemas.openxmlformats.org/drawingml/2006/main'}
expected=[]
with zipfile.ZipFile(a.pptx) as z:
 for path in z.namelist():
  if not path.startswith('ppt/slides/slide') or not path.endswith('.xml'):continue
  root=E.fromstring(z.read(path))
  for frame in root.findall('.//p:graphicFrame',NS):
   t=frame.find('.//a:tbl',NS)
   if t is None:continue
   off=frame.find('p:xfrm/a:off',NS);ext=frame.find('p:xfrm/a:ext',NS)
   box=[int(off.get('x'))/12700,int(off.get('y'))/12700,int(ext.get('cx'))/12700,int(ext.get('cy'))/12700]
   cells=[]
   for row in t.findall('a:tr',NS):
    for cell in row.findall('a:tc',NS):
     if cell.get('hMerge') in ('1','true','on') or cell.get('vMerge') in ('1','true','on'):continue
     v=[]
     for par in cell.findall('a:txBody/a:p',NS):
      for run in par:
       if run.tag.endswith('}br'):v.append('\n')
       else:
        for text in run.findall('a:t',NS):v.append(text.text or '')
      v.append('\n')
     cells.append(''.join(v))
   expected.append((path,box,cells))
actual=[]
for line in Path(a.dump).read_text().splitlines():
 f=line.split('\t')
 if f[0]=='TABLE':actual.append((f[1],list(map(float,f[2:6])),[]))
 elif f[0]=='CELL':actual[-1][2].append(base64.b64decode(f[5]).decode())
def sort(r):return sorted(r,key=lambda x:(x[0],x[1][0],x[1][1]))
assert len(expected)==len(actual),(len(expected),len(actual))
maxerr=0;count=0;nonempty=0
for e,n in zip(sort(expected),sort(actual)):
 assert e[0]==n[0];maxerr=max(maxerr,max(abs(x-y) for x,y in zip(e[1],n[1])))
 assert e[2]==n[2],(e[0],[(x,y) for x,y in zip(e[2],n[2]) if x!=y][:6],len(e[2]),len(n[2]))
 count+=len(e[2]);nonempty+=sum(bool(x.strip()) for x in e[2])
assert maxerr<.001
print(json.dumps({'tables':len(expected),'all_visible_origin_cells':count,'nonempty_cells':nonempty,'exact_cell_text_matches':count,'max_frame_coordinate_error_pt':maxerr},indent=2))

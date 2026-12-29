#!/usr/bin/env python3
"""Independent namespace-aware ODF source raw/display, physical dimensions and merged range oracle."""
import argparse,zipfile,xml.etree.ElementTree as E,base64,json,re
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('ods');p.add_argument('dump');a=p.parse_args()
T='{urn:oasis:names:tc:opendocument:xmlns:table:1.0}';O='{urn:oasis:names:tc:opendocument:xmlns:office:1.0}';S='{urn:oasis:names:tc:opendocument:xmlns:style:1.0}';TX='{urn:oasis:names:tc:opendocument:xmlns:text:1.0}'
def text(n):
 if n.tag==TX+'s':return ' '*int(n.get(TX+'c','1'))
 if n.tag==TX+'tab':return '\t'
 if n.tag==TX+'line-break':return '\n'
 return (n.text or '')+''.join(text(c)+(c.tail or '')for c in n)
def length(v):
 m=re.fullmatch(r'([-+\d.]+)(cm|in|mm|pt|px)',v or '')
 if not m:return None
 return float(m[1])*{'cm':96/2.54,'in':96,'mm':96/25.4,'pt':4/3,'px':1}[m[2]]
actual={};count=None
for line in Path(a.dump).read_text().splitlines():
 x=line.split('\t')
 if x[0]=='SHEETS':count=int(x[1])
 elif x[0]=='SHEET':idx=int(x[1]);actual[idx]={'name':x[2],'cells':{},'merges':[],'widths':{},'heights':{},'rows':int(x[3]),'cols':int(x[4])}
 elif x[0]=='CELL':actual[idx]['cells'][int(x[1]),int(x[2])]=(base64.b64decode(x[3]).decode(),base64.b64decode(x[4]).decode())
 elif x[0]=='MERGE':actual[idx]['merges'].append(tuple(map(int,x[1:5])))
 elif x[0]=='COL':actual[idx]['widths'][int(x[1])]=float(x[2])
 elif x[0]=='ROW':actual[idx]['heights'][int(x[1])]=float(x[2])
with zipfile.ZipFile(a.ods) as z:
 root=E.fromstring(z.read('content.xml'));styles=E.fromstring(z.read('styles.xml')) if 'styles.xml' in z.namelist() else None
 tables=root.find(O+'body/'+O+'spreadsheet').findall(T+'table');assert len(tables)==count
 defs={}
 for x in (list(root.iter(S+'style'))+(list(styles.iter(S+'style')) if styles is not None else [])):
  props={k.split('}')[-1]:v for p in x for k,v in p.attrib.items()};defs[(x.get(S+'family'),x.get(S+'name'))]=props
 checks=0;styled=0;matches=0;merges=0;widths=0;heights=0;maxerr=0;miss=[]
 for idx,actuals in actual.items():
  table=tables[idx];assert actuals['name']==table.get(T+'name')
  expected={};expected_merge=[];c=0
  for col in table.iter(T+'table-column'):
   rep=int(col.get(T+'number-columns-repeated','1'));val=length(defs.get(('table-column',col.get(T+'style-name')),{}).get('column-width'))
   if col.get(T+'visibility')=='collapse':val=.01
   if val is not None:
    for at in range(c,min(c+rep,actuals['cols'])):
     err=abs(actuals['widths'][at]-val);assert err<.02,(idx,at,err);maxerr=max(maxerr,err);widths+=1
   c+=rep
  r=1
  for row in table.iter(T+'table-row'):
   rep=int(row.get(T+'number-rows-repeated','1'));c=0
   val=length(defs.get(('table-row',row.get(T+'style-name')),{}).get('row-height'))
   if row.get(T+'visibility') in ('collapse','filter'):val=.01
   if val is not None:
    for rr in range(r,min(r+rep,actuals['rows']+1)):
     err=abs(actuals['heights'][rr]-val);assert err<.02,(idx,rr,err);maxerr=max(maxerr,err);heights+=1
   for cell in row:
    if cell.tag not in (T+'table-cell',T+'covered-table-cell'):continue
    nr=int(cell.get(T+'number-columns-repeated','1'));cs=int(cell.get(T+'number-columns-spanned','1'));rs=int(cell.get(T+'number-rows-spanned','1'))
    if cell.tag==T+'covered-table-cell':raw=display=''
    else:
     typ=cell.get(O+'value-type','');paras=cell.findall(TX+'p');display='\n'.join(text(v)for v in paras)
     prop={'date':'date-value','time':'time-value','boolean':'boolean-value','string':'string-value'}.get(typ,'value');raw=cell.get(O+prop,'')
     if not raw or typ=='string':raw=display or raw
     if not paras and not display:display=raw
     if cs>1 or rs>1:
      for rr in range(r,r+rep):
       for cc in range(c,c+nr):expected_merge.append((rr,cc,rr+rs-1,cc+cs-1))
    if raw or display:
     for rr in range(r,min(r+rep,101)):
      for cc in range(c,min(c+nr,128)):expected[rr,cc]=(raw,display)
    c+=nr
   r+=rep
  assert set(expected)==set(actuals['cells']),(idx, len(expected),len(actuals['cells']),sorted(set(expected)-set(actuals['cells']))[:5],sorted(set(actuals['cells'])-set(expected))[:5])
  for key,v in expected.items():
   checks+=1
   if actuals['cells'][key]==v:matches+=1
   else:miss.append((idx,key,v,actuals['cells'][key]))
  assert sorted(expected_merge)==sorted(actuals['merges']),(idx,expected_merge,actuals['merges'])
  merges+=len(expected_merge)
print(json.dumps({'totalSheets':count,'testedSheets':len(actual),'sourceRawDisplayPairs':checks,'exactPairs':matches,'mergedRanges':merges,'columnWidthsCompared':widths,'rowHeightsCompared':heights,'maxGeometryErrorLogicalPx':maxerr,'mismatchExamples':miss[:8]},indent=2))
assert not miss

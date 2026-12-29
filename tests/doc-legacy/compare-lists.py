#!/usr/bin/env python3
"""Independent real DOCX import oracle for visible source labels and cell paragraph structure."""
import base64, collections, difflib, json, re, zipfile,argparse
from pathlib import Path
from lxml import etree as E
p=argparse.ArgumentParser();p.add_argument('name');p.add_argument('--model',default='build/qa17-source');p.add_argument('--lo',default='reference/doc-table-docx');p.add_argument('--strict',action='store_true');a=p.parse_args()
N={'w':'http://schemas.openxmlformats.org/wordprocessingml/2006/main'};W='{'+N['w']+'}'
def text(p):
 return ''.join((x.text or '') if x.tag==W+'t' else '\t' if x.tag==W+'tab' else '\n' for x in p.xpath('.//w:t|.//w:tab|.//w:br',namespaces=N))
def val(p,path,default=''):
 q=p.find(path,namespaces=N);return q.get(W+'val',default) if q is not None else default
def norm(x):return ' '.join(x.split())
def formatnum(n,fmt):
 if fmt=='decimal':return str(n)
 if fmt in ('lowerLetter','upperLetter'):
  s=''
  while n>0:n-=1;s=chr((65 if fmt=='upperLetter' else 97)+n%26)+s;n//=26
  return s
 if fmt in ('lowerRoman','upperRoman'):
  s=''
  for k,t in [(1000,'M'),(900,'CM'),(500,'D'),(400,'CD'),(100,'C'),(90,'XC'),(50,'L'),(40,'XL'),(10,'X'),(9,'IX'),(5,'V'),(4,'IV'),(1,'I')]:
   while n>=k:s+=t;n-=k
  return s.lower() if fmt=='lowerRoman' else s
 return ''
with zipfile.ZipFile(Path(a.lo)/(a.name+'.docx')) as z:
 r=E.fromstring(z.read('word/document.xml'));nr=E.fromstring(z.read('word/numbering.xml'))
abstract={q.get(W+'abstractNumId'):{int(l.get(W+'ilvl')):l for l in q.xpath('./w:lvl',namespaces=N)} for q in nr.xpath('./w:abstractNum',namespaces=N)}
nums={q.get(W+'numId'):(abstract[val(q,'w:abstractNumId')],{int(l.get(W+'ilvl')):l for l in q.xpath('./w:lvlOverride',namespaces=N)}) for q in nr.xpath('./w:num',namespaces=N)}
counts={};refs=[];bulletmap={'\uf0b7':'•','\uf0a7':'▪','\uf0d8':'➢','\uf0fc':'✓'}
for q in r.xpath('//w:p[w:pPr/w:numPr/w:numId[@w:val!="0"]]',namespaces=N):
 np=q.find('w:pPr/w:numPr',namespaces=N);nid=val(np,'w:numId');i=int(val(np,'w:ilvl','0'));levels,over=nums[nid];l=levels[i];fmt=val(l,'w:numFmt');pattern=val(l,'w:lvlText');counter=counts.setdefault(nid,{})
 for k in list(counter):
  if k>i:counter.pop(k)
 start=int(val(over[i],'w:startOverride',val(l,'w:start','1'))) if i in over else int(val(l,'w:start','1'));counter[i]=counter.get(i,start-1)+1
 if fmt=='bullet':label=''.join(bulletmap.get(c,c) for c in pattern)
 elif fmt=='none':label=''
 else:
  label=re.sub(r'%([1-9])',lambda m:formatnum(counter.get(int(m.group(1))-1,int(val(levels[int(m.group(1))-1],'w:start','1'))),val(levels[int(m.group(1))-1],'w:numFmt')),pattern)
 if label:refs.append((norm(text(q)),label.strip()))
native=[];cells=collections.defaultdict(list)
for line in (Path(a.model)/(a.name+'.tsv')).read_text().splitlines():
 kind,t,rn,c,pno,txt,lbl,*_=line.split('\t');s=base64.b64decode(txt).decode();label=base64.b64decode(lbl).decode().strip()
 if label:native.append((norm(s),label))
 if kind=='cell':cells[(int(t),int(rn),int(c))].append(s)
refcells={};rn=0
for tid,t in enumerate(r.xpath('//w:tbl',namespaces=N),1):
 for row in t.xpath('./w:tr',namespaces=N):
  rn+=1
  for ci,c in enumerate(row.xpath('./w:tc',namespaces=N),1):refcells[(tid,rn,ci)]=[text(p) for p in c.xpath('./w:p',namespaces=N)]
seq=difflib.SequenceMatcher(None,native,refs,autojunk=False)
matched=sum(b.size for b in seq.get_matching_blocks())
label_only_match=sum(b.size for b in difflib.SequenceMatcher(None,[x[1] for x in native],[x[1] for x in refs],autojunk=False).get_matching_blocks())
diff=[{'kind':op,'native':native[i:j],'reference':refs[k:l]} for op,i,j,k,l in seq.get_opcodes() if op!='equal']
rowmatch=sum(len(cells[k])==len(v) for k,v in refcells.items() if k in cells)
exactparagraph=sum([norm(s) for s in cells[k]]==[norm(s) for s in v] for k,v in refcells.items() if k in cells)
out={'name':a.name,'native_labels':len(native),'reference_labels':len(refs),'labels_with_paragraph_match':matched,'label_only_match':label_only_match,'native_cells':len(cells),'reference_cells':len(refcells),'cells_exact_paragraph_count':rowmatch,'cells_exact_normalized_paragraphs':exactparagraph,'native_empty_cell_paragraphs':sum(not norm(s) for v in cells.values() for s in v),'reference_empty_cell_paragraphs':sum(not norm(s) for v in refcells.values() for s in v),'label_differences':diff,'cell_paragraph_count_diffs':[{'key':k,'native':len(cells.get(k,[])),'reference':len(v)} for k,v in refcells.items() if len(cells.get(k,[]))!=len(v)]}
print(json.dumps(out,indent=2,ensure_ascii=False))
if a.strict:assert len(native)==len(refs)==label_only_match and len(cells)==len(refcells)==rowmatch, out

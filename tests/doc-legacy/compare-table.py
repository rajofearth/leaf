#!/usr/bin/env python3
"""Compare actual binary DOC table model against independent LibreOffice DOCX import/export.
No original documents or generated fake fixtures; source geometry is in physical points."""
import argparse, base64, json, re, zipfile
from lxml import etree as E
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--native',required=True);p.add_argument('--lo-docx',required=True);p.add_argument('--strict',action='store_true');a=p.parse_args()
n={'w':'http://schemas.openxmlformats.org/wordprocessingml/2006/main'}
with zipfile.ZipFile(a.lo_docx) as z:r=E.fromstring(z.read('word/document.xml'))
def para_text(p):
    return ''.join((x.text or '') if E.QName(x).localname=='t' else '\t' if E.QName(x).localname=='tab' else '\n' for x in p.xpath('.//w:t|.//w:tab|.//w:br',namespaces=n))
ref=[];rr=0
for tid,t in enumerate(r.xpath('//w:tbl',namespaces=n),1):
    for row in t.xpath('./w:tr',namespaces=n):
        rr+=1
        for i,c in enumerate(row.xpath('./w:tc',namespaces=n),1):
            w=c.xpath('./w:tcPr/w:tcW/@w:w',namespaces=n)
            ref.append((tid,rr,i,int(w[0])/20 if w else None,'\n'.join(para_text(p) for p in c.xpath('./w:p',namespaces=n))))
native=[]
for l in Path(a.native).read_text().splitlines():
    t,r,c,page,w,fill,s=l.split('\t');native.append((int(t),int(r),int(c),float(w),base64.b64decode(s).decode()))
norm=lambda t:' '.join(re.findall(r'\w+',t.casefold()))
matches=[]; errors=[]; diffs=[]
for i,(v,w) in enumerate(zip(native,ref),1):
    same=norm(v[-1])==norm(w[-1]);matches.append(same)
    if w[3] is not None:errors.append(abs(v[3]-w[3]))
    if not same or (w[3] is not None and abs(v[3]-w[3])>.1):diffs.append({'position':i,'native':v,'reference':w})
summary={'native_cells':len(native),'reference_cells':len(ref),'native_rows':len(set(v[1] for v in native)),'reference_rows':rr,'native_table_groups':len(set(v[0] for v in native)),'reference_tables':len(set(v[0] for v in ref)),'exact_normalized_text_cells':sum(matches),'max_abs_width_pt':round(max(errors),5) if errors else None,'width_matched_within_point_0_1':sum(x<=.1 for x in errors),'width_samples':len(errors)}
print(json.dumps({'summary':summary,'differences':diffs},indent=2))
if a.strict:assert len(native)==len(ref) and all(matches) and all(e<=.1 for e in errors) and summary['native_rows']==rr,summary

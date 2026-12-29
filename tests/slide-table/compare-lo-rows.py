#!/usr/bin/env python3
"""Compare actual native cell edge traces to long horizontal LibreOffice PDF vector rules.
Only compare slides whose tables have full-width horizontal rules per row."""
import argparse,json,pathlib,fitz
p=argparse.ArgumentParser();p.add_argument('pdf');p.add_argument('native');a=p.parse_args()
doc=fitz.open(a.pdf);results={}
for n in [4,5,24]:
 path=pathlib.Path(a.native)/f'ons-slide-{n:02d}-grid.tsv';lines=path.read_text().splitlines()
 x,y,w,h=map(float,lines[0].split('\t')[1:])
 native=sorted({round(float(l.split('\t')[3]),5)for l in lines[1:]}|{round(y+h,5)})
 lo=sorted({round(v['rect'].y0,5) for v in doc[n-1].get_drawings() if v['rect'].height<1 and v['rect'].width>w*.9 and y-2<=v['rect'].y0<=y+h+2})
 assert len(native)==len(lo),(n,native,lo)
 errors=[abs(x-z)for x,z in zip(native,lo)]
 results[n]={'native':native,'lo':lo,'max_error_pt':max(errors),'mean_error_pt':sum(errors)/len(errors)}
assert results[5]['max_error_pt']<.2
assert results[24]['max_error_pt']<1.5
print(json.dumps(results,indent=2))

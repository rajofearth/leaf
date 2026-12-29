#!/usr/bin/env python3
"""Compare publisher stored display strings to actual Calc shown-value CSV outputs.
No recomputation of formulas by Leaf. Normalize only surrounding blank padding."""
import argparse,base64,csv,json
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('dump');p.add_argument('csv');a=p.parse_args()
file=Path(a.dump);name=file.stem;folder=Path(a.csv);rows=[];matches=0;total=0;missing=0;diff=[]
norm=lambda s:s.strip().replace('\u00a0',' ').replace('\u2007',' ')
for line in file.read_text().splitlines():
 f=line.split('\t')
 if f[0]=='SHEET':
  sheet=f[2];path=folder/(name+'-'+sheet+'.csv');rows=list(csv.reader(path.open(encoding='utf-8-sig',newline=''))) if path.exists()else[]
 elif f[0]=='CELL':
  r,c=map(int,f[1:3]);raw,display=map(lambda x:base64.b64decode(x).decode(),f[3:5]);typ=int(f[5])
  if typ!=0:continue
  if r>len(rows)or c>=len(rows[r-1]):missing+=1;continue
  v=rows[r-1][c];total+=1;matches+=norm(v)==norm(display)
  if norm(v)!=norm(display):diff.append([sheet,r,c,raw,display,v])
print(json.dumps({'compared_numeric_cached_display':total,'exact_calc_display':matches,'missing_csv_positions':missing,'mismatch_examples':diff[:12]},indent=2))

#!/usr/bin/env python3
"""Actual Calc CSV comparison. CSV serialization strips grouping and insignificant zeroes; count exact strings separately from normalized numeric semantics."""
import sys,csv,base64,json,decimal,collections
from pathlib import Path
import math
D=lambda s:base64.b64decode(s).decode();dec=decimal.Decimal
p=Path(sys.argv[1]);folder=Path(sys.argv[2]);stem=sys.argv[3];cs=collections.Counter();miss=[];rows=None;sheet='';
def normalized(s):
 s=s.strip().replace(',','').replace(' ','').replace('\u00a0','');percent=s.endswith('%');s=s[:-1] if percent else s
 if s.startswith('(') and s.endswith(')'):s='-'+s[1:-1]
 try:return (dec(s),percent)
 except decimal.InvalidOperation:return None
for line in p.open():
 a=line.rstrip('\n').split('\t')
 if a[0]=='SHEET':
  sheet=D(a[2]);f=folder/(stem+'-'+sheet+'.csv');rows=list(csv.reader(f.open(encoding='utf-8-sig',newline=''))) if f.exists() else None;cs['sheets_exported']+=rows is not None
 elif a[0]=='CELL' and rows is not None and a[4]=='0' and a[5]=='false':
  r,c=int(a[1])-1,int(a[2]);src,shown=D(a[6]),D(a[7]);
  if r>=len(rows) or c>=len(rows[r]):cs['missing']+=1;continue
  value=rows[r][c].strip();shown=shown.strip();cs['numeric_compared']+=1;cs['exact_display_string']+=value==shown
  a1,b1=normalized(value),normalized(shown);same=value==shown or a1 is not None and b1 is not None and a1==b1;cs['same_after_csv_normalization']+=same
  if a1 is not None:
   cs['calc_parseable_numeric']+=1;calc=float(a1[0])/(100 if a1[1] else 1);source=float(src);cs['same_raw_numeric_with_tolerance']+=math.isclose(calc,source,rel_tol=1e-12,abs_tol=1e-9)
  if not same and len(miss)<12:miss.append([sheet,r+1,c,src,shown,value])
print(json.dumps(dict(cs,mismatch_examples=miss),indent=2,ensure_ascii=False))

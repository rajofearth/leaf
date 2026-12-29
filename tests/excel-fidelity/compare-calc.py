#!/usr/bin/env python3
"""Compare real cached-cell formatter outputs to Calc Save Cell Contents As Shown CSV.
Formula recalc errors aren't counted as a formatter regression; text padding ignored."""
import argparse,csv,collections,json,re
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument("old");p.add_argument("new");p.add_argument("csv_dir");a=p.parse_args()
def read(f):
 result={}
 for line in Path(f).read_text().splitlines():
  if line.startswith("CELL\t"):
   _,i,s,r,c,raw,disp=line.split("\t",6);result[(int(i),s,int(r),int(c))]=(raw,disp)
 return result
def norm(x):return x.replace("\u00a0"," ").replace("\u2007"," ").strip()
old,new=read(a.old),read(a.new);assert old.keys()==new.keys()
tabs={};stats=collections.Counter();changed=[];regress=[]
for key,(raw,out) in new.items():
 i,s,r,c=key;assert old[key][0]==raw
 k=(i,s)
 if k not in tabs:
  base="planning-apr2021" if i==0 else "planning-jan2026";p=Path(a.csv_dir)/(base+"-"+s+".csv")
  tabs[k]=list(csv.reader(p.open(encoding="utf-8-sig",newline=""))) if p.exists() else []
 rows=tabs[k]
 if r>len(rows) or c>=len(rows[r-1]):stats["missing_calc_cell"]+=1;continue
 oracle=norm(rows[r-1][c])
 if not oracle or oracle.startswith(("#NAME?","#VALUE!","#REF!","#DIV/0!","#N/A","#NUM!","#NULL!")):stats["empty_or_recalculation_error"]+=1;continue
 stats["compared"]+=1
 before,after=norm(old[key][1]),norm(out);oldok=before==oracle;newok=after==oracle
 stats["old_match"]+=oldok;stats["new_match"]+=newok
 if newok and not oldok:stats["fixed"]+=1;changed.append([i,s,r,c,raw,before,after,oracle])
 if oldok and not newok:stats["regressed"]+=1;regress.append([i,s,r,c,raw,before,after,oracle])
 if not oldok and not newok:stats["unmatched"]+=1
print(json.dumps({"stats":dict(stats),"fixed_examples":changed[:30],"regressions":regress[:30]},indent=2))
assert stats["fixed"]>0 and not stats["regressed"],"Calc display alignment regression"

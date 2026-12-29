"""Compare observed negative-crop PDF image geometry using raw record values independent of Leaf."""
from pathlib import Path
import math,struct,fitz
from xlrd.compdoc import CompDoc
c=CompDoc(Path('tests/real-fixtures/nasa-landwater.ppt').read_bytes())
d=c.get_named_stream('PowerPoint Document')
def rec(a):
 opt,t,n=struct.unpack_from('<HHI',d,a);return t,opt>>4,a+8,a+8+n
def kids(r):
 a=r[2]
 while a<r[3]:
  x=rec(a);yield x;a=x[3]
def child(r,t):return next((x for x in kids(r) if x[0]==t),None)
pdf=fitz.open('reference/ppt-pdf/nasa-landwater.pdf')
# This published fixture has one persist generation, validated source ordering by oracle.py.
slides=[x for x in kids((0,0,0,len(d))) if x[0]==1006]
n=0;errors=[]
for index,slide in enumerate(slides):
 g=child(child(child(slide,1036),0xf002),0xf003)
 for sp in kids(g):
  if sp[0]!=0xf004:continue
  opt=child(sp,0xf00b);anchor=child(sp,0xf010)
  if not opt or not anchor or anchor[3]-anchor[2]!=8:continue
  o={struct.unpack_from('<H',d,opt[2]+6*j)[0]&0x3fff:struct.unpack_from('<i',d,opt[2]+6*j+2)[0] for j in range(opt[1])}
  if 0x104 not in o:continue
  t,b,l,r=(o.get(k,0)/65536 for k in range(0x100,0x104))
  if min(t,b,l,r)>=0:continue
  y,x,x2,y2=(a/8 for a in struct.unpack_from('<4h',d,anchor[2]))
  w,h=(x2-x)/(1-l-r),(y2-y)/(1-t-b)
  physical=(x-l*w,y-t*h,x+(1-l)*w,y+(1-t)*h)
  actual=min((v['bbox'] for v in pdf[index].get_image_info()),key=lambda q:sum(abs(a-b) for a,b in zip(q,physical)))
  err=max(abs(a-b) for a,b in zip(physical,actual));errors.append(err);n+=1
  print(index+1, 'expected',tuple(round(q,3) for q in physical),'LO',tuple(round(q,3) for q in actual),'max_error_pt',round(err,3))
print('negative crop placements',n,'maximum geometry difference pt',max(errors))
assert n>=2 and max(errors)<.2

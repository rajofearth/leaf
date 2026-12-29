from pathlib import Path
from xlrd.compdoc import CompDoc
import struct,collections,json,fitz
U=lambda b,a:struct.unpack_from('<H',b,a)[0]
I=lambda b,a:struct.unpack_from('<I',b,a)[0]
S=lambda b,a:struct.unpack_from('<h',b,a)[0]
def sprms(b):
 a=0;out=[]
 while a+2<=len(b):
  code=U(b,a);a+=2;spra=code>>13
  if spra==6:
   if a>=len(b):break
   if code in (0xd608,0xd606):n=U(b,a);a+=2
   else:n=b[a];a+=1
  else:n={0:1,1:1,2:2,3:4,4:2,5:2,7:3}[spra]
  if a+n>len(b):break
  out.append((code,b[a:a+n]));a+=n
 return out
def audit(path):
 c=CompDoc(path.read_bytes());w=c.get_named_stream('WordDocument')
 table=c.get_named_stream('1Table' if U(w,10)&0x200 else '0Table')
 pos=32;pos+=2+2*U(w,pos);lw=U(w,pos);pos+=2;main=I(w,pos+12);hdd=I(w,pos+20);pos+=4*lw;pairs=U(w,pos);pos+=2
 def pair(n):
  f,l=struct.unpack_from('<II',w,pos+8*n);assert f+l<=len(table) or l==0;return table[f:f+l]
 clx=pair(33);a=0;prc=0
 while clx[a]==1:prc+=1;a+=3+U(clx,a+1)
 assert clx[a]==2
 n=(I(clx,a+1)-4)//12;a+=5;pieces=[];body=''
 for j in range(n):
  start=I(clx,a+4*j);end=I(clx,a+4*(j+1));p=a+4*(n+1)+j*8
  fc=I(clx,p+2);compress=bool(fc&0x40000000);raw=(fc&0x3fffffff)//(2 if compress else 1);width=1 if compress else 2
  if start<main:
   end=min(main,end);body+=w[raw:raw+(end-start)*width].decode('cp1252' if compress else 'utf-16le',errors='replace')
   pieces.append((start,end,raw,width,U(clx,p+6)))
 assert len(body)==main,(len(body),main)
 def fkp(idx,is_pap):
  b=pair(idx);count=(len(b)-4)//8;records=0;styles=collections.Counter();codes=collections.Counter();no_direct=0;text_ranges=[]
  assert len(b)==4+8*count
  for j in range(count):
   pn=I(b,(count+1)*4+j*4)&0x3fffff;page=w[pn*512:pn*512+512];assert len(page)==512
   k=page[-1];assert 0<k<=(29 if is_pap else 101)
   records+=k;base=4*(k+1)
   for z in range(k):
    fc=I(page,z*4);end=I(page,(z+1)*4);assert fc<end
    off=page[base+z*(13 if is_pap else 1)]*2;text_ranges.append((fc,end))
    if not off:no_direct+=1;continue
    if is_pap:
     cb=page[off];st=off+1
     if cb==0:cb=page[st];st+=1;size=cb*2
     else:size=cb*2-1
     if st+size>511 or size<2:continue
     styles[U(page,st)]+=1;grp=page[st+2:st+size]
    else:
     size=page[off];grp=page[off+1:off+1+size]
    codes.update(hex(code) for code,data in sprms(grp))
  return {'fkp_pages':count,'runs':records,'default_runs':no_direct,'style_ids':dict(styles),'common_sprms':codes.most_common(12)}
 sect=pair(6);ns=(len(sect)-4)//16;assert len(sect)==4+16*ns;sections=[]
 for j in range(ns):
  cp=I(sect,j*4);end=I(sect,(j+1)*4);off=I(sect,(ns+1)*4+j*12+2)
  p={'cp':cp,'end':end}
  if off!=0xffffffff:
   n=U(w,off);grp=w[off+2:off+2+n]
   for code,operand in sprms(grp):
    name={0xb01f:'page_width',0xb020:'page_height',0xb021:'left',0xb022:'right',0x9023:'top',0x9024:'bottom',0xb025:'gutter'}.get(code)
    if name and len(operand)==2:p[name]=(S(operand,0) if name in ('top','bottom') else U(operand,0))/20
  sections.append(p)
 stsh=pair(1);styles=U(stsh,2) if len(stsh)>=4 else 0
 fonts=pair(15);fc=U(fonts,0) if len(fonts)>=2 else 0
 ref=fitz.open(Path('reference/doc-study-pdf')/(path.stem+'.pdf'))
 controls={hex(k):body.count(chr(k)) for k in (1,7,11,12,13,19,20,21) if body.count(chr(k))}
 return {'file':path.name,'main_characters':main,'piece_count':len(pieces),'compressed_pieces':sum(x[3]==1 for x in pieces),'complex_prm_records':prc,'pieces_nonzero_prm':sum(bool(x[4]) for x in pieces),'header_story_chars':hdd,'body_controls':controls,'styles':styles,'font_count':fc,'sections':sections,'chpx':fkp(12,False),'papx':fkp(13,True),'LO_pages':len(ref),'LO_size':list(ref[0].rect)[2:]}
r=[audit(x) for x in sorted(Path('tests/real-fixtures/doc-study').glob('*.doc'))]
print(json.dumps(r,indent=2))

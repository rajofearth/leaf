package org.leafreader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.leafreader.CompoundFile.*;

/** Independent, bounded Word binary paginated paragraph/section model. Read-only;
 * no embedded object execution or external resource retrieval. */
final class LegacyDocLayout {
 final byte[] w,t,data;final int main,foot,header,pairs,pairOffset;
 final List<Piece> pieces=new ArrayList<>();final TreeMap<Integer,Range> pap=new TreeMap<>(),chp=new TreeMap<>();
 final List<Entry> styles=new ArrayList<>();final List<String> fonts=new ArrayList<>();final List<Sect> sections=new ArrayList<>();
 final Map<Integer,Fmt> styleCache=new HashMap<>();final IdentityHashMap<byte[],List<Prl>> prlCache=new IdentityHashMap<>();
 final WordSpec spec=new WordSpec();final DocumentEngine.TextDoc out=new DocumentEngine.TextDoc();
 final Map<Integer,Integer> noteAt=new HashMap<>();final Map<Integer,int[]> noteRanges=new LinkedHashMap<>();
 int defaultFont;String text;boolean complexBody;LegacyDocPictures pictures;LegacyDocLists lists;
 static final class Piece{final int cp,end,fc,bytes;Piece(int a,int b,int f,int n){cp=a;end=b;fc=f;bytes=n;}}
 static final class Range{final int end,style;final byte[] prl;Range(int e,int s,byte[] p){end=e;style=s;prl=p;}}
 static final class Sect{final int end;final WordSpec.Section s;Sect(int e,WordSpec.Section s){end=e;this.s=s;}}
 static final class Entry{int base=4095,type;String name="";byte[] pap=new byte[0],chp=new byte[0];}
 static final class Fmt{
  WordSpec.Format p=new WordSpec.Format();String align="left",font="Arial";boolean bold,italic,under,strike,sup,hidden,hasColor;int color=0xff000000,sz=22,lfo,ilvl;Integer highlight;
  Fmt copy(){Fmt f=new Fmt();f.p=p.copy();f.align=align;f.font=font;f.bold=bold;f.italic=italic;f.under=under;f.strike=strike;f.sup=sup;f.hidden=hidden;f.hasColor=hasColor;f.color=color;f.sz=sz;f.lfo=lfo;f.ilvl=ilvl;f.highlight=highlight;return f;}
  boolean same(Fmt f){return bold==f.bold&&italic==f.italic&&under==f.under&&strike==f.strike&&sup==f.sup&&hasColor==f.hasColor&&color==f.color&&sz==f.sz&&font.equals(f.font)&&Objects.equals(highlight,f.highlight);}
  DocumentEngine.Run run(int a,int b){return new DocumentEngine.Run(a,b,bold,italic,under,strike,color,hasColor,sup,sz,font,highlight);}
  WordSpec.Format format(){WordSpec.Format f=p.copy();f.fontHalfPoints=sz;f.family=font;return f;}
 }
 static final class Prl{final int code;final byte[] v;Prl(int c,byte[] d){code=c;v=d;}int u()throws IOException{return v.length>=2?u16(v,0):v.length==1?v[0]&255:0;}int s()throws IOException{return (short)u();}int l()throws IOException{return i32(v,0);}}
 LegacyDocLayout(byte[] w,byte[] t,byte[] data)throws IOException{
  this.w=w;this.t=t;this.data=data;if(u16(w,0)!=0xa5ec||u16(w,2)<0xc1||(u16(w,10)&0x8100)!=0)throw new IOException("Unsupported or encrypted Word binary");
  int p=32;p+=2+2*u16(w,p);int n=u16(w,p);p+=2;if(n<6)throw new IOException("Missing Word story counts");
  main=i32(w,p+12);foot=i32(w,p+16);header=i32(w,p+20);if(main<1||foot<0||header<0||(long)main+foot+header>DocumentEngine.MAX_TEXT)throw new IOException("Word story budget");
  p+=4*n;pairs=u16(w,p);pairOffset=p+2;check(w,pairOffset,pairs*8);if(pairs<34)throw new IOException("Missing Word FIB table");
 }
 static DocumentEngine.TextDoc load(File f)throws Exception{return open(f,false);}
 static DocumentEngine.TextDoc studyTables(File f)throws Exception{return open(f,true);}
 static DocumentEngine.TextDoc open(File f,boolean study)throws Exception{try(CompoundFile c=new CompoundFile(f)){
  if(!c.has("WordDocument")||c.entries.get("worddocument").size>32L*1024*1024)throw new IOException("Legacy Word stream budget");
  byte[] w=c.stream("WordDocument");String tab=(u16(w,10)&512)!=0?"1Table":"0Table";CompoundFile.Entry e=c.entries.get(tab.toLowerCase(Locale.ROOT));
  if(e==null||(long)w.length+e.size>32L*1024*1024)throw new IOException("Legacy Word stream budget");
  CompoundFile.Entry d=c.entries.get("data");if(d!=null&&(long)w.length+e.size+d.size>48L*1024*1024)throw new IOException("Legacy Word Data budget");
  return new LegacyDocLayout(w,c.stream(tab),d==null?new byte[0]:c.stream("Data")).read(study);
 }}
 byte[] pair(int i)throws IOException{if(i>=pairs)return new byte[0];int a=i32(w,pairOffset+i*8),n=i32(w,pairOffset+i*8+4);if(n==0)return new byte[0];check(t,a,n);return Arrays.copyOfRange(t,a,a+n);}
 void partial(){spec.partial=true;if(spec.unsupportedItems<Integer.MAX_VALUE)spec.unsupportedItems++;}
 List<Prl> prls(byte[] b)throws IOException{
  List<Prl> cached=prlCache.get(b);if(cached!=null)return cached;ArrayList<Prl> result=new ArrayList<>();int a=0;
  while(a+2<=b.length){int code=u16(b,a);a+=2;int spra=code>>>13,n;
   if(spra==6){if(code==0xd608||code==0xd606){n=u16(b,a);a+=2;if(n>0)n--;}else{check(b,a,1);n=b[a++]&255;if(code==0xc615&&n==255){partial();break;}}}
   else n=spra<=1?1:spra==3?4:spra==7?3:2;
   if(a>b.length-n){partial();break;}result.add(new Prl(code,Arrays.copyOfRange(b,a,a+n)));a+=n;
  }if(prlCache.size()<50000)prlCache.put(b,result);return result;
 }
 void loadPieces()throws IOException{
  byte[] b=pair(33);int a=0;while(a<b.length&&(b[a]&255)==1)a+=3+u16(b,a+1);
  if(a>=b.length||(b[a]&255)!=2)throw new IOException("Missing Word piece table");int len=i32(b,a+1);a+=5;
  if(len<16||(len-4)%12!=0||len>b.length-a)throw new IOException("Invalid Word piece table");
  int n=(len-4)/12,requested=main+foot+header;if(n>100000)throw new IOException("Word piece count limit");StringBuilder body=new StringBuilder(requested);
  for(int j=0;j<n;j++){int cp=i32(b,a+4*j),end=i32(b,a+4*j+4),p=a+4*(n+1)+8*j;if(cp>=requested)break;if(cp<0||end<=cp||cp!=body.length())throw new IOException("Invalid Word CP range");end=Math.min(end,requested);
   int raw=i32(b,p+2),bytes=(raw&0x40000000)!=0?1:2,fc=(raw&0x3fffffff)/(bytes==1?2:1);check(w,fc,(end-cp)*bytes);
   body.append(new String(w,fc,(end-cp)*bytes,bytes==1?LegacyOffice.ANSI:StandardCharsets.UTF_16LE));if(u16(b,p+6)!=0)partial();pieces.add(new Piece(cp,end,fc,bytes));}
  if(body.length()!=requested)throw new IOException("Truncated story");text=body.toString();
 }
 int fc(int cp)throws IOException{int lo=0,hi=pieces.size()-1;while(lo<=hi){int m=(lo+hi)>>>1;Piece p=pieces.get(m);if(cp<p.cp)hi=m-1;else if(cp>=p.end)lo=m+1;else return p.fc+(cp-p.cp)*p.bytes;}throw new IOException("Word CP outside story");}
 Range at(TreeMap<Integer,Range> map,int cp)throws IOException{int f=fc(cp);Map.Entry<Integer,Range> e=map.floorEntry(f);return e!=null&&f<e.getValue().end?e.getValue():null;}
 void loadFkp(int idx,boolean isPap)throws IOException{
  byte[] b=pair(idx);if(b.length<12||(b.length-4)%8!=0)throw new IOException("Invalid FKP directory");int pages=(b.length-4)/8;if(pages>20000)throw new IOException("Word FKP page limit");
  TreeMap<Integer,Range> map=isPap?pap:chp;Set<Integer> seen=new HashSet<>();
  for(int j=0;j<pages;j++){int pn=i32(b,4*(pages+1)+4*j)&0x3fffff;if(!seen.add(pn))continue;long off=(long)pn*512;if(off>w.length-512)throw new IOException("Word FKP page bounds");
   int p=(int)off,n=w[p+511]&255,base=p+4*(n+1);if(n<1||n>(isPap?29:101))throw new IOException("Word FKP count");
   for(int i=0;i<n;i++){int start=i32(w,p+i*4),end=i32(w,p+i*4+4);if(start<0||end<=start)throw new IOException("Word FKP range");
    int off2=(w[base+i*(isPap?13:1)]&255)*2,style=0;byte[] grp=new byte[0];
    if(off2!=0){int q=p+off2,cb=w[q++]&255,length;
     if(isPap){if(cb==0){if(q>=p+511)throw new IOException("PAPX bounds");cb=w[q++]&255;length=cb*2;}else length=cb*2-1;
       if(length<2||q>p+511-length)throw new IOException("PAPX bounds");style=u16(w,q);q+=2;length-=2;
     }else length=cb;
     if(length<0||q>p+511-length)throw new IOException("FKP property bounds");grp=Arrays.copyOfRange(w,q,q+length);
    }if(map.size()>=500000)throw new IOException("Word FKP run limit");map.put(start,new Range(end,style,grp));
   }
  }
 }
 void loadFonts()throws IOException{
  byte[] b=pair(15);if(b.length<4)return;int n=u16(b,0),p=4;if(n>1024)throw new IOException("Word font limit");
  for(int j=0;j<n;j++){check(b,p,1);int len=(b[p]&255)+1;check(b,p,len);String f=len>40?new String(b,p+40,(len-40)&~1,StandardCharsets.UTF_16LE):"";int z=f.indexOf(0);fonts.add(z>=0?f.substring(0,z):f);p+=len;}
 }
 String font(int id,String f){return id>=0&&id<fonts.size()&&!fonts.get(id).isEmpty()?fonts.get(id):f;}
 void loadStyles()throws IOException{
  byte[] b=pair(1);if(b.length<6)return;int head=u16(b,0),count=u16(b,2),base=u16(b,4);
  if(count>4096||base<10||head>b.length-2)throw new IOException("Word stylesheet bounds");if(head>=18)defaultFont=u16(b,14);int p=head+2;
  for(int j=0;j<count;j++){int len=u16(b,p);p+=2;check(b,p,len);int stop=p+len;Entry e=new Entry();styles.add(e);
   if(len>=base+4){int info=u16(b,p+2);e.type=info&15;e.base=info>>>4;int upx=u16(b,p+4)&15,a=p+base,chars=u16(b,a);a+=2;
    if(chars>256||a>stop-2*(chars+1)){partial();p=stop;continue;}
    e.name=new String(b,a,chars*2,StandardCharsets.UTF_16LE);a+=2*(chars+1);
    for(int k=0;k<upx;k++){if(a>stop-2){partial();break;}int size=u16(b,a);a+=2;if(size>stop-a){partial();break;}
      if(e.type==1&&k==0&&size>=2)e.pap=Arrays.copyOfRange(b,a+2,a+size);
      else if(e.type==1&&k==1||e.type==2&&k==0)e.chp=Arrays.copyOfRange(b,a,a+size);
      a+=size+(size&1);}
   }p=stop;
  }
 }
 Fmt defaults(){Fmt f=new Fmt();f.font=font(defaultFont,"Arial");f.p.line=240f;f.p.rule="auto";return f;}
 Fmt style(int id,Set<Integer> seen)throws IOException{
  Fmt old=styleCache.get(id);if(old!=null)return old.copy();if(id<0||id>=styles.size()||id==4095)return defaults();
  if(seen.size()>=64||!seen.add(id)){partial();return defaults();}Entry e=styles.get(id);Fmt f=e.base==4095?defaults():style(e.base,seen);
  if(e.type==1||e.type==2){apply(f,e.pap);apply(f,e.chp);}else if(e.type!=0)partial();seen.remove(id);styleCache.put(id,f.copy());return f;
 }
 static boolean toggle(boolean curr,int v){return v==0?false:v==1?true:v==129?!curr:curr;}
 void apply(Fmt f,byte[] grp)throws IOException{
  applyPrls(f,prls(grp));}
 void applyPrls(Fmt f,List<Prl> props)throws IOException{
  for(Prl r:props){int u=r.u();switch(r.code){
   case 0x2403:case 0x2461:f.align=u==1?"center":u==2?"right":u==3?"both":"left";break;
   case 0x2405:f.p.keepLines=u!=0;break;case 0x2406:f.p.keepNext=u!=0;break;case 0x2407:f.p.pageBreak=u!=0;break;
   case 0x2431:f.p.widow=u!=0;break;case 0x242a:f.p.suppressHyphen=u!=0;break;
   case 0x840e:case 0x845d:f.p.right=r.s()/20f;break;case 0x840f:case 0x845e:f.p.left=r.s()/20f;break;case 0x8411:case 0x8460:f.p.first=r.s()/20f;break;
   case 0xa413:f.p.before=u/20f;break;case 0xa414:f.p.after=u/20f;break;
   case 0x6412:if(r.v.length==4){int line=(short)u,m=u16(r.v,2);f.p.line=(float)Math.abs(line);f.p.rule=m!=0?"auto":line<0?"exact":"atLeast";}break;
   case 0x2416:case 0x2417:break;case 0x460b:f.lfo=(short)u;break;case 0x260a:f.ilvl=u;break;
   case 0x6646:partial();break;
   case 0x0835:f.bold=toggle(f.bold,u);break;case 0x0836:f.italic=toggle(f.italic,u);break;case 0x0837:case 0x2a53:f.strike=toggle(f.strike,u);break;
   case 0x083c:f.hidden=toggle(f.hidden,u);break;case 0x2a3e:f.under=u!=0;break;case 0x2a48:f.sup=u==1;break;
   case 0x4a43:if(u>=2&&u<=600)f.sz=u;break;case 0x4a4f:f.font=font(u,f.font);break;
   case 0x2a0c:case 0x2a42:int[] colors={0xff000000,0xff000000,0xff0000ff,0xff00ffff,0xff00ff00,0xffff00ff,0xffff0000,0xffffff00,0xffffffff,0xff000080,0xff008080,0xff008000,0xff800080,0xff800000,0xff808000,0xff808080,0xffc0c0c0};
    if(r.code==0x2a0c){f.highlight=u>0&&u<colors.length?colors[u]:null;}else if(u>0&&u<colors.length){f.hasColor=true;f.color=colors[u];}else if(u==0)f.hasColor=false;break;
   case 0x6870:if(r.v.length==4){int rgb=r.l();if((rgb&0xff000000)==0){f.color=0xff000000|((rgb&255)<<16)|(rgb&0xff00)|((rgb>>>16)&255);f.hasColor=true;}else f.hasColor=false;}break;
   default:break;
  }}
 }
 List<Prl> expanded(byte[] grp)throws IOException{
  ArrayList<Prl> out=new ArrayList<>();HashSet<Integer> hops=new HashSet<>();
  while(true){boolean next=false;for(Prl r:prls(grp)){if(r.code==0x6646||r.code==0x646b){int off=r.l();if(hops.size()>=16||!hops.add(off))throw new IOException("Word cyclic extended paragraph properties");int n=u16(data,off);check(data,off+2,n);grp=Arrays.copyOfRange(data,off+2,off+2+n);next=true;break;}out.add(r);if(out.size()>2048)throw new IOException("Word extended paragraph property limit");}if(!next)return out;}
 }
 List<Prl> markerProperties(int marker)throws IOException{Range r=at(pap,marker);return r==null?Collections.emptyList():expanded(r.prl);}
 Fmt paragraphAt(int marker)throws IOException{Range p=at(pap,marker);Fmt f=style(p==null?0:p.style,new HashSet<>());List<Prl> direct=p==null?Collections.emptyList():expanded(p.prl);applyPrls(f,direct);if(lists!=null&&marker<main&&f.lfo!=0){LegacyDocLists.Level lvl=lists.get(f.lfo,f.ilvl);if(lvl!=null){Fmt base=style(p==null?0:p.style,new HashSet<>());apply(base,lvl.pap);applyPrls(base,direct);f=base;}}return f;}
 Fmt charFor(Range r,Fmt para)throws IOException{
  Fmt f=para.copy();if(r==null)return f;
  for(Prl p:prls(r.prl))if(p.code==0x4a30){
   int id=p.u();if(id>=0&&id<styles.size()&&styles.get(id).type==2){
    ArrayList<Entry> chain=new ArrayList<>();Set<Integer> seen=new HashSet<>();
    while(id!=4095&&id>=0&&id<styles.size()&&seen.add(id)&&seen.size()<64){Entry e=styles.get(id);if(e.type==2)chain.add(e);id=e.base;}
    for(int j=chain.size()-1;j>=0;j--)apply(f,chain.get(j).chp);
   }
  }apply(f,r.prl);return f;
 }
 void loadSections()throws IOException{
  byte[] b=pair(6);if(b.length<20||(b.length-4)%16!=0)throw new IOException("Invalid Word section table");
  int count=(b.length-4)/16;if(count>256)throw new IOException("Word section count limit");
  for(int j=0;j<count;j++){int end=Math.min(main,i32(b,4*(j+1))),off=i32(b,4*(count+1)+j*12+2);WordSpec.Section s=new WordSpec.Section();boolean restart=false;int pageStart=0;
   if(off!=-1){int len=u16(w,off);check(w,off+2,len);for(Prl r:prls(Arrays.copyOfRange(w,off+2,off+2+len))){int u=r.u();switch(r.code){
    case 0xb01f:s.width=u/20f;break;case 0xb020:s.height=u/20f;break;case 0xb021:s.left=u/20f;break;case 0xb022:s.right=u/20f;break;
    case 0x9023:s.top=Math.abs(r.s())/20f;break;case 0x9024:s.bottom=Math.abs(r.s())/20f;break;
    case 0xb017:s.headerDist=u/20f;break;case 0xb018:s.footerDist=u/20f;break;
    case 0x3011:restart=u!=0;break;case 0x501c:pageStart=u;break;case 0x3009:s.kind=u==0?"continuous":"nextPage";break;case 0x300a:s.titlePg=u!=0;break;
    case 0x500b:s.columns=u+1;if(s.columns>1)partial();break;case 0xb025:if(u!=0)partial();break;default:break;
   }}}
   if(restart)s.pageNumberStart=pageStart;if(s.width<100||s.height<100||s.width>2000||s.height>2000||s.left+s.right>s.width-36||s.top+s.bottom>s.height-36)throw new IOException("Unsupported Word section geometry");
   if(end>0)sections.add(new Sect(end,s));
  }if(sections.isEmpty()||sections.get(sections.size()-1).end!=main)throw new IOException("Missing final Word section");
 }
 void loadNotes()throws IOException{
  if(foot==0)return;byte[] ref=pair(2),txt=pair(3);
  if(ref.length<10||(ref.length-4)%6!=0){partial();return;}int n=(ref.length-4)/6;
  if(n>1000||txt.length<4*(n+2)){partial();return;}
  for(int j=0;j<n;j++){int cp=i32(ref,j*4),a=i32(txt,j*4),b=i32(txt,j*4+4);
   if(cp<0||cp>=main||a<0||b<a||b>foot){partial();continue;}int id=j+1;noteAt.put(cp,id);noteRanges.put(id,new int[]{main+a,main+b});spec.noteNumbers.put(id,id);
  }
 }
 static final class Built{final DocumentEngine.Block b;final WordSpec.Format f;final List<Integer> notes;Built(DocumentEngine.Block b,WordSpec.Format f,List<Integer> n){this.b=b;this.f=f;notes=n;}}
 Built paragraph(int start,int end,int marker,boolean note,int noteId)throws IOException{
  Fmt para=paragraphAt(marker);StringBuilder sb=new StringBuilder();ArrayList<DocumentEngine.Run> runs=new ArrayList<>();ArrayList<Integer> ids=new ArrayList<>();
  Fmt prior=null,ch=null;Range prevRange=null;int runStart=0;ArrayDeque<Boolean> fields=new ArrayDeque<>();
  for(int cp=start;cp<end;cp++){
   char c=text.charAt(cp);
   if(c==19){if(fields.size()>=32)throw new IOException("Word nested field limit");fields.push(false);continue;}
   if(c==20){if(!fields.isEmpty()){fields.pop();fields.push(true);}continue;}if(c==21){if(!fields.isEmpty())fields.pop();continue;}if(fields.contains(false))continue;
   if(c==1||c==7){complexBody=true;partial();if(c==7)c='\t';else continue;}if(c==11)c='\n';if(c=='\r'||c=='\f')continue;
   Range range=at(chp,cp);if(ch==null||range!=prevRange){ch=charFor(range,para);prevRange=range;}
   Fmt actual=ch;String add;
   if(c==2){Integer id=note?Integer.valueOf(noteId):noteAt.get(cp);if(id==null){partial();continue;}actual=ch.copy();actual.sup=true;add=Integer.toString(id);if(!note)ids.add(id);}
   else if(c=='\t'||c=='\n'||c>=32&&c!=127)add=String.valueOf(c);else continue;
   if(actual.hidden)continue;
   if(prior!=null&&!prior.same(actual)){runs.add(prior.run(runStart,sb.length()));runStart=sb.length();}
   if(prior==null||!prior.same(actual))prior=actual;sb.append(add);
  }
  if(prior!=null&&runStart<sb.length())runs.add(prior.run(runStart,sb.length()));if(!fields.isEmpty())partial();
  // Use actual dominant character style for layout base, paragraph style for blank lines.
  WordSpec.Format fmt=para.format();if(!runs.isEmpty()){DocumentEngine.Run biggest=runs.get(0);for(DocumentEngine.Run r:runs)if(r.end-r.start>biggest.end-biggest.start)biggest=r;fmt.family=biggest.family;fmt.fontHalfPoints=biggest.sizeHalfPoints;}
  if(lists!=null&&marker<main&&!note&&para.lfo!=0){LegacyDocLists.Label label=lists.next(para.lfo,para.ilvl);if(label!=null&&!label.text.isEmpty()){fmt.generatedLabel=label.text;Fmt chFmt=para.copy();if(label.style!=4095)chFmt=style(label.style,new HashSet<>());apply(chFmt,label.level.chp);if(label.level.nfc==23)chFmt.font="Arial";fmt.generatedLabelRun=chFmt.run(0,label.text.length());float hang=Math.max(0,-fmt.get(fmt.first,0));if(label.level.follow==0&&hang>0)fmt.listTab=hang;}else if(label==null)partial();}
  return new Built(new DocumentEngine.Block(sb.toString(),false,runs,para.align,null,null,false),fmt,ids);
 }
 static boolean has(List<Prl> props,int code)throws IOException{return property(props,code,0)!=0;}
 static int property(List<Prl> props,int code,int def)throws IOException{for(Prl p:props)if(p.code==code)def=p.v.length==4?p.l():p.u();return def;}
 void appendRow(List<List<Built>> cells,List<Prl> props,int tableId)throws IOException{
  int n=cells.size();if(n<1||n>63)throw new IOException("Legacy Word row cell bounds");
  float[] cols=new float[n];int[] spans=new int[n],fills=new int[n],vm=new int[n];Arrays.fill(spans,1);Arrays.fill(fills,-1);float[][] pads=new float[n][4];boolean border=false;float edge=0;ArrayList<Float> widths=new ArrayList<>();
  for(int i=0;i<n;i++)pads[i]=new float[]{5.4f,5.4f,0,0};
  for(Prl p:props){
   if(p.code==0xd608){byte[] v=p.v;int count=v.length>0?v[0]&255:0;if(count<1||count>63||v.length<1+2*(count+1))throw new IOException("Legacy Word TDefTable bounds");widths.clear();edge=(short)u16(v,1)/20f;int tc=1+2*(count+1);for(int i=0;i<count;i++){widths.add(((short)u16(v,3+2*i)-(short)u16(v,1+2*i))/20f);
    if(i<n&&tc+(i+1)*20<=v.length){int flags=u16(v,tc+i*20),hm=flags&3,vertical=(flags>>>5)&3;if(hm==1){int base=i-1;while(base>=0&&spans[base]==0)base--;if(base<0)throw new IOException("Legacy Word horizontal merge boundary");spans[base]++;spans[i]=0;}if(vertical==1)vm[i]=2;else if(vertical==3)vm[i]=1;if(((flags>>>2)&7)!=0)partial();for(int j=0;j<4;j++){int br=tc+i*20+4+j*4;if(v[br+1]!=0&&(v[br+1]&255)!=255)border=true;}}
   }}else if(p.code==0x9601)edge=(short)p.u()/20f-property(props,0x9602,0)/20f;
   else if(p.code==0x7621&&p.v.length==4){int at=p.v[0]&255,count=p.v[1]&255;float width=u16(p.v,2)/20f;if(at>widths.size()||widths.size()+count>63||width<=0)throw new IOException("Legacy Word TInsert bounds");for(int i=0;i<count;i++)widths.add(at+i,width);}
   else if(p.code==0x7623&&p.v.length==4){int at=p.v[0]&255,end=p.v[1]&255;float width=u16(p.v,2)/20f;if(end>widths.size()||at>=end||width<0)throw new IOException("Legacy Word TDxaCol bounds");for(int i=at;i<end;i++)widths.set(i,width);}
   else if(p.code==0x5622&&p.v.length==2){int at=p.v[0]&255,end=p.v[1]&255;if(end>widths.size()||at>=end)throw new IOException("Legacy Word TDelete bounds");widths.subList(at,end).clear();}
   else if(p.code==0x5624&&p.v.length==2){int at=p.v[0]&255,end=p.v[1]&255;if(end>n||at>=end)throw new IOException("Legacy Word TMerge bounds");spans[at]=end-at;for(int i=at+1;i<end;i++)spans[i]=0;}
   else if(p.code==0xd62b&&p.v.length==2){int i=p.v[0]&255,m=p.v[1]&255;if(i<n)vm[i]=m==3?1:m==1?2:0;}
  }
  if(widths.size()!=n)throw new IOException("Legacy Word row cell count mismatch: "+widths.size()+" vs "+n);for(int i=0;i<n;i++){cols[i]=widths.get(i);if(cols[i]<0||cols[i]>1600)throw new IOException("Legacy Word row width bounds");}
  for(Prl p:props){if(p.code==0xd605||p.code==0xd613){int step=p.code==0xd605?4:8;for(int q=0;q+step<=p.v.length;q+=step)if((p.v[q+step-3]&255)!=0&&(p.v[q+step-3]&255)!=255)border=true;}
   if((p.code==0xd634||p.code==0xd632)&&p.v.length==6){int a=p.code==0xd634?0:p.v[0]&255,b=p.code==0xd634?n:p.v[1]&255,side=p.v[2]&255,unit=p.v[3]&255;float width=unit==0?0:u16(p.v,4)/20f;if(unit!=0&&unit!=3)continue;for(int j=a;j<Math.min(n,b);j++){if((side&2)!=0)pads[j][0]=width;if((side&8)!=0)pads[j][1]=width;if((side&1)!=0)pads[j][2]=width;if((side&4)!=0)pads[j][3]=width;}}
   if(p.code==0xd612||p.code==0xd616||p.code==0xd60c||p.code>=0xd670&&p.code<=0xd672){int start=p.code==0xd616||p.code==0xd671?22:p.code==0xd60c||p.code==0xd672?44:0;for(int j=0;j*10+10<=p.v.length&&start+j<n;j++){int q=j*10,back=i32(p.v,q+4),pat=u16(p.v,q+8);if((back&0xff000000)==0&&pat==0)fills[start+j]=0xff000000|((back&255)<<16)|(back&0xff00)|((back>>>16)&255);else if(pat!=0)partial();}}
  }
  String[] texts=new String[n];ArrayList<List<DocumentEngine.Run>> runs=new ArrayList<>();ArrayList<WordSpec.Format> formats=new ArrayList<>();ArrayList<String> aligns=new ArrayList<>();ArrayList<List<WordSpec.CellParagraph>> paragraphs=new ArrayList<>();ArrayList<Integer> notes=new ArrayList<>();
  for(int i=0;i<n;i++){StringBuilder txt=new StringBuilder();ArrayList<DocumentEngine.Run> rr=new ArrayList<>();ArrayList<WordSpec.CellParagraph> pp=new ArrayList<>();for(Built b:cells.get(i)){if(!pp.isEmpty())txt.append('\n');int base=txt.length();txt.append(b.b.text);for(DocumentEngine.Run r:b.b.runs)rr.add(new DocumentEngine.Run(base+r.start,base+r.end,r.bold,r.italic,r.underline,r.strike,r.color,r.hasColor,r.superscript,r.sizeHalfPoints,r.family,r.highlightColor));pp.add(new WordSpec.CellParagraph(b.b,b.f));notes.addAll(b.notes);}texts[i]=txt.toString();runs.add(rr);paragraphs.add(pp);formats.add(pp.isEmpty()?new WordSpec.Format():pp.get(0).format);aligns.add(pp.isEmpty()?"left":pp.get(0).block.alignment);}
  int height=(short)property(props,0x9407,0);WordSpec.Row row=new WordSpec.Row(cols,spans,fills,Math.abs(height)/20f,has(props,0x3404),runs,formats,aligns);row.exact=height<0;row.vMerge=vm;row.pads=pads;row.paragraphs=paragraphs;row.table.id=tableId;row.table.left=pads[0][0];row.table.right=pads[0][1];row.table.indent=edge+row.table.left;row.table.border=border;
  DocumentEngine.Block block=DocumentEngine.Block.table(texts,row.header);spec.rows.put(block,row);out.addBlock(block);spec.formats.put(block,new WordSpec.Format());if(!notes.isEmpty())spec.blockNotes.put(block,notes);
 }
 DocumentEngine.Block inlinePicture(int cp,WordSpec.Format f,String align)throws IOException{
  if(pictures==null)return null;Range ch=at(chp,cp);if(ch==null)return null;int off=-1;for(Prl p:prls(ch.prl))if(p.code==0x6a03)off=p.l();if(off<0)return null;
  try{LegacyDocPictures.Pic p=pictures.inline(off);DocumentEngine.Block b=DocumentEngine.Block.image(p.key,"");if(p.bytes!=null)spec.rasterImages.put(p.key,p.bytes);else spec.emptyPictures.add(p.key);spec.drawings.put(b,new WordSpec.Drawing(p.width,p.height,align,f));return b;}catch(IOException ignored){partial();return null;}
 }
 void appendHeaderShape(WordSpec.Part part,int cp,WordSpec.Section sec)throws IOException{
  if(pictures==null)return;byte[] spa=pair(41);if(spa.length<34||(spa.length-4)%30!=0)return;int n=(spa.length-4)/30;if(n>1024)throw new IOException("Word header shape limit");
  for(int i=0;i<n;i++){if(i32(spa,4*i)!=cp-main-foot)continue;int a=4*(n+1)+26*i,id=i32(spa,a);byte[] bytes=pictures.byShape(id);if(bytes==null){partial();continue;}
   float l=i32(spa,a+4)/20f,t=i32(spa,a+8)/20f,w=i32(spa,a+12)/20f-l,h=i32(spa,a+16)/20f-t;int flags=u16(spa,a+20),bx=(flags>>>1)&3,by=(flags>>>3)&3,wr=(flags>>>5)&15;if(w<.75||h<.75||w>1584||h>1584||Math.abs(l)>2000||Math.abs(t)>2000||bx>2||by>2){partial();continue;}
   String key="doc-spa:"+id;spec.rasterImages.put(key,bytes);DocumentEngine.Block block=DocumentEngine.Block.image(key,"");WordSpec.Format f=new WordSpec.Format();WordSpec.Drawing d=new WordSpec.Drawing(w,h,"left",f);d.anchored=true;d.horizontal=bx==1?"page":bx==0?"margin":"column";d.vertical=by==1?"page":by==0?"margin":"paragraph";d.xOffset=l;d.yOffset=t;d.wrap=wr==1?"TopAndBottom":wr==3?"none":"square";d.behind=wr==3&&(flags&0x4000)!=0;spec.drawings.put(block,d);part.blocks.add(block);part.formats.add(f);
  }
 }
 void loadHeaders()throws IOException{
  if(header==0)return;byte[] b=pair(11);if(b.length<32||b.length%4!=0)return;int entries=b.length/4;byte[] dop=pair(31);if(dop.length>=2)spec.evenOdd=(u16(dop,0)&1)!=0;
  String[] previous=new String[6];Arrays.fill(previous,"");
  for(int si=0;si<sections.size();si++){WordSpec.Section sec=sections.get(si).s;String[] paths=previous.clone();for(int j=0;j<6;j++){int q=6+si*6+j;if(q+1>=entries-1)continue;int a=i32(b,q*4),end=i32(b,(q+1)*4);if(a<0||end<a||end>header)throw new IOException("Header story bounds");if(a==end)continue;
    WordSpec.Part part=new WordSpec.Part();int start=main+foot+a,stop=main+foot+end,p=start;for(int cp=start;cp<stop;cp++)if(text.charAt(cp)=='\r'||cp+1==stop){int pe=text.charAt(cp)=='\r'?cp:cp+1;Built r=paragraph(p,pe,cp,false,0);String raw=text.substring(p,pe);if(raw.contains("\u0013PAGE")&&r.b.text.trim().matches("[0-9]+")){String token="\u0001PAGE\u0001";ArrayList<DocumentEngine.Run> rr=new ArrayList<>();if(!r.b.runs.isEmpty()){DocumentEngine.Run old=r.b.runs.get(0);rr.add(new DocumentEngine.Run(0,token.length(),old.bold,old.italic,old.underline,old.strike,old.color,old.hasColor,old.superscript,old.sizeHalfPoints,old.family,old.highlightColor));}List<Prl> prp=markerProperties(cp);boolean frame=(short)property(prp,0x8418,0)==-8&&property(prp,0x8419,0)==1&&property(prp,0x261b,0)==0x60;
      r=new Built(new DocumentEngine.Block(token,false,rr,frame?"right":r.b.alignment,null,null,false),r.f,r.notes);if(frame)spec.rightPartFrames.add(r.b);}
     if(!r.b.text.trim().isEmpty()){part.blocks.add(r.b);part.formats.add(r.f);}for(int k=p;k<pe;k++)if(text.charAt(k)==8)appendHeaderShape(part,k,sec);else if(text.charAt(k)==1){DocumentEngine.Block pic=inlinePicture(k,r.f,r.b.alignment);if(pic!=null){part.blocks.add(pic);part.formats.add(r.f);}}p=cp+1;
    }String path="doc-story:"+si+":"+j;spec.parts.put(path,part);paths[j]=path;
   }
   sec.headerEven=paths[0];sec.headerPath=paths[1];sec.footerEven=paths[2];sec.footerPath=paths[3];sec.headerFirst=paths[4];sec.footerFirst=paths[5];previous=paths;
  }
 }
 DocumentEngine.TextDoc read(boolean study)throws IOException{
  out.word=spec;spec.partial=true;loadPieces();loadFonts();loadStyles();loadFkp(12,false);loadFkp(13,true);loadSections();loadNotes();if(study){try{if(pairs>74){int at=i32(w,pairOffset+73*8),len=i32(w,pairOffset+73*8+4);lists=new LegacyDocLists(t,at,len,pair(74));}}catch(IOException ignored){partial();}try{pictures=new LegacyDocPictures(w,data,pair(50));}catch(IOException ignored){partial();}loadHeaders();}
  // Explicitly retain original reflow for unimplemented table/object layouts, rather than pretending fidelity.
  String story=text.substring(0,main);if(!study&&(story.indexOf(7)>=0||story.indexOf(1)>=0))throw new IOException("Legacy Word tables/drawings require native structural layout");
  int start=0,si=0,tableId=0;boolean pageBreak=false,inTable=false;
  ArrayList<List<Built>> rowCells=new ArrayList<>();ArrayList<Built> cell=new ArrayList<>();
  for(int cp=0;cp<main;cp++){char c=text.charAt(cp);if(c!='\r'&&c!='\f'&&c!=7&&cp+1!=main)continue;int end=c=='\r'||c=='\f'||c==7?cp:cp+1;
   List<Prl> props=markerProperties(cp);boolean table=has(props,0x2416),ttp=has(props,0x2417);int depth=property(props,0x6649,table?1:0);
   if(table&&depth!=1)throw new IOException("Nested legacy Word tables require native structural layout");
   if(table){if(!inTable){tableId++;inTable=true;}if(ttp){if(c!=7||start!=end||!cell.isEmpty()||rowCells.isEmpty())throw new IOException("Invalid legacy Word table structure");appendRow(rowCells,props,tableId);rowCells.clear();}else{Built b=paragraph(start,end,cp,false,0);if(c==7){cell.add(b);rowCells.add(cell);cell=new ArrayList<>();}else cell.add(b);} }
   else {if(!cell.isEmpty()||!rowCells.isEmpty()||c==7)throw new IOException("Incomplete legacy Word table row");inTable=false;Built b=paragraph(start,end,cp,false,0);if(pageBreak){b.f.pageBreak=true;pageBreak=false;}if(c=='\f'&&cp+1<sections.get(si).end)pageBreak=true;DocumentEngine.Block pic=null;if(study&&end-start==1&&text.charAt(start)==1)pic=inlinePicture(start,b.f,b.b.alignment);if(pic!=null){out.addBlock(pic);spec.formats.put(pic,b.f);}else{out.addBlock(b.b);spec.formats.put(b.b,b.f);if(!b.notes.isEmpty())spec.blockNotes.put(b.b,b.notes);}}
   if(cp+1>=sections.get(si).end){spec.section(sections.get(si).s,out.blocks.size());if(si+1<sections.size())si++;}
   start=cp+1;if(out.limited)break;
  }
  for(Map.Entry<Integer,int[]> entry:noteRanges.entrySet()){
   int id=entry.getKey(),a=entry.getValue()[0],end=entry.getValue()[1];WordSpec.Part part=new WordSpec.Part();int p=a;
   for(int cp=a;cp<end;cp++)if(text.charAt(cp)=='\r'||cp+1==end){
    Built b=paragraph(p,text.charAt(cp)=='\r'?cp:cp+1,cp,true,id);
    if(!b.b.text.trim().isEmpty()){part.blocks.add(b.b);part.formats.add(b.f);}p=cp+1;
   }if(!part.blocks.isEmpty())spec.footnotes.put(id,part);
  }
  if(header>0){String hs=text.substring(main+foot,main+foot+header);for(int i=0;i<hs.length();i++)if(hs.charAt(i)>=32&&!Character.isWhitespace(hs.charAt(i))){partial();break;}}
  if(!study&&complexBody)throw new IOException("Legacy Word tables/drawings require native structural layout");
  if(out.blocks.isEmpty())throw new IOException("No native Word paragraphs");return out;
 }
}

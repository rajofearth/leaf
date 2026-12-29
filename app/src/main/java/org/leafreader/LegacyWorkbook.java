package org.leafreader;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;
import static org.leafreader.CompoundFile.*;
/** Read-only BIFF8 source cells and formatting, streamed sheet windows; no macro execution or formula evaluation. */
final class LegacyWorkbook implements Closeable {
 final byte[] data;final List<DocumentEngine.Sheet> sheets=new ArrayList<>();final ArrayList<Integer> offsets=new ArrayList<>();final List<String> strings=new ArrayList<>();final SheetStyles styles;final LinkedHashMap<Integer,LayoutInfo> layouts=new LinkedHashMap<>(3,.75f,true);
 static class SegmentReader {final ArrayList<byte[]> chunks;int chunk,pos;SegmentReader(ArrayList<byte[]> a){chunks=a;}
  boolean boundary(){return chunk<chunks.size()&&pos>=chunks.get(chunk).length;}
  void advance()throws IOException{while(chunk<chunks.size()&&pos>=chunks.get(chunk).length){chunk++;pos=0;}if(chunk>=chunks.size())throw new EOFException("Shared string truncated.");}
  int get()throws IOException{advance();return chunks.get(chunk)[pos++]&255;}int us()throws IOException{return get()|(get()<<8);}long ui()throws IOException{return us()|((long)us()<<16);}
  String string()throws IOException{int nch=us(),flags=get();int runs=(flags&8)!=0?us():0;long ext=(flags&4)!=0?ui():0;boolean wide=(flags&1)!=0;StringBuilder b=new StringBuilder(nch);
   for(int i=0;i<nch;i++){if(boundary()){advance();wide=(get()&1)!=0;}int low=get();int high=wide?get():0;b.append((char)(low|(high<<8)));}
   long skip=(long)runs*4+ext;if(skip>8_000_000)throw new IOException("Shared string extension limit.");for(long i=0;i<skip;i++)get();return b.toString();
  }
 }
 LegacyWorkbook(File f)throws Exception{try(CompoundFile c=new CompoundFile(f)){data=c.stream(c.has("Workbook")?"Workbook":"Book");}
  if(u16(data,0)!=0x0809||u16(data,4)!=0x0600)throw new IOException("Only Excel BIFF8 (97–2003) preview is supported.");
  BiffStyles biff=new BiffStyles();for(int p=0;p+4<=data.length;){int type=u16(data,p),len=u16(data,p+2),start=p+4;check(data,start,len);
   if(type==0x002f)throw new IOException("Encrypted Excel workbook unsupported.");biff.record(type,data,start,len);
   if(type==0x0085&&len>=8){int offset=i32(data,start),flags=data[start+6]&255,format=data[start+7]&255;int nameBytes=flags*((format&1)!=0?2:1);if(nameBytes<=len-8&&offset>=0&&offset<data.length&&data[start+5]==0){String name=(format&1)!=0?new String(data,start+8,nameBytes,StandardCharsets.UTF_16LE):new String(data,start+8,nameBytes,StandardCharsets.ISO_8859_1);if(sheets.size()>=256)throw new IOException("BIFF8 sheet inventory limit.");sheets.add(new DocumentEngine.Sheet(name,"",(data[start+4]&3)!=0));offsets.add(offset);}}
   if(type==0x00fc){
    ArrayList<byte[]> seg=new ArrayList<>();seg.add(Arrays.copyOfRange(data,start,start+len));int next=start+len;
    while(next+4<=data.length&&u16(data,next)==0x003c){int n=u16(data,next+2);check(data,next+4,n);seg.add(Arrays.copyOfRange(data,next+4,next+4+n));next+=4+n;}
    SegmentReader r=new SegmentReader(seg);r.ui();long count=r.ui();if(count>250000)throw new IOException("Excel shared string limit.");int chars=0;for(int j=0;j<count;j++){String s=r.string();chars+=s.length();if(chars>8_000_000)throw new IOException("Excel shared string budget.");strings.add(s);}p=next;continue;
   }
   p=start+len;if(type==0x000a)break;
  }if(sheets.isEmpty())throw new IOException("No BIFF8 worksheet.");styles=biff.finish();
 }
 static final class LayoutInfo{final SheetLayout layout=new SheetLayout();final short[] colStyles=new short[256];final Map<Integer,Short> rowStyles=new HashMap<>();LayoutInfo(short normal){Arrays.fill(colStyles,normal);}}
 short style(int n){return (short)(n>=0&&n<styles.styles.size()?n:Math.min(15,styles.styles.size()-1));}
 LayoutInfo layout(int sheet)throws Exception{LayoutInfo old=layouts.get(sheet);if(old!=null)return old;if(sheet<0||sheet>=offsets.size())throw new IOException("Invalid sheet.");LayoutInfo info=new LayoutInfo(style(15));SheetLayout m=info.layout;int mdw=styles.normalDigitWidth();m.defaultWidth=SheetLayout.defaultWidth(mdw);boolean std=false,frozen=false;int records=0;for(int p=offsets.get(sheet);p+4<=data.length;){if(++records>2_000_000)throw new IOException("Sheet metadata budget");int type=u16(data,p),len=u16(data,p+2),s=p+4;check(data,s,len);p=s+len;if(type==0x000a)break;
   if(type==0x0055&&len>=2&&!std)m.defaultWidth=Math.min(4096,u16(data,s)*mdw+5);
   else if(type==0x0099&&len>=2){m.defaultWidth=SheetLayout.width(u16(data,s)/256f,mdw);std=true;}
   else if(type==0x0225&&len>=4)m.defaultHeight=SheetLayout.height(u16(data,s+2)/20f);
   else if(type==0x007d&&len>=10){int first=u16(data,s),last=Math.min(255,u16(data,s+2));float w=(u16(data,s+8)&1)!=0?.01f:SheetLayout.width(u16(data,s+4)/256f,mdw);for(int c=first;c<=last;c++){m.widths.put(c,w);info.colStyles[c]=style(u16(data,s+6));}}
   else if(type==0x0208&&len>=16){int row=u16(data,s)+1,flags=u16(data,s+12);float h=(flags&32)!=0?.01f:SheetLayout.height((u16(data,s+6)&0x7fff)/20f);if(m.heights.size()<65536&&Math.abs(h-m.defaultHeight)>.001f)m.heights.put(row,h);if((flags&128)!=0&&info.rowStyles.size()<65536)info.rowStyles.put(row,style(u16(data,s+14)&4095));}
   else if(type==0x00e5&&len>=2){int count=Math.min(u16(data,s),(len-2)/8);for(int i=0;i<count&&m.merges.size()<4000;i++){int at=s+2+i*8,r1=u16(data,at)+1,r2=u16(data,at+2)+1,c1=u16(data,at+4),c2=u16(data,at+6);if(r2>=r1&&c2>=c1&&c2<=255)m.merges.add(new SheetLayout.Merge(r1,c1,r2,c2));}}
   else if(type==0x023e&&len>=2){int flags=u16(data,s);m.showGridLines=(flags&2)!=0;frozen=(flags&8)!=0;if(len>=12){int zoom=u16(data,s+10);if(zoom>=10&&zoom<=400)m.initialZoom=Math.max(.5f,Math.min(2.5f,zoom/100f));}}
   else if(type==0x0041&&len>=4&&frozen){m.freezeCols=Math.min(32,u16(data,s));m.freezeRows=Math.min(32,u16(data,s+2));}
   else if(type==0x00a0&&len>=4){int den=u16(data,s+2);if(den>0)m.initialZoom=Math.max(.5f,Math.min(2.5f,(float)u16(data,s)/den));}
  }layouts.put(sheet,info);while(layouts.size()>2)layouts.remove(layouts.keySet().iterator().next());return info;
 }
 interface CellSink{void cell(int row,int col,short style,byte type,String value,boolean blank)throws IOException;}
 String unicode(int pos,int end)throws IOException{if(pos+3>end)throw new IOException("Truncated BIFF string.");int n=u16(data,pos),flags=data[pos+2]&255;pos+=3;int bytes=n*((flags&1)!=0?2:1);if(pos>end-bytes)throw new IOException("Truncated BIFF string.");return new String(data,pos,bytes,(flags&1)!=0?StandardCharsets.UTF_16LE:StandardCharsets.ISO_8859_1);}
 static double rk(int bits){double x=(bits&2)!=0?(bits>>2):Double.longBitsToDouble(((long)(bits&0xfffffffc))<<32);return (bits&1)!=0?x/100.0:x;}
 static String num(double x){return Double.isFinite(x)?(x==Math.rint(x)&&Math.abs(x)<9e15?Long.toString((long)x):Double.toString(x)):"";}
 static String error(int x){switch(x){case 0:return "#NULL!";case 7:return "#DIV/0!";case 15:return "#VALUE!";case 23:return "#REF!";case 29:return "#NAME?";case 36:return "#NUM!";case 42:return "#N/A";default:return "#ERROR";}}
 void visit(int sheet,CellSink consumer,java.util.function.BooleanSupplier canceled)throws Exception{
  if(sheet<0||sheet>=offsets.size())throw new IOException("Invalid sheet.");int formulaRow=-1,formulaCol=-1;short formulaStyle=0;int records=0;
  for(int p=offsets.get(sheet);p+4<=data.length;){if(++records>2_000_000||canceled.getAsBoolean())throw new IOException("Sheet scan canceled or exceeds budget.");int type=u16(data,p),len=u16(data,p+2),s=p+4;check(data,s,len);p=s+len;if(type==0x000a)break;
   if(type==0x0207&&formulaRow>0){ArrayList<byte[]> seg=new ArrayList<>();seg.add(Arrays.copyOfRange(data,s,p));while(p+4<=data.length&&u16(data,p)==0x003c){int n=u16(data,p+2);check(data,p+4,n);seg.add(Arrays.copyOfRange(data,p+4,p+4+n));p+=4+n;if(seg.size()>16)throw new IOException("Formula text continuation budget");}consumer.cell(formulaRow,formulaCol,formulaStyle,(byte)1,new SegmentReader(seg).string(),false);formulaRow=-1;continue;}
   if(len<6)continue;int row=u16(data,s)+1,col=u16(data,s+2);if(col>255)continue;short xf=style(u16(data,s+4));String v=null;byte cellType=0;boolean blank=false;
   switch(type){
    case 0x00fd:if(len>=10){int id=i32(data,s+6);if(id>=0&&id<strings.size())v=strings.get(id);cellType=1;}break;
    case 0x0203:if(len>=14)v=num(Double.longBitsToDouble(i64(data,s+6)));break;
    case 0x027e:if(len>=10)v=num(rk(i32(data,s+6)));break;
    case 0x00bd:if(len>=12){int last=Math.min(255,u16(data,p-2)),k=0;for(int q=s+4;q+6<=p-2&&col+k<=last;q+=6,k++)consumer.cell(row,col+k,style(u16(data,q)),(byte)0,num(rk(i32(data,q+2))),false);}break;
    case 0x0201:v="";blank=true;break;
    case 0x00be:if(len>=8){int last=Math.min(255,u16(data,p-2)),k=0;for(int q=s+4;q+2<=p-2&&col+k<=last;q+=2,k++)consumer.cell(row,col+k,style(u16(data,q)),(byte)0,"",true);}break;
    case 0x0204:if(len>=9){v=unicode(s+6,p);cellType=1;}break;
    case 0x0205:if(len>=8){cellType=(byte)(data[s+7]==0?2:3);v=cellType==2?(data[s+6]==0?"FALSE":"TRUE"):error(data[s+6]&255);}break;
    case 0x0006:if(len>=14){formulaRow=-1;if((data[s+12]&255)==255&&(data[s+13]&255)==255){int x=data[s+6]&255;if(x==0){formulaRow=row;formulaCol=col;formulaStyle=xf;}else if(x==1){v=data[s+8]==0?"FALSE":"TRUE";cellType=2;}else if(x==2){v=error(data[s+8]&255);cellType=3;}else{v="";cellType=1;}}else v=num(Double.longBitsToDouble(i64(data,s+6)));}break;
   }if(v!=null)consumer.cell(row,col,xf,cellType,v,blank);
  }
 }
 DocumentEngine.SheetPage page(int sheet,int start,int firstCol)throws Exception{if(start<1||firstCol<0||firstCol>255)throw new IOException("Invalid BIFF8 window");LayoutInfo info=layout(sheet);DocumentEngine.SheetPage p=new DocumentEngine.SheetPage(start,firstCol);p.layout=info.layout;p.styles=styles;for(int r=0;r<DocumentEngine.PAGE_ROWS;r++)for(int c=0;c<DocumentEngine.COLS&&firstCol+c<256;c++)p.cellStyles[r][c]=info.rowStyles.getOrDefault(start+r,info.colStyles[firstCol+c]);visit(sheet,(row,col,xf,type,v,blank)->{if(row>=start+DocumentEngine.PAGE_ROWS){p.more=true;return;}if(row>=start&&col>=firstCol&&col<firstCol+DocumentEngine.COLS){p.set(row,col,v);p.cellStyles[row-start][col-firstCol]=xf;p.cellTypes[row-start][col-firstCol]=type;}else if(row>=start&&col>=firstCol+DocumentEngine.COLS)p.moreColumns=true;SheetLayout l=info.layout;if((row<=l.freezeRows&&(col<l.freezeCols||col>=firstCol&&col<firstCol+DocumentEngine.COLS))||(col<l.freezeCols&&row>=start))p.putFrozen(row,col,v,xf,type);},()->false);return p;}
 DocumentEngine.CellResults find(int sheet,String q,java.util.function.BooleanSupplier cancel)throws Exception{DocumentEngine.CellResults result=new DocumentEngine.CellResults();String needle=q.toLowerCase(Locale.ROOT);visit(sheet,(row,col,xf,type,v,blank)->{if(blank||v.isEmpty())return;String displayed=type==0?styles.formatted(v,styles.style(xf)):v;if(v.toLowerCase(Locale.ROOT).contains(needle)||displayed.toLowerCase(Locale.ROOT).contains(needle))result.add(row,col);},cancel);return result;}
 public void close(){layouts.clear();}
}

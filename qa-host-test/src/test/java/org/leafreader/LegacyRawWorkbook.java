package org.leafreader;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;
import static org.leafreader.CompoundFile.*;
/** MS-XLS BIFF8 cached cell values. Actual sheet offsets and shared rich-text strings;
 * no macro execution, formulas, typography or format-specific number/date rendering. */
final class LegacyRawWorkbook implements Closeable {
 final byte[] data;final List<DocumentEngine.Sheet> sheets=new ArrayList<>();final ArrayList<Integer> offsets=new ArrayList<>();final List<String> strings=new ArrayList<>();
 static class SegmentReader {final ArrayList<byte[]> chunks;int chunk,pos;SegmentReader(ArrayList<byte[]> a){chunks=a;}
  boolean boundary(){return chunk<chunks.size()&&pos>=chunks.get(chunk).length;}
  void advance()throws IOException{while(chunk<chunks.size()&&pos>=chunks.get(chunk).length){chunk++;pos=0;}if(chunk>=chunks.size())throw new EOFException("Shared string truncated.");}
  int get()throws IOException{advance();return chunks.get(chunk)[pos++]&255;}int us()throws IOException{return get()|(get()<<8);}long ui()throws IOException{return us()|((long)us()<<16);}
  String string()throws IOException{int nch=us(),flags=get();int runs=(flags&8)!=0?us():0;long ext=(flags&4)!=0?ui():0;boolean wide=(flags&1)!=0;StringBuilder b=new StringBuilder(nch);
   for(int i=0;i<nch;i++){if(boundary()){advance();wide=(get()&1)!=0;}int low=get();int high=wide?get():0;b.append((char)(low|(high<<8)));}
   long skip=(long)runs*4+ext;if(skip>8_000_000)throw new IOException("Shared string extension limit.");for(long i=0;i<skip;i++)get();return b.toString();
  }
 }
 LegacyRawWorkbook(File f)throws Exception{try(CompoundFile c=new CompoundFile(f)){data=c.stream(c.has("Workbook")?"Workbook":"Book");}
  if(u16(data,0)!=0x0809||u16(data,4)!=0x0600)throw new IOException("Only Excel BIFF8 (97–2003) preview is supported.");
  for(int p=0;p+4<=data.length;){int type=u16(data,p),len=u16(data,p+2),start=p+4;check(data,start,len);
   if(type==0x002f)throw new IOException("Encrypted Excel workbook unsupported.");
   if(type==0x0085&&len>=8){int offset=i32(data,start),flags=data[start+6]&255,format=data[start+7]&255;int nameBytes=flags*((format&1)!=0?2:1);if(nameBytes<=len-8&&offset>=0&&offset<data.length&&data[start+5]==0){String name=(format&1)!=0?new String(data,start+8,nameBytes,StandardCharsets.UTF_16LE):new String(data,start+8,nameBytes,StandardCharsets.ISO_8859_1);sheets.add(new DocumentEngine.Sheet(name,""));offsets.add(offset);}}
   if(type==0x00fc){
    ArrayList<byte[]> seg=new ArrayList<>();seg.add(Arrays.copyOfRange(data,start,start+len));int next=start+len;
    while(next+4<=data.length&&u16(data,next)==0x003c){int n=u16(data,next+2);check(data,next+4,n);seg.add(Arrays.copyOfRange(data,next+4,next+4+n));next+=4+n;}
    SegmentReader r=new SegmentReader(seg);r.ui();long count=r.ui();if(count>250000)throw new IOException("Excel shared string limit.");int chars=0;for(int j=0;j<count;j++){String s=r.string();chars+=s.length();if(chars>8_000_000)throw new IOException("Excel shared string budget.");strings.add(s);}p=next;continue;
   }
   p=start+len;if(type==0x000a)break;
  }if(sheets.isEmpty())throw new IOException("No BIFF8 worksheet.");
 }
 interface CellSink{void cell(int row,int col,String value)throws IOException;}
 String unicode(int pos,int end)throws IOException{int n=u16(data,pos),flags=data[pos+2]&255;pos+=3;int bytes=n*((flags&1)!=0?2:1);if(pos>end-bytes)throw new IOException("Truncated BIFF string.");return new String(data,pos,bytes,(flags&1)!=0?StandardCharsets.UTF_16LE:StandardCharsets.ISO_8859_1);}
 static double rk(int bits){double x=(bits&2)!=0?(bits>>2):Double.longBitsToDouble(((long)(bits&0xfffffffc))<<32);return (bits&1)!=0?x/100.0:x;}
 static String num(double x){return Double.isFinite(x)?(x==Math.rint(x)&&Math.abs(x)<9e15?Long.toString((long)x):Double.toString(x)):"";}
 void visit(int sheet,int endRow,CellSink consumer,java.util.function.BooleanSupplier canceled)throws Exception{
  if(sheet<0||sheet>=offsets.size())throw new IOException("Invalid sheet.");int formulaRow=-1,formulaCol=-1;int records=0;
  for(int p=offsets.get(sheet);p+4<=data.length;){if(++records>2_000_000||canceled.getAsBoolean())throw new IOException("Sheet scan canceled or exceeds budget.");int type=u16(data,p),len=u16(data,p+2),s=p+4;check(data,s,len);p=s+len;if(type==0x000a)break;
   if(type==0x0207&&formulaRow>0){consumer.cell(formulaRow,formulaCol,unicode(s,p));formulaRow=-1;continue;}
   if(len<6)continue;int row=u16(data,s)+1,col=u16(data,s+2);String v=null;
   switch(type){
    case 0x00fd:if(len>=10){int id=i32(data,s+6);if(id>=0&&id<strings.size())v=strings.get(id);}break;
    case 0x0203:if(len>=14)v=num(Double.longBitsToDouble(i64(data,s+6)));break;
    case 0x027e:if(len>=10)v=num(rk(i32(data,s+6)));break;
    case 0x00bd:if(len>=12){int last=u16(data,p-2),k=0;for(int q=s+4;q+6<=p-2&&col+k<=last;q+=6,k++)consumer.cell(row,col+k,num(rk(i32(data,q+2))));}break;
    case 0x0204:if(len>=9)v=unicode(s+6,p);break;
    case 0x0205:if(len>=8)v=data[s+7]==0?(data[s+6]==0?"FALSE":"TRUE"):"#ERROR";break;
    case 0x0006:if(len>=14){if((data[s+12]&255)==255&&(data[s+13]&255)==255){int x=data[s+6]&255;if(x==0){formulaRow=row;formulaCol=col;}else if(x==1)v=data[s+8]==0?"FALSE":"TRUE";else if(x==2)v="#ERROR";else v="";}else v=num(Double.longBitsToDouble(i64(data,s+6)));}break;
   }
   if(v!=null)consumer.cell(row,col,v);
   // BIFF row/cell records are often row ordered but not guaranteed; scan complete worksheet for correctness.
  }
 }
 DocumentEngine.SheetPage page(int sheet,int start,int firstCol)throws Exception{DocumentEngine.SheetPage page=new DocumentEngine.SheetPage(start,firstCol);visit(sheet,start+DocumentEngine.PAGE_ROWS,(row,col,v)->{if(row>=start+DocumentEngine.PAGE_ROWS)page.more=true;else if(row>=start)page.set(row,col,v);},()->false);return page;}
 DocumentEngine.CellResults find(int sheet,String q,java.util.function.BooleanSupplier cancel)throws Exception{DocumentEngine.CellResults result=new DocumentEngine.CellResults();String needle=q.toLowerCase(Locale.ROOT);visit(sheet,Integer.MAX_VALUE,(row,col,v)->{if(v.toLowerCase(Locale.ROOT).contains(needle))result.add(row,col);},cancel);return result;}
 public void close(){}
}

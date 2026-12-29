package org.leafreader;
import java.io.*;import java.nio.charset.StandardCharsets;import java.nio.charset.Charset;import java.util.*;
import static org.leafreader.CompoundFile.*;
/** MS-DOC main story and MS-PPT slide-list text extraction. Reflow only: no Office layout engine. */
final class LegacyOffice {
 static final Charset ANSI=Charset.forName("windows-1252");
 static String cleaned(String s){StringBuilder b=new StringBuilder();for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c=='\r'||c=='\n'||c=='\f'||c==11)b.append('\n');else if(c=='\t'||c==7)b.append('\t');else if(c>=32&&c!=127)b.append(c);}return b.toString();}
 static DocumentEngine.TextDoc doc(File f)throws Exception{
  DocumentEngine.TextDoc out=new DocumentEngine.TextDoc();try(CompoundFile c=new CompoundFile(f)){byte[] w=c.stream("WordDocument");if(u16(w,0)!=0xa5ec||u16(w,2)<0xc1)throw new IOException("Older Word binary version unsupported.");
   int flags=u16(w,10);if((flags&0x8100)!=0)throw new IOException("Encrypted Word document unsupported.");byte[] table=c.stream((flags&0x200)!=0?"1Table":"0Table");
   int p=32,csw=u16(w,p);p+=2+2*csw;int cslw=u16(w,p);p+=2;int main=i32(w,p+12);if(main<0)throw new IOException("Invalid Word text count.");p+=4*cslw;int pairs=u16(w,p);p+=2;if(pairs<34)throw new IOException("Word piece table unavailable.");
   int fc=i32(w,p+33*8),lcb=i32(w,p+33*8+4);check(table,fc,lcb);int end=fc+lcb;int at=fc;
   while(at<end&&(table[at]&255)==1){int n=u16(table,at+1);at+=3+n;}if(at>=end||(table[at]&255)!=2)throw new IOException("Word piece table unavailable.");
   int bytes=i32(table,at+1);at+=5;if(bytes<16||(bytes-4)%12!=0||bytes>end-at)throw new IOException("Invalid Word text table.");int n=(bytes-4)/12;StringBuilder body=new StringBuilder();
   for(int i=0;i<n&&body.length()<DocumentEngine.MAX_TEXT;i++){int start=i32(table,at+i*4),stop=i32(table,at+(i+1)*4);if(start<0||stop<=start)throw new IOException("Invalid Word character positions.");if(start>=main)break;int chars=Math.min(Math.min(stop,main)-start,DocumentEngine.MAX_TEXT-body.length());int raw=i32(table,at+(n+1)*4+i*8+2);boolean compressed=(raw&0x40000000)!=0;int offset=raw&0x3fffffff;if(compressed)offset/=2;int len=chars*(compressed?1:2);check(w,offset,len);body.append(new String(w,offset,len,compressed?ANSI:StandardCharsets.UTF_16LE));}
   if(body.length()>=DocumentEngine.MAX_TEXT)out.limited=true;for(String line:cleaned(body.toString()).split("\\n",-1))out.add(line,false);
  }return out;
 }
 static DocumentEngine.TextDoc ppt(File f)throws Exception{
  DocumentEngine.TextDoc out=new DocumentEngine.TextDoc();try(CompoundFile c=new CompoundFile(f)){byte[] stream=c.stream("PowerPoint Document"),user=c.stream("Current User");int edit=i32(user,16),docRef=-1;Map<Integer,Integer> persist=new HashMap<>();Set<Integer> seen=new HashSet<>();
   while(edit>0){if(!seen.add(edit)||seen.size()>256)throw new IOException("Cyclic PowerPoint edit history.");check(stream,edit,36);if(u16(stream,edit+2)!=4085)throw new IOException("Invalid PowerPoint user-edit atom.");int len=i32(stream,edit+4);if(len<28)throw new IOException("Truncated PowerPoint user-edit.");if(len>=32&&i32(stream,edit+36)!=0)throw new IOException("Encrypted PowerPoint unsupported.");
    int dir=i32(stream,edit+20);if(docRef<0)docRef=i32(stream,edit+24);check(stream,dir,8);int n=i32(stream,dir+4),pos=dir+8;check(stream,pos,n);int stop=pos+n;
    while(pos+4<=stop){int packed=i32(stream,pos);pos+=4;int id=packed&0xfffff,count=packed>>>20;if(count==0||count>(stop-pos)/4)throw new IOException("Invalid PowerPoint persist directory.");for(int i=0;i<count;i++){int offset=i32(stream,pos);pos+=4;if(offset>=0&&offset<stream.length)persist.putIfAbsent(id+i,offset);}}
    edit=i32(stream,edit+16);
   }
   Integer start=persist.get(docRef);if(start==null)throw new IOException("PowerPoint current document unavailable.");check(stream,start,8);int length=i32(stream,start+4);check(stream,start+8,length);int[] slides={0},records={0};boolean[] listFound={false};walkPpt(stream,start,start+8+length,0,false,out,slides,records,listFound);if(out.blocks.isEmpty())throw new IOException("No supported PowerPoint slide-list text records.");}return out;
 }
 static void walkPpt(byte[] data,int at,int end,int depth,boolean inSlideList,DocumentEngine.TextDoc out,int[] slides,int[] records,boolean[] listFound)throws IOException{
  if(depth>64)throw new IOException("PowerPoint record nesting limit.");while(at+8<=end&&!out.limited){if(++records[0]>500000)throw new IOException("PowerPoint record limit.");
   int opt=u16(data,at),type=u16(data,at+2),len=i32(data,at+4);int start=at+8;if(len<0||len>end-start)throw new IOException("Truncated PowerPoint record.");
   // SlideListWithText (4080), instance 0 = actual slides. Text atoms follow each SlidePersistAtom.
   boolean slideList=inSlideList||(type==4080&&(opt>>>4)==0);if(type==4080&&(opt>>>4)==0)listFound[0]=true;
   if(slideList&&type==1011){out.add("Slide "+(++slides[0]),true);}
   if(slideList&&(type==4000||type==4008)&&len>0&&len<=2*DocumentEngine.MAX_TEXT){if(type==4000&&(len%2)!=0)throw new IOException("Invalid Unicode atom.");String text=new String(data,start,len,type==4000?StandardCharsets.UTF_16LE:StandardCharsets.ISO_8859_1);for(String line:cleaned(text).split("\\n",-1))out.add(line,false);}
   if((opt&15)==15&&len>0)walkPpt(data,start,start+len,depth+1,slideList,out,slides,records,listFound);at=start+len;
  }
 }
}

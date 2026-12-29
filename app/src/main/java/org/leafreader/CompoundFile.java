package org.leafreader;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;
/** MS-CFB read-only stream directory and FAT/MiniFAT reader; bounded chains, no storage extraction. */
final class CompoundFile implements Closeable {
 static final int END=-2,FREE=-1,MAX_STREAM=64*1024*1024;
 final RandomAccessFile f;final int sector,major,sectors;final int[] fat,miniFat;final Map<String,Entry> entries=new HashMap<>();final Entry root;byte[] miniStream;
 static final class Entry {final int start;final long size;Entry(int s,long n){start=s;size=n;}}
 static int u16(byte[] b,int i)throws IOException{check(b,i,2);return (b[i]&255)|((b[i+1]&255)<<8);}
 static int i32(byte[] b,int i)throws IOException{check(b,i,4);return (b[i]&255)|((b[i+1]&255)<<8)|((b[i+2]&255)<<16)|(b[i+3]<<24);}
 static long u32(byte[] b,int i)throws IOException{return i32(b,i)&0xffffffffL;}
 static long i64(byte[] b,int i)throws IOException{return u32(b,i)|(u32(b,i+4)<<32);}
 static void check(byte[] b,int p,int n)throws IOException{if(p<0||n<0||p>b.length-n)throw new IOException("Truncated compound file field.");}
 CompoundFile(File source)throws IOException{
  f=new RandomAccessFile(source,"r");boolean ok=false;try{
   if(f.length()<512||f.length()>DocumentEngine.MAX_COPY)throw new IOException("Invalid compound file size.");byte[] h=new byte[512];f.readFully(h);
   byte[] magic={(byte)0xd0,(byte)0xcf,0x11,(byte)0xe0,(byte)0xa1,(byte)0xb1,0x1a,(byte)0xe1};for(int i=0;i<8;i++)if(h[i]!=magic[i])throw new IOException("Invalid compound file magic.");
   major=u16(h,26);int shift=u16(h,30);if(u16(h,28)!=0xfffe||!((major==3&&shift==9)||(major==4&&shift==12))||u16(h,32)!=6||i32(h,56)!=4096)throw new IOException("Unsupported compound file version.");
   sector=1<<shift;sectors=(int)(f.length()/sector)-1;if(sectors<1||sectors>600000)throw new IOException("Invalid compound sector count.");
   int fats=i32(h,44),difats=i32(h,72);if(fats<1||fats>sectors||difats<0||difats>sectors)throw new IOException("Invalid FAT size.");
   ArrayList<Integer> fatIds=new ArrayList<>();for(int i=0;i<109&&fatIds.size()<fats;i++){int id=i32(h,76+i*4);if(id>=0)fatIds.add(id);}
   int next=i32(h,68);HashSet<Integer> seen=new HashSet<>();
   for(int i=0;i<difats&&next>=0&&fatIds.size()<fats;i++){if(!seen.add(next))throw new IOException("Cyclic DIFAT.");byte[] d=sector(next);for(int p=0;p<sector-4&&fatIds.size()<fats;p+=4){int id=i32(d,p);if(id>=0)fatIds.add(id);}next=i32(d,sector-4);}
   if(fatIds.size()!=fats)throw new IOException("Incomplete FAT directory.");fat=new int[sectors];Arrays.fill(fat,FREE);int n=0;seen.clear();for(int id:fatIds){if(!seen.add(id))throw new IOException("Duplicate FAT sector.");byte[] d=sector(id);for(int p=0;p<sector&&n<fat.length;p+=4)fat[n++]=i32(d,p);}
   byte[] dir=readChain(i32(h,48),fat,sector,-1,8*1024*1024,false);Entry rootEntry=null;int child=-1;
   for(int p=0;p+128<=dir.length;p+=128)if((dir[p+66]&255)==5){long size=major==3?u32(dir,p+120):i64(dir,p+120);if(size<0||size>DocumentEngine.MAX_COPY)throw new IOException("Invalid compound root size.");rootEntry=new Entry(i32(dir,p+116),size);child=i32(dir,p+76);break;}
   if(rootEntry==null)throw new IOException("Compound root storage missing.");root=rootEntry;
   // Only immediate root children; never accidentally read an embedded object's same-name stream.
   BitSet dirSeen=new BitSet(dir.length/128);ArrayDeque<Integer> todo=new ArrayDeque<>();if(child>=0)todo.add(child);
   while(!todo.isEmpty()){int id=todo.removeFirst();if(id<0||id>=dir.length/128||dirSeen.get(id))throw new IOException("Invalid compound directory sibling tree.");dirSeen.set(id);int p=id*128;int left=i32(dir,p+68),right=i32(dir,p+72);if(left>=0)todo.add(left);if(right>=0)todo.add(right);if((dir[p+66]&255)!=2)continue;
    int namelen=u16(dir,p+64);if(namelen<2||namelen>64||namelen%2!=0)continue;String name=new String(dir,p,namelen-2,StandardCharsets.UTF_16LE);long size=major==3?u32(dir,p+120):i64(dir,p+120);if(size<0||size>DocumentEngine.MAX_COPY)continue;entries.putIfAbsent(name.toLowerCase(Locale.ROOT),new Entry(i32(dir,p+116),size));
   }
   int miniCount=i32(h,64);if(miniCount<0||miniCount>sectors)throw new IOException("Invalid MiniFAT size.");if(miniCount==0){miniFat=new int[0];}else{
    long size=miniCount*(long)sector;if(size>8*1024*1024)throw new IOException("MiniFAT exceeds budget.");byte[] mb=readChain(i32(h,60),fat,sector,(int)size,8*1024*1024,false);miniFat=new int[mb.length/4];for(int i=0;i<miniFat.length;i++)miniFat[i]=i32(mb,i*4);
   }ok=true;
  }finally{if(!ok)f.close();}
 }
 byte[] sector(int id)throws IOException{if(id<0||id>=sectors)throw new IOException("Compound sector out of range.");byte[] b=new byte[sector];f.seek((id+1L)*sector);f.readFully(b);return b;}
 byte[] readChain(int id,int[] table,int block,int expected,int max,boolean mini)throws IOException{
  if(expected< -1||expected>max)throw new IOException("Compound stream exceeds read budget.");if(expected==0)return new byte[0];byte[] exact=expected>=0?new byte[expected]:null;ByteArrayOutputStream out=expected<0?new ByteArrayOutputStream(4096):null;int written=0;BitSet seen=new BitSet(table.length);
  while(id!=END){if(id<0||id>=table.length||seen.get(id))throw new IOException("Invalid or cyclic compound stream chain.");seen.set(id);byte[] part;int offset=0;
   if(mini){long p=id*(long)block;if(miniStream==null||p>miniStream.length-block)throw new IOException("Mini stream out of range.");part=miniStream;offset=(int)p;}else part=sector(id);
   int n=expected>=0?Math.min(block,expected-written):block;if(n<0||written>max-n)throw new IOException("Compound stream budget.");if(exact!=null)System.arraycopy(part,offset,exact,written,n);else out.write(part,offset,n);written+=n;if(expected>=0&&written==expected)break;id=table[id];
  }if(expected>=0&&written!=expected)throw new IOException("Truncated compound stream.");return exact!=null?exact:out.toByteArray();
 }
 boolean has(String name){return entries.containsKey(name.toLowerCase(Locale.ROOT));}
 byte[] stream(String name)throws IOException{Entry e=entries.get(name.toLowerCase(Locale.ROOT));if(e==null)throw new IOException("Missing "+name+" stream.");if(e.size>MAX_STREAM)throw new IOException("Compound stream exceeds 64 MiB.");if(e.size<4096){if(miniStream==null){if(root.size>MAX_STREAM)throw new IOException("Mini stream exceeds budget.");miniStream=readChain(root.start,fat,sector,(int)root.size,MAX_STREAM,false);}return readChain(e.start,miniFat,64,(int)e.size,MAX_STREAM,true);}return readChain(e.start,fat,sector,(int)e.size,MAX_STREAM,false);}
 public void close()throws IOException{f.close();}
}

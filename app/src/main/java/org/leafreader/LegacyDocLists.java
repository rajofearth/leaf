package org.leafreader;
import java.io.*;import java.util.*;import java.nio.charset.StandardCharsets;
import static org.leafreader.CompoundFile.*;
/** Bounded MS-DOC list definitions, overrides, counters and source labels. */
final class LegacyDocLists {
 static final class Level {int start,nfc,flags,follow,restart;String pattern;byte[] pap,chp;}
 static final class ListDef {int id;Level[] levels;int[] styles=new int[9];}
 static final class Override {int id;Level[] level=new Level[9];Integer[] start=new Integer[9];}
 static final class Label {final String text;final Level level;final int style;Label(String t,Level l,int s){text=t;level=l;style=s;}}
 final Map<Integer,ListDef> defs=new HashMap<>();final ArrayList<Override> overrides=new ArrayList<>();final Map<Integer,int[]> counts=new HashMap<>();final HashSet<Long> seen=new HashSet<>();
 static final class Cursor {final byte[] b;int p;final int limit;Cursor(byte[] b,int p,int end){this.b=b;this.p=p;limit=end;}void require(int n)throws IOException{if(n<0||p<0||p>limit-n)throw new IOException("Word list bounds");}int u()throws IOException{require(1);return b[p++]&255;}int word()throws IOException{require(2);int v=u16(b,p);p+=2;return v;}int dword()throws IOException{require(4);int v=i32(b,p);p+=4;return v;}void skip(int n)throws IOException{require(n);p+=n;}byte[] bytes(int n)throws IOException{require(n);byte[] v=Arrays.copyOfRange(b,p,p+n);p+=n;return v;}}
 static Level level(Cursor c)throws IOException{Level l=new Level();l.start=c.dword();l.nfc=c.u();l.flags=c.u();c.skip(9);l.follow=c.u();c.skip(8);int ch=c.u(),pa=c.u();l.restart=c.u();c.skip(1);l.pap=c.bytes(pa);l.chp=c.bytes(ch);int chars=c.word();if(chars>4096)throw new IOException("Word list label limit");l.pattern=new String(c.bytes(chars*2),StandardCharsets.UTF_16LE);return l;}
 LegacyDocLists(byte[] table,int a,int len,byte[] lfo)throws IOException{
  if(len==0||lfo.length==0)return;check(table,a,len);Cursor c=new Cursor(table,a,a+len);int n=c.word();if(n>2048||len<2+n*28)throw new IOException("Word list definition limit");ArrayList<ListDef> order=new ArrayList<>();
  for(int i=0;i<n;i++){ListDef d=new ListDef();d.id=c.dword();c.skip(4);for(int j=0;j<9;j++)d.styles[j]=c.word()&4095;int flags=c.u();c.skip(1);d.levels=new Level[(flags&1)!=0?1:9];order.add(d);defs.put(d.id,d);}
  Cursor lv=new Cursor(table,a+len,table.length);for(ListDef d:order)for(int j=0;j<d.levels.length;j++)d.levels[j]=level(lv);
  Cursor f=new Cursor(lfo,0,lfo.length);int count=f.dword();if(count<0||count>4096)throw new IOException("Word list override limit");int[] lengths=new int[count];for(int i=0;i<count;i++){Override o=new Override();o.id=f.dword();f.skip(8);lengths[i]=f.u();f.skip(3);if(lengths[i]>9)throw new IOException("Word list override level limit");overrides.add(o);}
  for(int i=0;i<count;i++){f.skip(4);Override o=overrides.get(i);for(int j=0;j<lengths[i];j++){int start=f.dword(),flags=f.u(),idx=flags&15;f.skip(3);if(idx>8)throw new IOException("Word override level");if((flags&16)!=0)o.start[idx]=start;if((flags&32)!=0)o.level[idx]=level(f);}}
 }
 Override override(int i){return i>0&&i<=overrides.size()?overrides.get(i-1):null;}
 Level get(int lfo,int ilvl){Override o=override(lfo);if(o==null||ilvl<0||ilvl>8)return null;ListDef d=defs.get(o.id);if(o.level[ilvl]!=null)return o.level[ilvl];return d!=null&&ilvl<d.levels.length?d.levels[ilvl]:null;}
 Label next(int lfo,int ilvl){Override o=override(lfo);Level l=get(lfo,ilvl);if(o==null||l==null||l.start<0||l.start>32767)return null;ListDef d=defs.get(o.id);int[] v=counts.computeIfAbsent(o.id,k->{int[] t=new int[9];Arrays.fill(t,Integer.MIN_VALUE);return t;});for(int j=ilvl+1;j<9;j++){Level sub=get(lfo,j);if(sub!=null&&ilvl<((sub.flags&8)!=0?sub.restart:j))v[j]=Integer.MIN_VALUE;}
  long key=((long)lfo<<4)|ilvl;boolean first=seen.add(key);if(first&&o.start[ilvl]!=null)v[ilvl]=o.start[ilvl];else if(v[ilvl]==Integer.MIN_VALUE)v[ilvl]=l.start;else if(v[ilvl]<1000000)v[ilvl]++;
  if(l.nfc==255)return new Label("",l,d==null?4095:d.styles[ilvl]);StringBuilder s=new StringBuilder();if(l.nfc==23){for(int i=0;i<l.pattern.length();i++){char b=l.pattern.charAt(i);switch(b){case 0xf0b7:b='•';break;case 0xf0a7:b='▪';break;case 0xf0d8:b='➢';break;case 0xf0fc:b='✓';break;default:if(b>=0xf000)b='•';}s.append(b);}}else for(int i=0;i<l.pattern.length();i++){char ch=l.pattern.charAt(i);if(ch<=8){if(ch>ilvl)return null;Level src=get(lfo,ch);if(src==null)return null;String fmt=number(v[ch]==Integer.MIN_VALUE?src.start:v[ch],(l.flags&4)!=0?0:src.nfc);if(fmt==null)return null;s.append(fmt);}else s.append(ch);}
  if(s.length()>0){if(l.follow==0)s.append('\t');else if(l.follow==1)s.append(' ');}return new Label(s.toString(),l,d==null?4095:d.styles[ilvl]);
 }
 static String number(int n,int type){if(n<0||n>1000000)return null;if(type==0)return Integer.toString(n);if(type==3||type==4){if(n==0)return "0";StringBuilder s=new StringBuilder();while(n>0){n--;s.append((char)((type==3?'A':'a')+n%26));n/=26;}return s.reverse().toString();}
  if(type==1||type==2){if(n<1||n>3999)return Integer.toString(n);int[] values={1000,900,500,400,100,90,50,40,10,9,5,4,1};String[] symbols={"M","CM","D","CD","C","XC","L","XL","X","IX","V","IV","I"};StringBuilder s=new StringBuilder();for(int i=0;i<values.length;i++)while(n>=values[i]){s.append(symbols[i]);n-=values[i];}return type==2?s.toString().toLowerCase(Locale.ROOT):s.toString();}return null;}
}

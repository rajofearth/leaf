package org.leafreader;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;
import static org.leafreader.CompoundFile.*;

/** BIFF8 Globals style records mapped to the existing read-only native grid model. */
final class BiffStyles {
 static final String[] EDGES={"","thin","medium","dashed","dotted","thick","double","hair","mediumDashed","dashDot","mediumDashDot","dashDotDot","mediumDashDotDot","slantDashDot"};
 static final String[] H={"","left","center","right","fill","justify","centerContinuous","distributed"},V={"top","center","bottom","justify","distributed"};
 static final int[] DEFAULT={0x000000,0xffffff,0xff0000,0x00ff00,0x0000ff,0xffff00,0xff00ff,0x00ffff,0x000000,0xffffff,0xff0000,0x00ff00,0x0000ff,0xffff00,0xff00ff,0x00ffff,0x800000,0x008000,0x000080,0x808000,0x800080,0x008080,0xc0c0c0,0x808080,0x9999ff,0x993366,0xffffcc,0xccffff,0x660066,0xff8080,0x0066cc,0xccccff,0x000080,0xff00ff,0xffff00,0x00ffff,0x800080,0x800000,0x008080,0x0000ff,0x00ccff,0xccffff,0xccffcc,0xffff99,0x99ccff,0xff99cc,0xcc99ff,0xffcc99,0x3366ff,0x33cccc,0x99cc00,0xffcc00,0xff9900,0xff6600,0x666699,0x969696,0x003366,0x339966,0x003300,0x333300,0x993300,0x993366,0x333399,0x333333};
 final SheetStyles styles=new SheetStyles();final int[] palette=DEFAULT.clone();final List<int[]> rawXfs=new ArrayList<>();final List<Integer> fontColors=new ArrayList<>();
 static int col(int c){return 0xff000000|c;}
 int color(int index){if(index==65)return 0xffffffff;if(index==64||index==32767)return 0xff000000;return index>=0&&index<palette.length?col(palette[index]):0xff000000;}
 static int b(byte[] data,int at){return data[at]&255;}
 static String unicode(byte[] data,int pos,int end,int chars, int flags)throws IOException{int bytes=chars*((flags&1)!=0?2:1);if(pos>end-bytes)throw new IOException("Truncated BIFF8 font/format string");return new String(data,pos,bytes,(flags&1)!=0?StandardCharsets.UTF_16LE:StandardCharsets.ISO_8859_1);}
 void record(int type,byte[] d,int s,int len)throws IOException{
  if(type==0x0031&&len>=16&&styles.fonts.size()<1024){if(styles.fonts.size()==4){styles.fonts.add(new SheetStyles.Font());fontColors.add(32767);}SheetStyles.Font f=new SheetStyles.Font();f.size=Math.max(1,Math.min(72,u16(d,s)/20f));f.bold=u16(d,s+6)>=700;f.italic=(u16(d,s+2)&2)!=0;f.family=unicode(d,s+16,s+len,b(d,s+14),b(d,s+15));styles.fonts.add(f);fontColors.add(u16(d,s+4));}
  else if(type==0x041e&&len>=5&&styles.formats.size()<4096){int id=u16(d,s),n=u16(d,s+2),flags=b(d,s+4);if(n<=512)styles.formats.put(id,unicode(d,s+5,s+len,n,flags));}
  else if(type==0x00e0&&len>=20){if(rawXfs.size()>=4096)throw new IOException("BIFF8 style model limit");rawXfs.add(new int[]{u16(d,s),u16(d,s+2),u16(d,s+4),b(d,s+6),i32(d,s+10),i32(d,s+14),u16(d,s+18)});}
  else if(type==0x0092&&len>=2){int n=Math.min(56,Math.min(u16(d,s),(len-2)/4));for(int i=0;i<n;i++){int at=s+2+4*i;palette[8+i]=(b(d,at)<<16)|(b(d,at+1)<<8)|b(d,at+2);}}
  else if(type==0x0022&&len>=2)styles.date1904=u16(d,s)!=0;
 }
 SheetStyles finish(){for(int i=0;i<styles.fonts.size();i++){SheetStyles.Font f=styles.fonts.get(i);int c=fontColors.get(i);f.hasColor=c!=32767;f.color=color(c);}for(int[] a:rawXfs){SheetStyles.Style st=new SheetStyles.Style();st.font=a[0];st.num=a[1];int align=a[3];st.align=H[align&7];int vertical=(align>>>4)&7;st.vertical=vertical<V.length?V[vertical]:"bottom";st.wrap=(align&8)!=0;int left=a[4]&15,right=(a[4]>>>4)&15,top=(a[4]>>>8)&15,bottom=(a[4]>>>12)&15;SheetStyles.Border b=new SheetStyles.Border();edge(b.edges[0],left,(a[4]>>>16)&127);edge(b.edges[2],right,(a[4]>>>23)&127);edge(b.edges[1],top,a[5]&127);edge(b.edges[3],bottom,(a[5]>>>7)&127);st.border=styles.borders.size();styles.borders.add(b);int pattern=(a[5]>>>26)&63;st.fill=styles.fills.size();styles.fills.add(pattern==1?color(a[6]&127):-1);styles.styles.add(st);if((a[2]&4)!=0)styles.styleFonts.add(st.font);}if(styles.styles.isEmpty()){styles.styles.add(new SheetStyles.Style());styles.fills.add(-1);}return styles;}
 void edge(SheetStyles.Edge e,int code,int c){if(code>0&&code<EDGES.length){e.style=EDGES[code];e.color=color(c);}}
}

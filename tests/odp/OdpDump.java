package org.leafreader;
import java.io.*;import java.util.*;import java.nio.charset.StandardCharsets;
public class OdpDump {
 static String enc(String t){return Base64.getEncoder().encodeToString(t.getBytes(StandardCharsets.UTF_8));}
 static void print(SlideDeck.Shape s,PrintWriter w,String path){w.printf(Locale.ROOT,"SHAPE\t%s\t%.6f\t%.6f\t%.6f\t%.6f\t%s\t%s\t%s\t%.8f\t%.8f\t%.8f\t%.8f\t%s\n",path,s.x,s.y,s.w,s.h,s.geometry,s.image==null?"":s.image,s.table?"table":s.group?"group":"shape",s.cropL,s.cropT,s.cropR,s.cropB,s.vectorSource==null?"":s.vectorSource);for(SlideDeck.Para p:s.paras){StringBuilder tt=new StringBuilder();for(SlideDeck.Run r:p.runs)tt.append(r.text);if(!tt.toString().trim().isEmpty())w.printf(Locale.ROOT,"PARA\t%s\t%s\n",path,enc(tt.toString()));}for(int i=0;i<s.kids.size();i++)print(s.kids.get(i),w,path+"/"+i);}
 public static void main(String[] a)throws Exception{SlideDeck d=OdpReader.load(new File(a[0]));try(PrintWriter w=new PrintWriter(a[1],"UTF-8")){w.printf(Locale.ROOT,"DECK\t%d\t%.6f\t%.6f\t%d\n",d.slides.size(),d.width,d.height,d.unsupported);for(int i=0;i<d.slides.size();i++){SlideDeck.Slide s=d.slides.get(i);w.printf("SLIDE\t%d\t%s\t%d\n",i,enc(s.path),s.shapes.size());for(int j=0;j<s.shapes.size();j++)print(s.shapes.get(j),w,""+j);}}}
}

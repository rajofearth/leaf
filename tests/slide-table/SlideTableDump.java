package org.leafreader;
import java.io.*;import java.util.*;import java.nio.charset.StandardCharsets;
public final class SlideTableDump {
 static int tableCount,cells;
 static void emit(SlideDeck.Shape s,String path,PrintWriter o){
  if(s.table){tableCount++;o.printf(Locale.ROOT,"TABLE\t%s\t%.6f\t%.6f\t%.6f\t%.6f\t%d%n",path,s.x,s.y,s.w,s.h,s.kids.size());for(SlideDeck.Shape cell:s.kids){cells++;StringBuilder raw=new StringBuilder();for(SlideDeck.Para p:cell.paras){for(SlideDeck.Run r:p.runs)raw.append(r.text);raw.append('\n');}String text=Base64.getEncoder().encodeToString(raw.toString().getBytes(StandardCharsets.UTF_8));o.printf(Locale.ROOT,"CELL\t%.6f\t%.6f\t%.6f\t%.6f\t%s%n",cell.x,cell.y,cell.w,cell.h,text);}return;}
  for(SlideDeck.Shape child:s.kids)emit(child,path,o);
 }
 public static void main(String[] a)throws Exception{SlideDeck deck=SlideDeck.load(new File(a[0]));try(PrintWriter o=new PrintWriter(a[1],"UTF-8")){for(SlideDeck.Slide slide:deck.slides)for(SlideDeck.Shape s:slide.shapes)emit(s,slide.path,o);}System.out.printf("Slides=%d size=%.2fx%.2f tables=%d cells=%d unsupported=%d%n",deck.slides.size(),deck.width,deck.height,tableCount,cells,deck.unsupported);}
}

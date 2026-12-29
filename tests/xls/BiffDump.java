package org.leafreader;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;
public class BiffDump {
 static String enc(String s){return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));}
 public static void main(String[] a)throws Exception{try(LegacyWorkbook w=new LegacyWorkbook(new File(a[0]));PrintWriter p=new PrintWriter(a[1],"UTF-8")){
  p.printf(Locale.ROOT,"BOOK\t%d\t%d\t%d\t%s\t%d\n",w.sheets.size(),w.styles.styles.size(),w.styles.fonts.size(),w.styles.date1904,w.styles.normalDigitWidth());
  for(int id=0;id<w.styles.styles.size();id++){SheetStyles.Style x=w.styles.style(id);SheetStyles.Font f=w.styles.font(x);SheetStyles.Border b=w.styles.border(x);String code=w.styles.formats.get(x.num);if(code==null)code=ExcelDisplayFormat.builtin(x.num);p.printf(Locale.ROOT,"STYLE\t%d\t%d\t%d\t%s\t%.3f\t%s\t%s\t%08x\t%s\t%s\t%s\t%s\t%08x",id,x.font,x.num,enc(f.family),f.size,f.bold,f.italic,f.color,f.hasColor,x.align,x.vertical,x.wrap,w.styles.fill(x));for(SheetStyles.Edge e:b.edges)p.printf("\t%s\t%08x",e.style,e.color);p.printf("\t%s\n",enc(code==null?"":code));}
  for(int i=0;i<w.sheets.size();i++){LegacyWorkbook.LayoutInfo info=w.layout(i);SheetLayout l=info.layout;p.printf(Locale.ROOT,"SHEET\t%d\t%s\t%s\t%.6f\t%.6f\t%d\t%d\t%s\n",i,enc(w.sheets.get(i).name),w.sheets.get(i).hidden,l.defaultWidth,l.defaultHeight,l.freezeRows,l.freezeCols,l.showGridLines);for(Map.Entry<Integer,Float> e:l.widths.entrySet())p.printf(Locale.ROOT,"COL\t%d\t%.6f\n",e.getKey(),e.getValue());for(Map.Entry<Integer,Float> e:l.heights.entrySet())p.printf(Locale.ROOT,"ROW\t%d\t%.6f\n",e.getKey(),e.getValue());for(SheetLayout.Merge m:l.merges)p.printf(Locale.ROOT,"MERGE\t%d\t%d\t%d\t%d\n",m.r1,m.c1,m.r2,m.c2);
   w.visit(i,(r,c,xf,t,v,blank)->{String display=t==0?w.styles.formatted(v,w.styles.style(xf)):v;p.printf(Locale.ROOT,"CELL\t%d\t%d\t%d\t%d\t%s\t%s\t%s\n",r,c,xf,t,blank,enc(v),enc(display));},()->false);
  }
 }}
}

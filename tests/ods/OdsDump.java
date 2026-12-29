package org.leafreader;
import java.io.*;import java.util.*;import java.util.function.*;import java.nio.charset.StandardCharsets;
public final class OdsDump{
 static String enc(String v){return Base64.getEncoder().encodeToString(v.getBytes(StandardCharsets.UTF_8));}
 public static void main(String[] a)throws Exception{
  try(DocumentEngine.Workbook w=new DocumentEngine.Workbook(new File(a[0]),"ods");PrintWriter o=new PrintWriter(a[1],"UTF-8")){
   List<Integer> selected=new ArrayList<>();if(a.length<3)for(int i=0;i<w.sheets.size();i++)selected.add(i);else for(int i=2;i<a.length;i++)selected.add(Integer.parseInt(a[i]));
   o.println("SHEETS\t"+w.sheets.size());int cells=0,merges=0;
   for(int i:selected){DocumentEngine.Sheet s=w.sheets.get(i);DocumentEngine.SheetPage p=w.page(i,1,0);if(p.styles==null||p.layout==null)throw new AssertionError("unstyled ODS");
    o.printf(Locale.ROOT,"SHEET\t%d\t%s\t%d\t%d\t%s\t%s%n",i,s.name,p.rows,p.cols,p.more,p.moreColumns);
    for(int c=0;c<p.cols;c++)o.printf(Locale.ROOT,"COL\t%d\t%.6f%n",c,p.layout.widthAt(c));for(int r=1;r<=p.rows;r++)o.printf(Locale.ROOT,"ROW\t%d\t%.6f%n",r,p.layout.heightAt(r));
    for(SheetLayout.Merge m:p.layout.merges){o.printf("MERGE\t%d\t%d\t%d\t%d%n",m.r1,m.c1,m.r2,m.c2);merges++;}
    for(int r=1;r<=p.rows;r++)for(int c=0;c<p.cols;c++){String raw=p.absoluteValue(r,c),display=p.absoluteDisplay(r,c);if(raw.isEmpty()&&display.isEmpty())continue;SheetStyles.Style st=p.styles.style(p.absoluteStyle(r,c));SheetStyles.Font font=p.styles.font(st);o.printf(Locale.ROOT,"CELL\t%d\t%d\t%s\t%s\t%d\t%s\t%.2f\t%s\t%s\t%08x%n",r,c,enc(raw),enc(display),p.absoluteType(r,c),font.family,font.size,font.bold,st.align,p.styles.fill(st));cells++;}
   }
   if(selected.size()==0)throw new AssertionError("no sheets");System.out.printf("Actual workbook %s %d/%d selected sheets, %d nonempty viewport cells, %d source merges, %d style IDs%n",a[0],selected.size(),w.sheets.size(),cells,merges,w.styles.styles.size());
  }
 }
}

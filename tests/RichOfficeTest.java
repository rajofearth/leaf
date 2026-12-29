package org.leafreader;
import java.io.*;import java.util.*;
public class RichOfficeTest {
 public static void main(String[] args)throws Exception{
 for(String path:args){File f=new File(path);String kind=DocumentEngine.kind(f,f.getName());if(kind.equals("docx")){DocumentEngine.TextDoc d=DocumentEngine.paragraphs(f,kind);long runs=d.blocks.stream().mapToLong(b->b.runs.size()).sum(),images=d.blocks.stream().filter(b->b.imagePath!=null).count(),rows=d.blocks.stream().filter(b->b.cells!=null).count();System.out.printf("%s blocks=%d runs=%d images=%d tableRows=%d limited=%s%n",f.getName(),d.blocks.size(),runs,images,rows,d.limited);if(runs==0||rows==0)throw new AssertionError("rich content missing");}
 else if(kind.equals("xlsx"))try(DocumentEngine.Workbook w=new DocumentEngine.Workbook(f,kind)){int charts=0,series=0,points=0;long t=System.nanoTime();for(int i=0;i<w.sheets.size();i++){List<WorkbookCharts.Chart> c=w.charts(i);charts+=c.size();for(WorkbookCharts.Chart x:c){series+=x.series.size();for(WorkbookCharts.Series r:x.series)points+=r.vals.size();}}System.out.printf("%s sheets=%d charts=%d series=%d cachedPoints=%d %.1fms%n",f.getName(),w.sheets.size(),charts,series,points,(System.nanoTime()-t)/1e6);if(charts==0||points==0)throw new AssertionError("chart or cache missing");}}
 }
}

package org.leafreader;
import java.io.*;import java.util.*;
public class SheetLayoutTest {
 public static void main(String[] args)throws Exception{
  for(String file:args)try(DocumentEngine.Workbook w=new DocumentEngine.Workbook(new File(file),"xlsx")){int hidden=0,nativeCharts=0,images=0,combo=0,merged=0,wid=0,height=0;for(int i=0;i<w.sheets.size();i++){DocumentEngine.Sheet sheet=w.sheets.get(i);if(sheet.hidden)hidden++;List<WorkbookCharts.Chart> charts=w.charts(i);for(WorkbookCharts.Chart ch:charts){if(ch.imagePath!=null){images++;continue;}nativeCharts++;if(ch.groups.size()>1){combo++;System.out.println("combo "+sheet.name+" "+ch.groups.size()+" groups, "+ch.series.size()+" series, categories="+(ch.series.isEmpty()?"":WorkbookCharts.category(ch.series.get(0),0)));for(WorkbookCharts.Group g:ch.groups)System.out.println(g.type+" "+g.axes);}}
   if(i<4||sheet.name.equals("Table 3")||sheet.name.equals("D4_Most_recent_hist_insp_data")){DocumentEngine.SheetPage p=w.page(i,1);merged+=p.layout.merges.size();wid+=p.layout.widths.size();height+=p.layout.heights.size();System.out.println(sheet.name+" rows="+p.rows+" cols="+p.cols+" merges="+p.layout.merges.size());}}
 System.out.println(new File(file).getName()+" sheets="+w.sheets.size()+" hidden="+hidden+" nativeCharts="+nativeCharts+" images="+images+" combo="+combo+" merged="+merged+" widthOverrides="+wid+" heightOverrides="+height+" styles="+w.styles.styles.size());if(w.styles.styles.isEmpty()||wid==0)throw new AssertionError("missing workbook metadata");}
 }
}

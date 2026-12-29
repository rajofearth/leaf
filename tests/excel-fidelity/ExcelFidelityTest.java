package org.leafreader;
import java.io.*;import java.util.*;
public final class ExcelFidelityTest {
 static int pass;static void check(boolean ok,String m){if(!ok)throw new AssertionError(m);pass++;System.out.println("PASS "+m);}
 static void fmt(String value,String code,boolean d,String expected){String got=ExcelDisplayFormat.format(value,code,d);check(expected.equals(got),"format "+value+" "+code+" -> "+got+" expected "+expected);}
 static int find(DocumentEngine.Workbook w,String name){for(int i=0;i<w.sheets.size();i++)if(w.sheets.get(i).name.equals(name))return i;throw new AssertionError(name);}
 static String display(DocumentEngine.SheetPage p,int r,int c){String raw=p.absoluteValue(r,c);return p.absoluteType(r,c)==0?p.styles.formatted(raw,p.styles.style(p.absoluteStyle(r,c))):raw;}
 public static void main(String[] args)throws Exception{
  String account="_-* #,##0_-;\\-* #,##0_-;_-* \"-\"??_-;_-@_-";
  fmt("1180",account,false,"1,180");fmt("-1180",account,false,"-1,180");fmt("0",account,false,"-");
  fmt("44256","mmm-yy",false,"Mar-21");fmt("44256","mmm\\-\\ yy",false,"Mar- 21");fmt("44256","mmm\\ yy",false,"Mar 21");
  fmt("1","m/d/yy",false,"1/1/00");fmt("59","m/d/yy",false,"2/28/00");fmt("60","m/d/yy",false,"2/29/00");fmt("61","m/d/yy",false,"3/1/00");fmt("0","yyyy-mm-dd",true,"1904-01-01");
  fmt("1.235","0.00",false,"1.24");fmt("0.1234","0.00%",false,"12.34%");fmt("-89","#,##0;[Red](#,##0)",false,"(89)");fmt("5","[>3]0",false,"5");fmt("0.5","h:mm",false,"0.5");
  check(SheetLayout.width(8.7109375f,7)==61,"ISO serialized width sample 61px");
  check(SheetLayout.defaultWidth(7)==64,"default Calibri11 width 64px");
  check(Math.abs(SheetLayout.height(14.45f)-19.266666f)<.01,"row point-to-pixel geometry");
  try(PrintWriter out=new PrintWriter(args[2],"UTF-8")){
   for(int f=0;f<2;f++)try(DocumentEngine.Workbook w=new DocumentEngine.Workbook(new File(args[f]),"xlsx")){
    int draws=0,charts=0,images=0,sheets=0,numeric=0;
    for(int i=0;i<w.sheets.size();i++){DocumentEngine.Sheet sheet=w.sheets.get(i);DocumentEngine.SheetPage p=w.page(i,1,0);sheets++;for(WorkbookCharts.Chart ch:w.charts(i)){draws++;if(ch.imagePath!=null)images++;else charts++;float[] b=WorkbookCharts.drawingBox(ch,p.layout);if(b!=null)out.printf(Locale.ROOT,"DRAW\t%d\t%s\t%s\t%s\t%.4f\t%.4f\t%.4f\t%.4f%n",f,sheet.name,ch.imagePath==null?ch.type:ch.imagePath,ch.editAs,b[0],b[1],b[2],b[3]);}
     if(sheet.hidden)continue;
     for(int r=1;r<=p.rows;r++)for(int c=0;c<p.cols;c++){String raw=p.absoluteValue(r,c);if(raw.isEmpty()||p.absoluteType(r,c)!=0)continue;numeric++;out.printf("CELL\t%d\t%s\t%d\t%d\t%s\t%s%n",f,sheet.name,r,c,raw,display(p,r,c));}
    }check(sheets==(f==0?32:29),"actual workbook sheets "+sheets+" native chart objects "+charts+" embedded images "+images+" numeric cached cells "+numeric);
    int table=find(w,"Table 3");DocumentEngine.SheetPage p=w.page(table,1,0);
    if(f==0){check(display(p,4,3).equals("1,180"),"2021 Table3 D4 accounting");check(display(p,4,13).equals("16,894"),"2021 Table3 N4 accounting");check(display(p,3,12).equals("Mar-21"),"2021 Table3 M3 actual numeric date");
      DocumentEngine.SheetPage fig=w.page(find(w,"Figure 1"),1,0);WorkbookCharts.Chart ch=w.charts(find(w,"Figure 1")).get(0);float[] b=WorkbookCharts.drawingBox(ch,fig.layout);check(fig.layout.defaultWidth==64,"real Figure1 correct default width");check(b[2]>1140&&b[2]<1150,"real chart source anchor width="+b[2]);
    }else{check(p.absoluteValue(7,3).equals("1480")&&display(p,7,3).equals("1,480"),"2026 Table3 cached raw vs display");int fig=find(w,"Figure 2");DocumentEngine.SheetPage fp=w.page(fig,1,0);List<WorkbookCharts.Chart> cs=w.charts(fig);check(cs.size()==2,"real Figure2 two images");for(WorkbookCharts.Chart ch:cs){float[] b=WorkbookCharts.drawingBox(ch,fp.layout);check(ch.fixedExtent()&&Math.abs(b[2]-ch.extentX/9525f)<.01&&Math.abs(b[3]-ch.extentY/9525f)<.01,"real fixed one-cell intrinsic raster extents");}}
   }
  }System.out.println("PASS "+pass+" checks");
 }
}

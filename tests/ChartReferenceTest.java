package org.leafreader;
import java.io.File;
import java.util.*;
public final class ChartReferenceTest {
    static int checks;
    static void check(boolean ok){if(!ok)throw new AssertionError("chart reference check "+(checks+1));checks++;}
    public static void main(String[]args)throws Exception{
        WorkbookCharts.CellRange r=WorkbookCharts.localRange("'Metrics'!$B$2:$B$3");
        check(r!=null&&r.sheet.equals("Metrics")&&r.row==2&&r.col==1&&r.count==2&&r.dr==1&&r.dc==0);
        r=WorkbookCharts.localRange("'O''Brien'!A1:C1");check(r!=null&&r.sheet.equals("O'Brien")&&r.count==3&&r.dc==1);
        check(WorkbookCharts.localRange("Metrics!B1").count==1);
        for(String ref:new String[]{"'[Other.xlsx]Metrics'!A1","Metrics!A1:B2","Metrics!A1:A1001","Metrics!XFE1","Metrics!A1048577","Metrics!A3:A2","=SUM(Metrics!A1:A3)","Metrics!A1,Metrics!A3","Metrics!A0","Sheet1:Sheet2!A1"})check(WorkbookCharts.localRange(ref)==null);
        try(DocumentEngine.Workbook b=new DocumentEngine.Workbook(new File(args[0]),"xlsx")){
            List<WorkbookCharts.Chart> charts=b.charts(0);
            check(charts.size()==1&&charts.get(0).worksheetValues);
            WorkbookCharts.Series s=charts.get(0).series.get(0);
            check("Value".equals(s.name));
            check("Revenue".equals(s.cats.get(0))&&"Costs".equals(s.cats.get(1)));
            check(s.vals.size()==2&&s.vals.get(0)==1180&&s.vals.get(1)==400);
            float[] box=WorkbookCharts.drawingBox(charts.get(0),b.page(0,1).layout);
            check(box!=null&&box[0]>0&&box[1]>0&&box[2]>0&&box[3]>0);
            check(b.page(0,1).absoluteDisplay(2,1).equals("1,180"));
        }
        System.out.println("PASS "+checks+" bounded internal chart reference, cached-cell, placement assertions");
    }
}

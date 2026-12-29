package org.leafreader;
import java.io.*;import java.util.*;
public final class EngineTest{
    static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    static long now(){return System.nanoTime();}
    static double ms(long a){return (now()-a)/1e6;}
    public static void main(String[] args)throws Exception{
        File dir=new File(args[0]);long t=now();DocumentEngine.TextDoc d=DocumentEngine.paragraphs(new File(dir,"large-report.docx"),"docx");
        check(d.blocks.size()==5001&&d.blocks.get(0).heading&&!d.limited,"DOCX paragraph/heading");System.out.printf(Locale.ROOT,"DOCX blocks=%d parse_ms=%.2f%n",d.blocks.size(),ms(t));
        t=now();try(DocumentEngine.Workbook wb=new DocumentEngine.Workbook(new File(dir,"large-workbook.xlsx"),"xlsx")){
          check(wb.sheets.size()==2,"XLSX sheet names");DocumentEngine.SheetPage a=wb.page(0,1);check(a.rows==100&&a.cols==20&&a.more&&a.value(0,0).equals("Header A"),"XLSX first page");
          System.out.printf(Locale.ROOT,"XLSX first_page_ms=%.2f rows=%d cols=%d%n",ms(t),a.rows,a.cols);
          t=now();DocumentEngine.SheetPage b=wb.page(0,9901);check(b.rows==100&&!b.more&&b.value(99,19).equals("200019"),"XLSX late page");
          System.out.printf(Locale.ROOT,"XLSX late_page_ms=%.2f rows=%d%n",ms(t),b.rows);check(wb.page(1,1).value(0,0).equals("Summary"),"XLSX sheet navigation");
        }
        t=now();CsvWorkbook c=new CsvWorkbook(new File(dir,"large.csv"),false);check(c.count==100002,"CSV logical records");check(c.page(1).value(1,1).equals("line one\nline two")&&c.page(1).value(1,2).equals("a\"b"),"CSV quote decoding");
        System.out.printf(Locale.ROOT,"CSV rows=%d index_ms=%.2f native=%s%n",c.count,ms(t),CsvWorkbook.NATIVE);t=now();check(c.page(99901).rows==100,"CSV late page");System.out.printf(Locale.ROOT,"CSV page_ms=%.2f%n",ms(t));
        DocumentEngine.TextDoc slides=DocumentEngine.paragraphs(new File(dir,"presentation.pptx"),"pptx");check(slides.blocks.size()==4&&slides.blocks.get(1).text.equals("First slide"),"PPTX order");
        check(DocumentEngine.paragraphs(new File(dir,"document.odt"),"odt").blocks.size()==2,"ODT");
        try(DocumentEngine.Workbook wb=new DocumentEngine.Workbook(new File(dir,"sheet.ods"),"ods")){DocumentEngine.SheetPage a=wb.page(0,1);check(a.value(0,0).equals("Value")&&a.value(0,3).equals("Repeat")&&a.more&&a.rows==100,"ODS repeat");}
        try{DocumentEngine.paragraphs(new File(dir,"bad-xxe.docx"),"docx");throw new AssertionError("malicious DTD accepted");}catch(Exception expected){}
        File rejected=File.createTempFile("office-unsupported",".bin");try{try(FileOutputStream o=new FileOutputStream(rejected)){o.write("%PDF-1.7".getBytes("US-ASCII"));}boolean denied=false;try{DocumentEngine.kind(rejected,"report.docx");}catch(IOException e){denied=true;}check(denied,"PDF magic rejected even with Office extension");}finally{rejected.delete();}
        System.out.println("PASS: DOCX, XLSX, CSV, PPTX, ODT, ODS, XXE rejection, excluded file rejection");
    }
}

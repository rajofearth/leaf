package org.leafreader;
import java.io.*;
/** Independent format snapshot using the actual compiled workbook reader at each version. */
public final class ExcelModelDump {
 public static void main(String[] args)throws Exception{try(PrintWriter o=new PrintWriter(args[2],"UTF-8")){for(int f=0;f<2;f++)try(DocumentEngine.Workbook w=new DocumentEngine.Workbook(new File(args[f]),"xlsx")){for(int i=0;i<w.sheets.size();i++){DocumentEngine.Sheet sh=w.sheets.get(i);if(sh.hidden)continue;DocumentEngine.SheetPage p=w.page(i,1,0);for(int r=1;r<=p.rows;r++)for(int c=0;c<p.cols;c++){String raw=p.absoluteValue(r,c);if(raw.isEmpty()||p.absoluteType(r,c)!=0)continue;o.printf("CELL\t%d\t%s\t%d\t%d\t%s\t%s%n",f,sh.name,r,c,raw,p.styles.formatted(raw,p.styles.style(p.absoluteStyle(r,c))));}}}}}
}

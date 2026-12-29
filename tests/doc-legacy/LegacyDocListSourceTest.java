package org.leafreader;
import java.io.*;import java.util.*;import java.nio.charset.StandardCharsets;
public final class LegacyDocListSourceTest {
 static String b64(String s){return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));}
 static void row(PrintWriter o,String kind,int table,int row,int cell,int para,DocumentEngine.Block b,WordSpec.Format f){o.printf(Locale.ROOT,"%s\t%d\t%d\t%d\t%d\t%s\t%s\t%.3f\t%.3f\t%.3f%n",kind,table,row,cell,para,b64(b.text),b64(f==null?"":f.generatedLabel),f==null?0:f.get(f.left,0),f==null?0:f.get(f.first,0),f==null?0:f.get(f.after,0));}
 public static void main(String[] a)throws Exception{
  File output=new File(a[0]);output.mkdirs();for(String name:new String[]{"contract-template","annual-report"}){File f=new File("tests/real-fixtures/doc-study/"+name+".doc");DocumentEngine.TextDoc doc=LegacyDocLayout.studyTables(f);int rows=0,cells=0,paras=0,labels=0;try(PrintWriter o=new PrintWriter(new File(output,name+".tsv"),"UTF-8")){for(DocumentEngine.Block b:doc.blocks){WordSpec.Row r=doc.word.rows.get(b);if(r==null){WordSpec.Format fmt=doc.word.formats.get(b);row(o,"body",0,0,0,++paras,b,fmt);if(fmt!=null&&!fmt.generatedLabel.isEmpty())labels++;continue;}rows++;for(int i=0;i<b.cells.length;i++){cells++;for(int j=0;j<r.paragraphs.get(i).size();j++){WordSpec.CellParagraph p=r.paragraphs.get(i).get(j);row(o,"cell",r.table.id,rows,i+1,j+1,p.block,p.format);if(!p.format.generatedLabel.isEmpty())labels++;}}}}
   System.out.printf("%s rows=%d cells=%d labels=%d%n",name,rows,cells,labels);if(rows!=(name.equals("contract-template")?22:294)||cells!=(name.equals("contract-template")?41:982))throw new AssertionError("Real row/cell counts");if(labels<1)throw new AssertionError("Real source labels missing");
  }
  DocumentEngine.TextDoc d=DocumentEngine.paragraphs(new File("tests/real-fixtures/doc-study/agency-letter.doc"),"doc");if(d.word==null||d.blocks.size()!=24)throw new AssertionError("QA14 simple source regression");for(String n:new String[]{"contract-template","annual-report"})if(DocumentEngine.paragraphs(new File("tests/real-fixtures/doc-study/"+n+".doc"),"doc").word!=null)throw new AssertionError("Complex fallback must be retained");System.out.println("Source routing regression passed");
 }
}

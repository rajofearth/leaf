package org.leafreader;
import java.io.*;import java.util.*;
public final class LegacyTest{
 public static void main(String[] args)throws Exception{
  File d=new File(args[0]);File doc=new File(d,"simple.doc"),ppt=new File(d,"basic_test_ppt_file.ppt"),xls=new File(d,"Simple.xls");
  if(!DocumentEngine.kind(doc,doc.getName()).equals("doc"))throw new AssertionError("DOC sniff");
  DocumentEngine.TextDoc text=LegacyOffice.doc(doc);if(text.blocks.size()!=1||!text.blocks.get(0).text.equals("This is a simple file created with Word 97-SR2."))throw new AssertionError("DOC text");System.out.println("DOC blocks="+text.blocks.size());for(DocumentEngine.Block b:text.blocks)System.out.println(b.text);
  if(!DocumentEngine.kind(ppt,ppt.getName()).equals("ppt"))throw new AssertionError("PPT sniff");
  DocumentEngine.TextDoc slides=LegacyOffice.ppt(ppt);if(slides.blocks.size()!=9||!slides.blocks.get(0).text.equals("Slide 1")||!slides.blocks.get(4).text.equals("Slide 2")||!slides.blocks.get(8).text.equals("None of them have formatting"))throw new AssertionError("PPT current slides");System.out.println("PPT blocks="+slides.blocks.size());for(DocumentEngine.Block b:slides.blocks)System.out.println(b.text);
  if(!DocumentEngine.kind(xls,xls.getName()).equals("xls"))throw new AssertionError("XLS sniff");
  try(LegacyWorkbook w=new LegacyWorkbook(xls)){if(w.sheets.size()!=3||!w.page(0,1,0).value(0,0).equals("replaceMe")||w.page(1,1,0).rows!=0)throw new AssertionError("XLS sheet values");System.out.println("XLS sheets="+w.sheets.size());for(int i=0;i<w.sheets.size();i++){DocumentEngine.SheetPage p=w.page(i,1,0);System.out.println(w.sheets.get(i).name+" rows="+p.rows+" cols="+p.cols);for(int r=0;r<Math.min(p.rows,4);r++){ArrayList<String> row=new ArrayList<>();for(int c=0;c<Math.min(p.cols,10);c++)row.add(p.value(r,c));System.out.println(row);}}}
 }
}

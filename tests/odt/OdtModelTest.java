package org.leafreader;
import java.io.*;import java.util.*;import java.nio.charset.StandardCharsets;
/** Actual public ODT model proof; source cell lists compared in Python. */
public class OdtModelTest{
 public static void main(String[] args)throws Exception{
  for(int i=0;i<args.length;i+=2){File f=new File(args[i]);DocumentEngine.TextDoc doc=DocumentEngine.paragraphs(f,"odt");if(doc.word==null||doc.limited)throw new AssertionError("ODT rich model");WordSpec spec=doc.word;WordSpec.Section sec=spec.sectionFor(0);int paragraphs=0,rows=0,images=0;
   try(PrintWriter out=new PrintWriter(args[i+1],"UTF-8")){for(DocumentEngine.Block b:doc.blocks){if(b.cells!=null){rows++;StringBuilder row=new StringBuilder("ROW");for(String c:b.cells)row.append('\t').append(Base64.getEncoder().encodeToString(c.getBytes(StandardCharsets.UTF_8)));out.println(row);}else if(b.imagePath!=null){images++;out.println("IMAGE\t"+b.imagePath);}else{paragraphs++;out.println("PARA\t"+b.heading+"\t"+Base64.getEncoder().encodeToString(b.text.getBytes(StandardCharsets.UTF_8)));}}}
   int headerImages=0;for(WordSpec.Part p:spec.parts.values())for(DocumentEngine.Block b:p.blocks)if(b.imagePath!=null)headerImages++;
   System.out.printf(Locale.ROOT,"%s pagesize=%.4fx%.4f body margins %.3f %.3f %.3f %.3f, paragraphs=%d rows=%d images=%d headerImages=%d partial=%s%n",f.getName(),sec.width,sec.height,sec.left,sec.right,sec.top,sec.bottom,paragraphs,rows,images,headerImages,spec.partial);
   if(f.getName().contains("fertiliser")&&(rows!=37||images!=3))throw new AssertionError("Actual tables/graphics missing");
   if(f.getName().contains("carer")&&(paragraphs<70||headerImages!=1||Math.abs(sec.width-595.296)>.1))throw new AssertionError("Actual form paragraph/header/page style missing");
  }
 }
}

package org.leafreader;
import java.io.File;
import java.util.*;
/** Semantic regression for the synthetic DOCX with source-defined formatting. */
final class WordFidelityFixtureTest {
 static int checks;
 static void check(boolean yes,String msg){if(!yes)throw new AssertionError(msg);checks++;}
 static boolean near(float a,float b){return Math.abs(a-b)<.1;}
 public static void main(String[] args)throws Exception {
  DocumentEngine.TextDoc d=DocumentEngine.paragraphs(new File(args[0]),"docx");
  WordSpec w=d.word;
  check(w!=null&&!d.limited,"complete model");
  WordSpec.Section s=w.sections.get(0);
  check(near(s.width,612)&&near(s.height,792),"letter");
  check(near(s.left,64.8f)&&near(s.right,90)&&near(s.top,61.2f)&&near(s.bottom,79.2f),"asymmetric margins");
  DocumentEngine.Block title=d.blocks.stream().filter(b->b.text.equals("Document fidelity test")).findFirst().get();
  check(title.alignment.equals("center"),"title center");
  DocumentEngine.Run r=title.runs.get(0);
  check(r.sizeHalfPoints==54 && r.hasColor && r.color==0xffa32e37 && r.bold && r.family.equals("Times New Roman"),"title exact source run");
  DocumentEngine.Block right=d.blocks.stream().filter(b->b.text.startsWith("Right-aligned")).findFirst().get();
  check(right.alignment.equals("right"),"right alignment");
  r=right.runs.get(0);
  check(r.sizeHalfPoints==36 && r.color==0xff24538f && r.family.equals("Arial"),"right source size, color, family");
  DocumentEngine.Block mixed=d.blocks.stream().filter(b->b.text.startsWith("Serif, ")).findFirst().get();
  check(mixed.runs.size()==3&&mixed.runs.get(0).sizeHalfPoints==32&&mixed.runs.get(1).bold&&mixed.runs.get(1).color==0xff1958a1&&mixed.runs.get(2).italic&&mixed.runs.get(2).family.equals("Courier New"),"mixed runs");
  DocumentEngine.Block indent=d.blocks.stream().filter(b->b.text.startsWith("Indented paragraph")).findFirst().get();
  WordSpec.Format f=w.formats.get(indent);
  check(near(f.left,25.2f)&&near(f.first,18)&&near(f.line,360),"paragraph source indent and line spacing");
  List<DocumentEngine.Block> rows=new ArrayList<>();for(DocumentEngine.Block b:d.blocks)if(b.cells!=null)rows.add(b);
  check(rows.size()==3 && rows.get(0).cells.length==3,"table geometry");
  check(w.rows.get(rows.get(0)).fills[0]==0xffc4d8ea,"table source shading");
  check(d.blocks.stream().anyMatch(b->b.imagePath!=null),"image");
  check(w.formats.values().stream().anyMatch(v->Boolean.TRUE.equals(v.pageBreak)),"explicit break");
  System.out.println("PASS "+checks+" source-format checks (semantic model, not a visual oracle)");
 }
}

package org.leafreader;
import java.io.*;import java.util.*;
public final class WriterOracleTest {
 static void near(float a,float b){if(Math.abs(a-b)>.1f)throw new AssertionError(a+" != "+b);}
 public static void main(String[] args)throws Exception{
  DocumentEngine.TextDoc doc=DocumentEngine.paragraphs(new File(args[0]),"docx");WordSpec s=doc.word;if(s.sections.size()!=2)throw new AssertionError("expected two sections, got "+s.sections.size());WordSpec.Section p=s.sections.get(0),l=s.sections.get(1);near(p.width,612);near(p.height,792);near(p.left,57.6f);near(p.right,57.6f);near(p.top,54);near(p.bottom,54);near(l.width,792);near(l.height,612);
  boolean heading=false,boldGreen=false,italic=false,indent=false,center=false,breakBefore=false,merge=false,drawing=false;int tableRows=0;
  for(DocumentEngine.Block b:doc.blocks){WordSpec.Format fm=s.formats.get(b);if(fm!=null){if(b.text.equals("Paragraph and run formatting")){heading=b.heading;near(fm.size(),22);if(!fm.family.equals("Calibri"))throw new AssertionError("heading font "+fm.family);}if(b.text.startsWith("A longer paragraph")){near(fm.first,18);indent=true;}if(b.text.startsWith("Indented centered")){near(fm.left,21.6f);near(fm.right,21.6f);center=b.alignment.equals("center");}if(Boolean.TRUE.equals(fm.pageBreak))breakBefore=true;}
   for(DocumentEngine.Run r:b.runs){String part=b.text.substring(r.start,r.end);if(part.equals("bold green phrase"))boldGreen=r.bold&&r.color==0xff136d5a;if(part.equals(", an italic phrase"))italic=r.italic;}
   if(b.cells!=null){tableRows++;WordSpec.Row row=s.rows.get(b);if(b.cells[0].equals("Merged header across three columns")){merge=row.spans[0]==3&&row.spans[1]==0&&row.spans[2]==0&&row.fills[0]==0xffd8ede6;near(row.columns[0],144);near(row.columns[1],172.8f);near(row.columns[2],180);}}
   if(b.imagePath!=null){WordSpec.Drawing d=s.drawings.get(b);near(d.width,216);near(d.height,108);drawing=true;}
  }
  if(!heading||!boldGreen||!italic||!indent||!center||!breakBefore||!merge||!drawing||tableRows!=4)throw new AssertionError("markers "+Arrays.asList(heading,boldGreen,italic,indent,center,breakBefore,merge,drawing,tableRows));
  if(p.headerPath.isEmpty()||l.headerPath.isEmpty()||p.footerPath.isEmpty()||!l.footerPath.equals(p.footerPath))throw new AssertionError("header/footer references and inheritance");WordSpec.Part head=s.parts.get(p.headerPath),footer=s.parts.get(p.footerPath),land=s.parts.get(l.headerPath);if(head==null||footer==null||land==null||!head.blocks.get(0).text.contains("LEAF WRITER TEST")||!footer.blocks.get(0).text.contains("\u0001PAGE\u0001")||!land.blocks.get(0).text.equals("Landscape section"))throw new AssertionError("header/footer parts or fields");near(p.headerDist,21.6f);near(p.footerDist,21.6f);
  System.out.println("PASS independent synthetic Writer fixture: source page geometry/margins, heading style, colored/bold/italic runs, paragraph indents, explicit page break, 4 table rows, merged header/grid/fill, 216×108pt image. Default headers/footer relationship, inheritance, page field and distances verified.");
 }
}

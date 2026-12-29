package org.leafreader;
import java.io.*;
public class WordPartVariantTest {
 static void eq(Object a,Object b){if(!a.equals(b))throw new AssertionError(a+" != "+b);}
 public static void main(String[]args)throws Exception{
  WordSpec s=DocumentEngine.paragraphs(new File(args[0]),"docx").word;eq(s.sections.size(),2);if(!s.evenOdd)throw new AssertionError("even/odd setting");WordSpec.Section a=s.sections.get(0),b=s.sections.get(1);
  eq(s.parts.get(a.header(true,1,s.evenOdd)).blocks.get(0).text,"First heading");eq(s.parts.get(a.header(false,2,s.evenOdd)).blocks.get(0).text,"Even heading");eq(s.parts.get(a.header(false,3,s.evenOdd)).blocks.get(0).text,"Default heading");eq(s.parts.get(b.header(true,3,s.evenOdd)).blocks.get(0).text,"Landscape first heading");eq(b.footerFirst,a.footerFirst);eq(b.headerEven,a.headerEven);
  WordFlow flow=new WordFlow(a,(sec,first,page)->new float[]{first?100:60,first?80:45});eq(flow.y,100f);flow.reserve(100);flow.newPage();eq(flow.y,60f);flow.reserve(100);flow.section(b);eq(flow.y,100f);if(!flow.firstPages.get(flow.page()))throw new AssertionError("new section first page");float old=flow.bottom();float h=flow.reserveNotes(44,20);eq(h,44f);eq(flow.bottom(),old-44);System.out.println("PASS internal default/first/even inheritance, alternating section body-inset and footnote reserve geometry");
 }
}

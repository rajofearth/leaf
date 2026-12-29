package org.leafreader;
import java.io.*;import java.util.*;
class PptStyleDump{
 static void walk(SlideDeck.Shape s,int page,String id){for(SlideDeck.Para p:s.paras)for(SlideDeck.Run r:p.runs){if(!r.text.trim().isEmpty())System.out.printf(Locale.ROOT,"%d\t%s\t%.1f\t%.1f\t%.1f\t%.1f\t%s\t%s\t%s\t%.1f\t%x\t%b\t%b\t%s%n",page,id,s.x,s.y,s.w,s.h,p.align,p.bullet,r.style.family,r.style.size,r.style.color,r.style.bold,r.style.italic,r.text.replace('\n',' '));}for(int i=0;i<s.kids.size();i++)walk(s.kids.get(i),page,id+"."+i);}
 public static void main(String[] args)throws Exception{SlideDeck d=LegacyPpt.load(new File(args[0]));for(int j=0;j<d.slides.size();j++){SlideDeck.Slide s=d.slides.get(j);System.out.println("SLIDE "+(j+1)+" "+Integer.toHexString(s.background));for(int i=0;i<s.shapes.size();i++)walk(s.shapes.get(i),j+1,""+i);}}
}

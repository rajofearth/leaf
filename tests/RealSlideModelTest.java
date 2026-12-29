package org.leafreader;
import java.io.*;import java.util.*;
public class RealSlideModelTest {
 static int shapes,groups,images,paras;static void count(SlideDeck.Shape s){shapes++;if(s.group)groups++;if(s.image!=null)images++;paras+=s.paras.size();for(SlideDeck.Shape c:s.kids)count(c);}
 public static void main(String[] args)throws Exception{SlideDeck deck=SlideDeck.load(new File(args[0]));if(deck.slides.size()!=30||Math.abs(deck.width-720)>.1||Math.abs(deck.height-405)>.1)throw new AssertionError("Real NASA published geometry mismatch");for(SlideDeck.Slide s:deck.slides){for(SlideDeck.Shape shape:s.shapes)count(shape);System.out.println("Slide "+s.path+" "+s.shapes.size()+" top-level shapes "+s.text().replace('\n',' ').substring(0,Math.min(s.text().length(),75)));}System.out.printf("Geometry %.2fx%.2f, %d shapes, %d groups, %d images, %d paragraphs, unsupported %d%n",deck.width,deck.height,shapes,groups,images,paras,deck.unsupported);if(groups!=61||images<60||!deck.slides.get(0).text().contains("The Heliophysics Big Year"))throw new AssertionError("Actual original objects missing");}
}

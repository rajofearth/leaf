package org.leafreader;
import java.io.*;
import java.util.*;
import java.security.MessageDigest;
import javax.imageio.ImageIO;
final class PptModelDump {
    static void walk(SlideDeck.Shape s,int page,String id)throws Exception{
        StringBuilder text=new StringBuilder();
        for(SlideDeck.Para p:s.paras){for(SlideDeck.Run r:p.runs)text.append(r.text);text.append('\r');}
        String image="-";
        if(s.imageBytes!=null){var im=ImageIO.read(new ByteArrayInputStream(s.imageBytes));if(im==null)throw new IOException("Invalid raster");image=im.getWidth()+"x"+im.getHeight()+":"+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.imageBytes));}
        System.out.printf(Locale.ROOT,"%d\t%s\t%s\t%.3f\t%.3f\t%.3f\t%.3f\t%s\t%s\t%s\n",page,id,s.group?"group":s.geometry,s.x,s.y,s.w,s.h,image,s.fill==null?"-":Integer.toHexString(s.fill),Base64.getEncoder().encodeToString(text.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        for(int i=0;i<s.kids.size();i++)walk(s.kids.get(i),page,id+"."+i);
    }
    public static void main(String[] args)throws Exception{
        SlideDeck d;try(CompoundFile c=new CompoundFile(new File(args[0]))){LegacyPpt p=new LegacyPpt(c.stream("PowerPoint Document"),c.has("Pictures")?c.stream("Pictures"):new byte[0]);d=p.read(c.stream("Current User"));System.err.println("style atoms "+p.formatted+" decoded, "+p.formatFallback+" fallback");}
        System.out.println("DECK\t"+d.width+"\t"+d.height+"\t"+d.slides.size());
        for(int i=0;i<d.slides.size();i++){var s=d.slides.get(i);System.out.println("SLIDE\t"+(i+1)+"\t"+Integer.toHexString(s.background));for(int j=0;j<s.backgroundShapes.size();j++)walk(s.backgroundShapes.get(j),i+1,"b"+j);for(int j=0;j<s.shapes.size();j++)walk(s.shapes.get(j),i+1,""+j);}
    }
}

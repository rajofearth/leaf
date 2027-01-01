package org.leafreader;
import java.util.*;
public final class PdfViewportTest{
    static int checks;
    static void check(boolean ok){if(!ok)throw new AssertionError("Invalid viewport geometry");checks++;}
    static void run(int vw,int vh,float sw,float lx,double scroll,int first,int last,float[] ratios){
        double[] prefix=new double[ratios.length+1];
        for(int i=0;i<ratios.length;i++)prefix[i+1]=prefix[i]+ratios[i]+.018;
        List<PdfViewport.Range> ranges=PdfViewport.fit(sw,lx,scroll,vw,vh,first,last,prefix,ratios);
        check(!ranges.isEmpty());long bytes=0;
        for(PdfViewport.Range r:ranges){
            check(r.pw>=1&&r.ph>=1&&r.pw<=32768&&r.ph<=32768);
            check(r.sx>=0&&r.sy>=0&&r.ex<=r.pw&&r.ey<=r.ph&&r.sx<r.ex&&r.sy<r.ey);
            check(r.sx%256==0&&r.sy%256==0);
            bytes+=r.bytes();
        }
        check(bytes<=PdfViewport.VISIBLE_BUDGET);
        System.out.println(vw+"x"+vh+" zoom-width "+sw+" visible raster bytes "+bytes);
    }
    public static void main(String[]args){
        PdfViewport.Zoom z=PdfViewport.zoom(704,1,8,100,2.5f,360,700);
        check(z!=null&&Math.abs(z.factor-2.5)<.001);check(Math.abs(z.x-520)<.001);check(Math.abs(z.y-1300)<.001);
        PdfViewport.Zoom back=PdfViewport.zoom(704,z.factor,-z.x,z.y,1/z.factor,360,700);
        check(back!=null&&Math.abs(back.factor-1)<.001);check(Math.abs(back.x+8)<.001);check(Math.abs(back.y-100)<.001);
        check(PdfViewport.zoom(704,1,8,0,Float.NaN,360,700)==null);
        check(PdfViewport.zoom(704,1,8,0,0,360,700)==null);
        check(PdfViewport.zoom(704,1,8,0,1000,360,700).factor==5);
        check(PdfViewport.zoom(704,1,8,0,.0001f,360,700).factor==.45f);
        float[] ratios={1.29f,1.29f,1.29f,1.29f,1.29f};
        run(720,1600,704,8,100,0,2,ratios);
        run(1080,2400,1060,10,100,0,2,ratios);
        run(1440,3200,1420,10,1050,0,3,ratios);
        run(3200,1440,3180,10,1800,0,2,ratios);
        run(1080,2400,5300,-2100,8000,0,4,ratios);
        run(720,1600,704,8,0,0,3,new float[]{.2f,.1f,1000f,1});
        // Same pinch trace: raster identity changes drastically less often.
        Set<Integer> exact=new HashSet<>(),moving=new HashSet<>();
        for(int step=0;step<=120;step++){
            float width=704*(1+4*step/120f);
            exact.add((int)Math.ceil(width/64)*64);
            moving.add(PdfViewport.gestureRasterWidth(width));
        }
        check(moving.size()<exact.size()/3);
        System.out.println("Pinch trace widths: "+exact.size()+" exact vs "+moving.size()+" gesture buckets (geometry simulation only)");
        PdfViewport.Tile t=new PdfViewport.Tile(0,512,768,256,256,256,256,false);
        check(t.left(0,1024)==512&&t.top(0,1536)==512&&t.right(0,1024)==1024&&t.bottom(0,1536)==1024);
        check(t.left(-100,1024)==412&&t.top(-200,1536)==312);
        check(t.equals(new PdfViewport.Tile(0,512,768,256,256,256,256,false)));
        check(!t.equals(new PdfViewport.Tile(0,640,960,256,256,256,256,false)));
        for(float ratio:new float[]{.001f,.2f,1.29f,2f,10f,1000f}){
            PdfViewport.Tile preview=PdfViewport.Tile.preview(0,ratio);
            check(preview.w>=1&&preview.w<=256&&preview.h>=1&&preview.h<=512);
            check((long)preview.w*preview.h*4<=PdfViewport.PREVIEW_CACHE_BYTES/2);
            check(preview.left(12,1000)==12&&preview.right(12,1000)==1012);
        }
        double[] prefix={0,1.308,2.616,3.924,5.232,6.54};long bytes=0;
        List<PdfViewport.Range> gesture=PdfViewport.fit(3520,-1000,500,720,1600,0,1,prefix,ratios,true);
        check(!gesture.isEmpty());
        for(PdfViewport.Range r:gesture)bytes+=r.bytes();
        check(bytes<=PdfViewport.VISIBLE_BUDGET);
        System.out.println("PASS "+checks+" PDF viewport geometry/visible cache assertions.");
    }
}

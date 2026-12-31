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
        System.out.println("PASS "+checks+" PDF viewport geometry/visible cache assertions.");
    }
}

package org.leafreader;
import java.util.*;

/** Pure geometry for the tile viewport, tested without Android. Full visible raster
 * allocation must fit the cache, otherwise draw/evict/draw would thrash endlessly. */
final class PdfViewport {
    static final int TILE=256,CACHE_BYTES=6*1024*1024,PREVIEW_CACHE_BYTES=1024*1024;
    static final long VISIBLE_BUDGET=CACHE_BYTES-2L*TILE*TILE*4;
    static final class Zoom{
        final float factor,x;final double y;
        Zoom(float factor,float x,double y){this.factor=factor;this.x=x;this.y=y;}
    }
    static Zoom zoom(float base,float current,float oldLeft,double scrollY,float scale,float focusX,float focusY){
        if(!Float.isFinite(base)||base<=0||!Float.isFinite(current)||current<=0||
           !Float.isFinite(oldLeft)||!Double.isFinite(scrollY)||!Float.isFinite(scale)||
           scale<=0||!Float.isFinite(focusX)||!Float.isFinite(focusY))return null;
        float factor=Math.max(.45f,Math.min(5f,current*scale)),ratio=factor/current;
        return new Zoom(factor,(focusX-oldLeft)*ratio-focusX,(scrollY+focusY)*ratio-focusY);
    }
    static final class Range{
        final int page,pw,ph,sx,sy,ex,ey;
        final float top,sh;
        Range(int page,int pw,int ph,int sx,int sy,int ex,int ey,float top,float sh){
            this.page=page;this.pw=pw;this.ph=ph;this.sx=sx;this.sy=sy;this.ex=ex;this.ey=ey;this.top=top;this.sh=sh;
        }
        long bytes(){return (long)(ex-sx)*(ey-sy)*4;}
    }
    static int gestureRasterWidth(float displayWidth){
        // Quarter-octave-like levels prevent creating a new tile grid on every pinch event.
        if(!Float.isFinite(displayWidth)||displayWidth<=0)return 64;
        double level=Math.floor(Math.log(displayWidth/64d)/Math.log(1.25));
        return Math.max(64,(int)Math.round(64*Math.pow(1.25,level)/64)*64);
    }
    static final class Tile {
        final int page,pw,ph,x,y,w,h;final boolean preview;
        Tile(int page,int pw,int ph,int x,int y,int w,int h,boolean preview){this.page=page;this.pw=pw;this.ph=ph;this.x=x;this.y=y;this.w=w;this.h=h;this.preview=preview;}
        static Tile preview(int page,float ratio){int w=Math.max(1,Math.min(256,(int)(512/ratio)));int h=Math.max(1,Math.min(512,Math.round(w*ratio)));return new Tile(page,w,h,0,0,w,h,true);}
        float left(float pageLeft,float displayWidth){return pageLeft+x*displayWidth/pw;}
        float top(float pageTop,float displayHeight){return pageTop+y*displayHeight/ph;}
        float right(float pageLeft,float displayWidth){return pageLeft+(x+w)*displayWidth/pw;}
        float bottom(float pageTop,float displayHeight){return pageTop+(y+h)*displayHeight/ph;}
        double distance(float pageLeft,float pageTop,float displayWidth,float displayHeight,int vw,int vh){
            double dx=(left(pageLeft,displayWidth)+right(pageLeft,displayWidth)-vw)/2d,dy=(top(pageTop,displayHeight)+bottom(pageTop,displayHeight)-vh)/2d;return dx*dx+dy*dy;
        }
        @Override public boolean equals(Object obj){if(!(obj instanceof Tile))return false;Tile t=(Tile)obj;return page==t.page&&pw==t.pw&&ph==t.ph&&x==t.x&&y==t.y&&w==t.w&&h==t.h&&preview==t.preview;}
        @Override public int hashCode(){int v=page;v=31*v+pw;v=31*v+ph;v=31*v+x;v=31*v+y;v=31*v+w;v=31*v+h;return 31*v+(preview?1:0);}
    }
    static List<Range> fit(float sw,float lx,double scrollY,int vw,int vh,int first,int last,double[] prefix,float[] ratios){
        return fit(sw,lx,scrollY,vw,vh,first,last,prefix,ratios,false);
    }
    static List<Range> fit(float sw,float lx,double scrollY,int vw,int vh,int first,int last,double[] prefix,float[] ratios,boolean gesture){
        float target=gesture?gestureRasterWidth(sw):sw;
        for(float quality=1f;quality>=.001f;quality*=.75f){
            ArrayList<Range> ranges=new ArrayList<>();long bytes=0;
            for(int p=first;p<=last;p++){
                float ratio=ratios[p],sh=ratio*sw,top=(float)(prefix[p]*sw-scrollY);
                if(top+sh<=0||top>=vh||lx>=vw||lx+sw<=0)continue;
                int pw=Math.max(1,Math.min((int)Math.ceil(target*quality/64)*64,Math.min(32768,(int)Math.floor(32768/ratio))));
                int ph=Math.max(1,Math.min(32768,Math.round(pw*ratio)));
                int sx=Math.max(0,(int)Math.floor(Math.max(0,-lx)*pw/sw/TILE)*TILE);
                int ex=Math.min(pw,(int)Math.ceil((Math.min(vw,lx+sw)-lx)*pw/sw/TILE)*TILE);
                int sy=Math.max(0,(int)Math.floor(Math.max(0,-top)*ph/sh/TILE)*TILE);
                int ey=Math.min(ph,(int)Math.ceil((Math.min(vh,top+sh)-top)*ph/sh/TILE)*TILE);
                if(sx>=ex||sy>=ey)continue;
                Range range=new Range(p,pw,ph,sx,sy,ex,ey,top,sh);ranges.add(range);bytes+=range.bytes();
            }
            if(bytes<=VISIBLE_BUDGET)return ranges;
        }
        // Pathological documents with thousands of slivers must not thrash the cache.
        // The caller shows a limit message rather than allocating an unbounded viewport.
        return Collections.emptyList();
    }
}

package org.leafreader;
import android.graphics.*;
import android.view.*;
import android.widget.OverScroller;
import android.util.LruCache;
import java.util.*;

/** Continuous fit-width PDF reader. Rasterizes only visible 256 px tiles,
 * limits queued work and caches at most 6 MiB of decoded tile pixels. */
final class PdfPagedView extends View {
    private static final int TILE=PdfViewport.TILE, PEN=8;
    final MainActivity owner;final Pdfium.Document document;
    private final double[] prefix;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(PdfViewport.CACHE_BYTES){
        protected int sizeOf(String key,Bitmap bitmap){return bitmap.getAllocationByteCount();}
    };
    private final HashSet<String> pending=new HashSet<>();
    private final LinkedHashSet<String> failed=new LinkedHashSet<>();
    private final OverScroller fling;
    private final GestureDetector gestures;
    private final ScaleGestureDetector pinch;
    private float zoom=1,base=1,x;
    private double y;
    private volatile boolean disposed;private boolean multiTouch;
    PdfPagedView(MainActivity a,Pdfium.Document d){
        super(a);owner=a;document=d;prefix=new double[d.ratios.length+1];
        for(int i=0;i<d.ratios.length;i++)prefix[i+1]=prefix[i]+d.ratios[i]+.018;
        fling=new OverScroller(a);
        setContentDescription("PDF document. Tap to show controls; swipe to scroll; pinch to zoom.");setClickable(true);setFocusable(true);
        pinch=new ScaleGestureDetector(a,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScaleBegin(ScaleGestureDetector s){fling.forceFinished(true);return true;}
            @Override public boolean onScale(ScaleGestureDetector s){zoomAt(s.getScaleFactor(),s.getFocusX(),s.getFocusY());return true;}
        });
        pinch.setQuickScaleEnabled(false);
        gestures=new GestureDetector(a,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){fling.forceFinished(true);return true;}
            @Override public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy){
                if(!pinch.isInProgress()){owner.readerScrolled();x+=dx;y+=dy;changed();}return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e){zoomAt((zoom>1.05f?1:2.5f)/zoom,e.getX(),e.getY());return true;}
            @Override public boolean onSingleTapConfirmed(MotionEvent e){return performClick();}
            @Override public boolean onFling(MotionEvent a,MotionEvent b,float vx,float vy){
                if(maxY()<Integer.MAX_VALUE){fling.fling((int)x,(int)y,-(int)vx,-(int)vy,0,(int)maxX(),0,(int)maxY());postInvalidateOnAnimation();}
                return true;
            }
        });
    }
    float width(){return base*zoom;}
    float left(){return width()<=getWidth()?(getWidth()-width())/2:-x;}
    float maxX(){return Math.max(0,width()-getWidth());}
    double maxY(){return Math.max(0,prefix[prefix.length-1]*width()-getHeight());}
    int locate(double t){int lo=0,hi=document.ratios.length-1;while(lo<hi){int m=(lo+hi)/2;if(t<prefix[m+1])hi=m;else lo=m+1;}return lo;}
    void changed(){
        x=Math.max(0,Math.min(maxX(),x));y=Math.max(0,Math.min(maxY(),y));
        owner.pagePosition(locate((y+getHeight()*.32)/width()));invalidate();
    }
    void go(int page){int i=Math.max(0,Math.min(document.ratios.length-1,page));fling.forceFinished(true);y=prefix[i]*width();changed();}
    void zoomAt(float scale,float focusX,float focusY){
        PdfViewport.Zoom next=PdfViewport.zoom(base,zoom,left(),y,scale,focusX,focusY);
        if(next==null)return;
        fling.forceFinished(true);zoom=next.factor;x=next.x;y=next.y;changed();
    }
    void zoomCenter(float scale){zoomAt(scale,getWidth()*.5f,getHeight()*.5f);}
    void fitWidth(){int page=locate(y/width());zoom=1;x=0;go(page);}
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        float old=width();base=Math.max(1,w-owner.dp(10));
        if(oldW>0)y*=width()/old;changed();
    }
    @Override public boolean performClick(){super.performClick();owner.toggleReaderChrome();return true;}
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN)multiTouch=false;
        if(!multiTouch&&e.getPointerCount()>1){
            multiTouch=true;fling.forceFinished(true);
            MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
            gestures.onTouchEvent(cancel);cancel.recycle();
        }
        pinch.onTouchEvent(e);
        if(!multiTouch)gestures.onTouchEvent(e);
        // Suppress the entire remainder of a pinch, including its last pointer
        // up, so no phantom tap, chrome toggle or fling can follow a pinch.
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)multiTouch=false;
        return true;
    }
    @Override public void computeScroll(){if(fling.computeScrollOffset()){x=fling.getCurrX();y=fling.getCurrY();changed();postInvalidateOnAnimation();}}
    void request(String key,int page,int pw,int ph,int tx,int ty,int tw,int th){
        if(disposed||failed.contains(key)||pending.size()>=PEN||!pending.add(key))return;
        owner.worker.execute(()->{
            Bitmap tile=null;
            if(!disposed)try{tile=document.render(page,pw,ph,tx,ty,tw,th);}catch(RuntimeException|OutOfMemoryError ignored){}
            Bitmap ready=tile;
            // Run on main rather than View.post; a detached view must not retain its bitmap.
            owner.runOnUiThread(()->{
                pending.remove(key);
                if(disposed){if(ready!=null)ready.recycle();return;}
                if(ready!=null)cache.put(key,ready);
                else{failed.add(key);if(failed.size()>128)failed.remove(failed.iterator().next());}
                invalidate();
            });
        });
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.drawColor(owner.readerBackdrop());
        final float sw=width(),lx=left();
        if(sw<=0||getHeight()==0||getWidth()==0)return;
        int first=locate(y/sw),last=locate((y+getHeight())/sw);
        java.util.List<PdfViewport.Range> ranges=PdfViewport.fit(sw,lx,y,getWidth(),getHeight(),first,last,prefix,document.ratios);
        for(PdfViewport.Range r:ranges){
            int p=r.page,pw=r.pw,ph=r.ph,startX=r.sx,stopX=r.ex,startY=r.sy,stopY=r.ey;
            float sh=r.sh,top=r.top;
            paint.setColor(Color.WHITE);c.drawRect(lx,top,lx+sw,top+sh,paint);
            for(int ty=startY;ty<stopY;ty+=TILE)for(int tx=startX;tx<stopX;tx+=TILE){
                int tw=Math.min(TILE,pw-tx),th=Math.min(TILE,ph-ty);
                String key=p+":"+pw+":"+ph+":"+tx+":"+ty;
                Bitmap bitmap=cache.get(key);
                RectF dest=new RectF(lx+tx*sw/pw,top+ty*sh/ph,lx+(tx+tw)*sw/pw,top+(ty+th)*sh/ph);
                if(bitmap!=null)c.drawBitmap(bitmap,null,dest,paint);
                else if(failed.contains(key)){paint.setColor(0xffeeeeee);c.drawRect(dest,paint);}
                else request(key,p,pw,ph,tx,ty,tw,th);
            }
        }
    }
    void dispose(){disposed=true;fling.forceFinished(true);cache.evictAll();failed.clear();pending.clear();}
}

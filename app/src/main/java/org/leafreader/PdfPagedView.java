package org.leafreader;
import android.graphics.*;
import android.view.*;
import android.widget.OverScroller;
import android.util.LruCache;
import java.util.*;

/** Continuous fit-width PDF reader. Rasterizes only visible 256 px tiles,
 * reuses lower-resolution imagery and bounds raster caches to 7 MiB total. */
final class PdfPagedView extends View {
    private static final int TILE=PdfViewport.TILE, PEN=2;
    final MainActivity owner;final Pdfium.Document document;
    private final double[] prefix;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final LruCache<PdfViewport.Tile,Bitmap> cache=new LruCache<PdfViewport.Tile,Bitmap>(PdfViewport.CACHE_BYTES){
        protected int sizeOf(PdfViewport.Tile key,Bitmap bitmap){return bitmap.getAllocationByteCount();}
    };
    private final LruCache<PdfViewport.Tile,Bitmap> previews=new LruCache<PdfViewport.Tile,Bitmap>(PdfViewport.PREVIEW_CACHE_BYTES){
        protected int sizeOf(PdfViewport.Tile key,Bitmap bitmap){return bitmap.getAllocationByteCount();}
    };
    private final HashSet<PdfViewport.Tile> pending=new HashSet<>();
    private final LinkedHashSet<PdfViewport.Tile> failed=new LinkedHashSet<>();
    // Immutable snapshots cross the UI/render worker boundary. Obsolete queued work
    // is skipped and stale results never evict the actively viewed raster.
    private volatile Set<PdfViewport.Tile> desired=Collections.emptySet();
    private final OverScroller fling;
    private final GestureDetector gestures;
    private final ScaleGestureDetector pinch;
    private float zoom=1,base=1,x;
    private double y;
    private volatile boolean disposed;private boolean multiTouch,scaling;
    PdfPagedView(MainActivity a,Pdfium.Document d){
        super(a);owner=a;document=d;prefix=new double[d.ratios.length+1];
        for(int i=0;i<d.ratios.length;i++)prefix[i+1]=prefix[i]+d.ratios[i]+.018;
        fling=new OverScroller(a);
        setContentDescription("PDF document. Tap to show controls; swipe to scroll; pinch to zoom.");setClickable(true);setFocusable(true);
        pinch=new ScaleGestureDetector(a,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScaleBegin(ScaleGestureDetector s){fling.forceFinished(true);scaling=true;invalidate();return true;}
            @Override public boolean onScale(ScaleGestureDetector s){zoomAt(s.getScaleFactor(),s.getFocusX(),s.getFocusY());return true;}
            @Override public void onScaleEnd(ScaleGestureDetector s){scaling=false;invalidate();}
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
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){multiTouch=false;if(scaling){scaling=false;invalidate();}}
        return true;
    }
    @Override public void computeScroll(){if(fling.computeScrollOffset()){x=fling.getCurrX();y=fling.getCurrY();changed();postInvalidateOnAnimation();}}
    void request(PdfViewport.Tile key){
        if(disposed||failed.contains(key)||pending.size()>=PEN||!pending.add(key))return;
        owner.worker.execute(()->{
            Bitmap tile=null;boolean attempted=false;
            if(!disposed&&desired.contains(key))try{
                attempted=true;tile=document.render(key.page,key.pw,key.ph,key.x,key.y,key.w,key.h);
            }catch(RuntimeException|OutOfMemoryError ignored){}
            final Bitmap ready=tile;final boolean rendered=attempted;
            owner.runOnUiThread(()->{
                pending.remove(key);
                if(disposed||!desired.contains(key)){if(ready!=null)ready.recycle();if(!disposed)invalidate();return;}
                if(ready!=null)(key.preview?previews:cache).put(key,ready);
                else if(rendered){failed.add(key);if(failed.size()>128)failed.remove(failed.iterator().next());}
                invalidate();
            });
        });
    }
    void drawTile(Canvas c,PdfViewport.Tile t,Bitmap bitmap,float lx,float top,float sw,float sh){
        c.drawBitmap(bitmap,null,new RectF(t.left(lx,sw),t.top(top,sh),t.right(lx,sw),t.bottom(top,sh)),paint);
    }
    static final class Candidate{
        final PdfViewport.Tile tile;final double priority;
        Candidate(PdfViewport.Tile tile,double distance){this.tile=tile;priority=distance;}
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.drawColor(owner.readerBackdrop());
        final float sw=width(),lx=left();
        if(sw<=0||getHeight()==0||getWidth()==0)return;
        int first=locate(y/sw),last=locate((y+getHeight())/sw);
        List<PdfViewport.Range> ranges=PdfViewport.fit(sw,lx,y,getWidth(),getHeight(),first,last,prefix,document.ratios,scaling);
        HashSet<PdfViewport.Tile> current=new HashSet<>();
        ArrayList<Candidate> missing=new ArrayList<>();
        // Cached tiles from prior zoom levels act as an immediate, spatially
        // aligned fallback. They are never counted as final-quality renders.
        Map<PdfViewport.Tile,Bitmap> old=cache.snapshot();
        ArrayList<Map.Entry<PdfViewport.Tile,Bitmap>> fallback=new ArrayList<>(old.entrySet());
        fallback.sort(Comparator.comparingInt(e->e.getKey().pw));
        for(PdfViewport.Range r:ranges){
            int p=r.page,pw=r.pw,ph=r.ph;
            float sh=r.sh,top=r.top;
            paint.setColor(Color.WHITE);c.drawRect(lx,top,lx+sw,top+sh,paint);
            ArrayList<PdfViewport.Tile> exact=new ArrayList<>();boolean allReady=true;
            for(int ty=r.sy;ty<r.ey;ty+=TILE)for(int tx=r.sx;tx<r.ex;tx+=TILE){
                PdfViewport.Tile t=new PdfViewport.Tile(p,pw,ph,tx,ty,Math.min(TILE,pw-tx),Math.min(TILE,ph-ty),false);
                current.add(t);exact.add(t);if(!old.containsKey(t))allReady=false;
            }
            if(!allReady){
                PdfViewport.Tile preview=PdfViewport.Tile.preview(p,document.ratios[p]);current.add(preview);
                Bitmap baseImage=previews.get(preview);
                if(baseImage!=null)drawTile(c,preview,baseImage,lx,top,sw,sh);
                else if(!failed.contains(preview))missing.add(new Candidate(preview,-1));
                for(Map.Entry<PdfViewport.Tile,Bitmap> e:fallback){
                    PdfViewport.Tile t=e.getKey();if(t.page==p&&t.pw!=pw)drawTile(c,t,e.getValue(),lx,top,sw,sh);
                }
            }
            for(PdfViewport.Tile t:exact){
                Bitmap bitmap=cache.get(t);
                if(bitmap!=null)drawTile(c,t,bitmap,lx,top,sw,sh);
                else if(!failed.contains(t))missing.add(new Candidate(t,t.distance(lx,top,sw,sh,getWidth(),getHeight())));
            }
        }
        desired=Collections.unmodifiableSet(current);
        // Whole-page previews paint first, then center-visible final tiles.
        // A max of two jobs can be queued; old requests become no-ops on the worker.
        missing.sort(Comparator.comparingDouble(m->m.priority));
        for(Candidate candidate:missing){if(pending.size()>=PEN)break;request(candidate.tile);}
    }
    void dispose(){disposed=true;desired=Collections.emptySet();fling.forceFinished(true);cache.evictAll();previews.evictAll();failed.clear();pending.clear();}
}

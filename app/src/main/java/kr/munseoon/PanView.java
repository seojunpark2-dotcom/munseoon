package kr.munseoon;

import android.content.Context;
import android.graphics.*;
import android.util.LruCache;
import android.view.*;
import android.widget.OverScroller;
import android.widget.Toast;
import java.util.*;
import java.util.concurrent.Executor;

// Geometry uses document coordinates. The worker never touches the view's cache.
abstract class PanView<K> extends View {
    final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    final float width,height;
    float x,y,scale=1;
    private float zoom=1;
    private final Executor worker;
    private final ScaleGestureDetector pinch;
    private final GestureDetector gestures;
    private final OverScroller fling;
    private final LruCache<K,Bitmap> cache=new LruCache<>(48*1024*1024){
        @Override protected int sizeOf(K key,Bitmap b){ return b.getAllocationByteCount(); }
    };
    private final Set<K> failed=new HashSet<>();
    private final Set<K> wanted=new LinkedHashSet<>();
    private final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean loading;
    private volatile boolean closed;

    PanView(Context ctx,Executor worker,float width,float height){
        super(ctx);
        this.worker=worker;
        this.width=width;
        this.height=height;
        setBackgroundColor(0xffe2e9e7);
        fling=new OverScroller(ctx);
        pinch=new ScaleGestureDetector(ctx,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){
                magnify(zoom*d.getScaleFactor(),d.getFocusX(),d.getFocusY());
                return true;
            }
        });
        gestures=new GestureDetector(ctx,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){ return true; }
            @Override public boolean onDoubleTap(MotionEvent e){
                magnify(zoom>1?1:2.5f,e.getX(),e.getY());
                return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e){
                if(!closed)tap(x+e.getX()/scale,y+e.getY()/scale);
                return true;
            }
            @Override public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy){
                if(!pinch.isInProgress())move(x+dx/scale,y+dy/scale);
                return true;
            }
            @Override public boolean onFling(MotionEvent a,MotionEvent b,float vx,float vy){
                if(!pinch.isInProgress()){
                    fling.fling(Math.round(x),Math.round(y),Math.round(-vx/scale),Math.round(-vy/scale),
                        0,(int)Math.max(0,width-getWidth()/scale),0,(int)Math.max(0,height-getHeight()/scale));
                    postInvalidateOnAnimation();
                }
                return true;
            }
        });
    }

    abstract float baseScale();
    float minZoom(){ return 1; }
    abstract Bitmap render(K key) throws Exception;
    abstract void drawContent(Canvas canvas);
    void tap(float px,float py){}
    void moved(){}
    void close(){
        closed=true;
        stop();
        cache.evictAll();
        wanted.clear();
    }
    void stop(){ fling.forceFinished(true); }
    void move(float left,float top){
        x=Math.max(0,Math.min(width-getWidth()/scale,left));
        y=Math.max(0,Math.min(height-getHeight()/scale,top));
        moved();
        invalidate();
    }
    private void magnify(float target,float fx,float fy){
        zoom=Math.max(minZoom(),Math.min(6,target));
        float previous=scale;
        scale=baseScale()*zoom;
        move(x+fx/previous-fx/scale,y+fy/previous-fy/scale);
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        stop();
        if(w>0 && h>0)magnify(zoom,0,0);
    }
    @Override public void computeScroll(){
        if(fling.computeScrollOffset()){
            move(fling.getCurrX(),fling.getCurrY());
            postInvalidateOnAnimation();
        }
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN)stop();
        pinch.onTouchEvent(event);
        gestures.onTouchEvent(event);
        return true;
    }
    @Override public boolean performClick(){ super.performClick(); return true; }

    void seed(K key,Bitmap bitmap){ cache.put(key,bitmap); }
    Bitmap bitmap(K key){
        Bitmap b=cache.get(key);
        if(b==null && !failed.contains(key))wanted.add(key);
        return b;
    }
    @Override protected void onDraw(Canvas canvas){
        if(closed)return;
        wanted.clear();
        canvas.save();
        canvas.scale(scale,scale);
        canvas.translate(-x,-y);
        drawContent(canvas);
        canvas.restore();
        requestNext();
    }
    // Rebuild the visible set on each frame, so flinging never queues a whole document.
    private void requestNext(){
        if(loading || wanted.isEmpty() || closed)return;
        K key=wanted.iterator().next();
        wanted.remove(key);
        loading=true;
        worker.execute(()->{
            if(closed)return;
            try{
                Bitmap result=render(key);
                main.post(()->{
                    if(closed)return;
                    loading=false;
                    wanted.remove(key);
                    cache.put(key,result);
                    invalidate();
                    requestNext();
                });
            }catch(Exception | LinkageError | OutOfMemoryError e){
                main.post(()->{
                    if(closed)return;
                    loading=false;
                    wanted.remove(key);
                    if(failed.isEmpty())Toast.makeText(getContext(),"일부 내용을 표시할 수 없습니다.",Toast.LENGTH_LONG).show();
                    failed.add(key);
                    invalidate();
                });
            }
        });
    }
}

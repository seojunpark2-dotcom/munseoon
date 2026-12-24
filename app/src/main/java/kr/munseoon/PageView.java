package kr.munseoon;

import android.content.Context;
import android.graphics.*;
import android.view.*;

final class PageView extends View {
    interface Listener {
        void turn(int delta);
        void place(float x,float y);
    }
    private final Listener listener;
    private final ScaleGestureDetector scale;
    private final GestureDetector gestures;
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF frame=new RectF();
    private Bitmap bitmap;
    private float zoom=1, dx, dy;
    boolean placing;

    PageView(Context context,Listener callbacks){
        super(context);
        listener=callbacks;
        setBackgroundColor(0xFFE2E9E7);
        setContentDescription("문서 미리보기. 두 번 눌러 확대하고 좌우로 넘기세요.");
        scale=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){
                magnify(zoom*d.getScaleFactor(),d.getFocusX(),d.getFocusY());
                return true;
            }
        });
        gestures=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){ return true; }
            @Override public boolean onDoubleTap(MotionEvent e){
                magnify(zoom>1?1:2.5f,e.getX(),e.getY());
                return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e){
                if(placing && bitmap!=null && frame.contains(e.getX(),e.getY())){
                    placing=false;
                    performClick();
                    listener.place((e.getX()-frame.left)/frame.width(),(e.getY()-frame.top)/frame.height());
                }
                return true;
            }
            @Override public boolean onScroll(MotionEvent a,MotionEvent b,float x,float y){
                if(zoom>1 && !scale.isInProgress()){ dx-=x; dy-=y; invalidate(); }
                return true;
            }
            @Override public boolean onFling(MotionEvent a,MotionEvent b,float vx,float vy){
                if(zoom==1 && !placing && a!=null && Math.abs(vx)>Math.abs(vy) && Math.abs(a.getX()-b.getX())>getWidth()*.14f)
                    listener.turn(vx<0?1:-1);
                return true;
            }
        });
    }

    void display(Bitmap b){
        if(bitmap!=null && bitmap!=b)bitmap.recycle();
        bitmap=b;
        dx=dy=0; zoom=1; placing=false;
        invalidate();
    }
    private void magnify(float target,float x,float y){
        float next=Math.max(1,Math.min(6,target));
        dx=(dx+getWidth()/2f-x)*next/zoom-getWidth()/2f+x;
        dy=(dy+getHeight()/2f-y)*next/zoom-getHeight()/2f+y;
        zoom=next;
        invalidate();
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        scale.onTouchEvent(event);
        gestures.onTouchEvent(event);
        return true;
    }
    @Override public boolean performClick(){ super.performClick(); return true; }
    @Override protected void onDraw(Canvas c){
        if(bitmap==null)return;
        float margin=8*getResources().getDisplayMetrics().density;
        float fit=Math.min((getWidth()-margin)/bitmap.getWidth(),(getHeight()-margin)/bitmap.getHeight());
        float w=bitmap.getWidth()*fit*zoom,h=bitmap.getHeight()*fit*zoom;
        float a=Math.max(0,(w-getWidth())/2), b=Math.max(0,(h-getHeight())/2);
        dx=Math.max(-a,Math.min(a,dx)); dy=Math.max(-b,Math.min(b,dy));
        frame.set(0,0,w,h);
        frame.offset((getWidth()-w)/2+dx,(getHeight()-h)/2+dy);
        c.drawBitmap(bitmap,null,frame,paint);
    }
}

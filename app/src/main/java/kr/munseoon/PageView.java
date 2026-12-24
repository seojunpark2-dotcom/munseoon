package kr.munseoon;

import android.content.Context;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.Executor;

final class PageView extends PanView<Integer> {
    interface Listener {
        void current(int index);
        void place(int index,float x,float y);
    }

    static final class Layout {
        static final int WIDTH=1536, GAP=16;
        final File file;
        final float[] top,heights;

        Layout(File file) throws IOException {
            this.file=file;
            try(PdfRenderer pdf=PdfTools.open(file)){
                int count=pdf.getPageCount();
                if(count<1)throw new IOException();
                top=new float[count];
                heights=new float[count];
                for(int i=0;i<count;i++){
                    try(PdfRenderer.Page page=pdf.openPage(i)){
                        if(page.getWidth()<1 || page.getHeight()<1)throw new IOException();
                        heights[i]=WIDTH*(float)page.getHeight()/page.getWidth();
                        if(i>0)top[i]=top[i-1]+heights[i-1]+GAP;
                    }
                }
            }
        }
        int count(){ return top.length; }
        float height(){ return top[count()-1]+heights[count()-1]; }
        int at(float y){
            int index=Arrays.binarySearch(top,y);
            return index>=0?index:Math.max(0,-index-2);
        }
        float fraction(int index,float y){ return (y-top[index])/heights[index]; }
    }

    private final Listener listener;
    private final Layout layout;
    private int current=0;
    private volatile int edge=1800;
    boolean placing;

    PageView(Context ctx,Executor worker,Layout layout,Bitmap first,Listener listener){
        super(ctx,worker,Layout.WIDTH,layout.height());
        this.listener=listener;
        this.layout=layout;
        seed(0,first);
        setContentDescription("문서 미리보기. 위아래로 스크롤하고 두 번 눌러 확대하세요.");
    }

    @Override float baseScale(){ return getWidth()/width; }
    // Visible pages span at most h/w page widths plus two partial pages.
    // Reserve room for the larger first image and bitmap rounding in the 48 MiB cache.
    static int previewEdge(int w,int h){
        double span=h/(double)Math.max(1,w)+2;
        return Math.min(1800,(int)Math.sqrt(8_000_000/span));
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        edge=previewEdge(w,h);
        super.onSizeChanged(w,h,oldW,oldH);
    }
    @Override Bitmap render(Integer index) throws IOException {
        return PdfTools.render(layout.file,index,edge);
    }
    @Override void drawContent(Canvas canvas){
        float bottom=y+getHeight()/scale;
        for(int i=layout.at(y);i<layout.count() && layout.top[i]<bottom;i++){
            RectF rect=new RectF(0,layout.top[i],width,layout.top[i]+layout.heights[i]);
            paint.setColor(Color.WHITE);
            canvas.drawRect(rect,paint);
            Bitmap b=bitmap(i);
            if(b!=null)canvas.drawBitmap(b,null,rect,paint);
        }
    }
    @Override void moved(){
        if(layout==null)return;
        // Choose the page with the most visible area. Preserve a selected slide on ties.
        float bottom=y+getHeight()/scale;
        int best=current;
        float visible=visibleHeight(current,bottom);
        for(int i=layout.at(y);i<layout.count() && layout.top[i]<bottom;i++){
            float h=visibleHeight(i,bottom);
            if(h>visible+0.5f){ best=i; visible=h; }
        }
        if(y<=0)best=0;
        else if(bottom>=height-0.5f)best=layout.count()-1;
        select(best);
    }
    private float visibleHeight(int i,float bottom){
        return Math.min(bottom,layout.top[i]+layout.heights[i])-Math.max(y,layout.top[i]);
    }
    private void select(int index){
        if(current!=index){
            current=index;
            listener.current(index);
        }
    }
    void jump(int index){
        stop();
        move(0,layout.top[index]);
        select(index);
    }
    @Override void tap(float px,float py){
        int index=layout.at(py);
        float fraction=layout.fraction(index,py);
        if(fraction<0 || fraction>1 || bitmap(index)==null)return;
        performClick();
        select(index);
        if(!placing)return;
        placing=false;
        listener.place(index,px/width,fraction);
    }
}

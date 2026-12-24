package kr.munseoon;

import android.content.Context;
import android.graphics.*;
import java.util.concurrent.Executor;
import static kr.munseoon.OfficeEngine.Book.TILE;

final class SheetView extends PanView<Long> {
    private final OfficeEngine.Book book;
    private final int index;

    SheetView(Context ctx,Executor worker,OfficeEngine.Book book,int index,Point size,Bitmap first){
        super(ctx,worker,size.x,size.y);
        this.book=book;
        this.index=index;
        seed(0L,first);
        setBackgroundColor(Color.WHITE);
        setContentDescription("엑셀 시트. 가로와 세로로 스크롤하고 두 손가락으로 확대하세요.");
    }

    @Override float baseScale(){ return getResources().getDisplayMetrics().density/2f; }
    @Override float minZoom(){
        return Math.max(0.5f,Math.max(getWidth(),getHeight())/(7f*TILE*baseScale()));
    }
    @Override Bitmap render(Long key){
        return book.tile(index,key.intValue(),(int)(key>>>32));
    }
    @Override void drawContent(Canvas canvas){
        float right=Math.min(width,x+getWidth()/scale);
        float bottom=Math.min(height,y+getHeight()/scale);
        for(int row=(int)y/TILE;row*TILE<bottom;row++){
            for(int col=(int)x/TILE;col*TILE<right;col++){
                Bitmap b=bitmap(((long)row<<32)|col);
                if(b!=null)canvas.drawBitmap(b,col*TILE,row*TILE,paint);
            }
        }
    }
}

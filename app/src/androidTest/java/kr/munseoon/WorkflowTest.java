package kr.munseoon;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import androidx.test.platform.app.InstrumentationRegistry;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import org.junit.*;
import java.io.*;
import java.nio.file.Files;
import static org.junit.Assert.*;

public class WorkflowTest {
    Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    File temp(String suffix) throws Exception { return File.createTempFile("sample", suffix, ctx.getCacheDir()); }
    File asset(String name) throws Exception {
        File f=temp(name);
        try(InputStream in=InstrumentationRegistry.getInstrumentation().getContext().getAssets().open(name)){
            Files.copy(in,f.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        return f;
    }
    @Before public void setup(){ PDFBoxResourceLoader.init(ctx); }
    @Test public void narrowPreviewBudget(){
        int edge=PageView.previewEdge(360,1440);
        assertTrue(edge>0 && 6L*edge*edge*4<48L*1024*1024);
    }

    @Test public void unavailableRecent() throws Exception {
        android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
        android.content.Intent start=new android.content.Intent(ctx,MainActivity.class)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        MainActivity activity=(MainActivity)inst.startActivitySync(start);
        android.content.SharedPreferences prefs=ctx.getSharedPreferences("recent",0);
        String before=prefs.getString("files","[]");
        try{
            inst.runOnMainSync(()->activity.load(android.net.Uri.parse("content://kr.munseoon.missing/file"),
                "application/pdf",true));
            android.app.UiAutomation automation=inst.getUiAutomation();
            boolean found=false;
            for(int i=0;i<100 && !found;i++){
                android.view.accessibility.AccessibilityNodeInfo root=automation.getRootInActiveWindow();
                found=root!=null && !root.findAccessibilityNodeInfosByText("파일을 다시 선택해 주세요").isEmpty();
                if(!found)Thread.sleep(150);
            }
            assertTrue("reselection dialog",found);
            assertEquals(before,prefs.getString("files","[]"));
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        }finally{
            inst.runOnMainSync(activity::finish);
        }
    }
    @Test public void continuousPages() throws Exception {
        File paper=asset("paper.pdf");
        PageView.Layout layout=new PageView.Layout(paper);
        assertEquals(2,layout.count());
        assertEquals(0,layout.at(0));
        assertEquals(0,layout.at(layout.top[1]-1));
        assertEquals(1,layout.at(layout.top[1]));
        assertEquals(1,layout.at(layout.height()-1));
        assertEquals(0.5f,layout.fraction(1,layout.top[1]+layout.heights[1]/2f),0.001f);
        Bitmap first=PdfTools.render(paper,0,500), second=PdfTools.render(paper,1,500);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            int[] current={0}, marked={-1};
            PageView view=new PageView(ctx,Runnable::run,layout,first,new PageView.Listener(){
                public void current(int index){ current[0]=index; }
                public void place(int index,float x,float y){ marked[0]=index; }
            });
            view.seed(1,second);
            view.layout(0,0,600,700);
            view.move(0,layout.top[1]-400);
            assertEquals(1,current[0]);
            view.placing=true;
            view.tap(20,layout.top[1]-3);
            assertTrue(view.placing);
            view.tap(20,layout.top[1]-100);
            assertEquals(0,marked[0]);
            assertFalse(view.placing);
            view.jump(1);
            assertEquals(1,current[0]);
            view.jump(0);
            assertEquals(0,current[0]);
            view.close();
        });
    }
    @Test public void sheetTilesAndPrinting() throws Exception {
        for(String name:new String[]{"budget.xlsx","budget.xls"}){
            try(OfficeEngine.Book book=OfficeEngine.openBook(ctx,asset(name))){
                assertEquals(2,book.names.length);
                assertFalse(book.names[0].isEmpty());
                assertNotEquals(book.names[0],book.names[1]);
                android.graphics.Point size=book.select(0);
                assertTrue(size.x>0 && size.y>0);
                Bitmap a=book.tile(0,0);
                book.select(1);
                Bitmap b=book.tile(0,0);
                assertFalse(a.sameAs(b));
                assertTrue(a.sameAs(book.tile(0,0,0)));
                assertFalse(a.sameAs(book.tile(0,1,0)));
                File pdf=temp(".pdf");
                book.print(pdf);
                assertEquals(2,PdfTools.count(pdf));
            }
        }
    }
    @Test public void recentOrderAndRemoval(){
        android.content.SharedPreferences prefs=ctx.getSharedPreferences("testRecent",0);
        prefs.edit().clear().commit();
        RecentDocuments history=new RecentDocuments(ctx,prefs);
        for(int i=0;i<12;i++)history.add(android.net.Uri.parse("content://example/"+i),"파일"+i,"pdf");
        android.net.Uri uri=android.net.Uri.parse("content://example/5");
        history.add(uri,"변경","xlsx");
        history=new RecentDocuments(ctx,prefs);
        assertEquals(10,history.list().size());
        assertEquals("변경",history.list().get(0).name);
        assertEquals("파일11",history.list().get(1).name);
        history.remove(uri);
        assertEquals(9,history.list().size());
        assertEquals("파일11",history.list().get(0).name);
    }
    @Test public void roundTrip() throws Exception {
        for(String name:new String[]{"budget.xlsx","plan.pptx"}){
            File src=asset(name), out=temp(name);
            String old=name.endsWith("xlsx")?"교통비":"기획안";
            Ooxml.Entry item=Ooxml.entries(src).stream().filter(e->e.value.equals(old)).findFirst().get();
            Ooxml.change(src,out,item,"서울 & 부산 <1>");
            assertTrue(Ooxml.entries(out).stream().anyMatch(e->e.label.equals(item.label) && e.index==item.index && e.value.equals("서울 & 부산 <1>")));
            File printed=temp(".pdf");
            OfficeEngine.convert(ctx,out,printed);
            assertEquals(2,PdfTools.count(printed));
            assertTrue(Ooxml.entries(src).stream().anyMatch(e->e.value.equals(old)));
            assertFalse(Ooxml.entries(src).stream().anyMatch(e->e.label.endsWith("B3")));
        }
    }
    @Test public void officePages() throws Exception {
        for(String name:new String[]{"budget.xlsx","plan.pptx","budget.xls","plan.ppt"}){
            File src=asset(name), out=temp(".pdf");
            OfficeEngine.convert(ctx,src,out);
            assertEquals(2,PdfTools.count(out));
            Bitmap b=PdfTools.render(out,0,900);
            int ink=0;
            for(int y=0;y<b.getHeight();y++) for(int x=0;x<b.getWidth();x++) if(b.getPixel(x,y)!=Color.WHITE)ink++;
            assertTrue(name+" ink="+ink,ink>50);
            b.recycle();
        }
    }
    @Test public void pdfEdits() throws Exception {
        File src=asset("paper.pdf"), rotated=temp(".pdf"), merged=temp(".pdf"), part=temp(".pdf"), small=temp(".pdf");
        PdfTools.rotate(src,rotated,1);
        PdfTools.merge(src,rotated,merged);
        assertEquals(4,PdfTools.count(merged));
        PdfTools.extract(merged,part,"4,1-2");
        assertEquals(3,PdfTools.count(part));
        Bitmap b=PdfTools.render(part,0,800);
        assertTrue(b.getWidth()>b.getHeight());
        b.recycle();
        PdfTools.compress(part,small,900,55);
        assertEquals(3,PdfTools.count(small));
        for(int i=0;i<3;i++){
            Bitmap left=PdfTools.render(part,i,400), right=PdfTools.render(small,i,400);
            assertEquals(left.getWidth(),right.getWidth());
            long diff=0;
            for(int y=0;y<left.getHeight();y++)for(int x=0;x<left.getWidth();x++)
                diff+=Math.abs(Color.red(left.getPixel(x,y))-Color.red(right.getPixel(x,y)));
            assertTrue(diff<6L*left.getWidth()*left.getHeight());
            left.recycle(); right.recycle();
        }
        File marked=temp(".pdf");
        PdfTools.note(src,marked,0,"검토 완료",0.5f,0.5f);
        assertFalse(PdfTools.render(src,0,500).sameAs(PdfTools.render(marked,0,500)));
        for(String bad:new String[]{"0","3","2-1","1,","1-999999999"}){
            try { PdfTools.extract(src,temp(".pdf"),bad); fail(bad); }
            catch(IllegalArgumentException expected){}
        }
    }
    @Test public void damaged() throws Exception {
        try { PdfTools.count(temp(".pdf")); fail(); } catch(IOException | IllegalArgumentException expected){}
    }
    @Test public void safeInput() throws Exception {
        android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_SEND);
        intent.putExtra(android.content.Intent.EXTRA_STREAM,new android.os.Bundle());
        assertNull(MainActivity.incoming(intent));
        android.net.Uri uri=android.net.Uri.parse("content://example/item");
        intent.putExtra(android.content.Intent.EXTRA_STREAM,uri);
        assertEquals(uri,MainActivity.incoming(intent));
        ByteArrayOutputStream sink=new ByteArrayOutputStream();
        try { MainActivity.copyLimited(new ByteArrayInputStream(new byte[10]),sink,9); fail(); }
        catch(IOException expected){ assertTrue(sink.size()<=9); }
        MainActivity.copyLimited(new ByteArrayInputStream(new byte[9]),sink,9);
        assertEquals(9,sink.size());
    }
    @Test public void saveGuard(){
        android.net.Uri source=android.net.Uri.parse("content://example/item");
        android.net.Uri target=android.net.Uri.parse("content://example/copy");
        assertFalse(MainActivity.canSave(android.app.Activity.RESULT_OK,source,source));
        assertFalse(MainActivity.canSave(android.app.Activity.RESULT_CANCELED,source,target));
        assertTrue(MainActivity.canSave(android.app.Activity.RESULT_OK,source,target));
        android.net.Uri extra=android.net.Uri.parse("content://example/extra");
        assertFalse(MainActivity.canSave(android.app.Activity.RESULT_OK,source,source,extra));
        assertFalse(MainActivity.canSave(android.app.Activity.RESULT_OK,source,extra,extra));
        assertTrue(MainActivity.canSave(android.app.Activity.RESULT_OK,source,target,extra));
    }
    @Test public void longText(){
        String value=new String(new char[5001]).replace('\0','한')+"끝";
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            android.widget.EditText field=MainActivity.officeField(ctx,value);
            assertEquals(value,field.getText().toString());
        });
    }
}

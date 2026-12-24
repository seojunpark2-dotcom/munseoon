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

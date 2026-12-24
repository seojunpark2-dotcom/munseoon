package kr.munseoon;

import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility;
import com.tom_roush.pdfbox.pdmodel.*;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.graphics.image.*;
import com.tom_roush.pdfbox.util.Matrix;
import java.io.*;
import java.util.*;

final class PdfTools {
    static PdfRenderer open(File f) throws IOException {
        ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
        try { return new PdfRenderer(fd); }
        catch(IOException | RuntimeException e){ fd.close(); throw e; }
    }
    static int count(File source) throws IOException {
        try(PdfRenderer pdf=open(source)){
            if(pdf.getPageCount()<1)throw new IOException();
            return pdf.getPageCount();
        }
    }
    static Bitmap render(File source,int page,int edge) throws IOException {
        try(PdfRenderer pdf=open(source); PdfRenderer.Page p=pdf.openPage(page)){
            return render(p,edge);
        }
    }
    private static Bitmap render(PdfRenderer.Page page,int edge){
        int w=page.getWidth(), h=page.getHeight();
        if(w<=0 || h<=0)throw new IllegalArgumentException("페이지 크기를 확인해 주세요.");
        float scale=Math.min(edge/(float)Math.max(w,h),(float)Math.sqrt(6_000_000d/w/h));
        Bitmap b=Bitmap.createBitmap(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)),Bitmap.Config.ARGB_8888);
        b.eraseColor(Color.WHITE);
        page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        return b;
    }
    private static MemoryUsageSetting memory(File out){
        return MemoryUsageSetting.setupMixed(12L<<20).setTempDir(out.getParentFile());
    }
    private static PDDocument edit(File f) throws IOException {
        PDDocument doc=PDDocument.load(f,memory(f));
        if(doc.isEncrypted()){
            doc.close();
            throw new IOException("잠긴 문서는 편집할 수 없습니다.");
        }
        return doc;
    }
    static void rotate(File src,File dest,int index) throws IOException {
        try(PDDocument doc=edit(src)){
            PDPage p=doc.getPage(index);
            p.setRotation((p.getRotation()+90)%360);
            doc.save(dest);
        }
    }
    static void merge(File src,File extra,File dest) throws IOException {
        try(PDDocument a=edit(src); PDDocument b=edit(extra)){
            new PDFMergerUtility().appendDocument(a,b);
            a.save(dest);
        }
    }
    static void extract(File src,File dest,String range) throws IOException {
        try(PDDocument doc=edit(src); PDDocument out=new PDDocument(memory(dest))){
            Set<Integer> pages=new LinkedHashSet<>();
            for(String token:range.split(",",-1)){
                String[] part=token.trim().split("-",-1);
                if(part.length>2)throw new IllegalArgumentException();
                int a=Integer.parseInt(part[0].trim()), b=part.length==2?Integer.parseInt(part[1].trim()):a;
                if(a<1 || b<a || b>doc.getNumberOfPages())throw new IllegalArgumentException();
                for(int n=a;n<=b;n++) if(!pages.add(n))throw new IllegalArgumentException();
            }
            for(int n:pages){
                PDPage p=doc.getPage(n-1);
                PDPage copy=out.importPage(p);
                copy.setResources(p.getResources());
            }
            out.save(dest);
        }
    }
    static void note(File src,File dest,int index,String text,float x,float y) throws IOException {
        try(PDDocument doc=edit(src)){
            PDPage page=doc.getPage(index);
            PDRectangle crop=page.getCropBox();
            float w=crop.getWidth(), h=crop.getHeight();
            int rot=page.getRotation();
            float vw=rot%180==0?w:h, vh=rot%180==0?h:w;
            Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
            pen.setTextSize(54);
            pen.setFakeBoldText(true);
            if(text.trim().isEmpty() || text.length()>60)throw new IllegalArgumentException();
            Bitmap b=Bitmap.createBitmap((int)Math.ceil(pen.measureText(text))+48,96,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(b);
            canvas.drawColor(0xFFFFE88D);
            pen.setColor(0xFF173632);
            canvas.drawText(text,24,67,pen);
            float scale=Math.min(vw*.94f/b.getWidth(),Math.min(vw*.058f,vh*.09f)/96);
            float bw=b.getWidth()*scale, bh=b.getHeight()*scale;
            float dx=Math.max(0,Math.min(vw-bw,vw*x-bw/2)),dy=Math.max(0,Math.min(vh-bh,vh*(1-y)-bh/2));
            try(PDPageContentStream stream=new PDPageContentStream(doc,page,PDPageContentStream.AppendMode.APPEND,true,true)){
                stream.transform(Matrix.getTranslateInstance(crop.getLowerLeftX(),crop.getLowerLeftY()));
                if(rot==90)stream.transform(new Matrix(0,1,-1,0,w,0));
                if(rot==180)stream.transform(new Matrix(-1,0,0,-1,w,h));
                if(rot==270)stream.transform(new Matrix(0,-1,1,0,0,h));
                stream.drawImage(LosslessFactory.createFromImage(doc,b),dx,dy,bw,bh);
            } finally { b.recycle(); }
            doc.save(dest);
        }
    }
    static void compress(File src,File dest,int edge,int quality) throws IOException {
        try(PdfRenderer pdf=open(src); PDDocument doc=new PDDocument(memory(dest))){
            for(int i=0;i<pdf.getPageCount();i++){
                try(PdfRenderer.Page p=pdf.openPage(i)){
                    Bitmap bitmap=render(p,edge);
                    PDPage page=new PDPage(new PDRectangle(p.getWidth(),p.getHeight()));
                    doc.addPage(page);
                    try(PDPageContentStream stream=new PDPageContentStream(doc,page)){
                        ByteArrayOutputStream jpg=new ByteArrayOutputStream();
                        if(!bitmap.compress(Bitmap.CompressFormat.JPEG,quality,jpg))throw new IOException();
                        stream.drawImage(JPEGFactory.createFromByteArray(doc,jpg.toByteArray()),0,0,p.getWidth(),p.getHeight());
                    } finally { bitmap.recycle(); }
                }
            }
            doc.save(dest);
        }
    }
}

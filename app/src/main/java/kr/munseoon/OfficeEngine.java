package kr.munseoon;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Point;
import java.nio.ByteBuffer;
import org.libreoffice.kit.*;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

final class OfficeEngine {
    private static Office office;

    private static void unpack(AssetManager assets,String source,File target) throws IOException {
        String[] children=assets.list(source);
        if(children==null)throw new IOException();
        if(children.length==0){
            try(InputStream stream=assets.open(source)){
                Files.copy(stream,target.toPath(),StandardCopyOption.REPLACE_EXISTING);
            }
        }else{
            if(!target.isDirectory() && !target.mkdirs())throw new IOException();
            for(String name:children)unpack(assets,source+"/"+name,new File(target,name));
        }
    }

    private static synchronized Document load(Context ctx,File source) throws IOException {
        if(office==null){
            unpack(ctx.getAssets(),"unpack",ctx.getDataDir());
            LibreOfficeKit.putenv("SAL_LOK_OPTIONS=compact_fonts");
            LibreOfficeKit.init(ctx.getApplicationContext());
            office=new Office(LibreOfficeKit.getLibreOfficeKitHandle());
        }
        Document document=office.documentLoad(source.getAbsolutePath());
        if(document==null)throw new IOException("열 수 없는 오피스 문서입니다.");
        return document;
    }

    static void convert(Context ctx,File source,File output) throws IOException {
        Document document=load(ctx,source);
        try {
            document.saveAs("file://"+output.getAbsolutePath(),"pdf","");
        } finally { document.destroy(); }
        PdfTools.count(output);
    }

    static Book openBook(Context ctx,File file) throws IOException {
        Document document=load(ctx,file);
        try {
            return new Book(document);
        } catch(IOException | RuntimeException | Error e){
            document.destroy();
            throw e;
        }
    }

    // All native calls, including close, run on the same document worker.
    static final class Book implements AutoCloseable {
        static final int TILE=384, TWIPS=2880; // 192 pixels per inch
        final String[] names;
        private final Document doc;
        private final ByteBuffer pixels=ByteBuffer.allocateDirect(TILE*TILE*4);

        private Book(Document doc) throws IOException {
            this.doc=doc;
            if(doc.getDocumentType()!=Document.DOCTYPE_SPREADSHEET)throw new IOException();
            doc.initializeForRendering();
            names=new String[doc.getParts()];
            if(names.length==0)throw new IOException();
            for(int i=0;i<names.length;i++){
                String name=doc.getPartName(i);
                names[i]=name==null || name.isEmpty()?"시트 "+(i+1):name;
            }
        }

        Point select(int index){
            doc.setPart(index);
            doc.setClientZoom(TILE,TILE,TWIPS,TWIPS);
            return new Point(extent(doc.getDocumentWidth()),extent(doc.getDocumentHeight()));
        }

        private int extent(long twips){
            return (int)Math.ceil(Math.min(Integer.MAX_VALUE-TWIPS,twips)*(double)TILE/TWIPS);
        }

        Bitmap tile(int x,int y){
            pixels.clear();
            doc.paintTile(pixels,TILE,TILE,x*TWIPS,y*TWIPS,TWIPS,TWIPS);
            Bitmap b=Bitmap.createBitmap(TILE,TILE,Bitmap.Config.ARGB_8888);
            pixels.rewind();
            b.copyPixelsFromBuffer(pixels);
            return b;
        }

        Bitmap tile(int sheet,int x,int y){
            if(doc.getPart()!=sheet)select(sheet);
            return tile(x,y);
        }

        void print(File output) throws IOException {
            doc.saveAs("file://"+output.getAbsolutePath(),"pdf","");
            PdfTools.count(output);
        }

        @Override public void close(){ doc.destroy(); }
    }
}

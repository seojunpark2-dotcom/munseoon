package kr.munseoon;

import android.content.Context;
import android.content.res.AssetManager;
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

    static synchronized void convert(Context ctx,File source,File output) throws IOException {
        if(office==null){
            unpack(ctx.getAssets(),"unpack",ctx.getDataDir());
            LibreOfficeKit.putenv("SAL_LOK_OPTIONS=compact_fonts");
            LibreOfficeKit.init(ctx.getApplicationContext());
            office=new Office(LibreOfficeKit.getLibreOfficeKitHandle());
        }
        Document document=office.documentLoad(source.getAbsolutePath());
        if(document==null)throw new IOException("열 수 없는 오피스 문서입니다.");
        try {
            document.saveAs("file://"+output.getAbsolutePath(),"pdf","");
        } finally { document.destroy(); }
        PdfTools.count(output);
    }
}

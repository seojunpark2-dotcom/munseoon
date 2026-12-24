package kr.munseoon;

import org.w3c.dom.*;
import org.xml.sax.InputSource;
import javax.xml.parsers.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;

final class Ooxml {
    static final class Entry {
        final String path, label, value;
        final int index;
        Entry(String p,int i,String l,String v){ path=p; index=i; label=l; value=v; }
        @Override public String toString(){ return label+"   "+value; }
    }

    private static Document parse(ZipFile zip,ZipEntry e) throws Exception {
        if(e.getSize()<0 || e.getSize()>6_000_000) throw new IOException("편집 가능한 크기를 초과했습니다.");
        byte[] bytes=new byte[(int)e.getSize()];
        try(DataInputStream in=new DataInputStream(zip.getInputStream(e))){ in.readFully(bytes); }
        String xml=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        if(xml.contains("<!DOCTYPE") || xml.indexOf(0)>=0) throw new IOException();
        DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        DocumentBuilder b=f.newDocumentBuilder();
        b.setEntityResolver((id,url)->{throw new IOException();});
        return b.parse(new InputSource(new StringReader(xml.startsWith("\ufeff")?xml.substring(1):xml)));
    }

    private static String first(Element el,String type){
        Node n=el.getElementsByTagNameNS("*",type).item(0);
        return n==null?"":n.getTextContent();
    }

    static List<Entry> entries(File file) throws Exception {
        List<Entry> result=new ArrayList<>();
        try(ZipFile zip=new ZipFile(file)){
            List<String> strings=new ArrayList<>();
            ZipEntry shared=zip.getEntry("xl/sharedStrings.xml");
            if(shared!=null){
                NodeList items=parse(zip,shared).getElementsByTagNameNS("*","si");
                for(int i=0;i<items.getLength();i++) strings.add(items.item(i).getTextContent());
            }
            Enumeration<? extends ZipEntry> all=zip.entries();
            while(all.hasMoreElements()){
                ZipEntry z=all.nextElement();
                String path=z.getName();
                boolean sheet=path.matches("xl/worksheets/sheet[0-9]+\\.xml");
                if(!sheet && !path.matches("ppt/slides/slide[0-9]+\\.xml"))continue;
                Document doc=parse(zip,z);
                if(sheet && doc.getElementsByTagNameNS("*","sheetProtection").getLength()>0)continue;
                String number=path.replaceAll("[^0-9]","");
                NodeList nodes=doc.getElementsByTagNameNS("*",sheet?"c":"t");
                for(int i=0;i<nodes.getLength();i++){
                    Element el=(Element)nodes.item(i);
                    String label="슬라이드 "+number, value=el.getTextContent();
                    if(sheet){
                        if(el.getElementsByTagNameNS("*","f").getLength()>0)continue;
                        label="시트 "+number+" · "+el.getAttribute("r");
                        String t=el.getAttribute("t");
                        value=first(el,"v");
                        if("s".equals(t))value=strings.get(Integer.parseInt(value));
                        else if("inlineStr".equals(t))value=first(el,"is");
                        else if(!t.isEmpty() && !t.equals("n") && !t.equals("str"))continue;
                    }
                    if(value.trim().isEmpty())continue;
                    if(result.size()>=25000)throw new IOException("셀 수가 많아 편집할 수 없습니다.");
                    result.add(new Entry(path,i,label,value));
                }
            }
        }
        return result;
    }

    static void change(File file,File out,Entry entry,String value) throws Exception {
        if(value.length()>32767 || value.matches("(?s).*[\u0000-\u0008\u000b\u000c\u000e-\u001f].*"))
            throw new IllegalArgumentException("입력한 내용을 확인해 주세요.");
        try(ZipFile zip=new ZipFile(file);
            ZipOutputStream dest=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)))){
            long left=256L*1024*1024;
            byte[] buf=new byte[32768];
            Enumeration<? extends ZipEntry> all=zip.entries();
            boolean changed=false;
            while(all.hasMoreElements()){
                ZipEntry z=all.nextElement();
                String path=z.getName();
                dest.putNextEntry(new ZipEntry(path));
                if(!entry.path.equals(path)){
                    try(InputStream in=zip.getInputStream(z)){
                        for(int n;(n=in.read(buf))!=-1;){
                            if((left-=n)<0)throw new IOException();
                            dest.write(buf,0,n);
                        }
                    }
                }else{
                    Document doc=parse(zip,z);
                    boolean cell=path.startsWith("xl/");
                    Element el=(Element)doc.getElementsByTagNameNS("*",cell?"c":"t").item(entry.index);
                    if(cell){
                        boolean numeric=numeric(el.getAttribute("t"),value);
                        String ns=el.getNamespaceURI();
                        el.setTextContent("");
                        el.setAttribute("t",numeric?"n":"inlineStr");
                        Element child=doc.createElementNS(ns,numeric?"v":"is");
                        el.appendChild(child);
                        if(!numeric){
                            Element t=doc.createElementNS(ns,"t");
                            t.setAttributeNS("http://www.w3.org/XML/1998/namespace","xml:space","preserve");
                            child.appendChild(t);
                            child=t;
                        }
                        child.setTextContent(value);
                    } else el.setTextContent(value);
                    Transformer writer=TransformerFactory.newInstance().newTransformer();
                    writer.transform(new DOMSource(doc),new StreamResult(dest));
                    changed=true;
                }
                dest.closeEntry();
            }
            if(!changed)throw new IOException();
        }
    }
    private static boolean numeric(String type,String value){
            return (type.isEmpty() || type.equals("n")) && value.matches("-?(0|[1-9][0-9]{0,14})(\\.[0-9]{1,15})?");
    }
}

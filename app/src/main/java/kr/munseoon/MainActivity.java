package kr.munseoon;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.text.*;
import android.text.format.Formatter;
import android.view.*;
import android.widget.*;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public final class MainActivity extends Activity {
    static final int OPEN=1, JOIN=2, SAVE=3;
    static final int DARK=0xff153632, GREEN=0xff006b5d, GREY=0xff55716e, PALE=0xffe2f3eb, WHITE=Color.WHITE;
    static final String[] TYPES={"application/pdf","application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet","application/vnd.ms-powerpoint",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation"};
    static final String[] EXT={"pdf","xls","xlsx","ppt","pptx"};
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private FrameLayout root;
    private LinearLayout body;
    private View overlay;
    private TextView status,position;
    private PageView preview;
    private SheetView sheetView;
    private OfficeEngine.Book book;
    private int sheet;
    private RecentDocuments recent;
    private File dir,source,pdf,pending;
    private Uri original,joined;
    private String base,ext;
    private int page,total;
    private boolean busy;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        PDFBoxResourceLoader.init(this);
        recent=new RecentDocuments(this,getSharedPreferences("recent",MODE_PRIVATE));
        dir=new File(getCacheDir(),"doc-"+UUID.randomUUID());
        worker.execute(()->{
            File[] old=getCacheDir().listFiles(f->f.getName().startsWith("doc-") && f.lastModified()<System.currentTimeMillis()-86400000);
            if(old!=null)for(File folder:old)clean(folder);
        });
        root=new FrameLayout(this);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        body=column();
        root.addView(body);
        LinearLayout progress=column();
        progress.setGravity(Gravity.CENTER);
        progress.setBackgroundColor(0xeff5f7f6);
        progress.addView(new ProgressBar(this));
        status=text("",16,DARK,true);
        pad(status,16);
        progress.addView(status);
        overlay=progress;
        overlay.setClickable(true);
        overlay.setVisibility(View.GONE);
        root.addView(progress);
        setContentView(root);
        home();
        if(state!=null && state.containsKey("pending")){
            original=state.getParcelable("original");
            joined=state.getParcelable("joined");
            dir=new File(getCacheDir(),state.getString("folder"));
            pending=new File(dir,state.getString("pending"));
            return;
        }
        Intent in=getIntent();
        Uri uri=incoming(in);
        if(uri!=null)load(uri,in.getType());
        else if(Intent.ACTION_SEND.equals(in.getAction()))toast("공유할 문서를 확인해 주세요.");
    }

    static Uri incoming(Intent intent){
        if(!Intent.ACTION_SEND.equals(intent.getAction()))return intent.getData();
        try{
            Object item=intent.getParcelableExtra(Intent.EXTRA_STREAM);
            return item instanceof Uri ? (Uri)item : null;
        }catch(RuntimeException e){
            android.util.Log.w("Munseoon","Attachment: "+e.getClass().getSimpleName());
            return null;
        }
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        if(pending!=null){
            out.putString("folder",dir.getName());
            out.putString("pending",pending.getName());
            out.putParcelable("original",original);
            out.putParcelable("joined",joined);
        }
    }
    private void discardOutputs(){
        File current=dir, keepSource=source, keepPdf=pdf;
        worker.execute(()->{
            File[] files=current.listFiles();
            if(files!=null)for(File f:files)if(!f.equals(keepSource) && !f.equals(keepPdf))f.delete();
        });
    }
    private static void clean(File dir){
        File[] files=dir.listFiles();
        if(files!=null)for(File f:files)f.delete();
        dir.delete();
    }
    @Override protected void onDestroy(){
        closeDocument();
        if(pending==null || isFinishing())worker.execute(()->clean(dir));
        super.onDestroy();
    }
    @Override public void onBackPressed(){
        if(busy){ toast("작업을 마칠 때까지 기다려 주세요."); return; }
        if(preview!=null && preview.placing){ preview.placing=false; toast("메모를 취소했습니다."); }
        else if(preview!=null && book!=null)openSheet(sheet);
        else if(source!=null)home();
        else super.onBackPressed();
    }
    int dp(int v){ return Math.round(v*getResources().getDisplayMetrics().density); }
    void pad(View v,int n){ int p=dp(n); v.setPadding(p,p,p,p); }
    LinearLayout column(){ LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    LinearLayout row(){ LinearLayout l=new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    void round(View v,int color,int r){
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(color); shape.setCornerRadius(dp(r)); v.setBackground(shape);
    }
    void gap(LinearLayout group,int h){ group.addView(new Space(this),1,dp(h)); }
    void flex(LinearLayout group,View v){ group.addView(v,new LinearLayout.LayoutParams(0,-2,1)); }
    Button button(String s,boolean filled,Runnable action){
        Button b=new Button(this); b.setText(s); b.setAllCaps(false); b.setTextSize(15);
        b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(dp(48)); b.setMinimumHeight(dp(48));
        b.setTextColor(filled?WHITE:GREEN); b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setPadding(dp(8),dp(6),dp(8),dp(6)); round(b,filled?GREEN:PALE,14);
        b.setOnClickListener(v->{ if(!busy)action.run(); });
        return b;
    }
    void toast(String s){ Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
    private void closeViews(){
        if(preview!=null)preview.close();
        if(sheetView!=null)sheetView.close();
        preview=null; sheetView=null;
    }
    private void closeDocument(){
        closeViews();
        if(book!=null)worker.execute(book::close);
        book=null;
    }
    void home(){
        closeDocument();
        source=pdf=pending=null; original=joined=null;
        File previous=dir;
        worker.execute(()->clean(previous));
        body.removeAllViews();
        ScrollView scroll=new ScrollView(this);
        LinearLayout col=column(); pad(col,22);
        scroll.addView(col); body.addView(scroll);
        LinearLayout title=row();
        ImageView mark=new ImageView(this); mark.setImageResource(R.drawable.logo);
        title.addView(mark,dp(38),dp(38));
        flex(title,text("  문서온",23,DARK,true));
        TextView tag=text("  오프라인  ",12,GREEN,true); round(tag,PALE,14);
        tag.setGravity(Gravity.CENTER); title.addView(tag,-2,dp(30)); col.addView(title);
        gap(col,30);
        LinearLayout card=column(); round(card,0xff103f3a,24); pad(card,21);
        card.addView(text("내 문서 열기",25,WHITE,true)); gap(card,7);
        card.addView(text("PDF  ·  Excel  ·  PowerPoint",15,0xffb7ded2,false));
        gap(card,24);
        Button open=button("파일 선택하기   ↗",false,()->pick(OPEN));
        round(open,0xff9af1cb,14); open.setTextColor(DARK);
        card.addView(open,-1,dp(54)); col.addView(card);
        showRecent(col);
        gap(col,26); col.addView(text("바로 시작",18,DARK,true)); gap(col,12);
        shortcut(col,"PDF","PDF 편집","메모  ·  회전  ·  병합  ·  분리  ·  압축",0xffb44537,0xffffebe8,0);
        shortcut(col,"XLS","엑셀","셀 수정  ·  PDF 저장",0xff00745c,PALE,1);
        shortcut(col,"PPT","파워포인트","문구 수정  ·  PDF 저장",0xffaa4d12,0xffffefdd,3);
        gap(col,6);
        TextView tip=text("원본은 그대로 두고 사본으로 저장합니다.\nXLS와 PPT는 열람과 PDF 저장을 지원합니다.",13,GREY,false);
        tip.setLineSpacing(dp(3),1); col.addView(tip);
        gap(col,18);
        TextView about=text("문서온  1.1.0     ·     오픈소스 안내",13,GREEN,true);
        about.setGravity(Gravity.CENTER);
        about.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("문서온 1.1.0")
            .setMessage("LibreOfficeKit 26.2.7.3 (MPL 2.0)\nPDFBox Android 2.0.27.0 (Apache 2.0)\n\n소스와 라이선스 안내\ngithub.com/seojunpark2-dotcom/munseoon\n\n문서온은 독립적으로 만든 앱입니다.")
            .setPositiveButton("확인",null).show());
        col.addView(about,-1,dp(48));
    }
    private void showRecent(LinearLayout col){
        List<RecentDocuments.Item> items=recent.list();
        LinearLayout heading=row();
        flex(heading,text("최근 문서",18,DARK,true));
        gap(col,20); col.addView(heading); gap(col,8);
        if(items.isEmpty()){
            col.addView(text("열어 본 문서가 여기에 표시됩니다.",14,GREY,false));
            return;
        }
        LinearLayout files=column();
        col.addView(files);
        for(RecentDocuments.Item item:items){
            LinearLayout entry=row(); round(entry,WHITE,14);
            entry.setPadding(dp(12),dp(5),0,dp(5));
            TextView badge=text(item.ext.toUpperCase(Locale.ROOT),12,GREEN,true);
            badge.setGravity(Gravity.CENTER); round(badge,PALE,10);
            entry.addView(badge,dp(48),dp(36));
            TextView label=text(item.name,15,DARK,true);
            label.setPadding(dp(10),0,0,0);
            label.setSingleLine(); label.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            flex(entry,label);
            Button remove=button("×",false,()->{
                recent.remove(item.uri);
                home();
            });
            remove.setContentDescription(item.name+" 최근 목록에서 지우기");
            round(remove,WHITE,12);
            entry.addView(remove,dp(48),dp(48));
            entry.setOnClickListener(v->load(item.uri,TYPES[Arrays.asList(EXT).indexOf(item.ext)],true));
            files.addView(entry);
            if(files.getChildCount()>3)entry.setVisibility(View.GONE);
        }
        if(items.size()>3){
            TextView toggle=text("모두 보기 ("+items.size()+")",14,GREEN,true);
            toggle.setGravity(Gravity.CENTER);
            toggle.setOnClickListener(v->{
                boolean expand=files.getChildAt(3).getVisibility()==View.GONE;
                for(int i=3;i<files.getChildCount();i++)files.getChildAt(i).setVisibility(expand?View.VISIBLE:View.GONE);
                toggle.setText(expand?"접기":"모두 보기 ("+items.size()+")");
            });
            heading.addView(toggle,dp(110),dp(48));
        }
    }
    void shortcut(LinearLayout col,String badge,String name,String small,int fg,int bg,int kind){
        LinearLayout line=row(); round(line,WHITE,18); pad(line,14);
        TextView label=text(badge,13,fg,true); label.setGravity(Gravity.CENTER); round(label,bg,12);
        line.addView(label,dp(46),dp(48));
        LinearLayout words=column(); words.setPadding(dp(12),0,0,0);
        words.addView(text(name,16,DARK,true)); gap(words,3); words.addView(text(small,12,GREY,false));
        flex(line,words); line.addView(text(" ›",24,GREY,false));
        line.setOnClickListener(v->choose(OPEN,kind==0?new String[]{TYPES[0]}:new String[]{TYPES[kind],TYPES[kind+1]}));
        col.addView(line); gap(col,10);
    }

    void pick(int request){ choose(request,request==JOIN?new String[]{TYPES[0]}:TYPES); }
    void choose(int request,String[] filter){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(filter.length==1?filter[0]:"*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,filter);
        launch(intent,request);
    }
    void launch(Intent intent,int request){
        try{ startActivityForResult(intent,request); }
        catch(ActivityNotFoundException e){
            if(request==SAVE){ pending=null; discardOutputs(); }
            toast("시스템 파일 선택기를 사용할 수 없습니다.");
        }
    }
    private File temp(String type) throws IOException {
        if(!dir.isDirectory() && !dir.mkdirs())throw new IOException();
        return File.createTempFile("local","."+type,dir);
    }
    private String filename(Uri uri){
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null && c.moveToFirst() && c.getString(0)!=null)return c.getString(0);
        }catch(RuntimeException e){
            android.util.Log.w("Munseoon","Display name: "+e.getClass().getSimpleName());
        }
        return "문서";
    }
    static void copyLimited(InputStream in,OutputStream out,long remaining) throws IOException {
        byte[] b=new byte[65536];
        for(int n;(n=in.read(b))!=-1;){
            if(n>remaining)throw new EOFException("파일이 200MB를 초과했거나 남은 공간이 부족합니다.");
            out.write(b,0,n);
            remaining-=n;
        }
    }
    private File read(Uri uri,String type) throws IOException {
        if(!"content".equals(uri.getScheme()))throw new IOException();
        File file=temp(type);
        try(InputStream in=getContentResolver().openInputStream(uri); OutputStream out=new FileOutputStream(file)){
            if(in==null)throw new IOException();
            copyLimited(in,out,Math.min(200L<<20,dir.getUsableSpace()-(64L<<20)));
        }
        if(file.length()==0)throw new IOException();
        return file;
    }
    void load(Uri uri,String hint){
        load(uri,hint,false);
    }
    void load(Uri uri,String hint,boolean fromHistory){
        if(!"content".equals(uri.getScheme())){ toast("파일 선택기로 문서를 열어 주세요."); return; }
        work("문서를 여는 중입니다",()->{
            String name=filename(uri);
            int dot=name.lastIndexOf('.');
            int index=dot>0?Arrays.asList(EXT).indexOf(name.substring(dot+1).toLowerCase(Locale.ROOT)):-1;
            if(index<0)index=Arrays.asList(TYPES).indexOf(hint);
            if(index<0)index=Arrays.asList(TYPES).indexOf(getContentResolver().getType(uri));
            if(index<0)throw new IOException();
            String kind=EXT[index];
            File input;
            try{ input=read(uri,kind); }
            catch(SecurityException | FileNotFoundException e){
                if(!fromHistory)throw e;
                return ()->{
                    discardOutputs();
                    new AlertDialog.Builder(this).setTitle("파일을 다시 선택해 주세요")
                        .setMessage("파일이 이동했거나 읽기 권한이 만료됐습니다.")
                        .setPositiveButton("파일 선택",(d,i)->pick(OPEN))
                        .setNegativeButton("닫기",null).show();
                };
            }
            if(index==1 || index==2){
                OfficeEngine.Book opened=OfficeEngine.openBook(this,input);
                try{
                    Point size=opened.select(0);
                    Bitmap first=opened.tile(0,0);
                    return new OpenResult(opened,()->{
                        book=opened;
                        remember(uri,input,name,kind);
                        showSheet(0,size,first);
                    });
                }catch(RuntimeException | Error e){
                    opened.close();
                    throw e;
                }
            }
            File view=input;
            if(index!=0){
                view=temp("pdf");
                OfficeEngine.convert(this,input,view);
            }
            PageView.Layout layout=new PageView.Layout(view);
            Bitmap b=PdfTools.render(view,0,1800);
            return ()->{
                remember(uri,input,name,kind);
                viewer(layout,b);
            };
        });
    }
    private void remember(Uri uri,File input,String name,String kind){
        original=uri; source=input; ext=kind;
        int dot=name.lastIndexOf('.');
        base=(dot>0?name.substring(0,dot):name).replace('/','_').replace('\\','_');
        try{ getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch(SecurityException e){
            android.util.Log.i("Munseoon","Temporary read grant: "+e.getClass().getSimpleName());
        }
        recent.add(uri,name,kind);
    }
    private static final class OpenResult implements Runnable {
        final OfficeEngine.Book opened;
        final Runnable display;
        OpenResult(OfficeEngine.Book opened,Runnable display){ this.opened=opened; this.display=display; }
        public void run(){ display.run(); }
    }
    void saveAs(File file,String suffix,String type){
        pending=file;
        String mime=type.equals("png")?"image/png":TYPES[Arrays.asList(EXT).indexOf(type)];
        launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime)
            .putExtra(Intent.EXTRA_TITLE,base+"_"+suffix+"."+type),SAVE);
    }
    static boolean canSave(int code,Uri original,Uri destination,Uri... otherInputs){
        return code==RESULT_OK && destination!=null && original!=null &&
            !destination.equals(original) && !Arrays.asList(otherInputs).contains(destination)
            && "content".equals(destination.getScheme());
    }
    @Override protected void onActivityResult(int request,int code,Intent intent){
        super.onActivityResult(request,code,intent);
        if(code!=RESULT_OK || intent==null || intent.getData()==null){
            if(request==SAVE){ pending=null; joined=null; discardOutputs(); }
            return;
        }
        Uri uri=intent.getData();
        if(request==OPEN)load(uri,intent.getType());
        else if(request==JOIN && pdf!=null){
            joined=uri;
            export("병합",out->PdfTools.merge(pdf,read(uri,"pdf"),out));
        }
        else if(request==SAVE){
            File result=pending;
            pending=null;
            boolean allowed=canSave(code,original,uri,joined);
            joined=null;
            if(result==null || !result.isFile() || !allowed){
                discardOutputs();
                toast("원본과 다른 위치에 다시 저장해 주세요."); return;
            }
            work("사본을 저장하는 중입니다",()->{
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null || Files.copy(result.toPath(),out)!=result.length())throw new IOException();
                }
                return ()->{ toast("사본을 저장했습니다  ·  "+size(result)); discardOutputs(); };
            });
        }
    }
    String size(File f){ return Formatter.formatFileSize(this,f.length()); }
    interface Job { Runnable run() throws Exception; }
    void work(String title,Job job){
        if(busy)return;
        busy=true; status.setText(title); overlay.setVisibility(View.VISIBLE);
        worker.execute(()->{
            try{
                Runnable done=job.run();
                runOnUiThread(()->finishJob(done));
            }catch(Exception | OutOfMemoryError | LinkageError e){
                String msg=e instanceof EOFException?"파일이 너무 크거나 읽을 수 없습니다. 200MB 이하 문서와 여유 공간을 확인하세요.":
                    e instanceof OutOfMemoryError?"문서가 커서 메모리가 부족합니다.":
                    e instanceof IllegalArgumentException?"페이지 범위나 입력값을 확인해 주세요.":
                    "작업을 마치지 못했습니다. 파일 형식, 암호 잠금, 저장 공간과 접근 권한을 확인해 주세요.";
                runOnUiThread(()->finishJob(()->{ joined=null; discardOutputs(); toast(msg); }));
            }
        });
    }
    void finishJob(Runnable result){
        if(isDestroyed() || isFinishing()){
            if(result instanceof OpenResult open)worker.execute(open.opened::close);
            return;
        }
        busy=false; overlay.setVisibility(View.GONE); result.run();
    }

    private void toolbar(){
        closeViews();
        body.removeAllViews();
        LinearLayout bar=row(); pad(bar,8);
        bar.addView(button("  ‹  홈  ",false,this::home));
        TextView title=text("  "+base+"."+ext,16,DARK,true);
        title.setSingleLine(); title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        flex(bar,title);
        bar.addView(button("도구  ☰",true,this::tools));
        body.addView(bar);
    }
    void viewer(PageView.Layout layout,Bitmap first){
        toolbar();
        pdf=layout.file; total=layout.count(); page=0;
        preview=new PageView(this,worker,layout,first,new PageView.Listener(){
            public void current(int index){
                page=index;
                position.setText((page+1)+"  /  "+total);
            }
            public void place(int index,float x,float y){
                input("메모 추가","한 줄로 60자까지 입력하세요","",s->{
                    if(s.trim().isEmpty() || s.length()>60){ toast("메모는 1~60자로 입력해 주세요."); return; }
                    export("메모",out->PdfTools.note(pdf,out,index,s,x,y));
                });
            }
        });
        body.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=row(); pad(nav,10);
        if(book!=null)nav.addView(button("시트로 돌아가기",false,()->openSheet(sheet)));
        position=text("1  /  "+total,16,DARK,true);
        position.setGravity(Gravity.CENTER); position.setMinHeight(dp(48));
        position.setOnClickListener(v->input("페이지 이동","1 ~ "+total,"",s->{
            try{
                int n=Integer.parseInt(s);
                if(n>0 && n<=total)preview.jump(n-1); else toast("페이지 번호를 확인해 주세요.");
            }catch(NumberFormatException e){ toast("숫자를 입력해 주세요."); }
        }));
        flex(nav,position);
        body.addView(nav);
    }
    private void openSheet(int index){
        OfficeEngine.Book active=book;
        work("시트를 여는 중입니다",()->{
            Point size=active.select(index);
            Bitmap first=active.tile(0,0);
            return ()->showSheet(index,size,first);
        });
    }
    private void showSheet(int index,Point size,Bitmap first){
        toolbar();
        sheet=index;
        sheetView=new SheetView(this,worker,book,index,size,first);
        body.addView(sheetView,new LinearLayout.LayoutParams(-1,0,1));
        HorizontalScrollView tabs=new HorizontalScrollView(this);
        LinearLayout labels=row(); pad(labels,8);
        tabs.addView(labels);
        for(int i=0;i<book.names.length;i++){
            int target=i;
            Button tab=button(book.names[i],index==i,()->{ if(sheet!=target)openSheet(target); });
            tab.setSelected(index==i);
            tab.setPadding(dp(18),0,dp(18),0);
            labels.addView(tab); labels.addView(new Space(this),dp(6),1);
            if(index==i)tabs.post(()->tabs.scrollTo(tab.getLeft()-dp(8),0));
        }
        body.addView(tabs);
    }
    private void printBook(boolean save){
        OfficeEngine.Book active=book;
        work("인쇄용 PDF를 만드는 중입니다",()->{
            File output=pdf==null?temp("pdf"):pdf;
            if(pdf==null)active.print(output);
            if(save)return ()->{ pdf=output; saveAs(output,"변환","pdf"); };
            PageView.Layout layout=new PageView.Layout(output);
            Bitmap first=PdfTools.render(output,0,1800);
            return ()->viewer(layout,first);
        });
    }
    void tools(){
        Map<String,Runnable> menu=new LinkedHashMap<>();
        if(ext.equals("xlsx") || ext.equals("pptx"))
            menu.put(ext.equals("xlsx")?"셀 수정  ·  XLSX":"문구 수정  ·  PPTX",this::editOffice);
        if(sheetView!=null){
            menu.put("PDF로 변환해 저장",()->printBook(true));
            menu.put("인쇄 미리보기 및 PDF 도구",()->printBook(false));
            showTools(menu);
            return;
        }
        preview.stop();
        preview.placing=false;
        if(!ext.equals("pdf"))menu.put("PDF로 변환해 저장",()->saveAs(pdf,"변환","pdf"));
        menu.put("메모 추가  ·  PDF",()->{ preview.placing=true; toast("메모를 넣을 위치를 눌러 주세요."); });
        menu.put("현재 페이지 90° 회전  ·  PDF",()->export("회전",out->PdfTools.rotate(pdf,out,page)));
        menu.put("PDF 병합  ·  뒤에 파일 추가",()->pick(JOIN));
        menu.put("페이지 분리 및 순서 변경  ·  PDF",()->input("페이지 추출","예) 3, 1-2  ·  중복 없이 입력하세요",""+(page+1),
            s->export("추출",out->PdfTools.extract(pdf,out,s))));
        menu.put("PDF 용량 압축",this::compression);
        menu.put("현재 페이지를 PNG로 저장",()->work("그림을 만드는 중입니다",()->{
            File result=temp("png");
            Bitmap b=PdfTools.render(pdf,page,3200);
            try(OutputStream stream=new FileOutputStream(result)){
                if(!b.compress(Bitmap.CompressFormat.PNG,100,stream))throw new IOException();
            }finally{ b.recycle(); }
            return ()->saveAs(result,"페이지"+(page+1),"png");
        }));
        showTools(menu);
    }
    private void showTools(Map<String,Runnable> menu){
        String[] labels=menu.keySet().toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("문서 도구").setItems(labels,(d,i)->menu.get(labels[i]).run())
            .setNegativeButton("닫기",null).show();
    }
    interface Export { void generate(File out) throws Exception; }
    void export(String label,Export job){
        work("PDF 사본을 만드는 중입니다",()->{
            File out=temp("pdf");
            job.generate(out);
            PdfTools.count(out);
            return ()->saveAs(out,label,"pdf");
        });
    }
    void compression(){
        new AlertDialog.Builder(this).setTitle("PDF 용량 압축")
            .setMessage("각 페이지를 이미지로 바꿉니다. 화질이 낮아지고 텍스트 검색, 링크와 양식 기능이 사라집니다.")
            .setPositiveButton("보통",(d,i)->compress(1550,72))
            .setNeutralButton("강하게",(d,i)->compress(960,48)).setNegativeButton("취소",null).show();
    }
    void compress(int edge,int quality){
        work("페이지를 압축하는 중입니다",()->{
            File out=temp("pdf");
            PdfTools.compress(pdf,out,edge,quality);
            if(PdfTools.count(out)!=total)throw new IOException();
            return ()->{
                AlertDialog.Builder dialog=new AlertDialog.Builder(this)
                    .setTitle(out.length()<pdf.length()?"압축 완료":"이미 충분히 작은 PDF입니다")
                    .setMessage(size(pdf)+"   →   "+size(out)).setNegativeButton("닫기",(d,i)->discardOutputs())
                    .setOnCancelListener(d->discardOutputs());
                if(out.length()<pdf.length())dialog.setPositiveButton("사본 저장",(d,i)->saveAs(out,"압축","pdf"));
                dialog.show();
            };
        });
    }
    void input(String title,String hint,String initial,Consumer<String> action){
        EditText input=new EditText(this);
        input.setHint(hint); input.setSingleLine(); input.setText(initial); input.selectAll();
        prompt(title,input,action);
    }
    static EditText officeField(Context ctx,String initial){
        EditText field=new EditText(ctx);
        field.setHint("새 내용");
        field.setMaxLines(6);
        field.setText(initial);
        field.selectAll();
        return field;
    }
    void prompt(String title,EditText input,Consumer<String> action){
        LinearLayout box=column(); pad(box,20); box.addView(input);
        new AlertDialog.Builder(this).setTitle(title).setView(box).setNegativeButton("취소",null)
            .setPositiveButton("확인",(d,i)->action.accept(input.getText().toString())).show();
    }
    void editOffice(){
        work("수정 가능한 내용을 찾는 중입니다",()->{
            List<Ooxml.Entry> entries=Ooxml.entries(source);
            return ()->{
                if(entries.isEmpty()){ toast("수정할 일반 셀이나 문구가 없습니다."); return; }
                LinearLayout box=column(); pad(box,14);
                EditText find=new EditText(this);
                find.setHint("번호 또는 내용 검색"); find.setSingleLine(); box.addView(find);
                ListView list=new ListView(this);
                List<Ooxml.Entry> shown=new ArrayList<>(entries);
                ArrayAdapter<Ooxml.Entry> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,shown);
                list.setAdapter(adapter); box.addView(list,-1,dp(320));
                find.addTextChangedListener(new TextWatcher(){
                    public void beforeTextChanged(CharSequence s,int a,int b,int c){}
                    public void onTextChanged(CharSequence s,int a,int b,int c){}
                    public void afterTextChanged(Editable s){
                        String key=s.toString().toLowerCase(Locale.ROOT);
                        worker.execute(()->{
                            List<Ooxml.Entry> matches=new ArrayList<>();
                            Map<String,Boolean> cache=new HashMap<>();
                            for(Ooxml.Entry item:entries){
                                if(key.isEmpty() || item.label.toLowerCase(Locale.ROOT).contains(key)
                                    || cache.computeIfAbsent(item.value,v->v.toLowerCase(Locale.ROOT).contains(key)))
                                    matches.add(item);
                            }
                            runOnUiThread(()->{
                                if(!isDestroyed() && key.equals(find.getText().toString().toLowerCase(Locale.ROOT))){
                                    shown.clear(); shown.addAll(matches); adapter.notifyDataSetChanged();
                                }
                            });
                        });
                    }
                });
                AlertDialog dialog=new AlertDialog.Builder(this).setTitle("사본에서 수정할 항목")
                    .setView(box).setNegativeButton("취소",null).create();
                list.setOnItemClickListener((parent,v,n,id)->{
                    Ooxml.Entry item=shown.get(n); dialog.dismiss();
                    prompt(item.label,officeField(this,item.value),value->work("편집한 사본을 만드는 중입니다",()->{
                        File out=temp(ext);
                        Ooxml.change(source,out,item,value);
                        return ()->saveAs(out,"수정",ext);
                    }));
                });
                dialog.show();
            };
        });
    }
}

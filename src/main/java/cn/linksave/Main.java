package cn.linksave;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.concurrent.Executors;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.ffmpeg.FFmpeg;

public class Main extends Activity {
    static final Handler ui=new Handler(Looper.getMainLooper());
    static final java.util.concurrent.ExecutorService work=Executors.newSingleThreadExecutor();
    static Main active;
    static volatile boolean running,cancel;
    static volatile java.lang.Process proc;
    static String message="等待链接";
    static Uri recent;
    static final Pattern LINK=Pattern.compile("https?://[a-zA-Z0-9._~:/?#\\[\\]@!$&'()*+,=%;-]+",Pattern.CASE_INSENSITIVE);
    int ink,sub,card,accent,base,soft;
    Button start,open,source;
    static String sourceUrl;
    TextView status;
    EditText input;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable box(int color,int r){
        GradientDrawable g=new GradientDrawable(); g.setColor(color);g.setCornerRadius(dp(r));return g;
    }
    <T extends View> T add(LinearLayout parent,T v,int height,int top){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?-2:dp(height));
        p.topMargin=dp(top);parent.addView(v,p);return v;
    }
    LinearLayout panel(LinearLayout root){
        LinearLayout p=add(root,new LinearLayout(this),-1,18);
        p.setOrientation(LinearLayout.VERTICAL);p.setBackground(box(card,23));
        p.setPadding(dp(18),dp(18),dp(18),dp(18));return p;
    }
    TextView label(LinearLayout p,String s,int size,int color,int gap){
        TextView t=add(p,new TextView(this),-1,gap);
        t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setLineSpacing(dp(2),1);
        if(size>=18)t.setTypeface(Typeface.DEFAULT_BOLD);return t;
    }
    Button button(LinearLayout p,String s,View.OnClickListener l){
        Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextSize(15);
        b.setPadding(0,0,0,0);b.setStateListAnimator(null);b.setOnClickListener(l);
        b.setBackground(box(soft,14));b.setTextColor(accent);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(p.getOrientation()==0?0:-1,dp(50),p.getOrientation()==0?1:0);
        if(p.getOrientation()==0 && p.getChildCount()>0)lp.leftMargin=dp(8);
        else if(p.getOrientation()==1)lp.topMargin=dp(14);
        p.addView(b,lp);return b;
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        boolean dark=(getResources().getConfiguration().uiMode&48)==32;
        ink=dark?0xfff1f2ff:0xff1b2040;sub=dark?0xffb7bad4:0xff586080;
        base=dark?0xff111326:0xfff4f5ff;card=dark?0xff1e213b:Color.WHITE;
        soft=dark?0xff303555:0xffeceeff;accent=dark?0xffbcc7ff:0xff4745d8;
        ScrollView sv=new ScrollView(this);sv.setBackgroundColor(base);
        sv.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(sv);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);sv.addView(root);
        root.setPadding(dp(20),dp(26),dp(20),dp(30));
        TextView h=label(root,"拾存",30,ink,0);h.setCompoundDrawablesWithIntrinsicBounds(0,0,R.drawable.logo,0);
        h.setGravity(Gravity.CENTER_VERTICAL);
        label(root,"抖音  ·  小红书  ·  YouTube  ·  微博  ·  X",14,sub,6);
        LinearLayout p=panel(root);
        label(p,"分享链接",19,ink,0);
        input=add(p,new EditText(this),112,14);input.setId(101);input.setBackground(box(base,15));
        input.setPadding(dp(13),dp(12),dp(13),dp(12));input.setTextSize(15);input.setGravity(Gravity.TOP);
        input.setTextColor(ink);input.setHintTextColor(sub);input.setHint("粘贴链接或整段分享文案\n每次识别一条链接");
        LinearLayout tools=add(p,new LinearLayout(this),48,9);
        button(tools,"粘贴",v->{
            ClipData clip=getSystemService(ClipboardManager.class).getPrimaryClip();
            if(clip!=null&&clip.getItemCount()>0)input.setText(clip.getItemAt(0).getText());
        });
        button(tools,"清空",v->input.setText(""));
        label(p,"自动保存视频、图片和动图。实况照片与动态片段分开保存。",13,sub,14);
        start=button(p,"提取并保存",v->launch());start.setTextSize(17);start.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout result=panel(root);
        status=label(result,message,18,ink,0);
        label(result,"保存到  Download / 拾存",14,sub,5);
        source=button(result,"打开小红书原页",v->{
            if(sourceUrl==null)return;
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(sourceUrl)));}
            catch(ActivityNotFoundException e){Toast.makeText(this,"没有可用的浏览器",Toast.LENGTH_SHORT).show();}
        });
        open=button(result,"打开最近保存的文件",v->{
            try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(recent,getContentResolver().getType(recent)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
            catch(Exception e){Toast.makeText(this,"请在文件管理器中查看",Toast.LENGTH_SHORT).show();}
        });
        label(root,"下载时请保持应用在前台。",13,sub,18);
        if(saved==null)receive(getIntent());
        active=this;refresh();
    }
    protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);receive(i);}
    void receive(Intent i){if(Intent.ACTION_SEND.equals(i.getAction()))input.setText(i.getStringExtra(Intent.EXTRA_TEXT));}
    protected void onDestroy(){if(active==this)active=null;super.onDestroy();}
    void refresh(){
        source.setVisibility(!running&&sourceUrl!=null?View.VISIBLE:View.GONE);
        status.setText(message);open.setVisibility(recent==null?View.GONE:View.VISIBLE);
        start.setText(running?"取消下载":"提取并保存");
        start.setBackground(box(running?0xff923d30:0xff4745d8,16));start.setTextColor(Color.WHITE);
        if(running)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    static void report(String s){ui.post(()->{message=s;if(active!=null)active.refresh();});}
    void launch(){
        if(running){cancel=true;if(proc!=null)proc.destroy();return;}
        Matcher m=LINK.matcher(input.getText());
        if(!m.find()){input.setError("请输入含 http 或 https 的链接");return;}
        String url=m.group().replaceAll("[.,;)']+$","");
        if(Uri.parse(url).getHost()==null){input.setError("链接不完整");return;}
        running=true;cancel=false;sourceUrl=null;recent=null;message="正在准备下载引擎…";refresh();
        Context c=getApplicationContext();
        work.execute(()->download(c,url));
    }
    static void download(Context c,String url){
        File dir=new File(c.getCacheDir(),"media");
        int count=0,photos=0,animated=0;
        Set<String> moving=new HashSet<>();
        String info="未找到可下载的内容，请检查链接或访问权限";
        try{
            dir.mkdirs();clean(dir);
            YoutubeDL.INSTANCE.init(c);FFmpeg.INSTANCE.init(c);
            File scripts=new File(c.getFilesDir(),"engine");scripts.mkdirs();
            for(String name:c.getAssets().list("")){
                if(!name.endsWith(".whl")&&!name.equals("save.py"))continue;
                File dst=new File(scripts,name);
                try(InputStream in=c.getAssets().open(name)){Files.copy(in,dst.toPath(),StandardCopyOption.REPLACE_EXISTING);}
            }
            String lib=c.getApplicationInfo().nativeLibraryDir;
            String pkg=new File(c.getNoBackupFilesDir(),"youtubedl-android/packages").getPath();
            String py=pkg+"/python/usr";
            ProcessBuilder pb=new ProcessBuilder(lib+"/libpython.so","-B","-u",new File(scripts,"save.py").getPath(),url,lib);
            pb.directory(dir);pb.redirectErrorStream(true);
            Map<String,String> env=pb.environment();
            env.put("LD_LIBRARY_PATH",py+"/lib:"+pkg+"/ffmpeg/usr/lib:"+lib);
            env.put("PYTHONHOME",py);env.put("HOME",c.getFilesDir().getPath());
            env.put("SSL_CERT_FILE",py+"/etc/tls/cert.pem");env.put("TMPDIR",c.getCacheDir().getPath());
            env.put("PYTHONUTF8","1");
            if(cancel)return;
            report("正在识别链接内容…");
            proc=pb.start();if(cancel)proc.destroy();
            try(BufferedReader br=new BufferedReader(new InputStreamReader(proc.getInputStream(),"UTF-8"))){
                String line;
                while((line=br.readLine())!=null){
                    if(line.startsWith("下载中")||line.startsWith("保存图片")||line.startsWith("保存动态片段"))report(line);
                    if(line.startsWith("ANIMATED "))moving.add(line.substring(9));
                    if(line.startsWith("RESULT_ERROR "))info=line.substring(13);
                    if(line.contains("ModuleNotFoundError")||line.contains("CANNOT LINK"))info="下载引擎加载失败";
                }
            }
            int code=proc.waitFor();
            File[] files=dir.listFiles();Arrays.sort(files);
            String prefix="SC_"+System.currentTimeMillis()+"_";
            for(File f:files){
                if(cancel)break;
                if(!f.getName().matches("(?:clip-)?[0-9]+\\.(jpg|png|webp|gif|bmp|avif|heic|mp4|mkv|webm|mov|flv|m4v|ts|3gp)")||f.length()==0)continue;
                Uri uri=publish(c,f,prefix+f.getName());
                if(f.getName().matches(".*[.](jpg|png|webp|gif|bmp|avif|heic)"))photos++;
                if(moving.contains(f.getName()))animated++;
                ui.post(()->recent=uri);count++;
            }
            if(count>0){
                List<String> parts=new ArrayList<>();
                if(photos>animated)parts.add((photos-animated)+" 张图片");
                if(animated>0)parts.add(animated+" 张动图");
                if(count>photos)parts.add((count-photos)+" 个视频");
                String summary=String.join("、",parts);
                info="已保存 "+summary+(code==0?"":"，部分内容失败");
            }
        }catch(Exception e){info=count>0?"已保存 "+count+" 个文件，后续失败":"保存失败，请检查存储空间和引擎兼容性";}
        finally{
            if(proc!=null)proc.destroy();proc=null;clean(dir);
            String end=cancel?"已取消，已保存 "+count+" 个文件":info;
            String host=Uri.parse(url).getHost();
            boolean showSource=count==0&&!cancel&&host!=null&&host.matches("(?i)(.*[.])?(xhslink|xiaohongshu)[.]com");
            ui.post(()->{sourceUrl=showSource?url:null;running=false;message=end;if(active!=null)active.refresh();});
        }
    }
    static void clean(File dir){File[] files=dir.listFiles();if(files!=null)for(File f:files)if(f.isFile())f.delete();}
    static Uri publish(Context c,File f,String name)throws IOException{
        ContentResolver r=c.getContentResolver();ContentValues v=new ContentValues();
        v.put("_display_name",name);v.put("relative_path","Download/拾存");v.put("is_pending",1);
        String mime=android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(name.lastIndexOf('.')+1));
        if(mime!=null)v.put("mime_type",mime);
        Uri uri=r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
        if(uri==null)throw new IOException();
        try{
            try(OutputStream out=r.openOutputStream(uri)){Files.copy(f.toPath(),out);}
            v.clear();v.put("is_pending",0);
            if(r.update(uri,v,null,null)<1)throw new IOException();
            return uri;
        }catch(Exception e){r.delete(uri,null,null);throw e;}
    }
}


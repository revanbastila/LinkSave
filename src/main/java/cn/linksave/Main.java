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
import org.json.*;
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
    Button start,open,source,all;
    TextView updates;
    LinearLayout grid,entryPanel,resultPanel,previewHeader;
    TextView heading,platforms,guide;
    Button edit;
    boolean inPreview(){return media.length()>0;}
    void returnToInput(){
        if(running){Toast.makeText(this,"请先完成或取消下载",Toast.LENGTH_SHORT).show();return;}
        reset();message="等待解析";refresh();scroll.scrollTo(0,0);
    }
    @Override public void onBackPressed(){
        if(inPreview())returnToInput();
        else super.onBackPressed();
    }
    ScrollView scroll;
    final ArrayList<Button> buttons=new ArrayList<>();
    static volatile JSONArray media=new JSONArray();
    static final Set<Integer> done=new HashSet<>();
    static String parsedUrl;
    static boolean inspecting;
    static int current;
    static final android.util.LruCache<JSONObject,Bitmap> cache=new android.util.LruCache<JSONObject,Bitmap>(16384){
        protected int sizeOf(JSONObject k,Bitmap b){return Math.max(1,b.getByteCount()/1024);}
    };
    JSONArray displayed;
    Button paste,clear;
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
        ScrollView sv=scroll=new ScrollView(this);sv.setBackgroundColor(base);
        sv.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(sv);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);sv.addView(root);
        root.setPadding(dp(20),dp(16),dp(20),dp(30));
        TextView h=heading=label(root,"拾存",27,ink,0);h.setCompoundDrawablesWithIntrinsicBounds(0,0,R.drawable.logo,0);
        h.setGravity(Gravity.CENTER_VERTICAL);
        platforms=label(root,"抖音  ·  小红书  ·  YouTube  ·  微博  ·  X",14,sub,6);
        updates=label(root,"",14,accent,10);
        updates.setGravity(Gravity.CENTER);updates.setMinHeight(dp(44));updates.setBackground(box(soft,14));
        updates.setOnClickListener(v->startActivity(new Intent(this,UpdateActivity.class)));
        LinearLayout p=entryPanel=panel(root);
        label(p,"分享链接",19,ink,0);
        label(p,"先查看预览，再选择要下载的图片或视频。",14,sub,5);
        input=add(p,new EditText(this),82,14);input.setId(101);input.setBackground(box(base,15));
        input.setPadding(dp(13),dp(12),dp(13),dp(12));input.setTextSize(15);input.setGravity(Gravity.TOP);
        input.setTextColor(ink);input.setHintTextColor(sub);input.setHint("粘贴链接或整段分享文案\n每次识别一条链接");
        LinearLayout tools=add(p,new LinearLayout(this),48,9);
        paste=button(tools,"粘贴",v->{
            ClipData clip=getSystemService(ClipboardManager.class).getPrimaryClip();
            if(clip!=null&&clip.getItemCount()>0)input.setText(clip.getItemAt(0).getText());
        });
        clear=button(tools,"清空",v->input.setText(""));
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable s){
                if(!running&&parsedUrl!=null&&!parsedUrl.equals(link())){
                    reset();message="等待解析";refresh();
                }
            }
        });
        start=button(p,"解析并预览",v->launch());start.setTextSize(17);start.setTypeface(Typeface.DEFAULT_BOLD);
        previewHeader=add(root,new LinearLayout(this),48,0);
        previewHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView pageName=label(previewHeader,"媒体预览",24,ink,0);
        pageName.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        edit=button(previewHeader,"‹  编辑链接",v->returnToInput());
        edit.setLayoutParams(new LinearLayout.LayoutParams(dp(112),dp(46)));
        LinearLayout result=resultPanel=panel(root);
        result.setPadding(dp(16),dp(12),dp(16),dp(12));
        status=label(result,message,18,ink,0);
        guide=label(result,"",13,sub,5);
        all=button(result,"全部下载",v->save(0));
        all.setBackground(box(0xff4745d8,14));all.setTextColor(Color.WHITE);
        grid=add(root,new LinearLayout(this),-1,0);grid.setOrientation(1);
        source=button(result,"打开小红书原页",v->{
            if(sourceUrl==null)return;
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(sourceUrl)));}
            catch(ActivityNotFoundException e){Toast.makeText(this,"没有可用的浏览器",Toast.LENGTH_SHORT).show();}
        });
        open=button(root,"打开最近保存的文件",v->{
            try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(recent,getContentResolver().getType(recent)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
            catch(Exception e){Toast.makeText(this,"请在文件管理器中查看",Toast.LENGTH_SHORT).show();}
        });
        label(root,"下载时请保持应用在前台。",13,sub,18);
        if(saved==null){if(parsedUrl!=null)input.setText(parsedUrl);receive(getIntent());}
        active=this;refresh();
    }
    void showVersion(){
        GitRelease next=Updates.available(this);
        updates.setText(next==null?"检查更新  ›":"更新至 "+next.version+"  ›");
    }
    @Override protected void onResume(){
        super.onResume();
        showVersion();
        Updates.schedule(this);
        Updates.check(this,false,null);
        if(Build.VERSION.SDK_INT>=33&&Updates.enabled(this)&&!Updates.prefs(this).getBoolean("asked",false)
                &&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            Updates.prefs(this).edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},97);
        }
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] grants){
        super.onRequestPermissionsResult(code,names,grants);
        if(code==97)Updates.notifyIfNeeded(this);
    }
    protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);receive(i);}
    void receive(Intent i){if(Intent.ACTION_SEND.equals(i.getAction()))input.setText(i.getStringExtra(Intent.EXTRA_TEXT));}
    protected void onDestroy(){if(active==this)active=null;super.onDestroy();}
    String link(){
        Matcher m=LINK.matcher(input.getText());
        return m.find()?m.group().replaceAll("[.,;)']+$",""):null;
    }
    static void reset(){
        media=new JSONArray();done.clear();cache.evictAll();current=0;parsedUrl=null;sourceUrl=null;recent=null;
    }
    void thumbnail(JSONArray list,JSONObject item,ImageView photo,TextView hint){
        hint.setText("正在加载预览…");hint.setVisibility(View.VISIBLE);hint.setOnClickListener(null);
        Bitmap saved=cache.get(item);
        if(saved!=null){photo.setImageBitmap(saved);hint.setVisibility(View.GONE);return;}
        Preview.pool.execute(()->{
            if(media!=list||isDestroyed())return;
            Bitmap b;
            try{b=Preview.load(item);}catch(RuntimeException ex){b=null;}
            final Bitmap bitmap=b;
            ui.post(()->{
                if(active!=this||media!=list)return;
                if(bitmap==null){
                    hint.setText("预览加载失败\n点击重试");
                    hint.setOnClickListener(v->thumbnail(list,item,photo,hint));return;
                }
                cache.put(item,bitmap);photo.setImageBitmap(bitmap);hint.setVisibility(View.GONE);
            });
        });
    }
    void enlarge(ImageView image){
        if(image.getDrawable()==null)return;
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        ImageView large=new ImageView(this);large.setScaleType(ImageView.ScaleType.FIT_CENTER);
        large.setImageDrawable(image.getDrawable().getConstantState().newDrawable());
        large.setBackgroundColor(Color.BLACK);large.setContentDescription("关闭大图");
        large.setOnClickListener(v->dialog.dismiss());
        dialog.setContentView(large);dialog.show();
    }
    void showGrid(){
        final JSONArray list=media;
        grid.removeAllViews();buttons.clear();displayed=list;
        LinearLayout row=null;
        for(int i=0;i<list.length();i++){
            if(i%2==0){
                row=add(grid,new LinearLayout(this),-1,12);
                row.setGravity(Gravity.TOP);
            }
            final JSONObject item=list.optJSONObject(i);
            final int num=i+1;
            LinearLayout tile=new LinearLayout(this);tile.setOrientation(1);tile.setBackground(box(card,18));
            tile.setPadding(dp(9),dp(9),dp(9),dp(10));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            if(i%2!=0)lp.leftMargin=dp(10);
            row.addView(tile,lp);
            FrameLayout frame=add(tile,new FrameLayout(this),list.length()==1?Math.min(260,Math.max(155,getResources().getConfiguration().screenHeightDp-365)):180,0);
            frame.setBackground(box(soft,12));frame.setClipToOutline(true);
            TextView hint=new TextView(this);hint.setText("加载预览…");hint.setTextSize(13);hint.setTextColor(sub);
            hint.setGravity(Gravity.CENTER);frame.addView(hint);
            ImageView photo=new ImageView(this);photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            frame.addView(photo,new FrameLayout.LayoutParams(-1,-1));
            String kind=item.optString("kind");
            String type=kind.equals("image")?"图片":kind.equals("motion")?"动态视频":"视频";
            String label=kind.equals("image")?type:"▶  "+type;
            String desc=label+"  "+String.format(Locale.ROOT,"%02d",item.optInt("sourceIndex",num));
            photo.setContentDescription(desc);
            TextView badge=new TextView(this);badge.setText(desc);badge.setTextColor(Color.WHITE);badge.setTextSize(12);
            badge.setBackground(box(0xb3181934,9));badge.setPadding(dp(8),dp(4),dp(8),dp(4));
            FrameLayout.LayoutParams position=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START);
            position.setMargins(dp(6),0,0,dp(6));frame.addView(badge,position);
            Button get=button(tile,"下载"+type,v->save(num));get.setTag("下载"+type);get.setContentDescription("下载"+desc);
            get.setBackground(box(soft,12));get.setTypeface(Typeface.DEFAULT_BOLD);
            buttons.add(get);
            if(i==list.length()-1&&i%2==0&&i>0){
                LinearLayout.LayoutParams space=new LinearLayout.LayoutParams(0,1,1);space.leftMargin=dp(10);
                row.addView(new Space(this),space);
            }
            thumbnail(list,item,photo,hint);
            photo.setOnClickListener(v->enlarge(photo));
            hint.bringToFront();
        }
    }
    void refresh(){
        boolean preview=inPreview();
        heading.setText("拾存  "+Updates.version(this));
        heading.setVisibility(preview?View.GONE:View.VISIBLE);
        previewHeader.setVisibility(preview?View.VISIBLE:View.GONE);
        platforms.setVisibility(preview?View.GONE:View.VISIBLE);
        updates.setVisibility(preview?View.GONE:View.VISIBLE);
        entryPanel.setVisibility(preview?View.GONE:View.VISIBLE);
        resultPanel.setVisibility(preview||running||parsedUrl!=null?View.VISIBLE:View.GONE);
        grid.setVisibility(preview?View.VISIBLE:View.GONE);
        guide.setVisibility(preview?View.VISIBLE:View.GONE);
        guide.setText(done.isEmpty()?"点击预览图可放大，点击下方按钮才会下载。":"已下载 "+done.size()+" / "+media.length()+" 项  ·  Download / 拾存");
        edit.setVisibility(preview?View.VISIBLE:View.GONE);edit.setEnabled(!running);
        if(displayed!=media)showGrid();
        input.setEnabled(!running);paste.setEnabled(!running);clear.setEnabled(!running);
        all.setVisibility(media.length()==0?View.GONE:View.VISIBLE);
        all.setEnabled(running||done.size()<media.length());
        all.setAlpha(all.isEnabled()?1f:0.6f);
        all.setText(running?"取消下载":done.size()==media.length()?"已全部下载":done.isEmpty()?"全部下载  ·  "+media.length()+" 项":"全部下载  ·  剩余 "+(media.length()-done.size())+" 项");
        for(int i=0;i<buttons.size();i++){
            Button b=buttons.get(i);
            b.setEnabled(!running&&!done.contains(i+1));
            b.setText(done.contains(i+1)?"已下载":running&&current==i+1?"下载中…":b.getTag().toString());
            b.setAlpha(b.isEnabled()||current==i+1?1f:0.6f);
        }
        source.setVisibility(!running&&sourceUrl!=null?View.VISIBLE:View.GONE);
        status.setText(message);open.setVisibility(recent==null?View.GONE:View.VISIBLE);
        start.setText(running?(inspecting?"取消解析":"取消下载"):"解析并预览");
        start.setBackground(box(running?0xff923d30:0xff4745d8,16));start.setTextColor(Color.WHITE);
        if(running)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    static void report(String s){ui.post(()->{message=s;if(active!=null)active.refresh();});}
    void stopJob(){cancel=true;java.lang.Process p=proc;if(p!=null)p.destroy();}
    void launch(){
        if(running){stopJob();return;}
        String url=link();
        if(url==null||Uri.parse(url).getHost()==null){input.setError("请粘贴完整链接");return;}
        input.clearFocus();
        getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
        reset();parsedUrl=url;
        begin(url,null);
    }
    void save(int target){
        if(running){stopJob();return;}
        if(!inPreview()||!Objects.equals(link(),parsedUrl))return;
        JSONArray pick=new JSONArray();
        for(int i=0;i<media.length();i++){
            if((target==0||target==i+1)&&!done.contains(i+1))pick.put(media.optJSONObject(i));
        }
        if(pick.length()==0){message="已全部下载";refresh();return;}
        current=pick.optJSONObject(0).optInt("number");
        begin(parsedUrl,pick);
    }
    void begin(String url,JSONArray pick){
        running=true;cancel=false;inspecting=pick==null;sourceUrl=null;
        message=inspecting?"正在解析并预览…":"正在准备下载…";refresh();
        Context c=getApplicationContext();
        work.execute(()->download(c,url,pick));
    }
    static void download(Context c,String url,JSONArray pick){
        boolean scan=pick==null;
        JSONArray found=new JSONArray();
        Set<Integer> savedItems=new HashSet<>();
        File dir=new File(c.getCacheDir(),scan?"inspect-only":"media");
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
            ProcessBuilder pb=new ProcessBuilder(lib+"/libpython.so","-B","-u",new File(scripts,"save.py").getPath(),scan?"inspect":"save",lib,scan?url:"");
            pb.directory(dir);pb.redirectErrorStream(true);
            Map<String,String> env=pb.environment();
            env.put("LD_LIBRARY_PATH",py+"/lib:"+pkg+"/ffmpeg/usr/lib:"+lib);
            env.put("PYTHONHOME",py);env.put("HOME",c.getFilesDir().getPath());
            env.put("SSL_CERT_FILE",py+"/etc/tls/cert.pem");env.put("TMPDIR",c.getCacheDir().getPath());
            env.put("PYTHONUTF8","1");
            if(cancel)return;
            report(scan?"正在识别链接内容…":"正在获取所选文件…");
            proc=pb.start();if(cancel)proc.destroy();
            try(OutputStream stdin=proc.getOutputStream()){
                if(!scan)stdin.write(pick.toString().getBytes("UTF-8"));
            }
            try(BufferedReader br=new BufferedReader(new InputStreamReader(proc.getInputStream(),"UTF-8"))){
                String line;
                while((line=br.readLine())!=null){
                    if(scan&&line.startsWith("CATALOG "))found=new JSONArray(line.substring(8));
                    if(!scan&&line.matches("ITEM [0-9]+ [0-9]+ [0-9]+")){
                        String[] parts=line.split(" ");
                        ui.post(()->current=Integer.parseInt(parts[1]));
                        report("正在下载第 "+parts[1]+" 项  ·  "+parts[2]+" / "+parts[3]);
                    }
                    if(line.startsWith("下载中")||line.startsWith("保存图片")||line.startsWith("保存动态片段"))report(line);
                    if(line.startsWith("ANIMATED "))moving.add(line.substring(9));
                    if(line.startsWith("RESULT_ERROR "))info=line.substring(13);
                    if(line.contains("ModuleNotFoundError")||line.contains("CANNOT LINK"))info="下载引擎加载失败";
                }
            }
            int code=proc.waitFor();
            if(scan){
                if(code==0&&found.length()>0){
                    int images=0,missing=0;
                    for(int i=0;i<found.length();i++){
                        JSONObject row=found.getJSONObject(i);
                        if(row.getInt("number")!=i+1)throw new IOException("Unexpected item index");
                        if("image".equals(row.getString("kind")))images++;
                        if(row.optBoolean("missingMotion"))missing++;
                    }
                    int videos=found.length()-images;
                    info=(images==0?"":images+" 张图片")+(videos>0&&images>0?"  ·  ":"")+(videos==0?"":videos+" 个视频");
                    if(missing>0)info+="\n"+missing+" 张实况照片未提供视频地址";
                }
                else found=new JSONArray();
                return;
            }
            File[] files=dir.listFiles();Arrays.sort(files);
            String prefix="SC_"+System.currentTimeMillis()+"_";
            for(File f:files){
                if(cancel)break;
                if(!f.getName().matches("(?:clip-)?[0-9]+\\.(jpg|png|webp|gif|bmp|avif|heic|mp4|mkv|webm|mov|flv|m4v|ts|3gp)")||f.length()==0)continue;
                int number=Integer.parseInt(f.getName().replace("clip-","").split("[.]")[0]);
                JSONObject chosen=null;
                for(int i=0;i<pick.length();i++)if(pick.getJSONObject(i).getInt("number")==number)chosen=pick.getJSONObject(i);
                if(chosen==null||savedItems.contains(number))continue;
                String suffix=f.getName().substring(f.getName().lastIndexOf('.'));
                String output=String.format(Locale.ROOT,"%03d",chosen.optInt("sourceIndex",number))+suffix;
                Uri uri=publish(c,f,prefix+output);
                savedItems.add(number);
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
                info="已保存 "+summary+(count==pick.length()?"":"，部分内容失败");
            }
        }catch(Exception e){info=count>0?"已保存 "+count+" 个文件，后续失败":scan?"解析失败，请检查链接或重试":"保存失败，请检查存储空间和引擎兼容性";}
        finally{
            if(proc!=null)proc.destroy();proc=null;clean(dir);

            String end=cancel?(scan?"已取消解析":"已取消，已保存 "+count+" 个文件"):info;
            JSONArray result=cancel?new JSONArray():found;
            String host=Uri.parse(url).getHost();
            boolean showSource=result.length()==0&&count==0&&!cancel&&host!=null&&host.matches("(?i)(.*[.])?(xhslink|xiaohongshu)[.]com");
            ui.post(()->{
                if(scan)media=result;
                done.addAll(savedItems);current=0;sourceUrl=showSource?url:null;running=false;message=!scan&&!savedItems.isEmpty()&&done.size()==media.length()?"已全部保存，共 "+media.length()+" 项":end;
                if(active!=null){
                    if(!url.equals(active.link())){reset();message="等待解析";}
                    active.refresh();
                    if(scan&&media.length()>0){
                        Main view=active;
                        view.scroll.post(()->view.scroll.scrollTo(0,0));
                    }
                }
            });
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


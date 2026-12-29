package cn.linksave;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import java.io.File;
import java.util.Locale;
import java.util.concurrent.Future;

public final class UpdateActivity extends Activity {
    private LinearLayout root;
    private TextView title,details,state;
    private Button action,notifications;
    private ProgressBar progress;
    private int textColor,muted,soft,accent;
    private boolean checking,waitingPermission;
    private static UpdateActivity visible;
    private static Future<?> transfer;
    private static File ready;
    private static String readyVersion="",error="";
    private static int percent;
    private static boolean busy;
    private static int ticket;
    private int dp(int x){return Math.round(getResources().getDisplayMetrics().density*x);}
    private void row(View child,int gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(gap);root.addView(child,lp);
    }
    private TextView text(String value,int size,int color,int gap){
        TextView view=new TextView(this);view.setTextColor(color);view.setTextSize(size);view.setText(value);
        view.setLineSpacing(dp(3),1);if(size>=20)view.setTypeface(Typeface.DEFAULT_BOLD);row(view,gap);return view;
    }
    private Button button(String value,boolean primary,View.OnClickListener click){
        Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setTextSize(16);
        b.setTextColor(primary?Color.WHITE:accent);b.setMinHeight(dp(50));b.setStateListAnimator(null);
        GradientDrawable shape=new GradientDrawable();shape.setColor(primary?0xff4745d8:soft);
        shape.setCornerRadius(dp(14));b.setBackground(shape);b.setOnClickListener(click);row(b,12);return b;
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        boolean dark=(getResources().getConfiguration().uiMode&48)==32;
        textColor=dark?0xfff1f2ff:0xff1b2040;muted=dark?0xffb7bad4:0xff586080;
        accent=dark?0xffbcc7ff:0xff4745d8;soft=dark?0xff303555:0xffe5e8ff;
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(dark?0xff111326:0xfff4f5ff);
        scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(scroll);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(22),dp(14),dp(22),dp(32));scroll.addView(root);
        TextView back=text("‹  返回拾存",16,accent,0);back.setGravity(Gravity.CENTER_VERTICAL);back.setMinHeight(dp(48));
        back.setOnClickListener(v->{if(isTaskRoot())startActivity(new Intent(this,Main.class));finish();});
        text("软件更新",28,textColor,14);
        text("当前版本  "+Updates.version(this)+"   ·   GitHub Releases",15,muted,6);
        title=text("",21,textColor,24);details=text("",15,muted,9);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);row(progress,14);
        state=text("",14,muted,10);
        action=button("",true,v->{
            if(busy){ticket++;transfer.cancel(true);busy=false;error="已取消下载";render();return;}
            GitRelease r=Updates.available(this);
            if(r==null)check();
            else if(isReady(r))install();
            else download(r);
        });
        button("在 GitHub 查看版本",false,v->external(new Intent(Intent.ACTION_VIEW,Uri.parse(GitRelease.SITE+"/latest"))));
        Switch toggle=new Switch(this);toggle.setText("自动检查更新");toggle.setTextColor(textColor);toggle.setTextSize(17);
        toggle.setMinHeight(dp(48));toggle.setChecked(Updates.enabled(this));row(toggle,20);
        toggle.setOnCheckedChangeListener((v,on)->{
            Updates.prefs(this).edit().putBoolean("auto",on).apply();Updates.schedule(this);render();
            if(on)check();
        });
        text("联网时约每 12 小时检查一次，发现新版本后发送通知。实际时间取决于系统调度。只有点击下载才会获取安装包。",14,muted,4);
        notifications=button("开启更新通知",false,null);
        if(saved!=null)waitingPermission=saved.getBoolean("waiting");
        if(!busy&&!waitingPermission&&!isReady(Updates.available(this)))check();
    }
    private boolean isReady(GitRelease r){return r!=null&&ready!=null&&ready.isFile()&&readyVersion.equals(r.version);}
    private void check(){
        if(busy||checking)return;
        checking=true;error="";render();
        Updates.check(this,true,ok->{
            checking=false;
            if(isDestroyed()||isFinishing())return;
            error=ok?"":"暂时无法连接 GitHub，请稍后重试";
            render();
        });
    }
    private void render(){
        GitRelease r=Updates.available(this);
        title.setText(r!=null?"发现新版本 "+r.version:checking?"正在检查更新…":error.isEmpty()?"已是最新版本":"未能检查更新");
        details.setVisibility(r==null?View.GONE:View.VISIBLE);
        if(r!=null)details.setText(r.notes);
        progress.setVisibility(busy?View.VISIBLE:View.GONE);progress.setProgress(percent);
        state.setText(busy?(percent==100?"正在校验安装包…":"正在下载  "+percent+"%"):error);
        state.setVisibility(busy||!error.isEmpty()?View.VISIBLE:View.GONE);
        action.setEnabled(!checking);
        action.setText(busy?"取消下载":checking?"检查中…":r==null?"重新检查":isReady(r)?"安装更新":String.format(Locale.CHINA,"下载更新   %.1f MB",r.size/1048576.0));
        NotificationManager nm=getSystemService(NotificationManager.class);
        NotificationChannel ch=nm.getNotificationChannel(Updates.CHANNEL);
        boolean off=!nm.areNotificationsEnabled()||(ch!=null&&ch.getImportance()==0);
        notifications.setVisibility(Updates.enabled(this)&&off?View.VISIBLE:View.GONE);
        notifications.setOnClickListener(v->external(nm.areNotificationsEnabled()?
            new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,Updates.CHANNEL):
            new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));
    }
    private void download(GitRelease r){
        Context app=getApplicationContext();
        busy=true;error="";percent=0;int id=++ticket;render();
        transfer=Updates.worker.submit(()->{
            try{
                File file=Updates.fetch(app,r,n->Updates.main.post(()->{
                    if(id!=ticket)return;percent=n;if(visible!=null)visible.render();
                }));
                Updates.main.post(()->{
                    if(id!=ticket)return;
                    busy=false;ready=file;readyVersion=r.version;error="校验通过，可以安装";
                    if(visible!=null){visible.render();visible.install();}
                });
            }catch(Exception e){
                Updates.main.post(()->{
                    if(id!=ticket)return;
                    busy=false;error=e instanceof SecurityException?"校验失败，已拒绝安装":"下载失败，请检查网络和存储空间后重试";
                    if(visible!=null)visible.render();
                });
            }
        });
    }
    private void external(Intent intent){
        try{startActivity(intent);}catch(ActivityNotFoundException e){Toast.makeText(this,"系统无法打开该页面",Toast.LENGTH_SHORT).show();}
    }
    private void install(){
        if(!isReady(Updates.available(this)))return;
        if(Main.running){error="请等媒体任务结束后再安装";render();return;}
        if(!getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(this,(getResources().getConfiguration().uiMode&48)==32?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert).setTitle("允许安装拾存更新").setMessage("请在系统设置中允许拾存安装应用，返回后由系统确认本次安装。")
                .setNegativeButton("稍后",null).setPositiveButton("去设置",(d,w)->{
                    waitingPermission=true;
                    external(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));
                }).show();return;
        }
        Uri apk=FileProvider.getUriForFile(this,"cn.linksave.updates",ready);
        external(new Intent(Intent.ACTION_VIEW).setDataAndType(apk,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putBoolean("waiting",waitingPermission);}
    @Override protected void onResume(){
        super.onResume();visible=this;render();Updates.notifyIfNeeded(this);
        if(waitingPermission){waitingPermission=false;if(getPackageManager().canRequestPackageInstalls())install();}
    }
    @Override protected void onPause(){if(visible==this)visible=null;super.onPause();}
}

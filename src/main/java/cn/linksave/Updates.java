package cn.linksave;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.util.Arrays;
import java.util.concurrent.*;

final class Updates {
    static final int ID=4315;
    static final long PERIOD=12*60*60*1000L;
    static final String CHANNEL="releases";
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    static final Handler main=new Handler(Looper.getMainLooper());
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("updates",0);}
    static boolean enabled(Context c){return prefs(c).getBoolean("auto",true);}
    static String version(Context c){
        try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}
        catch(Exception e){throw new IllegalStateException(e);}
    }
    static GitRelease available(Context c){
        try{
            GitRelease r=new GitRelease(prefs(c).getString("latest",""));
            return r.newer(version(c))?r:null;
        }catch(Exception e){return null;}
    }
    static void schedule(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"版本更新",NotificationManager.IMPORTANCE_DEFAULT));
        JobScheduler jobs=c.getSystemService(JobScheduler.class);
        if(!enabled(c)){jobs.cancel(ID);nm.cancel(ID);return;}
        if(available(c)==null){
            nm.cancel(ID);
            new File(c.getCacheDir(),"verified/LinkSave.apk").delete();
        }
        if(jobs.getPendingJob(ID)==null){
            try{
                jobs.schedule(new JobInfo.Builder(ID,new ComponentName(c,UpdateJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setPeriodic(PERIOD).build());
            }catch(RuntimeException ignored){}
        }
    }
    static void notifyIfNeeded(Context c){
        GitRelease r=available(c);
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(!enabled(c)||r==null||!nm.areNotificationsEnabled()||r.version.equals(prefs(c).getString("notified","")))return;
        NotificationChannel channel=nm.getNotificationChannel(CHANNEL);
        if(channel==null||channel.getImportance()==NotificationManager.IMPORTANCE_NONE)return;
        PendingIntent tap=PendingIntent.getActivity(c,ID,new Intent(c,UpdateActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        try{
            nm.notify(ID,new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_update)
                .setContentTitle("拾存 "+r.version+" 已发布").setContentText("点击查看更新说明并下载安装")
                .setContentIntent(tap).setAutoCancel(true).build());
            prefs(c).edit().putString("notified",r.version).apply();
        }catch(SecurityException ignored){}
    }
    interface Callback{void complete(boolean success);}
    static Future<?> check(Context context,boolean force,Callback callback){
        Context c=context.getApplicationContext();
        return worker.submit(()->{
            boolean success=true;
            long elapsed=System.currentTimeMillis()-prefs(c).getLong("last",0);
            if(force||(enabled(c)&&(elapsed<0||elapsed>=PERIOD))){
                try{
                    GitRelease release=GitRelease.latest();
                    GitRelease prior=available(c);
                    if(prior!=null&&prior.newer(release.version))release=prior;
                    prefs(c).edit().putString("latest",release.raw).putLong("last",System.currentTimeMillis()).apply();
                }catch(Exception e){success=false;}
            }
            boolean ok=success;
            main.post(()->{
                notifyIfNeeded(c);
                if(Main.active!=null)Main.active.showVersion();
                if(callback!=null)callback.complete(ok);
            });
        });
    }
    static File fetch(Context c,GitRelease release,GitRelease.Progress progress)throws Exception{
        File folder=new File(c.getCacheDir(),"verified");
        if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException();
        File temp=new File(c.getCacheDir(),"release-part.apk");
        File target=new File(folder,"LinkSave.apk");
        HttpURLConnection con=GitRelease.open(release.url);
        try{
            try(InputStream in=con.getInputStream()){release.copy(in,temp,progress);}
            PackageManager pm=c.getPackageManager();
            PackageInfo local=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
            PackageInfo next=pm.getPackageArchiveInfo(temp.getAbsolutePath(),PackageManager.GET_SIGNING_CERTIFICATES);
            if(next==null||!local.packageName.equals(next.packageName)||!release.version.equals(next.versionName)
                    ||next.getLongVersionCode()<=local.getLongVersionCode()||next.signingInfo==null||local.signingInfo==null
                    ||!Arrays.equals(local.signingInfo.getApkContentsSigners(),next.signingInfo.getApkContentsSigners()))
                throw new SecurityException("Package mismatch");
            if(!temp.renameTo(target))throw new IOException();
            return target;
        }finally{con.disconnect();temp.delete();}
    }
}

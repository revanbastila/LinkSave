package cn.linksave;

import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import org.json.*;

final class GitRelease {
    static final String REPO="revanbastila/LinkSave";
    static final String SITE="https://github.com/"+REPO+"/releases";
    static final String API="https://api.github.com/repos/"+REPO+"/releases/latest";
    static final String BACKUP="https://raw.githubusercontent.com/"+REPO+"/main/update.json";
    final String version,url,sha,notes,raw;
    final long size;
    GitRelease(String text)throws Exception{
        JSONObject doc=new JSONObject(text);
        String tag=doc.getString("tag_name");
        if(!tag.matches("v[0-9]{1,8}([.][0-9]{1,8}){1,2}")||doc.optBoolean("draft")||doc.optBoolean("prerelease"))
            throw new IOException("Invalid release");
        version=tag.substring(1);
        String name="LinkSave-"+version+".apk";
        url=SITE+"/download/"+tag+"/"+name;
        JSONArray assets=doc.getJSONArray("assets");
        JSONObject apk=null;
        for(int i=0;i<assets.length();i++){
            JSONObject a=assets.getJSONObject(i);
            if(name.equals(a.optString("name"))&&url.equals(a.optString("browser_download_url"))&&"uploaded".equals(a.optString("state")))apk=a;
        }
        if(apk==null)throw new IOException("Missing APK");
        String digest=apk.getString("digest").toLowerCase(Locale.ROOT);
        size=apk.getLong("size");
        if(!digest.matches("sha256:[0-9a-f]{64}")||size<=0||size>512L*1024*1024)throw new IOException("Invalid asset");
        sha=digest.substring(7);
        String body=doc.optString("body","").split("APK SHA-256",2)[0].trim();
        notes=body.substring(0,Math.min(1600,body.length()));
        raw=text;
    }
    boolean newer(String local){
        String[] a=version.split("[.]"),b=local.split("[.]");
        for(int i=0;i<3;i++){
            int x=i<a.length?Integer.parseInt(a[i]):0,y=i<b.length?Integer.parseInt(b[i]):0;
            if(x!=y)return x>y;
        }
        return false;
    }
    static HttpURLConnection open(String link)throws IOException{
        for(int i=0;i<5;i++){
            URL u=new URL(link);
            if(!"https".equals(u.getProtocol()))throw new IOException("HTTPS required");
            HttpURLConnection c=(HttpURLConnection)u.openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(25000);
            c.setUseCaches(false);c.setRequestProperty("User-Agent","LinkSave-Android");
            c.setRequestProperty("Accept-Encoding","identity");
            try{
                int status=c.getResponseCode();
                if(status==200)return c;
                String next=c.getHeaderField("Location");
                if(status<300||status>399||next==null)throw new IOException("HTTP "+status);
                link=new URL(u,next).toString();
            }catch(IOException e){c.disconnect();throw e;}
            c.disconnect();
        }
        throw new IOException("Too many redirects");
    }
    static GitRelease read(String url)throws Exception{
        HttpURLConnection c=open(url);
        try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1){
                if(out.size()+n>512*1024)throw new IOException("Invalid metadata");
                out.write(buf,0,n);
            }
            return new GitRelease(new String(out.toByteArray(),StandardCharsets.UTF_8));
        }finally{c.disconnect();}
    }
    static GitRelease latest()throws Exception{
        try{return read(API);}catch(Exception unavailable){return read(BACKUP);}
    }
    interface Progress{void update(int percent);}
    void copy(InputStream in,File dest,Progress progress)throws Exception{
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        long count=0;int last=-1;
        try(FileOutputStream out=new FileOutputStream(dest)){
            byte[] data=new byte[65536];int n;
            while((n=in.read(data))!=-1){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                count+=n;
                if(count>size)throw new SecurityException("Oversized APK");
                out.write(data,0,n);hash.update(data,0,n);
                int percent=(int)(count*100/size);
                if(percent!=last){last=percent;progress.update(percent);}
            }
        }
        StringBuilder actual=new StringBuilder();
        for(byte b:hash.digest())actual.append(String.format(Locale.ROOT,"%02x",b&255));
        if(count!=size||!sha.equals(actual.toString()))throw new SecurityException("Invalid APK digest");
    }
}

package cn.linksave;

import java.io.*;
import java.nio.file.*;
import org.json.*;

public final class UpdateTests {
    public static void main(String[] args)throws Exception {
        String json=Files.readString(Path.of(args[0]));
        GitRelease release=new GitRelease(json);
        if(!release.newer("1.4")||release.newer("1.5")||release.newer("1.5.0")||release.newer("1.10"))throw new AssertionError();
        if(!new GitRelease(json.replace("1.5","1.10")).newer("1.9"))throw new AssertionError();
        for(String key:new String[]{"draft","prerelease","digest","url"}){
            JSONObject obj=new JSONObject(json);
            JSONObject file=obj.getJSONArray("assets").getJSONObject(0);
            if(key.equals("digest"))file.put(key,"sha256:invalid");
            else if(key.equals("url"))file.put("browser_download_url","https://example.com/other.apk");
            else obj.put(key,true);
            try{new GitRelease(obj.toString());throw new AssertionError(key);}catch(IOException expected){}
        }
        File temp=File.createTempFile("update-check",".apk");
        try{
            try(InputStream src=new FileInputStream(args[1])){release.copy(src,temp,n->{});}
            try{release.copy(new ByteArrayInputStream(new byte[50]),temp,n->{});throw new AssertionError();}
            catch(SecurityException expected){}
            GitRelease invalid=new GitRelease(json.replace(release.sha,"0".repeat(64)));
            try(InputStream src=new FileInputStream(args[1])){
                invalid.copy(src,temp,n->{});throw new AssertionError();
            }catch(SecurityException expected){}
            System.out.println("PASS versions, asset allowlist, stable release, APK size and hash, corrupt and truncated files");
        }finally{temp.delete();}
    }
}

package cn.linksave;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

final class Preview {
    static final ExecutorService pool=Executors.newFixedThreadPool(3);
    static final String UA="Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    static Bitmap load(JSONObject item) {
        JSONArray links=item.optJSONArray("previews");
        String ref=item.optString("ref","");
        for(int i=0;links!=null&&i<links.length();i++) {
            try {
                Bitmap b=image(links.getString(i),ref);
                if(b!=null)return b;
            } catch(Exception ignored){}
        }
        JSONArray videos=item.optJSONArray("urls");
        if(!"image".equals(item.optString("kind"))&&videos!=null&&videos.length()>0){
            MediaMetadataRetriever decoder=new MediaMetadataRetriever();
            try{
                Map<String,String> headers=new HashMap<>();
                headers.put("User-Agent",UA);
                if(!ref.isEmpty())headers.put("Referer",ref);
                decoder.setDataSource(videos.getString(0),headers);
                return decoder.getScaledFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,420,420);
            }catch(Exception ignored){}finally{try{decoder.release();}catch(Exception ignored){}}
        }
        return null;
    }
    static Bitmap image(String address,String ref)throws IOException {
        if(!address.startsWith("https://"))return null;
        HttpURLConnection con=(HttpURLConnection)new URL(address).openConnection();
        con.setConnectTimeout(7500);con.setReadTimeout(10000);con.setUseCaches(false);
        con.setRequestProperty("User-Agent",UA);
        if(!ref.isEmpty())con.setRequestProperty("Referer",ref);
        final int limit=10*1024*1024;
        try{
            if(con.getResponseCode()!=200||con.getContentLengthLong()>limit)return null;
            try(InputStream in=new BufferedInputStream(con.getInputStream());
                ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[16384];
                int n;
                while((n=in.read(buf))!=-1){
                    if(out.size()+n>limit)return null;
                    out.write(buf,0,n);
                }
                byte[] data=out.toByteArray();
                BitmapFactory.Options opt=new BitmapFactory.Options();
                opt.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(data,0,data.length,opt);
                opt.inSampleSize=1;
                while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>640)opt.inSampleSize*=2;
                opt.inJustDecodeBounds=false;
                return BitmapFactory.decodeByteArray(data,0,data.length,opt);
            }
        }finally{con.disconnect();}
    }
}

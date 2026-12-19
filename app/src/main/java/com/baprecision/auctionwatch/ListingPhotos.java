package com.baprecision.auctionwatch;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import java.io.*;
import java.net.*;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

/** On-demand public photo downloads; no browser pages, cookies, or account credentials. */
final class ListingPhotos {
    private static final int MAX_BYTES=6*1024*1024,MAX_SIDE=1024;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ThreadPoolExecutor IO=new ThreadPoolExecutor(3,3,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(48),r->{
        Thread t=new Thread(r,"AuctionPhoto");t.setDaemon(true);return t;
    });
    private static final LruCache<String,Bitmap> CACHE=new LruCache<String,Bitmap>(20*1024){
        @Override protected int sizeOf(String key,Bitmap b){return Math.max(1,b.getByteCount()/1024);}
    };
    private static final LruCache<String,Long> FAILED=new LruCache<>(256);
    private static final Map<String,List<Target>> PENDING=new HashMap<>();
    private static final class Target {
        final WeakReference<ImageView> image;
        final WeakReference<TextView> status;
        Target(ImageView v,TextView t){image=new WeakReference<>(v);status=new WeakReference<>(t);}
    }

    static void load(String url,ImageView view,TextView status){
        view.setTag(url);
        if(!Store.safeImage(url)){status.setText("Photo not available");return;}
        Bitmap cached=CACHE.get(url);
        if(cached!=null){apply(new Target(view,status),url,cached);return;}
        Long failure=FAILED.get(url);
        if(failure!=null&&System.currentTimeMillis()-failure<3*60*1000){status.setText("Photo unavailable");return;}
        status.setText("Loading photo…");
        boolean start=false;
        synchronized(PENDING){
            List<Target> targets=PENDING.get(url);
            if(targets==null){targets=new ArrayList<>();PENDING.put(url,targets);start=true;}
            targets.removeIf(t->{ImageView target=t.image.get();return target==null||target==view||!url.equals(target.getTag());});
            targets.add(new Target(view,status));
        }
        if(!start)return;
        try{
            IO.execute(()->{
                Bitmap bitmap=null;
                try{bitmap=download(url);}catch(Exception ignored){}
                if(bitmap!=null)CACHE.put(url,bitmap);else FAILED.put(url,System.currentTimeMillis());
                final Bitmap result=bitmap;
                MAIN.post(()->{
                    List<Target> targets;
                    synchronized(PENDING){targets=PENDING.remove(url);}
                    if(targets!=null)for(Target t:targets)apply(t,url,result);
                });
            });
        }catch(RejectedExecutionException e){
            List<Target> targets;
            synchronized(PENDING){targets=PENDING.remove(url);}
            if(targets!=null)for(Target t:targets)apply(t,url,null);
        }
    }
    private static void apply(Target t,String url,Bitmap bitmap){
        ImageView v=t.image.get();TextView status=t.status.get();
        if(v==null||!url.equals(v.getTag()))return;
        if(bitmap!=null){v.setImageBitmap(bitmap);if(status!=null)status.setVisibility(View.GONE);}
        else if(status!=null){status.setVisibility(View.VISIBLE);status.setText("Photo unavailable");}
    }
    private static boolean publicAddress(InetAddress address){
        if(address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()||address.isSiteLocalAddress()||address.isMulticastAddress())return false;
        byte[] b=address.getAddress();
        if(b.length==4){
            int a=b[0]&255,c=b[1]&255,d=b[2]&255;
            if(a==0||a==10||a==127||a>=224||a==169&&c==254||a==172&&c>=16&&c<=31||a==192&&c==168
               ||a==100&&c>=64&&c<=127||a==198&&(c==18||c==19)||a==192&&c==0||a==198&&c==51&&d==100||a==203&&c==0&&d==113)return false;
        }else if(b.length==16){
            int a=b[0]&255,c=b[1]&255;
            if((a&0xfe)==0xfc||(a==0xfe&&(c&0xc0)==0x80)||a==0xff)return false;
        }else return false;
        return true;
    }
    private static Bitmap download(String original)throws Exception{
        String raw=original;
        for(int redirect=0;redirect<=3;redirect++){
            if(!Store.safeImage(raw))return null;
            URL url=new URL(raw);
            for(InetAddress a:InetAddress.getAllByName(url.getHost()))if(!publicAddress(a))return null;
            HttpsURLConnection con=(HttpsURLConnection)url.openConnection();
            con.setInstanceFollowRedirects(false);con.setConnectTimeout(8000);con.setReadTimeout(10000);
            con.setRequestProperty("Accept","image/webp,image/png,image/jpeg,image/*");
            con.setRequestProperty("User-Agent","AuctionSearchWatch/1.4.2");
            con.setUseCaches(true);
            try{
                int code=con.getResponseCode();
                if(code>=300&&code<400){
                    String next=con.getHeaderField("Location");if(next==null)return null;
                    raw=new URL(url,next).toExternalForm();continue;
                }
                if(code!=200)return null;
                String type=con.getContentType();
                if(type!=null&&!type.toLowerCase(Locale.ROOT).startsWith("image/")&&!type.toLowerCase(Locale.ROOT).startsWith("application/octet-stream"))return null;
                long len=con.getContentLengthLong();if(len>MAX_BYTES)return null;
                try(InputStream in=con.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] buffer=new byte[8192];int n,total=0;
                    while((n=in.read(buffer))!=-1){total+=n;if(total>MAX_BYTES)return null;out.write(buffer,0,n);}
                    byte[] bytes=out.toByteArray();
                    BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
                    BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                    if(opt.outWidth<32||opt.outHeight<32||(long)opt.outWidth*opt.outHeight>60_000_000L)return null;
                    int sample=1;while(Math.max(opt.outWidth,opt.outHeight)/sample>MAX_SIDE)sample*=2;
                    opt.inJustDecodeBounds=false;opt.inSampleSize=sample;
                    return BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                }
            }finally{con.disconnect();}
        }
        return null;
    }
}

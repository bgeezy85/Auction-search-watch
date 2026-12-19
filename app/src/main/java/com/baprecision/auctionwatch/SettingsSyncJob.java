package com.baprecision.auctionwatch;
import android.app.job.*;
import android.content.*;
import android.os.*;
import org.json.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

public final class SettingsSyncJob extends JobService {
    private static final int ID=194203;
    private static final AtomicBoolean BUSY=new AtomicBoolean();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    static String endpoint(String raw)throws Exception{
        URI u=new URI(raw.trim());
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getRawQuery()!=null||u.getRawFragment()!=null)throw new IOException("Enter an HTTPS sync server URL.");
        String path=u.getRawPath()==null?"":u.getRawPath().replaceAll("/+$","");
        return new URI("https",u.getRawAuthority(),path+"/v1/sync",null,null).toString();
    }
    static void schedule(Context c){
        JobScheduler jobs=c.getSystemService(JobScheduler.class);if(jobs==null)return;
        if(!Store.prefs(c).getBoolean("syncEnabled",false)){jobs.cancel(ID);return;}
        if(jobs.getPendingJob(ID)==null)jobs.schedule(new JobInfo.Builder(ID,new ComponentName(c,SettingsSyncJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15*60*1000L).setPersisted(true).build());
    }
    static void now(Context c){sync(c.getApplicationContext(),()->{});}
    private static void sync(Context c,Runnable finished){
        SharedPreferences p=Store.prefs(c);
        if(!p.getBoolean("syncEnabled",false)||CheckJob.running||!BUSY.compareAndSet(false,true)){MAIN.post(finished);return;}
        new Thread(()->{
            try{
                String url=p.getString("syncUrl",""),token=p.getString("syncToken","");
                if(token.length()<32)throw new IOException("Enter the server's private sync token.");
                JSONObject initial=SyncProfile.exportProfile(c);
                JSONObject settings=initial.getJSONObject("settings");String signature=settings.toString();
                JSONObject payload=new JSONObject();payload.put("profile",initial);payload.put("publishSettings",p.contains("syncSignature")&&!signature.equals(p.getString("syncSignature","")));
                HttpsURLConnection connection=(HttpsURLConnection)new URL(endpoint(url)).openConnection();
                String body;
                try{
                    connection.setConnectTimeout(12000);connection.setReadTimeout(12000);connection.setInstanceFollowRedirects(false);
                    connection.setRequestMethod("POST");connection.setRequestProperty("Content-Type","application/json");connection.setRequestProperty("Authorization","Bearer "+token);connection.setUseCaches(false);connection.setDoOutput(true);
                    byte[] bytes=payload.toString().getBytes(StandardCharsets.UTF_8);connection.setFixedLengthStreamingMode(bytes.length);
                    try(OutputStream out=connection.getOutputStream()){out.write(bytes);}
                    int status=connection.getResponseCode();if(status!=200)throw new IOException("Sync server returned HTTP "+status+".");
                    try(InputStream in=connection.getInputStream()){body=SyncProfile.readText(in);}
                }finally{connection.disconnect();}
                SyncProfile.Profile remote=SyncProfile.read(c,new JSONObject(body).getJSONObject("profile").toString());
                MAIN.post(()->{
                    try{
                        if(!p.getBoolean("syncEnabled",false)||!url.equals(p.getString("syncUrl",""))||!token.equals(p.getString("syncToken","")))return;
                        if(CheckJob.running||!signature.equals(SyncProfile.exportProfile(c).optJSONObject("settings").toString()))throw new IOException("Local changes pending; will retry.");
                        SyncProfile.merge(c,remote);
                        p.edit().putString("syncSignature",SyncProfile.exportProfile(c).optJSONObject("settings").toString()).putString("syncStatus","Synced "+java.text.DateFormat.getDateTimeInstance().format(new java.util.Date())).apply();
                    }catch(Exception e){p.edit().putString("syncStatus","Sync pending. Will retry.").apply();}
                    finally{BUSY.set(false);finished.run();}
                });
            }catch(Exception e){
                MAIN.post(()->{if(p.getBoolean("syncEnabled",false))p.edit().putString("syncStatus","Sync pending: "+(e.getMessage()==null?"Server unavailable":e.getMessage())).apply();BUSY.set(false);finished.run();});
            }
        },"settings-sync").start();
    }
    @Override public boolean onStartJob(JobParameters params){sync(getApplicationContext(),()->jobFinished(params,false));return true;}
    @Override public boolean onStopJob(JobParameters params){return true;}
}

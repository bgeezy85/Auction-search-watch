package com.baprecision.auctionwatch;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.webkit.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class CheckJob extends JobService {
    static final int JOB=4170;
    static volatile boolean running=false;
    static final String CHANNEL="auction_matches";
    Handler handler; WebView web; JobParameters params;
    android.content.SharedPreferences p;
    String script,activeId,expectedSite,previous="",last="";
    long deadline,started; int stable,page,processed; boolean partial,stopped;
    LinkedHashMap<String,JSONObject> found;
    static void reportSchedulerError(Context c,String message){
        android.util.Log.w("AuctionSearchWatch",message);
        Store.prefs(c).edit().putString("jobError",message).apply();
    }
    static boolean schedule(Context c,long delay,boolean replace){
        try{
            JobScheduler js=c.getSystemService(JobScheduler.class);
            if(js==null){reportSchedulerError(c,"Android job scheduler is unavailable.");return false;}
            if(!replace&&js.getPendingJob(JOB)!=null)return true;
            if(js.schedule(new JobInfo.Builder(JOB,new ComponentName(c,CheckJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setMinimumLatency(delay).build())!=JobScheduler.RESULT_SUCCESS){
                reportSchedulerError(c,"Android could not queue the background check. Try Check now later.");return false;
            }
            Store.prefs(c).edit().remove("jobError").apply();
            return true;
        }catch(RuntimeException ex){
            android.util.Log.e("AuctionSearchWatch","Could not schedule auction check",ex);
            reportSchedulerError(c,"Background check unavailable ("+ex.getClass().getSimpleName()+"). You can still use saved searches.");
            return false;
        }
    }
    static void cancel(Context c){
        try{JobScheduler js=c.getSystemService(JobScheduler.class);if(js!=null)js.cancel(JOB);}
        catch(RuntimeException ex){android.util.Log.w("AuctionSearchWatch","Unable to cancel job",ex);}
        Store.prefs(c).edit().remove("jobError").apply();
    }
    static void ensure(Context c){
        android.content.SharedPreferences p=Store.prefs(c);
        boolean queued=Store.array(p,"queue").length()>0, enabled=p.getBoolean("automatic",true)&&Store.enabledIds(Store.array(p,"searches")).length()>0;
        if(!running&&(queued||enabled))schedule(c,0,false);
    }
    static void checkNow(Context c){
        android.content.SharedPreferences p=Store.prefs(c);
        Store.put(p,"queue",Store.enabledIds(Store.array(p,"searches")));
        if(!running&&Store.array(p,"queue").length()>0)schedule(c,0,true);
    }
    static void createChannel(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(nm!=null)nm.createNotificationChannel(new NotificationChannel(CHANNEL,"New auction matches",NotificationManager.IMPORTANCE_DEFAULT));
    }
    @Override public boolean onStartJob(JobParameters job){
        params=job;p=Store.prefs(this);handler=new Handler(Looper.getMainLooper());stopped=false;running=true;processed=0;started=System.currentTimeMillis();
        try(InputStream in=getAssets().open("snapshot.js");ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[4096];int n;while((n=in.read(b))>0)out.write(b,0,n);script=new String(out.toByteArray(),StandardCharsets.UTF_8);
        }catch(Exception e){running=false;return false;}
        if(Store.array(p,"queue").length()==0&&p.getBoolean("automatic",true))Store.put(p,"queue",Store.enabledIds(Store.array(p,"searches")));
        if(Store.array(p,"queue").length()==0){running=false;handler.post(()->scheduleNext());return false;}
        try{
            web=new WebView(this);WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
            web.setWebViewClient(new WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return r.isForMainFrame()&&(!"https".equals(r.getUrl().getScheme())||Store.search(r.getUrl().toString(),"")==null);}
            });
            handler.post(this::next);
            return true;
        }catch(Exception e){cleanup();reportSchedulerError(this,"Android WebView could not start. Update Android System WebView and try again.");handler.post(()->scheduleNext());return false;}
    }
    void next(){
        if(stopped)return;
        JSONArray q=Store.array(p,"queue");
        if(q.length()==0||processed>=8||System.currentTimeMillis()-started>90000){finish();return;}
        activeId=q.optString(0);JSONObject target=Store.find(Store.array(p,"searches"),activeId);
        if(target==null||target.optBoolean("paused")||Store.search(target.optString("url"),"")==null){Store.put(p,"queue",Store.without(q,activeId));handler.post(this::next);return;}
        page=1;partial=false;found=new LinkedHashMap<>();previous="";last="";stable=0;deadline=System.currentTimeMillis()+26000;
        expectedSite=Store.site(target.optString("url"));web.loadUrl(target.optString("url"));handler.postDelayed(this::poll,2500);
    }
    void poll(){
        if(stopped)return;
        if(System.currentTimeMillis()>deadline){complete("Page did not load or results could not be read.");return;}
        if(web.getUrl()==null||!expectedSite.equals(Store.site(web.getUrl()))){handler.postDelayed(this::poll,1000);return;}
        web.evaluateJavascript(script,value->{
            if(stopped)return;
            try{
                JSONObject data=new JSONObject(value);
                if(data.has("error")&&System.currentTimeMillis()+10000>deadline){complete(data.optString("error"));return;}
                if(data.optBoolean("ready")){
                    JSONArray rows=data.optJSONArray("items");
                    StringBuilder sign=new StringBuilder();
                    if(rows!=null)for(int i=0;i<rows.length();i++)sign.append(rows.optJSONObject(i).optString("id")).append(",");
                    String sig=sign.toString();
                    if(page==1||!sig.equals(previous)){
                        if(sig.equals(last))stable++;else{last=sig;stable=1;}
                        if(stable>=2){
                            previous=sig;
                            if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject item=rows.optJSONObject(i);if(item!=null&&expectedSite.equals(Store.site(item.optString("url")))&&Store.safeListing(item.optString("url"),item.optString("title")))found.put(item.optString("id"),item);}
                            if(data.optBoolean("hasNext")&&page<3){
                                page++;stable=0;last="";deadline=System.currentTimeMillis()+23000;
                                web.evaluateJavascript("(function(){const b=document.querySelector('nav[aria-label=\"Go to page\"] button[aria-label=\"Next\"],button[aria-label=\"Next page\"]');if(!b||b.disabled)return false;b.click();return true;})()",result->{if(stopped)return;if("true".equals(result))handler.postDelayed(this::poll,1800);else{partial=true;complete(null);}});
                                return;
                            }
                            partial=data.optBoolean("hasNext");complete(null);return;
                        }
                    }
                }
            }catch(Exception ignored){}
            handler.postDelayed(this::poll,1000);
        });
    }
    void complete(String error){
        if(stopped)return;
        JSONArray list=Store.array(p,"searches");JSONObject item=Store.find(list,activeId);
        if(item!=null){
            Store.field(item,"lastAttempt",System.currentTimeMillis());
            if(error==null){
                JSONArray fresh=Store.compare(item,found.values());
                Store.field(item,"lastChecked",System.currentTimeMillis());Store.field(item,"lastCount",found.size());Store.field(item,"partial",partial);item.remove("error");
                if(fresh.length()>0&&p.getBoolean("notifications",true)){try{alert(item,fresh);}catch(RuntimeException ex){android.util.Log.w("AuctionSearchWatch","Unable to post notification",ex);}}
            }else Store.field(item,"error",error);
            Store.put(p,"searches",list);
        }
        Store.put(p,"queue",Store.without(Store.array(p,"queue"),activeId));processed++;
        handler.postDelayed(this::next,1800);
    }
    void alert(JSONObject item,JSONArray fresh){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        createChannel(this);NotificationManager nm=getSystemService(NotificationManager.class);if(nm==null||!nm.areNotificationsEnabled())return;
        Intent intent=new Intent(this,MainActivity.class);
        PendingIntent pi=PendingIntent.getActivity(this,item.optString("id").hashCode(),intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        String content=item.optString("name")+": "+fresh.optJSONObject(0).optString("title")+(fresh.optJSONObject(0).optString("house").isEmpty()?"":" · "+fresh.optJSONObject(0).optString("house"))+(fresh.optJSONObject(0).optString("location").isEmpty()?"":" · "+fresh.optJSONObject(0).optString("location"));
        Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_watch).setContentTitle(fresh.length()+" new "+Store.site(item.optString("url"))+" match"+(fresh.length()==1?"":"es")).setContentText(content).setStyle(new Notification.BigTextStyle().bigText(content)).setContentIntent(pi).setAutoCancel(true).build();
        nm.notify(item.optString("id").hashCode(),n);
    }
    void scheduleNext(){
        if(Store.array(p,"queue").length()>0)schedule(this,60000,true);
        else if(p.getBoolean("automatic",true)&&Store.enabledIds(Store.array(p,"searches")).length()>0)schedule(this,p.getInt("interval",30)*60000L,true);
    }
    void cleanup(){
        stopped=true;if(handler!=null)handler.removeCallbacksAndMessages(null);
        if(web!=null){web.stopLoading();web.destroy();web=null;}running=false;
    }
    void finish(){cleanup();jobFinished(params,false);scheduleNext();}
    @Override public boolean onStopJob(JobParameters p){cleanup();return true;}
}

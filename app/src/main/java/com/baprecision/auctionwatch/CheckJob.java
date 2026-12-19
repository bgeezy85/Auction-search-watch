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
    static final String CHANNEL="auction_matches";
    static volatile boolean running=false;
    private static Runner active;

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
                reportSchedulerError(c,"Android could not queue the background check. Use Check now in the app.");return false;
            }
            Store.prefs(c).edit().remove("jobError").apply();return true;
        }catch(RuntimeException ex){reportSchedulerError(c,"Background scheduling unavailable ("+ex.getClass().getSimpleName()+"). Use Check now in the app.");return false;}
    }
    static void cancel(Context c){
        try{JobScheduler js=c.getSystemService(JobScheduler.class);if(js!=null)js.cancel(JOB);}
        catch(RuntimeException ex){android.util.Log.w("AuctionSearchWatch","Unable to cancel job",ex);}
        Store.prefs(c).edit().remove("jobError").apply();
    }
    static void ensure(Context c){
        SharedPreferences p=Store.prefs(c);
        if(running)return;
        if(Store.array(p,"queue").length()>0){startNow(c);return;}
        if(p.getBoolean("automatic",true)&&Store.enabledIds(Store.array(p,"searches")).length()>0)
            schedule(c,0,false);
    }
    static void checkNow(Context c){
        SharedPreferences p=Store.prefs(c);
        ArrayList<String> ids=new ArrayList<>();
        JSONArray a=Store.enabledIds(Store.array(p,"searches"));
        for(int i=0;i<a.length();i++)ids.add(a.optString(i));
        Store.put(p,"queue",Store.addQueue(Store.array(p,"queue"),ids));
        startNow(c);
    }
    // Manual checks start immediately in the app process, not through JobScheduler.
    // The persistent background job can take ownership if the app leaves the foreground.
    static void startNow(Context c){
        Context context=c.getApplicationContext();
        if(running||Store.array(Store.prefs(context),"queue").length()==0)return;
        Runner r=new Runner(context,true);active=r;running=true;
        schedule(context,60000,true);
        r.handler.post(r::start);
    }
    static void createChannel(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(nm!=null)nm.createNotificationChannel(new NotificationChannel(CHANNEL,"New auction matches",NotificationManager.IMPORTANCE_DEFAULT));
    }
    @Override public boolean onStartJob(JobParameters job){
        if(active!=null){
            if(active.owner==null){active.owner=this;active.params=job;return true;}
            return false;
        }
        SharedPreferences p=Store.prefs(this);
        if(Store.array(p,"queue").length()==0&&p.getBoolean("automatic",true))
            Store.put(p,"queue",Store.enabledIds(Store.array(p,"searches")));
        if(Store.array(p,"queue").length()==0)return false;
        Runner r=new Runner(getApplicationContext(),false);
        r.owner=this;r.params=job;active=r;running=true;r.handler.post(r::start);return true;
    }
    @Override public boolean onStopJob(JobParameters job){
        Runner r=active;
        if(r!=null&&r.owner==this){r.cleanup();return Store.array(Store.prefs(this),"queue").length()>0;}
        return false;
    }

    private static final class Runner {
        final Context c;
        final SharedPreferences p;
        final boolean direct;
        final Handler handler=new Handler(Looper.getMainLooper());
        final HashMap<String,Integer> retries=new HashMap<>();
        final Set<String> pageSignatures=new HashSet<>();
        CheckJob owner;
        JobParameters params;
        WebView web;
        String script,activeId="",targetUrl="",expectedSite="",previous="",last="",waitingReason="";
        long deadline,started;
        int stable,page,processed;
        boolean stopped,loading,mainPageFinished;
        
        LinkedHashMap<String,JSONObject> found;

        Runner(Context context,boolean immediate){c=context;p=Store.prefs(c);direct=immediate;}
        void progress(String status){
            p.edit().putString("activeId",activeId).putString("activeProgress",status).apply();
        }
        void start(){
            if(stopped)return;
            started=System.currentTimeMillis();
            try(InputStream in=c.getAssets().open("snapshot.js");ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[4096];int n;while((n=in.read(b))>0)out.write(b,0,n);
                script=new String(out.toByteArray(),StandardCharsets.UTF_8);
                web=new WebView(c);
                // Supply a normal viewport even though this WebView is never displayed.
                android.util.DisplayMetrics dm=c.getResources().getDisplayMetrics();
                int width=Math.max(1,dm.widthPixels),height=Math.max(1,dm.heightPixels);
                web.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,android.view.View.MeasureSpec.EXACTLY),
                        android.view.View.MeasureSpec.makeMeasureSpec(height,android.view.View.MeasureSpec.EXACTLY));
                web.layout(0,0,width,height);
                p.edit().remove("scannerError").apply();
                WebSettings settings=web.getSettings();
                settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);
                settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
                settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
                CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
                web.setWebViewClient(new WebViewClient(){
                    @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                        if(!r.isForMainFrame())return false;
                        String url=r.getUrl().toString();
                        boolean blocked=!Store.sameSearch(targetUrl,url);
                        if(blocked&&loading&&!activeId.isEmpty())handler.post(()->failIfCurrent("The site redirected away from the public search. Open the search to check access.",false));
                        return blocked;
                    }
                    @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){
                        if(!stopped&&Store.sameSearch(targetUrl,url)){loading=true;mainPageFinished=false;}
                    }
                    @Override public void onPageCommitVisible(WebView v,String url){
                        if(!stopped&&Store.sameSearch(targetUrl,url)){loading=false;mainPageFinished=true;}
                    }
                    @Override public void onPageFinished(WebView v,String url){
                        if(!stopped&&Store.sameSearch(targetUrl,url)){loading=false;mainPageFinished=true;}
                    }
                    @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){
                        if(!stopped&&r.isForMainFrame()&&Store.sameSearch(targetUrl,r.getUrl().toString()))
                            handler.post(()->failIfCurrent("Network error while loading the search.",true));
                    }
                    @Override public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse e){
                        if(stopped||!r.isForMainFrame()||!Store.sameSearch(targetUrl,r.getUrl().toString()))return;
                        int code=e.getStatusCode();
                        handler.post(()->failIfCurrent(code==429?"Website rate limit reached; check later.":code==401||code==403?"Website requires access or denied this search.":"Website returned HTTP "+code+".",code>=500));
                    }
                    @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){
                        if(!stopped){p.edit().putString("scannerError","Android WebView stopped unexpectedly. Try Check now again.").apply();finish();}
                        return true;
                    }
                });
                handler.post(this::next);
            }catch(Exception e){p.edit().putString("scannerError","Could not start Android WebView. Please update Android System WebView.").apply();finish();}
        }
        boolean stillQueued(){
            JSONObject x=Store.find(Store.array(p,"searches"),activeId);
            JSONArray q=Store.array(p,"queue");
            if(x==null||x.optBoolean("paused"))return false;
            for(int i=0;i<q.length();i++)if(activeId.equals(q.optString(i)))return true;
            return false;
        }
        void next(){
            if(stopped)return;
            JSONArray q=Store.array(p,"queue");
            if(q.length()==0||(!direct&&(processed>=8||(processed>0&&System.currentTimeMillis()-started>90000)))){finish();return;}
            activeId=q.optString(0);JSONObject x=Store.find(Store.array(p,"searches"),activeId);
            targetUrl=x==null?"":x.optString("url");
            if(x==null||x.optBoolean("paused")||Store.search(targetUrl,"")==null){Store.put(p,"queue",Store.without(q,activeId));handler.post(this::next);return;}
            page=1;found=new LinkedHashMap<>();pageSignatures.clear();previous="";last="";stable=0;waitingReason="Waiting for public results";loading=true;mainPageFinished=false;
            expectedSite=Store.site(targetUrl);deadline=System.currentTimeMillis()+60000;
            progress("Loading page 1");
            web.loadUrl(targetUrl);
            handler.postDelayed(this::poll,2000);
        }
        void failIfCurrent(String error,boolean retry){
            if(!stopped&&!activeId.isEmpty()&&found!=null)complete(error,retry);
        }
        void poll(){
            if(stopped||activeId.isEmpty()||found==null)return;
            if(!stillQueued()){skip();return;}
            if(System.currentTimeMillis()>deadline){
                complete("Page "+page+" incomplete: "+waitingReason+".",true);return;
            }
            if(!mainPageFinished||loading||web.getUrl()==null||!Store.sameSearch(targetUrl,web.getUrl())){
                handler.postDelayed(this::poll,1200);return;
            }
            final String id=activeId;final int currentPage=page;
            web.evaluateJavascript(script,value->{
                if(stopped||!id.equals(activeId)||page!=currentPage||found==null)return;
                try{
                    Object parsed=new JSONTokener(value).nextValue();
                    JSONObject data=parsed instanceof JSONObject?(JSONObject)parsed:parsed instanceof String?new JSONObject((String)parsed):null;
                    if(data!=null){
                        if(data.has("error")){complete(data.optString("error"),data.optBoolean("retryable",false));return;}
                        waitingReason=data.optString("reason","Waiting for results");
                        if(data.optBoolean("ready")){
                            JSONArray rows=data.optJSONArray("items");
                            StringBuilder sign=new StringBuilder();
                            if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject item=rows.optJSONObject(i);if(item!=null)sign.append(item.optString("id")).append(",");}
                            String sig=sign.toString();
                            if(page==1||!sig.equals(previous)){
                                if(sig.equals(last))stable++;else{last=sig;stable=1;}
                                if(stable>=3){
                                    if(!pageSignatures.add(sig)){complete("Pagination repeated a previously read page; scan incomplete.",false);return;}
                                    previous=sig;
                                    if(rows!=null)for(int i=0;i<rows.length();i++){
                                        JSONObject item=rows.optJSONObject(i);
                                        if(item!=null&&expectedSite.equals(Store.site(item.optString("url")))&&Store.safeListing(item.optString("url"),item.optString("title")))found.put(item.optString("id"),item);
                                    }
                                    progress("Page "+page+" read · "+found.size()+" matches");
                                    if(data.optBoolean("hasNext")){
                                        advance();return;
                                    }
                                    if(data.optBoolean("moreExpected")){complete("The result count indicates more pages, but the Next control is unavailable. Scan incomplete.",true);return;}
                                    complete(null,false);return;
                                }
                            }else waitingReason="Waiting for the next page to change";
                        }else stable=0;
                    }
                }catch(Exception e){waitingReason="Results could not yet be interpreted";}
                handler.postDelayed(this::poll,1200);
            });
        }
        void advance(){
            final String id=activeId;final int oldPage=page;
            // No page-count cap. Use only the site's ordinary Next button, sequentially.
            handler.postDelayed(()->{
                if(stopped||!id.equals(activeId)||page!=oldPage||found==null)return;
                if(!stillQueued()){skip();return;}
                web.evaluateJavascript("(function(){const b=document.querySelector('nav[aria-label=\\\"Go to page\\\"] button[aria-label=\\\"Next\\\"],nav[aria-label=\\\"Pagination\\\"] button[aria-label=\\\"Next page\\\"],button[aria-label=\\\"Next page\\\"],nav[aria-label*=\\\"pagination\\\" i] button[aria-label=\\\"Next\\\"]');if(!b||b.disabled||b.getAttribute('aria-disabled')==='true')return false;b.click();return true;})()",result->{
                    if(stopped||!id.equals(activeId)||page!=oldPage||found==null)return;
                    if("false".equals(result)){complete("Next page could not be opened. Scan incomplete.",true);return;}
                    page++;stable=0;last="";waitingReason="Waiting for the next page";deadline=System.currentTimeMillis()+60000;
                    progress("Loading page "+page+" · "+found.size()+" matches so far");
                    handler.postDelayed(this::poll,2000);
                });
            },2000);
        }
        void skip(){
            if(web!=null)web.stopLoading();
            Store.put(p,"queue",Store.without(Store.array(p,"queue"),activeId));
            activeId="";found=null;progress("");handler.postDelayed(this::next,1500);
        }
        void complete(String error,boolean retryable){
            if(stopped||found==null||activeId.isEmpty())return;
            if(!stillQueued()){skip();return;}
            String id=activeId;JSONArray list=Store.array(p,"searches");JSONObject item=Store.find(list,id);
            JSONArray queue=Store.without(Store.array(p,"queue"),id);
            boolean retry=error!=null&&retryable&&retries.getOrDefault(id,0)<1;
            if(retry){retries.put(id,1);queue.put(id);}
            if(item!=null){
                Store.field(item,"lastAttempt",System.currentTimeMillis());
                if(error==null){
                    // A baseline is only initialized after the whole search is read.
                    if(!item.optBoolean("fullScan"))Store.field(item,"initialized",false);
                    JSONArray fresh=Store.compare(item,found.values());
                    fresh=new GeoIndex.Area(c).nearby(fresh);
                    Store.field(item,"lastChecked",System.currentTimeMillis());Store.field(item,"lastCount",found.size());Store.field(item,"lastPages",page);
                    Store.field(item,"fullScan",true);item.remove("partial");item.remove("error");item.remove("retryPending");
                    if(fresh.length()>0&&p.getBoolean("notifications",true)){
                        try{alert(c,item,fresh);}catch(RuntimeException ex){android.util.Log.w("AuctionSearchWatch","Unable to post notification",ex);}
                    }
                }else{
                    Store.field(item,"error",error);Store.field(item,"retryPending",retry);
                }
                Store.put(p,"searches",list);
            }
            activeId="";found=null;progress("");handler.removeCallbacksAndMessages(null);
            if(web!=null)web.stopLoading();
            Store.put(p,"queue",queue);processed++;
            handler.postDelayed(this::next,retry?4000:2000);
        }
        void finish(){
            CheckJob service=owner;JobParameters job=params;
            cleanup();
            if(service!=null&&job!=null)service.jobFinished(job,false);
            if(Store.array(p,"queue").length()>0)schedule(c,60000,true);
            else if(p.getBoolean("automatic",true)&&Store.enabledIds(Store.array(p,"searches")).length()>0)
                schedule(c,p.getInt("interval",30)*60000L,true);
            else cancel(c);
        }
        void cleanup(){
            stopped=true;handler.removeCallbacksAndMessages(null);
            if(web!=null){try{web.stopLoading();web.destroy();}catch(RuntimeException ignored){}web=null;}
            activeId="";found=null;
            if(active==this){active=null;running=false;}
            progress("");
        }
    }

    static void alert(Context context,JSONObject item,JSONArray fresh){
        if(Build.VERSION.SDK_INT>=33&&context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        createChannel(context);NotificationManager nm=context.getSystemService(NotificationManager.class);if(nm==null||!nm.areNotificationsEnabled())return;
        PendingIntent pi=PendingIntent.getActivity(context,item.optString("id").hashCode(),new Intent(context,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        JSONObject first=fresh.optJSONObject(0);if(first==null)return;
        String content=item.optString("name")+": "+first.optString("title")+(first.optString("house").isEmpty()?"":" · "+first.optString("house"))+(first.optString("location").isEmpty()?"":" · "+first.optString("location"));
        Notification n=new Notification.Builder(context,CHANNEL).setSmallIcon(R.drawable.ic_watch).setContentTitle(fresh.length()+" new "+Store.site(item.optString("url"))+" match"+(fresh.length()==1?"":"es")).setContentText(content).setStyle(new Notification.BigTextStyle().bigText(content)).setContentIntent(pi).setAutoCancel(true).build();
        nm.notify(item.optString("id").hashCode(),n);
    }
}

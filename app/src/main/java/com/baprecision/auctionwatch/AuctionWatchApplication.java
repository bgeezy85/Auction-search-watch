package com.baprecision.auctionwatch;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.provider.Settings;

/** Foreground-only, informational Wi-Fi warning. No scanner or sync changes. */
public final class AuctionWatchApplication extends Application {
    private final ForegroundWifiWarning visit=new ForegroundWifiWarning();
    private AlertDialog warning;
    private Activity owner;

    @Override public void onCreate(){
        super.onCreate();
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks(){
            @Override public void onActivityCreated(Activity a,Bundle state){}
            @Override public void onActivityStarted(Activity a){visit.onStarted();}
            @Override public void onActivityResumed(Activity a){
                if(a.isFinishing()||a.isDestroyed())return;
                if(!visit.shouldWarn(wifiConnected()))return;
                if(warning!=null&&warning.isShowing()&&owner==a)return;
                if(warning!=null)warning.dismiss();
                AlertDialog dialog=new AlertDialog.Builder(a)
                    .setTitle("Wi-Fi not connected")
                    .setMessage("You're not using a Wi-Fi connection. Searches and sync may use mobile data, or may be unavailable if you're offline.")
                    .setPositiveButton("OK",null)
                    .setNeutralButton("Wi-Fi settings",(d,w)->{
                        try{a.startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));}catch(Exception ignored){}
                    }).create();
                owner=a;warning=dialog;
                dialog.setOnDismissListener(d->{if(warning==dialog){warning=null;owner=null;}});
                dialog.show();
            }
            @Override public void onActivityPaused(Activity a){}
            @Override public void onActivityStopped(Activity a){visit.onStopped(a.isChangingConfigurations());}
            @Override public void onActivitySaveInstanceState(Activity a,Bundle state){}
            @Override public void onActivityDestroyed(Activity a){
                if(owner==a&&warning!=null){warning.dismiss();warning=null;owner=null;}
            }
        });
    }

    private boolean wifiConnected(){
        try{
            ConnectivityManager manager=(ConnectivityManager)getSystemService(Context.CONNECTIVITY_SERVICE);
            if(manager==null)return false;
            Network active=manager.getActiveNetwork();
            NetworkCapabilities capabilities=active==null?null:manager.getNetworkCapabilities(active);
            return capabilities!=null&&capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        }catch(Exception ignored){return false;}
    }
}

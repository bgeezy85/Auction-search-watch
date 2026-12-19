package com.baprecision.auctionwatch;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.view.View;

final class ThemePalette {
    final boolean dark;
    final int bg,surface,ink,muted,accent,line,header,headerText,selected,photo;
    private ThemePalette(boolean d){
        dark=d;bg=d?0xff111b20:0xfff2f5f6;surface=d?0xff1c2b32:Color.WHITE;
        ink=d?0xffe6eff0:0xff142b31;muted=d?0xffa6b9bf:0xff50666c;
        accent=d?0xff78d5c9:0xff087d71;line=d?0xff34464e:0xffdce5e7;
        header=d?0xff244a54:0xff183c46;headerText=Color.WHITE;selected=0xff087d71;photo=d?0xff17252b:0xffeef2f3;
    }
    static String normalize(String v){return "light".equals(v)||"dark".equals(v)?v:"system";}
    static ThemePalette from(Context c){
        String pref=normalize(Store.prefs(c).getString("theme","system"));
        boolean dark="dark".equals(pref)||("system".equals(pref)&&(c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);
        return new ThemePalette(dark);
    }
    static ThemePalette apply(Activity a){
        ThemePalette p=from(a);
        a.setTheme(p.dark?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
        return p;
    }
    void bars(Activity a){
        a.getWindow().setStatusBarColor(bg);a.getWindow().setNavigationBarColor(bg);
        a.getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
}

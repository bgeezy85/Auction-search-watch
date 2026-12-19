package com.baprecision.auctionwatch;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.util.*;

public final class HiBidActivity extends Activity {
    private int INK,TEAL,BG,SURFACE;private ThemePalette palette;
    private SharedPreferences prefs;
    private LinearLayout root,list;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private TextView text(String value,int size,boolean bold){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(INK);
        if(bold)v.setTypeface(null,Typeface.BOLD);
        v.setPadding(0,dp(3),0,dp(5));return v;
    }
    private Button button(String label,Runnable run){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextColor(TEAL);b.setMinHeight(dp(48));b.setOnClickListener(v->run.run());return b;
    }
    private LinearLayout panel(LinearLayout parent){
        LinearLayout v=column();GradientDrawable bg=new GradientDrawable();bg.setColor(SURFACE);bg.setCornerRadius(dp(12));v.setBackground(bg);
        v.setPadding(dp(16),dp(14),dp(16),dp(14));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);parent.addView(v,p);return v;
    }
    // Only opens user-selected official URLs in the user's regular browser.
    // No automatic navigation, WebView scraping, authentication token read or session reuse.
    private void open(String url){
        if(url==null)return;
        Uri u=Uri.parse(url);String host=u.getHost();
        if(!"https".equals(u.getScheme())||host==null||(!host.equals("hibid.com")&&!host.endsWith(".hibid.com")))return;
        try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception e){Toast.makeText(this,"No browser available",Toast.LENGTH_SHORT).show();}
    }
    @Override protected void onCreate(Bundle b){
        palette=ThemePalette.apply(this);INK=palette.ink;TEAL=palette.accent;BG=palette.bg;SURFACE=palette.surface;super.onCreate(b);prefs=Store.prefs(this);
        palette.bars(this);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        root=column();root.setBackgroundColor(BG);root.setPadding(dp(16),dp(12),dp(16),dp(18));scroll.addView(root);setContentView(scroll);
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets n=i.getInsets(android.view.WindowInsets.Type.systemBars());v.setPadding(dp(16)+n.left,dp(12)+n.top,dp(16)+n.right,dp(18)+n.bottom);return i;});
        root.addView(button("‹ Back to saved searches",this::finish));
        root.addView(text("Saved HiBid searches",25,true));
        LinearLayout help=panel(root);
        help.addView(text("Review on HiBid",18,true));
        help.addView(text("Open any saved search below in your browser. Automatic HiBid result collection is not supported.",14,false));
        if(prefs.getBoolean("radiusEnabled",false))help.addView(text("Your search area: "+prefs.getString("radiusZip","")+" · "+prefs.getInt("radiusMiles",50)+" miles. Apply location filters on HiBid itself.",13,false));
        root.addView(text("Your saved HiBid searches",19,true));list=column();root.addView(list);
        render();
    }
    @Override protected void onResume(){super.onResume();if(list!=null)render();}
    private void render(){
        list.removeAllViews();JSONArray a=Store.array(prefs,"searches");int count=0;
        for(JSONObject x:flatten(a)){
            String url=x.optString("url");
            if(!"HiBid".equals(Store.site(url))||Store.search(url,"")==null)continue;
            LinearLayout card=panel(list);
            card.addView(text(x.optString("name","Saved search"),18,true));
            card.addView(button("Open this search on HiBid",()->open(url)));count++;
        }
        if(count==0)list.addView(text("No HiBid searches saved yet. Add a keyword with HiBid or Both sites on the main screen.",15,false));
    }
    private static List<JSONObject> flatten(JSONArray a){
        ArrayList<JSONObject> rows=new ArrayList<>();
        for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null)rows.add(x);}
        return rows;
    }
}

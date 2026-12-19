package com.baprecision.auctionwatch;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

public class MainActivity extends Activity {
    static final int TEAL=0xff087d71,INK=0xff18383f,BG=0xfff3f6f7;
    android.content.SharedPreferences p; LinearLayout root,list; TextView status,total,areaSummary; Button clearAllNew,disableArea; EditText input,filter; Spinner site;
    Switch auto,notifications; Spinner interval; boolean binding=false;
    final int[] intervals={15,30,60,120,360};
    final android.content.SharedPreferences.OnSharedPreferenceChangeListener listener=(prefs,key)->{
        if("searches".equals(key)||"queue".equals(key)||"jobError".equals(key)||"scannerError".equals(key)||"activeId".equals(key)||"activeProgress".equals(key)||(key!=null&&key.startsWith("radius")))runOnUiThread(this::render);
    };
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    TextView text(String s,int size,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(INK);if(bold)t.setTypeface(null,Typeface.BOLD);return t;}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void pad(View v,int x){v.setPadding(dp(x),dp(x),dp(x),dp(x));}
    void rounded(View v,int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));v.setBackground(d);}
    LinearLayout panel(){LinearLayout x=col();rounded(x,Color.WHITE);pad(x,14);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);root.addView(x,lp);return x;}
    Button button(String name,Runnable run){Button b=new Button(this);b.setText(name);b.setAllCaps(false);b.setTextColor(TEAL);b.setOnClickListener(v->run.run());return b;}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);p=Store.prefs(this);CheckJob.createChannel(this);
        getWindow().setStatusBarColor(0xff123b42);getWindow().setNavigationBarColor(BG);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);root=col();root.setBackgroundColor(BG);pad(root,18);scroll.addView(root);setContentView(scroll);
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets n=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(dp(18),dp(18)+n.top,dp(18),dp(18)+n.bottom);return i;});
        root.addView(text("Auction Search Watch",26,true));root.addView(text("Equip-Bid + HiBid · v1.4.3",14,false));
        LinearLayout add=panel();add.addView(text("Add a saved search",17,true));
        site=new Spinner(this);site.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Both sites","Equip-Bid","HiBid"}));add.addView(site);
        input=new EditText(this);input.setSingleLine(true);input.setHint("Keyword or copied search URL");add.addView(input);
        add.addView(button("Save search",this::add));
        LinearLayout hibidHelp=panel();hibidHelp.addView(text("HiBid saved searches",17,true));
        hibidHelp.addView(text("HiBid searches are saved as browser shortcuts. Use HiBid’s official saved-search email alerts for new matches.",13,false));
        hibidHelp.addView(button("Set up HiBid alerts",this::openHiBidHelp));
        LinearLayout region=panel();region.addView(text("Search area",17,true));
        areaSummary=text("",15,false);region.addView(areaSummary);
        region.addView(button("Set ZIP code and radius",this::editArea));
        disableArea=button("Show all distances",()->{p.edit().putBoolean("radiusEnabled",false).apply();render();});region.addView(disableArea);
        LinearLayout settings=panel();settings.addView(text("Monitoring and alerts",17,true));
        auto=new Switch(this);auto.setText("Automatic Equip-Bid monitoring");auto.setChecked(p.getBoolean("automatic",true));settings.addView(auto);
        notifications=new Switch(this);notifications.setText("Equip-Bid phone notifications");notifications.setChecked(p.getBoolean("notifications",true));settings.addView(notifications);
        interval=new Spinner(this);interval.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Every 15 minutes","Every 30 minutes","Every hour","Every 2 hours","Every 6 hours"}));int chosen=1;for(int i=0;i<intervals.length;i++)if(intervals[i]==p.getInt("interval",30))chosen=i;interval.setSelection(chosen);settings.addView(interval);
        settings.addView(button("Check Equip-Bid now",()->{if(p.getBoolean("equipAccessHold",false)){toast("Equip-Bid denied automated access. Monitoring is paused.");return;} if(CheckJob.rateWait(this)>0){toast("Equip-Bid rate limit: waiting before retrying.");return;}CheckJob.checkNow(this);render();}));
        settings.addView(text("Equip-Bid checks run inside the app. HiBid alerts are managed through HiBid directly.",12,false));
        status=text("",12,false);settings.addView(status);
        auto.setOnCheckedChangeListener((v,val)->{
            p.edit().putBoolean("automatic",val).apply();
            if(val)CheckJob.ensure(this);else {Store.put(p,"queue",new JSONArray());if(!CheckJob.running)CheckJob.cancel(this);}
            render();
        });
        notifications.setOnCheckedChangeListener((v,val)->{
            p.edit().putBoolean("notifications",val).apply();
            if(val)requestNotification();else getSystemService(NotificationManager.class).cancelAll();
        });
        interval.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> x){}
            public void onItemSelected(android.widget.AdapterView<?> x,View v,int pos,long id){
                if(p.getInt("interval",30)!=intervals[pos]){
                    p.edit().putInt("interval",intervals[pos]).apply();
                    if(p.getBoolean("automatic",true)&&!CheckJob.running&&Store.enabledIds(Store.array(p,"searches")).length()>0)CheckJob.schedule(MainActivity.this,intervals[pos]*60000L,true);
                }
            }
        });
        total=text("Saved searches",17,true);root.addView(total);
        clearAllNew=button("Clear all new matches",()->new AlertDialog.Builder(this).setTitle("Clear all new-match indicators?").setMessage("Saved searches and monitoring history will be kept.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->clearAll()).show());root.addView(clearAllNew);
        filter=new EditText(this);filter.setSingleLine(true);filter.setHint("Filter saved searches");root.addView(filter);
        filter.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int a,int b,int c){render();}public void afterTextChanged(android.text.Editable e){}});
        list=col();root.addView(list);render();CheckJob.ensure(this);
        if(p.getBoolean("notifications",true))requestNotification();
    }
    void requestNotification(){if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},20);}
    @Override protected void onResume(){super.onResume();if(p!=null){p.registerOnSharedPreferenceChangeListener(listener);CheckJob.ensure(this);render();}}
    @Override protected void onPause(){if(p!=null)p.unregisterOnSharedPreferenceChangeListener(listener);super.onPause();}
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    void add(){
        List<String> urls=Store.searchUrls(input.getText().toString(),site.getSelectedItem().toString());
        if(urls.isEmpty()){toast("Enter an ordinary-goods keyword or supported item search URL.");return;}
        JSONArray a=Store.array(p,"searches");List<String> ids;
        try{ids=Store.saveGroup(a,urls,Store.name(urls.get(0)));}catch(IllegalArgumentException e){toast(e.getMessage());return;}
        Store.put(p,"searches",a);
        if(!p.getBoolean("equipAccessHold",false))Store.put(p,"queue",Store.automaticQueue(a,Store.addQueue(Store.array(p,"queue"),ids)));
        input.setText("");CheckJob.startNow(this);render();
        toast(urls.size()==2?"Both saved. Equip-Bid monitoring; HiBid official alerts.":Store.automaticAllowed(urls.get(0))?"Saved. A complete Equip-Bid check establishes the baseline.":"HiBid search saved. Tap Set up HiBid alerts to enable email notifications.");
    }
    void openHiBidHelp(){startActivity(new Intent(this,HiBidActivity.class));}
    void open(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){toast("No browser available.");}}
    void modifyGroup(String group,String key,Object value){
        JSONArray list=Store.array(p,"searches");List<JSONObject> members=Store.members(list,group);
        JSONArray queue=Store.array(p,"queue");
        for(JSONObject x:members){Store.field(x,key,value);String id=x.optString("id");if("paused".equals(key)&&Boolean.TRUE.equals(value))queue=Store.without(queue,id);if("unread".equals(key))getSystemService(NotificationManager.class).cancel(id.hashCode());}
        Store.put(p,"searches",list);Store.put(p,"queue",queue);render();
    }
    void clearAll(){
        JSONArray a=Store.array(p,"searches");for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null)Store.field(x,"unread",new JSONArray());}
        Store.put(p,"searches",a);getSystemService(NotificationManager.class).cancelAll();render();toast("New-match indicators cleared.");
    }
    void checkGroup(String group){
        List<String> ids=new ArrayList<>();for(JSONObject x:Store.members(Store.array(p,"searches"),group))if(Store.canMonitor(x))ids.add(x.optString("id"));
        if(p.getBoolean("equipAccessHold",false)){toast("Equip-Bid denied automated access. Monitoring is paused.");return;}
        if(CheckJob.rateWait(this)>0){toast("Equip-Bid rate limit: waiting before retrying.");return;}
        if(ids.isEmpty()){toast("No automatic Equip-Bid search is enabled in this group.");return;}
        Store.put(p,"queue",Store.addQueue(Store.array(p,"queue"),ids));CheckJob.startNow(this);render();toast("Checks started or queued.");
    }
    void delete(String group){
        new AlertDialog.Builder(this).setTitle("Delete search?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
            JSONArray a=Store.array(p,"searches"),b=new JSONArray(),q=Store.array(p,"queue");
            for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x==null)continue;if(group.equals(Store.groupKey(x))){q=Store.without(q,x.optString("id"));getSystemService(NotificationManager.class).cancel(x.optString("id").hashCode());}else b.put(x);}
            Store.put(p,"searches",b);Store.put(p,"queue",q);render();}).show();
    }
    void rename(String group,String name){
        EditText e=new EditText(this);e.setSingleLine(true);e.setText(name);new AlertDialog.Builder(this).setTitle("Rename search").setView(e).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{String n=e.getText().toString().trim();if(!n.isEmpty())modifyGroup(group,"name",n.length()>80?n.substring(0,80):n);}).show();
    }
    void editArea(){
        LinearLayout layout=col();pad(layout,20);
        layout.addView(text("US ZIP code",14,true));
        EditText zip=new EditText(this);zip.setSingleLine(true);zip.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        zip.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(5)});zip.setText(p.getString("radiusZip",""));zip.setHint("5-digit ZIP");layout.addView(zip);
        layout.addView(text("Distance in miles",14,true));
        EditText miles=new EditText(this);miles.setSingleLine(true);miles.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);miles.setText(String.valueOf(p.getInt("radiusMiles",50)));layout.addView(miles);
        TextView hint=text("Filters Equip-Bid results and app notifications by estimated straight-line distance. Set HiBid’s location filter on its website.",13,false);layout.addView(hint);
        TextView attrib=text(GeoIndex.get(this).attribution(),11,false);layout.addView(attrib);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Search radius").setView(layout).setNegativeButton("Cancel",null).setPositiveButton("Apply",null).create();
        dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String code=zip.getText().toString().trim();
            int distance=0;try{distance=Integer.parseInt(miles.getText().toString().trim());}catch(Exception ignored2){}
            if(!code.matches("[0-9]{5}")||GeoIndex.get(this).zip(code)==null){zip.setError("Enter a recognized 5-digit US ZIP code");return;}
            if(distance<1||distance>500){miles.setError("Enter a radius from 1 to 500 miles");return;}
            p.edit().putString("radiusZip",code).putInt("radiusMiles",distance).putBoolean("radiusEnabled",true).apply();
            dialog.dismiss();render();toast("Search area saved.");
        }));dialog.show();
    }
    void matches(String group,boolean latest){
        Intent i=new Intent(this,ResultsActivity.class);i.putExtra("group",group);i.putExtra("newOnly",!latest);startActivity(i);
    }
    void render(){
        if(list==null)return;JSONArray a=Store.array(p,"searches"),q=Store.array(p,"queue");
        GeoIndex.Area area=new GeoIndex.Area(this);
        if(areaSummary!=null)areaSummary.setText(area.description());
        if(disableArea!=null)disableArea.setVisibility(area.enabled?View.VISIBLE:View.GONE);
        LinkedHashMap<String,List<JSONObject>> groups=Store.groups(a);
        total.setText("Saved searches  "+groups.size()+" / 100");
        String activeId=CheckJob.running?p.getString("activeId",""):"";
        String progress=CheckJob.running?p.getString("activeProgress",""):"";
        Set<String> queued=new HashSet<>();for(int i=0;i<q.length();i++)queued.add(q.optString(i));
        status.setText(CheckJob.rateWait(this)>0?"Equip-Bid rate limited — waiting before retrying":p.getBoolean("equipAccessHold",false)?"Equip-Bid access denied — automatic monitoring paused.":p.contains("scannerError")?p.getString("scannerError","Search unavailable"):CheckJob.running?("Checking inside the app · "+q.length()+" site checks remaining"):q.length()>0?(q.length()+" site checks queued · Android will resume when allowed"):p.contains("jobError")?p.getString("jobError","Background check unavailable"):p.getBoolean("automatic",true)?"Automatic checks enabled":"Automatic checks paused");
        boolean anyNew=false;
        for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null&&Store.automaticAllowed(x.optString("url"))&&x.optJSONArray("unread")!=null&&x.optJSONArray("unread").length()>0){anyNew=true;break;}}
        clearAllNew.setEnabled(anyNew);
        String f=filter.getText().toString().toLowerCase(Locale.ROOT);list.removeAllViews();
        for(Map.Entry<String,List<JSONObject>> record:groups.entrySet()){
            String id=record.getKey();List<JSONObject> members=record.getValue();String name=members.get(0).optString("name");
            String siteLabel=members.size()>1?"Equip-Bid + HiBid":Store.site(members.get(0).optString("url"));
            if(!(name+" "+siteLabel).toLowerCase(Locale.ROOT).contains(f))continue;
            boolean hasEquip=members.stream().anyMatch(x->Store.automaticAllowed(x.optString("url")));boolean paused=members.stream().filter(x->Store.automaticAllowed(x.optString("url"))).allMatch(x->x.optBoolean("paused"));
            LinearLayout card=col();rounded(card,Color.WHITE);pad(card,12);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);list.addView(card,lp);
            card.addView(text(name,16,true));card.addView(text(siteLabel,12,true));
            int count=0;
            LinearLayout opens=row();
            for(JSONObject x:members){
                String url=x.optString("url"),website=Store.site(url);String meta=website+(x.optBoolean("paused")?" · Paused":"");
                String searchId=x.optString("id");
                if(!Store.automaticAllowed(url)){
                    card.addView(text("HiBid · Official email alerts / manual search (no automatic baseline)",13,false));
                    card.addView(button("Open saved HiBid search",()->{if(Store.search(url,"")!=null)open(url);}));
                    continue;
                }
                if(p.getBoolean("equipAccessHold",false)||x.optBoolean("accessBlocked"))meta+=" · Access denied; monitoring paused";
                else if(searchId.equals(activeId)&&!progress.isEmpty())meta+=" · "+progress;
                else if(x.optBoolean("paused"))meta+=" · Monitoring paused";
                else if(queued.contains(searchId))meta+=" · "+(x.optBoolean("retryPending")?"Retry queued":"Queued for check");
                else if(x.has("error"))meta+=" · "+(x.optBoolean("fullScan")?"Scan incomplete: ":"Baseline not completed: ")+x.optString("error");
                else if(x.optBoolean("fullScan"))meta+=" · "+(area.enabled?area.nearby(x.optJSONArray("latest")).length()+" nearby of ":"")+x.optInt("lastCount")+" matches · "+x.optInt("lastPages")+" page"+(x.optInt("lastPages")==1?"":"s")+" searched";
                else meta+=" · Awaiting first complete scan";
                card.addView(text(meta,12,false));JSONArray unread=x.optJSONArray("unread");count+=area.nearby(unread).length();
                opens.addView(button(members.size()>1?"Visit "+website:"Visit website",()->{if(Store.search(url,"")!=null)open(url);}));
            }
            if(hasEquip){card.addView(opens);
            LinearLayout buttons=row();card.addView(buttons);Button check=button("Check Equip-Bid",()->checkGroup(id));check.setEnabled(!paused&&!p.getBoolean("equipAccessHold",false)&&CheckJob.rateWait(this)==0);buttons.addView(check);if(count>0)buttons.addView(button(count+" new",()->matches(id,false)));buttons.addView(button("Results",()->matches(id,true)));}
            if(count>0)card.addView(button("Clear new matches",()->{modifyGroup(id,"unread",new JSONArray());toast("New-match indicator cleared.");}));
            LinearLayout actions=row();card.addView(actions);if(hasEquip)actions.addView(button(paused?"Resume":"Pause",()->modifyGroup(id,"paused",!paused)));actions.addView(button("Rename",()->rename(id,name)));actions.addView(button("Delete",()->delete(id)));
        }
    }
}

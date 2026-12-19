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
    int TEAL,INK,BG,SURFACE; ThemePalette palette;
    final LinearLayout[] screens=new LinearLayout[3];final Button[] tabButtons=new Button[3];int activeTab=0;ScrollView homeScroll;int returnScrollY=-1,returnCardOffset;String returnGroup="";boolean scrollRestoreQueued=false;TextView overviewCount,overviewNew,homeStatus,syncStatus;
    final Handler syncHandler=new Handler(Looper.getMainLooper());
    final Runnable syncTicker=new Runnable(){public void run(){SettingsSyncJob.now(MainActivity.this);syncHandler.postDelayed(this,120000);}};
    final Handler renderHandler=new Handler(Looper.getMainLooper());final Runnable renderTask=this::render;
    android.content.SharedPreferences p; LinearLayout root,list; TextView status,total,areaSummary; Button clearAllNew,disableArea; EditText input,filter; 
    Switch auto,notifications; Spinner interval; boolean binding=false,foreground=false,reviewShowing=false;
    final int[] intervals={15,30,60,120,360};
    final android.content.SharedPreferences.OnSharedPreferenceChangeListener listener=(prefs,key)->{
        if("syncStatus".equals(key))runOnUiThread(()->{if(syncStatus!=null)syncStatus.setText(p.getString("syncStatus","Not connected"));if(ThemePalette.from(this).dark!=palette.dark)recreate();});
        if("searches".equals(key)||"queue".equals(key)||"jobError".equals(key)||"scannerError".equals(key)||"activeId".equals(key)||"activeProgress".equals(key)||(key!=null&&key.startsWith("radius")))runOnUiThread(this::scheduleRender);
    };
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    TextView text(String s,int size,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(INK);if(bold)t.setTypeface(null,Typeface.BOLD);return t;}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void pad(View v,int x){v.setPadding(dp(x),dp(x),dp(x),dp(x));}
    void rounded(View v,int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));v.setBackground(d);}
    LinearLayout panel(){LinearLayout x=col();rounded(x,SURFACE);pad(x,14);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);root.addView(x,lp);return x;}
    Button button(String name,Runnable run){Button b=new Button(this);b.setText(name);b.setAllCaps(false);b.setTextColor(TEAL);b.setOnClickListener(v->run.run());return b;}
    @Override public void onCreate(Bundle b){
        palette=ThemePalette.apply(this);TEAL=palette.accent;INK=palette.ink;BG=palette.bg;SURFACE=palette.surface;
        super.onCreate(b);p=Store.prefs(this);CheckJob.createChannel(this);palette.bars(this);
        LinearLayout outer=col();outer.setBackgroundColor(BG);pad(outer,16);
        if(Build.VERSION.SDK_INT>=30)outer.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets n=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(dp(16),dp(16)+n.top,dp(16),dp(12)+n.bottom);return i;});
        outer.addView(text("Auction Search Watch",25,true));TextView caption=text("Equip-Bid  ·  v1.4.2.8",13,false);caption.setTextColor(palette.muted);outer.addView(caption);
        LinearLayout nav=row();outer.addView(nav);String[] titles={"Searches","Settings","Sync"};
        for(int i=0;i<titles.length;i++){final int tab=i;Button button=button(titles[i],()->showTab(tab));tabButtons[i]=button;nav.addView(button,new LinearLayout.LayoutParams(0,dp(49),1));}
        ScrollView scroll=new ScrollView(this);homeScroll=scroll;scroll.setFillViewport(true);LinearLayout content=col();scroll.addView(content);outer.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(outer);
        for(int i=0;i<3;i++){screens[i]=col();content.addView(screens[i]);}
        root=screens[0];
        LinearLayout overview=row();LinearLayout.LayoutParams ov=new LinearLayout.LayoutParams(-1,-2);ov.topMargin=dp(8);ov.bottomMargin=dp(9);root.addView(overview,ov);
        LinearLayout left=col(),right=col();rounded(left,SURFACE);rounded(right,SURFACE);pad(left,13);pad(right,13);
        overviewCount=text("0",27,true);overviewNew=text("0",27,true);
        left.addView(text("Saved searches",12,false));left.addView(overviewCount);right.addView(text("New nearby matches",12,false));right.addView(overviewNew);
        overview.addView(left,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams rightLp=new LinearLayout.LayoutParams(0,-2,1);rightLp.leftMargin=dp(8);overview.addView(right,rightLp);
        homeStatus=text("",13,false);homeStatus.setTextColor(palette.muted);root.addView(homeStatus);
        LinearLayout quick=row();root.addView(quick);Button allResults=button("View all results",()->matches("",true));allResults.setTextColor(android.graphics.Color.WHITE);rounded(allResults,palette.selected);quick.addView(allResults,new LinearLayout.LayoutParams(0,dp(50),1));
        LinearLayout add=panel();Button addToggle=button("＋ Add a saved search",()->{});add.addView(addToggle);LinearLayout fields=col();add.addView(fields);fields.setVisibility(View.GONE);addToggle.setOnClickListener(v->{boolean expanded=fields.getVisibility()==View.VISIBLE;fields.setVisibility(expanded?View.GONE:View.VISIBLE);addToggle.setText(expanded?"＋ Add a saved search":"− Add a saved search");});
        input=new EditText(this);input.setSingleLine(true);input.setHint("Keyword or copied search URL");fields.addView(input);fields.addView(button("Save search",this::add));
        total=text("Saved searches",17,true);root.addView(total);
        clearAllNew=button("Clear all new matches",()->new AlertDialog.Builder(this).setTitle("Clear all new-match indicators?").setMessage("Saved searches and monitoring history will be kept.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->clearAll()).show());root.addView(clearAllNew);
        filter=new EditText(this);filter.setSingleLine(true);filter.setHint("Filter saved searches");root.addView(filter);list=col();root.addView(list);
        filter.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int a,int b,int c){scheduleRender();}public void afterTextChanged(android.text.Editable e){}});
        root=screens[1];
        LinearLayout appearance=panel();appearance.addView(text("Appearance",17,true));
        Spinner theme=new Spinner(this);String[] labels={"System theme","Light","Dark"};String[] values={"system","light","dark"};theme.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));theme.setSelection(Arrays.asList(values).indexOf(ThemePalette.normalize(p.getString("theme","dark"))));appearance.addView(theme);
        theme.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> a){}public void onItemSelected(AdapterView<?> a,View v,int pos,long id){if(!values[pos].equals(ThemePalette.normalize(p.getString("theme","dark")))){p.edit().putString("theme",values[pos]).apply();recreate();}}});
        LinearLayout region=panel();region.addView(text("Search area",17,true));areaSummary=text("",15,false);region.addView(areaSummary);
        region.addView(button("Set ZIP code and radius",this::editArea));disableArea=button("Show all distances",()->{p.edit().putBoolean("radiusEnabled",false).apply();render();});region.addView(disableArea);
        LinearLayout settings=panel();settings.addView(text("Monitoring · Equip-Bid",17,true));
        auto=new Switch(this);auto.setText("Automatic monitoring");auto.setChecked(p.getBoolean("automatic",true));settings.addView(auto);settings.addView(text("Controls scheduled checks. Paused searches stay paused until you choose to enable them.",13,false));
        notifications=new Switch(this);notifications.setText("Phone notifications");notifications.setChecked(p.getBoolean("notifications",true));settings.addView(notifications);
        interval=new Spinner(this);interval.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Every 15 minutes","Every 30 minutes","Every hour","Every 2 hours","Every 6 hours"}));int chosen=1;for(int i=0;i<intervals.length;i++)if(intervals[i]==p.getInt("interval",30))chosen=i;interval.setSelection(chosen);settings.addView(interval);
        settings.addView(button("Check all enabled searches",()->{if(p.getBoolean("equipAccessHold",false)){toast("Equip-Bid denied automated access. Monitoring is paused.");return;}if(CheckJob.rateWait(this)>0){toast("Equip-Bid rate limit: waiting before retrying.");return;}if(Store.enabledIds(Store.array(p,"searches")).length()==0){toast("No searches are enabled. Review paused searches or use Resume on an individual search.");return;}CheckJob.checkNow(this);render();toast("Enabled searches checked or queued.");}));status=text("",13,false);settings.addView(status);
        auto.setOnCheckedChangeListener((v,val)->{p.edit().putBoolean("automatic",val).apply();if(val){CheckJob.ensure(this);showMonitoringReview(true);}else{Store.put(p,"queue",new JSONArray());if(!CheckJob.running)CheckJob.cancel(this);}scheduleRender();});
        notifications.setOnCheckedChangeListener((v,val)->{p.edit().putBoolean("notifications",val).apply();if(val)requestNotification();else getSystemService(NotificationManager.class).cancelAll();});
        interval.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> a){}public void onItemSelected(AdapterView<?> a,View v,int pos,long id){if(p.getInt("interval",30)!=intervals[pos]){p.edit().putInt("interval",intervals[pos]).apply();if(p.getBoolean("automatic",true)&&!CheckJob.running&&Store.enabledIds(Store.array(p,"searches")).length()>0)CheckJob.schedule(MainActivity.this,intervals[pos]*60000L,true);}}});
        root=screens[2];
        LinearLayout automaticSync=panel();automaticSync.addView(text("Automatic sync",18,true));
        automaticSync.addView(text("Connect both devices to your personal HTTPS sync server.",14,false));
        syncStatus=text(p.getString("syncStatus","Not connected"),13,false);automaticSync.addView(syncStatus);
        automaticSync.addView(button("Configure automatic sync",this::configureSync));
        automaticSync.addView(button("Sync now",()->{if(!p.getBoolean("syncEnabled",false)){toast("Configure automatic sync first.");return;}SettingsSyncJob.now(this);}));
        automaticSync.addView(button("Disable automatic sync",()->{p.edit().putBoolean("syncEnabled",false).remove("syncToken").remove("syncSignature").putString("syncStatus","Automatic sync off").apply();SettingsSyncJob.schedule(this);}));
        LinearLayout sync=panel();sync.addView(text("Transfer settings manually",18,true));
        sync.addView(text("Move saved keywords, ZIP radius and theme between Chrome and Android using a settings file. Save it to a shared drive or send it to your other device.",14,false));
        sync.addView(button("Export settings file",this::exportProfile));sync.addView(button("Import settings file",this::importProfile));
        TextView hint=text("Imports add new keyword searches paused. Existing searches, result history and notification preferences remain on this device. Website-specific filters are not transferred.",13,false);hint.setTextColor(palette.muted);sync.addView(hint);
        root=screens[0];
        if(Store.array(p,"searches").length()==0){fields.setVisibility(View.VISIBLE);addToggle.setText("− Add a saved search");}
        if(b!=null){filter.setText(b.getString("homeFilter",""));returnScrollY=b.getInt("homeScrollY",0);returnGroup=b.getString("returnGroup","");returnCardOffset=b.getInt("returnCardOffset",0);}
        int restored=b==null?p.getInt("homeTab",0):b.getInt("homeTab",0);showTab(Math.max(0,Math.min(2,restored)));CheckJob.ensure(this);
        if(p.getBoolean("notifications",true))requestNotification();
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("homeTab",activeTab);b.putString("homeFilter",filter.getText().toString());b.putInt("homeScrollY",returnScrollY>=0?returnScrollY:homeScroll.getScrollY());b.putString("returnGroup",returnGroup);b.putInt("returnCardOffset",returnCardOffset);}
    void showTab(int index){activeTab=index;p.edit().putInt("homeTab",index).apply();for(int i=0;i<screens.length;i++){screens[i].setVisibility(i==index?View.VISIBLE:View.GONE);tabButtons[i].setTextColor(i==index?android.graphics.Color.WHITE:TEAL);rounded(tabButtons[i],i==index?palette.selected:SURFACE);}render();}
    void scheduleRender(){renderHandler.removeCallbacks(renderTask);renderHandler.postDelayed(renderTask,160);}
    void configureSync(){
        LinearLayout form=col();pad(form,16);
        form.addView(text("HTTPS sync server URL",14,true));EditText url=new EditText(this);url.setSingleLine(true);url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);url.setText(p.getString("syncUrl",""));url.setHint("https://sync.example.com");form.addView(url);
        form.addView(text("Private access token",14,true));EditText token=new EditText(this);token.setSingleLine(true);token.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);form.addView(token);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Automatic sync").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Enable",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String address=url.getText().toString().trim(),secret=token.getText().toString().trim();
            try{SettingsSyncJob.endpoint(address);if(secret.length()<32){token.setError("Enter your private sync token");return;}}
            catch(Exception e){url.setError("Enter a valid HTTPS server URL");return;}
            p.edit().putBoolean("syncEnabled",true).putString("syncUrl",address).putString("syncToken",secret).remove("syncSignature").putString("syncStatus","Connecting…").apply();SettingsSyncJob.schedule(this);SettingsSyncJob.now(this);dialog.dismiss();
        }));dialog.show();
    }
    void exportProfile(){Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");i.putExtra(Intent.EXTRA_TITLE,"auction-watch-settings.json");try{startActivityForResult(i,81);}catch(Exception e){toast("No file picker available.");}}
    void importProfile(){if(CheckJob.running){toast("Wait for the current check to finish before importing.");return;}Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");try{startActivityForResult(i,82);}catch(Exception e){toast("No file picker available.");}}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();
        if(request==81){try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new java.io.IOException("Cannot create file");out.write(SyncProfile.exportProfile(this).toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));toast("Settings exported. Open this file on your other device.");}catch(Exception e){toast("Settings export failed.");}}
        if(request==82){try(java.io.InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new java.io.IOException("Cannot read file");SyncProfile.Profile profile=SyncProfile.read(this,SyncProfile.readText(in));
            new AlertDialog.Builder(this).setTitle("Import settings?").setMessage("Add new keyword searches in paused mode and apply the imported theme and ZIP radius. Your current results are kept.").setNegativeButton("Cancel",null).setPositiveButton("Import",(d,w)->{if(CheckJob.running){toast("Wait for the current check to finish before importing.");return;}int[] counts=SyncProfile.merge(this,profile);toast(counts[0]+" groups imported; "+counts[1]+" already present or skipped.");recreate();}).show();
        }catch(Exception e){toast(e.getMessage()==null?"Unable to import settings.":e.getMessage());}}
    }
    void requestNotification(){if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},20);}
    @Override protected void onResume(){super.onResume();foreground=true;if(p!=null){p.registerOnSharedPreferenceChangeListener(listener);CheckJob.ensure(this);render();SettingsSyncJob.schedule(this);syncHandler.removeCallbacks(syncTicker);syncHandler.post(syncTicker);}}
    @Override protected void onPause(){foreground=false;if(p!=null)p.unregisterOnSharedPreferenceChangeListener(listener);renderHandler.removeCallbacks(renderTask);syncHandler.removeCallbacks(syncTicker);super.onPause();}
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    void add(){
        List<String> urls=Store.searchUrls(input.getText().toString(),"Equip-Bid");
        if(urls.isEmpty()){toast("Enter an ordinary-goods keyword or supported item search URL.");return;}
        JSONArray a=Store.array(p,"searches");List<String> ids;
        try{ids=Store.saveGroup(a,urls,Store.name(urls.get(0)));}catch(IllegalArgumentException e){toast(e.getMessage());return;}
        Store.put(p,"searches",a);
        if(!p.getBoolean("equipAccessHold",false))Store.put(p,"queue",Store.automaticQueue(a,Store.addQueue(Store.array(p,"queue"),ids)));
        input.setText("");CheckJob.startNow(this);render();
        toast("Saved. A complete Equip-Bid check establishes the baseline.");
    }
    void open(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){toast("No browser available.");}}
    void modifyGroup(String group,String key,Object value){
        JSONArray list=Store.array(p,"searches");List<JSONObject> members=Store.members(list,group);
        JSONArray queue=Store.array(p,"queue");
        for(JSONObject x:members){Store.field(x,key,value);if("paused".equals(key))x.remove("syncReviewPending");String id=x.optString("id");if("paused".equals(key)&&Boolean.TRUE.equals(value))queue=Store.without(queue,id);if("unread".equals(key))getSystemService(NotificationManager.class).cancel(id.hashCode());}
        Store.put(p,"searches",list);Store.put(p,"queue",queue);render();
    }
    void clearAll(){
        JSONArray a=Store.array(p,"searches");for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null)Store.field(x,"unread",new JSONArray());}
        Store.put(p,"searches",a);getSystemService(NotificationManager.class).cancelAll();render();toast("New-match indicators cleared.");
    }
    // The master switch never rewrites individual pause settings. Only a
    // deliberate selection in the review dialog can enable a reviewed search.
    private boolean reviewEligible(JSONObject item){
        if(item==null||!item.optBoolean("paused")||item.optBoolean("accessBlocked"))return false;
        String url=item.optString("url");
        return Store.automaticAllowed(url)&&Store.search(url,"")!=null&&Store.ordinary(item.optString("name"));
    }
    private void showMonitoringReview(boolean includePreviouslyPaused){
        if(!foreground||reviewShowing||isFinishing()||!p.getBoolean("automatic",true)||p.getBoolean("equipAccessHold",false))return;
        JSONArray records=Store.array(p,"searches");ArrayList<String> ids=new ArrayList<>(), labels=new ArrayList<>();
        for(int i=0;i<records.length();i++){
            JSONObject x=records.optJSONObject(i);
            if(!reviewEligible(x)||(!includePreviouslyPaused&&!x.optBoolean("syncReviewPending")))continue;
            ids.add(x.optString("id"));labels.add(x.optString("name","Saved search")+(x.optBoolean("syncReviewPending")?" · New sync":" · Previously paused"));
        }
        if(ids.isEmpty())return;
        boolean[] selected=new boolean[ids.size()];reviewShowing=true;
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Review paused searches")
            .setMultiChoiceItems(labels.toArray(new String[0]),selected,(d,i,checked)->selected[i]=checked)
            .setNegativeButton("Keep paused",(d,w)->finishMonitoringReview(ids,new boolean[ids.size()]))
            .setPositiveButton("Enable selected",(d,w)->finishMonitoringReview(ids,selected))
            .create();
        dialog.setOnCancelListener(d->finishMonitoringReview(ids,new boolean[ids.size()]));
        dialog.setOnDismissListener(d->reviewShowing=false);
        dialog.show();
    }
    private void finishMonitoringReview(List<String> ids,boolean[] selected){
        JSONArray records=Store.array(p,"searches");
        boolean mayEnable=p.getBoolean("automatic",true)&&!p.getBoolean("equipAccessHold",false),changed=false;
        for(int i=0;i<ids.size();i++){
            JSONObject x=Store.find(records,ids.get(i));if(x==null)continue;
            x.remove("syncReviewPending");
            if(mayEnable&&selected[i]&&reviewEligible(x)){Store.field(x,"paused",false);changed=true;}
        }
        Store.put(p,"searches",records);scheduleRender();
        // Existing scheduled check behavior and access restrictions remain unchanged.
        if(changed)CheckJob.ensure(this);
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
        TextView hint=text("Filters Equip-Bid results and app notifications by estimated straight-line distance.",13,false);layout.addView(hint);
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
    private View searchCard(String group){
        if(group==null||group.isEmpty())return null;
        for(int i=0;i<list.getChildCount();i++){View card=list.getChildAt(i);if(group.equals(card.getTag()))return card;}
        return null;
    }
    private int cardOffset(View card){
        int[] cardPos=new int[2],viewport=new int[2];card.getLocationOnScreen(cardPos);homeScroll.getLocationOnScreen(viewport);
        return cardPos[1]-viewport[1];
    }
    private void restoreHomeScroll(){
        if(returnScrollY<0||scrollRestoreQueued||activeTab!=0)return;
        scrollRestoreQueued=true;
        homeScroll.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener(){
            public void onGlobalLayout(){
                homeScroll.getViewTreeObserver().removeOnGlobalLayoutListener(this);scrollRestoreQueued=false;
                if(returnScrollY<0||activeTab!=0)return;
                View card=searchCard(returnGroup);
                int target=card==null?returnScrollY:homeScroll.getScrollY()+cardOffset(card)-returnCardOffset;
                homeScroll.scrollTo(0,Math.max(0,target));returnScrollY=-1;returnGroup="";
            }
        });
    }
    void matches(String group,boolean latest){
        returnScrollY=homeScroll.getScrollY();returnGroup=group;
        View card=searchCard(group);returnCardOffset=card==null?0:cardOffset(card);
        Intent i=new Intent(this,ResultsActivity.class);i.putExtra("group",group);i.putExtra("newOnly",!latest);startActivity(i);
    }
    void render(){
        if(list==null)return;JSONArray a=Store.array(p,"searches"),q=Store.array(p,"queue");
        GeoIndex.Area area=new GeoIndex.Area(this);
        if(areaSummary!=null)areaSummary.setText(area.description());
        if(disableArea!=null)disableArea.setVisibility(area.enabled?View.VISIBLE:View.GONE);
        LinkedHashMap<String,List<JSONObject>> groups=Store.groups(a);
        total.setText("Saved searches  "+groups.size()+" / 100");overviewCount.setText(String.valueOf(groups.size()));
        String activeId=CheckJob.running?p.getString("activeId",""):"";
        String progress=CheckJob.running?p.getString("activeProgress",""):"";
        Set<String> queued=new HashSet<>();for(int i=0;i<q.length();i++)queued.add(q.optString(i));
        status.setText(CheckJob.rateWait(this)>0?"Equip-Bid rate limited — waiting before retrying":p.getBoolean("equipAccessHold",false)?"Equip-Bid access denied — automatic monitoring paused.":p.contains("scannerError")?p.getString("scannerError","Search unavailable"):CheckJob.running?("Checking inside the app · "+q.length()+" site checks remaining"):q.length()>0?(q.length()+" site checks queued · Android will resume when allowed"):p.contains("jobError")?p.getString("jobError","Background check unavailable"):!p.getBoolean("automatic",true)?"Automatic monitoring off · individual settings kept":Store.enabledIds(a).length()==0?"Automatic monitoring on · no enabled searches":"Automatic monitoring on");
        homeStatus.setText(status.getText());showMonitoringReview(false);
        boolean anyNew=false;int newTotal=0;
        for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null&&Store.automaticAllowed(x.optString("url"))&&x.optJSONArray("unread")!=null&&x.optJSONArray("unread").length()>0){anyNew=true;newTotal+=area.nearby(x.optJSONArray("unread")).length();}}
        clearAllNew.setEnabled(anyNew);overviewNew.setText(String.valueOf(newTotal));
        if(activeTab!=0)return;
        String f=filter.getText().toString().toLowerCase(Locale.ROOT);list.removeAllViews();
        for(Map.Entry<String,List<JSONObject>> record:groups.entrySet()){
            String id=record.getKey();List<JSONObject> members=record.getValue();String name=members.get(0).optString("name");
            String siteLabel="Equip-Bid";
            if(!(name+" "+siteLabel).toLowerCase(Locale.ROOT).contains(f))continue;
            boolean hasEquip=members.stream().anyMatch(x->Store.automaticAllowed(x.optString("url")));boolean paused=members.stream().filter(x->Store.automaticAllowed(x.optString("url"))).allMatch(x->x.optBoolean("paused"));
            LinearLayout card=col();card.setTag(id);rounded(card,SURFACE);pad(card,12);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);list.addView(card,lp);
            card.addView(text(name,16,true));TextView source=text(siteLabel,12,true);source.setTextColor(palette.muted);card.addView(source);
            int count=0;
            LinearLayout opens=row();
            for(JSONObject x:members){
                String url=x.optString("url"),website=Store.site(url);String meta=website;
                String searchId=x.optString("id");
                if(!Store.automaticAllowed(url))continue;
                if(p.getBoolean("equipAccessHold",false)||x.optBoolean("accessBlocked"))meta+=" · Access denied; monitoring paused";
                else if(searchId.equals(activeId)&&!progress.isEmpty())meta+=" · "+progress;
                else if(x.optBoolean("paused"))meta+=x.optBoolean("syncReviewPending")?" · Paused (new sync)":" · Paused individually";
                else if(queued.contains(searchId))meta+=" · "+(x.optBoolean("retryPending")?"Retry queued · after other checks":"Queued for check");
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
        restoreHomeScroll();
    }
}



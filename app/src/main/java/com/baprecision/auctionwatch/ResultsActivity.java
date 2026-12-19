package com.baprecision.auctionwatch;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

public final class ResultsActivity extends Activity {
    private static final int INK=0xff142b31, MUTED=0xff50666c, TEAL=0xff087d71,
        BG=0xfff2f5f6, WHITE=Color.WHITE, LINE=0xffdce5e7;
    private SharedPreferences prefs;
    private String group="";
    private boolean newOnly=false;
    private int siteFilter=0,sortMode=0,areaMode=0;
    private boolean binding=false;
    private TextView heading,summary,areaSummary,empty;
    private Button all,newMatches,clear;
    private Spinner sources,sort,areas;
    private EditText filter;
    private ListView list;
    private ResultAdapter adapter;
    private GeoIndex.Area area;
    private final ArrayList<Row> rows=new ArrayList<>();
    private final SharedPreferences.OnSharedPreferenceChangeListener listener=(p,key)->{
        if("searches".equals(key)||(key!=null&&key.startsWith("radius")))runOnUiThread(()->{updateArea();refresh(false);});
    };
    private static final class Hit {
        final JSONObject data;final String site,house,location,title,key;final boolean isNew;final double distance;
        Hit(JSONObject x,boolean isNew,GeoIndex.Area a){
            data=x;site=Store.site(x.optString("url"));house=x.optString("house").trim();location=x.optString("location").trim();
            title=x.optString("title");key=site+"|"+x.optString("id",x.optString("url"));this.isNew=isNew;distance=a.distance(x);
        }
        String houseKey(){return house.isEmpty()?"":house.toLowerCase(Locale.ROOT);}
        String houseLabel(){return house.isEmpty()?"Auction house not listed":house;}
    }
    private static final class Row {
        final Hit hit;final String label;final int count;
        Row(Hit h){hit=h;label="";count=0;}
        Row(String label,int count){hit=null;this.label=label;this.count=count;}
    }
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout horizontal(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
    private void padding(View v,int a,int b,int c,int d){v.setPadding(dp(a),dp(b),dp(c),dp(d));}
    private TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    private GradientDrawable background(int fill,int border,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(radius));
        if(border!=0)g.setStroke(dp(1),border);return g;
    }
    private Button action(String s,Runnable run){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(14);
        b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setMinimumWidth(0);b.setMinWidth(0);
        padding(b,10,4,10,4);b.setTextColor(TEAL);b.setBackground(background(WHITE,LINE,10));
        b.setOnClickListener(v->run.run());return b;
    }
    private LinearLayout.LayoutParams weight(int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1f);p.leftMargin=dp(margin);return p;}
    private Spinner spinner(String[] labels,java.util.function.IntConsumer changed){
        Spinner s=new Spinner(this,Spinner.MODE_DROPDOWN);
        s.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));
        s.setMinimumHeight(dp(48));
        // Use the platform list popup and explicit selector labels for accessibility.
        padding(s,8,0,8,0);
        s.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> a){}
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){if(!binding)changed.accept(pos);}
        });return s;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);prefs=Store.prefs(this);
        group=getIntent().getStringExtra("group");if(group==null)group="";
        newOnly=state==null?getIntent().getBooleanExtra("newOnly",false):state.getBoolean("newOnly");
        if(state!=null){siteFilter=0;sortMode=state.getInt("sort");areaMode=state.getInt("area");}
        else sortMode=prefs.getInt("resultsSort",0);
        area=new GeoIndex.Area(this);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        LinearLayout root=vertical();root.setBackgroundColor(BG);root.setFocusableInTouchMode(true);setContentView(root);
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
        });
        LinearLayout header=vertical();header.setBackgroundColor(BG);padding(header,16,10,16,8);root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout top=horizontal();header.addView(top);
        Button back=action("‹ Back",this::finish);back.setContentDescription("Back to saved searches");top.addView(back,new LinearLayout.LayoutParams(-2,-2));
        LinearLayout titles=vertical();LinearLayout.LayoutParams tparams=weight(12);top.addView(titles,tparams);
        heading=text("Auction results",22,INK,true);heading.setMaxLines(2);titles.addView(heading);
        summary=text("",14,MUTED,false);titles.addView(summary);
        areaSummary=text("",13,MUTED,false);padding(areaSummary,0,9,0,7);header.addView(areaSummary);
        LinearLayout modes=horizontal();header.addView(modes);
        all=action("All results",()->{newOnly=false;refresh(true);});
        newMatches=action("New",()->{newOnly=true;refresh(true);});
        clear=action("Clear new",this::clearNew);
        modes.addView(all,weight(0));modes.addView(newMatches,weight(6));modes.addView(clear,weight(6));
        LinearLayout controls=horizontal();LinearLayout.LayoutParams ctlp=new LinearLayout.LayoutParams(-1,-2);ctlp.topMargin=dp(8);header.addView(controls,ctlp);
        sources=spinner(new String[]{"Equip-Bid results"},pos->{siteFilter=0;refresh(true);});sources.setContentDescription("Equip-Bid results only");
        sort=spinner(new String[]{"Auction house","Nearest first","Title A–Z"},pos->{sortMode=pos;prefs.edit().putInt("resultsSort",sortMode).apply();refresh(true);});sort.setContentDescription("Sort results");
        controls.addView(sources,weight(0));controls.addView(sort,weight(8));
        areas=spinner(new String[]{"Within radius","Outside radius","Unknown location","All locations"},pos->{areaMode=pos;refresh(true);});areas.setContentDescription("Choose geographic results");
        LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,-2);ap.topMargin=dp(8);header.addView(areas,ap);
        filter=new EditText(this);filter.setHint("Filter item, auction house or city");filter.setSingleLine(true);filter.setTextSize(15);
        filter.setInputType(android.text.InputType.TYPE_CLASS_TEXT);filter.setSelectAllOnFocus(false);
        filter.setBackground(background(WHITE,LINE,10));padding(filter,12,9,12,9);filter.setMinHeight(dp(48));
        LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,-2);fp.topMargin=dp(8);header.addView(filter,fp);
        if(state!=null)filter.setText(state.getString("filter",""));
        filter.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int start,int before,int count){refresh(true);}
            public void afterTextChanged(Editable e){}
        });
        android.widget.FrameLayout content=new FrameLayout(this);root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        empty=text("",16,MUTED,false);empty.setGravity(Gravity.CENTER);padding(empty,24,24,24,24);
        FrameLayout.LayoutParams ep=new FrameLayout.LayoutParams(-1,-1);content.addView(empty,ep);
        list=new ListView(this);list.setBackgroundColor(BG);list.setDivider(null);list.setDividerHeight(0);list.setCacheColorHint(Color.TRANSPARENT);
        list.setPadding(dp(16),dp(4),dp(16),dp(12));list.setClipToPadding(false);
        list.setSelector(android.R.color.transparent);content.addView(list,new FrameLayout.LayoutParams(-1,-1));
        adapter=new ResultAdapter();list.setAdapter(adapter);
        binding=true;sources.setSelection(siteFilter);sort.setSelection(sortMode);areas.setSelection(areaMode);binding=false;
        updateArea();refresh(true);root.requestFocus();
    }
    @Override protected void onResume(){super.onResume();if(prefs!=null){prefs.registerOnSharedPreferenceChangeListener(listener);updateArea();refresh(false);}}
    @Override protected void onPause(){if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(listener);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putBoolean("newOnly",newOnly);b.putInt("site",siteFilter);b.putInt("sort",sortMode);b.putInt("area",areaMode);b.putString("filter",filter==null?"":filter.getText().toString());}
    private void updateArea(){
        GeoIndex.Area next=new GeoIndex.Area(this);
        if(area==null||next.enabled!=area.enabled||!next.zip.equals(area.zip)||next.miles!=area.miles)areaMode=0;
        area=next;if(areaSummary!=null)areaSummary.setText(area.description()+(area.origin!=null?" · estimated straight-line distance":""));
        if(areas!=null){areas.setVisibility(area.enabled?View.VISIBLE:View.GONE);binding=true;areas.setSelection(areaMode);binding=false;}
    }
    private static String key(JSONObject x){return Store.site(x.optString("url"))+"|"+x.optString("id",x.optString("url"));}
    private void collect(JSONArray arr,Map<String,JSONObject> dest){
        if(arr==null)return;for(int i=0;i<arr.length();i++){
            JSONObject x=arr.optJSONObject(i);if(x!=null&&Store.automaticAllowed(x.optString("url"))&&Store.safeListing(x.optString("url"),x.optString("title")))dest.put(key(x),x);
        }
    }
    private boolean scope(Hit h){
        if(!area.enabled||areaMode==3)return true;
        if(areaMode==2)return !Double.isFinite(h.distance);
        if(areaMode==1)return Double.isFinite(h.distance)&&h.distance>area.miles;
        return Double.isFinite(h.distance)&&h.distance<=area.miles;
    }
    private void refresh(boolean scrollTop){
        if(adapter==null||filter==null)return;
        List<JSONObject> members=Store.members(Store.array(prefs,"searches"),group);
        heading.setText(members.isEmpty()?"Auction results":members.get(0).optString("name","Auction results"));
        LinkedHashMap<String,JSONObject> latest=new LinkedHashMap<>(),unread=new LinkedHashMap<>();
        for(JSONObject x:members){if(Store.automaticAllowed(x.optString("url"))){collect(x.optJSONArray("latest"),latest);collect(x.optJSONArray("unread"),unread);}}
        int nearbyNew=0;for(JSONObject x:unread.values())if(area.includes(x))nearbyNew++;
        int nearbyTotal=0;for(JSONObject x:latest.values())if(area.includes(x))nearbyTotal++;
        all.setText("All ("+nearbyTotal+")");newMatches.setText("New ("+nearbyNew+")");
        styledMode(all,!newOnly);styledMode(newMatches,newOnly);clear.setEnabled(!unread.isEmpty());clear.setAlpha(unread.isEmpty()?.55f:1f);
        String query=filter.getText().toString().trim().toLowerCase(Locale.ROOT);
        ArrayList<Hit> visible=new ArrayList<>();
        Map<String,JSONObject> chosen=newOnly?unread:latest;
        int unknown=0,outside=0;for(JSONObject x:chosen.values()){
            Hit h=new Hit(x,unread.containsKey(key(x)),area);
            if(area.enabled){if(!Double.isFinite(h.distance))unknown++;else if(h.distance>area.miles)outside++;}
            if(siteFilter==1&&!h.site.equals("Equip-Bid")||siteFilter==2&&!h.site.equals("HiBid"))continue;
            if(!scope(h))continue;
            if(!query.isEmpty()&&!(h.title+" "+h.house+" "+h.location+" "+h.site).toLowerCase(Locale.ROOT).contains(query))continue;
            visible.add(h);
        }
        Comparator<Hit> byTitle=Comparator.comparing(h->h.title,String.CASE_INSENSITIVE_ORDER);
        Comparator<Hit> byDistance=Comparator.comparingDouble(h->Double.isFinite(h.distance)?h.distance:Double.POSITIVE_INFINITY);
        Comparator<Hit> byHouse=Comparator.comparing((Hit h)->h.house.isEmpty()).thenComparing(Hit::houseKey);
        if(sortMode==0)visible.sort(byHouse.thenComparing(byDistance).thenComparing(byTitle));
        else if(sortMode==1)visible.sort(byDistance.thenComparing(byTitle));else visible.sort(byTitle);
        rows.clear();
        if(sortMode==0){
            int at=0;while(at<visible.size()){
                Hit first=visible.get(at);int end=at+1;while(end<visible.size()&&first.houseKey().equals(visible.get(end).houseKey()))end++;
                rows.add(new Row(first.houseLabel(),end-at));for(int j=at;j<end;j++)rows.add(new Row(visible.get(j)));at=end;
            }
        }else for(Hit h:visible)rows.add(new Row(h));
        String suffix=area.enabled&&areaMode==0?" · "+outside+" outside · "+unknown+" unknown":"";
        summary.setText(visible.size()+" shown"+suffix);
        list.setVisibility(rows.isEmpty()?View.GONE:View.VISIBLE);empty.setVisibility(rows.isEmpty()?View.VISIBLE:View.GONE);
        if(rows.isEmpty()){
            if(members.isEmpty())empty.setText("This saved search was removed.");
            else if(!query.isEmpty())empty.setText("No matches for this filter. Try another keyword.");
            else if(chosen.isEmpty())empty.setText(newOnly?"No new matches.":"No results saved yet. Run a complete search first.");
            else if(area.enabled&&areaMode==0)empty.setText("No matches within "+area.miles+" miles. Choose another location filter to see outside or unknown locations.");
            else empty.setText("No matching results for the selected filters.");
        }
        adapter.notifyDataSetChanged();if(scrollTop&&!rows.isEmpty())list.setSelection(0);
    }
    private void styledMode(Button b,boolean selected){b.setBackground(background(selected?TEAL:WHITE,selected?TEAL:LINE,10));b.setTextColor(selected?WHITE:INK);}
    private void clearNew(){
        new AlertDialog.Builder(this).setTitle("Clear new matches?")
            .setMessage("Clears all new indicators for this saved search, including matches outside the radius. Saved results remain.")
            .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{
                JSONArray a=Store.array(prefs,"searches");NotificationManager nm=getSystemService(NotificationManager.class);
                for(JSONObject x:Store.members(a,group)){Store.field(x,"unread",new JSONArray());if(nm!=null)nm.cancel(x.optString("id").hashCode());}
                Store.put(prefs,"searches",a);refresh(true);Toast.makeText(this,"New matches cleared",Toast.LENGTH_SHORT).show();
            }).show();
    }
    private TextView badge(String label,int foreground,int fill){
        TextView t=text(label,13,foreground,true);t.setBackground(background(fill,0,8));padding(t,9,5,9,5);return t;
    }
    private void open(Hit hit){
        String url=hit.data.optString("url");
        if(!Store.safeListing(url,hit.title))return;
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
        catch(Exception e){Toast.makeText(this,"No browser available",Toast.LENGTH_SHORT).show();}
    }
    private final class ResultAdapter extends BaseAdapter {
        public int getCount(){return rows.size();}
        public Row getItem(int pos){return rows.get(pos);}
        public long getItemId(int pos){return pos;}
        public int getViewTypeCount(){return 2;}
        public int getItemViewType(int pos){return getItem(pos).hit==null?0:1;}
        public boolean areAllItemsEnabled(){return false;}
        public boolean isEnabled(int pos){return getItem(pos).hit!=null;}
        public View getView(int pos,View old,android.view.ViewGroup parent){
            Row row=getItem(pos);
            if(row.hit==null){
                LinearLayout section=vertical();padding(section,0,20,0,10);
                LinearLayout header=horizontal();
                header.setBackground(background(0xff183c46,0,12));padding(header,15,14,12,14);
                TextView title=text(row.label,19,WHITE,true);title.setLineSpacing(dp(2),1f);
                if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);
                header.addView(title,weight(0));
                TextView count=badge(row.count+(row.count==1?" item":" items"),WHITE,0xff315b65);
                LinearLayout.LayoutParams countParams=new LinearLayout.LayoutParams(-2,-2);countParams.leftMargin=dp(9);header.addView(count,countParams);
                section.addView(header,new LinearLayout.LayoutParams(-1,-2));return section;
            }
            Hit h=row.hit;
            LinearLayout holder=vertical();padding(holder,0,0,0,10);
            LinearLayout card=vertical();card.setBackground(background(WHITE,LINE,14));padding(card,15,14,15,12);holder.addView(card,new LinearLayout.LayoutParams(-1,-2));
            LinearLayout chips=horizontal();card.addView(chips);
            TextView source=badge(h.site,h.site.equals("HiBid")?0xff174a8b:0xff08645b,h.site.equals("HiBid")?0xffe5effe:0xffe1f3ef);
            chips.addView(source);
            if(h.isNew){TextView mark=badge("New",0xff8e4704,0xffffedd6);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.leftMargin=dp(8);chips.addView(mark,p);}
            addPhoto(card,h);
            TextView title=text(h.title,19,INK,true);title.setLineSpacing(dp(2),1f);padding(title,0,11,0,11);card.addView(title);
            addDetail(card,"Auction house",h.house.isEmpty()?"Not listed":h.house);
            addDetail(card,"Location",h.location.isEmpty()?"Not listed":h.location);
            if(area.origin!=null){
                String dist=Double.isFinite(h.distance)?String.format(Locale.US,"%.0f mi away (est.)",h.distance):"Distance unavailable";
                TextView d=text(dist,15,Double.isFinite(h.distance)&&area.enabled&&h.distance<=area.miles?TEAL:MUTED,true);padding(d,0,6,0,8);card.addView(d);
            }
            Button view=action("View listing ↗",()->open(h));view.setTextColor(WHITE);view.setBackground(background(TEAL,0,10));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(9);card.addView(view,p);
            return holder;
        }
        private void addPhoto(LinearLayout card,Hit hit){
            String photo=hit.data.optString("imageUrl");
            if(!Store.safeImage(photo)){
                TextView absent=text("Photo not available",12,MUTED,false);
                padding(absent,0,8,0,0);card.addView(absent);return;
            }
            FrameLayout frame=new FrameLayout(ResultsActivity.this);
            frame.setBackground(background(0xffeef2f3,0xffdce5e7,12));frame.setClipToOutline(true);
            LinearLayout.LayoutParams frameParams=new LinearLayout.LayoutParams(-1,dp(178));frameParams.topMargin=dp(12);
            card.addView(frame,frameParams);
            ImageView image=new ImageView(ResultsActivity.this);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);padding(image,6,6,6,6);
            image.setContentDescription("Main item photo. Tap to enlarge.");
            frame.addView(image,new FrameLayout.LayoutParams(-1,-1));
            TextView status=text("Loading photo…",13,MUTED,false);status.setGravity(Gravity.CENTER);
            frame.addView(status,new FrameLayout.LayoutParams(-1,-1));
            ListingPhotos.load(photo,image,status);
            image.setOnClickListener(v->{
                if(!(image.getDrawable() instanceof android.graphics.drawable.BitmapDrawable))return;
                ImageView large=new ImageView(ResultsActivity.this);
                large.setImageBitmap(((android.graphics.drawable.BitmapDrawable)image.getDrawable()).getBitmap());
                large.setScaleType(ImageView.ScaleType.FIT_CENTER);large.setAdjustViewBounds(true);
                FrameLayout panel=new FrameLayout(ResultsActivity.this);padding(panel,12,8,12,8);
                int limit=Math.min(dp(440),getResources().getDisplayMetrics().heightPixels/2);
                panel.addView(large,new FrameLayout.LayoutParams(-1,limit));
                new AlertDialog.Builder(ResultsActivity.this).setTitle(hit.title).setView(panel).setPositiveButton("Close",null).show();
            });
        }
        private void addDetail(LinearLayout card,String label,String value){
            TextView l=text(label,12,MUTED,true);padding(l,0,0,0,3);card.addView(l);
            TextView v=text(value,16,INK,false);padding(v,0,0,0,9);card.addView(v);
        }
    }
}

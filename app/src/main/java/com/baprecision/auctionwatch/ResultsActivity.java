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
    private int INK,MUTED,TEAL,BG,SURFACE,LINE;private static final int WHITE=Color.WHITE;private ThemePalette palette;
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
        final JSONObject data;final String site,house,location,title,key,searchText;final boolean isNew;final double distance;
        Hit(JSONObject x,boolean isNew,GeoIndex.Area a){
            data=x;site=Store.site(x.optString("url"));house=x.optString("house").trim();location=x.optString("location").trim();
            title=x.optString("title");key=site+"|"+x.optString("id",x.optString("url"));this.isNew=isNew;distance=a.distance(x);searchText=(title+" "+house+" "+location+" "+site).toLowerCase(Locale.ROOT);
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
        padding(b,10,4,10,4);b.setTextColor(TEAL);b.setBackground(background(SURFACE,LINE,10));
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
        palette=ThemePalette.apply(this);INK=palette.ink;MUTED=palette.muted;TEAL=palette.accent;BG=palette.bg;SURFACE=palette.surface;LINE=palette.line;
        super.onCreate(state);prefs=Store.prefs(this);
        group=getIntent().getStringExtra("group");if(group==null)group="";
        newOnly=state==null?getIntent().getBooleanExtra("newOnly",false):state.getBoolean("newOnly");
        if(state!=null){siteFilter=0;sortMode=state.getInt("sort");areaMode=state.getInt("area");}
        else sortMode=prefs.getInt("resultsSort",0);
        area=new GeoIndex.Area(this);
        palette.bars(this);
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
        summary=text("Loading saved results…",14,MUTED,false);titles.addView(summary);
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
        filter.setTextColor(INK);filter.setHintTextColor(MUTED);filter.setBackground(background(SURFACE,LINE,10));padding(filter,12,9,12,9);filter.setMinHeight(dp(48));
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
    private List<JSONObject> resultMembers(JSONArray data){
        if(!group.isEmpty())return Store.members(data,group);
        ArrayList<JSONObject> members=new ArrayList<>();for(int i=0;i<data.length();i++){JSONObject r=data.optJSONObject(i);if(r!=null)members.add(r);}return members;
    }
    private static boolean scope(Hit h,GeoIndex.Area a,int region){
        if(!a.enabled||region==3)return true;
        if(region==2)return !Double.isFinite(h.distance);
        if(region==1)return Double.isFinite(h.distance)&&h.distance>a.miles;
        return Double.isFinite(h.distance)&&h.distance<=a.miles;
    }
    private static final class Prepared {
        final String raw,heading;final List<JSONObject> members;final Map<String,JSONObject> latest=new LinkedHashMap<>(),unread=new LinkedHashMap<>();
        Prepared(String r,String h,List<JSONObject> m){raw=r;heading=h;members=m;}
    }
    private Prepared prepared;
    private Prepared indexedData;
    private String indexedArea="";
    private static final class ResultIndex {
        final List<Hit> hits;final int nearby,outside,unknown;
        final Map<Integer,List<Hit>> sorted=new HashMap<>();
        ResultIndex(List<Hit> hits,GeoIndex.Area area){
            this.hits=hits;int n=0,o=0,u=0;
            for(Hit h:hits){
                if(scope(h,area,0))n++;
                if(area.enabled){if(!Double.isFinite(h.distance))u++;else if(h.distance>area.miles)o++;}
            }
            nearby=n;outside=o;unknown=u;
        }
        List<Hit> ordered(int choice){
            List<Hit> cached=sorted.get(choice);if(cached!=null)return cached;
            ArrayList<Hit> order=new ArrayList<>(hits);
            Comparator<Hit> byTitle=Comparator.comparing(h->h.title,String.CASE_INSENSITIVE_ORDER);
            Comparator<Hit> byDistance=Comparator.comparingDouble(h->Double.isFinite(h.distance)?h.distance:Double.POSITIVE_INFINITY);
            Comparator<Hit> byHouse=Comparator.comparing((Hit h)->h.house.isEmpty()).thenComparing(Hit::houseKey);
            if(choice==0)order.sort(byHouse.thenComparing(byDistance).thenComparing(byTitle));
            else if(choice==1)order.sort(byDistance.thenComparing(byTitle));else order.sort(byTitle);
            sorted.put(choice,order);return order;
        }
    }
    private ResultIndex indexedLatest,indexedUnread;
    private ResultIndex indexed(Map<String,JSONObject> items,Prepared data,GeoIndex.Area area){
        List<Hit> result=new ArrayList<>(items.size());
        for(JSONObject x:items.values()){
            if(Thread.currentThread().isInterrupted())return null;
            result.add(new Hit(x,data.unread.containsKey(key(x)),area));
        }
        return new ResultIndex(result,area);
    }
    private final java.util.concurrent.ExecutorService resultWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pending;
    private java.util.concurrent.Future<?> task;
    private int generation=0;
    private void refresh(boolean scrollTop){
        if(adapter==null||filter==null||resultWorker.isShutdown())return;
        final int token=++generation;
        if(pending!=null)ui.removeCallbacks(pending);if(task!=null)task.cancel(true);
        final String query=filter.getText().toString().trim().toLowerCase(Locale.ROOT);
        final boolean onlyNew=newOnly;final int sortChoice=sortMode,region=areaMode;final GeoIndex.Area selectedArea=area;
        pending=()->task=resultWorker.submit(()->{
            try{
                String raw=prefs.getString("searches","[]");
                Prepared data=prepared;
                if(data==null||!data.raw.equals(raw)){
                    List<JSONObject> members=resultMembers(new JSONArray(raw));
                    data=new Prepared(raw,group.isEmpty()?"All auction results":members.isEmpty()?"Auction results":members.get(0).optString("name","Auction results"),members);
                    for(JSONObject x:members){if(Thread.currentThread().isInterrupted())return;if(Store.automaticAllowed(x.optString("url"))){collect(x.optJSONArray("latest"),data.latest);collect(x.optJSONArray("unread"),data.unread);}}
                    prepared=data;
                }
                String areaKey=selectedArea.zip+"|"+selectedArea.miles+"|"+selectedArea.enabled;
                if(indexedData!=data||!indexedArea.equals(areaKey)){
                    ResultIndex latest=indexed(data.latest,data,selectedArea),unread=indexed(data.unread,data,selectedArea);
                    if(latest==null||unread==null||Thread.currentThread().isInterrupted())return;
                    indexedLatest=latest;indexedUnread=unread;indexedData=data;indexedArea=areaKey;
                }
                int nearbyNew=indexedUnread.nearby,nearbyTotal=indexedLatest.nearby;
                ResultIndex chosen=onlyNew?indexedUnread:indexedLatest;
                ArrayList<Hit> visible=new ArrayList<>();int unknown=chosen.unknown,outside=chosen.outside;
                for(Hit h:chosen.ordered(sortChoice)){
                    if(Thread.currentThread().isInterrupted())return;
                    if(!scope(h,selectedArea,region))continue;
                    if(!query.isEmpty()&&!h.searchText.contains(query))continue;
                    visible.add(h);
                }
                ArrayList<Row> next=new ArrayList<>();
                if(sortChoice==0){int at=0;while(at<visible.size()){Hit first=visible.get(at);int end=at+1;while(end<visible.size()&&first.houseKey().equals(visible.get(end).houseKey()))end++;next.add(new Row(first.houseLabel(),end-at));for(int j=at;j<end;j++)next.add(new Row(visible.get(j)));at=end;}}
                else for(Hit h:visible)next.add(new Row(h));
                String suffix=selectedArea.enabled&&region==0?" · "+outside+" outside · "+unknown+" unknown":"";
                String title=data.heading,summaryText=visible.size()+" shown"+suffix;
                boolean hasUnread=!data.unread.isEmpty();int allCount=nearbyTotal,newCount=nearbyNew;
                String emptyMessage=data.members.isEmpty()?"No saved searches.":!query.isEmpty()?"No matches for this filter.":chosen.hits.isEmpty()?(onlyNew?"No new matches.":"No results saved yet."):"No matching results for selected filters.";
                ui.post(()->{if(token!=generation||isFinishing()||isDestroyed())return;
                    heading.setText(title);summary.setText(summaryText);all.setText("All ("+allCount+")");newMatches.setText("New ("+newCount+")");
                    styledMode(all,!onlyNew);styledMode(newMatches,onlyNew);clear.setEnabled(hasUnread);clear.setAlpha(hasUnread?1f:.55f);
                    rows.clear();rows.addAll(next);list.setVisibility(rows.isEmpty()?View.GONE:View.VISIBLE);empty.setVisibility(rows.isEmpty()?View.VISIBLE:View.GONE);empty.setText(emptyMessage);
                    adapter.notifyDataSetChanged();if(scrollTop&&!rows.isEmpty())list.setSelection(0);
                });
            }catch(Exception e){ui.post(()->{if(token==generation&&!isDestroyed()){summary.setText("Unable to load saved results");if(rows.isEmpty()){empty.setText("Unable to read results. Reopen this screen.");empty.setVisibility(View.VISIBLE);}}});}
        });
        ui.postDelayed(pending,scrollTop?100:40);
    }
    @Override protected void onDestroy(){generation++;if(pending!=null)ui.removeCallbacks(pending);if(task!=null)task.cancel(true);resultWorker.shutdownNow();super.onDestroy();}
    private void styledMode(Button b,boolean selected){b.setBackground(background(selected?palette.selected:SURFACE,selected?palette.selected:LINE,10));b.setTextColor(selected?WHITE:INK);}
    private void clearNew(){
        new AlertDialog.Builder(this).setTitle("Clear new matches?")
            .setMessage("Clears all new indicators for this saved search, including matches outside the radius. Saved results remain.")
            .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{
                JSONArray a=Store.array(prefs,"searches");NotificationManager nm=getSystemService(NotificationManager.class);
                for(JSONObject x:resultMembers(a)){Store.field(x,"unread",new JSONArray());if(nm!=null)nm.cancel(x.optString("id").hashCode());}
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
        private class HeaderViews {
            final LinearLayout section=vertical();final TextView title,count;
            HeaderViews(){padding(section,0,20,0,10);LinearLayout header=horizontal();header.setBackground(background(palette.header,0,12));padding(header,15,14,12,14);
                title=text("",19,WHITE,true);if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);header.addView(title,weight(0));
                count=badge("",WHITE,0xff315b65);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,-2);cp.leftMargin=dp(9);header.addView(count,cp);section.addView(header,new LinearLayout.LayoutParams(-1,-2));section.setTag(this);}
            void bind(Row r){title.setText(r.label);count.setText(r.count+(r.count==1?" item":" items"));}
        }
        private class CardViews {
            final LinearLayout holder=vertical(),card=vertical();
            final TextView title,source,mark,house,location,distance,photoStatus,lastPhotoStatus,bid,bidTime;
            final ImageView image=new ImageView(ResultsActivity.this),lastImage=new ImageView(ResultsActivity.this);final FrameLayout photoFrame=new FrameLayout(ResultsActivity.this),lastPhotoFrame=new FrameLayout(ResultsActivity.this);
            Hit current;
            CardViews(){
                padding(holder,0,0,0,10);card.setBackground(background(SURFACE,LINE,14));padding(card,15,14,15,12);holder.addView(card,new LinearLayout.LayoutParams(-1,-2));holder.setTag(this);
                LinearLayout chips=horizontal();card.addView(chips);source=badge("Equip-Bid",palette.dark?0xffa5e7dd:0xff08645b,palette.dark?0xff27464b:0xffe1f3ef);chips.addView(source);
                mark=badge("New",palette.dark?0xffffdaa1:0xff8e4704,palette.dark?0xff50391d:0xffffedd6);LinearLayout.LayoutParams markP=new LinearLayout.LayoutParams(-2,-2);markP.leftMargin=dp(8);chips.addView(mark,markP);
                LinearLayout photoRow=horizontal();photoRow.setGravity(Gravity.TOP);
                LinearLayout.LayoutParams photos=new LinearLayout.LayoutParams(-1,-2);photos.topMargin=dp(12);card.addView(photoRow,photos);
                photoStatus=photoSlot(photoRow,photoFrame,image,"Main photo");
                lastPhotoStatus=photoSlot(photoRow,lastPhotoFrame,lastImage,"Last album photo");
                title=text("",19,INK,true);title.setLineSpacing(dp(2),1f);padding(title,0,11,0,11);card.addView(title);
                bid=text("",17,TEAL,true);card.addView(bid);bidTime=text("",12,MUTED,false);padding(bidTime,0,2,0,9);card.addView(bidTime);
                house=detail("Auction house");location=detail("Location");
                distance=text("",15,MUTED,true);padding(distance,0,6,0,8);card.addView(distance);
                Button view=action("View listing ↗",()->{if(current!=null)open(current);});view.setTextColor(WHITE);view.setBackground(background(palette.selected,0,10));LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(-1,-2);vp.topMargin=dp(9);card.addView(view,vp);
            }
            TextView photoSlot(LinearLayout parent,FrameLayout frame,ImageView view,String label){
                LinearLayout slot=vertical();LinearLayout.LayoutParams weight=new LinearLayout.LayoutParams(0,-2,1f);if(parent.getChildCount()>0)weight.leftMargin=dp(8);parent.addView(slot,weight);
                TextView caption=text(label,11,MUTED,true);caption.setGravity(Gravity.CENTER);padding(caption,0,0,0,4);slot.addView(caption);
                frame.setBackground(background(palette.photo,LINE,12));frame.setClipToOutline(true);slot.addView(frame,new LinearLayout.LayoutParams(-1,dp(146)));
                view.setScaleType(ImageView.ScaleType.FIT_CENTER);padding(view,4,4,4,4);view.setContentDescription(label+". Tap to enlarge.");frame.addView(view,new FrameLayout.LayoutParams(-1,-1));
                TextView status=text("Loading photo…",12,MUTED,false);status.setGravity(Gravity.CENTER);padding(status,5,5,5,5);frame.addView(status,new FrameLayout.LayoutParams(-1,-1));
                view.setOnClickListener(v->showPhoto(current,view));return status;
            }
            void bindPhoto(String url,ImageView view,TextView status,String unavailable){
                if(!Store.safeImage(url)){view.setTag("");view.setImageDrawable(null);status.setVisibility(View.VISIBLE);status.setText(unavailable);return;}
                if(url.equals(view.getTag())&&view.getDrawable() instanceof android.graphics.drawable.BitmapDrawable)return;
                view.setImageDrawable(null);status.setVisibility(View.VISIBLE);status.setText("Loading photo…");ListingPhotos.load(url,view,status);
            }
            TextView detail(String label){TextView l=text(label,12,MUTED,true);padding(l,0,0,0,3);card.addView(l);TextView v=text("",16,INK,false);padding(v,0,0,0,9);card.addView(v);return v;}
            void bind(Hit h){
                current=h;source.setText(h.site);mark.setVisibility(h.isNew?View.VISIBLE:View.GONE);title.setText(h.title);
                house.setText(h.house.isEmpty()?"Not listed":h.house);location.setText(h.location.isEmpty()?"Not listed":h.location);
                distance.setVisibility(area.origin!=null?View.VISIBLE:View.GONE);distance.setText(Double.isFinite(h.distance)?String.format(Locale.US,"%.0f mi away (est.)",h.distance):"Distance unavailable");distance.setTextColor(Double.isFinite(h.distance)&&area.enabled&&h.distance<=area.miles?TEAL:MUTED);
                long cents=ListingExtras.bidCents(h.data);
                bid.setText(ListingExtras.formatBid(cents));bidTime.setVisibility(cents>=0?View.VISIBLE:View.GONE);
                if(cents>=0)bidTime.setText("Price checked "+java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(new Date(h.data.optLong("bidCheckedAt"))));
                bindPhoto(h.data.optString("imageUrl"),image,photoStatus,"Photo unavailable");
                bindPhoto(ListingExtras.lastPhoto(h.data),lastImage,lastPhotoStatus,"Not shown in search");
            }
        }
        public View getView(int pos,View old,android.view.ViewGroup parent){
            Row r=getItem(pos);
            if(r.hit==null){HeaderViews view=old!=null&&old.getTag() instanceof HeaderViews?(HeaderViews)old.getTag():new HeaderViews();view.bind(r);return view.section;}
            CardViews view=old!=null&&old.getTag() instanceof CardViews?(CardViews)old.getTag():new CardViews();view.bind(r.hit);return view.holder;
        }
    }
    private void showPhoto(Hit hit,ImageView image){
        if(hit==null||!(image.getDrawable() instanceof android.graphics.drawable.BitmapDrawable))return;
        ImageView large=new ImageView(this);large.setImageBitmap(((android.graphics.drawable.BitmapDrawable)image.getDrawable()).getBitmap());large.setScaleType(ImageView.ScaleType.FIT_CENTER);large.setAdjustViewBounds(true);
        FrameLayout panel=new FrameLayout(this);padding(panel,12,8,12,8);int limit=Math.min(dp(440),getResources().getDisplayMetrics().heightPixels/2);panel.addView(large,new FrameLayout.LayoutParams(-1,limit));
        new AlertDialog.Builder(this).setTitle(hit.title).setView(panel).setPositiveButton("Close",null).show();
    }
}


package com.baprecision.auctionwatch;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class SyncProfile {
    static final String FORMAT="auction-watch-settings";
    static final int MAX_BYTES=300000;
    static final class Entry{
        final String site,keyword;
        Entry(String s,String k){site=s;keyword=k;}
        String key(){return site+"|"+keyword.toLowerCase(Locale.ROOT);}
        JSONObject json(){JSONObject x=new JSONObject();Store.field(x,"site",site);Store.field(x,"keyword",keyword);return x;}
    }
    static Entry term(String raw){
        if(Store.search(raw,"")==null)return null;
        String site=Store.site(raw);if(site.isEmpty())return null;
        String k=Uri.parse(raw).getQueryParameter("searchText");
        if(k==null)return null;k=k.trim();
        if(k.isEmpty()||k.length()>120||k.contains("://")||!Store.ordinary(k))return null;
        return new Entry("equip",k);
    }
    static String name(String n,String fallback){n=n.trim();return n.isEmpty()||!Store.ordinary(n)?fallback:n.substring(0,Math.min(80,n.length()));}
    static JSONObject exportProfile(Context c){
        SharedPreferences p=Store.prefs(c);JSONArray groups=new JSONArray();
        for(List<JSONObject> records:Store.groups(Store.array(p,"searches")).values()){
            JSONArray terms=new JSONArray();String first="";
            for(JSONObject r:records){Entry e=term(r.optString("url"));if(e!=null){if(first.isEmpty())first=e.keyword;terms.put(e.json());}}
            if(terms.length()>0){JSONObject g=new JSONObject();Store.field(g,"name",name(records.get(0).optString("name"),first));Store.field(g,"searches",terms);groups.put(g);}
        }
        JSONObject area=new JSONObject();Store.field(area,"enabled",p.getBoolean("radiusEnabled",false));Store.field(area,"zip",p.getString("radiusZip",""));Store.field(area,"miles",Math.max(1,Math.min(500,p.getInt("radiusMiles",50))));
        JSONObject settings=new JSONObject();Store.field(settings,"theme",ThemePalette.normalize(p.getString("theme","dark")));Store.field(settings,"area",area);
        JSONObject profile=new JSONObject();Store.field(profile,"format",FORMAT);Store.field(profile,"version",1);Store.field(profile,"groups",groups);Store.field(profile,"settings",settings);return profile;
    }
    static String readText(InputStream in)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n,total=0;
        while((n=in.read(b))!=-1){total+=n;if(total>MAX_BYTES)throw new IOException("Settings file is too large.");out.write(b,0,n);}
        return new String(out.toByteArray(),StandardCharsets.UTF_8);
    }
    static final class Group {
        String name; final ArrayList<Entry> searches=new ArrayList<>();
    }
    static final class Profile {
        final ArrayList<Group> groups=new ArrayList<>();
        String theme=null,zip="";int miles=50;boolean radius=false,hasArea=false;
    }
    static Profile read(Context c,String data)throws Exception{
        JSONObject source=new JSONObject(data);
        JSONArray groups=source.optJSONArray("groups");
        if(!FORMAT.equals(source.optString("format"))||source.optInt("version")!=1||groups==null||groups.length()>100)throw new IOException("Choose an Auction Search Watch settings file.");
        Profile profile=new Profile();
        for(int i=0;i<groups.length();i++){
            JSONObject raw=groups.optJSONObject(i);JSONArray entries=raw==null?null:raw.optJSONArray("searches");
            if(entries==null||entries.length()<1||entries.length()>2)throw new IOException("Invalid search group.");
            Group g=new Group();HashSet<String> seen=new HashSet<>();
            for(int j=0;j<entries.length();j++){
                JSONObject r=entries.optJSONObject(j);String site=r==null?"":r.optString("site"),keyword=r==null?"":r.optString("keyword").trim();
                if(site.equals("hibid"))continue; // Legacy server/profile records are ignored.
                if(!site.equals("equip")||!seen.add(site)||keyword.isEmpty()||keyword.length()>120||keyword.contains("://")||!Store.ordinary(keyword))throw new IOException("File contains an unsupported search. Nothing was imported.");
                g.searches.add(new Entry(site,keyword));
            }
            if(!g.searches.isEmpty()){g.name=name(raw.optString("name"),g.searches.get(0).keyword);profile.groups.add(g);}
        }
        JSONObject settings=source.optJSONObject("settings");if(settings!=null){
            if(settings.has("theme")){String theme=settings.optString("theme");if(!Arrays.asList("light","dark","system").contains(theme))throw new IOException("Invalid theme.");profile.theme=theme;}
            JSONObject a=settings.optJSONObject("area");if(a!=null){
                profile.zip=a.optString("zip");profile.radius=a.optBoolean("enabled");profile.miles=a.optInt("miles",0);
                if(profile.miles<1||profile.miles>500||((profile.radius||!profile.zip.isEmpty())&&(!profile.zip.matches("[0-9]{5}")||GeoIndex.get(c).zip(profile.zip)==null)))throw new IOException("Invalid ZIP code or search radius.");
                profile.hasArea=true;
            }
        }
        return profile;
    }
    static int[] merge(Context c,Profile profile){
        SharedPreferences p=Store.prefs(c);JSONArray records=Store.array(p,"searches");int added=0,skipped=0;
        for(Group group:profile.groups){
            Set<String> keys=new HashSet<>();for(int i=0;i<records.length();i++){JSONObject r=records.optJSONObject(i);if(r!=null){Entry e=term(r.optString("url"));if(e!=null)keys.add(e.key());}}
            ArrayList<String> urls=new ArrayList<>();
            for(Entry e:group.searches)if(!keys.contains(e.key())){String u=Store.search(e.keyword,"Equip-Bid");if(u!=null)urls.add(u);}
            if(urls.isEmpty()||Store.groups(records).size()>=Store.LIMIT){skipped++;continue;}
            Set<String> existing=new HashSet<>();for(int i=0;i<records.length();i++){JSONObject r=records.optJSONObject(i);if(r!=null)existing.add(r.optString("id"));}
            try{List<String> ids=Store.saveGroup(records,urls,group.name);for(String id:ids)if(!existing.contains(id)){JSONObject r=Store.find(records,id);if(r!=null){Store.field(r,"paused",true);Store.field(r,"syncReviewPending",true);}}added++;}catch(IllegalArgumentException e){skipped++;}
        }
        SharedPreferences.Editor edit=p.edit().putString("searches",records.toString());
        if(profile.theme!=null)edit.putString("theme",profile.theme);
        if(profile.hasArea)edit.putString("radiusZip",profile.zip).putInt("radiusMiles",profile.miles).putBoolean("radiusEnabled",profile.radius);
        edit.apply();return new int[]{added,skipped};
    }
}


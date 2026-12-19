package com.baprecision.auctionwatch;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import org.json.*;
import java.util.*;
import java.util.regex.Pattern;

final class Store {
    static final int LIMIT=100;
    static final String FILE="auction_watch";
    static final Pattern RESTRICTED=Pattern.compile("\\b(firearms?|guns?|ammunition|ammo|rifles?|shotguns?|pistols?|revolvers?|handguns?|suppressors?|silencers?|weapons?|explosives?|grenades?|crossbows?|switchblades?|brass knuckles)\\b",Pattern.CASE_INSENSITIVE);
    static synchronized SharedPreferences prefs(Context c){
        SharedPreferences p=c.getSharedPreferences(FILE,Context.MODE_PRIVATE);
        // One-time upgrade: preserve the original Equip-Bid records, IDs and history.
        if(!p.getBoolean("equipOnlyMigration",false)){
            JSONArray original=array(p,"searches"),kept=new JSONArray();
            Set<String> removed=new HashSet<>();
            for(int i=0;i<original.length();i++){
                JSONObject item=original.optJSONObject(i);if(item==null)continue;
                if(automaticAllowed(item.optString("url")))kept.put(item);else removed.add(item.optString("id"));
            }
            JSONArray queue=array(p,"queue"),remaining=new JSONArray();
            for(int i=0;i<queue.length();i++)if(!removed.contains(queue.optString(i)))remaining.put(queue.opt(i));
            SharedPreferences.Editor edit=p.edit().putBoolean("equipOnlyMigration",true);
            if(kept.length()!=original.length())edit.putString("searches",kept.toString()).putString("queue",remaining.toString());
            edit.apply();
        }
        return p;
    }
    static JSONArray array(SharedPreferences p,String key){
        try{return new JSONArray(p.getString(key,"[]"));}catch(Exception e){return new JSONArray();}
    }
    static void put(SharedPreferences p,String key,JSONArray a){p.edit().putString(key,a.toString()).apply();}
    static boolean ordinary(String s){return !RESTRICTED.matcher(s.replace('-', ' ').replace('_',' ').replace('+',' ')).find();}
    static String site(String raw){
        try {Uri u=Uri.parse(raw);String h=u.getHost();if(!"https".equals(u.getScheme())||h==null||u.getPort()!=-1||u.getUserInfo()!=null)return "";
            if(Arrays.asList("equip-bid.com","www.equip-bid.com","ebauction.com","www.ebauction.com").contains(h))return "Equip-Bid";
        }catch(Exception ignored){}return "";
    }
    static String search(String text,String site){
        String t=text.trim();if(t.isEmpty()||!ordinary(t))return null;
        if(!t.startsWith("https://")){
            return Uri.parse("https://www.equip-bid.com/item").buildUpon().appendQueryParameter("searchText",t).appendQueryParameter("sorting","2").build().toString();
        }
        try{
            Uri u=Uri.parse(t);String s=site(t),path=u.getPath();
            if(!s.equals("Equip-Bid")||path==null||!path.matches("/item/?"))return null;
            if(!ordinary(path))return null;
            Uri.Builder b=u.buildUpon().fragment(null).clearQuery();
            for(String k:u.getQueryParameterNames())if(!Arrays.asList("page","pageNumber","pageNum","pn","pagenumber").contains(k)){
                for(String v:u.getQueryParameters(k)){if(!ordinary(v))return null;b.appendQueryParameter(k,v);}
            }return b.build().toString();
        }catch(Exception e){return null;}
    }
    static boolean sameSearch(String expected,String actual){
        try {
            if(site(expected).isEmpty()||site(actual).isEmpty())return false;
            String a=search(expected,""),b=search(actual,"");
            if(a==null||b==null||!site(a).equals(site(b)))return false;
            Uri x=Uri.parse(a),y=Uri.parse(b);
            if(!x.getPath().replaceAll("/+$","").equals(y.getPath().replaceAll("/+$","")))return false;
            for(String k:x.getQueryParameterNames()){
                List<String> want=new ArrayList<>(x.getQueryParameters(k)),got=new ArrayList<>(y.getQueryParameters(k));
                Collections.sort(want);Collections.sort(got);if(!want.equals(got))return false;
            }
            return true;
        }catch(Exception e){return false;}
    }
    static List<String> searchUrls(String text,String selection){
        String input=text.trim();
        if(input.isEmpty()||input.length()>2000||!ordinary(input))return Collections.emptyList();
        if(input.startsWith("https://")) {
            String url=search(input,"");
            return url==null?Collections.emptyList():Collections.singletonList(url);
        }
        if(input.length()>120||input.contains("://"))return Collections.emptyList();
        String url=search(input,selection);return url==null?Collections.emptyList():Collections.singletonList(url);
    }
    static String groupKey(JSONObject x){String id=x.optString("groupId");return id.isEmpty()?x.optString("id"):id;}
    static LinkedHashMap<String,List<JSONObject>> groups(JSONArray list){
        LinkedHashMap<String,List<JSONObject>> grouped=new LinkedHashMap<>();
        for(int i=0;i<list.length();i++){
            JSONObject x=list.optJSONObject(i);if(x!=null)grouped.computeIfAbsent(groupKey(x),k->new ArrayList<>()).add(x);
        }return grouped;
    }
    static List<JSONObject> members(JSONArray list,String group){return groups(list).getOrDefault(group,Collections.emptyList());}
    static List<String> saveGroup(JSONArray list,List<String> urls,String requestedName){
        if(urls.isEmpty()||urls.size()!=1)throw new IllegalArgumentException("Enter a supported ordinary-goods keyword or search URL.");
        Set<String> sourceSites=new HashSet<>();
        for(String url:urls)if(search(url,"")==null||!sourceSites.add(site(url)))throw new IllegalArgumentException("Invalid search.");
        List<JSONObject> existing=new ArrayList<>();Set<String> priorGroups=new HashSet<>();
        for(int i=0;i<list.length();i++){JSONObject x=list.optJSONObject(i);if(x!=null&&urls.contains(x.optString("url"))){existing.add(x);priorGroups.add(groupKey(x));}}
        if(urls.size()==1&&!existing.isEmpty())throw new IllegalArgumentException("Already saved.");
        for(int i=0;i<list.length();i++){JSONObject x=list.optJSONObject(i);if(x!=null&&priorGroups.contains(groupKey(x))&&!urls.contains(x.optString("url")))throw new IllegalArgumentException("This search already belongs to another saved group.");}
        if(groups(list).size()-priorGroups.size()+1>LIMIT)throw new IllegalArgumentException("100 searches maximum.");
        String group=existing.isEmpty()?UUID.randomUUID().toString():groupKey(existing.get(0));
        String name=existing.isEmpty()?requestedName:existing.get(0).optString("name",requestedName);
        name=name.trim();if(name.isEmpty())name="Saved search";if(name.length()>80)name=name.substring(0,80);
        List<String> ids=new ArrayList<>();Set<String> savedUrls=new HashSet<>();
        for(JSONObject x:existing){field(x,"groupId",group);field(x,"name",name);field(x,"paused",false);ids.add(x.optString("id"));savedUrls.add(x.optString("url"));}
        for(String url:urls)if(!savedUrls.contains(url)){
            JSONObject x=new JSONObject();String id=UUID.randomUUID().toString();field(x,"id",id);field(x,"groupId",group);field(x,"url",url);field(x,"name",name);field(x,"paused",false);list.put(x);ids.add(id);
        }
        return ids;
    }
    static JSONArray addQueue(JSONArray queue,Collection<String> ids){
        Set<String> unique=new LinkedHashSet<>();for(int i=0;i<queue.length();i++)unique.add(queue.optString(i));unique.addAll(ids);
        JSONArray result=new JSONArray();for(String id:unique)result.put(id);return result;
    }
    static boolean safeListing(String url,String name){
        String s=site(url);Uri u=Uri.parse(url);String path=u.getPath();return path!=null&&ordinary(path)&&ordinary(name)&&s.equals("Equip-Bid")&&path.matches("/item/[^/]+-\\d+/?");
    }
    static boolean safeImage(String raw){
        try{
            if(raw==null||raw.isEmpty()||raw.length()>2048)return false;
            java.net.URI u=new java.net.URI(raw);String host=u.getHost();
            if(!"https".equalsIgnoreCase(u.getScheme())||host==null||u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443))return false;
            host=host.toLowerCase(Locale.ROOT);
            return host.contains(".")&&!host.matches("[0-9.]+")&&!host.contains(":")&&!host.endsWith(".local")&&!host.endsWith(".localhost")&&!host.endsWith(".internal")&&!host.endsWith(".lan")&&!host.endsWith(".home");
        }catch(Exception e){return false;}
    }
    static String name(String url){
        Uri u=Uri.parse(url);String n=u.getQueryParameter("q");
        if(n==null)n=u.getQueryParameter("searchText");return n==null||n.isEmpty()?"Filtered items":n;
    }
    static JSONObject find(JSONArray list,String id){for(int i=0;i<list.length();i++){JSONObject x=list.optJSONObject(i);if(x!=null&&id.equals(x.optString("id")))return x;}return null;}
    static void field(JSONObject o,String k,Object v){try{o.put(k,v);}catch(Exception ignored){}}
    // Only the supported Equip-Bid marketplace is eligible for monitoring.
    static boolean automaticAllowed(String url){return "Equip-Bid".equals(site(url));}
    static boolean canMonitor(JSONObject item){return item!=null&&automaticAllowed(item.optString("url"))&&!item.optBoolean("paused")&&!item.optBoolean("accessBlocked");}
    static JSONArray automaticQueue(JSONArray list,JSONArray queue){
        JSONArray clean=new JSONArray();Set<String> seen=new HashSet<>();
        for(int i=0;i<queue.length();i++){String id=queue.optString(i);if(seen.add(id)&&canMonitor(find(list,id)))clean.put(id);}
        return clean;
    }
    static JSONArray enabledIds(JSONArray list){
        JSONArray q=new JSONArray();for(int i=0;i<list.length();i++){JSONObject x=list.optJSONObject(i);if(canMonitor(x))q.put(x.optString("id"));}return q;
    }
    static JSONArray without(JSONArray a,String id){
        JSONArray b=new JSONArray();for(int i=0;i<a.length();i++)if(!id.equals(a.optString(i)))b.put(a.opt(i));return b;
    }
    static JSONArray compare(JSONObject search,Collection<JSONObject> found){
        LinkedHashSet<String> old=new LinkedHashSet<>();
        JSONArray past=search.optJSONArray("seen");if(past!=null)for(int i=0;i<past.length();i++)old.add(past.optString(i));
        LinkedHashSet<String> seen=new LinkedHashSet<>();
        JSONArray fresh=new JSONArray(),unread=new JSONArray(),latest=new JSONArray();
        Map<String,JSONObject> current=new HashMap<>(),prior=new HashMap<>();
        JSONArray oldLatest=search.optJSONArray("latest");
        if(oldLatest!=null)for(int i=0;i<oldLatest.length();i++){JSONObject x=oldLatest.optJSONObject(i);if(x!=null)prior.put(x.optString("id"),x);}
        for(JSONObject x:found){String id=x.optString("id");
            if(!safeListing(x.optString("url"),x.optString("title")))continue;
            String photo=x.optString("imageUrl");
            if(!safeImage(photo)){
                JSONObject last=prior.get(id);String previous=last==null?"":last.optString("imageUrl");
                if(safeImage(previous))field(x,"imageUrl",previous);else x.remove("imageUrl");
            }
            current.put(id,x);latest.put(x);
            if(seen.add(id)&&search.optBoolean("initialized")&&!old.contains(id)){
                fresh.put(x);unread.put(x);
            }
        }
        JSONArray retained=new JSONArray();for(String id:seen)retained.put(id);int historical=0;for(String id:old){if(!seen.contains(id)&&historical<3000){retained.put(id);historical++;}}
        Set<String> ids=new HashSet<>();for(int i=0;i<unread.length();i++)ids.add(unread.optJSONObject(i).optString("id"));
        JSONArray prev=search.optJSONArray("unread");if(prev!=null)for(int i=0;i<prev.length();i++){JSONObject x=prev.optJSONObject(i);if(x!=null&&safeListing(x.optString("url"),x.optString("title"))&&ids.add(x.optString("id")))unread.put(current.getOrDefault(x.optString("id"),x));}
        field(search,"latest",latest);field(search,"seen",retained);field(search,"unread",unread);field(search,"initialized",true);return fresh;
    }
}

package com.baprecision.auctionwatch;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

final class GeoIndex {
    private static GeoIndex instance;
    private final Map<String,Point> zips=new HashMap<>(),cities=new HashMap<>();
    private String attribution="Offline postal-code coordinates from GeoNames.";
    private static final Pattern ZIP=Pattern.compile("(?<![0-9])([0-9]{5})(?:-[0-9]{4})?\\s*$");
    static final class Point {
        final double lat,lon;final String label;
        Point(double lat,double lon,String label){this.lat=lat;this.lon=lon;this.label=label;}
    }
    static final class Area {
        final boolean enabled;final String zip;final int miles;final Point origin;final GeoIndex index;
        Area(Context c){
            SharedPreferences p=Store.prefs(c);enabled=p.getBoolean("radiusEnabled",false);
            zip=p.getString("radiusZip","");miles=p.getInt("radiusMiles",50);
            index=(enabled||!zip.isEmpty())?get(c):null;origin=index==null?null:index.zip(zip);
        }
        double distance(JSONObject listing){
            if(origin==null||listing==null)return Double.NaN;
            Point dest=index.location(listing.optString("location"));if(dest==null)return Double.NaN;
            return DistanceMath.miles(origin.lat,origin.lon,dest.lat,dest.lon);
        }
        boolean includes(JSONObject listing){
            if(!enabled)return true;
            double d=distance(listing);return Double.isFinite(d)&&d<=miles;
        }
        JSONArray nearby(JSONArray items){
            JSONArray result=new JSONArray();if(items==null)return result;
            for(int i=0;i<items.length();i++){JSONObject listing=items.optJSONObject(i);if(listing!=null&&includes(listing))result.put(listing);}
            return result;
        }
        String description(){
            if(!enabled)return "All locations";
            if(origin==null)return "ZIP location unavailable — edit search area";
            return "Within "+miles+" miles of "+zip+" ("+origin.label+")";
        }
    }
    private GeoIndex(Context c){
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(c.getAssets().open("geo_index.tsv"),StandardCharsets.UTF_8))){
            String line;
            while((line=reader.readLine())!=null){
                String[] r=line.split("\\t",5);if(r.length!=5)continue;
                try {
                    Point pt=new Point(Double.parseDouble(r[2]),Double.parseDouble(r[3]),r[4]);
                    if("Z".equals(r[0]))zips.put(r[1],pt);else if("C".equals(r[0]))cities.put(r[1],pt);
                }catch(NumberFormatException ignored){}
            }
        }catch(IOException e){android.util.Log.w("AuctionSearchWatch","Offline location index unavailable",e);}
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(c.getAssets().open("geo_attribution.txt"),StandardCharsets.UTF_8))){
            String s=reader.readLine();if(s!=null)attribution=s;
        }catch(IOException ignored){}
    }
    static synchronized GeoIndex get(Context c){if(instance==null)instance=new GeoIndex(c.getApplicationContext());return instance;}
    Point zip(String zip){return zips.get(zip);}
    String attribution(){return attribution;}
    static String norm(String s){return Normalizer.normalize(s,Normalizer.Form.NFKD).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");}
    Point location(String raw){
        if(raw==null||raw.trim().isEmpty())return null;
        String text=raw.trim();
        Matcher m=ZIP.matcher(text);if(m.find()){Point p=zip(m.group(1));if(p!=null)return p;text=text.substring(0,m.start()).trim();}
        int comma=text.lastIndexOf(',');if(comma<1)return null;
        return cities.get(norm(text.substring(0,comma))+"|"+norm(text.substring(comma+1)));
    }
}

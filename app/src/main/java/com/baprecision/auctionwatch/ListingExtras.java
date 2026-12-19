package com.baprecision.auctionwatch;

import java.util.Locale;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** Local optional metadata, never a source of additional listing-page requests. */
final class ListingExtras {
    private static final Pattern ORDINARY_ITEM=Pattern.compile("\\b(?:desk|chair|sofa|couch|table|workbench|bookcase|bookshelf|dresser|nightstand|refrigerator|dishwasher|washing machine|microwave|toaster|stand mixer|sewing machine|air fryer|vacuum cleaner|computer monitor|laptop|3d printer|laser engraver|garden hose|lawn mower|planter|lamp|rug|wall art|coffee maker|cookware|glassware|housewares|tumbler|mug)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern EXCLUDED=Pattern.compile("\\b(?:firearms?|guns?|ammunition|ammo|rifles?|shotguns?|pistols?|revolvers?|handguns?|suppressors?|silencers?|weapons?|explosives?|grenades?|crossbows?|switchblades?|brass knuckles|tactical|cartridges?|receivers?|magazines?|glock|ar 15|ak 47|9mm|300 blk|assorted|mixed lot|mystery)\\b",Pattern.CASE_INSENSITIVE);
    private static boolean excluded(String value){return EXCLUDED.matcher(value.replace('-',' ').replace('_',' ').replace('+',' ')).find();}
    private static boolean ordinaryDetail(JSONObject item){
        if(item==null)return false;
        String title=item.optString("title"),url=item.optString("url");
        return Store.safeListing(url,title)&&ORDINARY_ITEM.matcher(title.replace('-',' ')).find()&&!excluded(title)&&!excluded(url);
    }
    static long bidCents(JSONObject item){
        if(!ordinaryDetail(item))return -1;
        Object n=item.opt("currentBidCents"),at=item.opt("bidCheckedAt");
        if(!(n instanceof Number)||!(at instanceof Number))return -1;
        double cents=((Number)n).doubleValue(),checked=((Number)at).doubleValue();
        if(!Double.isFinite(cents)||cents!=Math.rint(cents)||cents<0||cents>999999999||!Double.isFinite(checked)||checked!=Math.rint(checked)||checked<1577836800000L||checked>System.currentTimeMillis()+60000)return -1;
        return (long)cents;
    }
    static String lastPhoto(JSONObject item){
        if(!ordinaryDetail(item))return "";
        String url=item.optString("lastAlbumImageUrl");
        return Store.safeImage(url)&&!excluded(url)&&!url.equals(item.optString("imageUrl"))?url:"";
    }
    static void sanitize(JSONObject item){
        if(bidCents(item)<0){item.remove("currentBidCents");item.remove("bidCheckedAt");}
        String album=lastPhoto(item);
        if(album.isEmpty())item.remove("lastAlbumImageUrl");else Store.field(item,"lastAlbumImageUrl",album);
    }
    static String formatBid(long cents){
        return cents<0?"Price unavailable":String.format(Locale.US,"Current bid: $%,d.%02d",cents/100,cents%100);
    }
}

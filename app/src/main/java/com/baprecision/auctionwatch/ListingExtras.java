package com.baprecision.auctionwatch;

import java.util.Locale;
import org.json.JSONObject;

/** Local optional metadata, never a source of additional listing-page requests. */
final class ListingExtras {
    static long bidCents(JSONObject item){
        if(item==null||!Store.safeListing(item.optString("url"),item.optString("title")))return -1;
        Object n=item.opt("currentBidCents"),at=item.opt("bidCheckedAt");
        if(!(n instanceof Number)||!(at instanceof Number))return -1;
        double cents=((Number)n).doubleValue(),checked=((Number)at).doubleValue();
        if(!Double.isFinite(cents)||cents!=Math.rint(cents)||cents<0||cents>999999999||!Double.isFinite(checked)||checked!=Math.rint(checked)||checked<1577836800000L||checked>System.currentTimeMillis()+60000)return -1;
        return (long)cents;
    }
    static void sanitize(JSONObject item){
        if(bidCents(item)<0){item.remove("currentBidCents");item.remove("bidCheckedAt");}
        item.remove("lastAlbumImageUrl");
    }
    static String formatBid(long cents){
        return cents<0?"Price unavailable":String.format(Locale.US,"Current bid: $%,d.%02d",cents/100,cents%100);
    }
}

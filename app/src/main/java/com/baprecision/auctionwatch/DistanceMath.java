package com.baprecision.auctionwatch;

final class DistanceMath {
    private DistanceMath(){}
    static double miles(double lat1,double lon1,double lat2,double lon2){
        double dLat=Math.toRadians(lat2-lat1),dLon=Math.toRadians(lon2-lon1);
        double a=Math.sin(dLat/2)*Math.sin(dLat/2)+Math.cos(Math.toRadians(lat1))*Math.cos(Math.toRadians(lat2))*Math.sin(dLon/2)*Math.sin(dLon/2);
        a=Math.max(0,Math.min(1,a));
        return 3958.7613*2*Math.atan2(Math.sqrt(a),Math.sqrt(1-a));
    }
}

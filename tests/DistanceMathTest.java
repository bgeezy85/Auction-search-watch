package com.baprecision.auctionwatch;
public final class DistanceMathTest {
    public static void main(String[] args){
        if(DistanceMath.miles(0,0,0,0)!=0)throw new AssertionError("same point");
        double d=DistanceMath.miles(0,0,0,1);
        if(Math.abs(d-69.09)>0.2)throw new AssertionError("one degree "+d);
        double nearby=DistanceMath.miles(39.10,-94.58,38.92,-94.38);
        if(!(nearby>10&&nearby<20))throw new AssertionError("nearby distance "+nearby);
        if(DistanceMath.miles(39.10,-94.58,41.88,-87.63)<300)throw new AssertionError("distant point");
        System.out.println("Distance math tests passed");
    }
}

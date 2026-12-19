package com.baprecision.auctionwatch;

public final class ForegroundWifiWarningTest {
    private static void expect(boolean value,boolean expected,String message){
        if(value!=expected)throw new AssertionError(message);
    }
    public static void main(String[] args){
        ForegroundWifiWarning w=new ForegroundWifiWarning();
        expect(w.shouldWarn(false),false,"Background process must not warn");
        w.onStarted();
        expect(w.shouldWarn(false),true,"Cold launch without Wi-Fi");
        expect(w.shouldWarn(false),false,"Only once per visit");
        w.onStarted();w.onStopped(false);
        expect(w.shouldWarn(false),false,"Internal screen change does not trigger another warning");
        w.onStopped(false);w.onStarted();
        expect(w.shouldWarn(false),true,"Returning from another app without Wi-Fi warns again");
        w.onStopped(false);w.onStarted();
        expect(w.shouldWarn(true),false,"Connected Wi-Fi does not warn");
        w.onStopped(false);w.onStarted();
        expect(w.shouldWarn(false),true,"Return after Wi-Fi loss warns again");
        w.onStopped(true);w.onStarted();
        expect(w.shouldWarn(false),false,"Activity rotation is not a new app visit");
        System.out.println("Foreground Wi-Fi warning policy passed");
    }
}

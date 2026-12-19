package com.baprecision.auctionwatch;

/** Records one network warning decision per foreground visit, not per screen. */
final class ForegroundWifiWarning {
    private int started;
    private boolean checked;
    void onStarted(){started++;}
    void onStopped(boolean changingConfiguration){
        if(started>0)started--;
        if(started==0&&!changingConfiguration)checked=false;
    }
    boolean shouldWarn(boolean wifiConnected){
        if(checked||started==0)return false;
        checked=true;
        return !wifiConnected;
    }
}

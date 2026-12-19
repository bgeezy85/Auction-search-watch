package com.baprecision.auctionwatch;
import static com.baprecision.auctionwatch.SyncRequestQueue.Action.*;
public class SyncRequestQueueTest {
    private static void check(boolean enabled,boolean pending,boolean scan,boolean sync,SyncRequestQueue.Action expected){
        SyncRequestQueue.Action got=SyncRequestQueue.next(enabled,pending,scan,sync);
        if(got!=expected)throw new AssertionError("Expected "+expected+" but got "+got);
    }
    public static void main(String[] args){
        // Manual and periodic requests wait during scans, then start as soon as the scan finishes.
        check(true,true,true,false,WAIT_FOR_SCAN);
        check(true,true,false,false,START);
        // Additional taps during network sync must wait, then run on completion.
        check(true,true,false,true,WAIT_FOR_SYNC);
        check(true,true,true,true,WAIT_FOR_SCAN);
        check(true,true,false,false,START);
        // No pending work, even when scans finish, does not create extra network traffic.
        check(true,false,false,false,IDLE);
        check(true,false,true,true,IDLE);
        // Turning automatic sync off discards the pending request.
        check(false,true,true,true,DISABLED);
        check(false,true,false,false,DISABLED);
        System.out.println("Sync request scheduling fixtures passed.");
    }
}

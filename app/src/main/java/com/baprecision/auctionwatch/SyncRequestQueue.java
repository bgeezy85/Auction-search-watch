package com.baprecision.auctionwatch;

/** Pure decision logic used by the persistent settings-sync request queue. */
final class SyncRequestQueue {
    enum Action { DISABLED, IDLE, WAIT_FOR_SCAN, WAIT_FOR_SYNC, START }
    static Action next(boolean enabled, boolean pending, boolean scanning, boolean syncing) {
        if (!enabled) return Action.DISABLED;
        if (!pending) return Action.IDLE;
        if (scanning) return Action.WAIT_FOR_SCAN;
        if (syncing) return Action.WAIT_FOR_SYNC;
        return Action.START;
    }
}

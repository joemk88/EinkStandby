package io.github.joemk88.einkstandby;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Log;

/**
 * Stands in for com.xrz.standby's LogoProvider.
 *
 * Bigme's DisplayPowerController calls
 *   content://com.xrz.LogoProvider  "show_logo"  when the screen goes off (then waits 1500 ms)
 *   content://com.xrz.LogoProvider  "hide_logo"  on a real wake (not on "wake-up only" refreshes)
 */
public class LogoProvider extends ContentProvider {
    private static final String TAG = Prefs.TAG;
    private static final int SHELL_UID = 2000;

    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    public boolean onCreate() {
        Log.d(TAG, "provider created, pid " + Process.myPid());
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        int uid = Binder.getCallingUid();
        Log.d(TAG, "call: " + method + " from uid " + uid);
        // Accept only system_server (1000) and adb shell (2000, for manual testing).
        if (uid != Process.SYSTEM_UID && uid != SHELL_UID) {
            Log.w(TAG, "ignored call from uid " + uid);
            return new Bundle();
        }
        final Context ctx = getContext();
        if (ctx == null) return new Bundle();
        long token = Binder.clearCallingIdentity();
        try {
            if ("show_logo".equals(method)) {
                Prefs.setShowing(ctx, true);
                Prefs.setStandbyStartedAt(ctx, System.currentTimeMillis());
                SleepService.ensureEnabled(ctx);
                if (Prefs.mode(ctx) == Prefs.MODE_PICTURE) {
                    if (Prefs.picIntervalMin(ctx) == 0) Pictures.advance(ctx);
                    else Pictures.maybeAdvanceForTime(ctx);
                }
                // Close the control centre / notification panel first, or it stays on top.
                main.post(() -> Panels.closeAll(ctx));
                main.post(() -> StandbyActivity.launch(ctx, false));
                RefreshReceiver.scheduleNext(ctx);
            } else if ("hide_logo".equals(method)) {
                Prefs.setShowing(ctx, false);
                RefreshReceiver.cancel(ctx);
                main.post(StandbyActivity::finishCurrent);
            }
        } finally {
            Binder.restoreCallingIdentity(token);
        }
        return new Bundle();
    }

    // Unused ContentProvider methods.
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}

package io.github.joemk88.einkstandby;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

/**
 * One standby refresh:
 *  1. wake the screen with a wake lock tagged "com.xrz.screensaver" - Bigme's PowerManagerService
 *     treats that tag as "wake-up only": panel refreshes, front light stays off, touch stays
 *     disabled and hide_logo is NOT sent
 *  2. give widgets a few seconds to update, redraw notifications and the time stamp
 *  3. switch the screen off again (accessibility helper, like the power button)
 * Used for timed refreshes, picture changes and new notifications.
 */
final class Refresher {
    private static final String TAG = Prefs.TAG;
    /** Bigme-specific: PowerManagerService sets mIsWakeUpOnly for this exact tag. */
    private static final String WAKE_TAG = "com.xrz.screensaver";
    @SuppressWarnings("deprecation")
    private static final int WAKE_FLAGS = PowerManager.ACQUIRE_CAUSES_WAKEUP | PowerManager.FULL_WAKE_LOCK;
    private static final long COOLDOWN_MS = 3000;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static boolean busy;
    private static boolean retryQueued;
    private static long lastEnd;

    private Refresher() {}

    /**
     * Must be called on the main thread. done (may be null) runs when finished or skipped.
     * Lint wants wake lock tags like "app:tag", but this one must be exactly "com.xrz.screensaver":
     * it is the tag Bigme's power manager looks for to make the wake "wake-up only".
     */
    @SuppressLint("InvalidWakeLockTag")
    static void wakeAndRefresh(Context ctx, String why, Runnable done) {
        final Context c = ctx.getApplicationContext();
        if (!Prefs.isShowing(c)) {
            if (done != null) done.run();
            return;
        }
        PowerManager pm = c.getSystemService(PowerManager.class);
        if (pm.isInteractive() && !busy) {
            // Screen already on (user awake): just redraw what is cheap.
            StandbyActivity.refreshNotificationsCurrent();
            if (done != null) done.run();
            return;
        }
        if (QuietHours.isQuietNow(c)) {
            // Covers notification wakes; timed refreshes are already held back by scheduleNext.
            Log.d(TAG, "refresh (" + why + ") skipped: quiet hours");
            if (done != null) done.run();
            return;
        }
        if (inCall(c)) {
            Log.d(TAG, "refresh (" + why + ") skipped: call in progress");
            if (done != null) done.run();
            return;
        }
        if (busy || System.currentTimeMillis() - lastEnd < COOLDOWN_MS) {
            // A refresh is running or just finished; do one more shortly so nothing is missed.
            if (!retryQueued) {
                retryQueued = true;
                main.postDelayed(() -> {
                    retryQueued = false;
                    wakeAndRefresh(c, why + " (queued)", null);
                }, COOLDOWN_MS + 1000);
            }
            if (done != null) done.run();
            return;
        }

        busy = true;
        StandbyActivity.resetCovered();
        final int settleMs = Prefs.settleSeconds(c) * 1000;
        final PowerManager.WakeLock wl = pm.newWakeLock(WAKE_FLAGS, WAKE_TAG);
        wl.setReferenceCounted(false);
        wl.acquire(settleMs + 5000L);
        Log.d(TAG, "refresh (" + why + "): waking screen (wake-up only)");

        main.post(() -> {
            if (!StandbyActivity.isAlive()) {
                Log.d(TAG, "refresh: standby activity gone - relaunching");
                StandbyActivity.launch(c, false);
            }
        });
        main.postDelayed(() -> {
            try {
                StandbyActivity.refreshNotificationsCurrent();
                StandbyActivity.updateStampCurrent();
                if (StandbyActivity.isCovered()) {
                    // An alarm or call screen came up during the refresh: don't switch it off.
                    Log.d(TAG, "refresh: another app's screen is showing - leaving the screen on");
                } else {
                    RefreshReceiver.sleepNow(c);
                }
            } finally {
                if (wl.isHeld()) wl.release();
                busy = false;
                lastEnd = System.currentTimeMillis();
                if (done != null) done.run();
            }
        }, settleMs);
    }

    private static boolean inCall(Context c) {
        AudioManager am = c.getSystemService(AudioManager.class);
        if (am == null) return false;
        int m = am.getMode();
        return m == AudioManager.MODE_RINGTONE || m == AudioManager.MODE_IN_CALL
                || m == AudioManager.MODE_IN_COMMUNICATION;
    }
}

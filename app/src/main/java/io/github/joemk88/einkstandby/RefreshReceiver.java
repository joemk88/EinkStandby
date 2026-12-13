package io.github.joemk88.einkstandby;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import java.text.DateFormat;
import java.util.Calendar;
import java.util.Date;

/**
 * Timed refreshes while in standby: schedules the next alarm (refresh interval, picture change,
 * quiet hours) and hands each alarm to Refresher, which does the actual wake-up-only refresh.
 */
public class RefreshReceiver extends BroadcastReceiver {
    private static final String TAG = Prefs.TAG;
    static final String ACTION = "io.github.joemk88.einkstandby.REFRESH";

    private static PendingIntent pending(Context c) {
        Intent i = new Intent(c, RefreshReceiver.class).setAction(ACTION);
        return PendingIntent.getBroadcast(c, 0, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void scheduleNext(Context ctx) {
        Context c = ctx.getApplicationContext();
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = pending(c);
        am.cancel(pi);
        if (Prefs.mode(c) == Prefs.MODE_TRANSPARENT) {
            // A refresh would redraw over the lock screen instead of the last app, so none.
            Log.d(TAG, "transparent mode - no refresh");
            return;
        }
        long t = -1;
        int min = Prefs.refreshMinutes(c);
        if (min > 0) {
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            cal.add(Calendar.MINUTE, min);
            t = cal.getTimeInMillis();
        }
        long pic = Pictures.nextChangeAt(c);
        if (pic > 0) {
            pic = Math.max(pic, System.currentTimeMillis() + 30_000L);
            if (t < 0 || pic < t) t = pic;
        }
        if (t < 0) {
            Log.d(TAG, "nothing to refresh");
            return;
        }
        // Step aside for alarm clocks. Alarms go off on the minute, exactly when timed refreshes
        // happen; if both wake the phone together, the alarm's wake becomes our quiet "wake-up
        // only" wake (touch stays off, and we would switch the screen off under the alarm).
        AlarmManager.AlarmClockInfo alarmClock = am.getNextAlarmClock();
        if (alarmClock != null) {
            long at = alarmClock.getTriggerTime();
            if (t > at - 10_000L && t < at + 30_000L) {
                Log.d(TAG, "alarm clock at " + DateFormat.getTimeInstance().format(new Date(at))
                        + " - refresh moved after it");
                t = at + 30_000L;
            }
        }
        long quietEnd = QuietHours.endIfQuiet(c, t);
        if (quietEnd > 0) {
            Log.d(TAG, "quiet hours - holding refreshes until "
                    + DateFormat.getTimeInstance().format(new Date(quietEnd)));
            t = quietEnd;
        }
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
        }
        Log.d(TAG, "next refresh at " + DateFormat.getTimeInstance().format(new Date(t)));
    }

    static void cancel(Context ctx) {
        Context c = ctx.getApplicationContext();
        c.getSystemService(AlarmManager.class).cancel(pending(c));
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        final Context c = context.getApplicationContext();
        if (!Prefs.isShowing(c)) {
            Log.d(TAG, "refresh alarm but standby not showing - ignored");
            return;
        }
        // Pick the next picture first, so the redraw on wake shows it.
        Pictures.maybeAdvanceForTime(c);
        final PendingResult result = goAsync();
        Refresher.wakeAndRefresh(c, "alarm", () -> {
            scheduleNext(c);
            result.finish();
        });
    }

    /**
     * Screen off after a refresh. Prefers the accessibility helper (same as the power button, keeps
     * fingerprint unlock). Device admin lockNow() is only a fallback: Android then demands the PIN
     * on the next unlock ("locked by admin").
     */
    static void sleepNow(Context c) {
        if (SleepService.lockScreen()) {
            Log.d(TAG, "refresh: screen off (power-button style)");
            return;
        }
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        ComponentName admin = new ComponentName(c, AdminReceiver.class);
        if (dpm != null && dpm.isAdminActive(admin)) {
            try {
                dpm.lockNow();
                Log.w(TAG, "refresh: lockNow() fallback - next unlock will need the PIN");
            } catch (SecurityException e) {
                Log.e(TAG, "lockNow failed", e);
            }
        } else {
            Log.w(TAG, "no screen-off helper - screen stays on until the normal timeout");
        }
    }
}

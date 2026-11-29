package io.github.joemk88.einkstandby;

import android.content.Context;
import android.text.format.DateFormat;

import java.util.Calendar;

/**
 * Optional daily window (e.g. overnight) with no timed refreshes, picture changes or notification
 * wakes. The standby screen catches up with one refresh when the window ends.
 */
final class QuietHours {
    private QuietHours() {}

    /** If time t falls inside quiet hours, the time they end; otherwise -1. */
    static long endIfQuiet(Context c, long t) {
        if (!Prefs.quietOn(c)) return -1;
        int from = Prefs.quietFrom(c), to = Prefs.quietTo(c);
        if (from == to) return -1;
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(t);
        int m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
        // from < to: same-day window (13:00-15:00); otherwise it runs past midnight (22:00-07:00).
        boolean quiet = from < to ? (m >= from && m < to) : (m >= from || m < to);
        if (!quiet) return -1;
        cal.set(Calendar.HOUR_OF_DAY, to / 60);
        cal.set(Calendar.MINUTE, to % 60);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= t) cal.add(Calendar.DAY_OF_YEAR, 1);
        return cal.getTimeInMillis();
    }

    static boolean isQuietNow(Context c) {
        return endIfQuiet(c, System.currentTimeMillis()) > 0;
    }

    /** "22:00" or "10:00 PM", following the phone's 12/24-hour setting. */
    static String label(Context c, int minutes) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, minutes / 60);
        cal.set(Calendar.MINUTE, minutes % 60);
        return DateFormat.getTimeFormat(c).format(cal.getTime());
    }
}

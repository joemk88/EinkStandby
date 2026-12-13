package io.github.joemk88.einkstandby;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

import java.util.ArrayList;
import java.util.List;

final class Prefs {
    static final String TAG = "EinkStandby";
    static final int HOST_ID = 0x5EB1;

    static final int MODE_WIDGETS = 0;
    static final int MODE_PICTURE = 1;
    static final int MODE_TRANSPARENT = 2;

    static final int SCALE_FILL = 0;
    static final int SCALE_FIT = 1;

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("eink_standby", Context.MODE_PRIVATE);
    }

    // ---- mode & background ----
    static int mode(Context c) { return sp(c).getInt("mode", MODE_WIDGETS); }
    static void setMode(Context c, int v) { sp(c).edit().putInt("mode", v).apply(); }

    static int bgColor(Context c) { return sp(c).getInt("bg_color", Color.WHITE); }
    static void setBgColor(Context c, int v) { sp(c).edit().putInt("bg_color", v).apply(); }

    // ---- pictures ----
    static int picScale(Context c) { return sp(c).getInt("pic_scale", SCALE_FILL); }
    static void setPicScale(Context c, int v) { sp(c).edit().putInt("pic_scale", v).apply(); }

    /** Minutes between picture changes; 0 = change each time the device goes to sleep. */
    static int picIntervalMin(Context c) { return sp(c).getInt("pic_interval", 0); }
    static void setPicIntervalMin(Context c, int v) { sp(c).edit().putInt("pic_interval", v).apply(); }

    static boolean picShuffle(Context c) { return sp(c).getBoolean("pic_shuffle", false); }
    static void setPicShuffle(Context c, boolean v) { sp(c).edit().putBoolean("pic_shuffle", v).apply(); }

    /** Linked picture files (content URIs, re-read every time), newline separated. */
    static List<String> picLinks(Context c) {
        List<String> out = new ArrayList<>();
        for (String l : sp(c).getString("pic_links", "").split("\n")) if (!l.isEmpty()) out.add(l);
        return out;
    }
    static void setPicLinks(Context c, List<String> links) {
        sp(c).edit().putString("pic_links", String.join("\n", links)).apply();
    }

    /** Linked folder (tree URI) or null. Every picture in it is used, including new ones. */
    static String picFolder(Context c) { return sp(c).getString("pic_folder", null); }
    static void setPicFolder(Context c, String v) {
        if (v == null) sp(c).edit().remove("pic_folder").apply();
        else sp(c).edit().putString("pic_folder", v).apply();
    }

    /** Transparent mode: how much of the background colour is laid over the last screen (0-100). */
    static int transparentPct(Context c) { return sp(c).getInt("transparent_pct", 0); }
    static void setTransparentPct(Context c, int v) { sp(c).edit().putInt("transparent_pct", v).apply(); }

    static int picIndex(Context c) { return sp(c).getInt("pic_index", 0); }
    static long picChangedAt(Context c) { return sp(c).getLong("pic_changed_at", 0L); }
    static void setPicIndex(Context c, int idx, long at) {
        sp(c).edit().putInt("pic_index", idx).putLong("pic_changed_at", at).apply();
    }

    // ---- refresh ----
    /** Refresh interval in minutes; 0 = never. */
    static int refreshMinutes(Context c) { return sp(c).getInt("refresh_min", 1); }
    static void setRefreshMinutes(Context c, int v) { sp(c).edit().putInt("refresh_min", v).apply(); }

    /** Seconds to keep the screen awake so widgets can update before going back to sleep. */
    static int settleSeconds(Context c) { return Math.max(1, Math.min(8, sp(c).getInt("settle_s", 3))); }
    static void setSettleSeconds(Context c, int v) { sp(c).edit().putInt("settle_s", v).apply(); }

    /** Send each widget app an update request on every refresh (helps clocks; may use more battery). */
    static boolean nudgeWidgets(Context c) { return sp(c).getBoolean("nudge", true); }
    static void setNudgeWidgets(Context c, boolean v) { sp(c).edit().putBoolean("nudge", v).apply(); }

    static boolean showStamp(Context c) { return sp(c).getBoolean("show_stamp", false); }
    static void setShowStamp(Context c, boolean v) { sp(c).edit().putBoolean("show_stamp", v).apply(); }

    // ---- notification font (NotifFont.SYSTEM / SANS / SERIF / MONO / CUSTOM) ----
    static int notifFont(Context c) { return sp(c).getInt("notif_font", NotifFont.SYSTEM); }
    static void setNotifFont(Context c, int v) { sp(c).edit().putInt("notif_font", v).apply(); }
    static String notifFontName(Context c) { return sp(c).getString("notif_font_name", null); }
    static void setNotifFontName(Context c, String v) { sp(c).edit().putString("notif_font_name", v).apply(); }

    // ---- quiet hours (minutes after midnight) ----
    static boolean quietOn(Context c) { return sp(c).getBoolean("quiet_on", false); }
    static void setQuietOn(Context c, boolean v) { sp(c).edit().putBoolean("quiet_on", v).apply(); }
    static int quietFrom(Context c) { return sp(c).getInt("quiet_from", 22 * 60); }
    static void setQuietFrom(Context c, int v) { sp(c).edit().putInt("quiet_from", v).apply(); }
    static int quietTo(Context c) { return sp(c).getInt("quiet_to", 7 * 60); }
    static void setQuietTo(Context c, int v) { sp(c).edit().putInt("quiet_to", v).apply(); }

    // ---- notifications ----
    static boolean notifEnabled(Context c) { return sp(c).getBoolean("notif_on", true); }
    static void setNotifEnabled(Context c, boolean v) { sp(c).edit().putBoolean("notif_on", v).apply(); }

    /** true = only notifications that arrived after the device went to sleep (like the stock app). */
    static boolean notifOnlyNew(Context c) { return sp(c).getBoolean("notif_only_new", true); }
    static void setNotifOnlyNew(Context c, boolean v) { sp(c).edit().putBoolean("notif_only_new", v).apply(); }

    static boolean notifWake(Context c) { return sp(c).getBoolean("notif_wake", true); }
    static void setNotifWake(Context c, boolean v) { sp(c).edit().putBoolean("notif_wake", v).apply(); }

    static boolean notifShowText(Context c) { return sp(c).getBoolean("notif_text", true); }
    static void setNotifShowText(Context c, boolean v) { sp(c).edit().putBoolean("notif_text", v).apply(); }

    static final int GROUP_MESSAGE = 0;
    static final int GROUP_SENDER = 1;
    static final int GROUP_APP = 2;

    /** How notifications are grouped into cards: per message, per sender/chat, or per app. */
    static int notifGroup(Context c) { return sp(c).getInt("notif_group", GROUP_APP); }
    static void setNotifGroup(Context c, int v) { sp(c).edit().putInt("notif_group", v).apply(); }

    /** Maximum number of cards shown. */
    static int notifMax(Context c) { return sp(c).getInt("notif_max", 4); }
    static void setNotifMax(Context c, int v) { sp(c).edit().putInt("notif_max", v).apply(); }

    static int[] notifRect(Context c) { return parseRect(sp(c).getString("r_notif", null)); }
    static void clearNotifRect(Context c) { sp(c).edit().remove("r_notif").apply(); }
    static boolean flag(Context c, String k) { return sp(c).getBoolean(k, false); }
    static void setFlag(Context c, String k) { sp(c).edit().putBoolean(k, true).apply(); }
    static void setNotifRect(Context c, int x, int y, int w, int h) {
        sp(c).edit().putString("r_notif", x + "," + y + "," + w + "," + h).apply();
    }

    /** When standby last started (show_logo). */
    static long standbyStartedAt(Context c) { return sp(c).getLong("standby_at", 0L); }
    static void setStandbyStartedAt(Context c, long v) { sp(c).edit().putLong("standby_at", v).apply(); }

    // ---- state ----
    /** True between show_logo and hide_logo. */
    static boolean isShowing(Context c) { return sp(c).getBoolean("showing", false); }
    static void setShowing(Context c, boolean v) { sp(c).edit().putBoolean("showing", v).commit(); }

    // ---- widgets ----
    static List<Integer> widgetIds(Context c) {
        List<Integer> out = new ArrayList<>();
        String s = sp(c).getString("widgets", "");
        for (String p : s.split(",")) {
            if (p.isEmpty()) continue;
            try { out.add(Integer.parseInt(p)); } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    static void setWidgetIds(Context c, List<Integer> ids) {
        StringBuilder b = new StringBuilder();
        for (int id : ids) {
            if (b.length() > 0) b.append(',');
            b.append(id);
        }
        sp(c).edit().putString("widgets", b.toString()).apply();
    }

    /** Legacy (v0.2-0.5) stacked height; used only to migrate to positioned layout. */
    static int widgetHeightDp(Context c, int id, int def) { return sp(c).getInt("h_" + id, def); }

    /** Widget position and size in dp: {x, y, w, h}, or null if not placed yet. */
    static int[] widgetRect(Context c, int id) {
        return parseRect(sp(c).getString("r_" + id, null));
    }

    private static int[] parseRect(String s) {
        if (s == null) return null;
        String[] p = s.split(",");
        if (p.length != 4) return null;
        try {
            return new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]),
                    Integer.parseInt(p[2]), Integer.parseInt(p[3])};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static void setWidgetRect(Context c, int id, int x, int y, int w, int h) {
        sp(c).edit().putString("r_" + id, x + "," + y + "," + w + "," + h).apply();
    }

    static void forgetWidget(Context c, int id) {
        sp(c).edit().remove("h_" + id).remove("r_" + id).apply();
    }
}

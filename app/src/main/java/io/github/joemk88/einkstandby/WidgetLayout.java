package io.github.joemk88.einkstandby;

import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.view.WindowManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Positions of widgets on the standby screen, in dp. */
final class WidgetLayout {
    static final int GRID_DP = 8;
    static final int MIN_DP = 40;

    private WidgetLayout() {}

    static float density(Context c) {
        return c.getResources().getDisplayMetrics().density;
    }

    /** Full physical screen size in dp (standby and editor are both full-screen). */
    static int[] screenDp(Context c) {
        WindowManager wm = c.getSystemService(WindowManager.class);
        Rect b = wm.getMaximumWindowMetrics().getBounds();
        float d = density(c);
        return new int[]{Math.round(b.width() / d), Math.round(b.height() / d)};
    }

    static int defaultHeightDp(Context c, AppWidgetProviderInfo info) {
        int minDp = Math.round(info.minHeight / density(c));
        return Math.max(100, minDp);
    }

    /** Gives every widget without a saved position one (stacked; centred if it is the first layout). */
    static void ensureRects(Context c) {
        List<Integer> ids = Prefs.widgetIds(c);
        AppWidgetManager awm = AppWidgetManager.getInstance(c);
        int[] scr = screenDp(c);
        int sw = scr[0], sh = scr[1];

        int bottom = 0;
        boolean anyPlaced = false;
        List<Integer> unplaced = new ArrayList<>();
        List<Integer> heights = new ArrayList<>();
        for (int id : ids) {
            int[] r = Prefs.widgetRect(c, id);
            if (r != null) {
                anyPlaced = true;
                bottom = Math.max(bottom, r[1] + r[3]);
            } else {
                AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
                int def = info != null ? defaultHeightDp(c, info) : 120;
                unplaced.add(id);
                heights.add(Math.min(sh, Prefs.widgetHeightDp(c, id, def)));
            }
        }
        if (unplaced.isEmpty()) return;

        int gap = 16;
        int y;
        if (!anyPlaced) {
            int total = 0;
            for (int h : heights) total += h;
            total += gap * (heights.size() - 1);
            y = Math.max(0, (sh - total) / 2);
        } else {
            y = bottom + gap;
        }
        for (int i = 0; i < unplaced.size(); i++) {
            int h = heights.get(i);
            if (y + h > sh) y = Math.max(0, sh - h);
            Prefs.setWidgetRect(c, unplaced.get(i), 16, snap(y), sw - 32, h);
            y += h + gap;
        }
    }

    static int snap(int v) {
        return Math.round(v / (float) GRID_DP) * GRID_DP;
    }

    /** Tells the widget app the size it is shown at, so it can pick the right layout. */
    @SuppressWarnings("deprecation")
    static void applySize(AppWidgetHostView v, int wDp, int hDp) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            v.updateAppWidgetSize(new Bundle(), Collections.singletonList(new SizeF(wDp, hDp)));
        } else {
            v.updateAppWidgetSize(new Bundle(), wDp, hDp, wDp, hDp);
        }
    }

    /** Notification panel position; defaults to the middle of the screen. */
    static int[] notifRect(Context c) {
        int[] scr = screenDp(c);
        int h = 260;
        if (!Prefs.flag(c, "notif_rect_v2")) {
            // v0.8 placed it at the bottom by default; move it to the middle unless it was moved by hand.
            int[] old = Prefs.notifRect(c);
            if (old != null && old[0] == 16 && old[2] == scr[0] - 32 && old[3] == h
                    && old[1] == snap(Math.max(0, scr[1] - h - 24))) {
                Prefs.clearNotifRect(c);
            }
            Prefs.setFlag(c, "notif_rect_v2");
        }
        int[] r = Prefs.notifRect(c);
        if (r != null) return r;
        Prefs.setNotifRect(c, 16, snap(Math.max(0, (scr[1] - h) / 2)), scr[0] - 32, h);
        return Prefs.notifRect(c);
    }
}

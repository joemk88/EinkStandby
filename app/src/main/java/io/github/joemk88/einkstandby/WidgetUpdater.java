package io.github.joemk88.einkstandby;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.util.List;

/** Asks widget apps to redraw our widgets (explicit APPWIDGET_UPDATE broadcast, as launchers do). */
final class WidgetUpdater {
    private WidgetUpdater() {}

    static void requestUpdate(Context c, int id) {
        AppWidgetProviderInfo info = AppWidgetManager.getInstance(c).getAppWidgetInfo(id);
        if (info == null) return;
        Intent i = new Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .setComponent(info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, new int[]{id});
        try {
            c.sendBroadcast(i);
            Log.d(Prefs.TAG, "update requested: widget " + id + " " + info.provider.flattenToShortString());
        } catch (Exception e) {
            Log.w(Prefs.TAG, "update request failed for " + id + ": " + e);
        }
    }

    static void requestAll(Context c) {
        List<Integer> ids = Prefs.widgetIds(c);
        for (int id : ids) requestUpdate(c, id);
    }
}

package io.github.joemk88.einkstandby;

import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.widget.RemoteViews;

/** AppWidgetHost whose views remember whether the widget's app has sent any content. */
class EinkWidgetHost extends AppWidgetHost {
    EinkWidgetHost(Context c) {
        super(c.getApplicationContext(), Prefs.HOST_ID);
    }

    @Override
    protected AppWidgetHostView onCreateView(Context context, int appWidgetId, AppWidgetProviderInfo appWidget) {
        return new TrackingView(context);
    }

    static class TrackingView extends AppWidgetHostView {
        boolean hasContent;

        TrackingView(Context c) {
            super(c);
        }

        @Override
        public void updateAppWidget(RemoteViews remoteViews) {
            hasContent = remoteViews != null;
            super.updateAppWidget(remoteViews);
        }
    }

    static boolean hasContent(AppWidgetHostView v) {
        return !(v instanceof TrackingView) || ((TrackingView) v).hasContent;
    }
}

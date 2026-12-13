package io.github.joemk88.einkstandby;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.Process;
import android.os.UserHandle;
import android.util.Log;
import android.widget.Toast;

import java.util.List;

/** Shared "add widget" flow: pick -> bind (permission) -> app's own setup screen -> save. */
abstract class WidgetFlowActivity extends Activity {
    protected static final String TAG = Prefs.TAG;
    static final int REQ_BIND = 101;
    static final int REQ_CONFIG = 102;
    static final int REQ_PICK = 103;
    static final int REQ_RECONFIG = 104;

    protected AppWidgetHost host;
    protected AppWidgetManager awm;
    protected int pendingId = -1;
    /** Widget whose settings were opened from the settings button, and when. */
    private int reconfigId = -1;
    private long reconfigAt;
    /** A settings screen that closes faster than this showed nothing: tap the widget instead. */
    private static final long CLOSED_AT_ONCE_MS = 1000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        host = new EinkWidgetHost(this);
        awm = AppWidgetManager.getInstance(this);
        if (savedInstanceState != null) pendingId = savedInstanceState.getInt("pending_id", -1);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("pending_id", pendingId);
    }

    /** Called after a widget was added, removed or set up again. */
    protected abstract void onWidgetsChanged();

    /** Results this class does not handle. */
    protected void onOtherResult(int requestCode, int resultCode, Intent data) {}

    /** The live widget view on this screen for a widget id, or null. Used to tap it from code. */
    protected AppWidgetHostView hostViewFor(int id) {
        return null;
    }

    /**
     * The settings button. Opens the widget app's own settings screen when it has one; otherwise
     * (or if that screen closes straight away without showing anything) it taps the widget, which
     * is how widgets like KWGT open their editor.
     */
    protected void openWidgetSettings(int id) {
        reconfigId = id;
        reconfigAt = SystemClock.uptimeMillis();
        if (launchConfigure(id, REQ_RECONFIG, true)) return;
        reconfigId = -1;
        tapWidget(id);
    }

    private void tapWidget(int id) {
        AppWidgetHostView v = hostViewFor(id);
        if (v != null && WidgetTap.tap(v)) {
            Log.d(TAG, "settings for widget " + id + ": tapped the widget");
            return;
        }
        Toast.makeText(this, "This widget has no settings here. Change it in its own app.",
                Toast.LENGTH_LONG).show();
    }

    protected void pickWidget() {
        startActivityForResult(new Intent(this, WidgetPickerActivity.class), REQ_PICK);
    }

    protected void bindWidget(ComponentName provider, UserHandle profile) {
        pendingId = host.allocateAppWidgetId();
        boolean ok;
        try {
            ok = awm.bindAppWidgetIdIfAllowed(pendingId, profile, provider, null);
        } catch (Exception e) {
            Log.e(TAG, "bind failed for " + provider, e);
            host.deleteAppWidgetId(pendingId);
            pendingId = -1;
            return;
        }
        Log.d(TAG, "bind " + provider.flattenToShortString() + " id=" + pendingId + " allowed=" + ok);
        if (ok) {
            configureOrAdd(pendingId);
        } else {
            Intent i = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingId)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, profile);
            try {
                startActivityForResult(i, REQ_BIND);
            } catch (ActivityNotFoundException e) {
                Log.e(TAG, "bind dialog not available", e);
                host.deleteAppWidgetId(pendingId);
                pendingId = -1;
            }
        }
    }

    protected void configureOrAdd(int id) {
        if (!launchConfigure(id, REQ_CONFIG)) addWidget(id);
    }

    /**
     * Opens the widget app's own settings screen: direct launch first (works for exported screens,
     * the reliable route on this ROM), then the system IntentSender route.
     */
    protected boolean launchConfigure(int id, int requestCode) {
        return launchConfigure(id, requestCode, false);
    }

    /** quiet = there is a fallback, so no error message if it can't be opened. */
    protected boolean launchConfigure(int id, int requestCode, boolean quiet) {
        AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
        if (info == null || info.configure == null) return false;
        String what = info.configure.flattenToShortString();
        try {
            ActivityInfo ai = getPackageManager().getActivityInfo(info.configure, 0);
            if (ai.exported) {
                Intent i = new Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                        .setComponent(info.configure)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
                startActivityForResult(i, requestCode);
                Log.d(TAG, "configure (direct) " + what + " for id " + id);
                return true;
            }
        } catch (Exception e) {
            Log.w(TAG, "direct configure failed for " + what, e);
        }
        try {
            host.startAppWidgetConfigureActivityForResult(this, id, 0, requestCode, null);
            Log.d(TAG, "configure (system) " + what + " for id " + id);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "configure failed for " + what, e);
            if (!quiet) Toast.makeText(this, "Couldn't open widget settings: " + e.getClass().getSimpleName(),
                    Toast.LENGTH_LONG).show();
            return false;
        }
    }

    protected void addWidget(int id) {
        List<Integer> ids = Prefs.widgetIds(this);
        if (!ids.contains(id)) ids.add(id);
        Prefs.setWidgetIds(this, ids);
        WidgetLayout.ensureRects(this);
        pendingId = -1;
        WidgetUpdater.requestUpdate(this, id);
        onWidgetsChanged();
    }

    protected void removeWidget(int id) {
        List<Integer> ids = Prefs.widgetIds(this);
        ids.remove(Integer.valueOf(id));
        Prefs.setWidgetIds(this, ids);
        Prefs.forgetWidget(this, id);
        host.deleteAppWidgetId(id);
        onWidgetsChanged();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        Log.d(TAG, "result req=" + requestCode + " code=" + resultCode + " pending=" + pendingId);
        switch (requestCode) {
            case REQ_PICK:
                if (resultCode == RESULT_OK && data != null) {
                    ComponentName cn = data.getParcelableExtra(WidgetPickerActivity.EXTRA_PROVIDER);
                    UserHandle profile = data.getParcelableExtra(WidgetPickerActivity.EXTRA_PROFILE);
                    if (cn != null) bindWidget(cn, profile != null ? profile : Process.myUserHandle());
                }
                return;
            case REQ_RECONFIG:
                if (reconfigId != -1 && SystemClock.uptimeMillis() - reconfigAt < CLOSED_AT_ONCE_MS) {
                    Log.d(TAG, "settings screen for widget " + reconfigId + " closed at once");
                    tapWidget(reconfigId);
                }
                reconfigId = -1;
                WidgetUpdater.requestAll(this);
                onWidgetsChanged();
                return;
            case REQ_BIND:
                if (pendingId == -1) return;
                if (resultCode == RESULT_OK) {
                    configureOrAdd(pendingId);
                } else {
                    host.deleteAppWidgetId(pendingId);
                    pendingId = -1;
                }
                return;
            case REQ_CONFIG:
                if (pendingId == -1) return;
                // Some apps report "cancelled" even though setup worked; keep the widget if bound.
                if (resultCode == RESULT_OK || awm.getAppWidgetInfo(pendingId) != null) {
                    if (resultCode != RESULT_OK) {
                        Toast.makeText(this, "Widget added. If it looks empty, tap its settings button to set it up.",
                                Toast.LENGTH_LONG).show();
                    }
                    addWidget(pendingId);
                } else {
                    host.deleteAppWidgetId(pendingId);
                    pendingId = -1;
                }
                return;
            default:
                onOtherResult(requestCode, resultCode, data);
        }
    }
}

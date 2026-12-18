package io.github.joemk88.einkstandby;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The standby screen: background (colour / picture / transparent) with the user's widgets placed
 * on top at their saved positions. Shown above the PIN lock screen (setShowWhenLocked).
 */
public class StandbyActivity extends Activity {
    private static final String TAG = Prefs.TAG;
    static final String EXTRA_PREVIEW = "preview";

    private static WeakReference<StandbyActivity> current = new WeakReference<>(null);

    private AppWidgetHost host;
    private FrameLayout root;
    private ImageView bg;
    private FrameLayout canvas;
    private TextView stamp;
    private NotifPanel notifPanel;
    private boolean preview;

    static Class<? extends StandbyActivity> classFor(Context c) {
        return Prefs.mode(c) == Prefs.MODE_TRANSPARENT
                ? TransparentStandbyActivity.class : StandbyActivity.class;
    }

    static void launch(Context c, boolean preview) {
        Intent i = new Intent(c, classFor(c))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(EXTRA_PREVIEW, preview);
        try {
            c.startActivity(i);
        } catch (Exception e) {
            Log.e(TAG, "could not start standby activity", e);
        }
    }

    /** True while another app's screen (alarm, call) is on top of standby with the screen on. */
    private static volatile boolean covered;

    static boolean isCovered() {
        return covered;
    }

    /** Start of a refresh: only something that comes up during this refresh counts. */
    static void resetCovered() {
        covered = false;
    }

    static boolean isAlive() {
        StandbyActivity a = current.get();
        return a != null && !a.isFinishing() && !a.isDestroyed();
    }

    static void finishCurrent() {
        StandbyActivity a = current.get();
        if (a != null && !a.isFinishing()) {
            a.finish();
            a.overridePendingTransition(0, 0);
        }
    }

    static void refreshNotificationsCurrent() {
        StandbyActivity a = current.get();
        if (a != null && a.notifPanel != null) a.notifPanel.update();
    }

    static void updateStampCurrent() {
        StandbyActivity a = current.get();
        if (a != null) a.updateStamp();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        current = new WeakReference<>(this);
        getWindow().setWindowAnimations(0);
        WindowManager.LayoutParams wlp = getWindow().getAttributes();
        wlp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        getWindow().setAttributes(wlp);

        host = new EinkWidgetHost(this);

        root = new FrameLayout(this);
        bg = new ImageView(this);
        root.addView(bg, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        canvas = new FrameLayout(this);
        root.addView(canvas, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        stamp = new TextView(this);
        stamp.setTextColor(Color.BLACK);
        stamp.setBackgroundColor(0xDDFFFFFF);
        stamp.setTextSize(12);
        stamp.setPadding(dp(6), dp(2), dp(6), dp(2));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        slp.bottomMargin = dp(16);
        root.addView(stamp, slp);

        // In preview, tap the background to close.
        root.setOnClickListener(v -> { if (preview) finish(); });

        setContentView(root);
        // If Android shows the status bar for a moment (e.g. around the lock screen), its strip
        // must be see-through: the theme's light bar colour would freeze on e-ink as a white strip.
        android.view.Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.setStatusBarContrastEnforced(false);
        w.setNavigationBarContrastEnforced(false);
        w.setDecorFitsSystemWindows(false);
        hideBars();
        applyIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyIntent(intent);
    }

    private void applyIntent(Intent intent) {
        preview = intent != null && intent.getBooleanExtra(EXTRA_PREVIEW, false);
        // Real standby must draw above the PIN lock screen; preview should not.
        setShowWhenLocked(!preview);
        Log.d(TAG, getClass().getSimpleName() + " " + (preview ? "preview" : "standby"));
    }

    @Override
    protected void onStart() {
        super.onStart();
        try {
            host.startListening();
        } catch (Exception e) {
            Log.e(TAG, "startListening failed", e);
        }
        rebuild();
    }

    @Override
    protected void onResume() {
        super.onResume();
        covered = false;
        hideBars();
        // No focus shortly after showing = a system panel (control centre) is still on top.
        if (!preview) {
            root.postDelayed(() -> {
                if (!isFinishing() && !hasWindowFocus()) {
                    Log.d(TAG, "standby has no focus - closing the pull-down panel");
                    Panels.closeAll(this);
                }
            }, 300);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideBars(); // the system can bring the bars back when focus returns
    }

    /** Status and navigation bars off. */
    private void hideBars() {
        WindowInsetsController ic = getWindow().getInsetsController();
        if (ic != null) {
            ic.hide(WindowInsets.Type.systemBars());
            ic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Paused while the screen is on and we're not closing: something came up over us.
        android.os.PowerManager pm = getSystemService(android.os.PowerManager.class);
        if (!isFinishing() && pm != null && pm.isInteractive()) covered = true;
    }

    @Override
    protected void onStop() {
        super.onStop();
        try {
            host.stopListening();
        } catch (Exception e) {
            Log.e(TAG, "stopListening failed", e);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (current.get() == this) current.clear();
    }

    /** Background plus all widgets, recreated from the system's latest cached widget content. */
    private void rebuild() {
        long t0 = System.currentTimeMillis();
        StandbyBackground.apply(this, root, bg);
        canvas.removeAllViews();
        WidgetLayout.ensureRects(this);
        AppWidgetManager awm = AppWidgetManager.getInstance(this);
        List<Integer> ids = Prefs.widgetIds(this);
        int shown = 0;
        for (int id : ids) {
            AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
            int[] r = Prefs.widgetRect(this, id);
            if (info == null || r == null) {
                Log.w(TAG, "widget " + id + " skipped (provider " + (info == null ? "missing" : "ok") + ")");
                continue;
            }
            try {
                // Activity context (themed) - widgets using theme attributes fail with the app context.
                AppWidgetHostView v = host.createView(this, id, info);
                WidgetLayout.applySize(v, r[2], r[3]);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(r[2]), dp(r[3]));
                lp.gravity = Gravity.TOP | Gravity.START;
                lp.leftMargin = dp(r[0]);
                lp.topMargin = dp(r[1]);
                canvas.addView(v, lp);
                Log.d(TAG, "widget " + id + " " + info.provider.flattenToShortString()
                        + " at " + r[0] + "," + r[1] + " " + r[2] + "x" + r[3] + "dp content="
                        + EinkWidgetHost.hasContent(v));
                shown++;
            } catch (Exception e) {
                Log.e(TAG, "createView failed for widget " + id, e);
            }
        }
        notifPanel = null;
        if (Prefs.notifEnabled(this)) {
            int[] nr = WidgetLayout.notifRect(this);
            notifPanel = new NotifPanel(this, preview);
            FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(dp(nr[2]), dp(nr[3]));
            nlp.gravity = Gravity.TOP | Gravity.START;
            nlp.leftMargin = dp(nr[0]);
            nlp.topMargin = dp(nr[1]);
            canvas.addView(notifPanel, nlp);
            notifPanel.setBox(dp(nr[2]), dp(nr[3]));
        }
        if (shown == 0 && Prefs.mode(this) == Prefs.MODE_WIDGETS) {
            TextView t = new TextView(this);
            t.setText("Eink Standby\n\nOpen the Eink Standby app to add widgets");
            t.setTextColor(Prefs.bgColor(this) == Color.BLACK ? Color.WHITE : Color.BLACK);
            t.setTextSize(24);
            t.setGravity(Gravity.CENTER);
            canvas.addView(t, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER));
        }
        updateStamp();
        if (!preview && Prefs.nudgeWidgets(this)) WidgetUpdater.requestAll(this);
        Log.d(TAG, "rebuilt mode=" + Prefs.mode(this) + " widgets=" + shown + " in "
                + (System.currentTimeMillis() - t0) + " ms");
    }

    private void updateStamp() {
        if (Prefs.showStamp(this)) {
            stamp.setVisibility(View.VISIBLE);
            stamp.setText("Refreshed " + new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()));
        } else {
            stamp.setVisibility(View.GONE);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}

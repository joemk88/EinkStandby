package io.github.joemk88.einkstandby;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.UserHandle;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RemoteViews;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Widget picker with previews (preview layout, preview image, or app icon as a fallback). */
public class WidgetPickerActivity extends Activity {
    private static final String TAG = Prefs.TAG;
    static final String EXTRA_PROVIDER = "provider";
    static final String EXTRA_PROFILE = "profile";

    private LinearLayout col;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Add widget");
        ScrollView scroll = new ScrollView(this);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        col.setPadding(pad, pad, pad, pad);
        scroll.addView(col);
        TextView loading = new TextView(this);
        loading.setText("Loading widgets…");
        loading.setTextSize(16);
        col.addView(loading);
        setContentView(scroll);
        col.post(this::populate);
    }

    private void populate() {
        col.removeAllViews();
        final PackageManager pm = getPackageManager();
        AppWidgetManager awm = AppWidgetManager.getInstance(this);
        List<AppWidgetProviderInfo> infos = new ArrayList<>(awm.getInstalledProviders());
        infos.sort(Comparator.comparing((AppWidgetProviderInfo i) -> appLabel(pm, i.provider.getPackageName()).toLowerCase())
                .thenComparing(i -> String.valueOf(i.loadLabel(pm)).toLowerCase()));

        // Group by app; previews are only built when a group is opened.
        Set<ComponentName> listed = new HashSet<>();
        java.util.LinkedHashMap<String, List<AppWidgetProviderInfo>> byApp = new java.util.LinkedHashMap<>();
        for (AppWidgetProviderInfo info : infos) {
            listed.add(info.provider);
            byApp.computeIfAbsent(info.provider.getPackageName(), k -> new ArrayList<>()).add(info);
        }
        TextView hint = new TextView(this);
        hint.setText("Tap an app to see its widgets.");
        hint.setPadding(0, 0, 0, dp(8));
        col.addView(hint);
        for (java.util.Map.Entry<String, List<AppWidgetProviderInfo>> e : byApp.entrySet()) {
            final List<AppWidgetProviderInfo> list = e.getValue();
            Drawable icon = null;
            try { icon = pm.getApplicationIcon(e.getKey()); } catch (PackageManager.NameNotFoundException ignored) {}
            addGroup(appLabel(pm, e.getKey()), icon, list.size(), box -> {
                for (AppWidgetProviderInfo info : list) {
                    try {
                        box.addView(card(info));
                    } catch (Exception ex) {
                        Log.e(TAG, "preview failed for " + info.provider, ex);
                    }
                }
            });
        }

        // Widgets Android hides from normal pickers (e.g. lock-screen-only widgets).
        List<ResolveInfo> receivers = pm.queryBroadcastReceivers(
                new Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE), PackageManager.GET_META_DATA);
        final List<ActivityInfo> hidden = new ArrayList<>();
        for (ResolveInfo r : receivers) {
            ActivityInfo ai = r.activityInfo;
            if (ai == null || ai.packageName.equals(getPackageName())) continue;
            if (listed.contains(new ComponentName(ai.packageName, ai.name))) continue;
            if (ai.metaData == null || !ai.metaData.containsKey(AppWidgetManager.META_DATA_APPWIDGET_PROVIDER)) continue;
            hidden.add(ai);
        }
        if (!hidden.isEmpty()) {
            addGroup("Hidden widgets (not listed by Android)", null, hidden.size(), box -> {
                for (ActivityInfo ai : hidden) {
                    box.addView(hiddenCard(pm, ai, new ComponentName(ai.packageName, ai.name)));
                }
            });
        }
        Log.d(TAG, "picker: " + infos.size() + " widgets in " + byApp.size() + " apps, " + hidden.size() + " hidden");
    }

    interface GroupFiller { void fill(LinearLayout box); }

    /** Collapsible app row; the filler runs once, the first time the row is opened. */
    private void addGroup(String title, Drawable icon, int count, GroupFiller filler) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        if (icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(40), dp(40));
            ilp.rightMargin = dp(12);
            row.addView(iv, ilp);
        }
        final TextView t = new TextView(this);
        t.setTextSize(17);
        t.setTextColor(Color.BLACK);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setText(title + "  (" + count + ")");
        Icons.around(t, R.drawable.ic_collapsed, 0);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        col.addView(row);

        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setVisibility(View.GONE);
        col.addView(box);

        View divider = new View(this);
        divider.setBackgroundColor(Color.LTGRAY);
        col.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        final boolean[] filled = {false};
        row.setOnClickListener(v -> {
            boolean open = box.getVisibility() != View.VISIBLE;
            if (open && !filled[0]) {
                filler.fill(box);
                filled[0] = true;
            }
            box.setVisibility(open ? View.VISIBLE : View.GONE);
            Icons.around(t, open ? R.drawable.ic_expand : R.drawable.ic_collapsed, 0);
        });
    }

    private View card(AppWidgetProviderInfo info) {
        PackageManager pm = getPackageManager();
        LinearLayout card = cardBox();
        TextView name = new TextView(this);
        name.setText(String.valueOf(info.loadLabel(pm)));
        name.setTextSize(16);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(Color.BLACK);
        card.addView(name);

        float d = getResources().getDisplayMetrics().density;
        int wDp = Math.round(info.minWidth / d), hDp = Math.round(info.minHeight / d);
        TextView meta = new TextView(this);
        meta.setText("Min size " + wDp + " × " + hDp + " dp"
                + (info.configure != null ? "  •  has settings" : ""));
        meta.setTextSize(13);
        card.addView(meta);

        int boxH = dp(Math.max(70, Math.min(200, hDp)));
        FrameLayout box = new TouchBlocker(this);
        View preview = buildPreview(info, box);
        box.addView(preview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, boxH));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(8);
        card.addView(box, blp);

        View.OnClickListener pick = v -> choose(info.provider, info.getProfile());
        card.setOnClickListener(pick);
        box.setOnClickListener(pick);
        return card;
    }

    private View hiddenCard(PackageManager pm, ActivityInfo ai, ComponentName cn) {
        LinearLayout card = cardBox();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(ai.loadIcon(pm));
        row.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView name = new TextView(this);
        name.setText(appLabel(pm, ai.packageName) + " — " + ai.loadLabel(pm)
                + "\n" + cn.flattenToShortString());
        name.setTextSize(14);
        name.setPadding(dp(12), 0, 0, 0);
        row.addView(name);
        card.addView(row);
        card.setOnClickListener(v -> choose(cn, Process.myUserHandle()));
        return card;
    }

    private View buildPreview(AppWidgetProviderInfo info, ViewGroup parent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.previewLayout != 0) {
            try {
                RemoteViews rv = new RemoteViews(info.provider.getPackageName(), info.previewLayout);
                return rv.apply(this, parent);
            } catch (Exception e) {
                Log.w(TAG, "previewLayout failed for " + info.provider + ": " + e);
            }
        }
        int dpi = getResources().getDisplayMetrics().densityDpi;
        Drawable dr = null;
        try { dr = info.loadPreviewImage(this, dpi); } catch (Exception ignored) {}
        if (dr == null) {
            try { dr = info.loadIcon(this, dpi); } catch (Exception ignored) {}
        }
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(dr);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return iv;
    }

    private LinearLayout cardBox() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = dp(12);
        card.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setStroke(dp(1), Color.BLACK);
        bg.setCornerRadius(dp(8));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView header(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Color.BLACK);
        t.setPadding(0, dp(16), 0, dp(8));
        return t;
    }

    private void choose(ComponentName cn, UserHandle profile) {
        setResult(RESULT_OK, new Intent()
                .putExtra(EXTRA_PROVIDER, cn)
                .putExtra(EXTRA_PROFILE, profile));
        finish();
    }

    static String appLabel(PackageManager pm, String pkg) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return String.valueOf(pm.getApplicationLabel(ai));
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** Stops taps reaching the widget preview itself; the whole box acts as one button. */
    static class TouchBlocker extends FrameLayout {
        TouchBlocker(Context c) { super(c); }
        @Override public boolean onInterceptTouchEvent(MotionEvent ev) { return true; }
    }
}

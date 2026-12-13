package io.github.joemk88.einkstandby;

import android.app.AlertDialog;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Full-screen editor that looks exactly like the standby screen. Drag a widget to move it,
 * drag its black corner handle to resize it. Positions snap to an 8 dp grid.
 */
public class LayoutEditorActivity extends WidgetFlowActivity {
    /** Pseudo id for the notification panel. */
    private static final int NOTIF_ID = -100;
    private FrameLayout root;
    private ImageView bg;
    private FrameLayout canvas;
    private LinearLayout toolbar;
    private ImageButton showBar;
    private TextView selLabel;
    private EditFrame selected;
    private int selectedId = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowManager.LayoutParams wlp = getWindow().getAttributes();
        wlp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        getWindow().setAttributes(wlp);

        root = new FrameLayout(this);
        bg = new ImageView(this);
        root.addView(bg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        canvas = new FrameLayout(this);
        canvas.setOnClickListener(v -> select(null));
        root.addView(canvas, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buildToolbar();

        setContentView(root);
        getWindow().setDecorFitsSystemWindows(false);
        WindowInsetsController ic = getWindow().getInsetsController();
        if (ic != null) {
            ic.hide(WindowInsets.Type.systemBars());
            ic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    private void buildToolbar() {
        toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.VERTICAL);
        toolbar.setBackgroundColor(Color.WHITE);
        toolbar.setPadding(dp(8), dp(6), dp(8), dp(6));

        View line = new View(this);
        line.setBackgroundColor(Color.BLACK);
        toolbar.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        selLabel = new TextView(this);
        selLabel.setTextColor(Color.BLACK);
        selLabel.setTextSize(13);
        selLabel.setPadding(0, dp(4), 0, dp(4));
        toolbar.addView(selLabel);

        final HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalFadingEdgeEnabled(true);
        hs.setFadingEdgeLength(dp(32));
        hs.setHorizontalScrollBarEnabled(true);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(row);
        row.addView(barButton("+ Widget", v -> pickWidget()));
        row.addView(Icons.button(this, R.drawable.ic_settings, "Widget settings", v -> {
            if (selected == null) { hint(); return; }
            if (selected.id == NOTIF_ID) {
                Toast.makeText(this, "Notification options are in the app's settings.", Toast.LENGTH_SHORT).show();
                return;
            }
            openWidgetSettings(selected.id);
        }));
        row.addView(barButton("Full width", v -> {
            if (selected == null) { hint(); return; }
            int sw = WidgetLayout.screenDp(this)[0];
            selected.setRect(0, selected.yDp, sw, selected.hDp);
        }));
        row.addView(barButton("Centre", v -> {
            if (selected == null) { hint(); return; }
            int sw = WidgetLayout.screenDp(this)[0];
            selected.setRect(WidgetLayout.snap((sw - selected.wDp) / 2), selected.yDp, selected.wDp, selected.hDp);
        }));
        row.addView(barButton("Middle", v -> {
            if (selected == null) { hint(); return; }
            int sh = WidgetLayout.screenDp(this)[1];
            selected.setRect(selected.xDp, WidgetLayout.snap((sh - selected.hDp) / 2), selected.wDp, selected.hDp);
        }));
        row.addView(barButton("Delete", v -> {
            if (selected == null) { hint(); return; }
            final int id = selected.id;
            if (id == NOTIF_ID) {
                Prefs.setNotifEnabled(this, false);
                selectedId = -1;
                rebuild();
                Toast.makeText(this, "Notifications hidden. Turn them back on in settings.", Toast.LENGTH_LONG).show();
                return;
            }
            new AlertDialog.Builder(this)
                    .setMessage("Remove this widget from the standby screen?")
                    .setPositiveButton("Remove", (d, w) -> removeWidget(id))
                    .setNegativeButton("Cancel", null)
                    .show();
        }));
        row.addView(barButton("Hide bar", v -> {
            toolbar.setVisibility(View.GONE);
            showBar.setVisibility(View.VISIBLE);
        }));

        // Bar: [<] [scrollable buttons] [>] [Done] - Done is always visible.
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        final ImageView left = arrow(R.drawable.ic_chevron_left, "Scroll left");
        final ImageView right = arrow(R.drawable.ic_chevron_right, "Scroll right");
        left.setOnClickListener(v -> hs.smoothScrollBy(-hs.getWidth() * 2 / 3, 0));
        right.setOnClickListener(v -> hs.smoothScrollBy(hs.getWidth() * 2 / 3, 0));
        bar.addView(left);
        bar.addView(hs, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        bar.addView(right);
        Button done = barButton("Done", v -> finish());
        done.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        done.setTextColor(Color.WHITE);
        GradientDrawable db = new GradientDrawable();
        db.setColor(Color.BLACK);
        db.setCornerRadius(dp(8));
        done.setBackground(db);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
        dlp.leftMargin = dp(6);
        bar.addView(done, dlp);
        toolbar.addView(bar);

        // Show the arrows only when there is more to scroll in that direction.
        final Runnable arrows = () -> {
            left.setVisibility(hs.canScrollHorizontally(-1) ? View.VISIBLE : View.INVISIBLE);
            right.setVisibility(hs.canScrollHorizontally(1) ? View.VISIBLE : View.INVISIBLE);
        };
        hs.setOnScrollChangeListener((v, x, y, ox, oy) -> arrows.run());
        hs.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> arrows.run());

        root.addView(toolbar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        showBar = Icons.button(this, R.drawable.ic_menu, "Show toolbar", v -> {
            toolbar.setVisibility(View.VISIBLE);
            showBar.setVisibility(View.GONE);
        });
        showBar.setVisibility(View.GONE);
        FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM | Gravity.END);
        sl.setMargins(0, 0, dp(12), dp(12));
        root.addView(showBar, sl);
    }

    private void hint() {
        Toast.makeText(this, "Tap a widget first.", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onStart() {
        super.onStart();
        try { host.startListening(); } catch (Exception e) { Log.e(TAG, "startListening failed", e); }
        rebuild();
    }

    @Override
    protected void onStop() {
        super.onStop();
        try { host.stopListening(); } catch (Exception e) { Log.e(TAG, "stopListening failed", e); }
    }

    @Override
    protected void onWidgetsChanged() {
        List<Integer> ids = Prefs.widgetIds(this);
        if (!ids.isEmpty() && selectedId != NOTIF_ID && !ids.contains(selectedId)) selectedId = ids.get(ids.size() - 1);
        rebuild();
        canvas.postDelayed(this::rebuild, 1500);
    }

    private void rebuild() {
        StandbyBackground.apply(this, root, bg);
        if (Prefs.mode(this) == Prefs.MODE_TRANSPARENT) {
            // Stand-in for "the last screen": light grey, with the tint laid over it.
            root.setBackgroundColor(0xFFDDDDDD);
            bg.setImageDrawable(new android.graphics.drawable.ColorDrawable(StandbyBackground.transparentTint(this)));
            bg.setScaleType(ImageView.ScaleType.FIT_XY);
            bg.setVisibility(View.VISIBLE);
        }
        canvas.removeAllViews();
        selected = null;
        WidgetLayout.ensureRects(this);
        for (int id : Prefs.widgetIds(this)) {
            AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
            int[] r = Prefs.widgetRect(this, id);
            if (info == null || r == null) continue;
            try {
                AppWidgetHostView hv = host.createView(this, id, info);
                EditFrame f = new EditFrame(this, id, hv, r, hv);
                canvas.addView(f, f.params());
                if (id == selectedId) select(f);
            } catch (Exception e) {
                Log.e(TAG, "editor: createView failed for " + id, e);
            }
        }
        if (Prefs.notifEnabled(this)) {
            int[] nr = WidgetLayout.notifRect(this);
            NotifPanel np = new NotifPanel(this, true);
            np.setBox(dp(nr[2]), dp(nr[3]));
            EditFrame f = new EditFrame(this, NOTIF_ID, np, nr, null);
            canvas.addView(f, f.params());
            if (selectedId == NOTIF_ID) select(f);
        }
        updateLabel();
    }

    private void select(EditFrame f) {
        if (selected != null) selected.showSelected(false);
        selected = f;
        selectedId = f != null ? f.id : -1;
        if (f != null) {
            f.showSelected(true);
            f.bringToFront();
        }
        updateLabel();
    }

    private void updateLabel() {
        if (selected == null) {
            selLabel.setText(Prefs.widgetIds(this).isEmpty() && !Prefs.notifEnabled(this)
                    ? "No widgets yet - tap \"+ Widget\"."
                    : "Tap a widget to select it. Drag to move; drag the black corner to resize.");
        } else {
            AppWidgetProviderInfo info = selected.id == NOTIF_ID ? null : awm.getAppWidgetInfo(selected.id);
            String name = selected.id == NOTIF_ID ? "Notifications"
                    : info != null ? String.valueOf(info.loadLabel(getPackageManager())) : "Widget";
            selLabel.setText(name + "  •  " + selected.wDp + "×" + selected.hDp + " dp at "
                    + selected.xDp + ", " + selected.yDp);
        }
    }

    private ImageView arrow(int res, String description) {
        ImageView v = new ImageView(this);
        v.setImageResource(res);
        v.setContentDescription(description);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(36), dp(44)));
        return v;
    }

    @Override
    protected AppWidgetHostView hostViewFor(int id) {
        for (int i = 0; i < canvas.getChildCount(); i++) {
            View v = canvas.getChildAt(i);
            if (v instanceof EditFrame && ((EditFrame) v).id == id) return ((EditFrame) v).hv;
        }
        return null;
    }

    private Button barButton(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** One widget in the editor: blocks the widget's own taps and handles move / resize drags. */
    private class EditFrame extends FrameLayout {
        final int id;
        final AppWidgetHostView hv;
        final View border;
        final View handle;
        final View content;
        int xDp, yDp, wDp, hDp;

        private float downX, downY;
        private int startL, startT, startW, startH;
        private boolean resizing;

        /** content is the widget view (hv) or the notification panel (hv = null). */
        EditFrame(Context c, int id, View content, int[] r, AppWidgetHostView hv) {
            super(c);
            this.id = id;
            this.hv = hv;
            this.content = content;
            xDp = r[0]; yDp = r[1]; wDp = r[2]; hDp = r[3];
            if (hv != null) WidgetLayout.applySize(hv, wDp, hDp);
            addView(content, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            border = new View(c);
            addView(border, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            handle = new View(c);
            handle.setBackgroundColor(Color.BLACK);
            addView(handle, new LayoutParams(dp(28), dp(28), Gravity.BOTTOM | Gravity.END));
            showSelected(false);
        }

        FrameLayout.LayoutParams params() {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(wDp), dp(hDp));
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.leftMargin = dp(xDp);
            lp.topMargin = dp(yDp);
            return lp;
        }

        void showSelected(boolean s) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(Color.TRANSPARENT);
            if (s) g.setStroke(dp(3), Color.BLACK);
            else g.setStroke(dp(1), Color.GRAY, dp(6), dp(4));
            border.setBackground(g);
            handle.setVisibility(s ? VISIBLE : GONE);
        }

        void setRect(int x, int y, int w, int h) {
            int[] scr = WidgetLayout.screenDp(getContext());
            wDp = Math.max(WidgetLayout.MIN_DP, Math.min(w, scr[0]));
            hDp = Math.max(WidgetLayout.MIN_DP, Math.min(h, scr[1]));
            xDp = Math.max(0, Math.min(x, scr[0] - wDp));
            yDp = Math.max(0, Math.min(y, scr[1] - hDp));
            if (id == NOTIF_ID) Prefs.setNotifRect(getContext(), xDp, yDp, wDp, hDp);
            else Prefs.setWidgetRect(getContext(), id, xDp, yDp, wDp, hDp);
            setLayoutParams(params());
            if (hv != null) WidgetLayout.applySize(hv, wDp, hDp);
            if (content instanceof NotifPanel) ((NotifPanel) content).setBox(dp(wDp), dp(hDp));
            updateLabel();
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            return true;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) getLayoutParams();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (selected != this) select(this);
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startL = lp.leftMargin;
                    startT = lp.topMargin;
                    startW = lp.width;
                    startH = lp.height;
                    resizing = e.getX() > getWidth() - dp(48) && e.getY() > getHeight() - dp(48);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    int dx = Math.round(e.getRawX() - downX);
                    int dy = Math.round(e.getRawY() - downY);
                    int pw = canvas.getWidth(), ph = canvas.getHeight();
                    int min = dp(WidgetLayout.MIN_DP);
                    if (resizing) {
                        lp.width = clamp(startW + dx, min, pw - lp.leftMargin);
                        lp.height = clamp(startH + dy, min, ph - lp.topMargin);
                    } else {
                        lp.leftMargin = clamp(startL + dx, 0, Math.max(0, pw - lp.width));
                        lp.topMargin = clamp(startT + dy, 0, Math.max(0, ph - lp.height));
                    }
                    setLayoutParams(lp);
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    float d = getResources().getDisplayMetrics().density;
                    setRect(WidgetLayout.snap(Math.round(lp.leftMargin / d)),
                            WidgetLayout.snap(Math.round(lp.topMargin / d)),
                            WidgetLayout.snap(Math.round(lp.width / d)),
                            WidgetLayout.snap(Math.round(lp.height / d)));
                    return true;
                }
                default:
                    return true;
            }
        }

        private int clamp(int v, int lo, int hi) {
            return Math.max(lo, Math.min(v, Math.max(lo, hi)));
        }
    }
}

package io.github.joemk88.einkstandby;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Locale;

/** Colour wheel (hue around, saturation outwards) plus a brightness slider. */
final class ColorPickerDialog {
    interface Listener { void picked(int color); }

    private ColorPickerDialog() {}

    static void show(Context c, int initial, Listener listener) {
        float d = c.getResources().getDisplayMetrics().density;
        final float[] hsv = new float[3];
        Color.colorToHSV(initial, hsv);

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Math.round(16 * d);
        box.setPadding(pad, pad, pad, 0);

        final View swatch = new View(c);
        final TextView hex = new TextView(c);
        hex.setTextSize(16);
        hex.setGravity(Gravity.CENTER);

        final Runnable update = () -> {
            int col = Color.HSVToColor(hsv);
            GradientDrawable g = new GradientDrawable();
            g.setColor(col);
            g.setStroke(Math.round(2 * d), Color.BLACK);
            g.setCornerRadius(8 * d);
            swatch.setBackground(g);
            hex.setText(String.format(Locale.ROOT, "#%06X", col & 0xFFFFFF));
        };

        final Wheel wheel = new Wheel(c, hsv, update);
        int size = Math.round(260 * d);
        box.addView(wheel, new LinearLayout.LayoutParams(size, size));

        TextView bl = new TextView(c);
        bl.setText("Brightness");
        bl.setPadding(0, Math.round(12 * d), 0, 0);
        box.addView(bl, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        SeekBar bright = new SeekBar(c);
        bright.setMax(100);
        bright.setProgress(Math.round(hsv[2] * 100));
        bright.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean fromUser) {
                hsv[2] = v / 100f;
                wheel.invalidate();
                update.run();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(bright, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Math.round(12 * d), 0, Math.round(8 * d));
        row.addView(swatch, new LinearLayout.LayoutParams(Math.round(56 * d), Math.round(40 * d)));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        row.addView(hex, hl);
        box.addView(row, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        update.run();

        new AlertDialog.Builder(c)
                .setTitle("Background colour")
                .setView(box)
                .setPositiveButton("OK", (dlg, w) -> listener.picked(Color.HSVToColor(hsv)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Hue around the circle, saturation from centre (white) to edge. */
    private static final class Wheel extends View {
        private final float[] hsv;
        private final Runnable onChange;
        private final Paint huePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint satPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint marker = new Paint(Paint.ANTI_ALIAS_FLAG);

        Wheel(Context c, float[] hsv, Runnable onChange) {
            super(c);
            this.hsv = hsv;
            this.onChange = onChange;
            marker.setStyle(Paint.Style.STROKE);
            marker.setStrokeWidth(3 * c.getResources().getDisplayMetrics().density);
        }

        private float radius() { return Math.min(getWidth(), getHeight()) / 2f - 8; }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = radius();
            huePaint.setShader(new SweepGradient(cx, cy, new int[]{
                    Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED}, null));
            canvas.drawCircle(cx, cy, r, huePaint);
            satPaint.setShader(new RadialGradient(cx, cy, r, Color.WHITE, 0x00FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, satPaint);
            // Darken the wheel to match the brightness slider.
            dim.setColor(Color.argb(Math.round((1f - hsv[2]) * 255), 0, 0, 0));
            canvas.drawCircle(cx, cy, r, dim);

            double a = Math.toRadians(hsv[0]);
            float mx = cx + (float) Math.cos(a) * hsv[1] * r;
            float my = cy + (float) Math.sin(a) * hsv[1] * r;
            marker.setColor(hsv[2] > 0.5f ? Color.BLACK : Color.WHITE);
            canvas.drawCircle(mx, my, 12 * getResources().getDisplayMetrics().density, marker);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float dx = e.getX() - getWidth() / 2f, dy = e.getY() - getHeight() / 2f;
            double ang = Math.toDegrees(Math.atan2(dy, dx));
            if (ang < 0) ang += 360;
            hsv[0] = (float) ang;
            hsv[1] = Math.min(1f, (float) Math.hypot(dx, dy) / radius());
            invalidate();
            onChange.run();
            getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        }
    }
}

package io.github.joemk88.einkstandby;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.View;
import android.widget.ImageView;

/** Applies the background for the current mode: colour, picture, or a tint over the last screen. */
final class StandbyBackground {
    private StandbyBackground() {}

    /** Background colour with the transparent-mode percentage applied as alpha. */
    static int transparentTint(Context c) {
        int a = Math.round(Prefs.transparentPct(c) * 255 / 100f);
        return Color.argb(a, Color.red(Prefs.bgColor(c)), Color.green(Prefs.bgColor(c)), Color.blue(Prefs.bgColor(c)));
    }

    static void apply(Context c, View root, ImageView bg) {
        int mode = Prefs.mode(c);
        if (mode == Prefs.MODE_TRANSPARENT) {
            root.setBackgroundColor(transparentTint(c));
            bg.setImageDrawable(null);
            bg.setTag(null);
            bg.setVisibility(View.GONE);
            return;
        }
        root.setBackgroundColor(Prefs.bgColor(c));
        if (mode == Prefs.MODE_PICTURE) {
            Pictures.Ref r = Pictures.current(c);
            if (r != null) {
                int[] px = Pictures.screenPx(c);
                Bitmap b = Pictures.loadCached(c, r, px[0], px[1]);
                if (b != null) {
                    // Same bitmap already on screen (file unchanged): nothing to redo.
                    if (bg.getTag() != b) {
                        bg.setImageBitmap(b);
                        bg.setTag(b);
                    }
                    bg.setScaleType(Prefs.picScale(c) == Prefs.SCALE_FIT
                            ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
                    bg.setVisibility(View.VISIBLE);
                    return;
                }
            }
        }
        bg.setImageDrawable(null);
        bg.setTag(null);
        bg.setVisibility(View.GONE);
    }
}

package io.github.joemk88.einkstandby;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

/**
 * App icons are vector drawables rather than text symbols (gear, cross, arrows...): a custom
 * system font that lacks those symbols would draw them as empty or striped boxes.
 */
final class Icons {
    private Icons() {}

    static ImageButton button(Context c, int res, String description, View.OnClickListener l) {
        ImageButton b = new ImageButton(c);
        b.setImageResource(res);
        b.setContentDescription(description);
        b.setOnClickListener(l);
        return b;
    }

    /** Icon before (start) and/or after (end) a text; 0 for none. */
    static void around(TextView t, int startRes, int endRes) {
        Context c = t.getContext();
        Drawable s = startRes != 0 ? c.getDrawable(startRes) : null;
        Drawable e = endRes != 0 ? c.getDrawable(endRes) : null;
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(s, null, e, null);
        t.setCompoundDrawablePadding(Math.round(6 * c.getResources().getDisplayMetrics().density));
    }
}

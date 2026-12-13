package io.github.joemk88.einkstandby;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * The notification list on the standby screen. Cards shrink to fit the panel's size:
 * full cards first, then one-line message text, then compact one-line cards, and finally
 * "+N more" if even compact cards don't all fit.
 */
class NotifPanel extends LinearLayout {
    private static final int FULL = 0, SHORT = 1, COMPACT = 2;

    private final boolean sample;
    private int boxW, boxH;

    /** sample = true in the layout editor: shows example cards when there are no real notifications. */
    NotifPanel(Context c, boolean sample) {
        super(c);
        this.sample = sample;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_VERTICAL);
    }

    /** Size of the panel in px; cards are fitted into it. */
    void setBox(int wPx, int hPx) {
        boxW = wPx;
        boxH = hPx;
        update();
    }

    void update() {
        List<NotifyService.Item> items = NotifyService.current(getContext());
        if (items.isEmpty() && sample) items = samples();
        for (int level = FULL; level <= COMPACT; level++) {
            render(items, items.size(), level);
            if (fits()) return;
        }
        for (int n = items.size() - 1; n >= 1; n--) {
            render(items, n, COMPACT);
            if (fits()) return;
        }
    }

    private boolean fits() {
        if (boxW <= 0 || boxH <= 0) return true;
        measure(MeasureSpec.makeMeasureSpec(boxW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        return getMeasuredHeight() <= boxH;
    }

    private void render(List<NotifyService.Item> items, int shown, int level) {
        removeAllViews();
        for (int i = 0; i < shown && i < items.size(); i++) addView(card(items.get(i), level));
        int hidden = items.size() - shown;
        if (hidden > 0) {
            TextView more = text("+" + hidden + " more", false);
            more.setTextColor(Color.DKGRAY);
            more.setTextSize(13);
            more.setGravity(Gravity.CENTER_HORIZONTAL);
            addView(more);
        }
    }

    /** A text view in the chosen notification font, with emoji drawn by the emoji font. */
    private TextView text(CharSequence s, boolean bold) {
        TextView t = new TextView(getContext());
        Typeface tf = NotifFont.typeface(getContext(), bold);
        t.setTypeface(tf);
        t.setText(NotifFont.withEmoji(s, tf));
        return t;
    }

    private List<NotifyService.Item> samples() {
        List<NotifyService.Item> items = new ArrayList<>();
        String[][] s = {
                {"Messages", "Example notification", "New notifications appear here while the device sleeps."},
                {"Email", "Notifications panel", "Drag to move, drag the corner to resize."},
                {"Calendar", "Cards shrink to fit", "Make the panel taller to show more detail."}};
        long now = System.currentTimeMillis();
        for (int i = 0; i < s.length; i++) {
            NotifyService.Item it = new NotifyService.Item();
            it.pkg = getContext().getPackageName();
            it.app = s[i][0];
            it.title = s[i][1];
            it.text = s[i][2];
            it.time = now - i * 600_000L;
            it.count = i == 0 ? 2 : 1;
            items.add(it);
        }
        return items;
    }

    private LinearLayout card(NotifyService.Item it, int level) {
        Context c = getContext();
        float d = c.getResources().getDisplayMetrics().density;
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(HORIZONTAL);
        int p = Math.round((level == COMPACT ? 6 : level == SHORT ? 8 : 10) * d);
        card.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setStroke(Math.max(1, Math.round(d)), Color.BLACK);
        bg.setCornerRadius((level == COMPACT ? 6 : 10) * d);
        card.setBackground(bg);
        LayoutParams clp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = Math.round((level == COMPACT ? 4 : 8) * d);
        card.setLayoutParams(clp);

        ImageView icon = new ImageView(c);
        try {
            Drawable dr = c.getPackageManager().getApplicationIcon(it.pkg);
            icon.setImageDrawable(dr);
        } catch (PackageManager.NameNotFoundException ignored) {}
        int is = Math.round((level == COMPACT ? 22 : level == SHORT ? 30 : 36) * d);
        LayoutParams ilp = new LayoutParams(is, is);
        ilp.rightMargin = Math.round((level == COMPACT ? 8 : 10) * d);
        ilp.gravity = level == COMPACT ? Gravity.CENTER_VERTICAL : Gravity.TOP;
        card.addView(icon, ilp);

        String time = DateFormat.getTimeFormat(c).format(new Date(it.time));
        String count = it.count > 1 ? "  (" + it.count + ")" : "";

        if (level == COMPACT) {
            // One line: bold title, then text, with the time at the end.
            SpannableStringBuilder sb = new SpannableStringBuilder();
            String title = TextUtils.isEmpty(it.title) ? it.app : it.title;
            sb.append(title);
            sb.setSpan(new StyleSpan(Typeface.BOLD), 0, title.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (!TextUtils.isEmpty(it.text)) sb.append("  ").append(it.text.replace('\n', ' '));
            TextView line = text(sb, false);
            line.setTextColor(Color.BLACK);
            line.setTextSize(14);
            line.setSingleLine(true);
            line.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(line, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
            TextView t = text(time + count, false);
            t.setTextColor(Color.DKGRAY);
            t.setTextSize(12);
            t.setPadding(Math.round(6 * d), 0, 0, 0);
            card.addView(t);
            return card;
        }

        LinearLayout textCol = new LinearLayout(c);
        textCol.setOrientation(VERTICAL);
        TextView head = text(it.app + "  ·  " + time + count, false);
        head.setTextColor(Color.DKGRAY);
        head.setTextSize(13);
        head.setSingleLine(true);
        head.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(head);
        if (!TextUtils.isEmpty(it.title)) {
            TextView title = text(it.title, true);
            title.setTextColor(Color.BLACK);
            title.setTextSize(level == SHORT ? 15 : 16);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(title);
        }
        if (!TextUtils.isEmpty(it.text)) {
            TextView text = text(it.text, false);
            text.setTextColor(Color.BLACK);
            text.setTextSize(14);
            text.setMaxLines(level == SHORT ? 1 : 2);
            text.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(text);
        }
        card.addView(textCol, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        return card;
    }
}

package io.github.joemk88.einkstandby;

import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;

import java.util.ArrayDeque;

/**
 * Taps a hosted widget from code, exactly as if the user had touched it. Used when a widget has
 * no settings screen of its own (KWGT and similar open their editor when tapped instead).
 */
final class WidgetTap {
    private WidgetTap() {}

    /** Clicks the widget's main tappable area (the largest one). Returns false if it has none. */
    static boolean tap(View widget) {
        View best = null;
        long bestArea = -1;
        AdapterView<?> list = null;
        ArrayDeque<View> queue = new ArrayDeque<>();
        queue.add(widget);
        while (!queue.isEmpty()) {
            View v = queue.poll();
            if (v.getVisibility() != View.VISIBLE) continue;
            if (v.isClickable() && v.hasOnClickListeners()) {
                long area = (long) v.getWidth() * v.getHeight();
                if (area > bestArea) {
                    best = v;
                    bestArea = area;
                }
            }
            if (list == null && v instanceof AdapterView && ((AdapterView<?>) v).getChildCount() > 0) {
                list = (AdapterView<?>) v;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
            }
        }
        if (best != null) return best.performClick();
        if (list != null) {
            // List widgets (calendar agendas...) only react to taps on their items: tap the first one.
            int pos = list.getFirstVisiblePosition();
            return list.performItemClick(list.getChildAt(0), pos, list.getItemIdAtPosition(pos));
        }
        return false;
    }
}

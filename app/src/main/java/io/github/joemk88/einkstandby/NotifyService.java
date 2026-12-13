package io.github.joemk88.einkstandby;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.util.Log;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Notification access for the standby screen. Like Bigme's stock standby:
 *  - lists notifications per app (newest first), optionally only those that arrived after sleep
 *  - skips calls, ongoing/silent/progress notifications and system notifications
 *  - wakes the screen (wake-up only) to show a new notification, then sleeps again
 * Notifications are read live from the system, so ones you dismiss elsewhere disappear.
 */
public class NotifyService extends NotificationListenerService {
    private static final String TAG = Prefs.TAG;
    private static volatile NotifyService instance;
    private static final Handler main = new Handler(Looper.getMainLooper());

    /** One row on the standby screen: the newest notification of an app plus how many it has. */
    static final class Item {
        String pkg, app, title, text;
        long time;
        int count;
    }

    static ComponentName component(Context c) {
        return new ComponentName(c, NotifyService.class);
    }

    static boolean hasAccess(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        return nm != null && nm.isNotificationListenerAccessGranted(component(c));
    }

    @Override
    public void onListenerConnected() {
        instance = this;
        Log.d(TAG, "notification listener connected");
    }

    @Override
    public void onListenerDisconnected() {
        if (instance == this) instance = null;
        Log.d(TAG, "notification listener disconnected");
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn, RankingMap rankingMap) {
        Context c = getApplicationContext();
        if (!Prefs.isShowing(c) || !Prefs.notifEnabled(c)) return;
        if (!qualifies(c, sbn, rankingMap)) return;
        Log.d(TAG, "notification while in standby: " + sbn.getPackageName());
        Notification n = sbn.getNotification();
        if (n.fullScreenIntent != null || Notification.CATEGORY_ALARM.equals(n.category)) {
            // Alarms (and anything else with a full-screen alert) wake the phone themselves. If we
            // woke it first, Bigme would treat the wake as our quiet "wake-up only" one: touch stays
            // off and the alarm's buttons can't be pressed until the phone is unlocked.
            Log.d(TAG, "full-screen alert - leaving the wake to it");
            main.post(StandbyActivity::refreshNotificationsCurrent);
        } else if (Prefs.notifWake(c) && Prefs.mode(c) != Prefs.MODE_TRANSPARENT) {
            // A short pause (Bigme's standby does the same), so a wake by something else
            // (alarm, call) comes first; Refresher then sees the screen on and stands aside.
            main.postDelayed(() -> Refresher.wakeAndRefresh(c, "notification", null), 1000);
        } else {
            main.post(StandbyActivity::refreshNotificationsCurrent);
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        Context c = getApplicationContext();
        if (Prefs.isShowing(c)) main.post(StandbyActivity::refreshNotificationsCurrent);
    }

    private static boolean qualifies(Context c, StatusBarNotification sbn, RankingMap rm) {
        String pkg = sbn.getPackageName();
        if (TextUtils.isEmpty(pkg) || "android".equals(pkg) || pkg.equals(c.getPackageName())) return false;
        Notification n = sbn.getNotification();
        if (sbn.isOngoing() || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return false;
        if (n.visibility == Notification.VISIBILITY_SECRET) return false;
        String cat = n.category;
        if (Notification.CATEGORY_CALL.equals(cat) || Notification.CATEGORY_TRANSPORT.equals(cat)
                || Notification.CATEGORY_PROGRESS.equals(cat) || Notification.CATEGORY_SERVICE.equals(cat)) {
            return false;
        }
        if (rm != null) {
            Ranking r = new Ranking();
            if (rm.getRanking(sbn.getKey(), r) && r.getImportance() < NotificationManager.IMPORTANCE_DEFAULT) {
                return false; // silent notifications
            }
        }
        Bundle ex = n.extras;
        CharSequence title = ex.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = ex.getCharSequence(Notification.EXTRA_TEXT);
        return !TextUtils.isEmpty(title) || !TextUtils.isEmpty(text);
    }

    /**
     * Current cards for the standby screen (empty if notifications are off or access is missing).
     * Chat notifications (MessagingStyle) are split into their individual messages, so
     * "per message" really means per message, and counts are message counts.
     */
    static List<Item> current(Context c) {
        List<Item> out = new ArrayList<>();
        NotifyService s = instance;
        if (s == null || !Prefs.notifEnabled(c)) return out;
        StatusBarNotification[] all;
        RankingMap rm;
        try {
            all = s.getActiveNotifications();
            rm = s.getCurrentRanking();
        } catch (Exception e) {
            Log.w(TAG, "could not read notifications", e);
            return out;
        }
        if (all == null) return out;
        long since = Prefs.notifOnlyNew(c) ? Prefs.standbyStartedAt(c) : 0L;
        boolean showText = Prefs.notifShowText(c);
        int group = Prefs.notifGroup(c);
        PackageManager pm = c.getPackageManager();
        Map<String, String> labels = new java.util.HashMap<>();

        List<Item> entries = new ArrayList<>();
        for (StatusBarNotification sbn : all) {
            if (sbn.getPostTime() < since) continue;
            if (!qualifies(c, sbn, rm)) continue;
            String pkg = sbn.getPackageName();
            String app = labels.computeIfAbsent(pkg, k -> appLabel(pm, k));
            Bundle ex = sbn.getNotification().extras;
            CharSequence title = ex.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence conv = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
            boolean groupChat = ex.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false);
            List<Notification.MessagingStyle.Message> msgs = messages(ex);

            if (!msgs.isEmpty()) {
                int newCount = 0;
                Notification.MessagingStyle.Message last = null;
                for (Notification.MessagingStyle.Message m : msgs) {
                    if (m.getTimestamp() > 0 && m.getTimestamp() < since) continue;
                    newCount++;
                    last = m;
                    if (group == Prefs.GROUP_MESSAGE) {
                        String who = senderOf(m, null);
                        if (groupChat && conv != null) who = who + " \u00b7 " + conv;
                        long t = m.getTimestamp() > 0 ? m.getTimestamp() : sbn.getPostTime();
                        entries.add(item(pkg, app, who, m.getText(), t, 1, showText));
                    }
                }
                if (group != Prefs.GROUP_MESSAGE && last != null) {
                    // One entry for the whole chat: named after the chat (group) or the sender.
                    String who = conv != null ? conv.toString()
                            : title != null ? title.toString() : senderOf(last, null);
                    CharSequence text = last.getText();
                    if (groupChat) text = senderOf(last, title) + ": " + (text == null ? "" : text);
                    entries.add(item(pkg, app, who, text, sbn.getPostTime(), newCount, showText));
                }
            } else {
                CharSequence text = ex.getCharSequence(Notification.EXTRA_BIG_TEXT);
                if (TextUtils.isEmpty(text)) text = ex.getCharSequence(Notification.EXTRA_TEXT);
                entries.add(item(pkg, app, title == null ? "" : title.toString(), text,
                        sbn.getPostTime(), 1, showText));
            }
        }

        Map<String, Item> merged = new LinkedHashMap<>();
        for (Item e : entries) {
            String key;
            if (group == Prefs.GROUP_APP) key = e.pkg;
            else if (group == Prefs.GROUP_SENDER) key = e.pkg + "\n" + e.title;
            else key = e.pkg + "\n" + e.title + "\n" + e.time + "\n" + e.text;
            Item m = merged.get(key);
            if (m == null) {
                merged.put(key, e);
            } else {
                m.count += e.count;
                if (e.time > m.time) {
                    m.time = e.time;
                    m.title = e.title;
                    m.text = e.text;
                }
            }
        }
        out.addAll(merged.values());
        out.sort((a, b) -> Long.compare(b.time, a.time));
        int max = Math.max(1, Prefs.notifMax(c));
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    private static Item item(String pkg, String app, String title, CharSequence text, long time,
                             int count, boolean showText) {
        Item it = new Item();
        it.pkg = pkg;
        it.app = app;
        it.title = title == null ? "" : title;
        it.text = (showText && text != null) ? text.toString() : "";
        it.time = time;
        it.count = count;
        return it;
    }

    @SuppressWarnings("deprecation")
    private static List<Notification.MessagingStyle.Message> messages(Bundle ex) {
        try {
            android.os.Parcelable[] arr = ex.getParcelableArray(Notification.EXTRA_MESSAGES);
            if (arr == null || arr.length == 0) return new ArrayList<>();
            return Notification.MessagingStyle.Message.getMessagesFromBundleArray(arr);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    @SuppressWarnings("deprecation")
    private static String senderOf(Notification.MessagingStyle.Message m, CharSequence fallback) {
        if (m.getSenderPerson() != null && m.getSenderPerson().getName() != null) {
            return m.getSenderPerson().getName().toString();
        }
        if (m.getSender() != null) return m.getSender().toString();
        // A message without a sender is one the user sent themselves.
        return fallback != null ? fallback.toString() : "You";
    }

    static boolean connected() {
        return instance != null;
    }

    private static String appLabel(PackageManager pm, String pkg) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return String.valueOf(pm.getApplicationLabel(ai));
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }
}

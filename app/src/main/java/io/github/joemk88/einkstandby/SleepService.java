package io.github.joemk88.einkstandby;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

/**
 * Switches the screen off after a standby refresh, exactly like pressing the power button
 * (GLOBAL_ACTION_LOCK_SCREEN). Unlike DevicePolicyManager.lockNow(), this does not make Android
 * demand the PIN on the next unlock, so fingerprint unlock keeps working.
 * Reads no screen content.
 */
public class SleepService extends AccessibilityService {
    private static volatile SleepService instance;

    @Override
    protected void onServiceConnected() {
        instance = this;
        Log.d(Prefs.TAG, "screen-off helper connected");
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        if (instance == this) instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}

    /** Turns the screen off like the power button. False if the helper isn't running. */
    static boolean lockScreen() {
        SleepService s = instance;
        return s != null && s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }

    /** Closes Android's notification shade if it is open (it would stay above the standby screen). */
    static void closeNotificationShade() {
        SleepService s = instance;
        if (s != null && android.os.Build.VERSION.SDK_INT >= 31) {
            s.performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
        }
    }

    static ComponentName component(Context c) {
        return new ComponentName(c, SleepService.class);
    }

    static boolean isEnabled(Context c) {
        String cur = Settings.Secure.getString(c.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (cur == null) return false;
        String me = component(c).flattenToString();
        String meShort = component(c).flattenToShortString();
        for (String s : cur.split(":")) {
            if (s.equalsIgnoreCase(me) || s.equalsIgnoreCase(meShort)) return true;
        }
        return false;
    }

    /**
     * Turns the helper on by itself if it was given WRITE_SECURE_SETTINGS over ADB
     * (adb shell pm grant io.github.joemk88.einkstandby android.permission.WRITE_SECURE_SETTINGS).
     * Keeps any other accessibility services that are already on.
     */
    static boolean ensureEnabled(Context c) {
        if (isEnabled(c)) return true;
        if (c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        try {
            ContentResolver cr = c.getContentResolver();
            String cur = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            String me = component(c).flattenToString();
            String next = TextUtils.isEmpty(cur) || "null".equals(cur) ? me : cur + ":" + me;
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, next);
            Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            Log.d(Prefs.TAG, "screen-off helper enabled");
            return true;
        } catch (Exception e) {
            Log.w(Prefs.TAG, "could not enable screen-off helper", e);
            return false;
        }
    }
}

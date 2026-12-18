package io.github.joemk88.einkstandby;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

/** Closes pull-down panels that would otherwise stay on top of the standby screen. */
final class Panels {
    /**
     * Bigme's control centre (com.xrz.sys.control) is a system dialog shown above the lock
     * screen, so nothing an app draws can cover it. Its own provider opens and closes it;
     * isShow=false only ever closes it, and does nothing if it isn't open.
     */
    private static final Uri BIGME_CONTROL = Uri.parse("content://com.xrz.sys.control.provider");

    private Panels() {}

    static void closeAll(Context c) {
        SleepService.closeNotificationShade();
        Bundle extras = new Bundle();
        extras.putBoolean("isShow", false);
        try {
            c.getContentResolver().call(BIGME_CONTROL, "showMenuControl", null, extras);
        } catch (Exception e) {
            Log.d(Prefs.TAG, "no Bigme control centre to close: " + e.getMessage());
        }
    }
}

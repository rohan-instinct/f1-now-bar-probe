package dev.instinct.f1nowbar.probe;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.widget.Toast;

/**
 * Opens the system page for the per-app Live Updates ("promoted notifications") setting.
 *
 * The action string is "android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS", verified present in
 * the API 36.1 android.jar as Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS. The similarly
 * named constant shown on the public Live Updates docs page does NOT exist in the 36.1 jar, so the
 * literal string is used (it inlines to the same value and compiles against any SDK). Falls back to
 * the ordinary per-app notification settings, and to a toast if nothing handles either intent.
 */
public final class SettingsLink {
    private SettingsLink() {}

    private static final String ACTION_PROMOTION_SETTINGS = "android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS";

    /** Returns true if a settings screen was opened. Callers may ignore the result. */
    public static boolean open(Context ctx) {
        if (tryOpen(ctx, new Intent(ACTION_PROMOTION_SETTINGS))) return true;
        if (tryOpen(ctx, new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS))) return true;
        Toast.makeText(ctx, "No settings screen found here. Open Settings > Notifications manually.",
                Toast.LENGTH_LONG).show();
        return false;
    }

    private static boolean tryOpen(Context ctx, Intent i) {
        i.putExtra(Settings.EXTRA_APP_PACKAGE, ctx.getPackageName());
        try {
            if (ctx.getPackageManager().resolveActivity(i, 0) == null) return false;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}

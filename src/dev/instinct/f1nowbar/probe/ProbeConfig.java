package dev.instinct.f1nowbar.probe;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persisted probe toggles. Single owner of the probe's SharedPreferences file, so the probe never
 * reads or writes the current F1 Now Bar app's preferences and both can be installed side by side.
 */
public final class ProbeConfig {
    private ProbeConfig() {}

    public static final String PREF_FILE = "f1nowbar_probe";
    private static final String KEY_SAMSUNG_EXTRAS = "samsung_extras";
    private static final String KEY_MODE = "now_bar_mode";

    /**
     * Own-identity Samsung extras (android.ongoingActivityNoti.*) on the posted notification.
     * Default OFF: the baseline experiment is the plain native Live Update. Unverified on device;
     * Samsung may ignore these without an allowlisted package, which is what the probe exists to find out.
     */
    public static boolean samsungExtras(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SAMSUNG_EXTRAS, false);
    }

    public static void setSamsungExtras(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_SAMSUNG_EXTRAS, on).apply();
    }

    /**
     * Chip mode for the probe. The probe default is BAR: native progress plus a short text chip is the
     * baseline experiment. TEXT (no progress of any kind) is the second variant, not the default.
     */
    public static NowBarMode mode(Context ctx) {
        String s = prefs(ctx).getString(KEY_MODE, null);
        if (s == null) return NowBarMode.BAR;
        try { return NowBarMode.valueOf(s); } catch (IllegalArgumentException e) { return NowBarMode.BAR; }
    }

    public static void setMode(Context ctx, NowBarMode m) {
        prefs(ctx).edit().putString(KEY_MODE, (m == null ? NowBarMode.BAR : m).name()).apply();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE);
    }
}

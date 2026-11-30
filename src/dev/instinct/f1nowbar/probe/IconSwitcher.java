package dev.instinct.f1nowbar.probe;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;

/**
 * Switches which launcher activity-alias is enabled, so the home-screen icon follows the flag state.
 * Exactly one alias is meant to be enabled at a time. The default alias {@code .MainActivity} keeps the
 * component name existing home shortcuts point at. Never throws, never clears app data, uses DONT_KILL_APP.
 *
 * Callers (the service) own throttling and coalescing; this class only dedupes against what is enabled.
 * Nothing here is proven on a device: launcher refresh timing and pinned-shortcut survival are untested.
 */
public final class IconSwitcher {
    private IconSwitcher() {}

    static final String DEFAULT_ALIAS = ".MainActivity";
    private static final String[] ALL = {
            DEFAULT_ALIAS, ".LauncherGreen", ".LauncherYellow", ".LauncherVsc",
            ".LauncherSc", ".LauncherRed", ".LauncherChequered"};
    private static final Object LOCK = new Object();

    /** Alias class suffix for a state; null state maps to the default alias. */
    public static String aliasFor(FlagState s) {
        if (s == null) return DEFAULT_ALIAS;
        switch (s) {
            case GREEN: return ".LauncherGreen";
            case YELLOW: return ".LauncherYellow";
            case VSC: return ".LauncherVsc";
            case SC: return ".LauncherSc";
            case RED: return ".LauncherRed";
            case CHEQUERED: return ".LauncherChequered";
            default: return DEFAULT_ALIAS;
        }
    }

    /** Switch to the alias for {@code state}. No-op while the toggle is off. Null state restores default. */
    public static boolean apply(Context ctx, FlagState state) {
        if (state == null) return restoreDefault(ctx);
        try {
            if (!ProbeConfig.dynamicIcons(ctx)) return false;
            return switchTo(ctx, aliasFor(state));
        } catch (Throwable t) {
            record(ctx, "apply error: " + t);
            return false;
        }
    }

    /** Immediate return to the default alias regardless of the toggle (used by OFF and Stop). */
    public static boolean restoreDefault(Context ctx) {
        try {
            return switchTo(ctx, DEFAULT_ALIAS);
        } catch (Throwable t) {
            record(ctx, "restore error: " + t);
            return false;
        }
    }

    /** Alias suffix currently enabled (e.g. ".LauncherRed"), or null if none or unreadable. */
    public static String enabledAlias(Context ctx) {
        try {
            PackageManager pm = ctx.getPackageManager();
            String found = null;
            for (String a : ALL) {
                if (isEnabled(pm, cn(ctx, a), a)) {
                    if (found != null) return found; // more than one: report the first, switchTo repairs it
                    found = a;
                }
            }
            return found;
        } catch (Throwable t) {
            return null;
        }
    }

    public static String lastResult(Context ctx) {
        return ProbeConfig.iconLastResult(ctx);
    }

    // ---- internals ----

    private static boolean switchTo(Context ctx, String target) {
        synchronized (LOCK) {
            PackageManager pm = ctx.getPackageManager();
            int n = ALL.length;
            boolean[] before = new boolean[n];
            int enabledCount = 0;
            for (int i = 0; i < n; i++) {
                before[i] = isEnabled(pm, cn(ctx, ALL[i]), ALL[i]);
                if (before[i]) enabledCount++;
            }
            boolean[] want = new boolean[n];
            for (int i = 0; i < n; i++) want[i] = ALL[i].equals(target);
            if (java.util.Arrays.equals(before, want)) { // dedupe
                return true;
            }
            try {
                write(ctx, pm, want, before);
            } catch (Throwable t) {
                record(ctx, "switch to " + target + " failed: " + t);
            }
            if (matches(ctx, pm, want)) {
                record(ctx, "ok " + target);
                return true;
            }
            // Verification failed: roll back to the snapshot, then guarantee at least one entry.
            try { write(ctx, pm, before, null); } catch (Throwable ignored) { }
            if (countEnabled(ctx, pm) == 0) {
                try {
                    pm.setComponentEnabledSetting(cn(ctx, DEFAULT_ALIAS),
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
                } catch (Throwable ignored) { }
            }
            record(ctx, "rolled back after failed switch to " + target
                    + " (enabled now: " + enabledAlias(ctx) + ")");
            return false;
        }
    }

    /**
     * API 33+: one atomic batch. Older: enable the new alias first, then disable the others, so a
     * launcher entry exists at every step.
     */
    private static void write(Context ctx, PackageManager pm, boolean[] state, boolean[] unused) {
        int n = ALL.length;
        if (Build.VERSION.SDK_INT >= 33) {
            List<PackageManager.ComponentEnabledSetting> list = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                if (!state[i]) continue;
                list.add(new PackageManager.ComponentEnabledSetting(cn(ctx, ALL[i]),
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP));
            }
            for (int i = 0; i < n; i++) {
                if (state[i]) continue;
                list.add(new PackageManager.ComponentEnabledSetting(cn(ctx, ALL[i]),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP));
            }
            pm.setComponentEnabledSettings(list);
            return;
        }
        for (int i = 0; i < n; i++) {
            if (state[i]) pm.setComponentEnabledSetting(cn(ctx, ALL[i]),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        }
        for (int i = 0; i < n; i++) {
            if (!state[i]) pm.setComponentEnabledSetting(cn(ctx, ALL[i]),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        }
    }

    private static boolean matches(Context ctx, PackageManager pm, boolean[] want) {
        for (int i = 0; i < ALL.length; i++) {
            if (isEnabled(pm, cn(ctx, ALL[i]), ALL[i]) != want[i]) return false;
        }
        return true;
    }

    private static int countEnabled(Context ctx, PackageManager pm) {
        int c = 0;
        for (String a : ALL) if (isEnabled(pm, cn(ctx, a), a)) c++;
        return c;
    }

    /** Effective enabled state; STATE_DEFAULT follows the manifest (only the default alias is enabled). */
    private static boolean isEnabled(PackageManager pm, ComponentName c, String alias) {
        int s = pm.getComponentEnabledSetting(c);
        if (s == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return true;
        if (s == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) return DEFAULT_ALIAS.equals(alias);
        return false;
    }

    private static ComponentName cn(Context ctx, String alias) {
        return new ComponentName(ctx.getPackageName(), ctx.getPackageName() + alias);
    }

    private static void record(Context ctx, String msg) {
        try { ProbeConfig.setIconLastResult(ctx, msg + " @" + System.currentTimeMillis()); }
        catch (Throwable ignored) { }
    }
}

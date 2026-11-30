package dev.instinct.f1nowbar.probe;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.service.notification.StatusBarNotification;

/**
 * Read-only diagnostics for the direct Now Bar / Live Updates experiment. Looks ONLY at this app's
 * own settings state and its own posted notification: no notification listener, no other apps' data,
 * nothing leaves the device (the UI shows this text and offers a manual copy button).
 *
 * Sections are labelled ALLOWED / ELIGIBLE / OBSERVED so a device test can tell apart
 * "the user setting is off", "Android says the notification is not promotable" and
 * "Android did not promote it". The Now Bar itself cannot be queried; the last line says so.
 */
public final class ProbeDiagnostics {
    private ProbeDiagnostics() {}

    /** Copies of ReplayService's channel id and notification id, so this file has no cross-file
     *  compile dependency. Keep in sync if ReplayService ever changes them ("f1_status", 1). */
    private static final String CHANNEL = "f1_status";
    private static final int OWN_NOTIFICATION_ID = 1;

    /** Plain-text snapshot of everything the morning device test needs. Safe to call on any API level. */
    public static String describe(Context ctx) {
        StringBuilder r = new StringBuilder();
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        r.append("F1 Now Bar probe diagnostics\n");
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            r.append("app: ").append(pi.packageName).append(' ').append(pi.versionName).append('\n');
        } catch (Exception e) {
            r.append("app: ").append(ctx.getPackageName()).append('\n');
        }
        r.append("device API: ").append(Build.VERSION.SDK_INT).append('\n');
        r.append("samsung extras toggle: ").append(ProbeConfig.samsungExtras(ctx) ? "ON" : "OFF")
         .append(", chip mode: ").append(ProbeConfig.mode(ctx)).append('\n');

        r.append("\nALLOWED (settings state)\n");
        r.append("  notifications enabled: ").append(nm.areNotificationsEnabled()).append('\n');
        NotificationChannel ch = nm.getNotificationChannel(CHANNEL);
        if (ch == null) {
            r.append("  channel ").append(CHANNEL).append(": not created yet (start a replay once)\n");
        } else {
            int imp = ch.getImportance();
            r.append("  channel ").append(CHANNEL).append(" importance: ").append(imp)
             .append(imp == NotificationManager.IMPORTANCE_MIN ? " (IMPORTANCE_MIN disqualifies Live Updates)" : "").append('\n');
        }
        if (Build.VERSION.SDK_INT >= 36) {
            r.append("  canPostPromotedNotifications: ").append(nm.canPostPromotedNotifications())
             .append("   <- as reported by the system (cause not established)\n");
        } else {
            r.append("  canPostPromotedNotifications: unavailable below Android 16 (API 36)\n");
        }

        r.append("\nELIGIBLE (what Android says about a notification this app would post)\n");
        if (Build.VERSION.SDK_INT >= 36) {
            try {
                Snapshot demo = new Snapshot(new String[]{"VER", "NOR", "LEC"}, FlagState.GREEN,
                        "diagnostics", 9, true, 69, null);
                Notification candidate = LiveUpdateNotifier.build(ctx, CHANNEL, demo, null, true, null, null,
                        ProbeConfig.mode(ctx));
                r.append("  hasPromotableCharacteristics: ").append(candidate.hasPromotableCharacteristics()).append('\n');
            } catch (Throwable t) {
                r.append("  hasPromotableCharacteristics: could not evaluate (")
                 .append(t.getClass().getSimpleName()).append(")\n");
            }
        } else {
            r.append("  Live Updates do not exist below Android 16 (API 36)\n");
        }

        r.append("\nOBSERVED (this app's own posted notification, if any)\n");
        StatusBarNotification own = null;
        try {
            for (StatusBarNotification sbn : nm.getActiveNotifications()) {
                if (sbn.getId() == OWN_NOTIFICATION_ID && ctx.getPackageName().equals(sbn.getPackageName())) {
                    own = sbn;
                    break;
                }
            }
        } catch (Throwable t) {
            r.append("  active notification query failed: ").append(t.getClass().getSimpleName()).append('\n');
        }
        if (own == null) {
            r.append("  no active notification from this app right now (start a replay, then re-check)\n");
        } else {
            Notification n = own.getNotification();
            r.append("  posted: yes, ongoing: ").append(own.isOngoing()).append('\n');
            if (Build.VERSION.SDK_INT >= 36) {
                boolean promoted = (n.flags & Notification.FLAG_PROMOTED_ONGOING) != 0;
                r.append("  FLAG_PROMOTED_ONGOING: ").append(promoted)
                 .append(promoted ? "   <- Android promoted it (Live Update is active)"
                                  : "   <- NOT promoted; it is an ordinary notification").append('\n');
            }
            if (n.extras != null) {
                String tmpl = n.extras.getString(Notification.EXTRA_TEMPLATE);
                r.append("  style template: ").append(tmpl == null ? "none" : tmpl).append('\n');
                r.append("  ProgressStyle in use: ")
                 .append(tmpl != null && tmpl.endsWith("ProgressStyle")).append('\n');
                r.append("  legacy EXTRA_PROGRESS present (separate from ProgressStyle): ")
                 .append(n.extras.containsKey(Notification.EXTRA_PROGRESS)).append('\n');
            }
            r.append("  small icon present: ").append(n.getSmallIcon() != null)
             .append(", large icon present: ").append(n.getLargeIcon() != null).append('\n');
        }
        r.append("\nICONS (launcher icon, experimental)\n");
        r.append("  toggle: ").append(ProbeConfig.dynamicIcons(ctx) ? "ON" : "OFF").append('\n');
        r.append("  enabled launcher alias: ").append(IconSwitcher.enabledAlias(ctx)).append('\n');
        r.append("  last switch result: ").append(IconSwitcher.lastResult(ctx)).append('\n');
        r.append("  Note: the Now Bar left badge did not follow this toggle in testing; no extra large icon is posted (large icon present above should read false).\n");

        r.append("\nThe Now Bar itself can only be confirmed by looking at the lock screen / AOD;")
         .append(" this report cannot see it.\n");
        return r.toString();
    }
}

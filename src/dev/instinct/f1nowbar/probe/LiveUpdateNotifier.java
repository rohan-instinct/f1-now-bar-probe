package dev.instinct.f1nowbar.probe;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;

/**
 * Builds the status notification. Probe variant of the 0.2.1 notifier: same frozen signatures,
 * same BAR/TEXT behaviour, same TEXT-mode no-progress guarantee. Differences from 0.2.1:
 *  - The always-on LiveBridge chipExpandedText extra is gone. This app is the bridge-free
 *    experiment; LiveBridge is expected to be OFF for it during testing.
 *  - When ProbeConfig.samsungExtras(ctx) is ON (default OFF), Samsung Now Bar extras are added
 *    under this app's own package identity via SamsungExtras. Unverified on device; the toggle
 *    exists so the effect can be measured with and without.
 * API 36+: Live Update (promotion request, status chip; BAR mode adds a ProgressStyle lap bar, TEXT mode has no progress).
 * Below 36: ordinary ongoing notification with a plain progress bar.
 * Never uses setColorized or RemoteViews (both disqualify a Live Update).
 */
final class LiveUpdateNotifier {
    private LiveUpdateNotifier() {}

    /** Key of Notification.EXTRA_REQUEST_PROMOTED_ONGOING; set via extras so it works on base 36 and 36.1. */
    static final String EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing";

    /** If true, TEXT mode also puts the chip text in the title (top three move to the text line) as a fallback for when
     *  the chip is not honoured. Default false: the chip routes are setShortCriticalText plus, when enabled, the
     *  Samsung extras; the title stays as in 0.2.0. */
    static final boolean TEXT_CHIP_VIA_TITLE = false;

    /** FROZEN signature (0.2.1). BAR = 0.2.0 behaviour with a corrected bar fill; TEXT = no progress of any kind on the
     *  source, chip text via setShortCriticalText. Same channel and caller-supplied notification id, so switching
     *  modes updates in place. */
    static Notification build(Context ctx, String channelId, Snapshot s, String note, boolean ongoing,
                              PendingIntent open, PendingIntent stop, NowBarMode mode) {
        if (mode == null) mode = NowBarMode.DEFAULT;
        boolean text = mode == NowBarMode.TEXT;
        String chip = ChipText.of(s);
        String body = s.text();
        if (note != null && !note.isEmpty()) body = body + " · " + note;
        String title = s.title();
        if (text && TEXT_CHIP_VIA_TITLE) {
            body = title + " · " + body;
            title = chip;
        }
        Notification.Builder b = new Notification.Builder(ctx, channelId)
                .setSmallIcon(R.drawable.ic_f1)
                .setContentTitle(title)
                .setContentText(body)
                .setColor(s.flag.color)
                .setOngoing(ongoing)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_STATUS)
                .setContentIntent(open);
        // State-coloured badge (experimental, default OFF). setSmallIcon stays the monochrome ic_f1.
        if (ProbeConfig.dynamicIcons(ctx) && s.flag != null) b.setLargeIcon(IconFactory.badge(ctx, s.flag));
        if (ongoing && stop != null) b.addAction(new Notification.Action.Builder(null, "Stop", stop).build());
        boolean haveTotal = s.totalLaps > 0 && s.lap > 0;
        if (!text && haveTotal) {
            // BAR: standard progress extras on every API level.
            b.setProgress(s.totalLaps, Math.min(s.lap, s.totalLaps), false);
        }
        if (Build.VERSION.SDK_INT >= 36) Api36.apply(b, s, ongoing, haveTotal && !text, chip);
        if (ProbeConfig.samsungExtras(ctx)) {
            // Experimental: Samsung Now Bar extras under our own package identity (no spoofing).
            // Read on every build, so toggling the pref applies to the next post without a restart.
            String[] kv = SamsungExtras.extrasFor(s, chip, mode);
            Bundle ex = b.getExtras();
            for (int i = 0; i + 1 < kv.length; i += 2) {
                if (SamsungExtras.isProgressKey(kv[i])) ex.putInt(kv[i], Integer.parseInt(kv[i + 1]));
                else ex.putCharSequence(kv[i], kv[i + 1]);
            }
        }
        Notification n = b.build();
        if (text) {
            // Guarantee: no progress extras at all, so nothing downstream can force a percentage chip.
            n.extras.remove(Notification.EXTRA_PROGRESS);
            n.extras.remove(Notification.EXTRA_PROGRESS_MAX);
            n.extras.remove(Notification.EXTRA_PROGRESS_INDETERMINATE);
        }
        return n;
    }

    /** 0.2.0-compatible overload: BAR mode. */
    static Notification build(Context ctx, String channelId, Snapshot s, String note, boolean ongoing,
                              PendingIntent open, PendingIntent stop) {
        return build(ctx, channelId, s, note, ongoing, open, stop, NowBarMode.BAR);
    }

    /** Short chip text; same as ChipText.of (kept for callers of 0.2.0). */
    static String chip(Snapshot s) { return ChipText.of(s); }

    private static final class Api36 {
        static void apply(Notification.Builder b, Snapshot s, boolean ongoing, boolean withBar, String chip) {
            b.setShortCriticalText(chip);
            if (ongoing) b.getExtras().putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true);
            if (!withBar) return;   // TEXT mode or unknown total: no ProgressStyle, lap shown as text only
            int max = s.totalLaps;
            int lap = Math.max(0, Math.min(s.lap, max));
            Notification.ProgressStyle ps = new Notification.ProgressStyle()
                    .setStyledByProgress(true)
                    .setProgress(lap)
                    .addProgressSegment(new Notification.ProgressStyle.Segment(max).setColor(s.flag.color));
            b.setStyle(ps);
        }
    }
}

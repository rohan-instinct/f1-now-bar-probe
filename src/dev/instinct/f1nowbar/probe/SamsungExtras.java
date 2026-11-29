package dev.instinct.f1nowbar.probe;

/**
 * Samsung Now Bar extras posted under this app's OWN package identity (no spoofing, no allowlist
 * bypass). Key names mirror the ones LiveBridge's SamsungLiveUpdateReparser writes
 * (Spottq/livebridge, commit 21d5475). Pure (no Android imports) so the JVM tests can pin them.
 *
 * UNVERIFIED on device: whether One UI 8 honours these extras for a non-allowlisted package is
 * exactly what this probe exists to measure. They are applied only when the in-app
 * "Samsung extras" toggle is ON (ProbeConfig.samsungExtras, default OFF).
 */
public final class SamsungExtras {
    private SamsungExtras() {}

    static final String PREFIX = "android.ongoingActivityNoti.";
    /** Main text of the Now Bar card. */
    public static final String KEY_PRIMARY_INFO = PREFIX + "primaryInfo";
    /** Text of the minimised status chip. */
    public static final String KEY_CHIP_EXPANDED_TEXT = PREFIX + "chipExpandedText";
    /** Progress value / maximum for the card's bar (integer-valued, decimal-encoded in extrasFor). */
    public static final String KEY_PROGRESS = PREFIX + "progress";
    public static final String KEY_PROGRESS_MAX = PREFIX + "progressMax";

    /** True for the two integer-valued keys; callers putInt these, putCharSequence the rest. */
    public static boolean isProgressKey(String key) {
        return KEY_PROGRESS.equals(key) || KEY_PROGRESS_MAX.equals(key);
    }

    /**
     * Flat {key, value, key, value, ...} array of the extras to add for one snapshot.
     * BAR with a known total also carries progress/progressMax (clamped to the total);
     * TEXT mode never carries progress keys, matching the notifier's no-progress guarantee.
     */
    public static String[] extrasFor(Snapshot s, String chip, NowBarMode mode) {
        if (mode != NowBarMode.TEXT && s.totalLaps > 0 && s.lap > 0) {
            return new String[]{
                    KEY_PRIMARY_INFO, s.title(),
                    KEY_CHIP_EXPANDED_TEXT, chip,
                    KEY_PROGRESS, String.valueOf(Math.min(s.lap, s.totalLaps)),
                    KEY_PROGRESS_MAX, String.valueOf(s.totalLaps)};
        }
        return new String[]{
                KEY_PRIMARY_INFO, s.title(),
                KEY_CHIP_EXPANDED_TEXT, chip};
    }
}

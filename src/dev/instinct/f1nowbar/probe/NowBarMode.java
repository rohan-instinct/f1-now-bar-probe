package dev.instinct.f1nowbar.probe;

/** How the notification feeds LiveBridge. FROZEN INTERFACE (0.2.1). */
public enum NowBarMode {
    /** Bridged card has a progress bar; LiveBridge forces the minimised chip to "NN%". Same as 0.2.0. */
    BAR,
    /** Chip shows "9/69" or SC/VSC/YEL/RED/FIN. No EXTRA_PROGRESS/EXTRA_PROGRESS_MAX on the source, so LiveBridge shows no bar. */
    TEXT;

    public static final String PREF_FILE = "f1nowbar";
    public static final String PREF_KEY = "now_bar_mode";
    /** Default for a fresh install and for 0.2.0 -> 0.2.1 upgrades without a stored value. */
    public static final NowBarMode DEFAULT = TEXT;

    public static NowBarMode fromString(String s) {
        if (s == null) return DEFAULT;
        try { return valueOf(s); } catch (IllegalArgumentException e) { return DEFAULT; }
    }
}

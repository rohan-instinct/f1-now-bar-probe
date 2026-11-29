package dev.instinct.f1nowbar.probe;

/** Pure (no Android) text for the minimised Now Bar chip. FROZEN behaviour (0.2.1), tests pin it. */
public final class ChipText {
    private ChipText() {}

    /**
     * TEXT mode: flag states win ("YEL", "VSC", "SC", "RED", "FIN"); on green show "lap/total" ("9/69");
     * total unknown -> "L9" (never invent a total); lap unknown -> "GREEN".
     * BAR mode: the same string, but only used as the source's setShortCriticalText; LiveBridge replaces it with "NN%".
     */
    public static String of(Snapshot s) {
        switch (s.flag) {
            case YELLOW: return "YEL";
            case VSC: return "VSC";
            case SC: return "SC";
            case RED: return "RED";
            case CHEQUERED: return "FIN";
            default:
                if (s.lap > 0 && s.totalLaps > 0) return Math.min(s.lap, s.totalLaps) + "/" + s.totalLaps;
                if (s.lap > 0) return "L" + s.lap;
                return "GREEN";
        }
    }
}

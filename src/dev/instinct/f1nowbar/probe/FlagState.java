package dev.instinct.f1nowbar.probe;

/** Track status shown in the notification. Colours are ARGB. */
public enum FlagState {
    GREEN("\uD83D\uDFE2 GREEN", 0xFF16A34A),
    YELLOW("\uD83D\uDFE1 YELLOW", 0xFFF5C400),
    VSC("\uD83D\uDFE1 VIRTUAL SAFETY CAR", 0xFFEAB308),
    SC("\uD83D\uDFE0 SAFETY CAR", 0xFFF97316),
    RED("\uD83D\uDD34 RED FLAG", 0xFFDC2626),
    CHEQUERED("\uD83C\uDFC1 FINISHED", 0xFF4B5563);

    public final String label;
    public final int color;

    FlagState(String label, int color) {
        this.label = label;
        this.color = color;
    }
}

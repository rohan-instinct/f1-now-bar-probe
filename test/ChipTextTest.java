import dev.instinct.f1nowbar.probe.*;

/** Pins ChipText and NowBarMode (0.2.1). Pure Java, no Android. Exits non-zero on any failed check. */
public class ChipTextTest {
  static int fails = 0, total = 0;
  static void check(boolean ok, String what) { total++; System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }
  static final String[] T3 = {"VER", "NOR", "LEC"};
  static String chip(FlagState f, int lap, int total) { return ChipText.of(new Snapshot(T3, f, "", lap, false, total, null)); }
  static void eq(String got, String want, String what) { check(want.equals(got), what + " -> " + got); }

  public static void main(String[] a) {
    eq(chip(FlagState.YELLOW, 9, 69), "YEL", "yellow");
    eq(chip(FlagState.VSC, 9, 69), "VSC", "VSC");
    eq(chip(FlagState.SC, 9, 69), "SC", "SC");
    eq(chip(FlagState.RED, 9, 69), "RED", "red");
    eq(chip(FlagState.CHEQUERED, 69, 69), "FIN", "chequered");
    eq(chip(FlagState.VSC, 0, 0), "VSC", "VSC with unknown lap and total");
    eq(chip(FlagState.SC, 12, 0), "SC", "SC with unknown total");
    eq(chip(FlagState.YELLOW, 0, 69), "YEL", "yellow with lap 0");
    eq(chip(FlagState.GREEN, 9, 69), "9/69", "green lap/total");
    eq(chip(FlagState.GREEN, 1, 69), "1/69", "green first lap");
    eq(chip(FlagState.GREEN, 69, 69), "69/69", "green last lap");
    eq(chip(FlagState.GREEN, 70, 69), "69/69", "lap beyond total clamps");
    eq(chip(FlagState.GREEN, 9, 0), "L9", "green total unknown -> L9, no invented total");
    eq(chip(FlagState.GREEN, 9, -5), "L9", "negative total treated as unknown");
    eq(chip(FlagState.GREEN, 0, 69), "GREEN", "green lap 0 with total");
    eq(chip(FlagState.GREEN, 0, 0), "GREEN", "green lap 0 total 0");
    for (FlagState f : FlagState.values()) check(chip(f, 5, 60) != null && !chip(f, 5, 60).isEmpty(), "every flag has chip text: " + f);
    check(chip(FlagState.GREEN, 9, 69).length() <= 5 && chip(FlagState.GREEN, 100, 100).length() <= 7, "chip stays short");

    check(NowBarMode.DEFAULT == NowBarMode.TEXT, "default is TEXT");
    check(NowBarMode.fromString(null) == NowBarMode.DEFAULT, "fromString null -> default (fresh install, 0.2.0 upgrade)");
    check(NowBarMode.fromString("") == NowBarMode.DEFAULT, "fromString empty -> default");
    check(NowBarMode.fromString("garbage") == NowBarMode.DEFAULT, "fromString garbage -> default");
    check(NowBarMode.fromString("text") == NowBarMode.DEFAULT, "fromString is case sensitive, lowercase -> default");
    check(NowBarMode.fromString("BAR") == NowBarMode.BAR, "fromString BAR");
    check(NowBarMode.fromString("TEXT") == NowBarMode.TEXT, "fromString TEXT");
    for (NowBarMode m : NowBarMode.values()) check(NowBarMode.fromString(m.name()) == m, "name() round trip " + m);
    check("f1nowbar".equals(NowBarMode.PREF_FILE) && "now_bar_mode".equals(NowBarMode.PREF_KEY), "pref file and key frozen");
    check(NowBarMode.values().length == 2, "exactly two modes");

    System.out.println(total + " checks, " + fails + " failed");
    if (fails > 0) System.exit(1);
  }
}

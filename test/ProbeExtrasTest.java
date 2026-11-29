import dev.instinct.f1nowbar.probe.*;

/** Pins SamsungExtras.extrasFor (probe). Pure Java, no Android. Exits non-zero on any failed check. */
public class ProbeExtrasTest {
  static int fails = 0, total = 0;
  static void check(boolean ok, String what) { total++; System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }
  static final String[] T3 = {"VER", "NOR", "LEC"};
  static String[] kv(FlagState f, int lap, int total, NowBarMode m) {
    Snapshot s = new Snapshot(T3, f, "", lap, false, total, null);
    return SamsungExtras.extrasFor(s, ChipText.of(s), m);
  }
  static String get(String[] kv, String key) {
    for (int i = 0; i + 1 < kv.length; i += 2) if (kv[i].equals(key)) return kv[i + 1];
    return null;
  }

  public static void main(String[] a) {
    String[] bar = kv(FlagState.GREEN, 9, 69, NowBarMode.BAR);
    check(bar.length == 8, "BAR with known total carries 4 extras");
    check("9".equals(get(bar, SamsungExtras.KEY_PROGRESS)), "BAR progress is the lap");
    check("69".equals(get(bar, SamsungExtras.KEY_PROGRESS_MAX)), "BAR progress max is the total");
    check("9/69".equals(get(bar, SamsungExtras.KEY_CHIP_EXPANDED_TEXT)), "BAR chip text is lap/total");
    String primary = get(bar, SamsungExtras.KEY_PRIMARY_INFO);
    check(primary != null && primary.startsWith("P1 VER"), "primaryInfo is the top-3 title -> " + primary);

    String[] text = kv(FlagState.GREEN, 9, 69, NowBarMode.TEXT);
    check(text.length == 4, "TEXT carries only the text extras");
    check(get(text, SamsungExtras.KEY_PROGRESS) == null && get(text, SamsungExtras.KEY_PROGRESS_MAX) == null,
          "TEXT never carries progress keys");
    check("9/69".equals(get(text, SamsungExtras.KEY_CHIP_EXPANDED_TEXT)), "TEXT chip is lap/total");
    check("SC".equals(get(kv(FlagState.SC, 40, 69, NowBarMode.TEXT), SamsungExtras.KEY_CHIP_EXPANDED_TEXT)),
          "flag wins over lap in the chip");

    check(get(kv(FlagState.GREEN, 9, 0, NowBarMode.BAR), SamsungExtras.KEY_PROGRESS) == null,
          "BAR without a known total has no progress keys");
    check("69".equals(get(kv(FlagState.GREEN, 70, 69, NowBarMode.BAR), SamsungExtras.KEY_PROGRESS)),
          "progress clamps at the total");

    for (String k : new String[]{SamsungExtras.KEY_PRIMARY_INFO, SamsungExtras.KEY_CHIP_EXPANDED_TEXT,
                                 SamsungExtras.KEY_PROGRESS, SamsungExtras.KEY_PROGRESS_MAX}) {
      check(k.startsWith("android.ongoingActivityNoti."), "key shares the ongoingActivityNoti prefix: " + k);
    }
    check(SamsungExtras.isProgressKey(SamsungExtras.KEY_PROGRESS)
          && SamsungExtras.isProgressKey(SamsungExtras.KEY_PROGRESS_MAX)
          && !SamsungExtras.isProgressKey(SamsungExtras.KEY_PRIMARY_INFO)
          && !SamsungExtras.isProgressKey(SamsungExtras.KEY_CHIP_EXPANDED_TEXT),
          "isProgressKey matches exactly the two progress keys");

    System.out.println(total + " checks, " + fails + " failed");
    if (fails > 0) System.exit(1);
  }
}

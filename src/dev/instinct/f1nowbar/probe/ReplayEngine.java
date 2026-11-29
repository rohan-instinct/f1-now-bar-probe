package dev.instinct.f1nowbar.probe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Pure-Java timeline. Feed it events, then call advanceTo(timeMs) in increasing order. */
public final class ReplayEngine {
    private static final class Ev {
        final long t;
        final int kind; // 0 = position, 1 = race control, 2 = lap start (timing data)
        final String driver;   // position
        final int position;    // position
        final String category, flag, scope, message; // race control
        final int lap;
        final int seq;
        Ev(long t, int kind, String driver, int position, String category, String flag,
           String scope, String message, int lap, int seq) {
            this.t = t; this.kind = kind; this.driver = driver; this.position = position;
            this.category = category; this.flag = flag; this.scope = scope; this.message = message;
            this.lap = lap; this.seq = seq;
        }
    }

    private final List<Ev> events = new ArrayList<>();
    private boolean sorted = false;
    private int cursor = 0;
    private int seq = 0;

    // live state
    private final Map<String, Integer> pos = new HashMap<>();
    private final Map<String, Long> posAt = new HashMap<>();
    private final Map<String, Long> posSeq = new HashMap<>();
    private boolean demo = false;
    private long chequeredAt = -1;
    private boolean started = false; // race (first SESSION STARTED) has begun in replay time
    private final TreeSet<String> yellowSectors = new TreeSet<>();
    private String base = "GREEN"; // GREEN, VSC, SC, RED, CHEQ
    private boolean vscEnding = false;
    private boolean scIn = false;
    private int lap = 0;
    private int totalLaps = 0; // 0 = unknown
    private final List<int[]> markers = new ArrayList<>();
    private FlagState prevFlag = FlagState.GREEN;
    private long first = Long.MAX_VALUE, last = Long.MIN_VALUE, startAt = -1;

    public void addPosition(long t, String driverCode, int position) {
        events.add(new Ev(t, 0, driverCode, position, null, null, null, null, 0, seq++));
        touch(t);
    }

    public void addRaceControl(long t, int lapNo, String category, String flag, String scope, String message) {
        events.add(new Ev(t, 1, null, 0, category, flag, scope, message == null ? "" : message, lapNo, seq++));
        touch(t);
        if (message != null && message.contains("SESSION STARTED") && startAt < 0) startAt = t;
        if (chequeredAt < 0 && ("CHEQUERED".equals(flag) || (message != null && message.contains("SESSION FINISHED")))) chequeredAt = t;
    }

    /** A driver started lap lapNo at time t (OpenF1 laps date_start). The race's current lap is the highest lap started by anyone, i.e. the leader's lap in progress.
     *  Does not move the replay start/end. */
    public void addLapStart(long t, int lapNo) {
        if (lapNo < 1) return;
        events.add(new Ev(t, 2, null, 0, null, null, null, "", lapNo, seq++));
        sorted = false;
        hasLapTiming = true;
    }
    public boolean hasLapTiming() { return hasLapTiming; }
    private boolean hasLapTiming = false;

    private void touch(long t) {
        if (t < first) first = t;
        if (t > last) last = t;
        sorted = false;
    }

    /** Time the replay should begin: just before the first race-start status, else the first event. */
    public long startTime() {
        return startAt >= 0 ? Math.max(first, startAt - 60_000) : first;
    }

    /** Replay end: two minutes after the chequered flag (final order settles), else the last event. */
    public long endTime() { return chequeredAt >= 0 ? Math.min(last, chequeredAt + 120_000) : last; }

    /** Marks the engine as the offline scripted demo; snapshots then say so in their text. */
    public void setDemo(boolean d) { demo = d; }
    public boolean isDemo() { return demo; }

    /** Race distance in laps from a recorded source (OpenF1 session_result of the winner). 0 or less = unknown. */
    public void setTotalLaps(int n) { totalLaps = n > 0 ? n : 0; }
    public int totalLaps() { return totalLaps; }

    public void reset() {
        cursor = 0; pos.clear(); posAt.clear(); posSeq.clear(); yellowSectors.clear(); base = "GREEN"; vscEnding = false; scIn = false; lap = 0; peak = null; started = false; markers.clear(); prevFlag = FlagState.GREEN;
    }

    private void sortIfNeeded() {
        if (sorted) return;
        Collections.sort(events, new Comparator<Ev>() {
            @Override public int compare(Ev a, Ev b) {
                if (a.t != b.t) return a.t < b.t ? -1 : 1;
                return Integer.compare(a.seq, b.seq);
            }
        });
        sorted = true;
    }

    public void advanceTo(long timeMs) {
        sortIfNeeded();
        while (cursor < events.size() && events.get(cursor).t <= timeMs) {
            apply(events.get(cursor++));
        }
    }

    // Short flags (a yellow can last a few seconds) would be skipped at high replay speed,
    // so the most severe state seen since the last clearPeak() is kept on screen.
    private Snapshot peak;

    public void clearPeak() { peak = null; }

    private void apply(Ev e) {
        applyInner(e);
        if (e.kind == 1) {
            Snapshot cur = current();
            // A marker is added when a yellow/VSC/SC/red period starts (state changes into it), at the lap of that recorded message.
            if (cur.flag != prevFlag) {
                if (cur.flag != FlagState.GREEN && cur.flag != FlagState.CHEQUERED) markers.add(new int[]{cur.lap, cur.flag.ordinal()});
                prevFlag = cur.flag;
            }
            if (peak == null || (cur.flag != FlagState.CHEQUERED && cur.flag.ordinal() > peak.flag.ordinal())) {
                peak = cur;
            }
        }
    }

    private void applyInner(Ev e) {
        if (e.kind == 2) { if (e.lap > lap) lap = e.lap; return; }
        if (e.kind == 0) {
            pos.put(e.driver, e.position);
            posAt.put(e.driver, e.t);
            posSeq.put(e.driver, (long) e.seq);
            return;
        }
        // Race control before the first "SESSION STARTED" is pre-race noise (practice yellows,
        // aborted start, pit exit lights). Ignore it so it cannot show as a race flag.
        if (startAt >= 0 && e.t < startAt) return;
        if (!started) { if (e.message.toUpperCase().contains("SESSION STARTED")) started = true; else if (startAt >= 0) started = true; }
        if (e.lap > lap) lap = e.lap;
        String msg = e.message.toUpperCase();
        String cat = e.category == null ? "" : e.category;
        String flag = e.flag == null ? "" : e.flag;
        String scope = e.scope == null ? "" : e.scope;
        if (base.equals("CHEQ")) return; // the flag has fallen: nothing later changes the result
        if (cat.equals("SessionStatus")) {
            if (msg.contains("SESSION ABORTED") || msg.contains("SESSION SUSPENDED")) { base = "RED"; yellowSectors.clear(); scIn = false; }
            else if (msg.contains("SESSION STARTED")) {
                // restart after a red flag; also the very first start
                base = "GREEN"; vscEnding = false; scIn = false; yellowSectors.clear();
            }
            else if (msg.contains("SESSION FINISHED")) { base = "CHEQ"; }
            return;
        }
        if (cat.equals("SafetyCar")) {
            if (base.equals("RED")) return; // red outranks everything until the restart
            if (msg.contains("VIRTUAL SAFETY CAR DEPLOYED")) { if (!base.equals("SC")) { base = "VSC"; vscEnding = false; } }
            else if (msg.contains("VIRTUAL SAFETY CAR ENDING")) { if (base.equals("VSC")) vscEnding = true; }
            else if (msg.contains("SAFETY CAR DEPLOYED")) { base = "SC"; scIn = false; }
            else if (msg.contains("SAFETY CAR IN THIS LAP")) { if (base.equals("SC")) scIn = true; } // still SC until TRACK CLEAR
            return;
        }
        if (cat.equals("Flag")) {
            if (flag.equals("RED")) { base = "RED"; yellowSectors.clear(); scIn = false; vscEnding = false; }
            else if (flag.equals("CHEQUERED")) { base = "CHEQ"; }
            else if (flag.equals("GREEN") && scope.equals("Track")) {
                // "GREEN LIGHT - PIT EXIT OPEN" is not a track-wide green; it opens during red flags too.
                if (!msg.contains("PIT EXIT") && !base.equals("RED")) { base = "GREEN"; vscEnding = false; scIn = false; }
            }
            else if (flag.equals("CLEAR")) {
                if (scope.equals("Track")) {
                    // TRACK CLEAR ends SC/VSC and yellows, but a red flag only ends at SESSION STARTED
                    if (!base.equals("RED")) { base = "GREEN"; vscEnding = false; scIn = false; }
                    yellowSectors.clear();
                } else if (scope.equals("Sector")) {
                    yellowSectors.remove(sectorOf(e));
                }
            }
            else if (flag.equals("YELLOW") || flag.equals("DOUBLE YELLOW")) {
                if (base.equals("RED")) return;
                if (scope.equals("Track")) { yellowSectors.add("track"); }
                else if (scope.equals("Sector")) yellowSectors.add(sectorOf(e));
            }
        }
    }

    private static String sectorOf(Ev e) {
        // "DOUBLE YELLOW IN TRACK SECTOR 7" / "CLEAR IN TRACK SECTOR 7"
        String m = e.message.toUpperCase();
        int i = m.lastIndexOf("SECTOR ");
        return i >= 0 ? m.substring(i + 7).trim() : "?";
    }

    public Snapshot snapshot() {
        Snapshot cur = current();
        if (peak != null && cur.flag != FlagState.CHEQUERED && peak.flag.ordinal() > cur.flag.ordinal()) {
            return new Snapshot(cur.top3, peak.flag, peak.detail, cur.lap, demo, cur.totalLaps, cur.markers);
        }
        return cur;
    }

    private Snapshot current() {
        String[] top = new String[]{"---", "---", "---"};
        long[] bestAt = new long[3]; long[] bestSeq = new long[3];
        for (Map.Entry<String, Integer> en : pos.entrySet()) {
            int p = en.getValue();
            if (p < 1 || p > 3) continue;
            long at = posAt.get(en.getKey()), sq = posSeq.get(en.getKey());
            // Two drivers can briefly both hold a position (updates arrive one driver at a time):
            // the most recently reported one wins, deterministically.
            if (top[p - 1].equals("---") || at > bestAt[p - 1] || (at == bestAt[p - 1] && sq > bestSeq[p - 1])) {
                top[p - 1] = en.getKey(); bestAt[p - 1] = at; bestSeq[p - 1] = sq;
            }
        }
        FlagState f; String detail = "";
        switch (base) {
            case "RED": f = FlagState.RED; break;
            case "SC": f = FlagState.SC; detail = scIn ? "coming in" : ""; break;
            case "VSC": f = FlagState.VSC; detail = vscEnding ? "ending" : ""; break;
            case "CHEQ": f = FlagState.CHEQUERED; break;
            default:
                if (!yellowSectors.isEmpty()) {
                    f = FlagState.YELLOW;
                    if (yellowSectors.size() == 1) {
                        String s = yellowSectors.first();
                        detail = s.equals("track") ? "" : "Marshal sector " + s; // FIA marshal sector, not one of the 3 timing sectors
                    } else detail = yellowSectors.size() + " marshal sectors";
                } else f = FlagState.GREEN;
        }
        // The lap is the lap in progress (race control's lap_number), not completed laps. Total is shown only if consistent with it.
        int tl = totalLaps >= lap ? totalLaps : 0;
        int[][] mk = markers.toArray(new int[0][]);
        return new Snapshot(top, f, detail, lap, demo, tl, mk);
    }
}

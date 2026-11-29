package dev.instinct.f1nowbar.probe;

/** SCRIPTED, NOT A REAL RACE. Offline scripted sequence (about 80 seconds at 1x) so flag colours can be tested without internet. */
public final class Demo {
    public static ReplayEngine build() {
        ReplayEngine e = new ReplayEngine();
        e.setDemo(true);
        e.setTotalLaps(20); // scripted: 20 laps, matching the last scripted lap
        long t0 = 1_000_000_000_000L;
        order(e, t0, "VER", "NOR", "LEC", "PIA");
        e.addRaceControl(t0 + 1_000, 1, "SessionStatus", "", "", "SESSION STARTED");
        e.addRaceControl(t0 + 61_000, 1, "Flag", "GREEN", "Track", "GREEN LIGHT - PIT EXIT OPEN");
        // swap order
        order(e, t0 + 66_000, "NOR", "VER", "LEC", "PIA");
        e.addRaceControl(t0 + 70_000, 5, "Flag", "YELLOW", "Sector", "YELLOW IN TRACK SECTOR 7");
        e.addRaceControl(t0 + 78_000, 5, "Flag", "CLEAR", "Sector", "CLEAR IN TRACK SECTOR 7");
        order(e, t0 + 80_000, "NOR", "LEC", "VER", "PIA");
        e.addRaceControl(t0 + 85_000, 9, "SafetyCar", "", "", "VIRTUAL SAFETY CAR DEPLOYED");
        e.addRaceControl(t0 + 93_000, 9, "SafetyCar", "", "", "VIRTUAL SAFETY CAR ENDING");
        e.addRaceControl(t0 + 98_000, 10, "Flag", "CLEAR", "Track", "TRACK CLEAR");
        e.addRaceControl(t0 + 105_000, 14, "SafetyCar", "", "", "SAFETY CAR DEPLOYED");
        order(e, t0 + 108_000, "NOR", "LEC", "PIA", "VER");
        e.addRaceControl(t0 + 118_000, 15, "Flag", "RED", "Track", "RED FLAG");
        e.addRaceControl(t0 + 126_000, 15, "Flag", "GREEN", "Track", "GREEN LIGHT - PIT EXIT OPEN");
        e.addRaceControl(t0 + 130_000, 15, "SessionStatus", "", "", "SESSION STARTED");
        order(e, t0 + 135_000, "VER", "NOR", "PIA", "LEC");
        e.addRaceControl(t0 + 145_000, 20, "Flag", "CHEQUERED", "Track", "CHEQUERED FLAG");
        return e;
    }

    private static void order(ReplayEngine e, long t, String... drivers) {
        for (int i = 0; i < drivers.length; i++) e.addPosition(t, drivers[i], i + 1);
    }
}

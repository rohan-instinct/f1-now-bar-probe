package dev.instinct.f1nowbar.probe;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONObject;

/** Loads a finished session from OpenF1's free historical API (no key). */
public final class OpenF1 {
    public static final String BASE = "https://api.openf1.org/v1/";

    public static String get(String path) throws Exception {
        Exception last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(BASE + path).openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(45000);
                int code = c.getResponseCode();
                if (code == 429) { Thread.sleep(1500); continue; }
                if (code != 200) throw new Exception("HTTP " + code + " for " + path);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                    char[] buf = new char[8192]; int n;
                    while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
                }
                return sb.toString();
            } catch (Exception e) {
                last = e;
                Thread.sleep(700);
            } finally {
                if (c != null) c.disconnect();
            }
        }
        throw last == null ? new Exception("failed " + path) : last;
    }

    public static ReplayEngine load(int sessionKey) throws Exception {
        String drivers = get("drivers?session_key=" + sessionKey);
        Thread.sleep(400);
        String rc = get("race_control?session_key=" + sessionKey);
        Thread.sleep(400);
        String pos = get("position?session_key=" + sessionKey);
        ReplayEngine e = build(drivers, rc, pos);
        // Race distance = winner's number_of_laps (covers shortened races such as Brazil 2024). If it cannot be read, stay unknown (0).
        try {
            Thread.sleep(400);
            addLapTiming(e, get("laps?session_key=" + sessionKey));
        } catch (Exception ignored) { } // sparse/missing: lap falls back to race-control lap_number
        try {
            Thread.sleep(400);
            e.setTotalLaps(totalFromResult(get("session_result?session_key=" + sessionKey + "&position=1")));
        } catch (Exception ignored) { }
        return e;
    }

    /** Feeds lap start times (date_start of every driver's laps; rows without date_start are skipped). Returns rows used. */
    public static int addLapTiming(ReplayEngine e, String lapsJson) {
        int n = 0;
        try {
            JSONArray a = new JSONArray(lapsJson);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (o.isNull("date_start") || o.isNull("lap_number")) continue;
                e.addLapStart(OffsetDateTime.parse(o.getString("date_start")).toInstant().toEpochMilli(), o.getInt("lap_number"));
                n++;
            }
        } catch (Exception ignored) { }
        return n;
    }

    /** Winner's number_of_laps from a session_result response, or 0 if absent/invalid. */
    public static int totalFromResult(String resultJson) {
        try {
            JSONArray a = new JSONArray(resultJson);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (o.optInt("position", 0) == 1 && !o.isNull("number_of_laps")) return Math.max(0, o.optInt("number_of_laps", 0));
            }
        } catch (Exception ignored) { }
        return 0;
    }

    public static ReplayEngine build(String driversJson, String rcJson, String posJson, String resultJson) throws Exception {
        ReplayEngine e = build(driversJson, rcJson, posJson);
        e.setTotalLaps(totalFromResult(resultJson));
        return e;
    }

    /** Separate from load() so it can be tested on the JVM with saved JSON. */
    public static ReplayEngine build(String driversJson, String rcJson, String posJson) throws Exception {
        Map<Integer, String> code = new HashMap<>();
        JSONArray d = new JSONArray(driversJson);
        for (int i = 0; i < d.length(); i++) {
            JSONObject o = d.getJSONObject(i);
            code.put(o.getInt("driver_number"), o.optString("name_acronym", "#" + o.getInt("driver_number")));
        }
        ReplayEngine e = new ReplayEngine();
        JSONArray p = new JSONArray(posJson);
        for (int i = 0; i < p.length(); i++) {
            JSONObject o = p.getJSONObject(i);
            int n = o.getInt("driver_number");
            String c = code.containsKey(n) ? code.get(n) : "#" + n;
            e.addPosition(OffsetDateTime.parse(o.getString("date")).toInstant().toEpochMilli(), c, o.getInt("position"));
        }
        JSONArray r = new JSONArray(rcJson);
        for (int i = 0; i < r.length(); i++) {
            JSONObject o = r.getJSONObject(i);
            e.addRaceControl(OffsetDateTime.parse(o.getString("date")).toInstant().toEpochMilli(),
                    o.isNull("lap_number") ? 0 : o.optInt("lap_number", 0),
                    o.isNull("category") ? "" : o.optString("category"),
                    o.isNull("flag") ? "" : o.optString("flag"),
                    o.isNull("scope") ? "" : o.optString("scope"),
                    o.isNull("message") ? "" : o.optString("message"));
        }
        return e;
    }
}

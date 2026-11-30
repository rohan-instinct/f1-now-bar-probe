package dev.instinct.f1nowbar.probe;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

public class ReplayService extends Service {
    public static final String ACTION_START = "start";
    public static final String ACTION_STOP = "stop";
    public static final String ACTION_FORCE = "force";            // manual flag test
    public static final String ACTION_CONFIG_CHANGED = "config_changed"; // ProbeConfig changed; re-post
    public static final String EXTRA_SOURCE = "source";  // "demo" or "race:<key>"
    public static final String EXTRA_SPEED = "speed";
    public static final String EXTRA_FLAG = "flag";
    public static final String CHANNEL = "f1_status";
    public static final int ID = 1;
    private static final int REQ_OPEN = 0;
    private static final int REQ_STOP = 1;

    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile ReplayEngine engine;
    private volatile int gen = 0;
    private double speed = 30;
    private long simStart, realStart;
    private Snapshot lastPosted;
    private Snapshot current;      // last snapshot accepted by post()/finishReplay (already forced-wrapped in a manual test; re-wrapping is idempotent)
    private boolean live;          // the posted notification is ongoing (false once the replay finished)
    private volatile boolean loading; // a replay is being fetched; do not stopSelf on a config-change ping
    private FlagState forced;
    private String status = "";
    private int ticks = 0;
    // Launcher-icon coalescing: the latest requested flag state wins; one apply per ICON_DELAY_MS window.
    // The runnable reads the latest request at run time, so a state can never be stranded.
    private static final long ICON_DELAY_MS = 2000;
    private FlagState iconRequested;
    private FlagState iconApplied;   // last state handed to IconSwitcher by this service instance
    private boolean iconScheduled;
    private final Runnable applyIcon = new Runnable() {
        @Override public void run() {
            iconScheduled = false;
            if (ProbeConfig.dynamicIcons(ReplayService.this)) {
                iconApplied = iconRequested;
                IconSwitcher.apply(ReplayService.this, iconRequested);
            }
        }
    };
    private void requestIcon(FlagState f) {
        if (!ProbeConfig.dynamicIcons(this)) return;
        if (f == iconApplied && !iconScheduled) return;   // already showing this state
        if (f == iconRequested && iconScheduled) return;
        iconRequested = f;
        if (!iconScheduled) {
            iconScheduled = true;
            main.postDelayed(applyIcon, ICON_DELAY_MS);
        }
    }
    /** Immediate, ignoring any coalescing: cancels a pending apply and restores the default launcher icon. */
    private void restoreIconNow() {
        main.removeCallbacks(applyIcon);
        iconScheduled = false;
        iconRequested = null;
        iconApplied = null;
        IconSwitcher.restoreDefault(this);
    }
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            ReplayEngine e = engine;
            if (e == null) return;
            long sim = simStart + (long) ((System.currentTimeMillis() - realStart) * speed);
            e.advanceTo(sim);
            if (++ticks % 3 == 0) e.clearPeak();
            if (sim < e.endTime() + 5000) {
                post(e.snapshot());
                main.postDelayed(this, 1000);
            } else {
                finishReplay(e);
            }
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        createChannel();
    }

    @Override public void onDestroy() {
        main.removeCallbacks(tick);
        main.removeCallbacks(applyIcon);
        iconScheduled = false;
        // A finished replay leaves its CHEQUERED icon on purpose (live == false); any other teardown
        // restores the default launcher icon immediately.
        if (live) IconSwitcher.restoreDefault(this);
        super.onDestroy();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? ACTION_STOP : intent.getAction();
        if (ACTION_STOP.equals(a)) {
            gen++; main.removeCallbacks(tick); engine = null;
            forced = null; status = "";
            current = null; live = false; loading = false;
            restoreIconNow();
            stopForeground(STOP_FOREGROUND_REMOVE); stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_CONFIG_CHANGED.equals(a)) {
            // A ProbeConfig value changed (chip mode or Samsung extras toggle): the notifier reads
            // both fresh on every build, so just re-post what is on screen. No restart of the replay,
            // no reload of race data.
            if (!ProbeConfig.dynamicIcons(this)) {
                restoreIconNow();           // toggle switched OFF: back to the static icon at once
            } else if (current != null) {
                iconRequested = null; iconApplied = null;   // toggle ON: re-evaluate the current state
                requestIcon(current.flag);
            }
            if (current != null) {
                lastPosted = null; // force a post even though the snapshot itself is unchanged
                if (live) {
                    post(current);
                } else {
                    getSystemService(NotificationManager.class).notify(ID, build(current, status, false));
                }
            }
            // If we were started only to deliver this ping (nothing playing, nothing loading), go away.
            if (current == null && engine == null && !loading) stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_FORCE.equals(a)) {
            String f = intent.getStringExtra(EXTRA_FLAG);
            forced = f == null || f.isEmpty() ? null : FlagState.valueOf(f);
            if (engine == null) {
                if (forced == null) {
                    restoreIconNow();
                    stopForeground(STOP_FOREGROUND_REMOVE); stopSelf();
                    return START_NOT_STICKY;
                }
                status = "Manual flag test";
                lastPosted = null;
                // demo=true: this placeholder is synthetic, never a recorded race fact
                startForeground(ID, build(new Snapshot(new String[]{"VER", "NOR", "LEC"}, FlagState.GREEN, "", 0, true), status, true));
                post(new Snapshot(new String[]{"VER", "NOR", "LEC"}, FlagState.GREEN, "", 0, true));
            } else {
                post(engine.snapshot());
            }
            return START_NOT_STICKY;
        }
        // start
        createChannel();
        startForeground(ID, build(new Snapshot(new String[]{"---", "---", "---"}, FlagState.GREEN, "", 0), "Loading...", true));
        final String src = intent.getStringExtra(EXTRA_SOURCE);
        speed = intent.getDoubleExtra(EXTRA_SPEED, 30);
        final int myGen = ++gen;
        main.removeCallbacks(tick);
        engine = null; lastPosted = null;
        forced = null;              // a fresh replay must not inherit a manual test flag
        status = "";
        current = null; live = true; loading = true;
        ticks = 0;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final ReplayEngine e = "demo".equals(src) ? Demo.build()
                            : OpenF1.load(Integer.parseInt(src.substring(5)));
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (myGen != gen) return;
                            loading = false;
                            simStart = e.startTime();
                            realStart = System.currentTimeMillis();
                            e.reset();
                            engine = e;
                            main.post(tick);
                        }
                    });
                } catch (final Exception ex) {
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (myGen != gen) return;
                            loading = false;
                            status = "Load failed: " + ex.getMessage();
                            post(new Snapshot(new String[]{"---", "---", "---"}, FlagState.RED, "", 0));
                        }
                    });
                }
            }
        }).start();
        return START_NOT_STICKY;
    }

    /** End of replay: leave the result on screen but dismissible, and let the service stop. */
    private void finishReplay(ReplayEngine e) {
        status = "Replay finished";
        forced = null;
        lastPosted = null; // force the final post even if the snapshot is unchanged
        Snapshot snap = e.snapshot();
        Notification n = build(snap, status, false);
        current = snap;
        live = false;
        getSystemService(NotificationManager.class).notify(ID, n);
        // Finished replay: show CHEQUERED on the launcher icon right away (no coalescing delay), and it
        // stays until the next start or Stop. live == false keeps onDestroy from undoing it.
        if (ProbeConfig.dynamicIcons(this)) {
            main.removeCallbacks(applyIcon);
            iconScheduled = false;
            iconApplied = FlagState.CHEQUERED;
            IconSwitcher.apply(this, FlagState.CHEQUERED);
        }
        stopForeground(STOP_FOREGROUND_DETACH);
        stopSelf();
    }

    private void createChannel() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel c = new NotificationChannel(CHANNEL, "F1 status", NotificationManager.IMPORTANCE_LOW);
            c.setShowBadge(false);
            nm.createNotificationChannel(c);
        }
    }

    private void post(Snapshot s) {
        if (forced != null) s = new Snapshot(s.top3, forced, "manual test", s.lap, s.demo, s.totalLaps, s.markers);
        current = s;
        live = true;
        if (s.equals(lastPosted) && status.isEmpty()) return;
        lastPosted = s;
        getSystemService(NotificationManager.class).notify(ID, build(s, status, true));
        requestIcon(s.flag);
    }

    private Notification build(Snapshot s, String note, boolean ongoing) {
        createChannel();
        Intent open = new Intent(this, MainScreen.class);
        PendingIntent pi = PendingIntent.getActivity(this, REQ_OPEN, open, PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, ReplayService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, REQ_STOP, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        // Mode is read from ProbeConfig on every build, so a change applies to the next post without a
        // restart; ACTION_CONFIG_CHANGED forces an immediate re-post when a toggle flips mid-replay.
        // The Samsung extras toggle is read inside LiveUpdateNotifier.build the same way.
        NowBarMode mode = ProbeConfig.mode(this);
        return LiveUpdateNotifier.build(this, CHANNEL, s, note, ongoing, pi, stopPi, mode);
    }
}

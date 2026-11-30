package dev.instinct.f1nowbar.probe;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

public class MainScreen extends Activity {
    private static final String[] RACE_NAMES = {
            "Offline demo (about 2.5 min at 1x, no internet)",
            "Brazil 2024 (VSC, safety car, red flag)",
            "Australia 2024 (yellows, VSC, safety car)",
            "Monaco 2024 (red flag, yellows)",
            "USA 2024 (yellows, safety car)"};
    private static final String[] RACE_SRC = {"demo", "race:9636", "race:9488", "race:9523", "race:9617"};
    private static final String[] SPEED_NAMES = {"1x", "10x", "30x", "60x", "120x"};
    private static final double[] SPEEDS = {1, 10, 30, 60, 120};
    private static final int REQ_NOTIFICATIONS = 1;

    private Spinner race, speed;
    private TextView permHint, liveHint, diagView;

    private void refreshLiveHint() {
        if (Build.VERSION.SDK_INT < 36) {
            liveHint.setText("This Android version is below 16: Live Updates are not available, so the probe can only post an ordinary ongoing notification (with a progress bar in bar mode). The direct Now Bar test needs Android 16 or newer.");
        } else if (getSystemService(NotificationManager.class).canPostPromotedNotifications()) {
            liveHint.setText("Live Updates are allowed for this app. Tap to review the setting.");
        } else {
            liveHint.setText("The system reports Live Updates as not allowed for this app, so the notification stays an ordinary one. Tap to open this app's notification settings. Some Samsung builds have no Live updates switch there; a Samsung developer option called Live notifications for all apps is reported by other app developers to be needed, which is unverified and optional.");
        }
    }

    private void refreshDiagnostics() {
        String body;
        try {
            body = ProbeDiagnostics.describe(this);
        } catch (Exception e) {
            body = "Diagnostics unavailable: " + e.getMessage();
        }
        diagView.setText(body);
    }

    private boolean notificationsGranted() {
        return Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    /** Tell the service a ProbeConfig value changed so it re-posts the current notification in place. */
    private void configChanged() {
        startService(new Intent(this, ReplayService.class).setAction(ReplayService.ACTION_CONFIG_CHANGED));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);

        add(root, text("F1 Now Bar direct probe (experimental)", 22));
        add(root, text("Diagnostic build, separate from the F1 Now Bar app. It replays a finished race from OpenF1's free historical data and posts it as a native Android Live Update under this app's own identity: no LiveBridge, no notification listener, no other app's data. It exists to answer one question: can a third-party app reach the Now Bar directly on this phone. That is unverified until the test below runs on a real device; nothing here is a promise of Now Bar support.", 14));

        liveHint = text("", 14);
        liveHint.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { SettingsLink.open(MainScreen.this); }
        });
        add(root, liveHint);

        add(root, text("How to run the test (about 10 minutes): 1) Allow notifications and Live updates for this app when asked. 2) On Samsung, check Settings > Lock screen and AOD > Now bar > Live notifications includes this app (no direct link exists; open it by hand). 3) Start any replay below. 4) Watch the lock screen / Always-On Display: does a Now Bar chip appear? 5) Repeat with the Samsung extras toggle below on, then again with LiveBridge disabled for this app (or entirely) to prove no bridge is involved. 6) Copy the diagnostics at the bottom after each run and save them.", 13));

        permHint = text("Notifications are off, so the status card cannot appear. Tap here to allow them.", 14);
        permHint.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (Build.VERSION.SDK_INT >= 33 && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
                } else {
                    Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                    startActivity(i);
                }
            }
        });
        add(root, permHint);

        add(root, text("Race", 16));
        race = new Spinner(this);
        race.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, RACE_NAMES));
        add(root, race);
        add(root, text("Replay speed", 16));
        speed = new Spinner(this);
        speed.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, SPEED_NAMES));
        speed.setSelection(2);
        add(root, speed);

        // Chip mode: BAR (default) keeps native progress plus a short text chip; TEXT drops all progress
        // so only the text chip remains. Changing either toggle re-posts a running replay in place.
        add(root, text("Now Bar chip mode", 16));
        final RadioGroup modeGroup = new RadioGroup(this);
        modeGroup.setOrientation(RadioGroup.VERTICAL);
        final RadioButton rbBar = new RadioButton(this);
        rbBar.setId(View.generateViewId());
        rbBar.setText("Bar + text chip (default): progress bar, chip carries 9/69, SC, VSC text");
        final RadioButton rbText = new RadioButton(this);
        rbText.setId(View.generateViewId());
        rbText.setText("Text chip only: same chip text carried, no progress bar anywhere");
        modeGroup.addView(rbBar);
        modeGroup.addView(rbText);
        (ProbeConfig.mode(this) == NowBarMode.TEXT ? rbText : rbBar).setChecked(true);
        modeGroup.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(RadioGroup group, int checkedId) {
                ProbeConfig.setMode(MainScreen.this,
                        checkedId == rbText.getId() ? NowBarMode.TEXT : NowBarMode.BAR);
                configChanged();
            }
        });
        add(root, modeGroup);

        final CheckBox extras = new CheckBox(this);
        extras.setText("Samsung extras (experimental, default off): adds android.ongoingActivityNoti.* extras under this app's own identity, the same extra keys bridge apps use. Samsung may ignore them from a non-allowlisted app; that is exactly what this probe is testing. Never spoofed package names here.");
        extras.setChecked(ProbeConfig.samsungExtras(this));
        extras.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ProbeConfig.setSamsungExtras(MainScreen.this, extras.isChecked());
                configChanged();
            }
        });
        add(root, extras);

        final CheckBox dyn = new CheckBox(this);
        dyn.setText("Home-screen icon colour (experimental, default off): the launcher icon changes colour with the race state (green, yellow, VSC, safety car, red, finished). The Now Bar left badge did not change in testing, and no supported way to change it was found. The launcher may refresh late, flicker, or move or drop this app's home-screen shortcut when it switches. Turn this off to restore the normal icon; the launcher may take a moment to show it.");
        dyn.setChecked(ProbeConfig.dynamicIcons(this));
        dyn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ProbeConfig.setDynamicIcons(MainScreen.this, dyn.isChecked());
                if (!dyn.isChecked()) IconSwitcher.restoreDefault(MainScreen.this);   // immediate, no service needed
                configChanged();
                refreshDiagnostics();
            }
        });
        add(root, dyn);

        Button start = button("Start replay");
        start.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!notificationsGranted() && Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
                    return;
                }
                Intent i = new Intent(MainScreen.this, ReplayService.class).setAction(ReplayService.ACTION_START)
                        .putExtra(ReplayService.EXTRA_SOURCE, RACE_SRC[race.getSelectedItemPosition()])
                        .putExtra(ReplayService.EXTRA_SPEED, SPEEDS[speed.getSelectedItemPosition()]);
                startForegroundService(i);
            }
        });
        add(root, start);
        Button stop = button("Stop and remove notification");
        stop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startService(new Intent(MainScreen.this, ReplayService.class).setAction(ReplayService.ACTION_STOP));
            }
        });
        add(root, stop);

        add(root, text("Manual colour test (works without internet)", 16));
        for (final FlagState f : FlagState.values()) {
            Button fb = button(f.label);
            fb.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { force(f.name()); }
            });
            add(root, fb);
        }
        Button clear = button("Back to replay / clear manual flag");
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { force(""); }
        });
        add(root, clear);

        add(root, text("Diagnostics (this app's own notification state only)", 16));
        add(root, text("Read back from this app's own posted notification and system settings. No other app's notifications are read; nothing is sent anywhere automatically.", 13));
        diagView = text("", 13);
        add(root, diagView);
        Button refresh = button("Refresh diagnostics");
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { refreshDiagnostics(); }
        });
        add(root, refresh);
        Button copy = button("Copy diagnostics");
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ClipboardManager cm = getSystemService(ClipboardManager.class);
                cm.setPrimaryClip(ClipData.newPlainText("F1 probe diagnostics", diagView.getText()));
                Toast.makeText(MainScreen.this, "Diagnostics copied", Toast.LENGTH_SHORT).show();
            }
        });
        add(root, copy);

        add(root, text("Data: OpenF1 (unofficial, free historical tier). Not affiliated with Formula 1.", 12));

        if (!notificationsGranted() && Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        permHint.setVisibility(notificationsGranted() ? View.GONE : View.VISIBLE);
        refreshLiveHint();
        refreshDiagnostics();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        permHint.setVisibility(notificationsGranted() ? View.GONE : View.VISIBLE);
    }

    private void force(String flag) {
        startForegroundService(new Intent(this, ReplayService.class).setAction(ReplayService.ACTION_FORCE)
                .putExtra(ReplayService.EXTRA_FLAG, flag));
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setPadding(0, sp > 15 ? 24 : 8, 0, 8);
        return t;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        return b;
    }

    private void add(LinearLayout l, View v) { l.addView(v); }
}

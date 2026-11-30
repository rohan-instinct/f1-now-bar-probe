# F1 Now Bar Probe (experimental)

Diagnostic prototype: can this app put its own Live Update into Samsung's Now Bar **directly**,
with no bridge app and no notification-listener permission?

This is a SEPARATE app from `f1-now-bar` (different package id `dev.instinct.f1nowbar.probe`,
its own signing key). It does not replace or update the main app, and the main app's
LiveBridge route keeps working independently.

Status: EXPERIMENTAL. Every claim below is unverified until tested on a real device.
Source is pinned from `rohan-instinct/f1-now-bar` tag v0.2.1 (commit 8fef059) plus a
diagnostic layer; replay logic, chip text and modes are byte-identical apart from the
package rename (JVM tests pass).

## What the probe does

- Posts the same F1 replay Live Update as the main app: API 36+ promotion request
  (`android.requestPromotedOngoing`), `setShortCriticalText` chip ("9/69", YEL/VSC/SC/RED/FIN),
  `ProgressStyle` lap bar when the race total is known. That native BAR + custom-chip
  behaviour is the DEFAULT here.
- Toggle "Samsung Now Bar extras": additionally writes `android.ongoingActivityNoti.*`
  extras (chipExpandedText, primaryInfo, progress) from the app's OWN package identity.
  Whether One UI honours these from a non-allowlisted app is exactly what the probe tests.
- "Diagnostics" button: reports SDK level, notification + Live Updates permission state
  (`canPostPromotedNotifications`), whether the app's own active notification actually got
  promoted (`FLAG_PROMOTED_ONGOING`), and the extras present. Reads only this app's own
  notifications; no notification-listener permission anywhere.
- "Open Live Updates settings" deep link (`Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS`).

## Test plan (run on the target phone)

1. Install, grant notifications, start the offline demo replay.
2. Samsung settings: Settings > Lock screen and AOD > Now bar > Live notifications > enable this app.
3. Native baseline (extras OFF, BAR mode): does the status-bar chip show the lap text?
   Does the Now Bar show the replay on the lock screen / AOD? Note Diagnostics output.
4. Repeat with LiveBridge fully disabled to prove no bridge involvement.
5. Extras ON: any change in Now Bar content or chip?
6. TEXT mode: chip text without a progress bar.

Result is only "works" if promotion is observed AND the Now Bar shows the probe with no
bridge app installed/enabled and no system modifications.

## Platform notes (as of Nov 2026, with sources)

- Android 16: standard Live Updates (promoted ongoing notifications) are a public API.
  Checked against the SDK jars: `canPostPromotedNotifications()`, `hasPromotableCharacteristics()`,
  `FLAG_PROMOTED_ONGOING`, `setShortCriticalText` and `Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS`
  exist in both the API 36 and 36.1 jars; only the `POST_PROMOTED_NOTIFICATIONS` constant is 36.1-only.
  Docs: https://developer.android.com/develop/ui/views/notifications/live-update
- Observed on one device (Galaxy S22, One UI 8, this probe, no bridge app active):
  `canPostPromotedNotifications()` returned false, and the app's notification page had no Live updates
  toggle. After the user turned on the Samsung developer option "Live notifications for all apps",
  the probe's notification showed as a status-bar chip and in the Now Bar. The compact Now Bar card
  truncated the title after the second driver. This is one device; it does not show behaviour on other
  Samsung phones or One UI versions, and the cause of the `false` value is not established.
  Community source for the option (not Samsung documentation): https://github.com/nsh07/Tomato/issues/77
- Samsung One UI 8: Samsung apps get Now Bar support by default; third-party behaviour may depend on
  that developer option. https://www.androidauthority.com/one-ui-8-live-updates-support-3573794/
- Samsung One UI 7 (Android 15): third-party Now Bar requires Samsung's allowlist; there is
  no legitimate public path, and this probe does not attempt one.
- Other OEMs (Xiaomi, vivo, HONOR): island surfaces are approval/push-channel programs, out
  of scope for this probe.

Data: OpenF1 free historical API (unofficial, not affiliated with Formula 1). No live data.

## Dynamic launcher icon (v0.1.2, experimental, default OFF)

An in-app toggle (default OFF) switches the launcher icon with the race flag state, by enabling one of 7
activity-aliases (`.MainActivity` is the default and fallback). Some launchers may move or drop the
home-screen shortcut when the alias changes; Stop and toggle OFF restore the default icon. This is not the
same mechanism as any other app's icon change.

What was observed (one Galaxy S22, One UI 8, v0.1.1): the home-screen icon colour changed with the state.
The Now Bar's left badge stayed the static red app icon. v0.1.1 also posted a state-coloured large icon,
which Samsung drew as a separate image on the right of the card; v0.1.2 removes it. The left badge is most
likely the fixed application icon, but that is an inference from one screenshot, not confirmed, and no
Samsung source was found. No supported way was found to change it at runtime. Known limit: if the process
is killed, the last colour can stay until the next start or toggle OFF; a finished race keeps the
chequered icon on purpose until Stop.

## Build

`build.sh` with the Android SDK command line tools (aapt2, javac 17, d8, apksigner),
platform `android-36.1`. Generates a local `probe.keystore` (not committed) and signs
`out/f1-now-bar-probe-test.apk`.

## Tests

The JVM tests need `org.json:json:20240303` (not vendored here). Fetch it and check the hash:

```
mkdir -p test && curl -L -o test/json.jar https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar
sha256sum test/json.jar   # 3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed
```

```
javac -cp test/json.jar -d out/jv src/dev/instinct/f1nowbar/probe/{ReplayEngine,OpenF1,Snapshot,FlagState,Demo,ChipText,NowBarMode}.java test/ReplayTest.java test/ChipTextTest.java
java -cp test/json.jar:out/jv ReplayTest test/data 5
java -cp out/jv ChipTextTest
```

`test/ProbeExtrasTest.java` and the icon alias mapping check also compile against the Android SDK jar
(android-36.1) and the generated `R.java` from `build.sh` (`out/gen`). The alias mapping test is
not in the repo; it only asserts that `IconSwitcher.aliasFor` returns six distinct state aliases and
`.MainActivity` for null.

Reproducibility: the source in this repo and in the release source archive was built and tested by the
author only. A rebuild with another key gives a different signature. The release APK's cert is
fdc743ab42e11565d74b31c91ae04ae77291daea001ee3ed3b9bec70bb98ed4b.

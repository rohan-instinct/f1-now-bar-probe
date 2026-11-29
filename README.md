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

- Android 16 QPR1 (API 36.1): standard Live Updates (promoted ongoing notifications) are a
  public API. Verified constants in the API 36.1 android.jar: `POST_PROMOTED_NOTIFICATIONS`,
  `EXTRA_REQUEST_PROMOTED_ONGOING`, `FLAG_PROMOTED_ONGOING`, `hasPromotableCharacteristics()`,
  `canPostPromotedNotifications()`, `Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS`.
  Docs: https://developer.android.com/develop/ui/views/notifications/live-update
- Samsung One UI 8: routes promoted Live Updates into the Now Bar. Some builds reportedly
  gate third-party Live Updates behind a developer option.
  https://www.androidauthority.com/one-ui-8-live-updates-support-3573794/
- Samsung One UI 7 (Android 15): third-party Now Bar requires Samsung's allowlist; there is
  no legitimate public path, and this probe does not attempt one.
- Other OEMs (Xiaomi, vivo, HONOR): island surfaces are approval/push-channel programs, out
  of scope for this probe.

Data: OpenF1 free historical API (unofficial, not affiliated with Formula 1). No live data.

## Build

`build.sh` with the Android SDK command line tools (aapt2, javac 17, d8, apksigner),
platform `android-36.1`. Generates a local `probe.keystore` (not committed) and signs
`out/f1-now-bar-probe-test.apk`.

## Tests

```
javac -cp test/json.jar -d out/jv src/dev/instinct/f1nowbar/probe/{ReplayEngine,OpenF1,Snapshot,FlagState,Demo,ChipText,NowBarMode}.java test/ReplayTest.java test/ChipTextTest.java
java -cp test/json.jar:out/jv ReplayTest test/data 5
java -cp out/jv ChipTextTest
```
(json.jar: org.json:json:20240303)

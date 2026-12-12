# Shabbat Silent

An Android app that turns on a "Shabbat" Do Not Disturb mode from candle lighting
to havdalah, calculated for the device's location. Yom Tov included.

## Modules

- `engine/`: pure Kotlin. Works out the next quiet window from a place, settings and
  the current time. No Android dependencies; fully unit tested.
- `app/`: the Android app (`app.shabbatsilent`, Android 12+). Creates its own system
  "Shabbat" mode (`AutomaticZenRule`) with a candle icon shown in the status bar and
  Quick Settings while it's on. Switches automatically at candle lighting and havdalah
  (exact alarms, re-planned after reboots and time changes, plus a daily self-check).
  Times are for the user's approximate location (checked when the app is opened, no
  background location) or a city chosen from a built-in list. Minhag settings (candle
  lighting minutes, havdalah opinion, early Shabbat, Yom Tov days, spelling) are in
  `docs/minhag-settings.md`.
- Reliability: the app notices missed or late alarms, a stalled daily check, battery
  restrictions and a deleted mode, and says so on screen and by notification.

## How scheduling works

The app never tracks where it is in the week. Every wake-up (alarm, reboot, time or time
zone change, app update, daily check, app opened) asks `SchedulePlanner` what should be
true right now and when to wake next, then makes it so. A missed or duplicate wake-up
corrects itself at the next one. The app only sends the system a state change when its
plan changes, so it never overrides someone who switched the mode by hand.

## Location

- **No background location.** The app looks up a coarse location only while it's open,
  and saves it. Android's own location service is used, not Google Play services.
- **Travel:** when the phone's time zone changes and no longer matches the saved place,
  the app posts a "Have you travelled?" notification. Opening the app updates the location.
  Travel within one time zone isn't detected, but there the difference is minutes.
- **Built-in city list** (about 165 cities with Jewish communities), searchable offline,
  for anyone who prefers not to share location.
- **Israel or diaspora** is decided from the coordinates, using a rough outline of Israel.
- **Shabbat is locked once it starts:** if the place changes during Shabbat, the window
  that already started keeps its havdalah time; the new place applies from the next one.

## Engine behaviour

- **Start:** candle lighting, 18 minutes before sea-level sunset (40 in Jerusalem),
  configurable. Rounded down to the minute.
- **End:** havdalah at tzeit 8.5 degrees by default, or 42 / 50 / 72 minutes after
  sunset. Rounded up to the minute.
- Consecutive Shabbat and Yom Tov days merge into one window (for example three-day Yom Tov).
- Israel keeps one day of Yom Tov, the diaspora two.
- In high-latitude summers (roughly above 58°N in June) the sun never gets 8.5 degrees
  below the horizon. Havdalah then falls back to 72 minutes after sunset, and the window
  is flagged (`havdalahFallback`) so the app can tell the user.
- Where there is no sunset at all (polar night), the engine reports `Unavailable`
  instead of guessing.

Zmanim are calculated with [KosherJava Zmanim](https://github.com/KosherJava/zmanim)
(LGPL 2.1), used unmodified as a library.

## Building

Needs JDK 17+ and the Android SDK (platform 37.1). With `ANDROID_HOME` set, or
`sdk.dir` in `local.properties`:

```
./gradlew :engine:test          # engine unit tests
./gradlew :app:assembleDebug    # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug     # install on a connected phone
```

## Screenshots without a phone

`app/src/test/.../ScreenshotTest.kt` renders the screens with Robolectric and Roborazzi:
`./gradlew :app:testDebugUnitTest -Droborazzi.test.record=true`, then look in
`app/build/screenshots/`.

## Releasing

- Release builds are signed with the upload key from `keystore.properties` (gitignored),
  or from the `SS_UPLOAD_*` environment variables. Without either, they're unsigned.
- `./gradlew :app:bundleRelease` builds the `.aab` for the Play Store.
- Store listing text, graphics and Play Console answers: `docs/play-store/`.
- Privacy policy: `docs/privacy.md`.

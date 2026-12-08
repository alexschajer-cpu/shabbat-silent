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
  Location and settings are still to come; times are for London until then.

## How scheduling works

The app never tracks where it is in the week. Every wake-up (alarm, reboot, time or time
zone change, app update, daily check, app opened) asks `SchedulePlanner` what should be
true right now and when to wake next, then makes it so. A missed or duplicate wake-up
corrects itself at the next one. The app only sends the system a state change when its
plan changes, so it never overrides someone who switched the mode by hand.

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

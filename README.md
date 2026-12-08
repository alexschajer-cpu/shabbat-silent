# Shabbat Silent

An Android app that turns on a "Shabbat" Do Not Disturb mode from candle lighting
to havdalah, calculated for the device's location. Yom Tov included.

## Modules

- `engine/`: pure Kotlin. Works out the next quiet window from a place, settings and
  the current time. No Android dependencies; fully unit tested.
- `app/` (to come): the Android app. Creates its own system mode (`AutomaticZenRule`),
  schedules exact alarms, handles location and settings.

## Engine behaviour

- **Start:** candle lighting, 18 minutes before sea-level sunset (40 in Jerusalem),
  configurable. Rounded down to the minute.
- **End:** havdalah at tzeit 8.5 degrees by default, or 42 / 50 / 72 minutes after
  sunset. Rounded up to the minute.
- Consecutive Shabbat and Yom Tov days merge into one window (for example three-day Yom Tov).
- Israel keeps one day of Yom Tov, the diaspora two.
- Where times can't be calculated (polar night, or summers where the sun never gets
  8.5 degrees below the horizon), the engine reports `Unavailable` with a reason
  instead of guessing.

Zmanim are calculated with [KosherJava Zmanim](https://github.com/KosherJava/zmanim)
(LGPL 2.1), used unmodified as a library.

## Running the tests

```
gradle :engine:test
```

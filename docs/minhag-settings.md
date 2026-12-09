# Minhag settings: spec

Status: agreed, not yet built. Planned after the first real Shabbat test (11–12 Dec 2026),
before the Play Store release.

## Principles

- **Never end Shabbat early.** From candle lighting to havdalah, a change (settings,
  location, time zone) can only make the quiet window longer; anything shorter applies from
  the next window. Time added before candle lighting by early Shabbat isn't protected: the
  user can cancel it by switching early Shabbat off (below).
- **Show the rule behind the times**, e.g. "18 min before sunset · ends at 8.5°", so users
  can check against their community's published times.
- **The app doesn't decide halacha.** Defaults are the common ones; wording points users to
  their community's times.
- Times are rounded the safe way: start down to the minute, end up to the minute.

## 1. Candle lighting (start of the quiet window)

- **Automatic** (default): 18 minutes before sunset; 40 within 20 km of Jerusalem.
- **Fixed:** 15, 18, 20, 22, 24, 30, 40 minutes, or a custom number.

## 2. End of Shabbat (end of the quiet window)

- **By degrees:** 8.5° (default), 7.08° (three small stars), 16.1° (Rabbeinu Tam by degrees).
- **Fixed minutes after sunset:** 42, 50, 60, 72 (Rabbeinu Tam), or a custom number.
- Where the chosen opinion never happens (high-latitude summers), fall back to 72 minutes
  after sunset and tell the user (existing behaviour).

## 3. Safety margin

- "Keep quiet for extra minutes after Shabbat ends": 0 (default), 5, 10, 15, or custom.
- Added after the end time from section 2.

## 4. Early Shabbat

- **Setting:** "Early Shabbat", off by default. When on, the user picks a time of day:
  19:00, 19:15, 19:30, 20:00, or custom.
- **Rule:** the window starts at the *earlier* of candle lighting and the early time.
  The end is unchanged.
- **Stays on until switched off.** No dates or seasons: in winter candle lighting is before
  the early time, so the setting has no effect; it takes effect by itself when candle
  lighting moves later than the early time, and stops in autumn.
- **Friday only.** Applies only when the window starts on a Friday evening and that Saturday
  is not Yom Tov. Windows that start with Yom Tov (including Yom Tov on Shabbat, and
  Shavuot) start at candle lighting. A separate "also on Yom Tov (not Shavuot)" option may
  come later.
- **Local time:** the early time is wall-clock time in the time zone of the place the times
  are calculated for.
- **No plag hamincha check.** The app doesn't block or warn about early times before plag
  (decided: silencing the phone early is not a halachic act).
- **Switching it off on a Friday:**
  - Before candle lighting: the quiet window goes back to starting at candle lighting, so
    the phone is no longer silenced until then (the user's own choice wins over the
    window lock).
  - After candle lighting: no change; the window runs until havdalah.
- **Display:** status card "Silent from Fri 19:00 (early Shabbat)", with candle lighting
  shown underneath; Modes line "Fri 19:00 – Sat 22:15".
- **No "skip this week".** To skip a week, switch it off and on again.

## 5. Yom Tov

- **Silence on Yom Tov:** on (default) / off.
- **Days of Yom Tov:** Automatic (from location: one in Israel, two elsewhere) /
  Always one / Always two. "Always two" is for visitors to Israel; "Always one" for
  Israelis abroad.

## 6. Names

- **Spelling:** Modern (Shabbat Mikeitz, Sukkot) / Ashkenazi (Shabbos Mikeitz, Succos).
  Parsha spellings to follow common UK usage ("Mikeitz").
- **Special Shabbat tags:** "(Chanukah)", Shekalim, Zachor, Parah, Hachodesh, Hagadol,
  Shuva, Shira, Chazon, Nachamu. On by default.

## Not in the first version

- Community presets (one-tap bundles of the settings above).
- Hebrew names and a Hebrew interface.
- Per-community time tables.

## Tests to write (engine)

- Early time later than candle lighting: no effect (winter).
- Early time earlier than candle lighting: start moves, end unchanged.
- Friday followed by Yom Tov on Saturday: no early start.
- Yom Tov starting on a Friday evening (e.g. Shavuot): no early start.
- Switching early Shabbat off between the early time and candle lighting ends the quiet
  window; after candle lighting it doesn't.
- Lock rule: other settings changed during a window never shorten it.
- Each havdalah option, the safety margin, and the fallback flag.
- Days of Yom Tov override versus location.

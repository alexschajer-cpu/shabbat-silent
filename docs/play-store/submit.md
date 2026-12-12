# Submitting Shabbat Silent 1.0.0 to Google Play

Work through these in order. Answers to every form are in `console.md`; the listing text
and graphics are in `listing.md` and this folder.

## 1. Developer account (once)

1. Go to play.google.com/console and sign up.
2. Choose **Personal** or **Organisation**:
   - Personal: $25, identity check (a few days). New personal accounts must run a closed
     test (12 testers, 14 days) before production.
   - Organisation (Jigsaw Global): needs a D-U-N-S number; no closed-test requirement.
3. Verify your identity and phone number when asked. Contact email: alex@jigsawglobal.tech.

## 2. Create the app

All apps > Create app:
- App name: **Shabbat Silent**
- Default language: English (United Kingdom)
- App or game: **App**. Free or paid: **Free**.
- Accept the declarations.

## 3. Set up your app (Dashboard checklist)

Fill each item from `console.md`:
- Privacy policy: https://github.com/alexschajer-cpu/shabbat-silent/blob/main/docs/privacy.md
- App access: all functionality available without special access
- Ads: no ads
- Content rating: questionnaire, category "All other app types", all No
- Target audience: 18 and over
- News app: no
- Data safety: **No** data collected or shared
- Government apps / financial features / health: no
- App category: Lifestyle; contact email alex@jigsawglobal.tech

## 4. Store listing

Grow users > Store presence > Main store listing:
- Short and full description: copy from `listing.md`
- App icon: `icon-512.png`
- Feature graphic: `feature-graphic.png`
- Phone screenshots (2 to 8, take them on your phone):
  1. Main screen before Shabbat (hero card with the week's name and times)
  2. Main screen during Shabbat or a test ("Shabbat mode is on")
  3. Times and customs
  4. Quick Settings or Settings > Modes showing Shabbat mode
  5. Dark mode main screen

## 5. Release

Personal account: Test and release > Testing > **Closed testing** > Create track.
Organisation account: Test and release > **Production**.

1. Create new release. Accept **Play App Signing** (Google holds the signing key).
2. Upload `shabbat-silent-1.0.0-release.aab`.
3. Release name: 1.0.0. Release notes:
   > First release. Silences your phone from candle lighting to havdalah, every week.
4. Countries: all, or start with the UK, Israel and the US.
5. Closed testing only: add testers (an email list or a Google Group), save, then copy the
   opt-in link and send it to them.
6. Review release > Start rollout.

## 6. After you submit

- Google reviews new apps in a few days, sometimes longer.
- Closed test: keep 12+ testers opted in for 14 days in a row, then Dashboard > Apply for
  production and answer the questions about the test.
- Check that the upload certificate under Setup > App signing has SHA-256
  `41:A9:C2:4F:FD:34:03:B8:2B:76:F9:F5:9E:52:F1:8B:41:DF:3C:30:C2:1E:D8:3F:04:C6:6D:F5:F3:BF:E2:34`.

## Later updates

Every upload needs a higher `versionCode` in `app/build.gradle.kts`. Build with
`./gradlew :app:bundleRelease`, with `upload-key.jks` and `keystore.properties` in the
project root.

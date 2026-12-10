# Play Console: answers to fill in

Everything Google asks under **Policy and programs > App content** and **Store settings**,
with the answer for Shabbat Silent and why. Checked against the app as of 0.7.x.

## Privacy policy

URL: https://github.com/alexschajer-cpu/shabbat-silent/blob/main/docs/privacy.md
(Live once `docs/privacy.md` is merged into `main`. If the repository is ever made
private, this link breaks: move the policy somewhere public first.)

## App access

"All functionality is available without special access." No login.

## Ads

"No, my app does not contain ads."

## Content rating (IARC questionnaire)

- Category: **All other app types** (not a game).
- Every question about violence, sexuality, language, controlled substances, gambling: **No**.
- User interaction / sharing content / sharing location with other users: **No**.
  (The app reads location, but never shares it with anyone.)
- Digital purchases: **No**.
- Expected result: rated for everyone (PEGI 3 / ESRB Everyone).

## Target audience and content

- Target age groups: **18 and over**. (Choosing under-13 groups brings in the Families
  policy, with extra requirements, for no benefit.)
- Appeals to children: **No**.

## News app

No.

## Data safety

Google's definition: data is "collected" only if it's transmitted off the device. Shabbat
Silent has no INTERNET permission, so nothing is transmitted.

- Does your app collect or share any of the required user data types? **No.**
- (Because the answer is No, the remaining data-type questions are skipped.)
- Is all of the user data collected by your app encrypted in transit? Not applicable.
- Do you provide a way for users to request that their data is deleted? Not applicable;
  uninstalling or clearing storage removes everything.

The store page will then say "No data collected" and "No data shared with third parties".

## Government apps, financial features, health apps

No / none / not a health app.

## Permissions Google may ask about

| Permission | Declaration needed? |
|---|---|
| `SCHEDULE_EXACT_ALARM` | No. It's granted by the user. (Only `USE_EXACT_ALARM`, which the app doesn't use, needs a declaration.) |
| `ACCESS_NOTIFICATION_POLICY` | No. |
| `ACCESS_COARSE_LOCATION` | No. Foreground only; no background location. |
| `RECEIVE_BOOT_COMPLETED`, `POST_NOTIFICATIONS`, `WAKE_LOCK`, `ACCESS_NETWORK_STATE` | No. The last two come from WorkManager; neither allows internet access. |
| Foreground service | None. WorkManager's foreground service is removed from the manifest. |

## Store settings

- App category: **Lifestyle**.
- Contact email: alex@jigsawglobal.tech

## Testing track (new personal developer accounts)

Google requires a **closed test with at least 12 testers, opted in for 14 days in a row**,
before you can apply for production.

1. Testing > Closed testing > Create track. Upload the signed `.aab`.
2. Testers: an email list (Google accounts) or a Google Group. Groups are easier: people
   join themselves.
3. Share the opt-in link. Each tester must open it, accept, and install from the Play Store.
4. Keep at least 12 opted in for 14 days. Ask them to actually use it: Google asks about
   tester engagement when you apply for production.
5. Then Dashboard > Apply for production, and answer the questions about the test.

## Release signing

- Use **Play App Signing** (the default). Google keeps the app signing key; you upload with
  your **upload key** (`upload-key.jks`).
- Keep `upload-key.jks` and `keystore.properties` (its passwords) somewhere safe and
  private, for example a password manager. Never commit them; `.gitignore` excludes them.
- If the upload key is ever lost or leaked, Google can reset it (Setup > App signing >
  Request upload key reset). Annoying, not fatal.
- Upload key SHA-256 fingerprint:
  `41:A9:C2:4F:FD:34:03:B8:2B:76:F9:F5:9E:52:F1:8B:41:DF:3C:30:C2:1E:D8:3F:04:C6:6D:F5:F3:BF:E2:34`

# Release notes 1.0.5

Published 2026‑11‑13. A **stable** release that adds a quiet support card to the dashboard. **No change to measurement, stored data, permissions, or any application logic.**

## New

- **A support card at the end of the dashboard:** clear to anyone who reaches it, unobtrusive to everyone else. It sits **last in the scrollable card list**, below every figure, so it never covers the live speed or competes with "Today usage". No dialog, no notification, no repeated reminder, no popup on launch.
- **The wording comes from the About screen's identity:** the Maknoon Team, young people from Al-Salam neighbourhood, building safe and free software from scratch with no ads, no servers and data that never leaves the device. It says that your support — whenever it suits you — is what keeps these independent projects growing and serving you, with a small line reminding that support is optional and Mizan stays free forever. Fully translated into Arabic and English.
- **The two real wallet icons:** the launcher artwork of `Jaib wallet` (`com.ahd.jaib`) and `Jawali wallet` (`com.ama.wecashmobileapp`) was taken from the two apps installed on the owner's phone, downscaled to 128px, and each icon sits **immediately beside its own wallet name**. Both are local files inside the APK: the app does not query installed packages and does not fetch an image (it has no `INTERNET` permission at all).
- **A visual touch from the brand:** a 2dp hairline in the two data colours — cyan for download, pink for upload — across the top of the card, a hollow heart holding the same pearl as the Mizan launcher icon, and a translucent surface quieter than the figure cards. The card whispers rather than asks.
- **The number `775057134`:** the one already used on the team screen, shown inside an LTR isolate so Arabic bidi cannot reorder it, with a **Copy number** button that acts only on demand. It stays in ASCII digits because a wallet transfer field may reject Arabic-Indic digits (`٧٧٥٠٥٧١٣٤`) when pasted.
- No new state, no setting, no storage, no access to user data: the card is static and knows nothing about you.

## Verified before publishing

- Full quality gate: `./gradlew testDebugUnitTest test lintDebug assembleDebug` — **334 tests, 0 failures, lint 0 errors / 43 non-blocking warnings**. All warnings are pre-existing debt (library upgrades, widget `UnusedAttribute`, duplicate launcher icons); this release added none.
- Signed with the same certificate as every 1.0.x release (`9af970c1…`), valid v2 signature, **no `INTERNET` permission**, and no new permission of any kind.
- `versionCode 6` · `versionName 1.0.5` · `minSdk 26` · `targetSdk 36`.
- APK contents inspected after resource shrinking: both wallet bitmaps are present **pixel-for-pixel identical** to the sources (`res/ad.png`, `res/ll.png`), and `drawable/ic_support_heart` plus every `support_*` string in both locales is present in `resources.arsc`.

## Install

Installs straight over 1.0.0 – 1.0.4 without uninstalling and without losing measurements: same signing certificate, higher `versionCode`. The card needs no permission and no setup.

```text
APK  SHA-256 : 1640422c78d57812022f808a3b0b9fc5017cadc46debe90d7ad5e207e25498bb
signing cert : 9af970c1494188a2485e5a31dad8f5e020a86a742c574165df03e5fbfc25dd1d
versionCode 6 · versionName 1.0.5 · minSdk 26 · targetSdk 36 · 2,663,816 bytes
```

## Not verified

- **This APK has not been installed on a real device** (rule: no install without permission). The card has therefore not been seen on an actual screen: not at the largest font scale, not in the RTL/English switch, not read by TalkBack, and the copy action has not been exercised at runtime. The build, lint and packaged resources are confirmed; the on-device appearance is not.
- `screenshots/` still comes from the 1.0.3 build and does not show the new card; a retake is needed before updating the website or a store page.
- Nothing was pushed to GitHub, no Release was created, and the website was not updated (it still shows 1.0.0). This is a ready-to-send package only.

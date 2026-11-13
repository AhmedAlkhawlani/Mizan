# Release notes 1.0.4

Published 2026‑11‑13. A **stable** release carrying the new visual identity only: **no change to measurement, stored data, permissions, or the interface**.

## New

- **A new launcher icon:** a cyan ring holding two solid arrows (data in, data out) with the family pearl at its centre, at (256,256). The previous mark was a balance scale drawn as solid mass — it said "scale", while the app is a data meter that can also block. The new mark says that.
- **Fully vector layers** for the background, foreground and monochrome layer, so the icon stays sharp at every density and with themed icons on Android 13+. The arrows are filled polygons rather than strokes: stroked ones left a pinhole where shaft meets head at 512px and turned to mush at 48px.
- **The legacy webp mipmaps** (API < 26) come from the compact artwork `mizan-launcher-compact.svg`, which drops the glow and thickens the ring so the mark still reads when small. `ic_launcher` and `ic_launcher_round` are now identical.
- **The icon sources live in `design/brand/`** (SVG, `logo.md`, PNG previews), so the mark can be regenerated without leaving the repository.

## Verified before publishing

- Full quality gate: `./gradlew testDebugUnitTest test lintDebug assembleDebug` — **334 tests, 0 failures, lint 0 errors / 41 warnings**.
- Signed with the same certificate as every 1.0.x release, with **no `INTERNET` permission**.
- APK contents inspected: **5/5** of the new icon bitmaps present, **0/10** of the old ones, and all three layers `ic_launcher_background`, `ic_launcher_foreground` and `ic_launcher_monochrome` present. Release 1.0.3 did carry the old icon; this is the first build that ships the new one.

## Install

Installs straight over 1.0.0 – 1.0.3 without uninstalling and without losing measurements: same signing certificate, higher `versionCode`.

```text
APK  SHA-256 : 82b5bd190b00a709c31274cda5c618c9b62de73ec4f5ff5ce830d78e1f21deea
signing cert : 9af970c1494188a2485e5a31dad8f5e020a86a742c574165df03e5fbfc25dd1d
versionCode 5 · versionName 1.0.4 · minSdk 26 · targetSdk 36
```

## Not verified

- **This APK has not been installed on a real device** (rule: no install without permission). The icon has therefore not been seen under a launcher mask (round or square, vendor-dependent), as a themed icon on Android 13+, or on a low-density home screen.
- `screenshots/` still comes from the 1.0.3 build; they are in-app shots and do not show the launcher icon, so no retake was needed for this release.

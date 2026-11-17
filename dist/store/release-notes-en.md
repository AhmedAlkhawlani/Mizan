# Release notes 1.1.0

Published 2026‑11‑17. **A layout release only**: no new permission, no change to measurement, to the
database, or to how guarding behaves. Everything here changes *where* things live, not *what* they do.

## What's new

### 1) A real Settings screen — a fifth tab

Settings were scattered: budget and badge behind a gear in the dashboard header, language buried
inside "About". The bottom bar now has five tabs — **Home · Apps · Guard · History · Settings** — and
the gear and the ℹ button are gone from the header. Both sat under the thumb's reach on a large
phone, and both were hiding the language and the guide two levels deep.

Settings has four groups:

- **Budget** — one row opening "Budget and cycle".
- **Display** — "Status-bar badge".
- **App** — Language · About Mizan · User guide.
- **Coming soon** — Network profiles · Quiet hours · Backup, disabled and dimmed with a "soon" tag,
  so the roadmap is visible instead of the app looking finished.

### 2) The status-bar badge is its own screen

Moved out of the budget screen (≈230 lines) into its own. Every option is unchanged, with two
improvements:

- **The preview grew from 28dp to 44dp**, because the difference between bold and regular glyphs,
  and between `345ᴷ` and `345 KB/s`, is invisible at the real slot size. The preview draws the
  notification's own code, not an approximation.
- **A Samsung hint card**: some Samsung devices hide app icons from the bar by default, so instead of
  concluding the badge is broken, the operator gets the steps to reveal it.

### 3) Language is its own screen

Language is a preference, not an identity statement, so it moved out of "About" into Settings. The
behaviour is unchanged: the choice is stored immediately and the activity is recreated, so the
direction (RTL/LTR) is right from the first frame.

### 4) New badge default: unit under the figure — for fresh installs only

The default template is now `UNDER` (figure above, full `KB/s` beneath) because it is the only
template that stays legible when the unit is a whole word rather than a single letter.

**Anyone who installed Mizan before this release keeps their shape.** On first launch their previous
value is written explicitly, so nobody wakes up to a badge that changed under their thumb. The
decision is recorded in `docs/16 §4`.

### 5) Small fixes found along the way

- **A boot race in pinning the default**: the value was pinned from the app screen only. A device
  that reboots starts the monitoring service from the boot receiver *before* any screen opens, so it
  would wrongly take the new default. Pinning moved into `MonitoringService.onCreate`, *before* the
  first style read. The function is idempotent.
- **Two strings became dead** after the gear and ℹ were removed (`dashboard_budget_settings`,
  `dashboard_about`) — deleted.
- **A duplicated line** on the language screen: the same sentence appeared in the header and inside
  the card. It stays in the header only.

## Verification

- **Full gate**: `./gradlew testDebugUnitTest test lintDebug assembleDebug` —
  **340 tests, 0 failures, lint 0 errors / 43 warnings**, exactly matching the 1.0.6 baseline with no
  new warning.
- **Installed on a real device** (SM‑N976V, Android 12) as an upgrade over 1.0.6 via `adb install -r`,
  with the owner's permission: no uninstall, no data loss, `firstInstallTime` unchanged.
- **Badge migration verified live**: the device carried `status_bar_badge_style=UNDER` chosen by the
  owner, and the upgrade **left it alone** — as required. The diagnostic was read from the device and
  then removed from the source; the final APK is confirmed not to contain it.
- **Five tabs on a real screen**: Arabic labels fit whole, without truncation or auto-shrinking, and
  the order mirrors correctly in English (Home · Apps · Guard · History · Settings).
- **Navigation**: every row opens its screen, and back returns to Settings (not Home) with the tab
  still selected.
- **Shortcuts**: `mizan://budget` opens "Budget and cycle" directly after the route reshuffle.
- **Language**: switching to English flipped the direction and the tab order and recreated the
  activity; switching back to Arabic did the same.
- **`BudgetViewModel`**: the outer `combine` was removed, so `uiState` was checked to still emit after
  each budget change — by enabling a daily budget and watching the switch update immediately on the
  device.
- **"About Mizan"** after the language card was pulled out: identity, principles and the guide are
  intact, and the language card is gone.
- **No `INTERNET` permission** and no new permission: `aapt2 dump permissions` shows the same eight.
- Signing: the same certificate as every 1.0.x release, valid v2 signature.

## Install

Installs over 1.0.0 – 1.0.6 directly, with no uninstall and no loss of measurements.

```text
APK  SHA-256 : 60488353bb7264abae370eff7bc749fb67db1aed2df63322eb3594806f234720
Signing cert : 9af970c1494188a2485e5a31dad8f5e020a86a742c574165df03e5fbfc25dd1d
versionCode 8 · versionName 1.1.0 · minSdk 26 · targetSdk 36 · 2,696,288 bytes
```

## Not verified

- **The fresh-install path was not observed**: testing "a new install opens on unit-under-the-figure"
  requires clearing app data, which the project rules forbid. What *was* verified is the half that
  matters: **an existing install keeps its choice**.
- **360dp width was not tested**: the device used is 411dp. Labels fit there, but narrower phones may
  shrink the tab text. The ready fallback is shortening "الإعدادات" to "إعدادات".
- **Not tested on Android 10 / SQLite 3.22** (the S9); nothing in this release touches the database,
  so the risk is theoretical.
- **`screenshots/` were not updated**: every published shot is still from 1.0.3 and shows neither the
  new Settings nor the new bar. They need re-shooting before the site or the store page is updated.
- **The Samsung hint card was not seen on a Samsung device that actually hides icons**: the card
  renders, but the condition it addresses was not simulated.

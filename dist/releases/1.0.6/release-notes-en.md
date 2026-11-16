# Release notes 1.0.6

Published 2026‑11‑16. **A bug fix only**: no new feature, no new permission, no change to measurement or data.

## The bug that was fixed

Mizan started its protection tunnel automatically every time the app was opened, whenever protection
was stored as "on". Android allows **one VPN at a time**, so if another VPN app was running, Mizan
evicted it **silently** — and the other app looked like it had broken on its own.

The new behaviour:

- **No silent takeover.** When another VPN is running, Mizan neither starts its tunnel nor clears your
  saved preference.
- **An explicit state in the Guard screen:** "Paused: another VPN app is running" in a warning colour,
  instead of an endless "Starting protection…".
- **A prompt before taking the slot:** turning protection on shows "Another VPN is running — turning on
  Mizan protection will stop it", with **Turn on protection** and **Cancel**. Nothing starts without consent.
- Cancelling leaves everything untouched: no tunnel, and no change to the other app.

## Verified before publishing

- Full gate: `./gradlew testDebugUnitTest test lintDebug assembleDebug` — **340 tests, 0 failures,
  lint 0 errors / 43 warnings** (no new warning). Six tests were added for the pure `saverAutoStart` decision.
- Signed with the same certificate as every 1.0.x release, valid v2 signature, **no `INTERNET` permission**,
  and no new permission of any kind.
- `versionCode 7` · `versionName 1.0.6` · `minSdk 26` · `targetSdk 36` · 2,666,468 bytes.

## Install

Installs straight over 1.0.0 – 1.0.5 without uninstalling and without losing measurements.

```text
APK  SHA-256 : b1abf03626ca5b3de768e15e4fee69f5e1f8c28366b254570689215c710d1ece
signing cert : 9af970c1494188a2485e5a31dad8f5e020a86a742c574165df03e5fbfc25dd1d
versionCode 7 · versionName 1.0.6 · minSdk 26 · targetSdk 36
```

## Not verified

- **Not installed on a real device** (rule: no install without permission). The dialog and the new status
  have not been seen on an actual screen, and the full scenario (another VPN running → open Mizan →
  turn protection on → cancel) has not been exercised.
- `screenshots/` still comes from 1.0.3 and does not show this state.
- Nothing was pushed to GitHub, no Release was created, and the website was not updated.

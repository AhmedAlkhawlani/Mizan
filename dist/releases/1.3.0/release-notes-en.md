# Release notes — 1.3.0

Released 2026-12-23. **Final stable release**: feature development is closed; there are no future plans.

---

## 1) Smart window when a blocked app opens

- Opening an app outside the active allow list shows a **card over the app** (or a **fallback
  notification** when draw-over-apps is refused) with four choices:
  - **This session** — blocking returns when you leave the app or the screen goes off.
  - **Allow for 5 / 15 / 30 minutes** — with a countdown and an End button.
  - **Add permanently** — adds the app to the active list.
  - **Keep it blocked** — no repeat question for the same visit.
- **Newly installed apps** are asked about once; updates never trigger a question.
- **Live exceptions** appear in a card on the Guard screen with an End action.
- **Settings → Smart window**: the switch, the two permission cards, and the temporary duration.
- The launcher, SystemUI, the keyboard and Mizan itself are never asked about.

## 2) Scope closed

- The **"Coming soon"** section (quiet hours, backup) and its strings were removed from Settings;
  no disabled row or unimplemented promise remains in the app.
- The **`network_profiles`** table was dropped for good by Room migration 7→8 (no row was ever read
  or written).

## 3) Fixes

- The smart-window card follows the in-app language and attaches a ViewModel store owner.
- Widget settings screens and the launch window use the fixed dark theme (no white flash).
- The Quick Settings tile uses `startActivityAndCollapse` (Android 14+ compatible).
- The speed widget shows "—" rather than "stopped" when monitoring is on but no reading arrived yet.
- The "⋯" button in Guard is an icon button with a TalkBack label.
- A system-revoked guard persists "off" through a tracked scope, and alert/boot receivers tolerate a
  missing `goAsync` result.
- App Bundles disable language splitting, so every language choice is always present.

## 4) Full local test suite (no phone)

- **Robolectric 4.18.1 + Compose UI + Room testing + WorkManager testing**.
- **429 tests · 0 failures**:
  - Every screen in Arabic RTL and English LTR, at 1.3× and 2.0× font scale, with TalkBack
    semantics, and with no "coming soon" anywhere.
  - Smart-window card opened through `ShadowWindowManager` with the four actions in both languages.
  - Complete Room migrations 1→8 and real-SQLite queries on SDK 26 and 36.
  - Services, receivers, widgets and widget settings screens.
- **lint: 0 errors** · `assembleDebug` and `assembleRelease` green · **no `INTERNET`** in the APK.

## Known notes

- This release was not installed on any phone as part of the close-out; what needs real hardware
  (the `tun0` tunnel, fresh `NetworkStatsManager` figures, One UI behaviour, Glance rendering in a
  launcher) is listed in `docs/06-testing.md`.
- The app is always dark and does not follow the system theme (design decision).

# 14 — User guide (English)

> This guide describes what Mizan **1.3.0** actually shows, how to read every number, and when not
> to trust one. The Arabic original is [14-user-guide.md](14-user-guide.md); the privacy policy is
> [15-privacy.md](15-privacy.md).

---

## 1) What Mizan is

An Android data counter that runs entirely on the device:

- **Measures** the live rate and today's usage from the system counters.
- **Records** usage by hour and by day, and counts the monthly cycle from the start day you choose.
- **Breaks down** usage per app for today, 7 days, or the billing cycle.
- **Alerts** you at 80% of a budget and when you pass it, with daily and monthly budgets for the
  device and a budget of its own for any app.
- **Blocks** the apps that are not in the active allow list from reaching the network through a
  local `VpnService` tunnel — no root — with a smart window that offers a quick exception when a
  blocked app opens.
- **Shows** a speed widget (2×1) and a budget widget (2×2), plus shortcuts and a Quick Settings tile.

No account, no subscription, and no `INTERNET` permission at all — the app **cannot** reach the
network even if it wanted to.

---

## 2) The five tabs

| Tab | What is in it |
|---|---|
| **Home** | Live speed, today's usage and split, network chip, guard chip, daily budget bar, top 3 apps, and the Maknoon support card |
| **Apps** | Per-app usage (Today / 7 days / Cycle) with search, sorting and a ⋯ menu for the app budget |
| **Guard** | Allow lists, protection switch, search, sort, multi-select and undo, active exceptions |
| **History** | 7-day chart, 24-hour chart, billing-cycle card, and CSV export |
| **Settings** | Smart window, budget and cycle, status-bar badge, language, about, user guide |

---

## 3) First-run setup

On first launch one screen explains privacy and offers:

- **Usage access** (optional for overall measuring, required for per-app figures).
- **Notifications** (optional; measuring works without a visible banner).
- **Start measuring**.
- **Guard** (entirely optional).

Every step is optional; "Start using Mizan" or "Skip for now" ends the screen for good.

---

## 4) Home

- **Speed card**: live download and upload every second while monitoring runs.
- **Today card**: the total split between mobile and Wi‑Fi, with a "Partial day" tag when the day
  was not observed in full.
- **Network chip**: the current transport (Wi‑Fi / Mobile / Ethernet / VPN / Other network /
  Disconnected).
- **Guard chip**: "Protected" or "Unprotected" — shown only when the guard switch is on.
- **Budget bar**: shown when a daily budget is enabled; otherwise a "No daily budget" card offers
  the "Set" action.
- **Top apps**: the three heaviest apps today from the last sync.
- **Support card**: the Maknoon team number `775057134` with a copy button, and the Jaib and Jawali
  wallet chips.

---

## 5) Apps, history and budgets

### Apps

- Requires **Usage access**; without it an explanation card opens the system settings.
- Periods: **Today · 7 days · Cycle**.
- Each row has a **⋯** menu with "Set a budget" (daily and monthly, MB/GB).
- Sync runs every 15 minutes and whenever the app opens.
- Framework rows (`uid < 10000`) are excluded, and app names are bidi-isolated so they do not flip
  inside Arabic text.

### History

- A **7 days** chart, and a **24 hours** chart for today.
- A **billing cycle** card: choose the start day (1–28).
- **Export data** hands a CSV to the system picker: one day per line —
  `epochDay,rxBytes,txBytes,mobileBytes,wifiBytes` (split cells stay empty when not measured). The
  file goes wherever you choose, and the app holds no storage permission.

### Budgets and alerts

- From **Settings → Budget and cycle**: the device's daily and monthly caps (MB/GB, each with an
  enable switch), and the cycle start day.
- **Per-app budget** from the **⋯** menu beside the app in the Apps tab.
- An alert at **80%** ("You are nearing the … budget") and at **the limit** ("You exceeded the …
  budget").
- The alert is **ongoing** and disappears only when you tap "OK"; it fires once per level and per
  period.

### Status bar badge

From **Settings → Status bar badge**:

- **Download speed** (default), **Upload speed**, or **No figure** (static icon).
- **Show speed in bytes**: when off, the figure stays still until the rate passes a kilobyte.
- **Counter shape**: unit raised beside the figure, unit under the figure, or figure and unit the
  same size.
- **Bold glyphs** or thin.
- A live preview drawn by the notification's own renderer, plus a note for Samsung launchers that
  hide notification icons.

---

## 6) Guard

1. **VPN consent** — the system asks once; without it no tunnel can be created. Consent can be
   withdrawn in system settings at any time, and the first-step screen returns when you come back.
2. **Lists** — every list is **the set of apps allowed through**; everything else is blocked. The
   default list is called "General" and cannot be deleted; you can create, rename and delete your
   own (deleting the active one falls back to General). **An empty list blocks everything**, and the
   screen says so plainly.
3. **From the list**: search, filter (All / Blocked / Heaviest / Recent), sort, long-press to
   select several apps, then "Block selected", "Allow selected" or "Block all except", with a
   **10-second undo**.
4. **From the app**: the **⋯** button on each row opens your lists with checkmarks; one tap adds or
   removes the app.
5. **Every network**: there is no scope and no "protect on certain networks" switch — the list
   applies to Wi‑Fi and mobile data alike. There is no blocked-attempts or byte counter in Guard.
6. **No connection**: when nothing is connected the tunnel closes and the screen says "No
   connection — nothing is blocked."
7. **Stop now**: from the switch or from the Guard notification action. Stopping closes the tunnel
   for real and restores normal networking.
8. **Never hijack another VPN**: if another VPN is running the screen says so, and protection starts
   only after you confirm in an explicit prompt.
9. **Smart window** (from Settings): when a blocked app opens, a card appears over it — or a
   heads-up notification when the draw-over-apps permission is refused — with four choices: **This
   session** (ends when you leave or the screen goes off), **Allow for 5/15/30 minutes** with a
   countdown and an End button, **Add permanently** to the active list, or **Keep it blocked**.
   Newly installed apps are asked about once, and live exceptions appear in a card on the Guard
   screen. The launcher, SystemUI, the keyboard and Mizan itself are never asked about.

Guard is entirely optional; measuring and history do not depend on it.

---

## 7) Widgets, shortcuts and the tile

| Element | What it does |
|---|---|
| **Speed widget (2×1)** | The live rate, with two options: show today and show upload |
| **Budget widget (2×2)** | Today's ring against the budget, with two options: top app and show remaining |
| **Quick Settings tile** | Shows the download rate while the panel is open, and "stopped" when monitoring is off; tapping opens the app |
| **Apps shortcut** | Opens the Apps tab |
| **History shortcut** | Opens History |
| **Budget shortcut** | Opens the budget editor |
| **Stop monitoring shortcut** | Stops measuring at once and keeps it stopped until you start it again in the app |

Both widgets are added from the home-screen launcher, and each instance gets its own settings
screen; cancelling adds nothing. If monitoring is on but no reading has arrived yet, the speed
widget shows "—" rather than "stopped".

---

## 8) Permissions and why

| Permission | Why | Without it |
|---|---|---|
| `PACKAGE_USAGE_STATS` | Per-app counters from `NetworkStatsManager` and the foreground app for the smart window | Overall measuring and budgets work; the Apps tab and the smart window ask for it |
| `POST_NOTIFICATIONS` | The ongoing notification, budget alerts and the smart-window fallback | Measuring continues with no visible notification |
| `FOREGROUND_SERVICE(_SPECIAL_USE)` | Keeping monitoring and the guard alive | No continuous measuring/protection |
| `RECEIVE_BOOT_COMPLETED` | Resuming monitoring after a reboot if it was running | Measuring resumes on the next open |
| `QUERY_ALL_PACKAGES` | App names and icons in the lists | Incomplete or nameless list |
| `ACCESS_NETWORK_STATE` | Knowing the current transport | Network chip and closing the tunnel with no connection |
| `SYSTEM_ALERT_WINDOW` | The smart-window card over a blocked app (requested only when the feature is switched on) | The feature still works through a notification |
| `BIND_VPN_SERVICE` | The guard, through `VpnService` | No guard |
| **`INTERNET`** | **never declared** | — |

No location, no contacts, no messages, no phone state, no device identifiers.

---

## 9) Troubleshooting and known limits

**The numbers on Home do not move.** Check that measuring is running from the "Start measuring"
button. After a reboot it resumes on its own if it was running before; if you stopped it by hand it
will not come back by itself.

**The Apps tab says access is required.** Open the link, choose Mizan, and allow "Use usage access".

**The figures differ from my carrier.** Mizan counts what the system reports; the carrier counts
from its side, and differences are normal.

**Guard is not blocking an app.** Check that the switch is on and that the app is **not** in the
active list (a list is an allow list, not a block list). Some system components connect through
shared services that do not pass through the tunnel, and two apps sharing a UID are blocked
together.

**No card appears when a blocked app opens.** The feature needs to be switched on in Settings, the
guard must be running, and Usage access must be granted; if the draw-over-apps permission is
refused a heads-up notification is used instead.

**A widget is stuck on "—".** If monitoring is on, no reading has arrived yet; if it is off, start
it.

**I lost my data after an update or after switching source.** The data is local with no cloud copy,
by design. Export a CSV now and then if you want an archive.

**Known limits:** no `INTERNET` also means no server time and no sync; measuring runs only while the
service runs and incomplete days are labelled "Partial day"; the status-bar icon may be drawn in
one colour on some launchers; blocking is a local VPN tunnel and cannot stop DNS that leaked before
the tunnel started; the per-app breakdown relies on system reports and can lag by minutes; the
interface is always dark and does not follow the system theme.

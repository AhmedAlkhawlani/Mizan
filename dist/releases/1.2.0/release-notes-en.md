# Release notes 1.2.0

Released 2026-11-25. **A behaviour release**: the Guard screen stops being one blocklist with a
scope and becomes **allow lists you create**, the slowest defect in the app is fixed, and the icon
is one icon everywhere.

---

## 1) The guard is now lists you own

1.1.0 had one list, one scope (every network / cellular / Wi-Fi), and a line saying "unmetered
network — blocked apps are allowed now". All of that is gone.

A list is now **the set of apps allowed through**. Everything else is blocked. A list applies on
**every network** — Wi-Fi and mobile data alike — with no scope and no question about whether the
connection is metered.

- **One default list, "General"**, holding the apps you allow.
- **"+ List"**: create and name as many as you need — travel, work, payment. A new list starts
  empty, and an empty list blocks everything: the strongest setting, not the weakest, which is why
  the create sheet says so before you tap.
- **Rename** and **delete** for every list you made. "General" cannot be deleted, and deleting the
  active list falls back to it automatically so the guard is never left with nothing to enforce.

## 2) Two directions of control

- **From the list**: search, filter, sort, long-press to select several apps, then allow, block, or
  block everything except the selection — with a ten-second undo.
- **From the app**: a "⋯" on every row opens your lists with checkmarks. One tap adds the app to
  any list or removes it, without leaving the screen.

The separate app picker is **gone**: it showed the same list twice, and everything it did now
lives on the Guard screen.

## 3) Performance: 34% → 0%

Measured on a real device, 267 apps blocked, protection running:

| State | 1.1.0 | 1.2.0 |
|---|---|---|
| Online | 34% of a core · 368k page faults in two minutes | **0%** |
| Offline | 14%, tunnel still up | **0%, tunnel closed** |
| System load | 25.8 | **3.75** |

The cause was three places allocating memory **per packet**: a new map per packet, a copy of both
addresses, and a platform (binder) call for every new flow. With no connectivity every blocked app
retries with a fresh source port, so the cache missed every time — which is why the phone felt
heavy exactly when the network dropped.

Now: a mutable counter that publishes a snapshot once a second, a parser that fills a reusable
holder, and an allocation-free cache with a cap of 400 platform lookups per second — past that a
packet counts as unknown instead of costing a round-trip.

## 4) The tunnel closes when the network goes

Our tunnel is the active network as far as Android is concerned, and it is described as
`WIFI|VPN` and `VALIDATED`, so the guard kept believing there was a connection even with every
radio off — the tunnel stayed up and blocked apps retried inside it forever. The source now asks
for the network *underneath* the tunnel; nothing underneath means no connection, so the tunnel
closes and the screen says "no connection — nothing is blocked right now".

## 5) One icon everywhere

| Where | Before | After |
|---|---|---|
| Launcher | the balance scale | the ring, two arrows and pearl, cyan on near-black |
| Status bar | two arrows (Material `swap_vert`) | the same mark |
| Quick Settings tile | labelled **"Home"** | labelled **"Mizan"**, with the mark |

The adaptive icon and the Android 13 monochrome layer come from the owner's brand export, and the
old density PNGs are gone (minSdk 26 means the adaptive icon is the only one needed).

---

## Upgrading from 1.1.0

Your old list was a **block** list. Copying it into an allow list would invert it into "allow only
the apps I used to block" — that is, block everything else. So it is inverted on upgrade:

```
allowed in "General" = managed apps − previously blocked
```

A fresh install starts with the default messaging app and browser — **only those that hold
internet permission**, because the others never enter the tunnel anyway.

**A behaviour that changed and is worth knowing:** if you leave the active list empty and switch
protection on, everything is blocked — the browser included. That is deliberate, and the create
sheet says it before you create one.

## Numbers

- **365 unit tests, 0 failures.**
- **lint: 0 errors, 35 warnings** (1.1.0 baseline: 43).
- Package size: 2.88 MB (was 2.70) — the difference is the new launcher icon set.

## What did not change

Daily measurement, budget and cycle, history, local backup, the status-bar badge, language and
notifications: all as they were.

## Known issues

- The network card on **Home** still shows "metered / unmetered". It no longer means anything to
  the guard and will be removed with the Home update.
- Store screenshots have not been refreshed for this release.

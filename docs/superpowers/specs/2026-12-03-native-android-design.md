# Dueline native Android app (2.0.0)

## Why

The Play app was a Trusted Web Activity: it opened through the phone's default browser,
sign-in bounced through redirects, and Android widgets were impossible. Gaurav asked for a
real app, a full set of home-screen widgets, and a refinement pass on UI, motion and feel
(3 Dec 2026). Spectrum Ops made the same move on 27 Nov; this follows that path.

## Decisions (his)

- Native Kotlin/Compose app, same Play listing: package `com.thealgothrim.dueline`, same
  upload key, next versionCode. Play closed test continues on the new build.
- Same Firebase project and data. Nothing migrates; his imported payments just appear.
- Reminders get better: scheduled on the phone, work offline, no browser push.
- Many widgets.
- Refinement: UI/UX, animation, "soul".

## Decisions (mine, correctable)

- iPhone and desktop keep the PWA (standing rule). The Vercel hourly server keeps serving
  web devices. On Android the app schedules its own notifications and, on sign-in, removes
  this account's "… on Android" web-push devices so nobody gets each reminder twice.
- Sign-in: Google (Credential Manager), email, guest. Phone and Apple stay off (they need
  Blaze or a paid Apple account; zero-spend year).
- Firebase is initialised from build config (no google-services plugin); release and debug
  (`.debug`) are both registered with their SHA-1s.
- Engine (`core/`) is a line-for-line Kotlin port of `src/core`, with the vitest cases
  ported to JUnit, so both apps define "due" identically.
- Firestore writes are hand-built maps that satisfy `firestore.rules` exactly (hasOnly keys,
  ints, nulls); no rules change needed.
- A local mirror (JSON of the user's docs) feeds widgets and reminders, so both work with no
  network and recompute when the day changes.
- Reminders: same `planNotices` copy and timing (morning, evening nudge, late steps, AutoPay
  heads-up and check, 3+ = one digest). One inexact while-idle alarm for the next fire, a
  local sent log for dedupe, rescheduled on data change, boot, time and zone change, plus a
  daily worker. Actions: Pay, Mark paid, Tomorrow; AutoPay: It went through / It failed.
- Widgets (Glance, dark, marigold rules):
  1. Needs you: this week's total, count, overdue line; payday line when tall.
  2. Next up: the next payment, with Pay and Paid.
  3. Due list: resizable list with Pay and tick buttons.
  4. This week: seven days with dots and day totals.
  5. AutoPay: what's about to charge, plus "Did it go through?" Yes / No.
  6. Pay someone: up to four payees, one tap into the UPI app with the amount filled.
- Shortcuts: Add payment, Pay someone, Calendar, Search.
- Look: the web tokens (matte #090807, marigold only for "needs you", AutoPay cool blue,
  coral late, green paid), Inter, tabular numbers, hairline rows, the house liquid-glass
  dock from DwellPlay. Dark only.
- Motion and feel: rolling-digit hero total that counts down when something is paid,
  staggered rows, swipe a row right to mark it paid (haptic tick, undo), spring sheets,
  check pop, predictive back. No reduced-motion switch.

## Non-goals

Bank/SMS parsing, household view, light theme, iOS native, any paid service.

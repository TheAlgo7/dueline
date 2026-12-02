<p align="center">
  <picture>
    <source media="(max-width: 600px)" srcset="docs/readme/hero-mobile.webp">
    <img src="docs/readme/hero.webp" alt="Dueline: every payment, one line. The Calendar, the Due screen and a UPI payment on three phones" width="100%">
  </picture>
</p>

<p align="center">
  <strong>Card bills, rent, subscriptions and the people you pay by UPI, on one calm timeline.</strong><br>
  See what needs you, what AutoPay already has covered, and get to the payment in one tap.
</p>

<p align="center">
  <a href="https://dueline-app.web.app"><img alt="Dueline: Open the app" src="https://img.shields.io/badge/Dueline-Open%20the%20app-c98a12?style=for-the-badge"></a>
</p>

<p align="center">
  <a href="#what-it-looks-like">What it looks like</a> ·
  <a href="#features">Features</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#run-it-locally">Run it locally</a> ·
  <a href="#privacy-and-security">Privacy</a>
</p>

## Why Dueline

Most bill apps count your bills. Dueline answers one question: **what needs me, and when?**

A credit-card bill, the parking attendant you pay by UPI, a Netflix subscription that renews on its own and a 28-day phone recharge are the same thing to Dueline: money that has to leave you by a date, through some route, unless something is already handling it. Everything lands on one timeline, split into what needs you and what AutoPay has covered, and every payment knows its next action.

Dueline never moves money. It hands you to your own UPI app, bank or biller, then asks whether it went through.


## What it looks like

<picture>
  <source media="(max-width: 600px)" srcset="docs/readme/due-mobile.webp">
  <img src="docs/readme/due.webp" alt="Needs you, or handled: the headline number of what needs you this week, with AutoPay apart, beside the Due screen" width="100%">
</picture>

**Needs you, or handled.** The headline number is only what needs you in the next 7 days. AutoPays sit in their own quieter colour, and an AutoPay date that passes is asked about, never assumed paid.

<picture>
  <source media="(max-width: 600px)" srcset="docs/readme/pay-mobile.webp">
  <img src="docs/readme/pay.webp" alt="Pay in one tap: paying the parking attendant by UPI with a QR code, and the sheet for adding a payment" width="100%">
</picture>

**Pay in one tap.** UPI opens your UPI app with the payee and amount filled in, a laptop shows a QR code, bills open the biller's page. One sheet adds anything: rent, someone you pay, a subscription.

<picture>
  <source media="(max-width: 600px)" srcset="docs/readme/calendar-mobile.webp">
  <img src="docs/readme/calendar.webp" alt="Every date, at a glance: the month's totals beside the Calendar screen" width="100%">
</picture>

**Every date, at a glance.** The month in the state colours, with what is due, what is paid and what still needs you.

## Features

- **Needs you, or handled.** The headline number is only what needs you in the next 7 days. AutoPays sit in their own quieter colour.
- **Expected is not confirmed.** When an AutoPay date passes, Dueline asks whether it went through. If a week goes by without an answer it stops asking and marks it assumed, never paid: assumed AutoPays stay out of paid totals and history, and one tap still confirms or flags them.
- **Pay in one tap.** UPI opens your UPI app with the payee and amount filled in, a laptop shows a QR code, bills open the biller's page, cash is one tap to mark paid.
- **Real Indian schedules.** Monthly (including the last day of the month), quarterly, yearly, every N days for 28-day recharges, and EMIs that end after a set number of payments.
- **Works offline.** An installable PWA with a local-first cache: add, pay and undo on a train, and it syncs later.
- **Private by design.** No bank logins, no card numbers, no UPI PIN. Your data is yours: export it, import it into another account, or delete it completely.

<details>
<summary><strong>Everything else it does</strong></summary>

- **Bills that change.** Card and electricity bills carry an estimate until the real amount arrives.
- **Calm reminders.** A morning reminder, an evening nudge only if something due today is still unpaid, a few overdue nudges, then quiet. Three or more at once arrive as one notification.
- **Recognisable at a glance.** Spotify, Claude, Netflix, Jio and thirty-odd other services show their own mark, drawn in Dueline's state colours and bundled with the app, so no icon service learns what you subscribe to. Everyday payments get a matching icon from the words people use for them: parking, the maid, doodh wala, tuition, the gas cylinder.
- **Sign in your way.** Google first, or email. Or start as a guest and save to an account later without losing anything.

</details>

## How it works

```mermaid
flowchart LR
  app["Dueline PWA<br/>React + Vite"] -- "Firestore SDK<br/>offline cache" --> db[("Firestore<br/>Mumbai")]
  cron["Vercel cron<br/>24 daily jobs = hourly"] --> tick["/api/tick"]
  tick -- "reads schedules" --> db
  tick -- "Web Push (VAPID)" --> push["Push services<br/>FCM, APNs, Mozilla"]
  push --> app
```

- **One model.** An obligation is the template (Parking, ₹1,500, monthly on the 1st). Its dates are computed from the schedule, never stored. A cycle gets its own record only when something happens to it (paid, skipped, moved, amount entered), so editing a schedule never rewrites history.
- **One engine.** `src/core` is plain TypeScript with no dependencies on the browser. The app renders from it and the reminder server plans notifications from it, so what the screen says is due and what you get reminded about cannot drift apart.
- **Reminders for ₹0.** Vercel's free plan allows many cron jobs but runs each once a day, so 24 of them, one per hour, make an hourly reminder tick. Each notice is claimed with a create-only record before it is sent, so a retried tick never sends twice. If the push reaches no device, the claim is released and the next hour tries again.
- **No service-account key.** The server signs in as a single restricted account that the Firestore rules allow to read schedules and write the reminder log, and nothing else.
- **Money is integer paise** and due dates are calendar days in the person's timezone.
- **A native Android app on the same data.** `android/` is Kotlin and Jetpack Compose, with the engine ported to `core/` and checked against the same cases. It plans reminders on the phone itself (alarms, so they arrive offline), offers six resizable home-screen widgets you can pay or tick off from, and hands payments to your UPI app. iPhone and desktop keep the web app.


## Built with

| Layer | Choice |
|---|---|
| App | React 19, Vite, TypeScript, a hand-written service worker |
| Icons | Lucide, and Simple Icons for service marks (the trademarks belong to their owners) |
| Data | Firebase Authentication and Firestore with offline persistence |
| Reminders | Vercel Functions in Mumbai, `web-push`, Web Push with VAPID |
| Hosting | Firebase Hosting |
| Android | Kotlin, Jetpack Compose, Glance widgets, WorkManager and AlarmManager, Credential Manager |
| Tests | Vitest, the Firestore emulator, Playwright |


## Run it locally

You need Node 20 or newer, the Firebase CLI, and Java 21 for the emulators.

```bash
git clone https://github.com/TheAlgo7/dueline.git
cd dueline
npm install

# terminal 1: local Firebase
firebase emulators:start --only auth,firestore --project dueline-app

# terminal 2: the app against the emulators
VITE_EMULATORS=1 npm run dev
```

Open http://localhost:5173 and choose **Try it without an account**.

The app is wired to the author's Firebase project. To run your own copy, change the web config in `src/lib/firebase.ts`, the reminder account's uid in `firestore.rules`, and `API_BASE` for your own deployment of the API.


<details>
<summary><strong>Tests</strong></summary>

| Command | What it covers |
|---|---|
| `npm test` | The engine: recurrence, due states, reminder planning, money and UPI links |
| `npm run test:rules` | Firestore security rules against the emulator |
| `python scripts/qa.py` | 32 scenarios in a real browser: editing, EMIs, undo, AutoPay checks, import, offline sync, accounts, deep links |
| `python scripts/signin-check.py` | Google, guest to Google, phone codes and email |
| `python scripts/redirect-check.py` | Sign-in and account deletion by redirect, as installed apps use them |

The browser scripts need Python with Playwright and a running dev server and emulators.

For the Android app, `cd android` and run `./gradlew :app:testDebugUnitTest` for the engine tests or `./gradlew :app:installDebug` to put a debug copy (its own package, beside the Play one) on a phone.

</details>

<details>
<summary><strong>Project structure</strong></summary>

```text
src/
  core/        the engine: types, dates, recurrence, timeline, reminders, money, UPI
  lib/         Firebase, store, actions, auth, push, sheets, router
  screens/     Due, Calendar, Payees, You, Welcome
  sheets/      add and edit, payment detail, pay, mark paid, payee, search, history, account
  ui/          dock, rows, controls, sign-in buttons
  sw.js        the service worker
server/        reminder tick and test push (bundled into api/ with esbuild)
api/           generated Vercel functions; edit server/, never api/
tests/         engine and security-rule tests
scripts/       browser checks, icon and screenshot rendering
docs/readme/   the pictures on this page; src/readme.js lays them out for The Algothrim's README Kit
```

</details>

<details>
<summary><strong>Deploy</strong></summary>

```bash
npm run deploy:web     # build and publish to Firebase Hosting
npm run deploy:rules   # Firestore rules
npm run deploy:api     # bundle server/ and deploy the Vercel functions
```

The API reads `DUELINE_ROBOT_EMAIL`, `DUELINE_ROBOT_PASSWORD`, `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY`, `VAPID_SUBJECT` and `CRON_SECRET` from its environment. None of them are in this repository.

Every API response carries an `x-dueline-api` header with a hash of the server's sources, and `npm run build:api` prints the hash your working tree would deploy, so you can check what production is running:

```bash
curl -s -D - -o /dev/null https://dueline-api.vercel.app/api/tick | grep -i x-dueline-api
```

</details>

## Privacy and security

- Every document lives under its owner's account, and the Firestore rules let no one else read it.
- Dueline stores no card numbers, bank credentials or UPI PINs, only what you type, like "HDFC ••4821".
- Pushes carry only what the notification shows.
- Export gives you everything as JSON; deleting your account removes every record, then the login.


## Licence

Copyright © 2026 Gaurav Kumar, [The Algothrim](https://thealgothrim.com). All rights reserved.

The code is public to read and learn from. It is not licensed for reuse.

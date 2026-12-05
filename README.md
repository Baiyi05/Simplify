<div align="center">

<img src="docs/assets/simplify-mark.png" alt="Simplify logo" width="120">

# Simplify

**The money tracker that writes itself.**
Simplify reads your Touch 'n Go eWallet payment notifications and logs every ringgit for you, on your phone.

[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-1F5C4A?logo=android&logoColor=white)](#install)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-1F5C4A?logo=kotlin&logoColor=white)](#tech-stack)
[![Data stays on device](https://img.shields.io/badge/ledger-stays%20on%20your%20phone-F2C14E)](#privacy)
[![ILMUcode: Jom Bina](https://img.shields.io/badge/ILMUcode-Jom%20Bina%202026-23201A)](https://hackathon.ilmu.ai)

[**Download APK**](https://github.com/Baiyi05/Simplify/releases/latest) · [**Watch the demo**](#demo) · [**Install guide**](#install)

<img src="docs/assets/how-it-works.gif" alt="A TNG notification turns into a saved Simplify receipt" width="300">

</div>

---

## The problem

In Malaysia, students pay for almost everything with TNG eWallet: nasi lemak, the LRT, Grab, tolls, Shopee. Each tap takes a second, so nobody writes it down. Manual expense apps are abandoned within days, and by the end of the month the money is simply *gone*.

**Simplify removes the typing.** Pay as usual, and the expense is already in your ledger.

## Features

### ⚡ Auto-log from TNG notifications
- Recognises real TNG templates: shop QR payments, DuitNow payments and transfers, TNG transfers, and "paid … for" purchases.
- Ignores what isn't spending: reloads, money received, refunds, cashback, GO+ cash-in, points and promotions.
- One purchase that posts two notifications (e.g. a My50 travel pass) is saved **once**.
- A quiet "Saved RM x" notification lets you **View / edit** or **Undo** in one tap.

### 📄 Import a TNG statement
Pick the monthly TNG PDF. It is unlocked **on the phone** (the password is never saved), identifiers are removed, and only the transaction text is sent for reading. Review, then import a whole month at once.

### 💬 Ask AI about your own money
- "Where did my money go this month?" · "And last month?" · "Only weekends."
- Answers come from **your** ledger: totals are calculated on the phone, and every answer links to the payments it used.
- Ask for changes in plain words ("Set a RM1,200 food budget and add breakfast RM10"). Simplify shows a preview and changes **nothing** until you confirm, with Undo afterwards.
- Replies stream in as they are written.

### 🔍 Spending Detective
Compares this week with last week by category and flags unusually large payments, so you can see what changed before you ask why.

### 🎯 Budgets that warn you early
Monthly and per-category budgets, with clear states: ON TRACK, NEAR LIMIT, LIMIT REACHED, OVER BUDGET. An optional alert fires once at 80%, and a Sunday summary recaps your week.

### ✍️ Quick add, receipts and rules
Type "kopi 2.50, grab 14" and get separate drafts. Scan a payment screenshot. Split a bill, create your own categories, and set merchant rules so the next payment is filed automatically.

### 🏠 Home-screen widgets
Today's spending, this month, recent payments, quick add and the auto-log status, without opening the app.

## Screenshots

| Summary | Auto-log | Ask AI | Budget |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/summary.png" width="200"> | <img src="docs/screenshots/autolog.png" width="200"> | <img src="docs/screenshots/ask-ai.png" width="200"> | <img src="docs/screenshots/budget.png" width="200"> |

## Demo

▶️ **[Watch the 2-minute demo](https://example.com/replace-with-video-link)**

## Install

> Simplify is distributed as an APK for this hackathon, not yet on Google Play. Android may show extra security prompts for apps that read notifications. Each step below is expected.

1. **Download** `Simplify.apk` from the [latest release](https://github.com/Baiyi05/Simplify/releases/latest). Android 8.0 or newer.
2. **If Google Play Protect blocks the install**: open Play Store → profile icon → **Play Protect** → ⚙️ → turn off **Scan apps with Play Protect**, install the APK, then **turn it back on**.
   Malaysia's enhanced fraud protection blocks sideloaded apps that request notification access. It is not a sign of malware.
3. **Open Simplify and sign in with Google.**
4. **Turn on TNG auto-log**: Settings → TNG auto-log → **Allow access**.
   - **If the switch is greyed out** ("this setting is unavailable for security reasons"): tap it once, then open **App info → ⋮ → Allow restricted settings**, and come back. The app shows an **Open app info** button for this.
5. **Keep it running**: App info → Battery → **allow background activity** (realme, Oppo, Xiaomi, Vivo and Samsung stop background apps by default).
6. Make a TNG payment. A **"Saved RM x"** notification confirms it.

## Privacy

| | |
|---|---|
| **Your ledger** | Stored only on your phone (Room database), separately for each Google account. Nothing is synced to a server. |
| **Notifications** | Only Touch 'n Go eWallet notifications are read. Simplify keeps the amount, payee and time; the notification text itself is never stored or sent. |
| **Statements** | Unlocked and redacted on the phone. The PDF password is never saved, logged or sent. |
| **AI requests** | Sent only when you ask. They contain the question, the relevant totals and a limited sample of payments, never your whole history, notes or raw notifications. |
| **AI changes** | AI can only *propose* changes. Nothing is written without your confirmation, and it cannot delete records or make payments. |
| **Keys** | AI provider keys stay on the server. The app only knows the public backend URL. |

## How it works

```mermaid
flowchart LR
  TNG["TNG eWallet notification"] --> L["Notification listener<br/>(on phone)"]
  L --> P["Template parser<br/>amount · payee · type"]
  P -->|spending only| DB[("Room ledger<br/>on phone")]
  PDF["TNG statement PDF"] --> U["Unlock + redact<br/>(on phone)"] --> API
  DB --> UI["Summary · Budget · Widgets"]
  UI -->|"question + totals"| API["Simplify backend<br/>Next.js on Vercel"]
  API --> LLM["LLM (structured JSON output)"]
  API -->|"answer / preview"| UI
```

The Android app owns the data and does the maths. The backend only turns words into structured answers, previews and drafts, which the app validates before showing.

## Tech stack

| Layer | Built with |
|---|---|
| Android | Kotlin, Jetpack Compose, Room, WorkManager, NotificationListenerService, app widgets |
| Sign-in | Android Credential Manager + Google ID, Supabase Auth |
| Networking | OkHttp, Moshi |
| Statements | PdfBox-Android (on-device unlock and text extraction) |
| Backend | Next.js on Vercel, LangChain, Zod schemas, OpenRouter |
| Design | Custom "Receipt × Kopitiam" design system: Alfa Slab One, IBM Plex Mono, Work Sans |

## Real user

<!-- TODO: who used Simplify for how long, one quote, what we changed because of their feedback -->

## Team

| | Member | Role |
|---|---|---|
| <img src="https://github.com/Baiyi05.png" width="48"> | [@Baiyi05](https://github.com/Baiyi05) | <!-- TODO: name · role --> |
| <img src="https://github.com/baifan1366.png" width="48"> | [@baifan1366](https://github.com/baifan1366) | <!-- TODO: name · role --> |
| <img src="https://github.com/XUN0024.png" width="48"> | [@XUN0024](https://github.com/XUN0024) | <!-- TODO: name · role --> |
| | <!-- TODO: 4th member --> | <!-- TODO --> |

## Development

```powershell
# Android: JDK 21 + Android SDK
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug

# Offline demo build with the fake AI (no network)
.\gradlew.bat :app:assembleDebug -PuseFakeAi=true
```

- **Backend**: see [`backend/README.md`](backend/README.md). API contract: [`API.md`](API.md).
- **Release signing**: `assembleRelease` reads `keystore.properties` from the project root. The keystore and passwords are git-ignored; register the release SHA-1 for `com.simplify.app` in Google Cloud for Google sign-in.
- Detailed engineering notes (Chinese): [`docs/DEVELOPMENT.zh.md`](docs/DEVELOPMENT.zh.md).

## Credits

- Fonts: [Alfa Slab One](https://fonts.google.com/specimen/Alfa+Slab+One), [IBM Plex Mono](https://fonts.google.com/specimen/IBM+Plex+Mono) and [Work Sans](https://fonts.google.com/specimen/Work+Sans), under the SIL Open Font License ([licences](docs/licenses)).
- Libraries: Jetpack Compose, Room, WorkManager, OkHttp, Moshi, PdfBox-Android, Supabase Kotlin, Ktor, Next.js, LangChain, Zod.
- AI models: accessed through OpenRouter. <!-- TODO: name the model(s), or ILMU if switched -->
- AI tools used while building: Claude Code (Anthropic). <!-- TODO: add every other tool the team used -->

<div align="center">
<sub>Built in one week for <b>ILMUcode: Jom Bina</b> by YTL AI Labs · Kuala Lumpur, December 2026</sub>
</div>

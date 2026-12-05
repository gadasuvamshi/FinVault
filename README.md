# FinVault — your private, offline money tracker

A personal Android app that tracks everything you spend and owe — **completely offline**. It reads your bank / UPI transaction SMS (PhonePe, Google Pay, bank apps, etc.), lets you log anything manually, tracks your rent / EMIs / loans with reminders, and suggests a monthly budget from your own spending.

It is built for one person: you. Nothing ever leaves your phone.

---

## Why it's secure

| Concern | How FinVault handles it |
| --- | --- |
| **Data leaking to the internet** | The app **does not request the `INTERNET` permission**. Android's kernel blocks every network socket — the app *physically cannot* send data anywhere. This is stronger and more verifiable than "turning data off". |
| **Other apps reading your data** | The database lives in the app's private sandbox (`/data/data/com.finvault.app/`). Android blocks every other app from reading it. |
| **Someone copying the raw file** | The whole database is **encrypted on disk with SQLCipher (AES-256)**. The key is random, generated on first run, and kept in Android's hardware-backed **Keystore** via `EncryptedSharedPreferences`. A copied file is unreadable noise. |
| **Cloud / USB backups exposing it** | Auto-backup and device-transfer are **disabled** for the app's data. |
| **Someone opening the app on your phone** | Optional **PIN + fingerprint lock**. The app re-locks every time it goes to the background. |
| **Moving data to a new phone** | The *only* way data leaves the app: an **export you trigger**, written as a single `.fvault` file encrypted with a **backup password you choose** (AES-256-GCM, PBKDF2 210k iterations). Without that password the file cannot be opened. You move the file yourself (USB/SD); nothing is uploaded. |

> In short: data can **only** leave FinVault as a file *you* create and *you* can unlock.

---

## Features

- **Automatic transaction capture** from bank/UPI SMS (debits + credits), with auto-categorisation.
- **Manual entry** for cash or anything not captured.
- **Dashboard** — spent vs received, net saved, and a category breakdown for any month.
- **Bills & commitments** — rent, EMIs, loans, subscriptions with due dates, status, and "mark paid".
- **Local reminders** — a notification before each bill is due (no network used).
- **Budgets** — set monthly limits, see live progress, and get **suggestions based on your last 3 months**.
- **Encrypted backup & restore** — password-protected, portable to a new phone.
- **App lock** — PIN + optional fingerprint.

---

## Get the installable APK

You do **not** need Android Studio. GitHub builds the APK for you.

### Option A — from a build run
1. Push this project to your GitHub repo (see below).
2. Open the repo → **Actions** tab → the latest **Build APK** run.
3. Download the **`FinVault-debug-apk`** artifact (a zip containing `app-debug.apk`).

### Option B — from a Release (recommended)
1. Create a tag, e.g. `v1.0.0`, and push it:
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```
2. The workflow attaches `app-debug.apk` to a **GitHub Release**. Download it from the **Releases** page on your phone directly.

---

## Install on your phone

1. Copy `app-debug.apk` to your phone (or download it from your repo's Releases page in your phone's browser).
2. Tap it. Android will ask to **allow installing unknown apps** for your browser/file manager — allow it.
3. Install, then open **FinVault**.

## First-run setup (2 minutes)

1. Go to the **Settings** tab.
2. **App lock** → turn on and set a PIN. Enable fingerprint if you want.
3. **Transaction capture** → "Import last 120 days of SMS" → grant SMS permission. Your past transactions appear.
4. **Allow reminder notifications** (Android 13+).
5. Go to **Bills** → add your rent, EMIs, loans, subscriptions.
6. Go to **Budget** → apply the suggestions or set your own limits.

From now on, new transaction SMS are logged automatically.

## Backup & restore (switching phones)

**Back up:** Settings → *Export encrypted backup* → set a **backup password** → choose where to save the `.fvault` file. Keep that file and password safe.

**Restore:** Install FinVault on the new phone → Settings → *Restore from backup* → pick the file → enter the same password. Everything comes back.

> If you forget the backup password, the file **cannot** be recovered — that's the point.

---

## Build locally (optional)

Requires JDK 17 and the Android SDK (via Android Studio).

```bash
# generate the Gradle wrapper once (CI uses Gradle 8.9 directly)
gradle wrapper --gradle-version 8.9
./gradlew :app:assembleDebug
# APK at: app/build/outputs/apk/debug/app-debug.apk
```

Or just open the folder in **Android Studio** and press Run.

---

## Project layout

```
app/src/main/java/com/finvault/app/
  data/            Room entities, DAOs, encrypted DB, repository, calculations
  sms/             SMS parser, live receiver, inbox importer
  security/        Keystore DB key, PIN (PBKDF2), biometric
  backup/          Password-encrypted export / import
  notifications/   WorkManager bill reminders
  ui/              Compose screens (Dashboard, Spends, Bills, Budget, Settings)
```

---

## Notes & limitations

- **Android only.** iOS does not allow any app to read SMS, so automatic capture isn't possible there.
- SMS formats vary by bank; the parser covers common Indian bank/UPI formats and is conservative (it skips OTPs and pending requests). Anything it misses, add manually — and the parser is easy to extend in `SmsParser.kt`.
- This is a **debug** APK (unsigned for the Play Store), which is exactly right for installing on your own phone.
- It is a personal tool, not a regulated financial product. Reminders are best-effort local notifications.

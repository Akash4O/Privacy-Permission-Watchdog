# Privacy & Permission Watchdog (Standalone Android App)

A standalone, root-free Android security console built with **Kotlin**, **Jetpack Compose (Material 3)**, **Shizuku**, **Room**, **EncryptedSharedPreferences**, and direct on-device **Gemini API** integration — **no external backend or PC server required**.

---

## Features
- **Background Sensor Detection:** Monitors `CAMERA`, `RECORD_AUDIO`, `FINE_LOCATION`, and `COARSE_LOCATION` via hardened, allowlisted Shizuku `dumpsys appops` calls.
- **Rogue Wake-Up Detection:** Combines `UsageStatsManager` with `dumpsys activity processes` to flag non-whitelisted apps staying active in the background past your threshold (default: 10 min).
- **Adaptive Polling:** Polls every **60 seconds** while the screen is on and slows down to **4 minutes** while the screen is off to save battery.
- **3-Tier Enforcement Engine:**
  - **Tier 1 (Log Only):** Record incidents silently to local Room DB.
  - **Tier 2 (Auto-Restrict & Notify):** Automatically sets `cmd appops set <pkg> <op> ignore` and `am set-standby-bucket <pkg> restricted`, with a one-tap **Undo / Whitelist** notification.
  - **Tier 3 (Require Approval — Default):** Queues alerts for review in the **Alerts** tab before enforcing restrictions.
- **In-App AI Security Advisor:** Analyzes incident metadata (`risk_level`, concise `explanation`, `recommendation`) and powers a Q&A chat using your own **Gemini API key** (stored AES-256 encrypted via `EncryptedSharedPreferences`), with an automatic **offline rule-based fallback** when no key is set or offline.
- **Hardened Security Model:**
  - `android:exported="false"` on `WatchdogService` and `ActionReceiver`.
  - No arbitrary shell execution — AIDL `UserService` only exposes 4 allowlisted operations using direct `ProcessBuilder` argument arrays (no `sh -c`).
  - Strict `^[a-zA-Z0-9._]+$` package validation and hardcoded system blocklist (`android`, `com.android.*`, `com.google.android.gms`, `moe.shizuku.privileged.api`, default launcher, dialer, SMS, and Watchdog itself).
  - Minimal metadata only — never reads or stores notification text, messages, or screen content.
  - Cleartext traffic disabled (`android:usesCleartextTraffic="false"`).

---

## 1. Download the APK via GitHub Actions

1. Push this repository to `main`:
   ```bash
   git add .
   git commit -m "Build standalone Privacy & Permission Watchdog Android app"
   git push origin main
   ```
2. Open the **Actions** tab in GitHub and select the **Build Android Debug APK** run (or click **Run workflow** manually).
3. Download the **`PrivacyWatchdog-debug-apk`** artifact, extract it, and install `app-debug.apk` on your Android 10–14 device.

---

## 2. Set Up Shizuku via Wireless Debugging (No Root)

1. Install **Shizuku** (Play Store or GitHub releases).
2. Enable **Developer Options** (`Settings → About Phone → tap Build Number 7 times`).
3. Turn on **Wireless Debugging** inside Developer Options.
   - *HyperOS / MIUI users:* also enable **USB Debugging (Security settings)** and set Battery Saver to **No restrictions** for Privacy Watchdog.
4. Open **Shizuku → Pairing → Pair with pairing code**, and enter the 6-digit code shown in Android's Wireless Debugging screen.
5. Tap **Start** in Shizuku until it shows *"Shizuku is running"*.
6. Open **Privacy Watchdog**:
   - Tap **Authorize Shizuku** in the in-app setup guide card.
   - Tap **Grant** on **Enable Usage Access**.
   - Toggle the protection switch ON.

---

## 3. Get a Free Gemini API Key (Optional)

The app works completely offline using its deterministic rule engine, or you can unlock AI explanations and chat:

1. Go to [Google AI Studio](https://aistudio.google.com/apikey) and sign in.
2. Click **Create API key** (free tier works with `gemini-2.5-flash`).
3. Open **Privacy Watchdog → Settings → Gemini AI Configuration**.
4. Paste your key, tap **Save Key** (encrypted in `EncryptedSharedPreferences`), and tap **Test Connection**.

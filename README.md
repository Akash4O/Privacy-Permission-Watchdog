# Privacy & Permission Watchdog

A **100% standalone**, Play-Store-safe Android privacy app built with **Kotlin** and **Jetpack Compose (Material 3)** — **no Shizuku, no Accessibility Service, no root, no PC setup, and no required API key**.

---

## What It Does
- **Zero-Friction 3-Step Onboarding:** Friendly first-launch welcome flow with one-tap **Allow Usage Access**, **Allow Notifications** (live green checkmarks), optional **Disable Battery Optimization**, and **Start Protecting**.
- **Background & Permission Monitoring:** Uses standard Android APIs (`UsageStatsManager` + `PackageManager`) to spot apps waking up while your screen is off, staying active too long, or holding risky permissions (`Camera`, `Microphone`, `Location`, `Always-On Location`).
- **Simple 2-Tier Alert Policy:**
  - **Silent Log:** Quietly records activity and risk levels on your phone.
  - **Smart Alert & 1-Tap Action (Default):** Sends a plain-English alert with a **1-Tap "Manage App"** button opening the app's Android Settings page so you can Force Stop or revoke permissions immediately.
- **Offline-First Intelligence:** Works 100% out of the box using a built-in deterministic rule engine. Power users can optionally add a **Gemini API key** (stored AES-256 encrypted via `EncryptedSharedPreferences`) under **Settings → Advanced: AI Security Advisor (Optional)**.
- **Battery & Privacy Guardrails:** Adaptive checking (60s screen-on / 4 min screen-off), 15-minute duplicate cooldown, automatic 30-day history cleanup, hardcoded system blocklist, `android:usesCleartextTraffic="false"`, and zero message/notification reading.

---

## Download & Install
1. Push to `main` on GitHub and open the **Actions** tab.
2. Select the latest green **Build Android Debug APK** run (or click **Run workflow** manually).
3. Download **`PrivacyWatchdog-debug-apk`**, unzip it, and install **`app-debug.apk`** on Android 10–14.
4. Launch the app and follow the 3-step setup flow — you'll land straight on the Dashboard with protection active.

---

## Optional: Connect Gemini AI
1. Get a free API key from [Google AI Studio](https://aistudio.google.com/apikey).
2. Open **Privacy Watchdog → Settings → Advanced: AI Security Advisor (Optional)**.
3. Paste your key (default model: `gemini-3.5-flash-lite`), tap **Save Key**, and tap **Test Connection**.

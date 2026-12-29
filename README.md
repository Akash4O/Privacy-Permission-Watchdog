# Privacy & Permission Watchdog (100% Standalone Android App)

A **100% standalone**, root-free Android security console built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room**, **EncryptedSharedPreferences**, and direct **Gemini API** integration — **no Shizuku, no AIDL, no ADB, no Wireless Debugging, no PC, and no external server required**.

---

## Key Features
- **Background & Screen-Off Activity Monitoring (`UsageStatsManager`):** Detects non-whitelisted user apps running or waking up unexpectedly while the screen is off or past your configured duration threshold.
- **High-Risk Permission Audit (`PackageManager`):** Scans installed non-system apps for granted dangerous permissions (`CAMERA`, `RECORD_AUDIO`, `ACCESS_FINE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`) and flags unusual or background-capable combinations.
- **Adaptive Polling:** Persistent foreground service (`android:exported="false"`) polls every **60 seconds** when the screen is on and slows down to **4 minutes** when the screen is off to save battery.
- **3-Tier Standalone Enforcement Policy:**
  - **Tier 1 · Log Only:** Record incidents to Room DB and run Gemini AI risk scoring (or offline rules).
  - **Tier 2 · Auto-Stop (Optional Accessibility Helper):** Uses a hardened `WatchdogAccessibilityService` scoped **strictly** to `com.android.settings` to open App Info and tap **Force Stop → OK**, then navigates back and posts a notification with a **Whitelist** action. Gracefully falls back to Tier 3 if Accessibility is disabled.
  - **Tier 3 · Alert & 1-Tap Action (Default):** Flags incidents as `PENDING_APPROVAL` and posts a notification with a **1-Tap "Open App Settings"** button (`ACTION_APPLICATION_DETAILS_SETTINGS`).
- **In-App AI Security Advisor:** Analyzes minimal incident metadata and powers a Q&A chat using your own **Gemini API key** (stored AES-256 encrypted in `EncryptedSharedPreferences`), with an automatic **offline rule-based fallback**.
- **Privacy & Safety Guardrails:**
  - Hardcoded system blocklist (`android`, `com.android.*`, `com.google.android.gms`, default launcher, dialer, SMS, and Watchdog itself).
  - 15-minute cooldown deduplication per `(package_name, sensor_type)` and automatic 30-day Room DB cleanup on service startup.
  - `android:usesCleartextTraffic="false"` and minimal metadata only (never reads notification text, messages, or other apps' screen content).

---

## 1. Download & Install the APK
1. Push to `main` on GitHub and open the **Actions** tab.
2. Select the latest green **Build Android Debug APK** run (or trigger **Run workflow** manually).
3. Download **`PrivacyWatchdog-debug-apk`**, unzip it, and install **`app-debug.apk`** on your Android 10–14 device.

---

## 2. Quick On-Device Setup
Open **Privacy Watchdog → Dashboard** and use the **Permissions Health** card:
1. **Usage Access → Grant** (required to detect background & screen-off activity).
2. **Notifications → Enable** (required for 1-tap Open App Settings alerts).
3. **Battery Unrestricted → Exempt** (keeps OEMs like HyperOS/MIUI/OneUI from killing the monitor).
4. *(Optional)* **Accessibility Auto-Stop → Enable** if you want Tier 2 automatic Force Stop.
   - *Android 13/14 sideload note:* if the Accessibility toggle says *"Restricted setting"*, open Android **Settings → Apps → Privacy Watchdog → ⋮ menu → Allow restricted settings**, then enable Accessibility.
5. Toggle the **Protection** switch **ON** and tap **Scan & Audit**.

---

## 3. (Optional) Add a Free Gemini API Key
1. Open [Google AI Studio](https://aistudio.google.com/apikey) and click **Create API key**.
2. In **Privacy Watchdog → Settings → Gemini AI Configuration**, paste the key (default model: `gemini-2.5-flash`), tap **Save Key**, and tap **Test Connection**.
3. Without a key, the app runs seamlessly using its built-in offline rule engine.

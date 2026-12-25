# Goldlist — Minimalist E-Ink App

A free, open-source, distraction-free app for the **Goldlist Method** of language learning, built in Kotlin & Compose Multiplatform for **Android** (designed for e-ink phones/tablets like the Bigme HiBreak Pro & Boox, works great on regular phones too) and **Windows Desktop**.
<img width="1500" height="2000" alt="GL_photo" src="https://github.com/user-attachments/assets/58a3eb0a-7d62-49d9-8476-6e44ec68188a" />

---

## Features

- **True E-Ink UI**: Pure black-and-white high-contrast design, crisp borders, zero animations or ripple effects, and generous tap targets.
- **Classic Goldlist Method, Customizable**:
  - Default **5 sentences per headlist** (customizable 1–50), **14-day rest period**, **6 distillations**, max 1 headlist per day.
  - Shows example sentences in your native language during distillation; if you don't know it yet, you **retype the full sentence in your target language** to carry it to the next round.
  - Per-day slice tracking: changing your default list size later never alters earlier days' progress.
- **Visual Pacman Progress Calendar**:
  - Each day shows a rounded square whose black-and-white slices represent how many words from that day's original list you have learned (with dotted integer dividers), plus the number of completed distillations (`0`–`6`) in the center.
  - ISO week numbers on the left, compact dynamic history that scrolls independently inside the home card, and a calm 3-state daily status (*All done*, *Today only*, *Catch-up too*).
- **Real-Life Rhythm**:
  - Configure your **study weekdays** (e.g., Mon–Fri; off-days never count as missed).
  - **Missed-day catch-up** with backdated list names and automatic rhythm resync, **plan ahead** for trips, and **manual/auto-pause** that shifts resting lists forward on resume.
- **Word-Catching Notepad**:
  - Jot down words you encounter during the day (or share text directly into Goldlist via Android's **Share** menu).
  - Next morning, tap any queued `☐` word inside the headlist editor to stage it for manual entry or AI sentence generation, then check it off as `✓`.
- **Optional AI Sentence Assistant (BYOK — Gemini)**:
  - Bring your own Google AI Studio API key (stored **only locally** on your device).
  - Give a word or partial phrase and get 8 concise example sentences (max 12 words): 3 general + 5 inspired by your custom **interests** list. Supports both Flash-Lite and Pro tiers.
- **Optional Cross-Device Sync (Private GitHub Gist)**:
  - Sync your notebooks, lists, notepad, and interests between phone and laptop using your own private GitHub Gist — no third-party server, no account with us.
- **3 Interface Languages**: English, Nederlands, Deutsch.

---

## Privacy, Permissions & Security

- **100% Free & Open Source** (MIT License) — no ads, no tracking, no analytics, no proprietary backend.
- **Minimal Android Permission**: Only `android.permission.INTERNET` is requested, and network calls are made **only** when you explicitly configure Gemini AI or GitHub Gist Sync. The app works completely offline without either.
- **Local-Only Secrets**: Your Gemini API key and GitHub token are stored strictly on-device and are explicitly stripped before any cloud sync.
- **Verifiable Releases**: Official APKs and Windows builds on the [Releases](https://github.com/asrono/Goldlist/releases) page are built directly from this public source code by **GitHub Actions**, accompanied by `SHA256SUMS.txt` and GitHub Build Provenance Attestations.
- **Note on Windows SmartScreen**: The Windows ZIP is unsigned (code-signing certificates cost hundreds of dollars/year), so Windows Defender SmartScreen will show an *"Unknown publisher"* prompt on first launch. You can verify the checksum, inspect the source code, or build it yourself in one command below.

---

## Download & Install

Grab the latest build from the **[GitHub Releases](https://github.com/asrono/Goldlist/releases)** page:

- **Android (8.0+ / API 26+)**: Download `Goldlist-Android-v*.apk` and open it on your device (or track updates automatically with [Obtainium](https://github.com/ImranR98/Obtainium)).
- **Windows (x64)**: Download `Goldlist-Windows-x64-v*.zip`, unzip it, and run `Goldlist.exe` (Java is bundled — nothing else to install).

---

## Build from Source

Requires **JDK 17** and **Gradle 8.11.1** (plus Android SDK 35 for the Android APK).

```bash
# Run unit tests
gradle :shared:desktopTest

# Build Android debug APK
gradle :app:assembleDebug

# Run Desktop app (Windows / Linux / macOS)
gradle :desktop:run
```

On Windows, you can also bootstrap a fully local portable toolchain inside `.toolchain/` with:

```powershell
powershell -ExecutionPolicy Bypass -File download_toolchain.ps1
powershell -ExecutionPolicy Bypass -File build_all.ps1
```

---

<details>
<summary><strong>Maintainer Guide: Publishing a New GitHub Release</strong></summary>

1. **(Recommended, one-time) Create a permanent Android release keystore** so users can upgrade cleanly between versions without uninstalling:
   ```bash
   keytool -genkeypair -v -keystore goldlist-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias goldlist
   ```
   Base64-encode the `.jks` file (never commit it!) and add these 4 repository secrets under **Settings → Secrets and variables → Actions**:
   - `ANDROID_KEYSTORE_BASE64`
   - `ANDROID_KEYSTORE_PASSWORD`
   - `ANDROID_KEY_ALIAS` (`goldlist`)
   - `ANDROID_KEY_PASSWORD`
2. Bump `versionCode` / `versionName` in `app/build.gradle.kts` and `packageVersion` in `desktop/build.gradle.kts`.
3. Tag and push:
   ```bash
   git tag v1.0.0
   git push origin main --tags
   ```
   GitHub Actions will automatically run all tests, build both the signed Android APK and self-contained Windows ZIP, attach SHA-256 checksums + provenance attestations, and publish the GitHub Release.

</details>

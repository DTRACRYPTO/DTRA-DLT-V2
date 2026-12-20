# Installing DTRA Quantum

**Supported Platform:** **Android 7.0 or newer (`minSdk 24`, `targetSdk 37`)**  
**Current Version:** `v35.0` (build `35`) • **Package ID:** `com.aistudio.dtraquantum.vqxkzm`

> **Platform note:** DTRA Quantum is currently an **Android-only** app. There are no native iOS, Windows, macOS, or Linux desktop installers yet. The Windows and Linux/macOS build scripts in this repo compile the Android APK from your computer.

---

## Option 1: Install the Signed Release APK (Recommended)

1. Open the repository's **Releases** page on GitHub and select the latest release (for example, `v35.0`).
2. Download these files:
   - `DTRA-Quantum-v35.0-release.apk` (the Android installer)
   - `SHA256SUMS.txt` *(optional, to verify the file was not altered)*
3. *(Optional)* Verify the APK checksum before installing:
   - **Linux / macOS:**
     ```bash
     sha256sum -c SHA256SUMS.txt
     ```
   - **Windows (PowerShell):**
     ```powershell
     Get-FileHash .\DTRA-Quantum-v35.0-release.apk -Algorithm SHA256
     ```
     Compare the printed hash with the matching line in `SHA256SUMS.txt`.
4. Transfer the APK to your Android phone (or download it directly on the phone).
5. Tap the `.apk` file in your **Files** or **Downloads** app.
6. If Android asks, tap **Settings** and allow **Install unknown apps** for your browser or file manager, then return and tap **Install**.
7. Open **DTRA Quantum**.

---

## Option 2: Install Using ADB (USB Debugging)

If you have Android Platform Tools installed on your computer and USB debugging enabled on your phone:

```bash
adb install -r DTRA-Quantum-v35.0-release.apk
```

---

## Option 3: Build from Source

Use this option if you want to inspect the code and compile the Android APK yourself.

### Requirements
- **JDK 21** (recommended)
- **Android SDK** (`compileSdk 37`, `ANDROID_HOME` or `ANDROID_SDK_ROOT` set)

### Debug APK (for testing)
- **Linux / macOS:**
  ```bash
  ./build-android.sh
  ```
  Output: `.build-outputs/app-debug.apk`
- **Windows:**
  ```bat
  build-windows.bat
  ```
  Output: `.build-outputs\app-debug.apk`

### Signed Release APK & Google Play AAB
You need your own upload keystore (`.jks`) containing key alias **`upload`** (`app/build.gradle.kts`). Never commit `.jks` or `.keystore` files to Git.

- **Linux / macOS:**
  ```bash
  export KEYSTORE_PATH=/path/to/my-upload-key.jks
  export STORE_PASSWORD="your-store-password"
  export KEY_PASSWORD="your-key-password"
  ./build-android.sh release
  ```
  Outputs (in `.build-outputs/`): `DTRA-Quantum-v35.0-release.apk`, `DTRA-Quantum-v35.0-release.aab`, and `SHA256SUMS.txt`.

- **Windows (Command Prompt):**
  ```bat
  set KEYSTORE_PATH=C:\path\to\my-upload-key.jks
  set STORE_PASSWORD=your-store-password
  set KEY_PASSWORD=your-key-password
  build-windows.bat release
  ```
  Outputs (in `.build-outputs\`): `app-release.apk`, `app-release.aab`, and `SHA256SUMS.txt`.

---

## First-Time Setup & Privacy Tips

- **Back up your Identity Vault:** Open the Identity/Vault screen and export an **encrypted backup** with a strong passphrase. Store it safely offline.
- **Optional Tor / I2P routing:** For onion/I2P peer traffic, install **Orbot** (`127.0.0.1:9050`) or **I2P** (`127.0.0.1:4447`). If neither proxy is running, the app shows `NO PROXY` honestly while LAN/clear-net TCP sync continues to work.
- **Camera permission:** Camera access is optional and only requested when scanning a QR code.

---

## Troubleshooting

- **"App not installed as package conflicts with an existing package":**  
  A **debug** APK and a **signed release** APK use different signatures, so Android cannot install one directly over the other. Back up your Identity Vault first, uninstall the old build, then install the new signed release APK.
- **"App not installed" / insufficient storage:**  
  Make sure you have at least 100 MB free and are running **Android 7.0 (API 24)** or newer.
- **Cannot find the signed APK on GitHub Releases:**  
  Signed releases are published automatically when the maintainer pushes a `v*` tag with the signing secrets configured in GitHub Actions. See the section below.

---

## For Maintainers: Publishing a New Release

1. Add these three **Repository Secrets** in GitHub (**Settings → Secrets and variables → Actions**), matching `keyAlias = "upload"` in `app/build.gradle.kts`:
   - `KEYSTORE_BASE64` — base64-encoded `my-upload-key.jks`
   - `STORE_PASSWORD` — keystore password
   - `KEY_PASSWORD` — key password
2. Bump `versionCode` and `versionName` in `app/build.gradle.kts` and commit.
3. Push a matching tag:
   ```bash
   git tag v35.0
   git push origin v35.0
   ```
GitHub Actions (`.github/workflows/build.yml`) will run unit tests, Android Lint, build the R8-minified signed **APK** and **AAB**, generate `SHA256SUMS.txt`, upload the R8 mapping file as a separate workflow artifact, and publish the release to **GitHub Releases**.

---

## Launching the Website on Netlify

The static dark-web-themed website lives in `netlify-site/` and is pre-configured by `netlify.toml` at the repository root:

1. **Git Deploy:** Connect this repository in **Netlify** — it automatically reads `netlify.toml` (`publish = "netlify-site"`) and publishes the download portal, install guide, docs, and `/api/v1/prices` JSON endpoint.
2. **Instant Drag-and-Drop:** Upload the `netlify-site/` folder directly to **Netlify Drop** (`_headers` and `_redirects` are bundled inside `netlify-site/`).
3. **Bind Your GitHub Release Links:** Edit `DEFAULT_GITHUB_REPO` in `netlify-site/app.js` (or enter `owner/repo` in the page's mirror bar) so the **Download APK** buttons point directly to your GitHub Releases.


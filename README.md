# Eaz GDrive (Android Kotlin)

A lightweight native Android app (Kotlin + Jetpack Compose) styled with the **Paper & Ink / Flat Carbon** design system that captures photos or picks existing photos/PDFs and uploads them directly to **Google Drive**, using a **decoupled XML configuration** (`storage_config.xml`) in Settings to control folder hierarchy and file naming.

## Features
- **Take Photo**: Uses your phone's camera and automatically saves & uploads as `.jpg` or converts to a clean A4 `.pdf`.
- **Upload File**: Picks any existing photo or `.pdf` from your device and uploads it with automatic naming.
- **Google Drive API v3**: Automatically finds or creates your `gate` folder and date subfolders (e.g., `gate/2026-12-22/`).
- **Decoupled XML Organization (`storage_config.xml`)**:
  - Edit directly inside the app with live path preview and validation.
  - Import or export `storage_config.xml` to edit on any device.
  - Switch between presets (`gate/YYYY-MM-DD`, `gate/YYYY/MM/DD`, `gate/YYYY-MM-DD/type`) or write your own.

## Default `storage_config.xml`
```xml
<?xml version="1.0" encoding="UTF-8"?>
<storage-config version="1">
    <root-folder>gate</root-folder>
    <folder-levels>
        <level>{yyyy}-{MM}-{dd}</level>
    </folder-levels>
    <file-naming>
        <photo-pattern>IMG_{yyyy}{MM}{dd}_{HH}{mm}{ss}_{seq}</photo-pattern>
        <pdf-pattern>DOC_{yyyy}{MM}{dd}_{HH}{mm}{ss}_{seq}</pdf-pattern>
        <sequence-digits>3</sequence-digits>
    </file-naming>
    <conflict-strategy>increment</conflict-strategy>
    <camera-output-format>jpg</camera-output-format>
</storage-config>
```

### Supported Placeholders
- `{yyyy}`, `{MM}`, `{dd}` — Date
- `{HH}`, `{mm}`, `{ss}` — Time (24h)
- `{type}` — `photo` or `pdf`
- `{ext}` — `jpg` or `pdf`
- `{seq}` — Zero-padded auto-incrementing number in the target folder

## One-Time Google Cloud Setup (Required for Google Drive Sign-In)
1. Open [Google Cloud Console](https://console.cloud.google.com/) and create/select a project.
2. Enable the **Google Drive API** under **APIs & Services → Library**.
3. Configure the **OAuth consent screen** (External → add your Google email as a Test User, and add scope `https://www.googleapis.com/auth/drive`).
4. Go to **APIs & Services → Credentials → Create Credentials → OAuth client ID**:
   - Application type: **Android**
   - Package name: `com.eaz.gatedrive`
   - SHA-1 certificate fingerprint: run `./gradlew signingReport` (or `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android`) and paste the debug SHA-1.

## Build APK
```bash
./gradlew testDebugUnitTest assembleDebug
```
The built APK is generated at:
`app/build/outputs/apk/debug/app-debug.apk`

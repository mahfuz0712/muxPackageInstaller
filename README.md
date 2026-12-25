# MUX Package Installer

A lightweight Android APK inspection and installation app with a JARVIS-inspired cyan HUD.

- Version: 1.0.0
- Package: com.mux.packageinstaller
- Languages: Kotlin + C++
- Minimum Android: 7.0 (API 24)
- Maximum target range: Android 17 (API 37)

## Features

- Floating responsive installer window for landscape and portrait; never fullscreen.
- APK name, package ID, version, icon, minimum SDK, target SDK and file size.
- Basic device API compatibility check.
- Native C++ ZIP signature sanity check.
- Detects already-installed packages and switches the primary action to UPDATE.\n- Shows APK staging progress and Android installation result.\n- Offers OPEN and DONE actions after a successful install.\n- Custom cyan HUD launcher icon and glowing responsive portrait/landscape interface.\n- Installation through Android PackageInstaller sessions.
- No third-party UI toolkit and no network permission.

## Security

The native check only validates the APK ZIP container signature. It is not an antivirus scanner and cannot determine whether an APK contains malware. The interface reports this honestly as NO SCANNER AVAILABLE. Android may show its own confirmation or security UI; this app does not bypass platform protections.

## Build

Open in Android Studio or run gradle assembleDebug / gradle assembleRelease.

GitHub Actions supports manual builds from Actions → Build Android APK → Run workflow. Choose debug or release; the APK is uploaded as an artifact.

The project targets API 37 for Android 17 while retaining API 24 (Android 7.0) as its minimum. Vendor-modified Android builds still require device testing.

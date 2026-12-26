# MUX Package Installer

A lightweight Android APK inspection and installation app with a JARVIS-inspired cyan HUD.

- Version: 1.1.0
- Package: com.mux.packageinstaller
- Languages: Kotlin + C++
- Minimum Android: 7.0 (API 24)
- Maximum target range: Android 17 (API 37)

## Features

- Floating MUX HUD window for landscape and portrait.
- APK name, package ID, version, icon, minimum and target Android, size.
- Device check: Android version, CPU ABI, target SDK.
- Update, reinstall, downgrade and signature mismatch detection.
- Honest install states: preparing, awaiting confirmation, installing, result.
- Android shows its own confirmation dialog; a normal app cannot remove it.
- APK bundles and split APKs are rejected with a reason (not supported yet).
- No antivirus engine: the app always reports NOT SCANNED.

## Security

The native check only validates the APK ZIP container signature. It is not an antivirus scanner and cannot determine whether an APK contains malware. The interface reports this honestly as NOT SCANNED. Android may show its own confirmation or security UI; this app does not bypass platform protections.

## Build

Run `./gradlew assembleDebug` or `./gradlew testDebugUnitTest`.

GitHub Actions: Actions → Build Android APK → Run workflow, then choose debug or release.

### Signing

Add these repository secrets so that builds share one key and can update each other. Without them a release APK is unsigned and cannot be installed.

| Secret | Value |
| --- | --- |
| `MUX_KEYSTORE_BASE64` | the keystore file, Base64 encoded |
| `MUX_KEYSTORE_PASSWORD` | keystore password |
| `MUX_KEY_ALIAS` | key alias |
| `MUX_KEY_PASSWORD` | key password |

Never commit the keystore to this public repository.

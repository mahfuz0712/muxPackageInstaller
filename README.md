# MUX Package Installer

A lightweight Android APK inspection and installation app with a JARVIS-inspired cyan HUD.

- Version: 1.0.0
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
- APK SHA-256 fingerprint and signing certificate fingerprint.

## Inspection is not antivirus

MUX Package Installer does **not** include antivirus scanning or malware detection, to stay lightweight.

It inspects the package: ZIP structure, Android manifest, version and compatibility, signing certificate and SHA-256 fingerprint. These show what a file is and whether it matches what you expect. They do not show that it is safe, so install APKs only from sources you trust.

## Editions

One branch, two Gradle flavors with the same version:

| Edition | Flavor | Own code | Workflow |
| --- | --- | --- | --- |
| Standard | `standard` | `app/src/standard/` | Build Android APK |
| TB-X505X System | `tbx505x` | `app/src/tbx505x/`, [`system/`](system/README.md) | TB-X505X System Edition |

Everything else lives in `app/src/main/`.

## Build

Run `./gradlew assembleStandardDebug` or `./gradlew testStandardDebugUnitTest`. Replace `Standard` with `Tbx505x` for the system edition.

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

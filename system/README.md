# TB-X505X System Edition

The `tbx505x` build flavor: MUX Package Installer as a privileged system app for the Lenovo TB-X505X on Android 10.
**Not yet tested on the device.** Back up first: a wrong system change can stop the tablet from booting.

## Build

Actions → **TB-X505X System Edition** → Run workflow. The four signing secrets from the main README are needed.

## Files in the package

| File | Goes to |
| --- | --- |
| `MUXPackageInstaller.apk` | `/system/priv-app/MUXPackageInstaller/` |
| `privapp-permissions-com.mux.packageinstaller.xml` | `/system/etc/permissions/` |

- **Magisk zip:** install it from the Magisk app (needs root). To undo, remove the module. A factory reset removes it.
- **System tree zip:** copy into a custom system image or ROM build. Only this survives a factory reset.

Both files must be on the same partition. Without the allowlist, a device that enforces it may not boot.

## Behaviour

With `INSTALL_PACKAGES` granted, pressing INSTALL in the MUX window installs without the Android confirmation
screen and without the "unknown sources" setting. The stock installer stays on the device; Android may ask which
app should open an APK.

## Check after installing

    adb shell dumpsys package com.mux.packageinstaller | grep INSTALL_PACKAGES

It should show `granted=true`.

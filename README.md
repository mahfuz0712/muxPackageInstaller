# MUX Package Installer

**Know what you are installing before you install it.**

MUX Package Installer is a small Android app that opens an APK file, shows you what is inside it, and then installs it, all in one neon-cyan MUX window that works in portrait and landscape.

## What problem does it solve?

When you open an APK with Android's built-in installer, you usually see little more than a name and an **Install** button. It is hard to tell:

- Is this a new app, an update, or an older version?
- Will it even run on my device?
- Is it signed by the same developer as the app I already have?
- Is this exactly the file the developer published?

MUX Package Installer answers these before you press **Install**.

## When is it useful?

| You want to… | What the app shows you |
| --- | --- |
| Install an APK you downloaded | Name, package ID, version, icon and size |
| Update an app | Whether it is an update, a reinstall or a downgrade |
| Check that your device can run it | Minimum and target Android, processor type, supported or not |
| Spot a changed or repackaged app | A warning when the signer differs from your installed app |
| Verify a download | The SHA-256 fingerprint, to compare with the one the publisher gives |

## Important: this is not an antivirus

The app does **not** scan for viruses or malware. It describes a file; it cannot tell you the file is safe. Install APKs only from sources you trust.

## Requirements

- Android 7.0 or newer

## How to install

1. On your phone or tablet, open the [Releases page](https://github.com/mahfuz0712/muxPackageInstaller/releases/latest).
2. Download the `.apk` file.
3. Open the downloaded file.
4. If Android blocks it, tap **Settings** and allow installs from the app you opened it with (your browser or file manager).
5. Tap **Install**.

If Android says the app cannot be installed because it conflicts with an existing one, uninstall the old copy first and try again.

## How to use

1. Open an APK from your file manager and choose **MUX Package Installer**, or open the app and tap **SELECT APK**.
2. Read the details, the device support result and the installation notes.
3. Tap **INSTALL** (or **UPDATE** / **REINSTALL**).
4. The first time, allow MUX Package Installer to install apps, then return to it.
5. Confirm in Android's own dialog. Android requires this step for normal apps.
6. Tap **OPEN** to start the app, or **DONE** to finish.

## Limitations

- Split APKs and bundles (`.apks`, `.xapk`, `.apkm`, `.aab`) are not supported yet.
- Android will not install an older version over a newer one, or an update signed by a different developer.

## TB-X505X System Edition

A separate edition for the **Lenovo Tab M10 HD (TB-X505X)** on Android 10. It runs as a system app, so tapping **INSTALL** installs right away, without Android's confirmation dialog.

> **For advanced users only.** It has not been tested on the tablet yet. It changes the system, and a mistake can stop the tablet from starting. Back up your data first.

With a rooted tablet (Magisk):

1. Get the file ending in `-magisk.zip` for this edition.
2. In the Magisk app, go to **Modules → Install from storage** and choose the file.
3. Restart the tablet.

To remove it, delete the module in Magisk and restart. A factory reset also removes it.

## Who made it, and why?

MUX Package Installer is made by **Mohammad Mahfuz Rahman** ([@mahfuz0712](https://github.com/mahfuz0712)).

The goal is an installer that looks and feels like the MUX design, stays lightweight, and tells you clearly what is about to be installed.

## Support

Found a problem or have an idea? [Open an issue](https://github.com/mahfuz0712/muxPackageInstaller/issues) and include your device model, Android version and what happened.

## License

[GNU General Public License v3.0](LICENSE)

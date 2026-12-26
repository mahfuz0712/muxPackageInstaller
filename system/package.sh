#!/usr/bin/env bash
# Verifies the permission allowlist against the built APK, then packages it for /system.
set -euo pipefail
cd "$(dirname "$0")/.."
XML=system/privapp-permissions-com.mux.packageinstaller.xml
AAPT2="$(find "$ANDROID_HOME/build-tools" -name aapt2 | sort -V | tail -1)"
APK="$(find app/build/outputs/apk/tbx505x/release -name '*.apk' | head -1)"
requested="$("$AAPT2" dump permissions "$APK")"
for permission in $(sed -n 's/.*<permission name="\([^"]*\)".*/\1/p' "$XML"); do
    grep -q "name='$permission'" <<<"$requested" || { echo "APK does not request $permission"; exit 1; }
done
grep -q "name='android.permission.INSTALL_PACKAGES'" <<<"$requested" || { echo "INSTALL_PACKAGES missing"; exit 1; }
if [ -z "${MUX_KEYSTORE_FILE:-}" ]; then
    echo "Unsigned build: checks passed, nothing packaged."
    exit 0
fi
"$(dirname "$AAPT2")/apksigner" verify "$APK"
VERSION="$(sed -n 's/.*versionName = "\(.*\)"/\1/p' app/build.gradle.kts)"
CODE="$(sed -n 's/.*versionCode = \([0-9]*\)/\1/p' app/build.gradle.kts)"
rm -rf dist build/module
mkdir -p dist build/module/system/priv-app/MUXPackageInstaller build/module/system/etc/permissions
cp "$APK" build/module/system/priv-app/MUXPackageInstaller/MUXPackageInstaller.apk
cp "$XML" build/module/system/etc/permissions/
# For building into a system image.
(cd build/module && zip -qr "../../dist/MUXPackageInstaller-$VERSION-system-tree.zip" system)
# For Magisk.
sed "s/@VERSION@/$VERSION/;s/@CODE@/$CODE/" system/module.prop > build/module/module.prop
(cd build/module && zip -qr "../../dist/MUXPackageInstaller-$VERSION-magisk.zip" module.prop system)
ls -l dist

package com.mux.packageinstaller

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager

/** True only when installed as an allowlisted system app. */
fun isPrivileged(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.INSTALL_PACKAGES) == PackageManager.PERMISSION_GRANTED

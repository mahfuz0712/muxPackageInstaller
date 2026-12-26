package com.mux.packageinstaller

import android.content.Context

/** The Standard Edition never installs without Android's own confirmation. */
@Suppress("UNUSED_PARAMETER")
fun isPrivileged(context: Context): Boolean = false

package com.mux.packageinstaller

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Not exported. Only the system's PendingIntent for our own session reaches it. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == InstallRepository.ACTION_RESULT) InstallRepository.onResult(context, intent)
    }
}

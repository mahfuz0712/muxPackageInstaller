package com.mux.packageinstaller

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirmation = intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent
            confirmation?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (confirmation != null) context.startActivity(confirmation)
        }
        context.sendBroadcast(
            Intent(MainActivity.ACTION_INSTALL_STATE).setPackage(context.packageName)
                .putExtra(MainActivity.EXTRA_STATUS, status)
                .putExtra(MainActivity.EXTRA_MESSAGE, message)
                .putExtra(MainActivity.EXTRA_PACKAGE, intent.getStringExtra(MainActivity.EXTRA_PACKAGE))
        )
    }
}
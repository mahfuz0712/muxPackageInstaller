package com.mux.packageinstaller

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import com.mux.packageinstaller.core.Phase

class MainActivity : Activity() {
    private lateinit var hud: InstallerHudView
    private var installAfterPermission = false
    private val observer: (UiState) -> Unit = { hud.render(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0.78f)
        window.setGravity(Gravity.CENTER)
        InstallRepository.init(this)
        installAfterPermission = savedInstanceState?.getBoolean(KEY_PENDING) ?: false

        hud = InstallerHudView(this)
        hud.onPrimary = { primaryAction() }
        hud.onSecondary = { secondaryAction() }
        hud.onClose = { close() }
        setContentView(hud)
        sizeModal()
        if (savedInstanceState == null) handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        InstallRepository.listener = observer
        hud.render(InstallRepository.state)
    }

    override fun onResume() {
        super.onResume()
        InstallRepository.reconcileSoon()
        if (installAfterPermission && canInstall()) {
            installAfterPermission = false
            InstallRepository.install()
        }
    }

    override fun onStop() {
        // A newer instance may already be listening; only remove our own.
        if (InstallRepository.listener === observer) InstallRepository.listener = null
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing && InstallRepository.listener == null) InstallRepository.reset()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(KEY_PENDING, installAfterPermission)
        super.onSaveInstanceState(outState)
    }

    override fun onConfigurationChanged(config: android.content.res.Configuration) {
        super.onConfigurationChanged(config)
        sizeModal()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** The window takes the design's aspect ratio, so nothing is letterboxed. */
    private fun sizeModal() {
        val metrics = resources.displayMetrics
        val wide = metrics.widthPixels > metrics.heightPixels
        val (w, h) = InstallerHudView.designSize(wide)
        val scale = minOf(metrics.widthPixels * .97f / w, metrics.heightPixels * .90f / h)
        window.setLayout((w * scale).toInt(), (h * scale).toInt())
    }

    private fun handleIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (InstallRepository.state.phase.isBusy) {
            Toast.makeText(this, "Finish the current installation first.", Toast.LENGTH_LONG).show()
            return
        }
        installAfterPermission = false
        InstallRepository.inspect(uri)
    }

    private fun primaryAction() {
        val state = InstallRepository.state
        when (state.phase) {
            Phase.IDLE -> pickApk()
            Phase.READY, Phase.FAILED -> {
                val details = state.details
                if (details == null || details.assessment.blockers.isNotEmpty()) pickApk() else requestInstall()
            }
            Phase.AWAITING_USER -> InstallRepository.showConfirmation()
            Phase.SUCCESS -> openInstalledApp(state.installedPackage)
            else -> Unit
        }
    }

    private fun secondaryAction() {
        when (InstallRepository.state.phase) {
            Phase.ANALYZING, Phase.STAGING, Phase.AWAITING_USER -> InstallRepository.cancel()
            else -> close()
        }
    }

    /** A committed session keeps running after the window closes. */
    private fun close() {
        if (InstallRepository.state.phase == Phase.STAGING || InstallRepository.state.phase == Phase.AWAITING_USER) {
            InstallRepository.cancel()
        }
        finish()
    }

    private fun canInstall() = isPrivileged(this) ||
        Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls()

    private fun requestInstall() {
        if (canInstall()) {
            InstallRepository.install()
            return
        }
        installAfterPermission = true
        Toast.makeText(this, "Allow installs from MUX Package Installer, then come back.", Toast.LENGTH_LONG).show()
        startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
    }

    private fun pickApk() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/vnd.android.package-archive")
        startActivityForResult(intent, PICK_APK)
    }

    @Deprecated("Legacy picker callback retained for API compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_APK && resultCode == RESULT_OK) {
            installAfterPermission = false
            data?.data?.let { InstallRepository.inspect(it) }
        }
    }

    private fun openInstalledApp(name: String?) {
        val launch = name?.let { packageManager.getLaunchIntentForPackage(it) }
        if (launch != null) {
            startActivity(launch)
            finish()
        } else {
            Toast.makeText(this, "This app has no launcher activity.", Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val PICK_APK = 41
        const val KEY_PENDING = "installAfterPermission"
    }
}

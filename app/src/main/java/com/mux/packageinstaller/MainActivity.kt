package com.mux.packageinstaller

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import java.io.File

data class ApkDetails(
    val name: String, val packageName: String, val version: String,
    val minAndroid: String, val maxAndroid: String, val targetAndroid: String, val size: String,
    val icon: android.graphics.drawable.Drawable?, val supported: Boolean, val zipValid: Boolean,
    val installed: Boolean, val installedVersion: String?
)

class MainActivity : Activity() {
    private lateinit var hud: InstallerHudView
    private var apkFile: File? = null
    private var details: ApkDetails? = null
    private var activeSessionId = -1
    private var sessionCallback: PackageInstaller.SessionCallback? = null
    private var stateReceiver: BroadcastReceiver? = null
    external fun nativeHasZipSignature(prefix: ByteArray): Boolean

    companion object {
        init { System.loadLibrary("muxapkcheck") }
        private const val PICK_APK = 41
        const val ACTION_INSTALL_STATE = "com.mux.packageinstaller.INSTALL_STATE"
        const val EXTRA_STATUS = "status"
        const val EXTRA_MESSAGE = "message"
        const val EXTRA_PACKAGE = "package"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0.78f)
        window.setGravity(Gravity.CENTER)
        hud = InstallerHudView(this)
        hud.onInstall = { if (details == null) pickApk() else installApk() }
        hud.onCancel = { finish() }
        hud.onOpen = { openInstalledApp() }
        hud.onDone = { finish() }
        setContentView(hud)
        sizeModal()
        registerInstallStateReceiver()
        registerSessionProgress()
        handleIntent(intent)
    }

    override fun onConfigurationChanged(config: android.content.res.Configuration) {
        super.onConfigurationChanged(config); sizeModal(); hud.invalidate()
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleIntent(intent) }

    override fun onResume() {
        super.onResume()
        val current = details ?: return
        if (current.packageName.isNotBlank() &&
            (!current.installed || getInstalledVersion(current.packageName) != current.installedVersion) &&
            getInstalledVersion(current.packageName) == current.version) {
            hud.setInstalled()
        }
    }
    override fun onDestroy() {
        sessionCallback?.let { packageManager.packageInstaller.unregisterSessionCallback(it) }
        stateReceiver?.let { unregisterReceiver(it) }
        super.onDestroy()
    }

    private fun sizeModal() {
        val m = resources.displayMetrics
        val wide = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        window.setLayout((m.widthPixels * .96f).toInt(), (m.heightPixels * if (wide) .88f else .80f).toInt())
    }

    private fun registerInstallStateReceiver() {
        stateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.getIntExtra(EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_SUCCESS -> hud.setInstalled()
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> hud.setInstalling(-1f, if (details?.installed == true) "UPDATING" else "INSTALLING")
                    else -> hud.setFailure(intent.getStringExtra(EXTRA_MESSAGE).orEmpty().ifBlank { "Android could not install this package." })
                }
            }
        }
        val filter = IntentFilter(ACTION_INSTALL_STATE)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(stateReceiver, filter, RECEIVER_NOT_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            registerReceiver(stateReceiver, filter)
        }
    }

    private fun registerSessionProgress() {
        sessionCallback = object : PackageInstaller.SessionCallback() {
            override fun onCreated(sessionId: Int) {}
            override fun onBadgingChanged(sessionId: Int) {}
            override fun onActiveChanged(sessionId: Int, active: Boolean) {}
            override fun onFinished(sessionId: Int, success: Boolean) {}
            override fun onProgressChanged(sessionId: Int, progress: Float) {
                if (sessionId == activeSessionId) runOnUiThread { hud.setProgress(progress) }
            }
        }
        packageManager.packageInstaller.registerSessionCallback(sessionCallback!!)
    }

    private fun handleIntent(intent: Intent?) {
        val uri = intent?.data
        if (uri == null) hud.setState("MUX PACKAGE INSTALLER", "SELECT AN APK TO INSPECT", "SELECT APK") else inspect(uri)
    }
    private fun pickApk() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "application/vnd.android.package-archive"
        }, PICK_APK)
    }
    @Deprecated("Legacy picker callback retained for API compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_APK && resultCode == RESULT_OK) data?.data?.let { inspect(it) }
    }

    private fun inspect(uri: Uri) {
        try {
            hud.setState("ANALYZING PACKAGE", "READING APK METADATA", "PLEASE WAIT")
            val file = File(cacheDir, "inspected-package.apk")
            contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { output -> input.copyTo(output) } }
                ?: throw IllegalStateException("Unable to read APK")
            apkFile = file
            val pkg: PackageInfo = if (Build.VERSION.SDK_INT >= 33)
                packageManager.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(0))
            else {
                @Suppress("DEPRECATION")
                packageManager.getPackageArchiveInfo(file.path, 0)
            } ?: throw IllegalArgumentException("Invalid Android package")
            val app = pkg.applicationInfo
            app?.sourceDir = file.path; app?.publicSourceDir = file.path
            val minApi = app?.minSdkVersion ?: 1
            val targetApi = app?.targetSdkVersion ?: 0
            val installedVersion = getInstalledVersion(pkg.packageName)
            val prefix = file.inputStream().use { it.readPrefix(4) }
            val d = ApkDetails(
                name = try { app?.loadLabel(packageManager)?.toString() } catch (_: Exception) { null } ?: pkg.packageName,
                packageName = pkg.packageName, version = pkg.versionName ?: "Unknown",
                minAndroid = "Android ${androidName(minApi)} (API $minApi)", maxAndroid = "Not declared",
                targetAndroid = if (targetApi > 0) "Android ${androidName(targetApi)} (API $targetApi)" else "Not declared",
                size = String.format(java.util.Locale.US, "%.1f MB", file.length() / 1048576.0),
                icon = try { app?.loadIcon(packageManager) } catch (_: Exception) { null },
                supported = Build.VERSION.SDK_INT >= minApi, zipValid = nativeHasZipSignature(prefix),
                installed = installedVersion != null, installedVersion = installedVersion
            )
            details = d; hud.setDetails(d)
        } catch (e: Exception) { hud.setFailure(e.message ?: "Unable to inspect this APK.") }
    }

    private fun getInstalledVersion(packageName: String): String? = try {
        val info = if (Build.VERSION.SDK_INT >= 33)
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        info.versionName ?: "Installed"
    } catch (_: PackageManager.NameNotFoundException) { null }

    private fun installApk() {
        val file = apkFile ?: return; val d = details ?: return
        if (!d.zipValid || !d.supported) { hud.setFailure("The APK is invalid or does not support this Android version."); return }
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            Toast.makeText(this, "Allow installs from MUX Package Installer, then reopen the APK.", Toast.LENGTH_LONG).show()
            return
        }
        hud.setInstalling(0f, if (d.installed) "PREPARING APP UPDATE" else "PREPARING INSTALLATION")
        Thread {
            var sessionId = -1
            try {
                val installer = packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(d.packageName)
                sessionId = installer.createSession(params); activeSessionId = sessionId
                installer.openSession(sessionId).use { session ->
                    session.openWrite("base.apk", 0, file.length()).use { output ->
                        file.inputStream().use { input ->
                            val buffer = ByteArray(64 * 1024); var copied = 0L
                            while (true) {
                                val count = input.read(buffer); if (count < 0) break
                                output.write(buffer, 0, count); copied += count
                                val value = copied.toFloat() / file.length().coerceAtLeast(1L) * .75f
                                if (Build.VERSION.SDK_INT >= 29) session.setStagingProgress(value)
                                runOnUiThread { hud.setProgress(value) }
                            }
                        }
                        session.fsync(output)
                    }
                    runOnUiThread { hud.setInstalling(-1f, if (d.installed) "UPDATING" else "INSTALLING") }
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                    val callback = PendingIntent.getBroadcast(this, sessionId,
                        Intent(this, InstallResultReceiver::class.java).setAction("com.mux.packageinstaller.INSTALL_RESULT")
                            .putExtra(EXTRA_PACKAGE, d.packageName), flags)
                    session.commit(callback.intentSender)
                }
            } catch (e: Exception) {
                if (sessionId >= 0) try { packageManager.packageInstaller.abandonSession(sessionId) } catch (_: Exception) {}
                runOnUiThread { hud.setFailure(e.message ?: "Could not start installation.") }
            }
        }.start()
    }

    private fun openInstalledApp() {
        val d = details ?: return
        val launch = packageManager.getLaunchIntentForPackage(d.packageName)
        if (launch != null) startActivity(launch)
        else Toast.makeText(this, "This app has no launcher activity.", Toast.LENGTH_LONG).show()
    }
    private fun androidName(api: Int) = when (api) {
        21 -> "5.0"; 22 -> "5.1"; 23 -> "6.0"; 24 -> "7.0"; 25 -> "7.1"; 26, 27 -> "8.x"
        28 -> "9"; 29 -> "10"; 30 -> "11"; 31, 32 -> "12"; 33 -> "13"; 34 -> "14"; 35 -> "15"; 36 -> "16"; 37 -> "17"; else -> api.toString()
    }
    private fun java.io.InputStream.readPrefix(size: Int): ByteArray {
        val b = ByteArray(size); var offset = 0
        while (offset < size) { val n = read(b, offset, size - offset); if (n <= 0) break; offset += n }
        return b.copyOf(offset)
    }
}
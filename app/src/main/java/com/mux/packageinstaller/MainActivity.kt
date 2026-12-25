package com.mux.packageinstaller

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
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
    val icon: android.graphics.drawable.Drawable?, val supported: Boolean, val zipValid: Boolean
)

class MainActivity : Activity() {
    private lateinit var hud: InstallerHudView
    private var apkFile: File? = null
    private var details: ApkDetails? = null
    external fun nativeHasZipSignature(prefix: ByteArray): Boolean

    companion object {
        init { System.loadLibrary("muxapkcheck") }
        private const val PICK_APK = 41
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
        setContentView(hud)
        sizeModal()
        handleIntent(intent)
    }

    override fun onConfigurationChanged(config: android.content.res.Configuration) {
        super.onConfigurationChanged(config)
        sizeModal()
        hud.invalidate()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun sizeModal() {
        val m = resources.displayMetrics
        val wide = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        window.setLayout((m.widthPixels * .94f).toInt(), (m.heightPixels * if (wide) .88f else .84f).toInt())
    }

    private fun handleIntent(intent: Intent?) {
        val uri = intent?.data
        if (uri == null) hud.setState("MUX PACKAGE INSTALLER", "Choose an APK file to inspect.", null, "SELECT APK")
        else inspect(uri)
    }

    private fun pickApk() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/vnd.android.package-archive"
        }
        startActivityForResult(i, PICK_APK)
    }

    @Deprecated("API 21 compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_APK && resultCode == RESULT_OK) data?.data?.let { inspect(it) }
    }

    private fun inspect(uri: Uri) {
        try {
            val file = File(cacheDir, "inspected-package.apk")
            contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } }
                ?: throw IllegalStateException("Unable to read APK")
            apkFile = file
            val pkg: PackageInfo = if (Build.VERSION.SDK_INT >= 33) {
                packageManager.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageArchiveInfo(file.path, 0)
            } ?: throw IllegalArgumentException("Invalid Android package")
            val app = pkg.applicationInfo
            app?.sourceDir = file.path
            app?.publicSourceDir = file.path
            val minApi = if (Build.VERSION.SDK_INT >= 24) app?.minSdkVersion ?: 1 else 1
            val targetApi = app?.targetSdkVersion ?: 0
            val prefix = file.inputStream().use { it.readPrefix(4) }
            val d = ApkDetails(
                name = try { app?.loadLabel(packageManager)?.toString() } catch (_: Exception) { null } ?: pkg.packageName.orEmpty(),
                packageName = pkg.packageName.orEmpty(),
                version = pkg.versionName ?: "Unknown",
                minAndroid = "Android ${androidName(minApi)} (API $minApi)",
                maxAndroid = "Not declared by APK",\n                targetAndroid = if (targetApi > 0) "Android ${androidName(targetApi)} (API $targetApi)" else "Not declared",
                size = String.format(java.util.Locale.US, "%.1f MB", file.length() / 1048576.0),
                icon = try { app?.loadIcon(packageManager) } catch (_: Exception) { null },
                supported = Build.VERSION.SDK_INT >= minApi,
                zipValid = nativeHasZipSignature(prefix)
            )
            details = d
            hud.setDetails(d)
        } catch (e: Exception) {
            hud.setState("APK ANALYSIS FAILED", e.message ?: "Unable to inspect this file.", null, "SELECT APK")
        }
    }

    private fun installApk() {
        val file = apkFile ?: return
        val d = details ?: return
        if (!d.zipValid || !d.supported) {
            Toast.makeText(this, "APK validation or compatibility check failed.", Toast.LENGTH_LONG).show()
            return
        }
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            Toast.makeText(this, "Allow installs from this app, then reopen the APK.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            hud.setState("PREPARING INSTALLATION", "Creating Android package session…", d)
            val installer = packageManager.packageInstaller
            val params = android.content.pm.PackageInstaller.SessionParams(android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(d.packageName)
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { output ->
                    file.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val callback = PendingIntent.getBroadcast(this, id,
                    Intent(this, InstallResultReceiver::class.java).setAction("com.mux.packageinstaller.INSTALL_RESULT"), flags)
                session.commit(callback.intentSender)
            }
            hud.setState("INSTALLATION REQUESTED", "Android may show its own confirmation screen.", d)
        } catch (e: Exception) {
            hud.setState("INSTALLATION FAILED", e.message ?: "Unable to start installation.", d)
        }
    }

    private fun androidName(api: Int) = when (api) {
        21 -> "5.0"; 22 -> "5.1"; 23 -> "6.0"; 24, 25 -> "7.x"; 26, 27 -> "8.x"
        28 -> "9"; 29 -> "10"; 30 -> "11"; 31, 32 -> "12"; 33 -> "13"
        34 -> "14"; 35 -> "15"; 36 -> "16"; 37 -> "17"; else -> api.toString()
    }

    private fun java.io.InputStream.readPrefix(size: Int): ByteArray {
        val b = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val n = read(b, offset, size - offset)
            if (n <= 0) break
            offset += n
        }
        return b.copyOf(offset)
    }
}
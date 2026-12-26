package com.mux.packageinstaller

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import com.mux.packageinstaller.core.ApkFacts
import com.mux.packageinstaller.core.Assessment
import com.mux.packageinstaller.core.BinaryManifest
import com.mux.packageinstaller.core.DeviceFacts
import com.mux.packageinstaller.core.ManifestInfo
import com.mux.packageinstaller.core.SignatureState
import com.mux.packageinstaller.core.assess
import com.mux.packageinstaller.core.compareSigners
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipFile

/** Everything known about one inspected APK, tied to its own private copy of the file. */
data class ApkDetails(
    val file: File,
    val name: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val installedVersionName: String?,
    val minSdk: Int,
    val maxSdk: Int?,
    val targetSdk: Int,
    val sizeBytes: Long,
    val icon: Drawable?,
    val assessment: Assessment,
    val sha256: String? = null,
    /** SHA-256 of the signing certificate. */
    val signerSha256: String? = null,
    val signature: SignatureState = SignatureState.UNKNOWN,
)

class InspectionException(message: String) : Exception(message)

/** Must be called from a background thread. */
object ApkInspector {
    private const val MAX_MANIFEST_BYTES = 8 * 1024 * 1024
    private val nativeAbi = Regex("^lib/([^/]+)/[^/]+\\.so$")

    fun inspect(context: Context, uri: Uri, cancelled: () -> Boolean): ApkDetails {
        val dir = File(context.cacheDir, "inspect").apply { mkdirs() }
        val file = File(dir, "${UUID.randomUUID()}.apk")
        var keep = false
        try {
            val sha256 = copy(context, uri, file, cancelled)
            return read(context, file).copy(sha256 = sha256).also { keep = true }
        } finally {
            if (!keep) file.delete()
        }
    }

    /** Copies the APK and returns the SHA-256 of exactly the bytes that were copied. */
    private fun copy(context: Context, uri: Uri, file: File, cancelled: () -> Boolean): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = context.contentResolver.openInputStream(uri) ?: throw InspectionException("Unable to read this file.")
        input.use { source ->
            file.outputStream().use { target ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    if (cancelled()) throw InspectionException("Cancelled.")
                    val count = source.read(buffer)
                    if (count < 0) break
                    // Keep headroom: Android needs room for its own copy of the APK.
                    if (file.parentFile!!.usableSpace < 64L * 1024 * 1024) throw InspectionException("Not enough storage.")
                    target.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                }
            }
        }
        return hex(digest.digest())
    }

    private fun read(context: Context, file: File): ApkDetails {
        val prefix = file.inputStream().use { stream -> ByteArray(4).also { stream.read(it) } }
        if (!NativeCheck.nativeHasZipSignature(prefix)) throw InspectionException("This file is not an APK.")

        val manifest: ManifestInfo?
        val abis = mutableSetOf<String>()
        try {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry("AndroidManifest.xml")
                if (entry == null) {
                    val bundle = zip.entries().asSequence().any { it.name.endsWith(".apk") }
                    throw InspectionException(
                        if (bundle) "APK bundles (.apks, .apkm, .xapk) are not supported yet."
                        else "This archive has no Android manifest."
                    )
                }
                if (entry.size > MAX_MANIFEST_BYTES) throw InspectionException("The manifest is unreasonably large.")
                manifest = BinaryManifest.parse(zip.getInputStream(entry).use { it.readBytes() })
                zip.entries().asSequence().forEach { e -> nativeAbi.find(e.name)?.let { abis += it.groupValues[1] } }
            }
        } catch (e: InspectionException) {
            throw e
        } catch (e: Exception) {
            throw InspectionException("The APK is damaged or incomplete.")
        }

        val pm = context.packageManager
        val info = archiveInfo(pm, file, PackageManager.GET_CONFIGURATIONS or signingFlag())
            ?: archiveInfo(pm, file, 0)
        if (info == null) {
            // The platform refuses to parse APKs that need a newer Android. Explain that case.
            val min = manifest?.minSdk
            val name = manifest?.packageName
            if (name != null && min != null && min > Build.VERSION.SDK_INT) {
                return unsupported(file, name, min, abis)
            }
            throw InspectionException("Android cannot read this package. It may be damaged or unsigned.")
        }

        val app = info.applicationInfo ?: throw InspectionException("The package has no application.")
        app.sourceDir = file.path
        app.publicSourceDir = file.path
        val installed = installedPackage(pm, info.packageName)
        val missing = info.reqFeatures.orEmpty()
            .filter { it.name != null && it.flags and android.content.pm.FeatureInfo.FLAG_REQUIRED != 0 }
            .map { it.name }
            .filterNot { pm.hasSystemFeature(it) }
        val current = signers(info, history = false)
        val facts = ApkFacts(
            minSdk = app.minSdkVersion,
            targetSdk = app.targetSdkVersion,
            abis = abis,
            missingFeatures = missing,
            splitOnly = manifest?.split != null || manifest?.splitRequired == true,
            versionCode = versionCode(info),
            installedVersionCode = installed?.let { versionCode(it) },
            signature = compareSigners(
                installed?.let { signers(it, history = false) },
                current,
                signers(info, history = true),
            ),
        )
        return ApkDetails(
            file = file,
            name = runCatching { app.loadLabel(pm).toString() }.getOrDefault(info.packageName),
            packageName = info.packageName,
            versionName = info.versionName ?: "Unknown",
            versionCode = facts.versionCode,
            installedVersionName = installed?.let { it.versionName ?: "Unknown" },
            minSdk = facts.minSdk,
            maxSdk = null, // the platform ignores maxSdkVersion, so it is not claimed
            targetSdk = facts.targetSdk,
            sizeBytes = file.length(),
            icon = runCatching { app.loadIcon(pm) }.getOrNull(),
            assessment = assess(facts, device()).let {
                // Only warn: some Android versions do not expose certificates of a file.
                if (current.isEmpty() && installed == null) {
                    it.copy(warnings = it.warnings + "No readable signature; Android rejects unsigned APKs.")
                } else it
            },
            signerSha256 = current.minOrNull(),
            signature = facts.signature,
        )
    }

    private fun unsupported(file: File, packageName: String, minSdk: Int, abis: Set<String>): ApkDetails {
        val facts = ApkFacts(
            minSdk, minSdk, abis, emptyList(), false, 0, null,
            SignatureState.NOT_INSTALLED,
        )
        return ApkDetails(
            file, packageName, packageName, "Unknown", 0, null, minSdk, null, minSdk,
            file.length(), null, assess(facts, device()),
        )
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    private fun device() = DeviceFacts(Build.VERSION.SDK_INT, Build.SUPPORTED_ABIS.toList())

    @Suppress("DEPRECATION")
    private fun signingFlag() =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun archiveInfo(pm: PackageManager, file: File, flags: Int): PackageInfo? =
        pm.getPackageArchiveInfo(file.path, flags)

    @Suppress("DEPRECATION")
    fun installedPackage(pm: PackageManager, packageName: String): PackageInfo? = try {
        pm.getPackageInfo(packageName, signingFlag())
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    @Suppress("DEPRECATION")
    fun versionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo, history: Boolean): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            val signing = info.signingInfo ?: return emptySet()
            if (history && !signing.hasMultipleSigners()) signing.signingCertificateHistory
            else signing.apkContentsSigners
        } else {
            info.signatures
        }
        val sha = MessageDigest.getInstance("SHA-256")
        return signatures.orEmpty().map { hex(sha.digest(it.toByteArray())) }.toSet()
    }
}

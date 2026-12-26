package com.mux.packageinstaller.core

/** Pure decision logic. No Android imports, so it runs in plain unit tests. */

enum class Relation { NEW, UPDATE, REINSTALL, DOWNGRADE }

enum class SignatureState { NOT_INSTALLED, MATCH, MISMATCH, UNKNOWN }

enum class Phase {
    IDLE, ANALYZING, READY, STAGING, AWAITING_USER, INSTALLING, SUCCESS, FAILED;

    /** A session exists or is being written; a new APK must not replace the current one. */
    val isBusy: Boolean get() = this == STAGING || this == AWAITING_USER || this == INSTALLING
}

data class ApkFacts(
    val minSdk: Int,
    val targetSdk: Int,
    val abis: Set<String>,
    val missingFeatures: List<String>,
    val splitOnly: Boolean,
    val versionCode: Long,
    val installedVersionCode: Long?,
    val signature: SignatureState,
)

data class DeviceFacts(val sdk: Int, val abis: List<String>)

data class Assessment(
    val relation: Relation,
    /** Reasons why Android would reject the install. Empty means INSTALL is offered. */
    val blockers: List<String>,
    val warnings: List<String>,
    /** True only for Android version, ABI and target SDK problems. */
    val deviceSupported: Boolean,
)

fun relationOf(newCode: Long, installedCode: Long?): Relation = when {
    installedCode == null -> Relation.NEW
    newCode > installedCode -> Relation.UPDATE
    newCode == installedCode -> Relation.REINSTALL
    else -> Relation.DOWNGRADE
}

/** Lowest targetSdk the platform still installs. */
fun minimumTargetSdk(deviceSdk: Int): Int = when {
    deviceSdk >= 35 -> 24
    deviceSdk >= 34 -> 23
    else -> 0
}

fun assess(apk: ApkFacts, device: DeviceFacts): Assessment {
    val deviceProblems = mutableListOf<String>()
    if (apk.minSdk > device.sdk) {
        deviceProblems += "Needs ${androidLabel(apk.minSdk)}; this device runs ${androidLabel(device.sdk)}."
    }
    if (apk.abis.isNotEmpty() && apk.abis.none { it in device.abis }) {
        deviceProblems += "No native code for this CPU (APK: ${apk.abis.sorted().joinToString()})."
    }
    if (apk.targetSdk < minimumTargetSdk(device.sdk)) {
        deviceProblems += "Built for a too old Android (target API ${apk.targetSdk})."
    }

    val relation = relationOf(apk.versionCode, apk.installedVersionCode)
    val blockers = deviceProblems.toMutableList()
    if (apk.splitOnly) blockers += "This is one part of a split APK. Split packages are not supported yet."
    if (relation == Relation.DOWNGRADE) blockers += "Older than the installed version. Uninstall it first."
    if (apk.signature == SignatureState.MISMATCH) {
        blockers += "Signature differs from the installed app. Uninstall it first."
    }

    val warnings = mutableListOf<String>()
    if (apk.signature == SignatureState.UNKNOWN) warnings += "Signature could not be compared."
    if (apk.missingFeatures.isNotEmpty()) {
        warnings += "Device lacks: ${apk.missingFeatures.joinToString { it.substringAfterLast('.') }}."
    }
    return Assessment(relation, blockers, warnings, deviceProblems.isEmpty())
}

/**
 * [current] is the set of the APK's present signer digests, [history] includes rotated ones.
 * [installed] is the signer set of the installed app.
 */
fun compareSigners(installed: Set<String>?, current: Set<String>, history: Set<String>): SignatureState = when {
    installed == null -> SignatureState.NOT_INSTALLED
    installed.isEmpty() || current.isEmpty() -> SignatureState.UNKNOWN
    installed == current || history.containsAll(installed) -> SignatureState.MATCH
    else -> SignatureState.MISMATCH
}

/** Turns a PackageInstaller failure into one sentence. [status] uses PackageInstaller's values. */
fun failureText(status: Int, raw: String): String {
    val known = when {
        "INSTALL_FAILED_UPDATE_INCOMPATIBLE" in raw -> "Signature differs from the installed app."
        "INSTALL_FAILED_VERSION_DOWNGRADE" in raw -> "Android refused an older version."
        "INSTALL_FAILED_INSUFFICIENT_STORAGE" in raw -> "Not enough storage."
        "INSTALL_FAILED_NO_MATCHING_ABIS" in raw -> "No native code for this CPU."
        "INSTALL_FAILED_OLDER_SDK" in raw -> "This Android version is too old for the app."
        "INSTALL_FAILED_DEPRECATED_SDK_VERSION" in raw -> "The app targets a too old Android version."
        "INSTALL_FAILED_MISSING_SPLIT" in raw -> "Parts of this split app are missing."
        "INSTALL_FAILED_MISSING_SHARED_LIBRARY" in raw -> "A required system library is missing."
        "INSTALL_FAILED_TEST_ONLY" in raw -> "Test-only APKs can be installed with ADB only."
        "INSTALL_PARSE_FAILED" in raw -> "Android could not read this APK."
        else -> null
    }
    if (known != null) return known
    val general = when (status) {
        2 -> "Installation was blocked by the device."
        3 -> "Installation was cancelled."
        4 -> "Android says this APK is invalid."
        5 -> "Conflicts with an installed package."
        6 -> "Not enough storage."
        7 -> "Not compatible with this device."
        8 -> "Android timed out."
        else -> "Android could not install this package."
    }
    return if (raw.isBlank() || status == 3) general else "$general ($raw)"
}

fun androidLabel(api: Int): String {
    val name = when (api) {
        21 -> "5.0"; 22 -> "5.1"; 23 -> "6.0"; 24 -> "7.0"; 25 -> "7.1"; 26 -> "8.0"; 27 -> "8.1"
        28 -> "9"; 29 -> "10"; 30 -> "11"; 31 -> "12"; 32 -> "12L"; 33 -> "13"; 34 -> "14"
        35 -> "15"; 36 -> "16"; 37 -> "17"
        else -> null
    }
    return if (name == null) "API $api" else "Android $name (API $api)"
}

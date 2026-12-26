package com.mux.packageinstaller

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.mux.packageinstaller.core.Phase
import com.mux.packageinstaller.core.Relation
import com.mux.packageinstaller.core.failureText
import java.io.File
import java.util.concurrent.Executors

data class UiState(
    val phase: Phase = Phase.IDLE,
    val details: ApkDetails? = null,
    /** Failure reason or a short note about the current phase. */
    val message: String = "",
    /** 0..1 while staging or installing, -1 when unknown. */
    val progress: Float = -1f,
    /** Package to open after success, also known when the process was restarted. */
    val installedPackage: String? = null,
    val wasUpdate: Boolean = false,
)

/**
 * The single source of truth for the install flow. It outlives the Activity, so rotation and
 * recreation do not lose a running session. All state changes happen on the main thread.
 */
object InstallRepository {
    const val ACTION_RESULT = "com.mux.packageinstaller.INSTALL_RESULT"
    private const val PREFS = "session"

    var state = UiState()
        private set
    var listener: ((UiState) -> Unit)? = null

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newCachedThreadPool()
    private lateinit var app: Context
    @Volatile private var generation = 0
    private var startedAt = 0L
    @Volatile private var cancelStaging = false
    private var sessionId = -1
    private var expectedVersion = 0L
    private var confirmation: Intent? = null
    private var progressAtPrompt = 0f

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        app.packageManager.packageInstaller.registerSessionCallback(object : PackageInstaller.SessionCallback() {
            override fun onCreated(id: Int) {}
            override fun onBadgingChanged(id: Int) {}
            override fun onActiveChanged(id: Int, active: Boolean) {}
            override fun onFinished(id: Int, success: Boolean) {
                // The broadcast normally arrives first; this covers the case where it does not.
                if (id == sessionId) reconcileSoon()
            }
            override fun onProgressChanged(id: Int, progress: Float) {
                if (id != sessionId) return
                if (state.phase == Phase.AWAITING_USER && progress > progressAtPrompt + 0.01f) {
                    update(state.copy(phase = Phase.INSTALLING, progress = progress))
                } else if (state.phase == Phase.INSTALLING) {
                    update(state.copy(progress = progress))
                }
            }
        }, main)
        restore()
        // No inspection survives a process restart, so any copy on disk is stale.
        File(app.cacheDir, "inspect").deleteRecursively()
        File(app.cacheDir, "inspected-package.apk").delete() // left over from 1.0.0
    }

    fun inspect(uri: Uri) {
        if (state.phase.isBusy) return
        discard()
        val mine = ++generation
        update(UiState(Phase.ANALYZING))
        worker.execute {
            val result = runCatching { ApkInspector.inspect(app, uri) { mine != generation } }
            main.post {
                if (mine != generation) {
                    result.getOrNull()?.file?.delete()
                    return@post
                }
                result.fold(
                    { update(UiState(Phase.READY, it)) },
                    { e ->
                        val reason = if (e is InspectionException) e.message.orEmpty() else "Unable to inspect this APK."
                        update(UiState(Phase.FAILED, message = reason))
                    },
                )
            }
        }
    }

    fun install() {
        val details = state.details ?: return
        if (state.phase != Phase.READY && state.phase != Phase.FAILED) return
        if (details.assessment.blockers.isNotEmpty()) return
        if (!details.file.exists()) {
            update(UiState(Phase.FAILED, message = "The APK copy is gone. Select it again."))
            return
        }
        cancelStaging = false
        expectedVersion = details.versionCode
        startedAt = System.currentTimeMillis()
        val wasUpdate = details.assessment.relation != Relation.NEW
        update(UiState(Phase.STAGING, details, progress = 0f, wasUpdate = wasUpdate))
        worker.execute { stage(details) }
    }

    private fun stage(details: ApkDetails) {
        val installer = app.packageManager.packageInstaller
        var id = -1
        try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(details.packageName)
            params.setSize(details.sizeBytes)
            id = installer.createSession(params)
            val created = id
            main.post { sessionId = created; persist(details.packageName) }
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, details.sizeBytes).use { output ->
                    details.file.inputStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var copied = 0L
                        var reported = 0f
                        while (true) {
                            if (cancelStaging) throw InterruptedException()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            copied += count
                            val value = copied.toFloat() / details.sizeBytes.coerceAtLeast(1L)
                            if (value - reported >= 0.01f) {
                                reported = value
                                session.setStagingProgress(value)
                                main.post { if (state.phase == Phase.STAGING) update(state.copy(progress = value)) }
                            }
                        }
                    }
                    session.fsync(output)
                }
                if (cancelStaging) throw InterruptedException()
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val callback = PendingIntent.getBroadcast(
                    app, id, Intent(app, InstallResultReceiver::class.java).setAction(ACTION_RESULT), flags,
                )
                // Posted before commit, so it runs before any result broadcast is handled.
                main.post {
                    if (sessionId == created && state.phase == Phase.STAGING) {
                        update(state.copy(message = "Sending to Android", progress = 1f))
                    }
                }
                session.commit(callback.intentSender)
            }
        } catch (e: Exception) {
            if (id >= 0) runCatching { installer.abandonSession(id) }
            main.post {
                if (state.phase.isBusy) {
                    clearSession()
                    update(
                        if (e is InterruptedException) UiState(Phase.READY, details)
                        else UiState(Phase.FAILED, details, e.message ?: "Could not start installation."),
                    )
                }
            }
        }
    }

    /** Status delivered by the system to [InstallResultReceiver]. */
    fun onResult(context: Context, intent: Intent) {
        init(context)
        val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        if (id != sessionId || id < 0) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val raw = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm == null) {
                    abandon()
                    fail("Android did not provide its confirmation screen.")
                    return
                }
                confirmation = confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                progressAtPrompt = runCatching {
                    app.packageManager.packageInstaller.getSessionInfo(id)?.progress
                }.getOrNull() ?: 0f
                update(state.copy(phase = Phase.AWAITING_USER, message = "Confirm in the Android dialog", progress = -1f))
                showConfirmation()
            }
            PackageInstaller.STATUS_SUCCESS -> succeed()
            else -> fail(failureText(status, raw))
        }
    }

    /** Also used by the CONFIRM button if the dialog was dismissed or never appeared. */
    fun showConfirmation() {
        val intent = confirmation
        if (intent == null) {
            abandon()
            fail("The confirmation screen is no longer available. Try again.")
            return
        }
        runCatching { app.startActivity(intent) }.onFailure { fail("Could not open the Android confirmation screen.") }
    }

    /**
     * Never stay busy for a session that no longer exists. The result broadcast carries the real
     * reason, so it gets a moment to arrive first.
     */
    fun reconcileSoon() {
        val id = sessionId
        if (id >= 0) main.postDelayed({ if (id == sessionId) reconcile() }, 1500)
    }

    private fun reconcile() {
        if (!state.phase.isBusy || sessionId < 0) return
        if (app.packageManager.packageInstaller.getSessionInfo(sessionId) != null) return
        val name = state.installedPackage ?: return
        val installed = ApkInspector.installedPackage(app.packageManager, name)
        // The update time guards reinstalls, where the version alone proves nothing.
        if (installed != null && ApkInspector.versionCode(installed) == expectedVersion &&
            installed.lastUpdateTime >= startedAt
        ) succeed()
        else fail("Installation did not finish.")
    }

    /** CANCEL: stops analysis or staging, or abandons a session waiting for confirmation. */
    fun cancel() {
        when (state.phase) {
            Phase.ANALYZING -> reset()
            Phase.STAGING -> cancelStaging = true
            Phase.AWAITING_USER -> {
                abandon()
                val details = state.details
                clearSession()
                update(if (details != null) UiState(Phase.READY, details) else UiState())
            }
            else -> Unit
        }
    }

    /** Forget a finished or unstarted package. A running session is left alone. */
    fun reset() {
        if (state.phase.isBusy) return
        generation++
        discard()
        update(UiState())
    }

    private fun succeed() {
        val name = state.installedPackage ?: return
        val installed = ApkInspector.installedPackage(app.packageManager, name)
        if (installed == null || ApkInspector.versionCode(installed) != expectedVersion) {
            fail("Android reported success, but the installed version does not match.")
            return
        }
        state.details?.file?.delete()
        clearSession()
        update(state.copy(phase = Phase.SUCCESS, message = "", progress = 1f))
    }

    private fun fail(reason: String) {
        clearSession()
        update(state.copy(phase = Phase.FAILED, message = reason, progress = -1f))
    }

    private fun abandon() {
        if (sessionId >= 0) runCatching { app.packageManager.packageInstaller.abandonSession(sessionId) }
    }

    private fun discard() {
        state.details?.file?.delete()
    }

    private fun update(next: UiState) {
        state = if (next.installedPackage == null && next.details != null) {
            next.copy(installedPackage = next.details.packageName)
        } else {
            next
        }
        listener?.invoke(state)
    }

    // The session survives process death; keep just enough to report its result.
    private fun persist(packageName: String) {
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("id", sessionId).putString("package", packageName)
            .putLong("version", expectedVersion).putLong("started", startedAt).putBoolean("update", state.wasUpdate).apply()
    }

    private fun clearSession() {
        sessionId = -1
        confirmation = null
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun restore() {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getInt("id", -1)
        val name = prefs.getString("package", null)
        if (id >= 0 && name != null) {
            sessionId = id
            expectedVersion = prefs.getLong("version", 0)
            startedAt = prefs.getLong("started", 0)
            state = UiState(
                Phase.INSTALLING, message = "Waiting for Android", installedPackage = name,
                wasUpdate = prefs.getBoolean("update", false),
            )
            // Deferred so that a result broadcast that started this process is handled first.
            main.postDelayed({ reconcile(); dropStale() }, 2000)
        }
    }

    /** A restored session that never got committed or confirmed cannot be resumed. */
    private fun dropStale() {
        if (state.phase == Phase.INSTALLING && state.details == null && confirmation == null) {
            val info = app.packageManager.packageInstaller.getSessionInfo(sessionId) ?: return
            if (!info.isActive) {
                abandon()
                clearSession()
                update(UiState())
            }
        }
    }
}

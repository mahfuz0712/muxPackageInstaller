package com.mux.packageinstaller

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import com.mux.packageinstaller.core.Phase
import com.mux.packageinstaller.core.Relation
import com.mux.packageinstaller.core.SignatureState
import com.mux.packageinstaller.core.androidLabel
import java.util.Locale
import kotlin.math.min

/** The MUX HUD: cut-corner, translucent navy panels with a cyan glow, drawn on a Canvas. */
class InstallerHudView(context: Context) : View(context) {
    companion object {
        fun designSize(wide: Boolean): Pair<Float, Float> = if (wide) 960f to 600f else 420f to 812f

        private val CYAN = Color.rgb(0, 220, 250)
        private val PALE = Color.rgb(200, 240, 255)
        private val MUTED = Color.rgb(110, 176, 200)
        private val GREEN = Color.rgb(0, 238, 125)
        private val AMBER = Color.rgb(255, 190, 70)
        private val RED = Color.rgb(255, 92, 100)
    }

    private enum class Icon { PHONE, SHIELD, INFO, ANDROID, DISK, CANCEL, DOWNLOAD, CHECK, OPEN }

    var onPrimary: (() -> Unit)? = null
    var onSecondary: (() -> Unit)? = null
    var onClose: (() -> Unit)? = null

    private var state = UiState()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val primary = RectF()
    private val secondary = RectF()
    private val closeButton = RectF()
    private var pressed: RectF? = null
    private var primaryEnabled = true
    private var secondaryEnabled = true

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null) // shadow glow on shapes needs it
    }

    fun render(value: UiState) {
        state = value
        contentDescription = listOfNotNull(
            "MUX Package Installer", value.details?.name, headline(), value.message.ifBlank { null },
        ).joinToString(". ")
        invalidate()
    }

    private val wide get() = width > height

    override fun onDraw(canvas: Canvas) {
        val (w, h) = designSize(wide)
        val scale = min(width / w, height / h)
        canvas.save()
        canvas.translate((width - w * scale) / 2f, (height - h * scale) / 2f)
        canvas.scale(scale, scale)
        frame(canvas, w, h)
        header(canvas, w)
        if (wide) landscape(canvas) else portrait(canvas)
        canvas.restore()
        val animated = state.phase == Phase.ANALYZING || state.phase == Phase.AWAITING_USER ||
            (state.phase == Phase.INSTALLING && state.progress < 0f)
        if (animated) postInvalidateDelayed(40L)
    }

    private fun landscape(c: Canvas) {
        info(c, RectF(28f, 112f, 556f, 472f), true)
        supportCard(c, RectF(580f, 112f, 932f, 218f))
        fingerprintCard(c, RectF(580f, 230f, 932f, 352f))
        infoCard(c, RectF(580f, 364f, 932f, 472f))
        statusLine(c, RectF(28f, 480f, 932f, 510f))
        buttons(c, RectF(28f, 518f, 370f, 580f), RectF(470f, 518f, 932f, 580f))
    }

    private fun portrait(c: Canvas) {
        info(c, RectF(16f, 92f, 404f, 398f), false)
        supportCard(c, RectF(16f, 408f, 404f, 498f))
        fingerprintCard(c, RectF(16f, 506f, 404f, 612f))
        infoCard(c, RectF(16f, 620f, 404f, 706f))
        statusLine(c, RectF(16f, 712f, 404f, 738f))
        buttons(c, RectF(16f, 746f, 166f, 796f), RectF(176f, 746f, 404f, 796f))
    }

    private fun frame(c: Canvas, w: Float, h: Float) {
        cut(RectF(4f, 4f, w - 4f, h - 4f), 24f)
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            0f, 0f, 0f, h, Color.argb(236, 3, 22, 36), Color.argb(230, 1, 10, 19), Shader.TileMode.CLAMP,
        )
        c.drawPath(path, paint)
        paint.shader = null
        stroke(c, CYAN, 2.4f, 10f)
        paint.style = Paint.Style.FILL
        paint.color = CYAN
        c.drawRect(30f, 3f, w * .24f, 7f, paint)
        c.drawRect(w * .62f, h - 7f, w - 30f, h - 3f, paint)
    }

    private fun header(c: Canvas, w: Float) {
        cube(c, if (wide) 58f else 38f, if (wide) 56f else 46f, if (wide) 27f else 19f)
        val x = if (wide) 100f else 66f
        text(c, "MUX PACKAGE INSTALLER", x, if (wide) 54f else 44f, if (wide) 29f else 20f, CYAN, true, glow = true)
        text(c, "Install • Manage • Explore", x, if (wide) 82f else 66f, if (wide) 17f else 12f, PALE)
        val size = if (wide) 54f else 34f
        val right = w - if (wide) 24f else 14f
        closeButton.set(right - size, if (wide) 26f else 24f, right, (if (wide) 26f else 24f) + size)
        panel(c, closeButton, 10f, CYAN, 70)
        val m = size * .34f
        line(c, closeButton.left + m, closeButton.top + m, closeButton.right - m, closeButton.bottom - m, CYAN, 3f)
        line(c, closeButton.right - m, closeButton.top + m, closeButton.left + m, closeButton.bottom - m, CYAN, 3f)
    }

    private fun info(c: Canvas, r: RectF, wide: Boolean) {
        panel(c, r, 18f, CYAN, 120)
        val d = state.details
        val size = if (wide) 116f else 78f
        val cx = r.left + if (wide) 100f else 62f
        val cy = r.top + if (wide) 96f else 66f

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = Color.argb(110, 0, 220, 250)
        c.drawCircle(cx, cy, size * .72f, paint)
        paint.strokeWidth = 3f
        paint.color = CYAN
        val arc = RectF(cx - size * .66f, cy - size * .66f, cx + size * .66f, cy + size * .66f)
        val spin = if (state.phase == Phase.ANALYZING) (SystemClock.uptimeMillis() % 1500L) * .24f else 0f
        c.drawArc(arc, 20f + spin, 90f, false, paint)
        c.drawArc(arc, 200f + spin, 60f, false, paint)

        val box = RectF(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2)
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(3, 26, 40)
        c.drawRoundRect(box, 18f, 18f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = CYAN
        paint.setShadowLayer(9f, 0f, 0f, CYAN)
        c.drawRoundRect(box, 18f, 18f, paint)
        paint.clearShadowLayer()
        val drawable = d?.icon
        if (drawable != null) {
            val inset = size * .10f
            drawable.setBounds(
                (box.left + inset).toInt(), (box.top + inset).toInt(),
                (box.right - inset).toInt(), (box.bottom - inset).toInt(),
            )
            drawable.draw(c)
        } else {
            icon(c, Icon.ANDROID, cx, cy, size * .58f, CYAN)
        }

        val tx = r.left + if (wide) 200f else 128f
        val tw = r.right - tx - 14f
        text(c, d?.name ?: "No APK selected", tx, r.top + if (wide) 70f else 46f, if (wide) 30f else 20f, PALE, true, max = tw)
        text(c, d?.packageName ?: "Select a package file", tx, r.top + if (wide) 102f else 70f, if (wide) 17f else 12f, PALE, max = tw)
        val version = "Version: ${d?.versionName ?: "—"}"
        paint.textSize = if (wide) 17f else 12f
        val pillWidth = min(tw, paint.measureText(version) * 1.08f + 32f)
        val pill = RectF(tx, r.top + if (wide) 120f else 84f, tx + pillWidth, r.top + if (wide) 156f else 110f)
        panel(c, pill, 8f, CYAN, 90)
        text(c, version, pill.left + 14f, pill.centerY() + if (wide) 6f else 4f, if (wide) 17f else 12f, CYAN, true, max = pillWidth - 24f)

        val top = r.top + if (wide) 204f else 146f
        line(c, r.left + 24f, top, r.right - 24f, top, Color.argb(140, 0, 200, 230), 1.2f)
        val max = d?.maxSdk
        val rows = listOf(
            Triple(Icon.ANDROID, "Minimum Android", d?.let { androidLabel(it.minSdk) } ?: "—"),
            if (max != null) Triple(Icon.ANDROID, "Maximum Android", androidLabel(max))
            else Triple(Icon.ANDROID, "Target Android", d?.let { androidLabel(it.targetSdk) } ?: "—"),
            Triple(Icon.DISK, "APK Size", d?.let { String.format(Locale.US, "%.1f MB", it.sizeBytes / 1048576.0) } ?: "—"),
        )
        var y = top + if (wide) 44f else 42f
        rows.forEach { (kind, label, value) ->
            icon(c, kind, r.left + if (wide) 52f else 32f, y - 6f, if (wide) 24f else 18f, CYAN)
            val s = if (wide) 18f else 13f
            text(c, label, r.left + if (wide) 86f else 54f, y, s, PALE)
            val vx = r.left + if (wide) 278f else 180f
            text(c, ":", vx, y, s, MUTED)
            text(c, value, vx + 20f, y, s, PALE, max = r.right - vx - 30f)
            y += if (wide) 44f else 44f
        }
    }

    private fun supportCard(c: Canvas, r: RectF) {
        val supported = state.details?.assessment?.deviceSupported
        val color = when (supported) { null -> MUTED; true -> GREEN; false -> RED }
        cardBase(c, r, Icon.PHONE, "Your Device Support", color)
        val x = r.left + 76f
        val value = when (supported) { null -> "NOT CHECKED"; true -> "SUPPORTED"; false -> "NOT SUPPORTED" }
        text(c, value, x, r.top + 56f, 20f, color, true, glow = true, max = r.right - x - 48f)
        text(c, androidLabel(android.os.Build.VERSION.SDK_INT), x, r.top + 78f, 12f, PALE, max = r.right - x - 12f)
        val bx = r.right - 28f
        val by = r.centerY() - 4f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = color
        c.drawCircle(bx, by, 15f, paint)
        if (color == GREEN) icon(c, Icon.CHECK, bx, by, 20f, color)
        else text(c, if (color == MUTED) "?" else "!", bx - 4f, by + 7f, 20f, color, true)
    }

    /** Identifies the file and its signer. It says nothing about whether the app is safe. */
    private fun fingerprintCard(c: Canvas, r: RectF) {
        val d = state.details
        val color = if (d?.signature == SignatureState.MISMATCH) RED else CYAN
        cardBase(c, r, Icon.SHIELD, "APK Fingerprint", color)
        val x = r.left + 76f
        val room = r.right - x - 12f
        val signer = when (d?.signature) {
            null -> "No APK selected"
            SignatureState.MATCH -> "Signer matches installed app"
            SignatureState.MISMATCH -> "Signer differs from installed app"
            SignatureState.UNKNOWN -> "Signature not readable"
            SignatureState.NOT_INSTALLED -> d.signerSha256?.let { "Signer ${it.take(16)}…" } ?: "Signature not readable"
        }
        text(c, signer, x, r.top + 48f, 13f, color, true, max = room)
        val hash = d?.sha256 ?: return
        text(c, "SHA-256", x, r.top + 66f, 11f, MUTED, max = room)
        hash.chunked(32).forEachIndexed { index, part ->
            text(c, part, x, r.top + 82f + index * 15f, 11f, PALE, max = room, mono = true)
        }
    }

    private fun infoCard(c: Canvas, r: RectF) {
        val a = state.details?.assessment
        val color = when {
            a == null -> CYAN
            a.blockers.isNotEmpty() -> RED
            a.warnings.isNotEmpty() -> AMBER
            else -> CYAN
        }
        cardBase(c, r, Icon.INFO, "Installation Info", color)
        val x = r.left + 76f
        wrapped(c, installInfo(), x, r.top + 46f, 13f, PALE, r.right - x - 14f, ((r.height() - 42f) / 17f).toInt())
    }

    private fun cardBase(c: Canvas, r: RectF, kind: Icon, title: String, color: Int) {
        panel(c, r, 14f, color, 120)
        icon(c, kind, r.left + 38f, r.centerY(), 42f, if (color == MUTED) CYAN else color)
        val x = r.left + 76f
        text(c, title, x, r.top + 26f, 14f, PALE, true, max = r.right - x - 14f)
    }

    private fun installInfo(): String {
        val d = state.details ?: return "Choose an APK to see what will happen."
        val a = d.assessment
        if (a.blockers.isNotEmpty()) return a.blockers.joinToString(" ")
        val what = when (a.relation) {
            Relation.NEW -> "New installation. Android will ask you to confirm."
            Relation.UPDATE -> "Update from ${d.installedVersionName}."
            Relation.REINSTALL -> "This version is already installed."
            Relation.DOWNGRADE -> "Older than the installed version."
        }
        return (listOf(what) + a.warnings).joinToString(" ")
    }

    private fun headline(): String = when (state.phase) {
        Phase.IDLE -> "SELECT AN APK TO INSPECT"
        Phase.ANALYZING -> "ANALYZING PACKAGE"
        Phase.READY -> if (state.details?.assessment?.blockers.isNullOrEmpty()) "READY" else "CANNOT INSTALL"
        Phase.STAGING -> "PREPARING PACKAGE"
        Phase.AWAITING_USER -> "AWAITING SYSTEM CONFIRMATION"
        Phase.INSTALLING -> if (state.wasUpdate) "UPDATING" else "INSTALLING"
        Phase.SUCCESS -> if (state.wasUpdate) "UPDATE COMPLETE" else "INSTALLATION COMPLETE"
        Phase.FAILED -> "FAILED"
    }

    private fun statusLine(c: Canvas, r: RectF) {
        val color = when (state.phase) {
            Phase.FAILED -> RED
            Phase.SUCCESS -> GREEN
            Phase.AWAITING_USER -> AMBER
            else -> CYAN
        }
        var label = headline()
        if (state.phase == Phase.STAGING) label += "  ${(state.progress * 100).toInt().coerceIn(0, 100)}%"
        if (state.message.isNotBlank()) label += " — ${state.message}"
        val bar = state.phase == Phase.STAGING || state.phase == Phase.INSTALLING ||
            state.phase == Phase.ANALYZING || state.phase == Phase.AWAITING_USER
        val lines = if (state.phase == Phase.FAILED) 2 else 1
        wrapped(c, label, r.left + 4f, r.top + if (lines == 2) 11f else 17f, if (wide) 14f else 11.5f, color, r.width() - 8f, lines, true)
        if (!bar) return
        val y = r.bottom - 4f
        line(c, r.left, y, r.right, y, Color.argb(70, 0, 200, 230), 4f)
        if (state.phase != Phase.AWAITING_USER && state.progress >= 0f) {
            line(c, r.left, y, r.left + r.width() * state.progress.coerceIn(0f, 1f), y, color, 4f)
        } else {
            val phase = (SystemClock.uptimeMillis() % 1400L) / 1400f
            val segment = r.width() * .25f
            val start = r.left + (r.width() - segment) * phase
            line(c, start, y, start + segment, y, color, 4f)
        }
    }

    private fun buttons(c: Canvas, left: RectF, right: RectF) {
        val blocked = state.details?.assessment?.blockers?.isNotEmpty() == true
        val relation = state.details?.assessment?.relation
        val verb = when (relation) {
            Relation.UPDATE -> "UPDATE"
            Relation.REINSTALL -> "REINSTALL"
            else -> "INSTALL"
        }
        val (title, kind) = when (state.phase) {
            Phase.IDLE -> "SELECT APK" to Icon.DOWNLOAD
            Phase.ANALYZING -> "ANALYZING" to Icon.INFO
            Phase.READY -> if (blocked) "OTHER APK" to Icon.DOWNLOAD else verb to Icon.DOWNLOAD
            Phase.STAGING -> "PREPARING" to Icon.DOWNLOAD
            Phase.AWAITING_USER -> "CONFIRM" to Icon.CHECK
            Phase.INSTALLING -> (if (state.wasUpdate) "UPDATING" else "INSTALLING") to Icon.DOWNLOAD
            Phase.SUCCESS -> "OPEN" to Icon.OPEN
            Phase.FAILED -> if (state.details == null || blocked) "SELECT APK" to Icon.DOWNLOAD else "RETRY" to Icon.DOWNLOAD
        }
        primaryEnabled = state.phase != Phase.ANALYZING && state.phase != Phase.STAGING && state.phase != Phase.INSTALLING
        secondaryEnabled = true
        val dismiss = when (state.phase) {
            Phase.SUCCESS -> "DONE"
            Phase.INSTALLING -> "HIDE"
            Phase.FAILED -> "CLOSE"
            else -> "CANCEL"
        }
        secondary.set(left)
        primary.set(right)
        button(c, secondary, dismiss, if (state.phase == Phase.SUCCESS) Icon.CHECK else Icon.CANCEL, main = false, enabled = secondaryEnabled)
        button(c, primary, title, kind, main = true, enabled = primaryEnabled)
    }

    private fun button(c: Canvas, r: RectF, title: String, kind: Icon, main: Boolean, enabled: Boolean) {
        val color = if (enabled) CYAN else MUTED
        cut(r, 16f)
        paint.style = Paint.Style.FILL
        paint.color = if (main && enabled) Color.argb(150, 0, 110, 170) else Color.argb(70, 0, 110, 150)
        c.drawPath(path, paint)
        stroke(c, color, if (main) 3f else 1.6f, if (main && enabled) 14f else 0f)
        val wideButton = r.height() > 55f
        val size = if (wideButton) 24f else 16f
        paint.textSize = size
        paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        val iconSize = size * 1.3f
        val gap = size * .7f
        val start = r.centerX() - (iconSize + gap + paint.measureText(title)) / 2f
        icon(c, kind, start + iconSize / 2, r.centerY(), iconSize, if (main && enabled) Color.WHITE else color)
        text(c, title, start + iconSize + gap, r.centerY() + size * .36f, size, if (main && enabled) Color.WHITE else color, true)
    }

    // ---- primitives ----

    private fun cut(r: RectF, corner: Float) {
        path.reset()
        path.moveTo(r.left + corner, r.top)
        path.lineTo(r.right - corner, r.top)
        path.lineTo(r.right, r.top + corner)
        path.lineTo(r.right, r.bottom - corner)
        path.lineTo(r.right - corner, r.bottom)
        path.lineTo(r.left + corner, r.bottom)
        path.lineTo(r.left, r.bottom - corner)
        path.lineTo(r.left, r.top + corner)
        path.close()
    }

    private fun stroke(c: Canvas, color: Int, width: Float, glow: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.color = color
        if (glow > 0f) paint.setShadowLayer(glow, 0f, 0f, color)
        c.drawPath(path, paint)
        paint.clearShadowLayer()
    }

    private fun panel(c: Canvas, r: RectF, corner: Float, tint: Int, alpha: Int) {
        cut(r, corner)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(alpha, Color.red(tint) / 9, Color.green(tint) / 6, Color.blue(tint) / 5)
        c.drawPath(path, paint)
        stroke(c, Color.argb(210, Color.red(tint), Color.green(tint), Color.blue(tint)), 1.5f, 6f)
    }

    private fun line(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, width: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.color = color
        c.drawLine(x1, y1, x2, y2, paint)
    }

    private fun prepareText(size: Float, color: Int, bold: Boolean, mono: Boolean = false) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.textSize = size
        paint.typeface = Typeface.create(if (mono) "monospace" else "sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun ellipsize(s: String, max: Float): String {
        if (paint.measureText(s) <= max) return s
        var end = s.length
        while (end > 0 && paint.measureText(s, 0, end) + paint.measureText("…") > max) end--
        return s.substring(0, end).trimEnd() + "…"
    }

    private fun text(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int,
        bold: Boolean = false, glow: Boolean = false, max: Float = Float.MAX_VALUE, mono: Boolean = false,
    ) {
        prepareText(size, color, bold, mono)
        if (glow) paint.setShadowLayer(8f, 0f, 0f, color)
        c.drawText(ellipsize(s, max), x, y, paint)
        paint.clearShadowLayer()
    }

    private fun wrapped(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int,
        max: Float, maxLines: Int, bold: Boolean = false,
    ) {
        prepareText(size, color, bold)
        var rest = s.trim()
        var line = 0
        while (rest.isNotEmpty() && line < maxLines) {
            var count = paint.breakText(rest, true, max, null).coerceAtLeast(1)
            if (count < rest.length) {
                val space = rest.lastIndexOf(' ', count)
                if (space > 0) count = space
            }
            val last = line == maxLines - 1
            val out = if (last) ellipsize(rest, max) else rest.substring(0, count)
            c.drawText(out, x, y + line * size * 1.3f, paint)
            rest = rest.substring(count).trimStart()
            line++
        }
    }

    private fun cube(c: Canvas, cx: Float, cy: Float, r: Float) {
        fun poly(vararg p: Float) {
            path.reset()
            path.moveTo(cx + p[0] * r, cy + p[1] * r)
            for (i in 2 until p.size step 2) path.lineTo(cx + p[i] * r, cy + p[i + 1] * r)
            path.close()
        }
        poly(0f, -1f, .87f, -.5f, .87f, .5f, 0f, 1f, -.87f, .5f, -.87f, -.5f)
        stroke(c, CYAN, r * .18f, 8f)
        poly(0f, -.5f, .43f, -.25f, 0f, 0f, -.43f, -.25f)
        stroke(c, CYAN, r * .12f, 0f)
        line(c, cx, cy, cx, cy + r * .6f, CYAN, r * .14f)
    }

    private fun icon(c: Canvas, kind: Icon, cx: Float, cy: Float, s: Float, color: Int) {
        val u = s / 24f
        fun l(x1: Float, y1: Float, x2: Float, y2: Float) =
            line(c, cx + x1 * u, cy + y1 * u, cx + x2 * u, cy + y2 * u, color, 2.2f * u)
        fun ring(radius: Float) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.2f * u
            paint.color = color
            c.drawCircle(cx, cy, radius * u, paint)
        }
        fun fill(left: Float, top: Float, right: Float, bottom: Float, radius: Float) {
            paint.style = Paint.Style.FILL
            paint.color = color
            c.drawRoundRect(cx + left * u, cy + top * u, cx + right * u, cy + bottom * u, radius * u, radius * u, paint)
        }
        paint.strokeCap = Paint.Cap.ROUND
        when (kind) {
            Icon.PHONE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.4f * u
                paint.color = color
                c.drawRoundRect(cx - 7 * u, cy - 11 * u, cx + 7 * u, cy + 11 * u, 3 * u, 3 * u, paint)
                l(-2f, 7.5f, 2f, 7.5f)
            }
            Icon.SHIELD -> {
                path.reset()
                path.moveTo(cx, cy - 12 * u)
                path.lineTo(cx + 10 * u, cy - 8 * u)
                path.quadTo(cx + 10 * u, cy + 7 * u, cx, cy + 12 * u)
                path.quadTo(cx - 10 * u, cy + 7 * u, cx - 10 * u, cy - 8 * u)
                path.close()
                stroke(c, color, 2.4f * u, 0f)
                l(-4f, 0f, -1f, 3f)
                l(-1f, 3f, 5f, -4f)
            }
            Icon.INFO -> { ring(11f); l(0f, -1f, 0f, 6f); l(0f, -6f, 0f, -5.5f) }
            Icon.ANDROID -> {
                paint.style = Paint.Style.FILL
                paint.color = color
                c.drawArc(cx - 8 * u, cy - 10 * u, cx + 8 * u, cy + 4 * u, 180f, 180f, true, paint)
                fill(-8f, -2f, 8f, 8f, 2f)
                fill(-12f, -2f, -9.5f, 6f, 1.2f)
                fill(9.5f, -2f, 12f, 6f, 1.2f)
                fill(-5f, 8f, -1.8f, 12f, 1.2f)
                fill(1.8f, 8f, 5f, 12f, 1.2f)
                l(-4f, -9f, -6f, -12f)
                l(4f, -9f, 6f, -12f)
            }
            Icon.DISK -> {
                listOf(-7f, 0f, 7f).forEach { fill(-9f, it - 2.8f, 9f, it + 2.8f, 2.8f) }
            }
            Icon.CANCEL -> { ring(11f); l(-4f, -4f, 4f, 4f); l(4f, -4f, -4f, 4f) }
            Icon.DOWNLOAD -> { l(0f, -11f, 0f, 4f); l(-6f, -2f, 0f, 4f); l(6f, -2f, 0f, 4f); l(-9f, 10f, 9f, 10f) }
            Icon.CHECK -> { l(-7f, 0f, -2f, 5f); l(-2f, 5f, 7f, -5f) }
            Icon.OPEN -> { l(-9f, -7f, -9f, 9f); l(-9f, 9f, 7f, 9f); l(-1f, 1f, 9f, -9f); l(2f, -9f, 9f, -9f); l(9f, -9f, 9f, -2f) }
        }
        paint.strokeCap = Paint.Cap.BUTT
    }

    // ---- touch: a press must start and end on the same control ----

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val (w, h) = designSize(wide)
        val scale = min(width / w, height / h)
        val x = (event.x - (width - w * scale) / 2f) / scale
        val y = (event.y - (height - h * scale) / 2f) / scale
        val hit = listOf(primary, secondary, closeButton).firstOrNull { it.contains(x, y) }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> pressed = hit
            MotionEvent.ACTION_CANCEL -> pressed = null
            MotionEvent.ACTION_UP -> {
                if (hit != null && hit === pressed) {
                    performClick()
                    when {
                        hit === primary -> if (primaryEnabled) onPrimary?.invoke()
                        hit === secondary -> if (secondaryEnabled) onSecondary?.invoke()
                        else -> onClose?.invoke()
                    }
                }
                pressed = null
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()
}

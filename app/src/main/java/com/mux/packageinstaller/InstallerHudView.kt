package com.mux.packageinstaller

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

class InstallerHudView(context: Context) : View(context) {
    private val cyan = Color.rgb(0, 220, 250)
    private val pale = Color.rgb(190, 239, 255)
    private val green = Color.rgb(0, 238, 125)
    private val muted = Color.rgb(91, 166, 190)
    private val dark = Color.rgb(2, 14, 23)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var d: ApkDetails? = null
    private var headline = "MUX PACKAGE INSTALLER"
    private var message = "SELECT AN APK TO INSPECT"
    private var action = "SELECT APK"
    private var progress = -1f
    private var completed = false
    private var busy = false
    var onInstall: (() -> Unit)? = null
    var onCancel: (() -> Unit)? = null
    var onOpen: (() -> Unit)? = null
    var onDone: (() -> Unit)? = null
    private var primary = RectF()
    private var secondary = RectF()
    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }

    fun setState(title: String, subtitle: String, button: String) {
        headline = title; message = subtitle; action = button
        completed = false; busy = false; progress = -1f; invalidate()
    }
    fun setDetails(value: ApkDetails) {
        d = value
        headline = if (value.installed) "INSTALLED APP DETECTED" else "PACKAGE ANALYSIS COMPLETE"
        message = if (value.installed) "Installed version: ${value.installedVersion}" else "PACKAGE READY FOR INSTALLATION"
        action = if (value.installed) "UPDATE" else "INSTALL"
        completed = false; busy = false; progress = -1f; invalidate()
    }
    fun setInstalling(value: Float, title: String) {
        headline = title; message = "STAGING PACKAGE FOR ANDROID INSTALLER"
        action = "INSTALLING"; busy = true; completed = false; progress = value; invalidate()
    }
    fun setProgress(value: Float) { progress = value.coerceIn(0f, 1f); invalidate() }
    fun setWaitingForConfirmation() {
        headline = "AWAITING SYSTEM CONFIRMATION"; message = "CONFIRM THE INSTALLATION IN ANDROID"
        action = "WAITING"; busy = true; progress = maxOf(progress, .82f); invalidate()
    }
    fun setInstalled() {
        headline = "INSTALLATION COMPLETE"; message = "PACKAGE INSTALLED SUCCESSFULLY"
        action = "OPEN"; busy = false; completed = true; progress = 1f; invalidate()
    }
    fun setFailure(reason: String) {
        headline = "INSTALLATION FAILED"; message = reason.take(80)
        action = "RETRY"; busy = false; completed = false; progress = -1f; invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val wide = width > height
        val baseW = if (wide) 900f else 420f
        val baseH = if (wide) 520f else 760f
        val scale = min(width / baseW, height / baseH)
        canvas.save()
        canvas.translate((width - baseW * scale) / 2f, (height - baseH * scale) / 2f)
        canvas.scale(scale, scale)
        p.style = Paint.Style.FILL; p.color = Color.TRANSPARENT
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = cyan; p.setShadowLayer(13f, 0f, 0f, cyan)
        val frame = Path().apply {
            moveTo(18f, 0f); lineTo(baseW - 18f, 0f); lineTo(baseW, 18f); lineTo(baseW, baseH - 18f)
            lineTo(baseW - 18f, baseH); lineTo(18f, baseH); lineTo(0f, baseH - 18f); lineTo(0f, 18f); close()
        }
        canvas.drawPath(frame, p); p.clearShadowLayer()
        p.style = Paint.Style.FILL; p.color = cyan; canvas.drawRect(22f, 18f, 150f, 21f, p)
        text(canvas, "MUX PACKAGE INSTALLER", 28f, 49f, if (wide) 24f else 19f, cyan, true, true)
        text(canvas, "INSTALL  /  INSPECT  /  SECURE", 29f, 72f, if (wide) 13f else 10f, pale, false)
        text(canvas, "v1.0.0", baseW - 88f, 48f, 14f, muted, true)
        line(canvas, 22f, 91f, baseW - 22f, 91f, muted)
        if (wide) landscape(canvas) else portrait(canvas)
        canvas.restore()
    }

    private fun landscape(c: Canvas) {
        val left = RectF(22f, 110f, 486f, 426f); val right = RectF(506f, 110f, 878f, 426f)
        panel(c, left); panel(c, right); packageInfo(c, left, true); statusCards(c, right)
        buttons(c, 900f, 520f, true)
    }
    private fun portrait(c: Canvas) {
        val info = RectF(16f, 104f, 404f, 354f); panel(c, info); packageInfo(c, info, false)
        val top = 366f; val h = 78f; val w = 388f
        status(c, RectF(16f, top, w, top + h), "DEVICE COMPATIBILITY",
            when { d == null -> "NOT CHECKED"; d!!.supported -> "SUPPORTED"; else -> "NOT SUPPORTED" }, if (d?.supported == true) green else cyan)
        status(c, RectF(16f, top + 86f, w, top + 86f + h), "APK FILE INTEGRITY",
            when { d == null -> "WAITING FOR APK"; d!!.zipValid -> "ARCHIVE STRUCTURE VALID"; else -> "INVALID ARCHIVE" }, if (d?.zipValid == true) green else muted)
        status(c, RectF(16f, top + 172f, w, top + 172f + h), "MALWARE SCAN", "NO ANTIVIRUS ENGINE", muted)
        text(c, headline, 24f, 654f, 12f, cyan, true)
        text(c, message.take(48), 24f, 674f, 10f, muted, false)
        buttons(c, 420f, 760f, false)
    }
    private fun packageInfo(c: Canvas, r: RectF, wide: Boolean) {
        val size = if (wide) 88f else 64f; val x = r.left + if (wide) 24f else 18f
        val y = r.top + if (wide) 34f else 20f; val icon = RectF(x, y, x + size, y + size)
        p.style = Paint.Style.FILL; p.color = Color.rgb(4, 30, 44); c.drawRoundRect(icon, 8f, 8f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = cyan; p.setShadowLayer(9f, 0f, 0f, cyan)
        c.drawRoundRect(icon, 8f, 8f, p); p.clearShadowLayer()
        d?.icon?.let { it.setBounds((icon.left + 7).toInt(), (icon.top + 7).toInt(), (icon.right - 7).toInt(), (icon.bottom - 7).toInt()); it.draw(c) }
            ?: text(c, "APK", x + 14f, y + size / 2 + 7f, 16f, cyan, true)
        val tx = x + size + 14f
        text(c, d?.name ?: "No APK selected", tx, y + 23f, if (wide) 22f else 17f, pale, true)
        text(c, d?.packageName ?: "SELECT A PACKAGE FILE", tx, y + 45f, if (wide) 12f else 9f, cyan, false)
        text(c, "VERSION  ${d?.version ?: "—"}", tx, y + 68f, if (wide) 14f else 11f, cyan, true)
        val sep = y + size + 24f; line(c, r.left + 18f, sep, r.right - 18f, sep, muted)
        val rows = listOf("MIN ANDROID" to (d?.minAndroid ?: "—"), "MAX ANDROID" to (d?.maxAndroid ?: "—"),
            "TARGET SDK" to (d?.targetAndroid ?: "—"), "APK SIZE" to (d?.size ?: "—"))
        var yy = sep + if (wide) 31f else 28f
        rows.forEach { (a, b) ->
            text(c, a, r.left + 20f, yy, if (wide) 12f else 10f, muted, true)
            text(c, b, r.left + if (wide) 178f else 148f, yy, if (wide) 14f else 11f, pale, false)
            yy += if (wide) 34f else 31f
        }
    }
    private fun statusCards(c: Canvas, r: RectF) {
        val x = r.left + 16f; val w = r.width() - 32f
        status(c, RectF(x, r.top + 16f, x + w, r.top + 104f), "YOUR DEVICE SUPPORT",
            when { d == null -> "NOT CHECKED"; d!!.supported -> "SUPPORTED"; else -> "NOT SUPPORTED" }, if (d?.supported == true) green else cyan)
        status(c, RectF(x, r.top + 116f, x + w, r.top + 204f), "BASIC FILE CHECK",
            when { d == null -> "WAITING FOR APK"; d!!.zipValid -> "APK CONTAINER VALID"; else -> "INVALID ARCHIVE" }, if (d?.zipValid == true) green else muted)
        status(c, RectF(x, r.top + 216f, x + w, r.top + 304f), "MALWARE SCAN", "NO ANTIVIRUS ENGINE", muted)
    }
    private fun status(c: Canvas, r: RectF, title: String, value: String, color: Int) {
        panel(c, r); text(c, title, r.left + 13f, r.top + 25f, 11f, pale, false)
        text(c, value, r.left + 13f, r.top + 57f, 16f, color, true, true)
    }
    private fun buttons(c: Canvas, w: Float, h: Float, wide: Boolean) {
        val y = h - if (wide) 70f else 52f; val bh = if (wide) 50f else 42f
        val margin = if (wide) 22f else 16f; val gap = 10f
        val lw = if (completed) (w - margin * 2 - gap) * .32f else (w - margin * 2 - gap) * .42f
        secondary = RectF(margin, y, margin + lw, y + bh); primary = RectF(secondary.right + gap, y, w - margin, y + bh)
        button(c, secondary, if (completed) "DONE" else "CANCEL", false); button(c, primary, action, true)
        if (busy) {
            val bar = RectF(margin, y - 30f, w - margin, y - 5f)
            p.style = Paint.Style.FILL; p.color = Color.argb(70, 0, 180, 220); c.drawRect(bar, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f; p.color = cyan
            p.setShadowLayer(9f, 0f, 0f, cyan); c.drawRect(bar, p); p.clearShadowLayer()
            p.style = Paint.Style.FILL; p.color = cyan
            p.textSize = 12f; p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            val label = if (headline.contains("UPDAT", true)) "UPDATING" else "INSTALLING"
            val labelWidth = p.measureText(label)
            c.drawText(label, bar.centerX() - labelWidth / 2f, bar.centerY() + 4f, p)
            if (progress >= 0f) {
                p.color = cyan; p.setShadowLayer(8f, 0f, 0f, cyan)
                c.drawRect(bar.left + 2f, bar.bottom - 3f,
                    bar.left + 2f + (bar.width() - 4f) * progress.coerceIn(0f, 1f), bar.bottom - 1f, p)
                p.clearShadowLayer()
            } else {
                val phase = (android.os.SystemClock.uptimeMillis() % 1200L) / 1200f
                val segment = bar.width() * .28f
                val left = bar.left + (bar.width() - segment) * phase
                p.color = cyan; p.setShadowLayer(9f, 0f, 0f, cyan)
                c.drawRect(left, bar.bottom - 4f, left + segment, bar.bottom - 1f, p); p.clearShadowLayer()
                postInvalidateDelayed(35L)
            }
        }
    }
    private fun button(c: Canvas, r: RectF, title: String, main: Boolean) {
        p.style = Paint.Style.FILL; p.color = if (main) Color.argb(75, 0, 150, 190) else Color.argb(28, 0, 190, 230); c.drawRoundRect(r, 3f, 3f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = if (main) 2.4f else 1.4f; p.color = cyan
        if (main) p.setShadowLayer(9f, 0f, 0f, cyan)
        c.drawRoundRect(r, 3f, 3f, p); p.clearShadowLayer()
        val size = if (r.height() < 45f) 14f else 18f
        p.style = Paint.Style.FILL; p.textSize = size; p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        p.color = cyan; c.drawText(title, r.centerX() - p.measureText(title) / 2f, r.centerY() + size / 3f, p)
    }
    private fun panel(c: Canvas, r: RectF) {
        val path = Path().apply {
            moveTo(r.left + 13f, r.top); lineTo(r.right - 13f, r.top); lineTo(r.right, r.top + 13f)
            lineTo(r.right, r.bottom - 13f); lineTo(r.right - 13f, r.bottom); lineTo(r.left + 13f, r.bottom)
            lineTo(r.left, r.bottom - 13f); lineTo(r.left, r.top + 13f); close()
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f; p.color = cyan; p.setShadowLayer(7f, 0f, 0f, cyan)
        c.drawPath(path, p); p.clearShadowLayer()
    }
    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean, glow: Boolean = false) {
        p.style = Paint.Style.FILL; p.color = color; p.textSize = size
        p.typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        if (glow) p.setShadowLayer(7f, 0f, 0f, color)
        c.drawText(s, x, y, p); p.clearShadowLayer()
    }
    private fun line(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int) {
        p.style = Paint.Style.STROKE; p.strokeWidth = 1f; p.color = color; c.drawLine(x1, y1, x2, y2, p)
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val wide = width > height; val bw = if (wide) 900f else 420f; val bh = if (wide) 520f else 760f
            val scale = min(width / bw, height / bh)
            val x = (event.x - (width - bw * scale) / 2f) / scale
            val y = (event.y - (height - bh * scale) / 2f) / scale
            if (primary.contains(x, y)) { if (completed) onOpen?.invoke() else if (!busy) onInstall?.invoke() }
            else if (secondary.contains(x, y)) { if (completed) onDone?.invoke() else if (!busy) onCancel?.invoke() }
        }
        return true
    }
}
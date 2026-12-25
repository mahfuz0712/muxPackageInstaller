package com.mux.packageinstaller

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

class InstallerHudView(context: Context) : View(context) {
    private val cyan = Color.rgb(0, 213, 245)
    private val pale = Color.rgb(178, 235, 255)
    private val green = Color.rgb(0, 235, 115)
    private val muted = Color.rgb(82, 159, 184)
    private val dark = Color.rgb(3, 17, 27)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var d: ApkDetails? = null
    private var headline = "MUX PACKAGE INSTALLER"
    private var message = "Choose an APK file to inspect."
    private var action = "SELECT APK"
    var onInstall: (() -> Unit)? = null
    var onCancel: (() -> Unit)? = null
    private var install = RectF()
    private var cancel = RectF()

    fun setDetails(value: ApkDetails) {
        d = value; headline = "PACKAGE ANALYSIS COMPLETE"
        message = "Review package details before installation."; action = "INSTALL"; invalidate()
    }
    fun setState(title: String, subtitle: String, value: ApkDetails?, button: String = "INSTALL") {
        headline = title; message = subtitle; if (value != null) d = value
        action = button; invalidate()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val wide = w > h
        val scale = min(w / 900f, h / if (wide) 520f else 760f).coerceAtLeast(.55f)
        c.save(); c.scale(scale, scale)
        val cw = w / scale; val ch = h / scale
        p.color = Color.rgb(2, 9, 16); p.style = Paint.Style.FILL; c.drawRect(0f, 0f, cw, ch, p)
        p.color = cyan; p.style = Paint.Style.STROKE; p.strokeWidth = 2f
        val frame = Path().apply {
            moveTo(20f, 0f); lineTo(cw - 20f, 0f); lineTo(cw, 20f); lineTo(cw, ch - 20f)
            lineTo(cw - 20f, ch); lineTo(20f, ch); lineTo(0f, ch - 20f); lineTo(0f, 20f); close()
        }
        c.drawPath(frame, p)
        p.style = Paint.Style.FILL; c.drawRect(20f, 18f, 150f, 22f, p)
        label(c, "MUX PACKAGE INSTALLER", 30f, 50f, 24f, cyan, true)
        label(c, "INSTALL  /  INSPECT  /  SECURE", 30f, 75f, 13f, pale, false)
        stroke(c, 22f, 91f, cw - 22f, 91f, muted)
        label(c, "v1.0.0", cw - 92f, 50f, 14f, muted, true)
        if (wide) drawWide(c, cw, ch) else drawTall(c, cw, ch)
        c.restore()
    }

    private fun drawWide(c: Canvas, w: Float, h: Float) {
        val bottom = h - 86f
        val left = RectF(22f, 112f, w * .51f, bottom)
        val right = RectF(w * .53f, 112f, w - 22f, bottom)
        panel(c, left); panel(c, right); packageInfo(c, left, true); statuses(c, right, true); actions(c, w, h)
    }

    private fun drawTall(c: Canvas, w: Float, h: Float) {
        val r = RectF(18f, 108f, w - 18f, h - 86f)
        panel(c, r); packageInfo(c, r, false); statuses(c, r, false); actions(c, w, h)
    }

    private fun packageInfo(c: Canvas, r: RectF, wide: Boolean) {
        val x = r.left + 24f; val y = r.top + 42f
        val icon = RectF(x, y, x + 88f, y + 88f)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = cyan; c.drawRoundRect(icon, 10f, 10f, p)
        d?.icon?.let { it.setBounds((icon.left + 10).toInt(), (icon.top + 10).toInt(), (icon.right - 10).toInt(), (icon.bottom - 10).toInt()); it.draw(c) }
            ?: label(c, "APK", x + 22f, y + 52f, 20f, cyan, true)
        val tx = x + 106f
        label(c, d?.name ?: "No package selected", tx, y + 28f, 22f, pale, true)
        label(c, d?.packageName ?: "Open an APK file to begin", tx, y + 55f, 12f, cyan, false)
        label(c, "VERSION  ${d?.version ?: "—"}", tx, y + 82f, 14f, cyan, true)
        stroke(c, x, y + 112f, r.right - 20f, y + 112f, muted)
        val rows = listOf("MINIMUM ANDROID" to (d?.minAndroid ?: "—"), "MAXIMUM ANDROID" to (d?.maxAndroid ?: "—"), "TARGET ANDROID" to (d?.targetAndroid ?: "—"), "APK SIZE" to (d?.size ?: "—"))
        var yy = y + 145f
        rows.forEach { (a, b) -> label(c, a, x + 4f, yy, 12f, muted, true); label(c, b, x + 178f, yy, 14f, pale, false); yy += 34f }
        if (!wide) { label(c, headline, x, yy + 18f, 14f, cyan, true); label(c, message.take(50), x, yy + 43f, 11f, muted, false) }
    }

    private fun statuses(c: Canvas, r: RectF, wide: Boolean) {
        val x = if (wide) r.left + 16f else r.left + 22f
        var y = if (wide) r.top + 16f else r.top + 370f
        val cw = r.width() - 32f; val ch = if (wide) 88f else 74f
        val compatibility = when { d == null -> "NOT CHECKED"; d!!.supported -> "SUPPORTED"; else -> "NOT SUPPORTED" }
        card(c, RectF(x, y, x + cw, y + ch), "YOUR DEVICE SUPPORT", compatibility, if (d?.supported == true) green else cyan)
        y += ch + 10f
        val archive = when { d == null -> "WAITING FOR APK"; d!!.zipValid -> "APK CONTAINER VALID"; else -> "INVALID ARCHIVE" }
        card(c, RectF(x, y, x + cw, y + ch), "BASIC FILE CHECK", archive, if (d?.zipValid == true) green else muted)
        y += ch + 10f
        card(c, RectF(x, y, x + cw, y + ch), "MALWARE SCAN", "NO SCANNER AVAILABLE", muted)
        if (!wide) label(c, "A valid ZIP header is not a virus scan.", x + 2f, y + ch + 17f, 10f, muted, false)
    }

    private fun card(c: Canvas, r: RectF, title: String, value: String, color: Int) {
        panel(c, r); label(c, title, r.left + 14f, r.top + 24f, 11f, pale, false)
        label(c, value, r.left + 14f, r.top + 52f, 16f, color, true)
    }

    private fun actions(c: Canvas, w: Float, h: Float) {
        val y = h - 70f; val total = w - 44f
        cancel = RectF(22f, y, 22f + total * .42f, y + 50f)
        install = RectF(cancel.right + 12f, y, w - 22f, y + 50f)
        button(c, cancel, "CANCEL", false); button(c, install, action, true)
    }

    private fun button(c: Canvas, r: RectF, title: String, primary: Boolean) {
        p.style = Paint.Style.FILL; p.color = if (primary) Color.rgb(0, 42, 64) else dark; c.drawRoundRect(r, 4f, 4f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = if (primary) 3f else 1.5f; p.color = cyan; c.drawRoundRect(r, 4f, 4f, p)
        label(c, title, r.centerX() - title.length * 5.4f, r.centerY() + 7f, 18f, cyan, true)
    }

    private fun panel(c: Canvas, r: RectF) {
        p.style = Paint.Style.FILL; p.color = dark; c.drawRect(r, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f; p.color = cyan
        val shape = Path().apply {
            moveTo(r.left + 13f, r.top); lineTo(r.right - 13f, r.top); lineTo(r.right, r.top + 13f)
            lineTo(r.right, r.bottom - 13f); lineTo(r.right - 13f, r.bottom); lineTo(r.left + 13f, r.bottom)
            lineTo(r.left, r.bottom - 13f); lineTo(r.left, r.top + 13f); close()
        }
        c.drawPath(shape, p)
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean) {
        p.style = Paint.Style.FILL; p.color = color; p.textSize = size
        p.typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        c.drawText(s, x, y, p)
    }
    private fun stroke(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int) {
        p.style = Paint.Style.STROKE; p.strokeWidth = 1f; p.color = color; c.drawLine(x1, y1, x2, y2, p)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val scale = min(width / 900f, height / if (width > height) 520f else 760f).coerceAtLeast(.55f)
            val x = event.x / scale; val y = event.y / scale
            if (install.contains(x, y)) onInstall?.invoke() else if (cancel.contains(x, y)) onCancel?.invoke()
        }
        return true
    }
}
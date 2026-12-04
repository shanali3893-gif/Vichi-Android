package com.vichi.assistant

import android.content.Context
import android.graphics.*
import android.view.View

class VichiOrbView(ctx: Context) : View(ctx) {
    private var busy = false
    private var tag = ""
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arcRect = RectF()
    private val vPath = Path()

    fun setState(label: String, isBusy: Boolean) {
        busy = isBusy
        tag = label.take(3)
        postInvalidate()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f; val r = (minOf(w, h) / 2f) * 0.90f
        val accent = Color.parseColor(if (busy) "#FFB300" else "#00E5FF")

        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r, intArrayOf(Color.parseColor("#CC0A2233"), Color.parseColor("#E6020810"), Color.argb(180, Color.red(accent), Color.green(accent), Color.blue(accent))), floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, p)
        p.shader = null

        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx - r * 0.32f, cy - r * 0.36f, r * 0.65f, Color.argb(115, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r * 0.92f, p)
        p.shader = null

        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.08f; p.color = accent
        c.drawCircle(cx, cy, r * 0.94f, p)

        // V.I.C.H.I Metallic V + Orbit Ring
        vPath.reset()
        vPath.moveTo(cx - r * 0.40f, cy - r * 0.28f)
        vPath.lineTo(cx, cy + r * 0.42f)
        vPath.lineTo(cx + r * 0.40f, cy - r * 0.28f)
        p.strokeWidth = r * 0.14f; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        p.color = Color.parseColor("#E6F7FF")
        c.drawPath(vPath, p)

        p.strokeWidth = r * 0.06f; p.color = accent
        arcRect.set(cx - r * 0.65f, cy - r * 0.18f, cx + r * 0.65f, cy + r * 0.34f)
        c.save(); c.rotate(-18f, cx, cy); c.drawArc(arcRect, 15f, 165f, false, p); c.restore()

        if (busy && tag.isNotEmpty()) {
            p.style = Paint.Style.FILL; p.color = accent; p.textSize = r * 0.32f; p.textAlign = Paint.Align.CENTER
            c.drawText(tag, cx, cy + r * 0.78f, p)
        }
    }
}

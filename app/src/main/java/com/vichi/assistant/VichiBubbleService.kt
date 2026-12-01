package com.vichi.assistant

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.abs

class VichiBubbleService : Service() {

    companion object {
        @Volatile var isRunning = false
        @Volatile var activeBubble: VichiBubbleService? = null
    }

    private var wm: WindowManager? = null
    private var bubble: TextView? = null
    private var params: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        isRunning = true
        activeBubble = this
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val d = resources.displayMetrics.density
        val size = (54 * d).toInt()

        bubble = TextView(this).apply {
            text = "V"
            textSize = 18f
            setTextColor(Color.parseColor("#00E5FF"))
            gravity = Gravity.CENTER
            background = makeCircle("#00E5FF", d)
            elevation = 10f * d
        }

        params = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = (220 * d).toInt()
        }

        var initX = 0; var initY = 0; var touchX = 0f; var touchY = 0f
        bubble?.setOnTouchListener { _, ev ->
            val p = params ?: return@setOnTouchListener false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = p.x; initY = p.y
                    touchX = ev.rawX; touchY = ev.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = initX + (ev.rawX - touchX).toInt()
                    p.y = initY + (ev.rawY - touchY).toInt()
                    wm?.updateViewLayout(bubble, p)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (abs(ev.rawX - touchX) < 12 && abs(ev.rawY - touchY) < 12) {
                        onBubbleTapped()
                    }
                    true
                }
                else -> false
            }
        }
        wm?.addView(bubble, params)
    }

    private fun makeCircle(strokeHex: String, d: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#E6020A12"))
            setStroke((2.5f * d).toInt(), Color.parseColor(strokeHex))
        }
    }

    private fun onBubbleTapped() {
        val act = MainActivity.activeInstance
        if (act != null) {
            act.evalJs("window.__onBubbleTap && window.__onBubbleTap();")
        }
        val i = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("wake_triggered", true)
            putExtra("wake_cmd", "")
        }
        try { startActivity(i) } catch (_: Exception) {}
    }

    fun setBubbleState(label: String, busy: Boolean) {
        val b = bubble ?: return
        b.post {
            val d = resources.displayMetrics.density
            val hex = if (busy) "#FFB300" else "#00E5FF"
            b.text = label.take(3).ifBlank { "V" }
            b.setTextColor(Color.parseColor(hex))
            b.background = makeCircle(hex, d)
        }
    }

    override fun onDestroy() {
        isRunning = false
        if (activeBubble === this) activeBubble = null
        bubble?.let { try { wm?.removeView(it) } catch (_: Exception) {} }
        bubble = null
        MainActivity.activeInstance?.evalJs("window.__onBubbleState && window.__onBubbleState(false);")
        super.onDestroy()
    }
}

package com.vichi.assistant

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.*
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

class VichiBubbleService : Service() {

    companion object {
        @Volatile var isRunning = false
        @Volatile var activeBubble: VichiBubbleService? = null
    }

    private var wm: WindowManager? = null
    private var root: LinearLayout? = null
    private var orb: TextView? = null
    private var hud: LinearLayout? = null
    private var statusTv: TextView? = null
    private var confirmRow: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var d = 1f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        isRunning = true; activeBubble = this
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        d = resources.displayMetrics.density
        val orbSize = (50 * d).toInt()

        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        orb = TextView(this).apply {
            text = "V"; textSize = 17f; gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#00E5FF"))
            background = circleBg("#00E5FF"); elevation = 8f * d
        }
        hud = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            setPadding(dp(8), dp(6), dp(8), dp(8))
            background = boxBg("#00E5FF")
        }
        statusTv = TextView(this).apply {
            text = "V.I.C.H.I // HUD"; textSize = 11f; maxLines = 2
            setTextColor(Color.parseColor("#D8F6FF"))
            setPadding(0, 0, 0, dp(4))
        }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(mkBtn("SPK", "#00E5FF") { openVichi(true) })
        row1.addView(mkBtn("READ", "#34D399") { VichiBridge.activeBridge?.readScreenAgent("") })
        row1.addView(mkBtn("APP", "#38BDF8") { openVichi(false) })
        row1.addView(mkBtn("STOP", "#FFB300") {
            AccessibilityAgentRunner.activeRunner?.stop()
            VichiBridge.activeBridge?.ttsStop()
        })
        row1.addView(mkBtn("X", "#FF3B30") { hud?.visibility = View.GONE })

        confirmRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; visibility = View.GONE; setPadding(0, dp(5), 0, 0) }
        confirmRow?.addView(mkBtn("HAAN", "#34D399") { AccessibilityAgentRunner.activeRunner?.onUserConfirm(true) })
        confirmRow?.addView(mkBtn("NA", "#FF3B30") { AccessibilityAgentRunner.activeRunner?.onUserConfirm(false) })

        hud?.addView(statusTv); hud?.addView(row1); hud?.addView(confirmRow)
        root?.addView(orb, LinearLayout.LayoutParams(orbSize, orbSize))
        root?.addView(hud, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 20; y = dp(200) }

        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f
        orb?.setOnTouchListener { _, ev ->
            val p = params ?: return@setOnTouchListener false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { ix = p.x; iy = p.y; tx = ev.rawX; ty = ev.rawY; true }
                MotionEvent.ACTION_MOVE -> { p.x = ix + (ev.rawX - tx).toInt(); p.y = iy + (ev.rawY - ty).toInt(); wm?.updateViewLayout(root, p); true }
                MotionEvent.ACTION_UP -> {
                    if (abs(ev.rawX - tx) < 12 && abs(ev.rawY - ty) < 12) {
                        hud?.visibility = if (hud?.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                    }
                    true
                }
                else -> false
            }
        }
        wm?.addView(root, params)
    }

    private fun dp(v: Int) = (v * d).toInt()
    private fun circleBg(hex: String) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#E6020A12")); setStroke(dp(2), Color.parseColor(hex)) }
    private fun boxBg(hex: String) = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(Color.parseColor("#EB04101C")); setStroke(dp(1), Color.parseColor(hex)) }

    private fun mkBtn(lbl: String, hex: String, fn: () -> Unit) = TextView(this).apply {
        text = lbl; textSize = 10f; gravity = Gravity.CENTER
        setTextColor(Color.parseColor(hex)); setPadding(dp(7), dp(5), dp(7), dp(5))
        background = boxBg(hex)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(4) }
        setOnClickListener { fn() }
    }

    private fun openVichi(triggerMic: Boolean) {
        if (triggerMic) MainActivity.activeInstance?.evalJs("window.__onBubbleTap && window.__onBubbleTap();")
        startActivity(Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (triggerMic) { putExtra("wake_triggered", true); putExtra("wake_cmd", "") }
        })
    }

    fun setBubbleState(label: String, busy: Boolean) {
        orb?.post {
            val hex = if (busy) "#FFB300" else "#00E5FF"
            orb?.text = label.take(3).ifBlank { "V" }
            orb?.setTextColor(Color.parseColor(hex))
            orb?.background = circleBg(hex)
            if (!busy) statusTv?.text = "V.I.C.H.I // READY" else statusTv?.text = "WORKING ($label)..."
        }
    }

    fun showConfirm(msg: String) {
        orb?.post {
            statusTv?.text = msg.take(65)
            confirmRow?.visibility = View.VISIBLE
            hud?.visibility = View.VISIBLE
        }
    }

    fun hideConfirm() { orb?.post { confirmRow?.visibility = View.GONE; statusTv?.text = "V.I.C.H.I // READY" } }

    override fun onDestroy() {
        isRunning = false
        if (activeBubble === this) activeBubble = null
        root?.let { try { wm?.removeView(it) } catch (_: Exception) {} }
        root = null
        MainActivity.activeInstance?.evalJs("window.__onBubbleState && window.__onBubbleState(false);")
        super.onDestroy()
    }
}

package com.vichi.assistant

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.speech.*
import android.view.*
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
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
    private var sr: SpeechRecognizer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var d = 1f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        startFgBubble()
        isRunning = true; activeBubble = this
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        d = resources.displayMetrics.density
        val orbSize = (50 * d).toInt()

        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        orb = TextView(this).apply {
            text = "V"; textSize = 17f; gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#00E5FF")); background = circleBg("#00E5FF"); elevation = 8f * d
        }
        hud = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            setPadding(dp(8), dp(6), dp(8), dp(8)); background = boxBg("#00E5FF")
        }
        statusTv = TextView(this).apply {
            text = "V.I.C.H.I // READY"; textSize = 11f; maxLines = 2
            setTextColor(Color.parseColor("#D8F6FF")); setPadding(0, 0, 0, dp(4))
        }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(mkBtn("SPK", "#00E5FF") { startBubbleMic() })
        row1.addView(mkBtn("READ", "#34D399") { VichiBridge.activeBridge?.readScreenAgent("") })
        row1.addView(mkBtn("APP", "#38BDF8") { openVichi("") })
        row1.addView(mkBtn("STOP", "#FFB300") { AccessibilityAgentRunner.activeRunner?.stop(); VichiBridge.activeBridge?.ttsStop() })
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
                MotionEvent.ACTION_UP -> { if (abs(ev.rawX - tx) < 12 && abs(ev.rawY - ty) < 12) hud?.visibility = if (hud?.visibility == View.VISIBLE) View.GONE else View.VISIBLE; true }
                else -> false
            }
        }
        wm?.addView(root, params)
    }

    private fun startFgBubble() {
        try {
            val ch = "vichi_bubble"
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(ch, "V.I.C.H.I Bubble HUD", NotificationManager.IMPORTANCE_LOW))
            val n = NotificationCompat.Builder(this, ch).setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("V.I.C.H.I // HUD Active").setContentText("Floating Bubble Ready").setOngoing(true).build()
            val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (Build.VERSION.SDK_INT >= 30 && hasMic) startForeground(1002, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(1002, n)
        } catch (_: Exception) {}
    }

    private fun startBubbleMic() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { openVichi(""); return }
        VichiBridge.activeBridge?.ttsStop()
        VichiWakeService.pauseForMic()
        setBubbleState("MIC", true)
        statusTv?.text = "SUN RAHA HOON..."
        handler.postDelayed({
            try {
                sr?.destroy()
                sr = SpeechRecognizer.createSpeechRecognizer(this)
                var partial = ""
                sr?.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(p: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(v: Float) {}
                    override fun onBufferReceived(b: ByteArray?) {}
                    override fun onEndOfSpeech() { statusTv?.text = "SOCH RAHA..." }
                    override fun onPartialResults(p: Bundle?) { p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { if (it.isNotBlank()) partial = it } }
                    override fun onError(e: Int) {
                        VichiWakeService.resumeAfterMic(); setBubbleState("V", false)
                        if (e == 7 && partial.isNotBlank()) handleSpoken(partial) else statusTv?.text = "Dubara SPK dabayein (err $e)"
                    }
                    override fun onResults(r: Bundle?) {
                        VichiWakeService.resumeAfterMic(); setBubbleState("V", false)
                        val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: partial
                        if (t.isNotBlank()) handleSpoken(t) else statusTv?.text = "Kuch suna nahi"
                    }
                    override fun onEvent(t: Int, p: Bundle?) {}
                })
                sr?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, VichiWakeService.resolveLang(this@VichiBubbleService, "", false))
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
                })
            } catch (_: Exception) { VichiWakeService.resumeAfterMic(); setBubbleState("V", false) }
        }, 450L)
    }

    private fun handleSpoken(text: String) {
        statusTv?.text = text.take(55)
        val b = VichiBridge.activeBridge
        if (b != null) b.dispatchBubbleCommand(text) else openVichi(text)
    }

    private fun dp(v: Int) = (v * d).toInt()
    private fun circleBg(hex: String) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#E6020A12")); setStroke(dp(2), Color.parseColor(hex)) }
    private fun boxBg(hex: String) = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(Color.parseColor("#EB04101C")); setStroke(dp(1), Color.parseColor(hex)) }
    private fun mkBtn(lbl: String, hex: String, fn: () -> Unit) = TextView(this).apply {
        text = lbl; textSize = 10f; gravity = Gravity.CENTER; setTextColor(Color.parseColor(hex))
        setPadding(dp(7), dp(5), dp(7), dp(5)); background = boxBg(hex)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(4) }
        setOnClickListener { fn() }
    }

    private fun openVichi(cmd: String) {
        startActivity(Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (cmd.isNotBlank()) { putExtra("wake_triggered", true); putExtra("wake_cmd", cmd) }
        })
    }

    fun setBubbleState(label: String, busy: Boolean) {
        orb?.post {
            val hex = if (busy) "#FFB300" else "#00E5FF"
            orb?.text = label.take(3).ifBlank { "V" }; orb?.setTextColor(Color.parseColor(hex)); orb?.background = circleBg(hex)
            if (!busy && statusTv?.text?.startsWith("WORKING") == true) statusTv?.text = "V.I.C.H.I // READY"
            else if (busy) statusTv?.text = "WORKING ($label)..."
        }
    }

    fun showConfirm(msg: String) { orb?.post { statusTv?.text = msg.take(65); confirmRow?.visibility = View.VISIBLE; hud?.visibility = View.VISIBLE } }
    fun hideConfirm() { orb?.post { confirmRow?.visibility = View.GONE; statusTv?.text = "V.I.C.H.I // READY" } }

    override fun onDestroy() {
        isRunning = false; if (activeBubble === this) activeBubble = null
        handler.removeCallbacksAndMessages(null); try { sr?.destroy() } catch (_: Exception) {}
        root?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; root = null
        MainActivity.activeInstance?.evalJs("window.__onBubbleState && window.__onBubbleState(false);")
        super.onDestroy()
    }
}

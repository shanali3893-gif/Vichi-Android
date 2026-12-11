package com.vichi.assistant

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService

class VichiWakeService : Service(), RecognitionListener {

    companion object {
        @Volatile var isRunning = false
        @Volatile var pausedForDirectMic = false
        @Volatile var activeSvc: VichiWakeService? = null
        const val ACTION_STOP = "com.vichi.WAKE_STOP"
        const val EXTRA_LANG = "lang"

        fun hasMic(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        fun resolveLang(c: Context, l: String, forWake: Boolean): String {
            val p = c.getSharedPreferences("vichi_prefs", Context.MODE_PRIVATE).getString("stt_lang", "") ?: ""
            if (p.isNotBlank()) return p
            return if (l.isBlank() || l == "auto") "en-IN" else l
        }

        fun startSafe(a: MainActivity, lang: String) {
            if (!hasMic(a)) {
                a.evalJs("window.__onWakeState && window.__onWakeState(false);")
                a.evalJs("window.__onNativeVoiceError && window.__onNativeVoiceError('Microphone permission allow karein');")
                return
            }
            try { ContextCompat.startForegroundService(a, Intent(a, VichiWakeService::class.java).putExtra(EXTRA_LANG, lang)) }
            catch (_: Exception) { a.evalJs("window.__onWakeState && window.__onWakeState(false);") }
        }

        fun pauseForMic() {
            pausedForDirectMic = true
            val s = activeSvc ?: return
            s.handler.post { s.stopListeningOnly() }
        }

        fun resumeAfterMic() {
            pausedForDirectMic = false
            val s = activeSvc ?: return
            s.handler.postDelayed({ if (isRunning && !pausedForDirectMic) s.startListeningOnly() }, 900L)
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var model: Model? = null
    private var speechSvc: SpeechService? = null
    private var lastHitMs = 0L
    private val grammar = """["hey vichi", "hy vichi", "hi vichi", "hey vicky", "hi vicky", "okay vichi", "vichi", "[unk]"]"""
    private val wakeRx = Regex("\\b(vichi|vicky)\\b", RegexOption.IGNORE_CASE)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        if (!hasMic(this) || !startFg("V.I.C.H.I // Initializing...")) {
            MainActivity.activeInstance?.evalJs("window.__onWakeState && window.__onWakeState(false);")
            stopSelf(); return START_NOT_STICKY
        }
        if (!isRunning) {
            activeSvc = this; isRunning = true
            initVoskAsync()
        }
        MainActivity.activeInstance?.evalJs("window.__onWakeState && window.__onWakeState(true);")
        return START_STICKY
    }

    private fun startFg(sub: String): Boolean = try {
        val chId = "vichi_wake"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(chId, "V.I.C.H.I Wake Word", NotificationManager.IMPORTANCE_LOW))
        val openPi = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stopPi = PendingIntent.getService(this, 2, Intent(this, VichiWakeService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, chId).setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("V.I.C.H.I // Wake Active").setContentText(sub).setOngoing(true)
            .setContentIntent(openPi).addAction(0, "STOP", stopPi).build()
        if (Build.VERSION.SDK_INT >= 30) startForeground(1001, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(1001, n)
        true
    } catch (_: Exception) { false }

    private fun initVoskAsync() {
        Thread {
            val path = VoskWakeHelper.ensureModel(this) { raw ->
                val pts = raw.split(":", limit = 3)
                val pct = if (pts.size == 3 && pts[0] == "WAKE_DL") pts[1].toIntOrNull() ?: -1 else -1
                val msg = if (pts.size == 3 && pts[0] == "WAKE_DL") pts[2] else raw
                startFg(msg)
                if (pct >= 0) MainActivity.activeInstance?.evalJs("window.__onLiveProgress && window.__onLiveProgress('WAKE', $pct, ${JSONObject.quote(msg)});")
                else MainActivity.activeInstance?.evalJs("window.logTerminal && window.logTerminal(${JSONObject.quote(msg)}, 'warn');")
            }
            if (!isRunning) return@Thread
            if (path == null) {
                MainActivity.activeInstance?.evalJs("window.logTerminal && window.logTerminal('Wake model download failed. Internet on kar ke WAKE dobara dabayein.', 'err');")
                handler.post { stopSelf() }; return@Thread
            }
            try {
                model = Model(path)
                handler.post {
                    if (isRunning) {
                        startFg("Sirf 1 baar mic ON // Bolein: \"Hy Vichi\"")
                        MainActivity.activeInstance?.evalJs("window.logTerminal && window.logTerminal('Wake Engine READY (100% Offline). Bolein: \"Hy Vichi\"');")
                        if (!pausedForDirectMic) startListeningOnly()
                    }
                }
            } catch (_: Exception) { handler.post { stopSelf() } }
        }.start()
    }

    private fun startListeningOnly() {
        val m = model ?: return
        if (!isRunning || pausedForDirectMic || !hasMic(this) || speechSvc != null) return
        try {
            val rec = Recognizer(m, 16000.0f, grammar)
            speechSvc = SpeechService(rec, 16000.0f).apply { startListening(this@VichiWakeService) }
        } catch (_: Exception) {}
    }

    private fun stopListeningOnly() {
        try { speechSvc?.stop(); speechSvc?.shutdown() } catch (_: Exception) {}
        speechSvc = null
    }

    private fun checkWake(jsonStr: String?, key: String) {
        if (!isRunning || pausedForDirectMic || jsonStr.isNullOrBlank()) return
        val txt = try { JSONObject(jsonStr).optString(key, "") } catch (_: Exception) { "" }
        if (txt.isBlank() || !wakeRx.containsMatchIn(txt)) return
        val now = SystemClock.uptimeMillis()
        if (now - lastHitMs < 3000L) return
        lastHitMs = now
        stopListeningOnly()
        handler.post {
            val prefs = getSharedPreferences("vichi_prefs", Context.MODE_PRIVATE)
            val bubbleMode = prefs.getBoolean("bubble_on_wake", true) && android.provider.Settings.canDrawOverlays(this)
            if (bubbleMode) {
                val b = VichiBubbleService.activeBubble
                if (b != null) b.triggerFromWake()
                else ContextCompat.startForegroundService(this, Intent(this, VichiBubbleService::class.java).putExtra("auto_listen", true))
            } else {
                val act = MainActivity.activeInstance
                if (act != null) act.handleWakeTrigger("")
                else startActivity(Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra("wake_cmd", ""); putExtra("wake_triggered", true)
                })
            }
        }
        handler.postDelayed({ if (isRunning && !pausedForDirectMic && speechSvc == null) startListeningOnly() }, 6500L)
    }

    override fun onPartialResult(hypothesis: String?) = checkWake(hypothesis, "partial")
    override fun onResult(hypothesis: String?) = checkWake(hypothesis, "text")
    override fun onFinalResult(hypothesis: String?) = checkWake(hypothesis, "text")
    override fun onError(exception: Exception?) {
        stopListeningOnly()
        if (isRunning && !pausedForDirectMic) handler.postDelayed({ startListeningOnly() }, 1500L)
    }
    override fun onTimeout() { stopListeningOnly(); if (isRunning && !pausedForDirectMic) startListeningOnly() }

    override fun onDestroy() {
        isRunning = false; pausedForDirectMic = false
        if (activeSvc === this) activeSvc = null
        handler.removeCallbacksAndMessages(null)
        stopListeningOnly()
        try { model?.close() } catch (_: Exception) {}
        model = null
        MainActivity.activeInstance?.evalJs("window.__onWakeState && window.__onWakeState(false);")
        super.onDestroy()
    }
}

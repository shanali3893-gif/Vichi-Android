package com.vichi.assistant

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.*
import android.speech.*
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class VichiWakeService : Service() {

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
            val generic = l.isBlank() || l == "auto" || l == "en-IN"
            return if (generic) (if (forWake) "en-IN" else "ur-PK") else l
        }

        fun startSafe(a: MainActivity, lang: String) {
            if (!hasMic(a)) {
                a.evalJs("window.__onWakeState && window.__onWakeState(false);")
                a.evalJs("window.__onNativeVoiceError && window.__onNativeVoiceError('Wake ke liye pehle Microphone permission allow karein');")
                return
            }
            try {
                ContextCompat.startForegroundService(a, Intent(a, VichiWakeService::class.java).putExtra(EXTRA_LANG, lang))
            } catch (e: Exception) {
                a.evalJs("window.__onWakeState && window.__onWakeState(false);")
            }
        }

        fun pauseForMic() {
            pausedForDirectMic = true
            val s = activeSvc ?: return
            if (Looper.myLooper() == Looper.getMainLooper()) s.killSr() else s.handler.post { s.killSr() }
            s.next(600)
        }

        fun resumeAfterMic() {
            pausedForDirectMic = false
            activeSvc?.resumeAt = SystemClock.uptimeMillis() + 1200
        }
    }

    private var sr: SpeechRecognizer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lang = "en-IN"
    private var errCount = 0
    private var resumeAt = 0L

    private val NM = "(?:[vwb](?:i|y|ee|e)\\s?[tc]?c?hh?(?:i|y|ee|e)|v[iy]kk?[iy]|vick?y)"
    private val GR = "(?:hey|hay|hai|hy|hye|hi|he|ok|okay|hello|hallo|helo|oye|aye|suno|sun)"
    private val UR = "(?:ہے|ہائے|ہیلو|اوکے|ہی|سنو)?\\s*و[یي]?چھ?[یي]"
    private val wakeRegex: Regex = try {
        Regex("\\b" + GR + "\\s*" + NM + "\\b|\\bheav[iy]\\s?ch(?:i|y|ee)\\b|\\A\\s*" + NM + "\\b|\\A\\s*" + UR, RegexOption.IGNORE_CASE)
    } catch (e: Exception) { Regex("vichi", RegexOption.IGNORE_CASE) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        lang = resolveLang(this, intent?.getStringExtra(EXTRA_LANG) ?: "", true)
        if (!hasMic(this) || !startInForeground()) {
            MainActivity.activeInstance?.evalJs("window.__onWakeState && window.__onWakeState(false);")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!isRunning) {
            activeSvc = this
            isRunning = true
            next(300)
        }
        MainActivity.activeInstance?.evalJs("window.__onWakeState && window.__onWakeState(true);")
        return START_STICKY
    }

    private fun startInForeground(): Boolean {
        return try {
            val chId = "vichi_wake"
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(NotificationChannel(chId, "V.I.C.H.I Wake Word", NotificationManager.IMPORTANCE_LOW))
            }
            val openPi = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val stopPi = PendingIntent.getService(this, 2, Intent(this, VichiWakeService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notif = NotificationCompat.Builder(this, chId)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("V.I.C.H.I // Active")
                .setContentText("Bolein: \"Hy Vichi\"...")
                .setOngoing(true)
                .setContentIntent(openPi)
                .addAction(0, "STOP", stopPi)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(1001, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(1001, notif)
            }
            true
        } catch (e: Exception) { false }
    }

    private fun killSr() { try { sr?.destroy() } catch (_: Exception) {}; sr = null }

    private fun next(ms: Long) {
        handler.removeCallbacksAndMessages(null)
        if (isRunning) handler.postDelayed({ listenLoop() }, ms)
    }

    private fun listenLoop() {
        if (!isRunning) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { next(5000); return }
        if (pausedForDirectMic || SystemClock.uptimeMillis() < resumeAt) { next(500); return }
        if (!hasMic(this)) { stopSelf(); return }
        try {
            killSr()
            sr = SpeechRecognizer.createSpeechRecognizer(this)
            sr?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() { errCount = 0 }
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(p: Bundle?) {}
                override fun onEvent(t: Int, p: Bundle?) {}
                override fun onError(err: Int) {
                    if (!isRunning) return
                    if (err == 9) { stopSelf(); return }
                    if (err == 12 || err == 13) lang = "en-IN"
                    if (err != 7 && err != 6) errCount++
                    next(if (err == 7 || err == 6) 400L else minOf(1000L * (errCount + 1), 5000L))
                }
                override fun onResults(res: Bundle?) {
                    errCount = 0
                    val list = res?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: arrayListOf()
                    var hitText = ""
                    var hit: MatchResult? = null
                    for (t0 in list) {
                        val t = t0.trim()
                        val mm = wakeRegex.find(t)
                        if (mm != null) { hitText = t; hit = mm; break }
                    }
                    if (hit != null) {
                        val trailing = hitText.substring(hit.range.last + 1).trim().trimStart(',', '.', '!', ' ')
                        resumeAt = SystemClock.uptimeMillis() + 1500
                        val act = MainActivity.activeInstance
                        if (act != null) act.handleWakeTrigger(trailing)
                        else startActivity(Intent(this@VichiWakeService, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            putExtra("wake_cmd", trailing); putExtra("wake_triggered", true)
                        })
                    }
                    next(if (hit != null) 1500L else 300L)
                }
            })
            sr?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            })
            next(20000)
        } catch (e: Exception) { next(1500) }
    }

    override fun onDestroy() {
        isRunning = false
        if (activeSvc === this) activeSvc = null
        handler.removeCallbacksAndMessages(null)
        killSr()
        MainActivity.activeInstance?.evalJs("window.__onWakeState && window.__onWakeState(false);")
        super.onDestroy()
    }
}
    private fun killSr() { try { sr?.destroy() } catch (_: Exception) {}; sr = null }

    private fun next(ms: Long) {
        handler.removeCallbacksAndMessages(null)
        if (isRunning) handler.postDelayed({ listenLoop() }, ms)
    }

    private fun listenLoop() {
        if (!isRunning) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { next(5000); return }
        if (pausedForDirectMic || SystemClock.uptimeMillis() < resumeAt) { next(500); return }
        if (!hasMic(this)) { stopSelf(); return }
        try {
            killSr()
            sr = SpeechRecognizer.createSpeechRecognizer(this)
            sr?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() { errCount = 0 }
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(p: Bundle?) {}
                override fun onEvent(t: Int, p: Bundle?) {}
                override fun onError(err: Int) {
                    if (!isRunning) return
                    if (err == 9) { stopSelf(); return }
                    if (err == 12 || err == 13) lang = "en-IN"
                    if (err != 7 && err != 6) errCount++
                    next(if (err == 7 || err == 6) 400L else minOf(1000L * (errCount + 1), 5000L))
                }
                override fun onResults(res: Bundle?) {
                    errCount = 0
                    val list = res?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: arrayListOf()
                    var hitText = ""
                    var hit: MatchResult? = null
                    for (t0 in list) {
                        val t = t0.trim()
                        val mm = wakeRegex.find(t)
                        if (mm != null) { hitText = t; hit = mm; break }
                    }
                    if (hit != null) {
                        val trailing = hitText.substring(hit.range.last + 1).trim().trimStart(',', '.', '!', ' ')
                        resumeAt = SystemClock.uptimeMillis() + 1500
                        val act = MainActivity.activeInstance
                        if (act != null) act.handleWakeTrigger(trailing)
                        else startActivity(Intent(this@VichiWakeService, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            putExtra("wake_cmd", trailing); putExtra("wake_triggered", true)
                        })
                    }
                    next(if (hit != null) 1500L else 300L)
                }
            })
            sr?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            })
            next(20000)
        } catch (e: Exception) { next(1500) }
    }

    override fun onDestroy() {
        isRunning = false
        if (activeSvc === this) activeSvc = null
        handler.removeCallbacksAndMessages(null)
        killSr()
        MainActivity.activeInstance?.evalJs("window.__onWakeState && window.__onWakeState(false);")
        super.onDestroy()
    }
}

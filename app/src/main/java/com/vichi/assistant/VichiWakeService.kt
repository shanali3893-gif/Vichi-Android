package com.vichi.assistant

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.*
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat

class VichiWakeService : Service() {

    companion object {
        @Volatile var isRunning = false
        if (activeSvc === this) activeSvc = null
        @Volatile var pausedForDirectMic = false
        @Volatile var activeSvc: VichiWakeService? = null
        fun pauseForMic() { pausedForDirectMic = true; activeSvc?.handler?.post { activeSvc?.sr?.destroy(); activeSvc?.sr = null } }
        fun resumeAfterMic() { pausedForDirectMic = false }
        const val ACTION_STOP = "com.vichi.WAKE_STOP"
        const val EXTRA_LANG = "lang"
    }

    private var sr: SpeechRecognizer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lang = "en-IN"
    private val wakeRegex = Regex("""(?:hey|hy|hi|ok|hello|suno)\s+(?:vichi|vicky|viki|bichi|witchy)\b|\b(?:vichi|vicky)\b|وچی""", RegexOption.IGNORE_CASE)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        lang = intent?.getStringExtra(EXTRA_LANG)?.takeIf { it.isNotBlank() } ?: "en-IN"
        startInForeground()
        if (!isRunning) {
            activeSvc = this
            isRunning = true
            handler.postDelayed({ listenLoop() }, 300)
        }
        return START_STICKY
    }

    private fun startInForeground() {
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
    }

    private fun listenLoop() {
        if (!isRunning || !SpeechRecognizer.isRecognitionAvailable(this)) return
        if (pausedForDirectMic) { handler.postDelayed({ listenLoop() }, 600); return }
        try {
            sr?.destroy()
            sr = SpeechRecognizer.createSpeechRecognizer(this)
            sr?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(p: Bundle?) {}
                override fun onEvent(t: Int, p: Bundle?) {}
                override fun onError(err: Int) {
                    if (isRunning) handler.postDelayed({ listenLoop() }, 700)
                }
                override fun onResults(res: Bundle?) {
                    val text = res?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim() ?: ""
                    val m = wakeRegex.find(text)
                    if (m != null) {
                        val trailing = text.substring(m.range.last + 1).trim()
                        val act = MainActivity.activeInstance
                        if (act != null) {
                            act.handleWakeTrigger(trailing)
                        } else {
                            val i = Intent(this@VichiWakeService, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                putExtra("wake_cmd", trailing)
                                putExtra("wake_triggered", true)
                            }
                            startActivity(i)
                        }
                    }
                    if (isRunning) handler.postDelayed({ listenLoop() }, 500)
                }
            })
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            sr?.startListening(i)
        } catch (_: Exception) {
            if (isRunning) handler.postDelayed({ listenLoop() }, 1200)
        }
    }

    override fun onDestroy() {
        isRunning = false
        if (activeSvc === this) activeSvc = null
        handler.removeCallbacksAndMessages(null)
        sr?.destroy()
        MainActivity.activeInstance?.evalJs("window.__onWakeState && window.__onWakeState(false);")
        super.onDestroy()
    }
}

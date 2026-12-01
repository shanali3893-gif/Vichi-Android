package com.vichi.assistant

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.JavascriptInterface
import org.json.JSONObject
import java.util.Locale

class VichiBridge(private val activity: MainActivity) {

    private val storageSec = StorageSecurityManager(activity)
    private val mediaEditor = MediaEditorEngine(activity)
    private val reminders = ReminderEngine(activity)

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        tts = TextToSpeech(activity) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = tts?.setLanguage(Locale("ur", "PK"))
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.language = Locale("ur")
                }
                ttsReady = true
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                activity.evalJs("window.__onNativeTtsDone && window.__onNativeTtsDone();")
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                activity.evalJs("window.__onNativeTtsDone && window.__onNativeTtsDone();")
            }
        })
    }

    @JavascriptInterface
    fun ping(): String = JSONObject().put("ok", true).put("native", true).put("version", "4.0").toString()

    @JavascriptInterface
    fun torch(state: String): String {
        return try {
            val cm = activity.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull() ?: return err("No camera flash found")
            cm.setTorchMode(id, state != "off")
            JSONObject().put("ok", true).toString()
        } catch (e: Exception) {
            err(e.message ?: "Torch error")
        }
    }

    @JavascriptInterface
    fun setVolume(level: Int, delta: Int): String {
        return try {
            val am = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val target = when {
                level >= 0 -> ((level.coerceIn(0, 100) / 100.0) * max).toInt()
                delta != 0 -> (cur + ((delta / 100.0) * max).toInt().let { if (it == 0) (if (delta > 0) 1 else -1) else it }).coerceIn(0, max)
                else -> cur
            }
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            JSONObject().put("ok", true).put("volume", target).toString()
        } catch (e: Exception) {
            err(e.message ?: "Volume error")
        }
    }

    @JavascriptInterface
    fun setBrightness(level: Int): String {
        return try {
            if (!Settings.System.canWrite(activity)) {
                val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${activity.packageName}"))
                activity.startActivity(intent)
                return err("Modify system settings permission allow karein")
            }
            Settings.System.putInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            val val255 = ((level.coerceIn(2, 100) / 100.0) * 255).toInt()
            Settings.System.putInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, val255)
            JSONObject().put("ok", true).toString()
        } catch (e: Exception) {
            err(e.message ?: "Brightness error")
        }
    }

    @JavascriptInterface
    fun getBattery(): String {
        val intent = activity.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val st = if (status == BatteryManager.BATTERY_STATUS_CHARGING) "CHARGING" else "DISCHARGING"
        return JSONObject().put("ok", true).put("data", JSONObject().put("percentage", pct).put("status", st)).toString()
    }

    @JavascriptInterface
    fun openApp(appOrPkg: String, name: String): String {
        return try {
            val intent: Intent? = when (appOrPkg.lowercase()) {
                "camera" -> Intent("android.media.action.IMAGE_CAPTURE")
                "settings" -> Intent(Settings.ACTION_SETTINGS)
                "dialer" -> Intent(Intent.ACTION_DIAL)
                "gallery" -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY)
                "calculator" -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR)
                "messages" -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)
                else -> activity.packageManager.getLaunchIntentForPackage(appOrPkg)
            }
            if (intent == null) return err("$name installed nahi mila")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(intent)
            JSONObject().put("ok", true).toString()
        } catch (e: Exception) {
            err(e.message ?: "App launch failed")
        }
    }

    @JavascriptInterface
    fun callNumber(number: String): String {
        val clean = number.replace(Regex("[^+\\d*#]"), "")
        if (clean.isEmpty()) return err("Valid number nahi mila")
        return try {
            val callIntent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$clean")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(callIntent)
            JSONObject().put("ok", true).toString()
        } catch (_: SecurityException) {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(dialIntent)
            JSONObject().put("ok", true).toString()
        } catch (e: Exception) {
            err(e.message ?: "Call failed")
        }
    }

    @JavascriptInterface
    fun ttsSpeak(text: String, pitch: Float, rate: Float): String {
        if (!ttsReady) return err("TTS not ready")
        tts?.setPitch(pitch.coerceIn(0.6f, 1.4f))
        tts?.setSpeechRate(rate.coerceIn(0.6f, 1.4f))
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "vichi_${System.currentTimeMillis()}")
        return JSONObject().put("ok", true).toString()
    }

    @JavascriptInterface
    fun ttsStop() { tts?.stop() }

    @JavascriptInterface
    fun startVoice(lang: String) = activity.startNativeVoice(lang)

    @JavascriptInterface
    fun stopVoice() = activity.stopNativeVoice()

    @JavascriptInterface
    fun isAccessibilityEnabled(): Boolean = VichiAccessibilityService.instance != null

    @JavascriptInterface
    fun openAccessibilitySettings() {
        activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    @JavascriptInterface
    fun openAppInfoSettings() {
        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}"))
        activity.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    @JavascriptInterface
    fun a11yDumpScreen(): String {
        val svc = VichiAccessibilityService.instance ?: return err("Accessibility service ON nahi hai")
        return svc.dumpScreenTree()
    }

    @JavascriptInterface
    fun a11yClickText(target: String): String {
        val svc = VichiAccessibilityService.instance ?: return err("Accessibility service ON nahi hai")
        return JSONObject().put("ok", svc.clickByText(target)).toString()
    }

    @JavascriptInterface
    fun a11yClickXY(x: Float, y: Float): String {
        val svc = VichiAccessibilityService.instance ?: return err("Accessibility service ON nahi hai")
        return JSONObject().put("ok", svc.clickAt(x, y)).toString()
    }

    @JavascriptInterface
    fun a11yTypeText(text: String, hint: String): String {
        val svc = VichiAccessibilityService.instance ?: return err("Accessibility service ON nahi hai")
        return JSONObject().put("ok", svc.typeText(text, hint)).toString()
    }

    @JavascriptInterface
    fun a11yScroll(dir: String): String {
        val svc = VichiAccessibilityService.instance ?: return err("Accessibility service ON nahi hai")
        return JSONObject().put("ok", svc.scroll(dir)).toString()
    }

    @JavascriptInterface
    fun a11yGlobal(action: String): String {
        val svc = VichiAccessibilityService.instance ?: return err("Accessibility service ON nahi hai")
        return JSONObject().put("ok", svc.runGlobal(action)).toString()
    }

    @JavascriptInterface
    fun scanDuplicates(): String = storageSec.scanDuplicates()

    @JavascriptInterface
    fun deleteDuplicates() {
        val uris = storageSec.getDuplicateUrisToDelete()
        activity.requestDeleteUris(uris) { ok, msg ->
            val j = JSONObject().put("ok", ok).put("message", msg).toString()
            activity.evalJs("window.__onDeleteDone && window.__onDeleteDone($j);")
        }
    }

    @JavascriptInterface
    fun scanMalware(): String = storageSec.scanAppsForMalware()

    @JavascriptInterface
    fun getLatestMedia(type: String): String = mediaEditor.getLatestMedia(type)

    @JavascriptInterface
    fun editVideo(uriStr: String, startMs: Long, endMs: Long, mute: Boolean, compress: Boolean, speed: Float) {
        mediaEditor.editVideo(uriStr, startMs, endMs, mute, compress, speed) { resultJson ->
            activity.evalJs("window.__onMediaEditDone && window.__onMediaEditDone($resultJson);")
        }
    }

    @JavascriptInterface
    fun editPhotoFilter(uriStr: String, filter: String): String = mediaEditor.editPhotoFilter(uriStr, filter)

    @JavascriptInterface
    fun readPhotoBase64(uriStr: String): String = mediaEditor.readPhotoBase64(uriStr)

    @JavascriptInterface
    fun saveBase64Photo(base64: String, prefix: String): String = mediaEditor.saveBase64Photo(base64, prefix)

    @JavascriptInterface
    fun scheduleReminder(id: String, title: String, message: String, triggerAtMs: Long, category: String): String =
        reminders.scheduleReminder(id, title, message, triggerAtMs, category)

    @JavascriptInterface
    fun listReminders(): String = reminders.listReminders()

    @JavascriptInterface
    fun deleteReminder(id: String): String = reminders.deleteReminder(id)

    @JavascriptInterface
    fun checkUpdates(): String = reminders.checkSystemUpdateStatus()

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
    }

    private fun err(msg: String) = JSONObject().put("ok", false).put("message", msg).toString()
}

package com.vichi.assistant

import android.content.*
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.speech.tts.*
import android.webkit.JavascriptInterface
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class VichiBridge(private val activity: MainActivity) {
    companion object { @Volatile var activeBridge: VichiBridge? = null }

    @Volatile var lastReminderTask: String = ""
    private val storageSec = StorageSecurityManager(activity)
    private val mediaEditor = MediaEditorEngine(activity)
    private val reminders = ReminderEngine(activity)
    private val handTracker by lazy { VichiHandTracker(activity) }
    private val analyzer by lazy { PhoneAnalyzerEngine(activity) }
    private val gallerySearch by lazy { GallerySearchEngine(activity) }
    private val pdfReader by lazy { PdfReaderEngine(activity) }
    private val agentRunner by lazy { AccessibilityAgentRunner(activity, this) }
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var urduTtsOk = false

    init {
        activeBridge = this
        tts = TextToSpeech(activity) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val picks = listOf(Locale("ur", "PK"), Locale("ur"), Locale("hi", "IN"), Locale("en", "IN"), Locale.getDefault())
                for (loc in picks) {
                    val r = tts?.setLanguage(loc) ?: TextToSpeech.LANG_NOT_SUPPORTED
                    if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) { urduTtsOk = (loc.language == "ur" || loc.language == "hi"); break }
                }
                ttsReady = true
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { activity.evalJs("window.__onNativeTtsDone && window.__onNativeTtsDone();") }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) { activity.evalJs("window.__onNativeTtsDone && window.__onNativeTtsDone();") }
        })
    }

    @JavascriptInterface fun ping(): String = JSONObject().put("ok", true).put("native", true).put("version", "8.1").toString()

    @JavascriptInterface fun torch(state: String): String {
        return try {
        val cm = activity.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull() ?: return err("No flash")
        cm.setTorchMode(id, state != "off")
        JSONObject().put("ok", true).toString()
    } catch (e: Exception) { err(e.message ?: "Torch error") }
    }

    @JavascriptInterface fun setVolume(level: Int, delta: Int): String {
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
    } catch (e: Exception) { err(e.message ?: "Volume error") }
    }

    @JavascriptInterface fun setBrightness(level: Int): String {
        return try {
        if (!Settings.System.canWrite(activity)) {
            activity.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${activity.packageName}")))
            return err("Modify system settings permission allow karein")
        }
        Settings.System.putInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, ((level.coerceIn(2, 100) / 100.0) * 255).toInt())
        JSONObject().put("ok", true).toString()
    } catch (e: Exception) { err(e.message ?: "Brightness error") }
    }

    @JavascriptInterface fun getBattery(): String {
        val i = activity.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val pct = ((i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: 0) * 100) / (i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val st = if (i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_CHARGING) "CHARGING" else "DISCHARGING"
        return JSONObject().put("ok", true).put("data", JSONObject().put("percentage", pct).put("status", st)).toString()
    }

    @JavascriptInterface fun openApp(appOrPkg: String, name: String): String {
        return try {
        val intent: Intent? = when (appOrPkg.lowercase()) {
            "camera" -> { handTracker.stop(); Intent("android.media.action.IMAGE_CAPTURE") }
            "settings" -> Intent(Settings.ACTION_SETTINGS)
            "dialer" -> Intent(Intent.ACTION_DIAL)
            "gallery" -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY)
            "calculator" -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR)
            "messages" -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)
            else -> AppFinder.launchIntent(activity, appOrPkg, name)
        }
        if (intent == null) return err("$name installed nahi mila")
        activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        JSONObject().put("ok", true).toString()
    } catch (e: Exception) { err(e.message ?: "App launch failed") }
    }

    @JavascriptInterface fun openMap(query: String): String {
        return try {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(query)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(i)
        JSONObject().put("ok", true).toString()
    } catch (e: Exception) { err(e.message ?: "Maps error") }
    }

    @JavascriptInterface fun openUrl(url: String): String {
        return try {
            val u = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
            try { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).setPackage("com.android.chrome").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (_: Exception) { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            JSONObject().put("ok", true).toString()
        } catch (e: Exception) { err(e.message ?: "URL open failed") }
    }

    @JavascriptInterface fun playMediaQuery(query: String): String {
        return try {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(i)
        JSONObject().put("ok", true).toString()
    } catch (e: Exception) { err(e.message ?: "Media error") }
    }

    @JavascriptInterface fun callNumber(number: String): String {
        val clean = number.replace(Regex("[^+\\d*#]"), "")
        if (clean.isEmpty()) return err("Valid number nahi mila")
        return try {
            activity.startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$clean")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            JSONObject().put("ok", true).toString()
        } catch (_: SecurityException) {
            activity.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            JSONObject().put("ok", true).toString()
        } catch (e: Exception) { err(e.message ?: "Call failed") }
    }

    @JavascriptInterface fun ttsSpeak(text: String, pitch: Float, rate: Float): String {
        if (!ttsReady) return err("TTS not ready")
        tts?.setPitch(pitch.coerceIn(0.6f, 1.4f))
        tts?.setSpeechRate(rate.coerceIn(0.6f, 1.4f))
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "vichi_${System.currentTimeMillis()}")
        return JSONObject().put("ok", true).toString()
    }
    @JavascriptInterface fun hasUrduTts(): Boolean = urduTtsOk
    @JavascriptInterface fun ttsStop() { tts?.stop() }
    @JavascriptInterface fun startVoice(lang: String) = activity.startNativeVoice(lang)
    @JavascriptInterface fun stopVoice() = activity.stopNativeVoice()
    @JavascriptInterface fun takeVisionPhoto() = activity.launchVisionCamera()

    @JavascriptInterface fun startWakeMode(lang: String): String {
        VichiWakeService.startSafe(activity, lang)
        return JSONObject().put("ok", true).toString()
    }
    @JavascriptInterface fun stopWakeMode(): String { activity.stopService(Intent(activity, VichiWakeService::class.java)); return JSONObject().put("ok", true).toString() }
    @JavascriptInterface fun isWakeModeRunning(): Boolean = VichiWakeService.isRunning
    @JavascriptInterface fun consumePendingWakeCmd(): String { val c = activity.pendingWakeCmd ?: ""; activity.pendingWakeCmd = null; return c }

    @JavascriptInterface fun startBubble(): String {
        if (!Settings.canDrawOverlays(activity)) {
            activity.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${activity.packageName}")))
            return err("Display over other apps permission allow karein")
        }
        if (Build.VERSION.SDK_INT >= 34 && ContextCompat.checkSelfPermission(activity, android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return err("Bubble ke liye pehle Microphone permission allow karein")
        }
        ContextCompat.startForegroundService(activity, Intent(activity, VichiBubbleService::class.java))
        return JSONObject().put("ok", true).toString()
    }
    @JavascriptInterface fun stopBubble(): String { activity.stopService(Intent(activity, VichiBubbleService::class.java)); return JSONObject().put("ok", true).toString() }
    @JavascriptInterface fun isBubbleRunning(): Boolean = VichiBubbleService.isRunning
    @JavascriptInterface fun setBubbleState(label: String, busy: Boolean) { VichiBubbleService.activeBubble?.setBubbleState(label, busy) }

    @JavascriptInterface fun httpPostAsync(reqId: String, urlStr: String, headersJson: String, bodyStr: String) {
        Thread {
            try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; connectTimeout = 15000; readTimeout = 35000; doOutput = true
                    val hdrs = JSONObject(headersJson.ifBlank { "{}" })
                    hdrs.keys().forEach { k -> setRequestProperty(k, hdrs.getString(k)) }
                }
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(bodyStr) }
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText() ?: ""
                activity.evalJs("window.__onNativeHttpDone && window.__onNativeHttpDone(${JSONObject.quote(reqId)}, ${code in 200..299}, $code, ${JSONObject.quote(text)});")
            } catch (e: Exception) {
                activity.evalJs("window.__onNativeHttpDone && window.__onNativeHttpDone(${JSONObject.quote(reqId)}, false, 0, ${JSONObject.quote(e.message ?: "Net error")});")
            }
        }.start()
    }

    @JavascriptInterface fun httpGetAsync(reqId: String, urlStr: String) {
        Thread {
            try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"; connectTimeout = 12000; readTimeout = 15000; setRequestProperty("User-Agent", "VICHI/4.2")
                }
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText() ?: ""
                activity.evalJs("window.__onNativeHttpDone && window.__onNativeHttpDone(${JSONObject.quote(reqId)}, ${code in 200..299}, $code, ${JSONObject.quote(text)});")
            } catch (e: Exception) {
                activity.evalJs("window.__onNativeHttpDone && window.__onNativeHttpDone(${JSONObject.quote(reqId)}, false, 0, ${JSONObject.quote(e.message ?: "Net error")});")
            }
        }.start()
    }

    @JavascriptInterface fun isAccessibilityEnabled(): Boolean = VichiAccessibilityService.instance != null
    @JavascriptInterface fun openAccessibilitySettings() { activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    @JavascriptInterface fun listGames(): String = AppFinder.listGames(activity)
    @JavascriptInterface fun findApps(query: String): String = AppFinder.toJson(AppFinder.search(activity, query, 5))
    @JavascriptInterface fun isWakeRunning(): Boolean = VichiWakeService.isRunning
    @JavascriptInterface fun setSttLang(l: String) { activity.getSharedPreferences("vichi_prefs", android.content.Context.MODE_PRIVATE).edit().putString("stt_lang", l).apply() }
    @JavascriptInterface fun getPrefBool(k: String, defVal: Boolean): Boolean =
        activity.getSharedPreferences("vichi_prefs", Context.MODE_PRIVATE).getBoolean(k, defVal)
    @JavascriptInterface fun setPrefBool(k: String, v: Boolean) {
        activity.getSharedPreferences("vichi_prefs", Context.MODE_PRIVATE).edit().putBoolean(k, v).apply()
    }
    @JavascriptInterface fun getSttLang(): String = activity.getSharedPreferences("vichi_prefs", android.content.Context.MODE_PRIVATE).getString("stt_lang", "") ?: ""

    // ===== STEP1: permission status + settings openers =====
    private fun vP(n: String): Boolean =
        activity.checkSelfPermission("android.permission." + n) == android.content.pm.PackageManager.PERMISSION_GRANTED

    @JavascriptInterface fun getAllPermissionStatuses(): String {
        val a: android.content.Context = activity
        val sdk = android.os.Build.VERSION.SDK_INT
        val o = org.json.JSONObject()
        o.put("RECORD_AUDIO", vP("RECORD_AUDIO"))
        o.put("CAMERA", vP("CAMERA"))
        o.put("CALL_PHONE", vP("CALL_PHONE"))
        o.put("PHONE_ASSISTANT", vP("READ_PHONE_STATE") && vP("READ_CALL_LOG") && vP("READ_CONTACTS") && vP("ANSWER_PHONE_CALLS"))
        o.put("MEDIA", if (sdk >= 33) vP("READ_MEDIA_IMAGES") && vP("READ_MEDIA_VIDEO") else vP("READ_EXTERNAL_STORAGE"))
        o.put("NOTIFICATIONS", if (sdk >= 33) vP("POST_NOTIFICATIONS") else true)
        o.put("WRITE_SETTINGS", android.provider.Settings.System.canWrite(a))
        o.put("OVERLAY", android.provider.Settings.canDrawOverlays(a))
        val en = android.provider.Settings.Secure.getString(a.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        o.put("ACCESSIBILITY", VichiAccessibilityService.instance != null && en.split(':').any { it.startsWith(a.packageName, true) && it.contains("VichiAccessibilityService", true) })
        o.put("ALL_FILES", if (sdk >= 30) android.os.Environment.isExternalStorageManager() else true)
        o.put("NOTIF_LISTENER", VichiNotifBrainService.isEnabled(a))
        o.put("SMS_STEPS", vP("READ_SMS") && (if (sdk >= 29) vP("ACTIVITY_RECOGNITION") else true))
        o.put("EXACT_ALARM", if (sdk >= 31) (a.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager).canScheduleExactAlarms() else true)
        return o.toString()
    }

    @JavascriptInterface fun openPermSetting(key: String) {
        val act = activity as android.app.Activity
        act.runOnUiThread {
            try {
                val sdk = android.os.Build.VERSION.SDK_INT
                val pkg = android.net.Uri.parse("package:" + act.packageName)
                val i: android.content.Intent? = when (key) {
                    "OVERLAY" -> android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg)
                    "WRITE_SETTINGS" -> android.content.Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, pkg)
                    "ACCESSIBILITY" -> android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    "ALL_FILES" -> if (sdk >= 30) android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkg) else null
                    "NOTIF_LISTENER" -> android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    "EXACT_ALARM" -> if (sdk >= 31) android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg) else null
                    "APPINFO" -> android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
                    else -> null
                }
                if (i != null) {
                    act.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    val n: List<String> = when (key) {
                        "RECORD_AUDIO" -> listOf("RECORD_AUDIO")
                        "CAMERA" -> listOf("CAMERA")
                        "CALL_PHONE" -> listOf("CALL_PHONE")
                        "SMS_STEPS" -> listOfNotNull("READ_SMS", if (sdk >= 29) "ACTIVITY_RECOGNITION" else null, "READ_CALENDAR", "WRITE_CALENDAR")
                        "PHONE_ASSISTANT" -> listOf("READ_PHONE_STATE", "READ_CALL_LOG", "READ_CONTACTS", "ANSWER_PHONE_CALLS", "CALL_PHONE")
                        "MEDIA" -> if (sdk >= 33) listOf("READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO") else listOf("READ_EXTERNAL_STORAGE")
                        "NOTIFICATIONS" -> if (sdk >= 33) listOf("POST_NOTIFICATIONS") else listOf()
                        else -> listOf()
                    }
                    if (n.isNotEmpty()) act.requestPermissions(n.map { "android.permission." + it }.toTypedArray(), 77)
                }
            } catch (e: Exception) { }
        }
    }

    @JavascriptInterface fun openAppInfoSettings() { activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    @JavascriptInterface fun a11yDumpScreen(): String = VichiAccessibilityService.instance?.dumpScreenTree() ?: err("Accessibility ON nahi hai")
    @JavascriptInterface fun a11yClickText(target: String): String = JSONObject().put("ok", VichiAccessibilityService.instance?.clickByText(target) ?: false).toString()
    @JavascriptInterface fun a11yClickXY(x: Float, y: Float): String = JSONObject().put("ok", VichiAccessibilityService.instance?.clickAt(x, y) ?: false).toString()
    @JavascriptInterface fun a11yTypeText(text: String, hint: String): String = JSONObject().put("ok", VichiAccessibilityService.instance?.typeText(text, hint) ?: false).toString()
    @JavascriptInterface fun a11yScroll(dir: String): String = JSONObject().put("ok", VichiAccessibilityService.instance?.scroll(dir) ?: false).toString()
    @JavascriptInterface fun a11yGlobal(action: String): String = JSONObject().put("ok", VichiAccessibilityService.instance?.runGlobal(action) ?: false).toString()
    @JavascriptInterface fun scanDuplicates(): String = storageSec.scanDuplicates()
    @JavascriptInterface fun deleteDuplicates() { activity.requestDeleteUris(storageSec.getDuplicateUrisToDelete()) { ok, msg -> activity.evalJs("window.__onDeleteDone && window.__onDeleteDone(${JSONObject().put("ok", ok).put("message", msg)});") } }
    @JavascriptInterface fun scanMalware(): String = storageSec.scanAppsForMalware()
    @JavascriptInterface fun getLatestMedia(type: String): String = mediaEditor.getLatestMedia(type)
    @JavascriptInterface fun editVideo(uriStr: String, startMs: Long, endMs: Long, mute: Boolean, compress: Boolean, speed: Float) { mediaEditor.editVideo(uriStr, startMs, endMs, mute, compress, speed) { res -> activity.evalJs("window.__onMediaEditDone && window.__onMediaEditDone($res);") } }
    @JavascriptInterface fun editPhotoFilter(uriStr: String, filter: String): String = mediaEditor.editPhotoFilter(uriStr, filter)
    @JavascriptInterface fun readPhotoBase64(uriStr: String): String = mediaEditor.readPhotoBase64(uriStr)
    @JavascriptInterface fun saveBase64Photo(base64: String, prefix: String): String = mediaEditor.saveBase64Photo(base64, prefix)
    @JavascriptInterface fun scheduleReminder(id: String, title: String, message: String, triggerAtMs: Long, category: String): String = if (!VichiGovernor.claimOnce("rem:$title:$message", 4000L)) JSONObject().put("ok", true).put("deduped", true).toString() else reminders.scheduleReminder(id, title, message, triggerAtMs, category)
    @JavascriptInterface fun listReminders(): String = reminders.listReminders()
    @JavascriptInterface fun deleteReminder(id: String): String = reminders.deleteReminder(id)
    @JavascriptInterface fun checkUpdates(): String = reminders.checkSystemUpdateStatus()

    fun dispatchBubbleCommand(cmd: String) { /* VICHI_FULL_DISPATCH */
        if (!cmd.lowercase().contains("ruko") && !cmd.lowercase().contains("stop") && !VichiGovernor.claimOnce("bubble:$cmd", 3500L)) return
        val l = cmd.lowercase().trim()
        if (Regex("(torch|flash).*(on|jalao)", RegexOption.IGNORE_CASE).containsMatchIn(l)) { torch("on"); speakFromBg("ٹارچ آن کر دی ہے۔"); return }
        if (Regex("(torch|flash).*(off|band)", RegexOption.IGNORE_CASE).containsMatchIn(l)) { torch("off"); speakFromBg("ٹارچ بند کر دی ہے۔"); return }
        if (Regex("(lock\\s*screen|screen\\s*lock|screen\\s*band|phone\\s*lock|لاکر|اسکرین لاک)", RegexOption.IGNORE_CASE).containsMatchIn(l)) {
            val ok = VichiAccessibilityService.instance?.runGlobal("lock") ?: false
            if (ok) speakFromBg("اسکرین لاک کر دی ہے۔") else { openAccessibilitySettings(); speakFromBg("اسکرین لاک کرنے کے لیے ایکسیسیبلٹی آن کریں۔") }
            return
        }
        if (Regex("(read\\s*screen|screen\\s*parho|ye\\s*kya\\s*hai|اسکرین پڑھو)", RegexOption.IGNORE_CASE).containsMatchIn(l)) { readScreenAgent(""); return }
        if (Regex("(search|google|dhundo|dhoondho|kholo).*(chrome|browser|website|site)|\\b[a-z0-9-]+\\.(com|pk|io|org|net|ai)\\b", RegexOption.IGNORE_CASE).containsMatchIn(l)) {
            val dom = Regex("([a-z0-9-]+\\.(?:com|pk|io|org|net|ai)(?:/\\S*)?)", RegexOption.IGNORE_CASE).find(cmd)?.groupValues?.get(1)
            val q = cmd.replace(Regex("(?i)\\b(search|in|on|chrome|browser|website|site|karo|kro|open|google)\\b"), " ").trim()
            val url = if (dom != null) "https://$dom" else "https://www.google.com/search?q=${Uri.encode(q.ifBlank { cmd })}"
            try {
                val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage("com.android.chrome").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                activity.startActivity(i)
            } catch (_: Exception) {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            speakFromBg("کروم میں کھول رہا ہوں۔")
            return
        }
        val selfUi = Regex("(holo\\s*desk|holo\\s*disk|holidays?|hollow\\s*desk|halo\\s*desk|settings?|perms|permissions?|panels?|scan|vision|wake|bubble|calibrat|apps?\\s*dikhao|downloads?\\s*(scan|clean|organis)|app\\s*lock|lock\\s*karo|unlock\\s*karo|gallery|tasveer|photo.*(dhoondo|dikhao|kholo)|youtube\\s*(hub|list)|cloudstream\\s*(hub|list)|master\\s*agent|briefing)", RegexOption.IGNORE_CASE).containsMatchIn(l)
        if (selfUi) {
            activity.startActivity(Intent(activity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                activity.evalJs("window.runCommand && window.runCommand(${JSONObject.quote(cmd)});")
            }, 450L)
            return
        }
        if (Regex("(otp|code).*(daal|paste|fill|batao)", RegexOption.IGNORE_CASE).containsMatchIn(l) && !l.contains("gmail")) {
            val code = VichiNotifBrainService.lastOtp
            if (code.isNotBlank()) { typeLastOtp(); speakFromBg("کوڈ $code پیسٹ کر دیا ہے۔"); return }
        }
        val isAgent = Regex("(whatsapp|instagram|insta|youtube|facebook|tiktok|telegram|reddit|twitter|threads|linkedin|snapchat|pinterest|chrome).*(msg|message|chat|bhej|likh|send|status|updates?|dekhao|dikhao|check|scroll|reel|like|comment|follow|story|search|type|khol\\s*ke|krke|karke|aur)", RegexOption.IGNORE_CASE).containsMatchIn(l) ||
                      Regex("(msg|message)\\s*(bhejo|send|karo|kro|likho)|youtube|\\byt\\b|skip\\s*ad|subscription|comment\\s*reply|bore|song|gaana|inbox|notification|simosa|zong|gmail|drive|docs|chatgpt|playstore|screenshot|location|bluetooth|hotspot|airplane|dnd|battery|developer|camera|alarm|calendar|user\\s*change|etransit|stopwatch|bedtime|next\\s*video|agli\\s*video|cloudstream|cloud\\s*stream|next\\s*episode|scroll|reels|tap\\s*karo|type\\s*karo", RegexOption.IGNORE_CASE).containsMatchIn(l)
        if (isAgent) { agentRunner.start(cmd, ""); return }
        activity.evalJs("window.runCommand && window.runCommand(${JSONObject.quote(cmd)});")
    }
    @JavascriptInterface fun saveAgentCfg(cfgJson: String) = agentRunner.saveConfig(cfgJson)
    @JavascriptInterface fun startAgent(goal: String, cfgJson: String): String = if (!VichiGovernor.claimOnce("agent:$goal", 3000L)) JSONObject().put("ok", false).put("message", "Duplicate command skipped").toString() else agentRunner.start(goal, cfgJson)
    @JavascriptInterface fun stopAgent(): String { agentRunner.stop(); return JSONObject().put("ok", true).toString() }
    @JavascriptInterface fun confirmAgent(yes: Boolean): String { agentRunner.onUserConfirm(yes); return JSONObject().put("ok", true).toString() }
    @JavascriptInterface fun readScreenAgent(cfgJson: String) = agentRunner.readScreen(cfgJson)
    fun speakFromBg(text: String) { if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "vichi_bg_${System.currentTimeMillis()}") }
    fun logFromBg(msg: String, type: String = "vichi") { activity.evalJs("window.logTerminal && window.logTerminal(${JSONObject.quote(msg)}, ${JSONObject.quote(type)});") }

    @JavascriptInterface fun startHandTrack(): String = handTracker.start()
    @JavascriptInterface fun stopHandTrack() = handTracker.stop()
    @JavascriptInterface fun isHandModelReady(): Boolean = handTracker.isModelReady()

    @JavascriptInterface fun getDeviceTelemetry(): String = analyzer.getDeviceTelemetry()
    @JavascriptInterface fun listAllApps(): String = analyzer.listAllApps()
    @JavascriptInterface fun scanDownloads(): String = analyzer.scanDownloads()
    @JavascriptInterface fun organizeDownloads(): String = analyzer.organizeDownloads()
    @JavascriptInterface fun saveDownloadFile(name: String, content: String): String = analyzer.saveDownloadFile(name, content)
    @JavascriptInterface fun getSystemLevels(): String = analyzer.getSystemLevels()

    @JavascriptInterface fun searchGalleryThumbs(type: String, query: String, offset: Int, limit: Int): String = gallerySearch.searchThumbs(type, query, offset, limit)
    @JavascriptInterface fun pickMedia(type: String) = activity.launchMediaPicker(type)
    @JavascriptInterface fun openMediaUri(uriStr: String): String = gallerySearch.openMediaUri(uriStr)

    @JavascriptInterface fun appLockState(): String {
        val pm = activity.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val locked = AppLockStore.getLockedSet(activity)
        val seen = HashSet<String>(); val list = mutableListOf<Triple<String, String, Boolean>>()
        for (ri in pm.queryIntentActivities(main, 0)) {
            val pkg = ri.activityInfo.packageName
            if (!seen.add(pkg) || pkg == activity.packageName) continue
            list.add(Triple(ri.loadLabel(pm).toString(), pkg, pkg in locked))
        }
        list.sortWith(compareByDescending<Triple<String, String, Boolean>> { it.third }.thenBy { it.first.lowercase() })
        val arr = org.json.JSONArray()
        for ((lbl, pkg, lk) in list) arr.put(JSONObject().put("label", lbl).put("pkg", pkg).put("locked", lk))
        return JSONObject().put("hasPin", AppLockStore.hasPin(activity)).put("bio", AppLockStore.isBioEnabled(activity)).put("apps", arr).toString()
    }
    @JavascriptInterface fun appLockSetPin(pin: String): Boolean = AppLockStore.setPin(activity, pin)
    @JavascriptInterface fun appLockVerifyPin(pin: String): Boolean = AppLockStore.verifyPin(activity, pin)
    @JavascriptInterface fun appLockToggle(pkg: String, lock: Boolean): String {
        if (lock && !AppLockStore.hasPin(activity)) return JSONObject().put("ok", false).put("needPin", true).toString()
        AppLockStore.setLocked(activity, pkg, lock)
        return JSONObject().put("ok", true).toString()
    }
    @JavascriptInterface fun appLockSetBio(on: Boolean) = AppLockStore.setBioEnabled(activity, on)

    @JavascriptInterface fun getLastOtp(): String = JSONObject().put("code", VichiNotifBrainService.lastOtp).put("source", VichiNotifBrainService.lastOtpSource).toString()
    @JavascriptInterface fun getRecentNotifications(): String = VichiNotifBrainService.recentJson()
    @JavascriptInterface fun typeLastOtp(): Boolean = if (VichiNotifBrainService.lastOtp.isNotBlank()) VichiAccessibilityService.instance?.typeText(VichiNotifBrainService.lastOtp, "", false) ?: false else false
    @JavascriptInterface fun readQuickBar() = DeviceQuickController.readQuickBar(this)
    @JavascriptInterface fun takeScreenshot(): Boolean = DeviceQuickController.takeScreenshot(this)
    @JavascriptInterface fun toggleQuickTile(name: String): Boolean = DeviceQuickController.toggleQuickTile(listOf(name), this)
    @JavascriptInterface fun setSystemAlarm(h: Int, m: Int, lbl: String) = DeviceQuickController.setSystemAlarm(activity, h, m, lbl, this)
    @JavascriptInterface fun readHardwareSteps() = DeviceQuickController.readSteps(activity) { s -> activity.evalJs("window.__onStepsResult && window.__onStepsResult($s);") }

    @JavascriptInterface fun addCalendarEvent(t: String, d: String, ms: Long) = DeviceQuickController.addCalendarEvent(activity, t, d, ms, this)
    @JavascriptInterface fun getLearnedSummary(): String = SelfResearchEngine.getSummary(activity)
    @JavascriptInterface fun getEvolutionLog(): String = SelfResearchEngine.getEvolutionLog(activity)
    @JavascriptInterface fun getEvolutionQueue(): String = SelfResearchEngine.getEvolutionQueue(activity)
    @JavascriptInterface fun addEvolutionItem(title: String, reason: String): Boolean { SelfResearchEngine.enqueueEvolutionItem(activity, title, reason, "HIGH"); return true }
    @JavascriptInterface fun govStatus(): String = VichiGovernor.statusJson(activity)
    @JavascriptInterface fun govPrune(): String = VichiGovernor.pruneStale(activity)
    @JavascriptInterface fun govCanCall(lane: String): Boolean = VichiGovernor.allowAiCall(lane)
    @JavascriptInterface fun findPdfs(query: String): String = pdfReader.findPdfs(query, 15)
    @JavascriptInterface fun renderPdfPage(uriStr: String, pageIdx: Int): String = pdfReader.renderPdfPageBase64(uriStr, pageIdx)
    @JavascriptInterface fun getProactiveEvents(): String = VichiNotifBrainService.getProactiveJson(activity)
    @JavascriptInterface fun clearProactiveEvents() { VichiNotifBrainService.clearProactive(activity) }
    @JavascriptInterface fun setDailyRoutine(name: String, hour: Int, minute: Int, on: Boolean): String {
        val cat = if (name.contains("zong", true)) "DAILY_ZONG" else "DAILY_SIMOSA"
        val id = cat.lowercase()
        if (!on) return reminders.deleteReminder(id)
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(java.util.Calendar.MINUTE, minute.coerceIn(0, 59))
            set(java.util.Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        val title = if (cat == "DAILY_ZONG") "Daily Zong MB Claim" else "Daily Simosa MB & Streak"
        return reminders.scheduleReminder(id, title, "V.I.C.H.I routine: MB aur streak claim kar lein!", cal.timeInMillis, cat)
    }
    @JavascriptInterface fun startStepSession(mode: String) { StepTrackerEngine.startSession(activity, mode) { r -> activity.evalJs("window.__onStepSession && window.__onStepSession(${JSONObject.quote(r)});") } }
    @JavascriptInterface fun stopStepSession() { StepTrackerEngine.stopSession(activity) { r -> activity.evalJs("window.__onStepSession && window.__onStepSession(${JSONObject.quote(r)});") } }
    @JavascriptInterface fun getStepSummary() { StepTrackerEngine.getSummary(activity) { r -> activity.evalJs("window.__onStepSummary && window.__onStepSummary(${JSONObject.quote(r)});") } }
    @JavascriptInterface fun setNightStepAlert(hour: Int, minute: Int, on: Boolean): String {
        if (!on) return reminders.deleteReminder("step_night_summary")
        val cal = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, hour); set(java.util.Calendar.MINUTE, minute); set(java.util.Calendar.SECOND, 0); if (timeInMillis <= System.currentTimeMillis()) add(java.util.Calendar.DAY_OF_YEAR, 1) }
        return reminders.scheduleReminder("step_night_summary", "Walk & Running Summary", "Offline step summary", cal.timeInMillis, "STEP_NIGHT_SUMMARY")
    }
    @JavascriptInterface fun setDailyCustomReminder(title: String, hour: Int, minute: Int): String {
        val cal = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23)); set(java.util.Calendar.MINUTE, minute.coerceIn(0, 59)); set(java.util.Calendar.SECOND, 0); if (timeInMillis <= System.currentTimeMillis()) add(java.util.Calendar.DAY_OF_YEAR, 1) }
        return reminders.scheduleReminder("d_${System.currentTimeMillis()}", "Daily Reminder", title, cal.timeInMillis, "DAILY_CUSTOM")
    }
    @JavascriptInterface fun runTrajectoryEvals(): String = TrajectoryEvalEngine.runAllJson()
    @JavascriptInterface fun getModelSwitchLog(): String = VichiAiClient.getSwitchLog()
    @JavascriptInterface fun clearModelSwitchLog() { VichiAiClient.clearSwitchLog() }
    @JavascriptInterface fun masterOsRoute(raw: String): String = VichiMasterOs.routeJson(raw)
    @JavascriptInterface fun buildHandoffPrompt(goal: String, stack: String): String = VichiMasterOs.buildHandoff(goal, stack)
    @JavascriptInterface fun buildFeatureContract(feature: String, shipped: Boolean): String = VichiMasterOs.buildFeatureContract(feature, shipped)
    @JavascriptInterface fun scoreCritic6D(text: String, medium: String): String = VichiMasterOs.scoreCritic6D(text, medium)
    @JavascriptInterface fun saveConsistencyKit(name: String, jsonStr: String): Boolean = VichiConsistencyVault.saveKit(activity, name, jsonStr)
    @JavascriptInterface fun listConsistencyKits(): String = VichiConsistencyVault.listJson(activity)
    @JavascriptInterface fun deleteConsistencyKit(name: String): Boolean = VichiConsistencyVault.deleteKit(activity, name)
    @JavascriptInterface fun buildMediaPackage(medium: String, idea: String, ratio: String, duration: String, kitName: String): String = VichiMediaStudio.buildPackageJson(medium, idea, ratio, duration, if (kitName.isNotBlank()) VichiConsistencyVault.getKit(activity, kitName) else null)
    @JavascriptInterface fun validateMediaPrompt(medium: String, prompt: String, model: String): String {
        val r = VichiMediaStudio.validatePrompt(medium, prompt, model)
        return JSONObject().put("ok", r.ok).put("score", r.score).put("passed", r.passedCount).put("issues", org.json.JSONArray(r.issues)).put("autoFixed", r.autoFixed).toString()
    }
    @JavascriptInterface fun getLastReminderTask(): String = lastReminderTask
    @JavascriptInterface fun openV8Hub() { activity.startActivity(Intent(activity, VichiHubActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    @JavascriptInterface fun getClipboardText(): String = try { val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager; cm.primaryClip?.getItemAt(0)?.coerceToText(activity)?.toString() ?: "" } catch (_: Exception) { "" }
    @JavascriptInterface fun recordMistake(goal: String, reason: String): Boolean { SelfResearchEngine.recordMistake(activity, goal, reason); return true }
    @JavascriptInterface fun researchBackground(topic: String, cfgJson: String) = SelfResearchEngine.researchBackground(topic, try { JSONObject(cfgJson) } catch (_: Exception) { JSONObject() }, activity, this)
    @JavascriptInterface fun sendPatchToTermux(code: String) = SelfResearchEngine.sendPatchToTermux(code, activity, this)

    fun shutdown() {
        try { handTracker.shutdown() } catch (_: Exception) {}
        tts?.stop(); tts?.shutdown() }
    private fun err(msg: String) = JSONObject().put("ok", false).put("message", msg).toString()
}

package com.vichi.assistant

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject

class VichiNotifBrainService : NotificationListenerService() {

    companion object {
        @Volatile var lastOtp = ""
        @Volatile var lastOtpSource = ""
        @Volatile var lastSuggestedAlarm = ""
        private val recent = ArrayDeque<JSONObject>()

        fun isEnabled(ctx: Context): Boolean {
            val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: ""
            return flat.contains(ComponentName(ctx, VichiNotifBrainService::class.java).flattenToString())
        }

        fun openSettings(ctx: Context) {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        fun recentJson(): String = synchronized(recent) {
            val arr = JSONArray(); recent.forEach { arr.put(it) }; arr.toString()
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val ex = sbn.notification?.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim() ?: ""
        if (title.isBlank() && text.isBlank()) return
        val full = "$title: $text"

        synchronized(recent) {
            if (recent.size >= 25) recent.removeFirst()
            recent.addLast(JSONObject().put("pkg", sbn.packageName).put("title", title).put("text", text).put("ts", System.currentTimeMillis()))
        }

        // 1. Auto OTP / Verification Code Extractor (Gmail, Messages, Simosa, etc.)
        val otpM = Regex("(?i)(?:otp|pin|code|verification|passcode)[^\\d]{0,16}(\\d{4,8})|(\\d{4,8})[^\\d]{0,12}(?:is your|otp|pin|code)").find(full)
        val code = otpM?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
        if (!code.isNullOrBlank()) {
            lastOtp = code; lastOtpSource = title.ifBlank { sbn.packageName }
            MainActivity.activeInstance?.evalJs("window.__onVichiOtp && window.__onVichiOtp(${JSONObject.quote(code)}, ${JSONObject.quote(lastOtpSource)});")
        }

        // 2. Proactive Schedule / Alarm Detection ("kal subha 6 baje..." -> suggest 5 AM alarm)
        val timeM = Regex("(?i)(kal|tomorrow|subha|morning).*?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|baje|bhaje)?").find(full)
        if (timeM != null) {
            var hr = timeM.groupValues[2].toIntOrNull() ?: 6
            if (Regex("(?i)pm|sham|shaam|raat").containsMatchIn(timeM.value) && hr in 1..11) hr += 12
            val alarmHr = (hr - 1).coerceIn(0, 23)
            lastSuggestedAlarm = "$alarmHr:00|$title|$text"
            MainActivity.activeInstance?.evalJs("window.__onProactiveEvent && window.__onProactiveEvent('alarm', ${JSONObject.quote(lastSuggestedAlarm)});")
        }

        // 3. Proactive Birthday Detection
        if (Regex("(?i)(birthday|janamdin|salgirah|bday)").containsMatchIn(full)) {
            MainActivity.activeInstance?.evalJs("window.__onProactiveEvent && window.__onProactiveEvent('birthday', ${JSONObject.quote(full.take(120))});")
        }
    }
}

package com.vichi.assistant

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

class ReminderEngine(private val context: Context) {

    private val prefs = context.getSharedPreferences("vichi_reminders", Context.MODE_PRIVATE)

    fun scheduleReminder(id: String, title: String, message: String, triggerAtMs: Long, category: String): String {
        val cleanId = if (id.isBlank()) "rem_${System.currentTimeMillis()}" else id
        val arr = loadArray()
        val updated = JSONArray()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            if (item.optString("id") != cleanId) updated.put(item)
        }
        val obj = JSONObject()
            .put("id", cleanId)
            .put("title", title)
            .put("message", message)
            .put("triggerAtMs", triggerAtMs)
            .put("category", category.ifBlank { "general" })
        updated.put(obj)
        prefs.edit().putString("items", updated.toString()).apply()

        setAlarm(cleanId, title, message, triggerAtMs, category)
        return JSONObject().put("ok", true).put("reminder", obj).toString()
    }

    private fun setAlarm(id: String, title: String, message: String, triggerAtMs: Long, category: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("id", id)
            putExtra("title", title)
            putExtra("message", message)
            putExtra("category", category)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val safeTime = maxOf(triggerAtMs, System.currentTimeMillis() + 2000L)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTime, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTime, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTime, pi)
        }
    }

    fun listReminders(): String {
        val arr = loadArray()
        return JSONObject().put("ok", true).put("reminders", arr).toString()
    }

    fun deleteReminder(id: String): String {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            id.hashCode(),
            Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)

        val arr = loadArray()
        val updated = JSONArray()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            if (item.optString("id") != id) updated.put(item)
        }
        prefs.edit().putString("items", updated.toString()).apply()
        return JSONObject().put("ok", true).toString()
    }

    fun rescheduleAll() {
        val now = System.currentTimeMillis()
        val arr = loadArray()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val t = item.optLong("triggerAtMs", 0L)
            if (t > now) {
                setAlarm(
                    item.optString("id"),
                    item.optString("title"),
                    item.optString("message"),
                    t,
                    item.optString("category")
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    fun checkSystemUpdateStatus(): String {
        val pm = context.packageManager
        val recentApps = JSONArray()
        val list = pm.getInstalledPackages(0)
            .filter { (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM == 0 }
            .sortedByDescending { it.lastUpdateTime }
            .take(5)
        for (p in list) {
            val label = p.applicationInfo?.let { pm.getApplicationLabel(it).toString() } ?: p.packageName
            recentApps.put(JSONObject().put("app", label).put("version", p.versionName ?: ""))
        }
        return JSONObject()
            .put("ok", true)
            .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
            .put("androidVersion", Build.VERSION.RELEASE)
            .put("sdk", Build.VERSION.SDK_INT)
            .put("securityPatch", Build.VERSION.SECURITY_PATCH)
            .put("recentAppUpdates", recentApps)
            .toString()
    }

    private fun loadArray(): JSONArray {
        return try { JSONArray(prefs.getString("items", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
    }
}

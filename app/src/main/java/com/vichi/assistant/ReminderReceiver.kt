package com.vichi.assistant

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "V.I.C.H.I Reminder"
        val msg = intent.getStringExtra("message") ?: "Aapka zaroori reminder!"
        val cat = intent.getStringExtra("category") ?: "general"
        val id = intent.getStringExtra("id") ?: "rem"

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "vichi_reminders"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "V.I.C.H.I Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Birthdays, Game Events & Update Reminders"
                enableVibration(true)
            }
            nm.createNotificationChannel(ch)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(context, id.hashCode(), openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(if (title.equals(cat, true)) "V.I.C.H.I · $cat" else "[$cat] $title")
            .setContentText(msg)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        if (cat != "STEP_NIGHT_SUMMARY") nm.notify(id.hashCode(), notif)
        if (cat == "DAILY_SIMOSA" || cat == "DAILY_ZONG" || cat == "DAILY_CUSTOM") {
            ReminderEngine(context).scheduleReminder(id, title, msg, System.currentTimeMillis() + 86_400_000L, cat)
        }
        if (cat == "STEP_NIGHT_SUMMARY") {
            ReminderEngine(context).scheduleReminder(id, title, msg, System.currentTimeMillis() + 86_400_000L, cat)
            val pr = goAsync()
            StepTrackerEngine.getSummary(context) { js ->
                try {
                    val o = try { org.json.JSONObject(js) } catch (_: Exception) { org.json.JSONObject() }
                    val st = o.optInt("steps", 0); val km = o.optString("km", "0.00")
                    val sn = NotificationCompat.Builder(context, channelId).setSmallIcon(android.R.drawable.ic_menu_directions)
                        .setContentTitle("Aaj Ki Walk / Running Summary").setContentText("Aaj aapne $st steps (~$km km) complete kiye! (100% Offline)").setAutoCancel(true).build()
                    nm.notify(8822, sn)
                } finally { pr.finish() }
            }
        }
        val isAutoTask = (cat == "DAILY_SIMOSA" || cat == "DAILY_ZONG" || Regex("(whatsapp|msg|message|simosa|zong|mb\\s*claim|youtube)", RegexOption.IGNORE_CASE).containsMatchIn(msg))
        if (isAutoTask) {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
            val br = VichiBridge.activeBridge
            val goal = if (cat == "DAILY_ZONG") "My Zong daily free MB claim karo" else if (cat == "DAILY_SIMOSA") "Simosa app mein aaj ke free MB aur daily streak claim karo" else msg
            br?.lastReminderTask = goal
            if (!km.isKeyguardLocked && VichiAccessibilityService.instance != null && br != null && !VichiGovernor.isBusyByOther("a11y_agent")) {
                br.startAgent(goal, "")
                val autoN = NotificationCompat.Builder(context, channelId).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("V.I.C.H.I Auto-Task Started").setContentText("Reminder khud chala raha hoon: $goal").setAutoCancel(true).build()
                nm.notify(id.hashCode() + 1, autoN)
            }
        }
        if (false) {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
            val br = VichiBridge.activeBridge
            val goal = if (cat == "DAILY_ZONG") "My Zong daily free MB claim karo" else "Simosa app mein aaj ke free MB aur daily streak claim karo"
            if (!km.isKeyguardLocked && VichiAccessibilityService.instance != null && br != null && !VichiGovernor.isBusyByOther("a11y_agent")) {
                br.startAgent(goal, "")
                val autoN = NotificationCompat.Builder(context, channelId).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("V.I.C.H.I Auto-Task Started").setContentText("Reminder dekh kar khud chala raha hoon: $goal").setAutoCancel(true).build()
                nm.notify(id.hashCode() + 1, autoN)
            }
        }
    }
}

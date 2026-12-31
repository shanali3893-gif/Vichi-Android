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
            .setContentTitle("[$cat] $title")
            .setContentText(msg)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        nm.notify(id.hashCode(), notif)
        if (cat == "DAILY_SIMOSA" || cat == "DAILY_ZONG") {
            ReminderEngine(context).scheduleReminder(id, title, msg, System.currentTimeMillis() + 86_400_000L, cat)
        }
    }
}

package com.vichi.assistant

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

class VichiCallReceiver : BroadcastReceiver() {

    companion object {
        @Volatile private var lastState = ""
        @Volatile private var lastTs = 0L

        fun answerCall(ctx: Context) {
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) return
            try {
                val tm = ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
                @Suppress("DEPRECATION") tm.acceptRingingCall()
            } catch (_: Exception) {}
        }

        fun endCall(ctx: Context) {
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) return
            try {
                if (Build.VERSION.SDK_INT >= 28) {
                    val tm = ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
                    @Suppress("DEPRECATION") tm.endCall()
                }
            } catch (_: Exception) {}
        }

        fun toggleSpeaker(ctx: Context): Boolean = try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            val next = !am.isSpeakerphoneOn; am.isSpeakerphoneOn = next; next
        } catch (_: Exception) { false }

        fun toggleMute(ctx: Context): Boolean = try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val next = !am.isMicrophoneMute; am.isMicrophoneMute = next; next
        } catch (_: Exception) { false }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        if (!context.getSharedPreferences("vichi_prefs", Context.MODE_PRIVATE).getBoolean("call_assistant", false)) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val now = System.currentTimeMillis()
        if (state == lastState && now - lastTs < 3500L) return
        lastState = state; lastTs = now

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                @Suppress("DEPRECATION")
                val num = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) ?: ""
                val who = lookupContact(context, num).ifBlank { if (num.isNotBlank()) num else "Unknown" }
                VichiBridge.activeBridge?.speakFromBg("$who کی کال آ رہی ہے۔")
                VichiBubbleService.activeBubble?.showCallControls(who, true)
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK -> VichiBubbleService.activeBubble?.showCallControls("Call Active", false)
            TelephonyManager.EXTRA_STATE_IDLE -> VichiBubbleService.activeBubble?.hideCallControls()
        }
    }

    private fun lookupContact(ctx: Context, number: String): String {
        if (number.isBlank() || ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return ""
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            ctx.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) ?: "" else ""
            } ?: ""
        } catch (_: Exception) { "" }
    }
}

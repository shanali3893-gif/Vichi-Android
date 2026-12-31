package com.vichi.assistant

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings

object DeviceQuickController {

    fun takeScreenshot(bridge: VichiBridge): Boolean {
        val a11y = VichiAccessibilityService.instance ?: run {
            bridge.openAccessibilitySettings(); bridge.speakFromBg("اسکرین شاٹ کے لیے ایکسیسیبلٹی آن کریں۔"); return false
        }
        val ok = if (Build.VERSION.SDK_INT >= 28) a11y.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT) else false
        bridge.speakFromBg(if (ok) "اسکرین شاٹ لے لیا ہے۔" else "اسکرین شاٹ کے لیے اینڈرائیڈ نو یا نیا ورژن ضروری ہے۔")
        return ok
    }

    private fun tileIsOn(dump: String, tileNames: List<String>): Boolean? {
        val nodes = try { org.json.JSONObject(dump).optJSONArray("nodes") } catch (_: Exception) { null } ?: return null
        for (i in 0 until nodes.length()) {
            val n = nodes.optJSONObject(i) ?: continue
            val label = (n.optString("text") + " " + n.optString("desc")).lowercase()
            if (tileNames.none { label.contains(it.lowercase()) }) continue
            val st = n.optString("state").lowercase()
            if (st.contains("on") || st.contains("enabled") || n.optBoolean("checked", false)) return true
            if (st.contains("off") || st.contains("disabled") || (n.has("checked") && !n.optBoolean("checked"))) return false
            if (label.contains(", on") || label.endsWith(" on")) return true
            if (label.contains(", off") || label.endsWith(" off")) return false
        }
        return null
    }

    fun toggleQuickTile(tileNames: List<String>, bridge: VichiBridge, desiredOn: Boolean? = null): Boolean {
        val a11y = VichiAccessibilityService.instance ?: run {
            bridge.openAccessibilitySettings(); bridge.speakFromBg("کنٹرول کے لیے ایکسیسیبلٹی آن کریں۔"); return false
        }
        Thread {
            a11y.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS); Thread.sleep(900)
            var dump = a11y.dumpScreenTree()
            var curOn = tileIsOn(dump, tileNames)
            if (curOn == null && !tileNames.any { dump.contains(it, true) }) {
                a11y.scroll("left"); Thread.sleep(700)
                dump = a11y.dumpScreenTree(); curOn = tileIsOn(dump, tileNames)
            }
            if (desiredOn != null && curOn == desiredOn) {
                a11y.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                bridge.speakFromBg("${tileNames.first()} پہلے سے ${if (desiredOn) "آن" else "بند"} ہے۔")
                return@Thread
            }
            val hit = tileNames.any { a11y.clickByText(it) }
            Thread.sleep(550)
            a11y.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            bridge.speakFromBg(if (hit) "${tileNames.first()} ${if (desiredOn == true) "آن" else if (desiredOn == false) "بند" else "ٹوگل"} کر دیا ہے۔" else "${tileNames.first()} ٹائل اسکرین پر نہیں ملا۔")
        }.start()
        return true
    }

    fun readQuickBar(bridge: VichiBridge) {
        val a11y = VichiAccessibilityService.instance ?: run { bridge.openAccessibilitySettings(); return }
        Thread {
            a11y.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS); Thread.sleep(900)
            val d1 = a11y.dumpScreenTree()
            a11y.scroll("left"); Thread.sleep(700)
            val d2 = a11y.dumpScreenTree()
            a11y.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            val tiles = mutableListOf<String>()
            for (d in listOf(d1, d2)) {
                val nodes = try { org.json.JSONObject(d).optJSONArray("nodes") } catch (_: Exception) { null } ?: continue
                for (i in 0 until nodes.length()) {
                    val t = nodes.optJSONObject(i)?.optString("text")?.trim() ?: ""
                    if (t.length in 3..30 && t !in tiles) tiles.add(t)
                }
            }
            bridge.logFromBg("Quick Bar Tiles: " + tiles.joinToString(", "), "vichi")
            bridge.speakFromBg("کوئیک سیٹنگز کے تمام ٹائلز اسکرین پر پڑھ کر دکھا دیے ہیں۔")
        }.start()
    }

    fun setSystemAlarm(ctx: Context, hour: Int, minute: Int, label: String, bridge: VichiBridge) {
        try {
            val i = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "V.I.C.H.I Alarm" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(i)
            bridge.speakFromBg("$hour بج کر $minute منٹ کا الارم لگا دیا ہے۔")
        } catch (_: Exception) {
            bridge.speakFromBg("الارم سیٹ نہیں ہو سکا۔")
        }
    }

    fun addCalendarEvent(ctx: Context, title: String, desc: String, startMs: Long, bridge: VichiBridge) {
        try {
            val i = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).apply {
                putExtra(CalendarContract.Events.TITLE, title)
                putExtra(CalendarContract.Events.DESCRIPTION, desc)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMs + 3600_000L)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(i)
            bridge.speakFromBg("کیلنڈر میں $title کا ایونٹ کھول دیا ہے۔")
        } catch (_: Exception) {
            bridge.speakFromBg("کیلنڈر ایپ نہیں کھل سکی۔")
        }
    }

    fun readSteps(ctx: Context, onSteps: (Int) -> Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (sensor == null) { onSteps(-1); return }
        val done = java.util.concurrent.atomic.AtomicBoolean(false)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent?) {
                if (done.compareAndSet(false, true)) {
                    sm.unregisterListener(this)
                    onSteps(e?.values?.firstOrNull()?.toInt() ?: 0)
                }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (done.compareAndSet(false, true)) {
                sm.unregisterListener(listener)
                onSteps(-1)
            }
        }, 3000L)
    }

    fun openDevOptions(ctx: Context, bridge: VichiBridge) {
        try {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            bridge.speakFromBg("ڈیولپر آپشنز کھول دیے ہیں۔")
        } catch (_: Exception) {
            ctx.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            bridge.speakFromBg("اباؤٹ فون کھولا ہے، ڈیولپر آپشنز کے لیے بلڈ نمبر سات بار ٹیپ کریں۔")
        }
    }

    fun openBatterySettings(ctx: Context, bridge: VichiBridge) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            bridge.speakFromBg("بیٹری یوزیج سیٹنگز کھول دی ہیں۔")
        } catch (_: Exception) {
            ctx.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

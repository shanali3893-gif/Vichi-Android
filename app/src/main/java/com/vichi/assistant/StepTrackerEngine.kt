package com.vichi.assistant

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

object StepTrackerEngine {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vichi_steps_v1", Context.MODE_PRIVATE)
    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun readRaw(ctx: Context, onVal: (Int) -> Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val s = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (s == null) { onVal(-1); return }
        val done = AtomicBoolean(false)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent?) {
                if (done.compareAndSet(false, true)) { sm.unregisterListener(this); onVal(e?.values?.firstOrNull()?.toInt() ?: 0) }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sm.registerListener(l, s, SensorManager.SENSOR_DELAY_UI)
        Handler(Looper.getMainLooper()).postDelayed({ if (done.compareAndSet(false, true)) { sm.unregisterListener(l); onVal(-1) } }, 2800L)
    }

    private fun syncDaily(ctx: Context, raw: Int): Int {
        val p = prefs(ctx); val td = today()
        if (raw < 0) return p.getInt("last_daily", 0)
        val lastDay = p.getString("day", "") ?: ""
        var base = p.getInt("base", raw)
        var saved = p.getInt("saved_today", 0)
        if (lastDay != td) { base = raw; saved = 0 }
        else if (raw < base) { saved = p.getInt("last_daily", 0); base = raw }
        val daily = (raw - base).coerceAtLeast(0) + saved
        p.edit().putString("day", td).putInt("base", base).putInt("saved_today", saved).putInt("last_raw", raw).putInt("last_daily", daily).apply()
        return daily
    }

    fun startSession(ctx: Context, mode: String, onDone: (String) -> Unit) {
        readRaw(ctx) { raw ->
            if (raw < 0) { onDone(JSONObject().put("ok", false).put("message", "Hardware step sensor unavailable").toString()); return@readRaw }
            syncDaily(ctx, raw)
            prefs(ctx).edit().putBoolean("sess_on", true).putString("sess_mode", mode).putInt("sess_start", raw).putLong("sess_ts", System.currentTimeMillis()).apply()
            onDone(JSONObject().put("ok", true).put("mode", mode).put("startRaw", raw).toString())
        }
    }

    fun stopSession(ctx: Context, onDone: (String) -> Unit) {
        readRaw(ctx) { raw ->
            val p = prefs(ctx); val mode = p.getString("sess_mode", "walk") ?: "walk"
            val stRaw = p.getInt("sess_start", raw); val stTs = p.getLong("sess_ts", System.currentTimeMillis())
            val curRaw = if (raw >= 0) raw else p.getInt("last_raw", stRaw)
            val steps = if (curRaw >= stRaw) curRaw - stRaw else 0
            val mins = ((System.currentTimeMillis() - stTs) / 60000.0).coerceAtLeast(0.1)
            val spm = steps / mins
            val isRun = mode.contains("run", true) || spm >= 132.0
            val km = steps * (if (isRun) 0.00105 else 0.000762)
            val kcal = (steps * (if (isRun) 0.065 else 0.040)).toInt()
            p.edit().putBoolean("sess_on", false).apply()
            syncDaily(ctx, raw)
            onDone(JSONObject().put("ok", true).put("mode", if (isRun) "running" else "walk")
                .put("steps", steps).put("km", String.format(Locale.US, "%.2f", km)).put("runKm", String.format(Locale.US, "%.2f", runKm))
                .put("mins", String.format(Locale.US, "%.1f", mins)).put("kcal", kcal).toString())
        }
    }

    fun getSummary(ctx: Context, onDone: (String) -> Unit) {
        readRaw(ctx) { raw ->
            val daily = syncDaily(ctx, raw)
            val p = prefs(ctx); val sessOn = p.getBoolean("sess_on", false)
            val sessSteps = if (sessOn && raw >= p.getInt("sess_start", raw)) raw - p.getInt("sess_start", raw) else 0
            val walkKm = daily * 0.00076; val runKm = daily * 0.00100; val km = walkKm
            onDone(JSONObject().put("ok", raw >= 0).put("steps", daily).put("km", String.format(Locale.US, "%.2f", km))
                .put("sessionActive", sessOn).put("sessionSteps", sessSteps).put("sessionKm", String.format(Locale.US, "%.2f", sessSteps * 0.00095)).toString())
        }
    }
}

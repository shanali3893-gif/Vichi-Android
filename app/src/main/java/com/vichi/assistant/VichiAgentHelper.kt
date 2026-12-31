package com.vichi.assistant

import android.content.Context
import org.json.JSONObject

object VichiAgentHelper {
    private fun mem(ctx: Context) = ctx.getSharedPreferences("vichi_content_memory", Context.MODE_PRIVATE)
    private fun skills(ctx: Context) = ctx.getSharedPreferences("vichi_learned_skills", Context.MODE_PRIVATE)

    fun learnAction(ctx: Context, pkg: String, action: String, target: String, cx: Float, cy: Float) {
        if (pkg.isBlank() || action.isBlank()) return
        skills(ctx).edit()
            .putString("${pkg}_${action}_target", target)
            .putFloat("${pkg}_${action}_cx", cx)
            .putFloat("${pkg}_${action}_cy", cy)
            .apply()
    }

    fun getLearnedAction(ctx: Context, pkg: String, action: String): Triple<String, Float, Float>? {
        val sp = skills(ctx)
        val tgt = sp.getString("${pkg}_${action}_target", "") ?: ""
        val cx = sp.getFloat("${pkg}_${action}_cx", -1f)
        val cy = sp.getFloat("${pkg}_${action}_cy", -1f)
        return if (tgt.isNotBlank() || cx > 0f) Triple(tgt, cx, cy) else null
    }

    fun saveSeen(ctx: Context, app: String, title: String) {
        if (title.length < 4) return
        val cur = mem(ctx).getString(app, "") ?: ""
        val list = (listOf(title.take(65)) + cur.split("|").filter { it.isNotBlank() && !it.equals(title, true) }).take(12)
        mem(ctx).edit().putString(app, list.joinToString("|")).apply()
    }

    fun getSeen(ctx: Context, app: String): String = mem(ctx).getString(app, "") ?: ""

    fun clearNotifIfBlocking(a11y: VichiAccessibilityService, screen: String): Boolean {
        if (!screen.contains("com.android.systemui", true)) return false
        a11y.dismissHeadsUp()
        Thread.sleep(650)
        return true
    }

    fun waitIfAppLocked(a11y: VichiAccessibilityService, bridge: VichiBridge): Boolean {
        val d = a11y.dumpScreenTree()
        if (!(d.contains("com.vichi.assistant", true) && d.contains("LOCKED", true))) return false
        bridge.speakFromBg("پہلے ایپ لاک کھولیں، میں انتظار کر رہا ہوں۔")
        bridge.logFromBg("App Lock detected — waiting for unlock...", "warn")
        for (i in 1..30) {
            Thread.sleep(1000)
            val nd = a11y.dumpScreenTree()
            if (!(nd.contains("com.vichi.assistant", true) && nd.contains("LOCKED", true))) {
                Thread.sleep(600)
                return true
            }
        }
        return false
    }

    fun waitApp(a11y: VichiAccessibilityService, pkgPart: String, maxMs: Long = 5500L): Boolean {
        val end = System.currentTimeMillis() + maxMs
        while (System.currentTimeMillis() < end) {
            val d = a11y.dumpScreenTree()
            if (d.contains("com.android.systemui", true)) { a11y.dismissHeadsUp(); Thread.sleep(600); continue }
            if (d.contains("com.vichi.assistant", true) && d.contains("LOCKED", true)) { Thread.sleep(900); continue }
            if (d.contains(pkgPart, true) && d.length > 180) { Thread.sleep(500); return true }
            Thread.sleep(380)
        }
        return false
    }

    fun emitStep(agent: String, act: String, msg: String) {
        VichiBubbleService.activeBubble?.setBubbleState(agent.take(3).uppercase(), true)
        MainActivity.activeInstance?.evalJs(
            "window.__onAgentTelemetry && window.__onAgentTelemetry(1, 1, ${JSONObject.quote(agent)}, ${JSONObject.quote(act)}, ${JSONObject.quote(msg)});"
        )
    }
}

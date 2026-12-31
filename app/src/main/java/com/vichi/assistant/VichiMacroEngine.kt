package com.vichi.assistant

import android.content.Context

object VichiMacroEngine {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vichi_macros_v1", Context.MODE_PRIVATE)

    private fun normalizeKey(goal: String): String {
        val l = goal.lowercase()
        return when {
            l.contains("simosa") -> "macro_simosa_claim"
            l.contains("zong") -> "macro_zong_claim"
            l.contains("whatsapp") -> if (l.contains("call")) "macro_wa_call" else "macro_wa_msg"
            l.contains("youtube") -> if (l.contains("history")) "macro_yt_hist" else "macro_yt_play"
            l.contains("cloudstream") -> if (l.contains("history") || l.contains("resume")) "macro_cs_hist" else "macro_cs_play"
            l.contains("gmail") -> "macro_gmail"
            else -> "m_" + l.split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }.take(3).joinToString("_")
        }
    }

    fun recordSuccess(ctx: Context, goal: String, steps: List<String>) {
        if (steps.isEmpty()) return
        val clean = steps.filter { !it.startsWith("FAILED_") && !it.startsWith("RECOVERY") && it != "BAD_JSON" }
        if (clean.isEmpty()) return
        val k = normalizeKey(goal)
        prefs(ctx).edit().putString(k, clean.takeLast(8).joinToString(" -> ")).apply()
    }

    fun demote(ctx: Context, goal: String) {
        val k = normalizeKey(goal)
        val p = prefs(ctx)
        val fails = p.getInt("fail_$k", 0) + 1
        if (fails >= 2) p.edit().remove(k).remove("fail_$k").apply()
        else p.edit().putInt("fail_$k", fails).apply()
    }

    fun getHint(ctx: Context, goal: String): String {
        val k = normalizeKey(goal)
        return prefs(ctx).getString(k, "") ?: ""
    }
}

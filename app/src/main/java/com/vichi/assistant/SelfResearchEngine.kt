package com.vichi.assistant

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object SelfResearchEngine {
    @Volatile private var lastBgResearchMs = 0L

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vichi_learned_kb", Context.MODE_PRIVATE)

    private fun mistakePrefs(ctx: Context) = ctx.getSharedPreferences("vichi_mistakes_kb", Context.MODE_PRIVATE)

    fun recordMistake(ctx: Context, goal: String, reason: String, lesson: String = "") {
        if (goal.isBlank()) return
        val key = goal.lowercase().replace(Regex("[^a-z0-9]+"), "_").take(50)
        val ts = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date())
        val rxSec = Regex("(AIza[0-9A-Za-z_-]{15,}|sk-[0-9A-Za-z_-]{12,}|\\b\\d{4,8}\\b(?=.*(?:otp|pin|code)))", RegexOption.IGNORE_CASE)
        val safeG = goal.replace(rxSec, "[REDACTED]").take(90)
        val safeR = reason.replace(rxSec, "[REDACTED]").take(140)
        val entry = "[$ts] Goal: $safeG | Issue: $safeR${if (lesson.isNotBlank()) " | Fix: $lesson" else ""}"
        mistakePrefs(ctx).edit().putString(key, entry).apply()
        VichiGovernor.pruneStale(ctx)
        try {
            val f = java.io.File(ctx.filesDir, "vichi_evolution_log.md")
            f.appendText("- $entry\n")
            val dl = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "VICHI")
            if (dl.exists() || dl.mkdirs()) {
                java.io.File(dl, "vichi_evolution_log.md").writeText("# V.I.C.H.I Evolution & Mistakes Log\n" + f.readText())
            }
        } catch (_: Exception) {}
    }

    fun findMistakes(ctx: Context, goal: String): String {
        val toks = goal.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }
        val hits = mutableListOf<String>()
        for ((_, v) in mistakePrefs(ctx).all) {
            val s = (v as? String) ?: continue
            if (toks.any { s.lowercase().contains(it) }) hits.add(s)
            if (hits.size >= 3) break
        }
        return hits.joinToString("\n")
    }

    fun getEvolutionLog(ctx: Context): String = try {
        val f = java.io.File(ctx.filesDir, "vichi_evolution_log.md")
        if (!f.exists()) "Abhi tak koi galti/evolution log record nahi hua."
        else f.readLines().takeLast(15).joinToString("\n")
    } catch (_: Exception) { "Log read error." }

    fun enqueueEvolutionItem(ctx: Context, title: String, reason: String, priority: String = "MED") {
        val rx = Regex("(AIza[0-9A-Za-z_-]{15,}|sk-[0-9A-Za-z_-]{12,}|\\b\\d{4,8}\\b(?=.*(?:otp|pin|code)))", RegexOption.IGNORE_CASE)
        val safeT = title.replace(rx, "[REDACTED]").take(80)
        val safeR = reason.replace(rx, "[REDACTED]").take(140)
        try {
            val f = java.io.File(ctx.filesDir, "evolution_queue.json")
            val arr = try { if (f.exists()) org.json.JSONArray(f.readText()) else org.json.JSONArray() } catch (_: Exception) { org.json.JSONArray() }
            val next = org.json.JSONArray()
            for (i in maxOf(0, arr.length() - 24) until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (!o.optString("title").equals(safeT, true)) next.put(o)
            }
            next.put(JSONObject().put("title", safeT).put("reason", safeR).put("priority", priority).put("status", "PENDING").put("ts", System.currentTimeMillis()))
            f.writeText(next.toString(2))
            val dl = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "VICHI")
            if (dl.exists() || dl.mkdirs()) java.io.File(dl, "evolution_queue.json").writeText(next.toString(2))
        } catch (_: Exception) {}
    }

    fun getEvolutionQueue(ctx: Context): String = try {
        val f = java.io.File(ctx.filesDir, "evolution_queue.json")
        if (!f.exists()) "[]" else f.readText()
    } catch (_: Exception) { "[]" }

    fun recordMissingFeature(ctx: Context, cmd: String, note: String = "Missing native capability") {
        recordMistake(ctx, "[MISSING FEATURE] $cmd", note, "Generate Termux patch")
        enqueueEvolutionItem(ctx, cmd, note, "HIGH")
    }

    fun getSummary(ctx: Context): String {
        val keys = prefs(ctx).all.keys.take(10)
        return if (keys.isEmpty()) "Abhi koi extra topic save nahi hai." else keys.joinToString(", ")
    }

    fun getKnowledge(ctx: Context, key: String): String {
        val raw = prefs(ctx).getString(key.lowercase().trim(), "") ?: ""
        return raw.substringAfter("|", raw)
    }

    fun findRelevant(ctx: Context, goal: String): String {
        val now = System.currentTimeMillis()
        val toks = goal.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }
        for ((k, v) in prefs(ctx).all) {
            if (!toks.any { k.contains(it) }) continue
            val raw = (v as? String) ?: continue
            val ts = raw.substringBefore("|", "0").toLongOrNull() ?: 0L
            if (ts > 0 && now - ts > 7 * 86400_000L) continue
            return raw.substringAfter("|", raw).take(600)
        }
        return ""
    }

    fun saveKnowledge(ctx: Context, key: String, valText: String) {
        if (key.isBlank() || valText.isBlank()) return
        prefs(ctx).edit().putString(key.lowercase().trim(), "${System.currentTimeMillis()}|${valText.take(2200)}").apply()
    }

    fun researchBackground(topic: String, cfg: JSONObject, ctx: Context, bridge: VichiBridge, speakResult: Boolean = true) {
        val now = System.currentTimeMillis()
        if (!speakResult && now - lastBgResearchMs < 180_000L) return
        lastBgResearchMs = now
        Thread {
            if (speakResult) bridge.logFromBg("Background Research: '$topic'...", "warn")
            val enc = URLEncoder.encode(topic.trim(), "UTF-8")
            val wiki = httpGet("https://en.wikipedia.org/api/rest_v1/page/summary/${enc.replace("+", "_")}")
            val reddit = httpGet("https://www.reddit.com/search.json?limit=4&sort=relevance&q=$enc")
            val ddg = httpGet("https://html.duckduckgo.com/html/?q=$enc")
                .replace(Regex("<script[\\s\\S]*?</script>|<style[\\s\\S]*?</style>|<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ").take(2500)

            val rawInfo = "Wiki: ${wiki.take(1200)}\nReddit: ${reddit.take(1200)}\nWeb: $ddg"
            val prompt = "Extract practical steps/facts in crisp Roman Urdu + 1 short Urdu summary for: '$topic'\n$rawInfo"
            val ans = VichiAiClient.callAi(prompt, cfg.optString("geminiKey"), cfg.optString("geminiModel", "gemini-3.5-flash-lite"), cfg.optString("claudeKey"), cfg.optString("claudeModel", "claude-sonnet-5-5"), false, true, "BACKGROUND", "RESEARCH")
                ?: ddg.take(400).ifBlank { "Online research result nahi mila." }

            var finalAns = ans
            if (speakResult && ans.length > 40 && cfg.optString("geminiKey").isNotBlank()) {
                val criticPrompt = "Verify this draft ONLY against the raw source snippets below. Remove any unsupported/hallucinated claims and keep crisp Roman Urdu steps:\nDRAFT:\n${ans.take(1200)}\nSOURCES:\n${rawInfo.take(2000)}"
                val verified = VichiAiClient.callAi(criticPrompt, cfg.optString("geminiKey"), cfg.optString("geminiModel", "gemini-3.5-flash-lite"), cfg.optString("claudeKey"), cfg.optString("claudeModel", "claude-sonnet-5-5"), false, false, "BACKGROUND")
                if (!verified.isNullOrBlank()) finalAns = "[Verified v7]\n" + verified
            }
            if (!finalAns.startsWith("[Verified")) finalAns = "[BG-Unverified]\n" + finalAns
            saveKnowledge(ctx, topic, finalAns)
            if (speakResult) {
                bridge.logFromBg("Learned & Saved [$topic]:\n$ans", "vichi")
                bridge.speakFromBg("تحقیق مکمل ہو گئی ہے اور معلومات محفوظ کر لی ہیں۔")
            }
        }.start()
    }

    fun sendPatchToTermux(code: String, ctx: Context, bridge: VichiBridge) {
        try {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("VICHI Patch", code))
            try { val dl = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "VICHI"); if (dl.exists() || dl.mkdirs()) java.io.File(dl, "vichi_auto_patch.sh").writeText(code) } catch (_: Exception) {}
            val runIntent = Intent("com.termux.RUN_COMMAND").apply {
                setClassName("com.termux", "com.termux.app.RunCommandService")
                putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
                putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", code))
                putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home/VichiAndroid")
            }
            try { ctx.startService(runIntent); bridge.speakFromBg("کوڈ ٹرمکس کو بھیج دیا گیا ہے۔"); return } catch (_: Exception) {}
            val launch = ctx.packageManager.getLaunchIntentForPackage("com.termux")
            if (launch != null) {
                ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                bridge.logFromBg("Code clipboard mein copy ho gaya! Termux mein paste karein.", "warn")
                bridge.speakFromBg("کوڈ کلپ بورڈ میں کاپی کر کے ٹرمکس کھول دیا ہے، پیسٹ کر دیں۔")
            } else bridge.speakFromBg("ٹرمکس ایپ انسٹال نہیں ملی۔")
        } catch (_: Exception) { bridge.speakFromBg("ٹرمکس میں کوڈ نہیں بھیجا جا سکا۔") }
    }

    private fun httpGet(urlStr: String): String = try {
        val c = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 10000; readTimeout = 12000; setRequestProperty("User-Agent", "VICHI/6.0")
        }
        if (c.responseCode in 200..299) c.inputStream.bufferedReader().readText() else ""
    } catch (_: Exception) { "" }
}

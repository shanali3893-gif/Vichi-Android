package com.vichi.assistant

import android.content.Context
import org.json.JSONObject

object CloudStreamScanner {
    @Volatile var lastResults: List<String> = emptyList()
    private val CHROME = setOf("home", "search", "library", "downloads", "settings", "movies", "tv series", "anime", "asian dramas", "cartoons", "search...", "sort", "play", "download", "info")

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vichi_cs_skills", Context.MODE_PRIVATE)

    fun extractClean(dumpJson: String): List<String> {
        val out = mutableListOf<String>()
        val nodes = try { JSONObject(dumpJson).optJSONArray("nodes") } catch (_: Exception) { null } ?: return out
        for (i in 0 until nodes.length()) {
            val t = nodes.optJSONObject(i)?.optString("text")?.trim() ?: ""
            if (t.length >= 4 && t.lowercase() !in CHROME && t !in out) out.add(t)
        }
        return out
    }

    fun smartTap(ctx: Context, actionKey: String, candidates: List<String>, a11y: VichiAccessibilityService, cfg: JSONObject): Boolean {
        val pkg = "com.lagradost.cloudstream3"
        SocialSkillCache.getSelector(ctx, pkg, actionKey)?.let { if (a11y.clickByText(it)) return true }
        for (c in candidates) if (a11y.clickByText(c)) { SocialSkillCache.learnSelector(ctx, pkg, actionKey, c); return true }
        val ai = YouTubeAgent.callAi("Find UI button text/desc for '$actionKey' on CloudStream screen:\n${a11y.dumpScreenTree()}\nReturn ONLY JSON: {\"target\":\"exact text\",\"x\":0,\"y\":0}",
            cfg.optString("geminiKey"), cfg.optString("geminiModel", "gemini-3.5-flash-lite"), cfg.optString("claudeKey"), cfg.optString("claudeModel", "claude-sonnet-5-5"), true, "AGENT_HELPER")
        if (!ai.isNullOrBlank()) {
            val jo = try { JSONObject(ai.replace(Regex("```json|```"), "").trim()) } catch (_: Exception) { null }
            val tgt = jo?.optString("target", "") ?: ""
            if (tgt.isNotBlank() && a11y.clickByText(tgt)) { SocialSkillCache.learnSelector(ctx, pkg, actionKey, tgt); return true }
            val x = jo?.optDouble("x", 0.0)?.toFloat() ?: 0f; val y = jo?.optDouble("y", 0.0)?.toFloat() ?: 0f
            if (x > 10 && y > 10) return a11y.clickAt(x, y)
        }
        return false
    }

    fun discoverProviders(ctx: Context, a11y: VichiAccessibilityService, wantHindi: Boolean): List<String> {
        val known = listOf("AnimeDubHindi", "ToonHub4u", "MultiMovies", "MovieBox", "HiAnime", "Vegamovies", "HDHub4u")
        val screenTexts = extractClean(a11y.dumpScreenTree())
        val found = screenTexts.filter { t -> t.length in 3..26 && (known.any { t.contains(it, true) } || (!t.contains(" ") && t.first().isUpperCase())) }.distinct().toMutableList()
        for (k in known) if (found.none { it.equals(k, true) }) found.add(k)
        val p = prefs(ctx)
        return found.sortedByDescending { prov ->
            val bonus = if (wantHindi && Regex("hindi|dub|toon", RegexOption.IGNORE_CASE).containsMatchIn(prov)) 25 else 0
            p.getInt("sc_${prov.lowercase()}", 0) + bonus
        } + ""
    }

    fun recordServer(ctx: Context, prov: String, ok: Boolean) {
        if (prov.isBlank()) return
        val k = "sc_${prov.lowercase()}"
        val cur = prefs(ctx).getInt(k, 0)
        prefs(ctx).edit().putInt(k, (cur + if (ok) 3 else -2).coerceIn(-10, 50)).apply()
    }

    fun showResults(a11y: VichiAccessibilityService, bridge: VichiBridge) {
        val items = extractClean(a11y.dumpScreenTree()).filter { it.length >= 6 }.take(6)
        lastResults = items
        if (items.isEmpty()) { bridge.speakFromBg("نتائج سامنے ہیں، اسکرین سے منتخب کریں۔"); return }
        bridge.logFromBg("CloudStream Results:\n" + items.mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n"), "vichi")
        MainActivity.activeInstance?.evalJs("window.__onCsResultsShown && window.__onCsResultsShown(${items.size});")
        bridge.speakFromBg("یہ نتائج ملے ہیں: ${items.take(3).joinToString("، ")}۔ بتائیے نمبر ایک، دو یا تین میں سے کون سا چلاؤں؟")
    }

    fun playPicked(idxZero: Int, a11y: VichiAccessibilityService, bridge: VichiBridge) {
        val pick = lastResults.getOrNull(idxZero)
        if (pick != null && a11y.clickByText(pick)) bridge.speakFromBg("$pick کھول رہا ہوں۔")
        else { val dm = a11y.resources.displayMetrics; a11y.clickAt(dm.widthPixels * 0.25f, dm.heightPixels * (0.32f + idxZero * 0.16f).coerceAtMost(0.85f)) }
        Thread.sleep(1600); a11y.clickByText("Play") || a11y.clickByText("Resume") || a11y.clickByText("remaining")
    }

    fun syncHomeFeed(a11y: VichiAccessibilityService, bridge: VichiBridge, cfg: JSONObject) {
        val dm = a11y.resources.displayMetrics
        a11y.clickAt(dm.widthPixels * 0.10f, dm.heightPixels * 0.96f); Thread.sleep(1400)
        val raw = extractClean(a11y.dumpScreenTree()).take(16)
        val ai = YouTubeAgent.callAi("Classify these CloudStream Home titles into movies, anime, series:\n${raw.joinToString(" | ")}\nReturn ONLY JSON: {\"movies\":[],\"anime\":[],\"series\":[]}",
            cfg.optString("geminiKey"), cfg.optString("geminiModel", "gemini-3.5-flash-lite"), cfg.optString("claudeKey"), cfg.optString("claudeModel", "claude-sonnet-5-5"), true, "BACKGROUND")
        if (!ai.isNullOrBlank()) {
            val clean = ai.replace(Regex("```json|```"), "").trim()
            MainActivity.activeInstance?.evalJs("window.__onCsLearnedSync && window.__onCsLearnedSync(${JSONObject.quote(clean)});")
        }
        bridge.logFromBg("CloudStream Home se ${raw.size} titles analyze kar ke Taste Hub update kar diya!", "vichi")
        bridge.speakFromBg("کلاؤڈ اسٹریم ہوم سے نئی موویز اور اینیمی سیکھ کر لسٹ اپڈیٹ کر دی ہے۔")
    }

    fun checkDownloads(a11y: VichiAccessibilityService, bridge: VichiBridge) {
        val dm = a11y.resources.displayMetrics
        a11y.clickAt(dm.widthPixels * 0.70f, dm.heightPixels * 0.96f); Thread.sleep(1300)
        val items = extractClean(a11y.dumpScreenTree()).take(10)
        val txt = if (items.isEmpty()) "Abhi koi active download nahi hai." else "Downloads Status:\n- " + items.joinToString("\n- ")
        bridge.logFromBg(txt, "vichi")
        bridge.speakFromBg(if (items.isEmpty()) "ڈاؤنلوڈز لسٹ خالی ہے۔" else "ڈاؤنلوڈز اسکرین پر دکھا دیے ہیں۔")
    }
}

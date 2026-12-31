package com.vichi.assistant

import org.json.JSONArray
import org.json.JSONObject

object YouTubeScanner {
    @Volatile var lastResults: List<String> = emptyList()
    private val CHROME = setOf("home", "shorts", "subscriptions", "subs", "you", "all", "mentions", "search", "explore", "turn on notifications", "don't miss new videos", "get the latest videos from your subscriptions", "manage", "new")

    private fun extractCleanTexts(dumpJson: String): List<String> {
        val out = mutableListOf<String>()
        val nodes = try { JSONObject(dumpJson).optJSONArray("nodes") } catch (_: Exception) { null } ?: return out
        for (i in 0 until nodes.length()) {
            val n = nodes.optJSONObject(i) ?: continue
            val t = n.optString("text").trim()
            val tl = t.lowercase()
            if (t.length >= 10 && tl !in CHROME && !tl.startsWith("search youtube") && !tl.contains("sponsored") && t !in out) out.add(t)
        }
        return out
    }

    fun showSearchList(query: String, sortMode: String, a11y: VichiAccessibilityService, bridge: VichiBridge, cfg: JSONObject) {
        val dm = a11y.resources.displayMetrics; val w = dm.widthPixels.toFloat(); val h = dm.heightPixels.toFloat()
        if (!a11y.clickByText("Search")) a11y.clickAt(w * 0.94f, h * 0.07f)
        Thread.sleep(700); a11y.typeText(query, "Search YouTube", true)
        Thread.sleep(2600)
        if (sortMode == "latest") { a11y.clickByText("Latest") || a11y.clickByText("Recently uploaded"); Thread.sleep(1500) }
        else if (sortMode == "best") { a11y.clickByText("Popular") || a11y.clickByText("Most popular"); Thread.sleep(1500) }

        val items = extractCleanTexts(a11y.dumpScreenTree()).filter { !it.equals(query, true) }.take(5)
        lastResults = items
        if (items.isEmpty()) { bridge.speakFromBg("نتائج سامنے ہیں، براہ کرم اسکرین سے منتخب کریں۔"); return }
        val numbered = items.mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n")
        bridge.logFromBg("Top YouTube Results:\n$numbered", "vichi")
        MainActivity.activeInstance?.evalJs("window.__onYtResultsShown && window.__onYtResultsShown(${items.size});")
        bridge.speakFromBg("یہ ویڈیوز ملی ہیں: ${items.take(3).joinToString("، ")}۔ بتائیے نمبر ایک، دو یا تین میں سے کون سی چلاؤں؟")
    }

    fun playPickedResult(indexZeroBased: Int, a11y: VichiAccessibilityService, bridge: VichiBridge) {
        val pick = lastResults.getOrNull(indexZeroBased)
        if (pick != null && a11y.clickByText(pick)) {
            bridge.logFromBg("Playing #${indexZeroBased + 1}: $pick", "vichi")
            bridge.speakFromBg("ویڈیو چلا رہا ہوں۔")
        } else {
            val dm = a11y.resources.displayMetrics
            a11y.clickAt(dm.widthPixels * 0.45f, dm.heightPixels * (0.28f + indexZeroBased * 0.16f).coerceAtMost(0.85f))
            bridge.speakFromBg("منتخب ویڈیو چلا رہا ہوں۔")
        }
    }

    fun syncHomeSuggestions(a11y: VichiAccessibilityService, bridge: VichiBridge, cfg: JSONObject) {
        val dm = a11y.resources.displayMetrics
        a11y.clickAt(dm.widthPixels * 0.12f, dm.heightPixels * 0.96f); Thread.sleep(1500)
        val raw = extractCleanTexts(a11y.dumpScreenTree()).take(14)
        if (raw.isEmpty()) { bridge.speakFromBg("ہوم سجیشنز نہیں مل سکیں۔"); return }
        val ai = YouTubeAgent.callAi("""Classify these YouTube Home feed titles into short topic names for two lists: growth (learning, tech, AI, skills, Islamic, fitness) vs entertainment (anime, movies, songs, gaming, sports, comedy).
Titles: ${raw.joinToString(" | ")}
Return ONLY JSON: {"growth":["topic1","topic2"],"entertainment":["topic1","topic2"]}""",
            cfg.optString("geminiKey"), cfg.optString("geminiModel", "gemini-3.5-flash-lite"), cfg.optString("claudeKey"), cfg.optString("claudeModel", "claude-sonnet-5-5"), true, "BACKGROUND")
        if (!ai.isNullOrBlank()) {
            val clean = ai.replace(Regex("```json|```"), "").trim()
            MainActivity.activeInstance?.evalJs("window.__onYtLearnedSync && window.__onYtLearnedSync(${JSONObject.quote(clean)});")
        }
        bridge.logFromBg("YouTube Home se ${raw.size} suggestions analyze kar ke Taste Lists update kar di hain!", "vichi")
        bridge.speakFromBg("آپ کے یوٹیوب ہوم پیج سے نئے ٹاپکس سیکھ کر لسٹ اپڈیٹ کر دی ہے۔")
    }

    fun checkSubscriptions(a11y: VichiAccessibilityService, bridge: VichiBridge, cfg: JSONObject) {
        val dm = a11y.resources.displayMetrics; val w = dm.widthPixels.toFloat(); val h = dm.heightPixels.toFloat()
        a11y.clickAt(w * 0.12f, h * 0.96f); Thread.sleep(900)
        if (!a11y.clickByText("Subs")) a11y.clickAt(w * 0.29f, h * 0.12f)
        Thread.sleep(1900)
        val items = extractCleanTexts(a11y.dumpScreenTree()).take(12)
        val summary = summarize("Subscribed creators' latest videos:\n${items.joinToString("\n")}\nSummarize top 3 new videos cleanly in Roman Urdu.", cfg, items)
        bridge.logFromBg(summary, "vichi")
        bridge.speakFromBg(if (items.isEmpty()) "سبسکرپشنز میں کوئی نئی ویڈیو نہیں ملی۔" else "آپ کے سبسکرائبڈ چینلز کی نئی ویڈیوز اسکرین پر ہیں۔")
    }

    fun checkNotificationsAndReplies(a11y: VichiAccessibilityService, bridge: VichiBridge, cfg: JSONObject) {
        val dm = a11y.resources.displayMetrics; val w = dm.widthPixels.toFloat(); val h = dm.heightPixels.toFloat()
        a11y.clickAt(w * 0.12f, h * 0.96f); Thread.sleep(800)
        a11y.clickAt(w * 0.83f, h * 0.07f); Thread.sleep(1500)
        val allItems = extractCleanTexts(a11y.dumpScreenTree()).take(12)
        a11y.clickByText("Mentions"); Thread.sleep(1300)
        val mentionItems = extractCleanTexts(a11y.dumpScreenTree()).take(12)
        val summary = summarize("Notifications: ${allItems.joinToString(" | ")}\nComment Replies/Mentions: ${mentionItems.joinToString(" | ")}\nTell user clearly in Roman Urdu what new creator uploads or comment replies arrived.", cfg, allItems + mentionItems)
        bridge.logFromBg(summary, "vichi")
        bridge.speakFromBg("نوٹیفیکیشنز اور کمنٹ ریپلائی چیک کر لیے ہیں، تفصیل اسکرین پر ہے۔")
    }

    private fun summarize(prompt: String, cfg: JSONObject, rawList: List<String>): String {
        val ai = YouTubeAgent.callAi(prompt, cfg.optString("geminiKey"), cfg.optString("geminiModel", "gemini-3.5-flash-lite"), cfg.optString("claudeKey"), cfg.optString("claudeModel", "claude-sonnet-5-5"))
        if (!ai.isNullOrBlank()) return ai
        return if (rawList.isEmpty()) "Koi naya update nahi mila." else rawList.take(5).joinToString("\n- ", "- ")
    }
}

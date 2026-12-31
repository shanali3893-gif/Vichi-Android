package com.vichi.assistant

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object YouTubeAgent {

    private fun isSlowNet(ctx: Context): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val nc = cm.getNetworkCapabilities(cm.activeNetwork)
        return (nc?.linkDownstreamBandwidthKbps ?: 3500) < 4500
    }

    private fun waitYt(a11y: VichiAccessibilityService, maxMs: Long = 5000L) { VichiAgentHelper.emitStep("YouTube", "open", "Waiting for YouTube..."); VichiAgentHelper.waitApp(a11y, "youtube", maxMs) }

    private fun tapFirstNonAdResult(a11y: VichiAccessibilityService, w: Float, h: Float): Boolean {
        val nodes = try { JSONObject(a11y.dumpScreenTree()).optJSONArray("nodes") } catch (_: Exception) { null }
        if (nodes != null) {
            for (i in 0 until nodes.length()) {
                val n = nodes.optJSONObject(i) ?: continue
                val cy = n.optInt("cy", 0)
                val txt = (n.optString("text") + " " + n.optString("desc")).lowercase()
                if (cy in (h * 0.20f).toInt()..(h * 0.72f).toInt() && txt.length > 10 &&
                    !txt.contains("sponsored") && !txt.contains("ad ·") && !txt.contains("shorts") && !txt.contains("filter")) {
                    if (a11y.clickAt(n.optInt("cx", (w * 0.45f).toInt()).toFloat(), cy.toFloat())) return true
                }
            }
        }
        return a11y.clickAt(w * 0.45f, h * 0.34f)
    }

    private fun resolveQueryAI(goal: String, cfg: JSONObject): JSONObject? {
        val gKey = cfg.optString("geminiKey"); val cKey = cfg.optString("claudeKey")
        val prompt = """Analyze YouTube request: "$goal".
If user describes a remembered scene/story/episode, convert it into the best exact YouTube search query.
Return ONLY JSON: {"query":"search query","action":"play|search|shorts|download","wantHindi":true,"minute":0,"summary_ur":"short Urdu line"}"""
        val raw = callAi(prompt, gKey, cfg.optString("geminiModel", "gemini-3.5-flash-lite"), cKey, cfg.optString("claudeModel", "claude-sonnet-5-5")) ?: return null
        return try { JSONObject(raw.replace(Regex("```json|```"), "").trim()) } catch (_: Exception) { null }
    }

    fun run(goal: String, cfg: JSONObject, runner: AccessibilityAgentRunner, a11y: VichiAccessibilityService, bridge: VichiBridge, ctx: Context) {
        val l = goal.lowercase().trim()
        bridge.logFromBg("YouTube Agent active...", "warn")
        if (!JSONObject(bridge.openApp("com.google.android.youtube", "YouTube")).optBoolean("ok", false)) {
            bridge.speakFromBg("فون میں یوٹیوب نہیں ملا۔"); return
        }
        waitYt(a11y, 5000L); if (!runner.active()) return
        val dm = a11y.resources.displayMetrics; val w = dm.widthPixels.toFloat(); val h = dm.heightPixels.toFloat()

        // Direct UI / Player commands
        when {
            Regex("^(youtube|yt)\\s*(kholo|open|on)?$").matches(l) -> { bridge.speakFromBg("یوٹیوب کھول دیا ہے۔"); return }
            l.contains("skip ad") || l.contains("ad skip") -> { a11y.clickByText("Skip"); return }
            l.startsWith("__yt_pick:") -> { val idx = l.substringAfter(":").toIntOrNull() ?: 0; YouTubeScanner.playPickedResult(idx, a11y, bridge); return }
            l.contains("smart_auto") || l.contains("achi si video") || l.contains("history") -> {
                VichiAgentHelper.emitStep("YouTube", "smart", "Checking Home suggestions / History...")
                a11y.clickAt(w * 0.12f, h * 0.96f); Thread.sleep(1300)
                val homeItems = try {
                    val ns = JSONObject(a11y.dumpScreenTree()).optJSONArray("nodes")
                    (0 until (ns?.length() ?: 0)).mapNotNull { ns?.optJSONObject(it)?.optString("text")?.trim() }
                        .filter { it.length >= 12 && !it.contains("sponsored", true) }.distinct()
                } catch (_: Exception) { emptyList() }
                homeItems.take(5).forEach { VichiAgentHelper.saveSeen(ctx, "youtube", it) }
                if (l.contains("history") || l.contains("adhori") || l.contains("wahi se")) {
                    a11y.clickAt(w * 0.87f, h * 0.96f); Thread.sleep(1200)
                    a11y.clickByText("History") || a11y.clickByText("View all"); Thread.sleep(1300)
                    tapFirstNonAdResult(a11y, w, h)
                    bridge.speakFromBg("یوٹیوب ہسٹری سے پچھلی ویڈیو چلا رہا ہوں۔"); return
                }
                val pick = homeItems.firstOrNull()
                if (pick != null && a11y.clickByText(pick)) { bridge.speakFromBg("آپ کے ہوم سجیشن سے ویڈیو چلا رہا ہوں۔"); return }
                YouTubeScanner.checkSubscriptions(a11y, bridge, cfg); return
            }
            l.contains("sync") || l.contains("suggestion") -> { YouTubeScanner.syncHomeSuggestions(a11y, bridge, cfg); return }
            l.contains("aage") || l.contains("forward") -> { a11y.clickAt(w * 0.80f, h * 0.16f); Thread.sleep(90); a11y.clickAt(w * 0.80f, h * 0.16f); return }
            l.contains("peeche") || l.contains("rewind") -> { a11y.clickAt(w * 0.20f, h * 0.16f); Thread.sleep(90); a11y.clickAt(w * 0.20f, h * 0.16f); return }
            l.contains("speed") -> { a11y.clickAt(w * 0.50f, h * 0.16f); Thread.sleep(450); if (a11y.clickByText("Settings") || a11y.clickAt(w * 0.94f, h * 0.065f)) { Thread.sleep(800); a11y.clickByText("Playback speed") }; return }
            l.contains("like") -> { a11y.clickByText("like") || a11y.clickByText("Like"); bridge.speakFromBg("لائک کر دیا ہے۔"); return }
            l.contains("subscribe") -> { a11y.clickByText("Subscribe"); bridge.speakFromBg("سبسکرائب کر دیا ہے۔"); return }
            l.contains("caption") || l.contains("subtitle") || l.contains("cc") -> {
                a11y.clickAt(w * 0.50f, h * 0.16f); Thread.sleep(450); a11y.clickByText("Captions") || a11y.clickAt(w * 0.82f, h * 0.065f); return
            }
            l.contains("fullscreen") || l.contains("full screen") -> { a11y.clickAt(w * 0.50f, h * 0.16f); Thread.sleep(450); a11y.clickAt(w * 0.94f, h * 0.26f); return }
            l.contains("next video") || l.contains("agli video") -> { a11y.clickAt(w * 0.50f, h * 0.16f); Thread.sleep(450); a11y.clickAt(w * 0.69f, h * 0.16f); return }
            l.contains("pause") || l.contains("rok do") || l.contains("resume") -> { a11y.clickAt(w * 0.50f, h * 0.16f); Thread.sleep(300); a11y.clickAt(w * 0.50f, h * 0.16f); return }
            l.contains("notification") || l.contains("comment") || l.contains("reply") || l.contains("mention") -> { YouTubeScanner.checkNotificationsAndReplies(a11y, bridge, cfg); return }
            l.contains("subscription") || l.contains("subs") || l.contains("nayi video") -> { YouTubeScanner.checkSubscriptions(a11y, bridge, cfg); return }
            l.contains("account") || l.contains("switch") -> {
                a11y.clickAt(w * 0.87f, h * 0.96f); Thread.sleep(1000); a11y.clickByText("Accounts") || a11y.clickAt(w * 0.18f, h * 0.07f)
                bridge.speakFromBg("اکاؤنٹ سوئچر کھول دیا ہے۔"); return
            }
            l.contains("download") && !Regex("(play|lagao|chalao|search|video)").containsMatchIn(l) -> {
                a11y.clickAt(w * 0.87f, h * 0.96f); Thread.sleep(1000); a11y.clickByText("Downloads")
                bridge.speakFromBg("یوٹیوب ڈاؤنلوڈز کھول دیے ہیں۔"); return
            }
            l.contains("shorts") && !Regex("(search|dhoondo)").containsMatchIn(l) -> {
                a11y.clickAt(w * 0.37f, h * 0.96f); Thread.sleep(1500)
                val sec = (Regex("(\\d+)\\s*(?:sec|s\\b)").find(l)?.groupValues?.get(1)?.toIntOrNull() ?: 13).coerceIn(4, 40)
                for (i in 1..6) {
                    for (s in 1..sec) { if (!runner.active()) return; Thread.sleep(1000) }
                    a11y.scroll("down"); Thread.sleep(800)
                }
                bridge.speakFromBg("یوٹیوب شارٹس اسکرول مکمل ہو گیا۔"); return
            }
        }

        val ai = resolveQueryAI(goal, cfg)
        val fallbackQ = goal.replace(Regex("—.*$"), "")
            .replace(Regex("(?i)\\b(youtube|yt|par|pe|mein|me|search|play|chalao|lagao|kholo|open|video|download|karo|kro)\\b"), " ")
            .replace(Regex("\\s+"), " ").trim()
        val query = ai?.optString("query", "")?.ifBlank { null } ?: fallbackQ.ifBlank { return }
        val wantHindi = (ai?.optBoolean("wantHindi", true) ?: true) && !l.contains("english")
        val act = if (l.contains("download")) "download" else if (l.contains("search") && !Regex("(play|chalao|lagao)").containsMatchIn(l)) "search" else "play"
        val minute = ai?.optInt("minute", 0) ?: 0
        if (ai != null && ai.optString("summary_ur").isNotBlank()) { bridge.logFromBg(ai.optString("summary_ur"), "vichi"); bridge.speakFromBg(ai.optString("summary_ur")) }

        val wantShowOnly = Regex("(dikhao|show|batao|list|latest|best)").containsMatchIn(l) && !Regex("(play|chalao|lagao|sunao)").containsMatchIn(l)
        if (wantShowOnly || act == "search") {
            val sortM = if (l.contains("latest") || l.contains("new")) "latest" else if (l.contains("best") || l.contains("popular")) "best" else "default"
            YouTubeScanner.showSearchList(query, sortM, a11y, bridge, cfg); return
        }
        if (!a11y.clickByText("Search")) a11y.clickAt(w * 0.94f, h * 0.07f)
        Thread.sleep(700)
        if (!a11y.typeText(query, "Search YouTube", true)) { a11y.runGlobal("back"); Thread.sleep(700); if (!a11y.clickByText("Search")) a11y.clickAt(w * 0.94f, h * 0.07f); Thread.sleep(700); a11y.typeText(query, "Search YouTube", true) }
        bridge.logFromBg("YouTube Searching: '$query'...")
        Thread.sleep(2600); if (!runner.active()) return

        tapFirstNonAdResult(a11y, w, h)
        Thread.sleep(2600); if (!runner.active()) return
        if (act == "download") { runner.awaitConfirmAndClick("کیا میں یہ ویڈیو ڈاؤنلوڈ کر دوں؟ ببل پر ہاں یا نا دبائیں۔", "Download"); return }

        // Auto-skip ad if present
        for (i in 1..2) {
            if (a11y.clickByText("Skip")) { bridge.logFromBg("YouTube Ad skipped!"); Thread.sleep(1000); break }
            Thread.sleep(1200)
        }

        // Slow network quality or Hindi audio track preference
        val slow = isSlowNet(ctx) || l.contains("quality kam") || l.contains("low quality")
        if (slow || l.contains("hindi audio") || l.contains("hindi track")) {
            a11y.clickAt(w * 0.50f, h * 0.16f); Thread.sleep(450)
            if (a11y.clickByText("Settings") || a11y.clickAt(w * 0.94f, h * 0.065f)) {
                Thread.sleep(900)
                if (l.contains("hindi") && a11y.clickByText("Audio track")) { Thread.sleep(700); a11y.clickByText("Hindi"); Thread.sleep(500) }
                if (slow && a11y.clickByText("Quality")) {
                    Thread.sleep(700)
                    if (!a11y.clickByText("Data saver") && a11y.clickByText("Advanced")) { Thread.sleep(700); a11y.clickByText("360p") || a11y.clickByText("480p") }
                }
            }
        }
        bridge.speakFromBg(if (minute > 0) "ویڈیو پلے ہو گئی ہے۔ آپ کا سین تقریباً $minute منٹ پر ہے۔" else "یوٹیوب ویڈیو چلا دی ہے۔")
    }

    internal fun callAi(prompt: String, gKey: String, gModel: String, cKey: String, cModel: String, jsonMode: Boolean = prompt.contains("ONLY JSON", ignoreCase = true), lane: String = "INTERACTIVE"): String? =
        VichiAiClient.callAi(prompt, gKey, gModel, cKey, cModel, jsonMode, false, lane)
}

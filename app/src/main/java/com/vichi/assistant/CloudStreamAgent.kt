package com.vichi.assistant

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONObject

object CloudStreamAgent {

    private fun openCloudStream(ctx: Context, bridge: VichiBridge): Boolean {
        val pm = ctx.packageManager
        for (p in listOf("com.lagradost.cloudstream3", "com.lagradost.cloudstream3.prerelease")) {
            if (pm.getLaunchIntentForPackage(p) != null) return JSONObject(bridge.openApp(p, "CloudStream")).optBoolean("ok", false)
        }
        return JSONObject(bridge.openApp("cloudstream", "CloudStream")).optBoolean("ok", false)
    }

    private fun netPrefs(ctx: Context): Pair<String, List<String>> {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val kbps = cm.getNetworkCapabilities(cm.activeNetwork)?.linkDownstreamBandwidthKbps ?: 3500
        return when {
            kbps < 4500 -> "SLOW (${kbps / 1000}Mbps)" to listOf("360p", "480p", "720p")
            kbps < 15000 -> "MID (${kbps / 1000}Mbps)" to listOf("720p", "480p", "1080p")
            else -> "FAST (${kbps / 1000}Mbps)" to listOf("1080p", "720p", "480p")
        }
    }

    private fun waitUi(a11y: VichiAccessibilityService, maxMs: Long = 5500L) { VichiAgentHelper.emitStep("CloudStream", "open", "Waiting for CloudStream..."); VichiAgentHelper.waitApp(a11y, "cloudstream", maxMs) }

    private fun tapPosterUnderProvider(a11y: VichiAccessibilityService, prov: String, title: String): Boolean {
        val nodes = try { JSONObject(a11y.dumpScreenTree()).optJSONArray("nodes") } catch (_: Exception) { null } ?: return false
        var provY = -1
        for (i in 0 until nodes.length()) {
            val n = nodes.optJSONObject(i) ?: continue
            if ((n.optString("text") + " " + n.optString("desc")).contains(prov, true)) { provY = n.optInt("cy", -1); break }
        }
        if (provY < 0) return false
        for (i in 0 until nodes.length()) {
            val n = nodes.optJSONObject(i) ?: continue
            val cy = n.optInt("cy", 0); val cx = n.optInt("cx", 0)
            if (cy in (provY + 25)..(provY + 460) && cx > 30) {
                if ((n.optString("text") + " " + n.optString("desc")).contains(title.take(5), true) || n.optBoolean("clickable")) return a11y.clickAt(cx.toFloat(), cy.toFloat())
            }
        }
        return a11y.clickAt(a11y.resources.displayMetrics.widthPixels * 0.20f, (provY + 180).toFloat())
    }

    private fun resolveSceneJson(query: String, cfg: JSONObject): JSONObject? {
        val prompt = """Analyze CloudStream movie/series/anime request: "$query". If a scene/moment is described, identify exact title, season, episode & approximate minute.
Return ONLY JSON: {"title":"English title","category":"Movies|TV Series|Anime|Asian Dramas|Cartoons","season":0,"episode":0,"minute":0,"wantHindi":true,"action":"play|show|download","summary_ur":"short Urdu line"}"""
        val raw = YouTubeAgent.callAi(prompt, cfg.optString("geminiKey"), cfg.optString("geminiModel", "gemini-3.5-flash-lite"), cfg.optString("claudeKey"), cfg.optString("claudeModel", "claude-sonnet-5-5")) ?: return null
        return try { JSONObject(raw.replace(Regex("```json|```"), "").trim()) } catch (_: Exception) { null }
    }

    fun run(goal: String, cfg: JSONObject, runner: AccessibilityAgentRunner, a11y: VichiAccessibilityService, bridge: VichiBridge, ctx: Context) {
        val l = goal.lowercase().trim()
        bridge.logFromBg("CloudStream v2.0 Agent active...", "warn")
        if (!openCloudStream(ctx, bridge)) { bridge.speakFromBg("فون میں کلاؤڈ اسٹریم انسٹال نہیں ملا۔"); return }
        waitUi(a11y, 5500L); if (!runner.active()) return
        val dm = a11y.resources.displayMetrics; val w = dm.widthPixels.toFloat(); val h = dm.heightPixels.toFloat()

        when {
            l.startsWith("__cs_pick:") -> { CloudStreamScanner.playPicked(l.substringAfter(":").toIntOrNull() ?: 0, a11y, bridge); return }
            Regex("^(cloud\\s*stream|cloudstream)\\s*(kholo|open|on)?$").matches(l) -> { bridge.speakFromBg("کلاؤڈ اسٹریم کھول دیا ہے۔"); return }
            l.contains("sync") || l.contains("trending") -> { CloudStreamScanner.syncHomeFeed(a11y, bridge, cfg); return }
            l.contains("resume") || l.contains("continue") || l.contains("history") || l.contains("wahi se") || l.contains("adhori") -> {
                val hint = goal.replace(Regex("(?i)(cloud\\s*stream|cloudstream|history|wahi\\s*se|adhori|resume|continue|episode|open|karke|krke|dekhao|dikhao|play|muje|mujhe|mein|me|se|hoga|khud|hi|lag|jaye|ga)"), " ").replace(Regex("\\s+"), " ").trim()
                a11y.clickAt(w * 0.10f, h * 0.96f); Thread.sleep(1100)
                if (hint.length >= 3 && a11y.clickByText(hint)) { VichiAgentHelper.saveSeen(ctx, "cloudstream", hint) }
                else { a11y.clickAt(w * 0.50f, h * 0.96f); Thread.sleep(1000); a11y.clickByText("Watching"); Thread.sleep(900); if (!(hint.length >= 3 && a11y.clickByText(hint))) a11y.clickAt(w * 0.22f, h * 0.34f) }
                Thread.sleep(1500); a11y.clickByText("Resume") || a11y.clickByText("remaining") || a11y.clickByText("Play")
                bridge.speakFromBg("پچھلی ویڈیو دوبارہ چلا رہا ہوں۔"); return
            }
            l.contains("download") && !Regex("(movie|series|anime|episode|ep\\b|season|play)").containsMatchIn(l) -> { CloudStreamScanner.checkDownloads(a11y, bridge); return }
            Regex("(watching|plan to watch|completed|favorites|library|list)").containsMatchIn(l) && !l.contains("add") -> {
                a11y.clickAt(w * 0.50f, h * 0.96f); Thread.sleep(1000)
                listOf("Watching", "Plan to Watch", "Completed", "Favorites").firstOrNull { l.contains(it.lowercase()) }?.let { a11y.clickByText(it) }
                bridge.speakFromBg("لائبریری لسٹ کھول دی ہے۔"); return
            }
            l.contains("bookmark") || l.contains("plan to watch") || l.contains("watching mein") || l.contains("favorite") -> {
                a11y.clickAt(w * 0.88f, h * 0.90f); Thread.sleep(700)
                listOf("Plan to Watch", "Watching", "Completed", "Favorites").firstOrNull { l.contains(it.lowercase()) }?.let { a11y.clickByText(it) }
                bridge.speakFromBg("لسٹ میں محفوظ کر دیا ہے۔"); return
            }
            l.contains("extension") || l.contains("repo") -> { a11y.clickAt(w * 0.90f, h * 0.96f); Thread.sleep(900); a11y.clickByText("Extensions"); return }
            l.contains("skip intro") || l.contains("skip opening") -> { a11y.clickAt(w * 0.5f, h * 0.5f); Thread.sleep(300); a11y.clickByText("Skip"); return }
            l.contains("next episode") || l.contains("agla episode") -> { a11y.clickAt(w * 0.5f, h * 0.5f); Thread.sleep(450); a11y.clickByText("Next Episode"); return }
            l.contains("subtitle") -> { a11y.clickAt(w * 0.5f, h * 0.5f); Thread.sleep(450); a11y.clickByText("Subtitles"); return }
            l.contains("aage") || l.contains("forward") -> { a11y.clickAt(w * 0.80f, h * 0.50f); Thread.sleep(90); a11y.clickAt(w * 0.80f, h * 0.50f); return }
            l.contains("peeche") || l.contains("rewind") -> { a11y.clickAt(w * 0.20f, h * 0.50f); Thread.sleep(90); a11y.clickAt(w * 0.20f, h * 0.50f); return }
            l.contains("speed") -> { a11y.clickAt(w * 0.5f, h * 0.5f); Thread.sleep(450); a11y.clickByText("Speed"); return }
        }

        val ai = resolveSceneJson(goal, cfg)
        val fallbackTitle = goal.replace(Regex("—.*$"), "").replace(Regex("(?i)\\b(cloud\\s*stream|cloudstream|par|pe|mein|me|search|play|chalao|lagao|dikhao|show|kholo|open|download|karo|kro|hindi|english|movie|series|anime|best|latest|season\\s*\\d+|episode\\s*\\d+|ep\\s*\\d+)\\b"), " ").replace(Regex("\\s+"), " ").trim()
        val title = ai?.optString("title", "")?.ifBlank { null } ?: fallbackTitle.ifBlank { return }
        val season = ai?.optInt("season", 0) ?: Regex("(?i)(?:season|s)\\s*(\\d+)").find(l)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val episode = ai?.optInt("episode", 0) ?: Regex("(?i)(?:episode|ep|e)\\s*(\\d+)").find(l)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val minute = ai?.optInt("minute", 0) ?: 0
        val wantHindi = (ai?.optBoolean("wantHindi", true) ?: true) && !l.contains("english")
        val cat = ai?.optString("category", "")?.takeIf { it.isNotBlank() }
        val wantShow = (Regex("(dikhao|show|batao|list|search)").containsMatchIn(l) && !Regex("(play|chalao|lagao)").containsMatchIn(l))
        val act = if (l.contains("download")) "download" else if (wantShow) "show" else (ai?.optString("action", "play") ?: "play")
        if (ai != null && ai.optString("summary_ur").isNotBlank()) { bridge.logFromBg(ai.optString("summary_ur"), "vichi"); bridge.speakFromBg(ai.optString("summary_ur")) }

        a11y.clickAt(w * 0.30f, h * 0.96f); Thread.sleep(900); if (!runner.active()) return
        if (cat != null) { a11y.clickByText(cat); Thread.sleep(500) }
        if (!CloudStreamScanner.smartTap(ctx, "search_bar", listOf("Search...", "Search"), a11y, cfg)) a11y.clickAt(w * 0.45f, h * 0.075f)
        Thread.sleep(600); a11y.typeText(title, "Search", true)
        Thread.sleep(2800); if (!runner.active()) return
        if (act == "show" || act == "search") { CloudStreamScanner.showResults(a11y, bridge); return }

        val providers = CloudStreamScanner.discoverProviders(ctx, a11y, wantHindi)
        var played = false
        for (prov in providers) {
            if (!runner.active()) return
            val tapped = if (prov.isNotEmpty()) tapPosterUnderProvider(a11y, prov, title) else (a11y.clickByText(title) || a11y.clickAt(w * 0.22f, h * 0.32f))
            if (!tapped) continue
            Thread.sleep(2000)
            if (act == "download") { runner.awaitConfirmAndClick("کیا میں '$title' ڈاؤنلوڈ پر لگا دوں؟ ببل پر ہاں یا نا دبائیں۔", "Download"); return }
            if (season > 0) { a11y.clickByText("Season $season") || a11y.clickByText("S$season"); Thread.sleep(900) }
            if (episode > 0) {
                if (!(a11y.clickByText("Episode $episode") || a11y.clickByText("E$episode"))) { a11y.scroll("down"); Thread.sleep(800); a11y.clickByText("Episode $episode") || a11y.clickByText("E$episode") }
                Thread.sleep(1000)
            }
            if (CloudStreamScanner.smartTap(ctx, "play_btn", listOf("Play", "remaining", "Resume"), a11y, cfg)) {
                Thread.sleep(4200)
                val scr = a11y.dumpScreenTree().lowercase()
                if (scr.contains("no links") || scr.contains("failed") || scr.contains("error")) {
                    CloudStreamScanner.recordServer(ctx, prov, false)
                    bridge.logFromBg("Server fail ($prov), agla server try...", "warn"); a11y.runGlobal("back"); Thread.sleep(900); continue
                }
                CloudStreamScanner.recordServer(ctx, prov, true); played = true; break
            }
            a11y.runGlobal("back"); Thread.sleep(900)
        }
        if (!played) { bridge.speakFromBg("سرور دستیاب نہیں ہوا، اسکرین سے خود منتخب کر لیں۔"); return }

        val (netTag, quals) = netPrefs(ctx)
        if (netTag.startsWith("SLOW") || wantHindi) {
            a11y.clickAt(w * 0.5f, h * 0.5f); Thread.sleep(450)
            if (CloudStreamScanner.smartTap(ctx, "sources", listOf("Sources"), a11y, cfg)) {
                Thread.sleep(900)
                if (wantHindi) a11y.clickByText("Hindi")
                if (netTag.startsWith("SLOW")) for (q in quals) if (a11y.clickByText(q)) break
            }
        }
        bridge.speakFromBg(if (minute > 0) "پلے ہو گیا ہے۔ آپ کا سین تقریباً $minute منٹ پر ہے۔" else "ویڈیو پلے کر دی ہے۔")
    }
}

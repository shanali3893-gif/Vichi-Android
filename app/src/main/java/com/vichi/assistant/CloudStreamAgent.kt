package com.vichi.assistant

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object CloudStreamAgent {

    private fun openCloudStream(ctx: Context, bridge: VichiBridge): Boolean {
        val pm = ctx.packageManager
        for (p in listOf("com.lagradost.cloudstream3", "com.lagradost.cloudstream3.prerelease")) {
            if (pm.getLaunchIntentForPackage(p) != null) return JSONObject(bridge.openApp(p, "CloudStream")).optBoolean("ok", false)
        }
        return JSONObject(bridge.openApp("cloudstream", "CloudStream")).optBoolean("ok", false)
    }

    private fun networkQualityPrefs(ctx: Context): Pair<String, List<String>> {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val nc = cm.getNetworkCapabilities(cm.activeNetwork)
        val kbps = nc?.linkDownstreamBandwidthKbps ?: 3500
        return when {
            kbps < 4500 -> "SLOW (${kbps / 1000}Mbps)" to listOf("360p", "480p", "720p")
            kbps < 15000 -> "MID (${kbps / 1000}Mbps)" to listOf("720p", "480p", "1080p")
            else -> "FAST (${kbps / 1000}Mbps)" to listOf("1080p", "720p", "480p")
        }
    }

    private fun waitUi(a11y: VichiAccessibilityService, maxMs: Long = 5500L) {
        val end = System.currentTimeMillis() + maxMs
        while (System.currentTimeMillis() < end) {
            val d = a11y.dumpScreenTree()
            if (d.contains("cloudstream", true) && d.length > 220) { Thread.sleep(500); return }
            Thread.sleep(400)
        }
    }

    private fun tapPosterUnderProvider(a11y: VichiAccessibilityService, prov: String, title: String): Boolean {
        val nodes = try { JSONObject(a11y.dumpScreenTree()).optJSONArray("nodes") } catch (_: Exception) { null } ?: return false
        var provY = -1
        for (i in 0 until nodes.length()) {
            val n = nodes.optJSONObject(i) ?: continue
            val txt = (n.optString("text") + " " + n.optString("desc")).lowercase()
            if (txt.contains(prov.lowercase())) { provY = n.optInt("cy", -1); break }
        }
        if (provY < 0) return false
        for (i in 0 until nodes.length()) {
            val n = nodes.optJSONObject(i) ?: continue
            val cy = n.optInt("cy", 0); val cx = n.optInt("cx", 0)
            if (cy in (provY + 25)..(provY + 460) && cx > 30) {
                val txt = (n.optString("text") + " " + n.optString("desc")).lowercase()
                if (txt.contains(title.lowercase().take(5)) || n.optBoolean("clickable")) return a11y.clickAt(cx.toFloat(), cy.toFloat())
            }
        }
        return a11y.clickAt(a11y.resources.displayMetrics.widthPixels * 0.20f, (provY + 180).toFloat())
    }

    fun resolveSceneJson(query: String, cfg: JSONObject): JSONObject? {
        val gKey = cfg.optString("geminiKey"); val cKey = cfg.optString("claudeKey")
        val prompt = """Analyze movie/series/anime request: "$query". If a scene/moment is described, identify exact title, season, episode & approximate minute.
Return ONLY JSON: {"title":"English title","category":"Movies|TV Series|Anime|Asian Dramas|Cartoons","season":0,"episode":0,"minute":0,"wantHindi":true,"action":"play|search|download","summary_ur":"short Urdu line"}"""
        val raw = callAi(prompt, gKey, cfg.optString("geminiModel", "gemini-3.5-flash-lite"), cKey, cfg.optString("claudeModel", "claude-sonnet-5-5")) ?: return null
        return try { JSONObject(raw.replace(Regex("```json|```"), "").trim()) } catch (_: Exception) { null }
    }

    fun run(goal: String, cfg: JSONObject, runner: AccessibilityAgentRunner, a11y: VichiAccessibilityService, bridge: VichiBridge, ctx: Context) {
        val l = goal.lowercase().trim()
        bridge.logFromBg("CloudStream Agent active...", "warn")
        if (!openCloudStream(ctx, bridge)) { bridge.speakFromBg("فون میں کلاؤڈ اسٹریم انسٹال نہیں ملا۔"); return }
        waitUi(a11y, 5500L); if (!runner.active()) return
        val dm = a11y.resources.displayMetrics; val w = dm.widthPixels.toFloat(); val h = dm.heightPixels.toFloat()

        when {
            Regex("^(cloud\\s*stream|cloudstream)\\s*(kholo|open|on)?$").matches(l) -> { bridge.speakFromBg("کلاؤڈ اسٹریم کھول دیا ہے۔"); return }
            l.contains("resume") || l.contains("continue") -> {
                a11y.clickAt(w * 0.10f, h * 0.96f); Thread.sleep(900); a11y.clickAt(w * 0.18f, h * 0.45f)
                Thread.sleep(1500); a11y.clickByText("Resume") || a11y.clickByText("remaining") || a11y.clickByText("Play")
                bridge.speakFromBg("پچھلی ویڈیو دوبارہ چلا رہا ہوں۔"); return
            }
            l.contains("download") && !Regex("(movie|series|anime|episode|ep\\b|season|play)").containsMatchIn(l) -> {
                a11y.clickAt(w * 0.70f, h * 0.96f); bridge.speakFromBg("ڈاؤنلوڈز کھول دیے ہیں۔"); return
            }
            Regex("(watching|plan to watch|completed|favorites|library|list)").containsMatchIn(l) && !l.contains("add") -> {
                a11y.clickAt(w * 0.50f, h * 0.96f); Thread.sleep(1000)
                listOf("Watching", "Plan to Watch", "Completed", "Favorites").firstOrNull { l.contains(it.lowercase()) }?.let { a11y.clickByText(it) }
                bridge.speakFromBg("لائبریری لسٹ کھول دی ہے۔"); return
            }
            l.contains("extension") || l.contains("repo") -> { a11y.clickAt(w * 0.90f, h * 0.96f); Thread.sleep(900); a11y.clickByText("Extensions"); return }
            l.contains("next episode") || l.contains("agla episode") -> { a11y.clickAt(w * 0.5f, h * 0.5f); Thread.sleep(450); a11y.clickByText("Next Episode"); return }
            l.contains("subtitle") -> { a11y.clickAt(w * 0.5f, h * 0.5f); Thread.sleep(450); a11y.clickByText("Subtitles"); return }
        }

        val ai = resolveSceneJson(goal, cfg)
        val fallbackTitle = goal.replace(Regex("—.*$"), "")
            .replace(Regex("(?i)\\b(cloud\\s*stream|cloudstream|par|pe|mein|me|search|play|chalao|lagao|kholo|open|download|karo|kro|hindi|english|movie|series|anime|season\\s*\\d+|episode\\s*\\d+|ep\\s*\\d+)\\b"), " ")
            .replace(Regex("\\s+"), " ").trim()
        val title = ai?.optString("title", "")?.ifBlank { null } ?: fallbackTitle.ifBlank { return }
        val season = ai?.optInt("season", 0) ?: Regex("(?i)(?:season|s)\\s*(\\d+)").find(l)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val episode = ai?.optInt("episode", 0) ?: Regex("(?i)(?:episode|ep|e)\\s*(\\d+)").find(l)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val minute = ai?.optInt("minute", 0) ?: 0
        val wantHindi = (ai?.optBoolean("wantHindi", true) ?: true) && !l.contains("english")
        val cat = ai?.optString("category", "")?.takeIf { it.isNotBlank() }
        val act = if (l.contains("download")) "download" else if (l.contains("search") && !l.contains("play")) "search" else (ai?.optString("action", "play") ?: "play")
        if (ai != null && ai.optString("summary_ur").isNotBlank()) { bridge.logFromBg(ai.optString("summary_ur"), "vichi"); bridge.speakFromBg(ai.optString("summary_ur")) }

        a11y.clickAt(w * 0.30f, h * 0.96f); Thread.sleep(900); if (!runner.active()) return
        if (cat != null) { a11y.clickByText(cat); Thread.sleep(500) }
        if (!a11y.clickByText("Search")) a11y.clickAt(w * 0.45f, h * 0.075f)
        Thread.sleep(600); a11y.typeText(title, "Search", true)
        Thread.sleep(2800); if (!runner.active()) return
        if (act == "search") { bridge.speakFromBg("نتائج لوڈ ہو گئے ہیں، بتائیے کون سا پلے کروں؟"); return }

        val providers = if (wantHindi) listOf("AnimeDubHindi", "ToonHub4u", "MultiMovies", "MovieBox", "") else listOf("MovieBox", "MultiMovies", "")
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
            if (a11y.clickByText("Play") || a11y.clickByText("remaining") || a11y.clickByText("Resume")) {
                Thread.sleep(4200)
                val scr = a11y.dumpScreenTree().lowercase()
                if (scr.contains("no links") || scr.contains("failed") || scr.contains("error")) {
                    bridge.logFromBg("Server fail ($prov), agla server try...", "warn"); a11y.runGlobal("back"); Thread.sleep(900); continue
                }
                played = true; break
            }
            a11y.runGlobal("back"); Thread.sleep(900)
        }
        if (!played) { bridge.speakFromBg("سرور دستیاب نہیں ہوا، اسکرین سے خود منتخب کر لیں۔"); return }

        val (netTag, quals) = networkQualityPrefs(ctx)
        if (netTag.startsWith("SLOW") || wantHindi) {
            a11y.clickAt(w * 0.5f, h * 0.5f); Thread.sleep(450)
            if (a11y.clickByText("Sources")) {
                Thread.sleep(900)
                if (wantHindi) a11y.clickByText("Hindi")
                if (netTag.startsWith("SLOW")) for (q in quals) if (a11y.clickByText(q)) break
            }
        }
        bridge.speakFromBg(if (minute > 0) "پلے ہو گیا ہے۔ آپ کا سین تقریباً $minute منٹ پر ہے۔" else "ویڈیو پلے کر دی ہے۔")
    }

    private fun callAi(prompt: String, gKey: String, gModel: String, cKey: String, cModel: String): String? {
        if (gKey.isNotBlank()) for (m in listOf(gModel.ifBlank { "gemini-3.5-flash-lite" }, "gemini-2.5-flash").distinct()) try {
            val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt))))).put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
            val res = post("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$gKey", mapOf("Content-Type" to "application/json"), body.toString())
            val t = JSONObject(res).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")
            if (!t.isNullOrBlank()) return t
        } catch (_: Exception) {}
        if (cKey.isNotBlank()) try {
            val body = JSONObject().put("model", cModel.ifBlank { "claude-sonnet-5-5" }).put("max_tokens", 400).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
            val res = post("https://api.anthropic.com/v1/messages", mapOf("x-api-key" to cKey, "anthropic-version" to "2023-06-01", "content-type" to "application/json"), body.toString())
            return JSONObject(res).optJSONArray("content")?.optJSONObject(0)?.optString("text")
        } catch (_: Exception) {}
        return null
    }

    private fun post(u: String, h: Map<String, String>, b: String): String {
        val c = (URL(u).openConnection() as HttpURLConnection).apply { requestMethod = "POST"; connectTimeout = 15000; readTimeout = 25000; doOutput = true; h.forEach { (k, v) -> setRequestProperty(k, v) } }
        OutputStreamWriter(c.outputStream, Charsets.UTF_8).use { it.write(b) }
        return (if (c.responseCode in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
    }
}

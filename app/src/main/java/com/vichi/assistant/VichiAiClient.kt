package com.vichi.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

object VichiAiClient {
    @Volatile var lastError: String = ""
    private val switchLog = java.util.ArrayDeque<String>()

    fun recordSwitch(from: String, to: String, reason: String) {
        if (from.isBlank() || to.isBlank() || from == to) return
        val ts = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        val line = "[MODEL_SWITCH] from=$from to=$to reason=$reason time=$ts"
        synchronized(switchLog) {
            if (switchLog.size >= 30) switchLog.removeFirst()
            switchLog.addLast(line)
        }
    }

    fun getSwitchLog(): String = synchronized(switchLog) { switchLog.joinToString("\n") }
    fun clearSwitchLog() = synchronized(switchLog) { switchLog.clear() }

    fun resolvePool(taskType: String, selected: String): List<String> {
        val base = VichiMasterOs.modelPoolFor(taskType)
        val sel = selected.trim()
        val compat = sel.isNotBlank() && !sel.contains("antigravity", true) && !sel.equals("gemini-2.5-flash", true) &&
            (taskType != "IMAGE" || sel.contains("banana", true) || sel.contains("image", true)) &&
            (taskType != "TTS" || sel.contains("tts", true))
        return (if (compat) listOf(sel) + base else base).distinct()
    }
    private val cooldown = ConcurrentHashMap<String, Long>()
    private val GEMINI_POOL = listOf(
        "gemini-3.5-flash-lite", "gemini-helium", "gemini-3.8-flash",
        "gemini-4-hydrogen", "gemini-2.5-flash-lite"
    )
    private fun isTransient(code: Int, body: String): Boolean {
        if (code in listOf(429, 500, 503, 504, 0)) return true
        if (code in listOf(400, 401, 403, 404)) return false
        val l = body.lowercase()
        return listOf("overloaded", "high demand", "resource exhausted", "quota", "rate limit", "deadline exceeded").any { it in l }
    }
    private val CLAUDE_POOL = listOf("claude-sonnet-5-5", "claude-haiku-5-5", "claude-opus-5-5")

    fun callAi(prompt: String, cfg: JSONObject, jsonMode: Boolean): String? = callAi(
        prompt,
        cfg.optString("geminiKey"),
        cfg.optString("geminiModel", "gemini-3.5-flash-lite"),
        cfg.optString("claudeKey"),
        cfg.optString("claudeModel", "claude-sonnet-5-5"),
        jsonMode
    )

    fun callAi(prompt: String, gKey: String, gModel: String, cKey: String, cModel: String, jsonMode: Boolean = true, useSearch: Boolean = false, lane: String = "INTERACTIVE", taskType: String = "CHAT"): String? {
        if (!VichiGovernor.allowAiCall(lane)) { lastError = "Quota reserved ($lane lane)"; return null }
        lastError = if (gKey.isBlank() && cKey.isBlank()) "Gemini/Claude key missing" else ""
        val now = System.currentTimeMillis()
        if (gKey.isNotBlank()) {
            val all = resolvePool(taskType, gModel)
            val ready = all.filter { (cooldown[it] ?: 0L) <= now }.ifEmpty { all.take(2) }.take(5)
            for (idx in ready.indices) {
                val model = ready[idx]
                val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                if (jsonMode) body.put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
                if (useSearch && !jsonMode) body.put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                val (http, res) = post("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$gKey", mapOf("Content-Type" to "application/json"), body.toString())
                val jo = try { JSONObject(res) } catch (_: Exception) { null }
                val apiErr = jo?.optJSONObject("error")?.optInt("code", 0) ?: 0
                val code = if (http in 200..299 && apiErr == 0) 200 else if (apiErr != 0) apiErr else http
                if (code == 200) {
                    val t = jo?.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")
                    if (!t.isNullOrBlank()) return t
                }
                if (code == 400 && useSearch && !jsonMode) {
                    body.remove("tools")
                    val (h2, r2) = post("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$gKey", mapOf("Content-Type" to "application/json"), body.toString())
                    if (h2 in 200..299) { val t2 = try { JSONObject(r2).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text") } catch (_: Exception) { null }; if (!t2.isNullOrBlank()) return t2 }
                }
                when (code) {
                    429, 503 -> { lastError = "HTTP $code on $model"; cooldown[model] = System.currentTimeMillis() + 60_000L; if (idx + 1 < ready.size) recordSwitch(model, ready[idx + 1], "HTTP_$code") }
                    404 -> { lastError = "404 on $model"; cooldown[model] = System.currentTimeMillis() + 3_600_000L; if (idx + 1 < ready.size) recordSwitch(model, ready[idx + 1], "HTTP_404") }
                    400 -> { lastError = "HTTP 400 on $model"; cooldown[model] = System.currentTimeMillis() + 600_000L }
                    401, 403 -> { lastError = "Invalid API Key ($code)"; break }
                    else -> if (code != 200) { lastError = "HTTP $code / net on $model"; if (isTransient(code, res)) cooldown[model] = System.currentTimeMillis() + 45_000L }
                }
            }
        }
        if (cKey.isNotBlank()) {
            for (cm in (listOf(cModel) + CLAUDE_POOL).filter { it.isNotBlank() }.distinct().take(2)) {
                val body = JSONObject().put("model", cm).put("max_tokens", 600).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
                val (http, res) = post("https://api.anthropic.com/v1/messages", mapOf("x-api-key" to cKey, "anthropic-version" to "2023-06-01", "content-type" to "application/json"), body.toString())
                if (http in 200..299) {
                    val t = try { JSONObject(res).optJSONArray("content")?.optJSONObject(0)?.optString("text") } catch (_: Exception) { null }
                    if (!t.isNullOrBlank()) return t
                }
                if (http in listOf(401, 403)) break
            }
        }
        return null
    }

    fun callAiWithImage(prompt: String, imgB64: String, cfg: JSONObject, lane: String = "INTERACTIVE"): String? {
        if (!VichiGovernor.allowAiCall(lane)) { lastError = "Vision quota reserved ($lane)"; return null }
        val gKey = cfg.optString("geminiKey")
        if (imgB64.isBlank() || gKey.isBlank()) return callAi(prompt, cfg, true)
        val gModel = cfg.optString("geminiModel", "gemini-3.5-flash-lite")
        val now = System.currentTimeMillis()
        val all = resolvePool("CHAT", gModel)
        val ready = all.filter { (cooldown[it] ?: 0L) <= now }.ifEmpty { all.take(2) }.take(4)
        val parts = JSONArray()
            .put(JSONObject().put("text", prompt))
            .put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", imgB64)))
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json")).toString()
        for (vi in ready.indices) {
            val model = ready[vi]
            val (http, res) = post("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$gKey", mapOf("Content-Type" to "application/json"), body)
            val jo = try { JSONObject(res) } catch (_: Exception) { null }
            val apiErr = jo?.optJSONObject("error")?.optInt("code", 0) ?: 0
            val code = if (http in 200..299 && apiErr == 0) 200 else if (apiErr != 0) apiErr else http
            if (code == 200) {
                val t = jo?.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")
                if (!t.isNullOrBlank()) return t
            }
            if (code == 429 || code == 503) { lastError = "Vision HTTP $code on $model"; cooldown[model] = System.currentTimeMillis() + 60_000L; if (vi + 1 < ready.size) recordSwitch(model, ready[vi + 1], "VISION_$code") }
            else if (code == 404) { lastError = "Vision 404 on $model"; cooldown[model] = System.currentTimeMillis() + 3_600_000L; if (vi + 1 < ready.size) recordSwitch(model, ready[vi + 1], "VISION_404") }
            else if (code == 401 || code == 403) { lastError = "Vision invalid key ($code)"; break }
            else if (code != 200) lastError = "Vision HTTP $code on $model"
        }
        return callAi(prompt, cfg, true)
    }

    private fun post(urlStr: String, hdrs: Map<String, String>, body: String): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 12000; readTimeout = 25000; doOutput = true
                hdrs.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            val code = conn.responseCode
            val txt = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText() ?: ""
            code to txt
        } catch (_: Exception) {
            0 to ""
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }
}

package com.vichi.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AccessibilityAgentRunner(private val ctx: Context, private val bridge: VichiBridge) {

    companion object {
        @Volatile var activeRunner: AccessibilityAgentRunner? = null
        @Volatile var isRunning = false
    }

    @Volatile private var confirmLatch: CountDownLatch? = null
    @Volatile private var confirmAnswer = false

    fun saveConfig(cfgJson: String) {
        if (cfgJson.isNotBlank()) ctx.getSharedPreferences("vichi_prefs", Context.MODE_PRIVATE).edit().putString("agent_cfg", cfgJson).apply()
    }

    fun loadConfig(overrideJson: String = ""): JSONObject {
        if (overrideJson.isNotBlank()) { saveConfig(overrideJson); return try { JSONObject(overrideJson) } catch (_: Exception) { JSONObject() } }
        val saved = ctx.getSharedPreferences("vichi_prefs", Context.MODE_PRIVATE).getString("agent_cfg", "{}") ?: "{}"
        return try { JSONObject(saved) } catch (_: Exception) { JSONObject() }
    }

    fun stop() {
        isRunning = false
        confirmAnswer = false
        confirmLatch?.countDown()
        VichiBubbleService.activeBubble?.setBubbleState("V", false)
        VichiBubbleService.activeBubble?.hideConfirm()
    }

    fun active(): Boolean = isRunning

    fun awaitConfirmAndClick(q: String, target: String) {
        val a11y = VichiAccessibilityService.instance ?: return
        bridge.speakFromBg(q)
        confirmLatch = CountDownLatch(1); confirmAnswer = false
        VichiBubbleService.activeBubble?.showConfirm(q)
        confirmLatch?.await(35, TimeUnit.SECONDS)
        VichiBubbleService.activeBubble?.hideConfirm()
        if (confirmAnswer && isRunning) {
            val ok = a11y.clickByText(target)
            bridge.logFromBg(if (ok) "Confirmed & executed!" else "Send button nahi mila.")
            bridge.speakFromBg(if (ok) "بھیج دیا گیا ہے۔" else "بٹن نہیں ملا، خود دبا دیں۔")
        } else {
            bridge.logFromBg("Action cancel kar diya gaya.", "warn")
            bridge.speakFromBg("ٹھیک ہے، منسوخ کر دیا ہے۔")
        }
    }

    fun onUserConfirm(yes: Boolean) {
        confirmAnswer = yes
        confirmLatch?.countDown()
    }

    fun start(goal: String, cfgJson: String): String {
        activeRunner = this
        val cfg = loadConfig(cfgJson)
        if (VichiAccessibilityService.instance == null) {
            bridge.openAccessibilitySettings()
            bridge.speakFromBg("فون کنٹرول کے لیے پہلے وچی ایکسیسیبلٹی آن کریں۔")
            return JSONObject().put("ok", false).put("message", "Accessibility ON karein").toString()
        }
        // Dedicated agents work even offline; AI loop checks keys internally if needed
        stop()
        val showB = ctx.getSharedPreferences("vichi_prefs", Context.MODE_PRIVATE).getBoolean("bubble_while_work", true)
        if (showB && !VichiBubbleService.isRunning && android.provider.Settings.canDrawOverlays(ctx)) {
            try { androidx.core.content.ContextCompat.startForegroundService(ctx, android.content.Intent(ctx, VichiBubbleService::class.java)) } catch (_: Exception) {}
        }
        isRunning = true
        Thread { runLoop(goal, cfg) }.start()
        return JSONObject().put("ok", true).toString()
    }

    fun readScreen(cfgJson: String) {
        activeRunner = this
        val cfg = loadConfig(cfgJson)
        val a11y = VichiAccessibilityService.instance ?: run {
            bridge.speakFromBg("ایکسیسیبلٹی آن نہیں ہے۔"); return
        }
        Thread {
            VichiBubbleService.activeBubble?.setBubbleState("RD", true)
            val screen = a11y.dumpScreenTree()
                if (Regex("(?i)(happy birthday|janamdin|salgirah)").containsMatchIn(screen)) {
                    MainActivity.activeInstance?.evalJs("window.__onProactiveEvent && window.__onProactiveEvent('birthday', 'Story/Status Birthday');")
                }
                val hCode = screen.hashCode()
                if (hCode == lastScreenHash) { if (++sameScreenCnt >= 2) { bridge.logFromBg("Screen same hai — API tokens bachane ke liye rok diya.", "warn"); break } }
                else { lastScreenHash = hCode; sameScreenCnt = 0 }
                if (Regex("(?i)(happy birthday|janamdin|salgirah)").containsMatchIn(screen)) {
                    MainActivity.activeInstance?.evalJs("window.__onProactiveEvent && window.__onProactiveEvent('birthday', 'Story/Status Birthday');")
                }
                if (step == 1 && SelfResearchEngine.findRelevant(ctx, goal).isBlank() && cfg.optString("geminiKey").isNotBlank()) {
                    SelfResearchEngine.researchBackground(goal.take(50), cfg, ctx, bridge, false)
                }
            val prompt = "Summarize this Android screen in 2 short Urdu sentences (no JSON, plain Urdu script) so user understands what is on screen:\n$screen"
            val ans = callAiRaw(prompt, cfg, false) ?: "اسکرین پڑھنے میں مسئلہ ہوا۔"
            bridge.logFromBg(ans)
            bridge.speakFromBg(ans)
            VichiBubbleService.activeBubble?.setBubbleState("V", false)
        }.start()
    }

    private fun runLoop(goal: String, cfg: JSONObject) {
        val hist = mutableListOf<String>(); var lastScreenHash = 0; var sameScreenCnt = 0
        VichiBubbleService.activeBubble?.setBubbleState("AI", true)
        bridge.logFromBg("Background Agent shuru: $goal", "warn")
        try {
            val curA11y = VichiAccessibilityService.instance
            if (curA11y != null && Regex("(cloud\\s*stream|cloudstream|next\\s*episode|agla\\s*episode|skip\\s*intro)", RegexOption.IGNORE_CASE).containsMatchIn(goal)) {
                CloudStreamAgent.run(goal, cfg, this, curA11y, bridge, ctx); return
            }
            if (curA11y != null && Regex("(youtube|\\byt\\b|skip\\s*ad|ad\\s*skip|next\\s*video|agli\\s*video)", RegexOption.IGNORE_CASE).containsMatchIn(goal)) {
                YouTubeAgent.run(goal, cfg, this, curA11y, bridge, ctx); return
            }
            if (curA11y != null && OmniAppAgent.tryRun(goal, cfg, this, curA11y, bridge, ctx)) return
            if (curA11y != null && UniversalSocialAgent.run(goal, cfg, this, curA11y, bridge, ctx)) return
            if (curA11y != null && DedicatedPhoneAgents.tryRun(goal, this, curA11y, bridge)) return
            if (cfg.optString("geminiKey").isBlank() && cfg.optString("claudeKey").isBlank()) {
                bridge.logFromBg("Complex task ke liye Settings mein Gemini ya Claude key daalein.", "warn")
                bridge.speakFromBg("اس کام کے لیے سیٹنگز میں اے آئی کی ڈالیں۔")
                return
            }
            for (step in 1..8) {
                if (!isRunning) break
                val a11y = VichiAccessibilityService.instance ?: break
                val screen = a11y.dumpScreenTree()
                val prompt = """You are an Android UI Automation Agent. Goal: "$goal". Step: $step/10.
Previous actions: ${hist.takeLast(4).joinToString(" -> ")}
Screen JSON: $screen
Learned Knowledge: ${SelfResearchEngine.findRelevant(ctx, goal)}
${AppPlaybooks.guideFor(screen)}
Rules:
1) If goal needs opening an app and current package is NOT that app, return action="open_app" with target="app name".
2) On WhatsApp: tap contact name text (not avatar), type message into message box, then ALWAYS return action="confirm_send" before clicking Send!
3) On Instagram/Reels/Shorts: open app -> tap Reels tab if not on reels -> scroll "down" (swipes to next reel). After 2-3 scrolls return "done".
4) NEVER tap Send/Pay/Delete/Confirm Order directly; use action="confirm_send".
Return ONLY valid JSON: {"action":"open_app|click_text|click_xy|type_text|scroll|back|home|wait|confirm_send|done","target":"text or dir","text":"text to type","x":0,"y":0,"reply_ur":"short Urdu status"}"""

                val raw = callAiRaw(prompt, cfg, true) ?: break
                val clean = raw.replace(Regex("```json|```"), "").trim()
                val plan = JSONObject(clean)
                val act = plan.optString("action", "done")
                val target = plan.optString("target", "")
                val txt = plan.optString("text", "")
                val x = plan.optDouble("x", 0.0).toFloat()
                val y = plan.optDouble("y", 0.0).toFloat()
                val reply = plan.optString("reply_ur", "")
                hist.add("$act($target)")
                if (reply.isNotBlank()) bridge.logFromBg("[Step $step] $reply")

                when (act) {
                    "open_app" -> { bridge.openApp(target, target); Thread.sleep(2200) }
                    "click_text" -> { a11y.clickByText(target); Thread.sleep(1500) }
                    "click_xy" -> { a11y.clickAt(x, y); Thread.sleep(1500) }
                    "type_text" -> { a11y.typeText(txt, target); Thread.sleep(1100) }
                    "scroll" -> { a11y.scroll(target.ifBlank { "down" }); Thread.sleep(1400) }
                    "back", "home" -> { a11y.runGlobal(act); Thread.sleep(1200) }
                    "wait" -> Thread.sleep(1600)
                    "confirm_send" -> {
                        val q = reply.ifBlank { "میسج لکھ دیا ہے۔ کیا میں سینڈ کر دوں؟ ببل پر ہاں یا نا دبائیں۔" }
                        bridge.speakFromBg(q)
                        confirmLatch = CountDownLatch(1); confirmAnswer = false
                        VichiBubbleService.activeBubble?.showConfirm(q)
                        confirmLatch?.await(35, TimeUnit.SECONDS)
                        VichiBubbleService.activeBubble?.hideConfirm()
                        if (confirmAnswer && isRunning) {
                            val ok = if (target.isNotBlank()) a11y.clickByText(target) else a11y.clickAt(x, y)
                            bridge.logFromBg(if (ok) "Confirmed & executed!" else "Button tap nahi mila.")
                            bridge.speakFromBg(if (ok) "کام مکمل ہو گیا۔" else "بٹن نہیں ملا، براہ کرم خود دبا دیں۔")
                        } else {
                            bridge.logFromBg("Action cancel kar diya gaya.", "warn")
                            bridge.speakFromBg("ٹھیک ہے، منسوخ کر دیا ہے۔")
                        }
                        break
                    }
                    else -> {
                        if (reply.isNotBlank()) bridge.speakFromBg(reply) else bridge.speakFromBg("کام مکمل ہو گیا۔")
                        break
                    }
                }
            }
        } catch (e: Exception) {
            bridge.logFromBg("Agent error: ${e.message}", "err")
        } finally {
            stop()
        }
    }

    private fun callAiRaw(prompt: String, cfg: JSONObject, jsonMode: Boolean): String? {
        val gKey = cfg.optString("geminiKey")
        if (gKey.isNotBlank()) {
            val sel = cfg.optString("geminiModel", "gemini-3.5-flash-lite").ifBlank { "gemini-3.5-flash-lite" }
            val models = listOf(sel, "gemini-2.5-flash", "gemini-2.5-flash-lite").distinct()
            for (model in models) {
                for (attempt in 0..1) {
                    try {
                        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                        if (jsonMode) body.put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
                        val res = httpPost("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$gKey", mapOf("Content-Type" to "application/json"), body.toString())
                        val jo = JSONObject(res)
                        val code = jo.optJSONObject("error")?.optInt("code", 0) ?: 0
                        if ((code == 503 || code == 429) && attempt == 0) { Thread.sleep(900); continue }
                        val t = jo.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")
                        if (!t.isNullOrBlank()) return t
                        break
                    } catch (_: Exception) { break }
                }
            }
        }
        val cKey = cfg.optString("claudeKey")
        if (cKey.isNotBlank()) {
            try {
                val cModel = cfg.optString("claudeModel", "claude-sonnet-5-5").ifBlank { "claude-sonnet-5-5" }
                val body = JSONObject().put("model", cModel).put("max_tokens", 600).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
                val res = httpPost("https://api.anthropic.com/v1/messages", mapOf("x-api-key" to cKey, "anthropic-version" to "2023-06-01", "content-type" to "application/json"), body.toString())
                return JSONObject(res).optJSONArray("content")?.optJSONObject(0)?.optString("text")
            } catch (_: Exception) {}
        }
        return null
    }

    private fun httpPost(urlStr: String, hdrs: Map<String, String>, body: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 15000; readTimeout = 30000; doOutput = true
            hdrs.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader()?.readText() ?: ""
    }
}

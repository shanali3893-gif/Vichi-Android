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
        val hasMicB = android.os.Build.VERSION.SDK_INT < 34 || androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (showB && hasMicB && !VichiBubbleService.isRunning && android.provider.Settings.canDrawOverlays(ctx)) {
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
            var completedCleanly = false
            val pastMistakes = SelfResearchEngine.findMistakes(ctx, goal)
            for (step in 1..14) {
                if (!isRunning) break
                val a11y = VichiAccessibilityService.instance ?: break
                var screen = a11y.dumpScreenTree()
                val scrObj = try { JSONObject(screen) } catch (_: Exception) { JSONObject() }
                val curPkg = scrObj.optString("package", "")
                if (curPkg == "com.android.systemui" || curPkg == "com.google.android.permissioncontroller") {
                    MainActivity.activeInstance?.evalJs("window.__onAgentTelemetry && window.__onAgentTelemetry($step, 14, 'systemui', 'wait', 'Popup/Notification detected, waiting...');")
                    Thread.sleep(1000)
                    screen = a11y.dumpScreenTree()
                    if (screen.contains("com.android.systemui")) a11y.runGlobal("back")
                    continue
                }
                if (Regex("(?i)(happy birthday|janamdin|salgirah)").containsMatchIn(screen)) {
                    MainActivity.activeInstance?.evalJs("window.__onProactiveEvent && window.__onProactiveEvent('birthday', 'Story/Status Birthday');")
                }
                val hCode = screen.hashCode()
                if (hCode == lastScreenHash) {
                    sameScreenCnt++
                    if (sameScreenCnt == 2) hist.add("RECOVERY: Screen unchanged! Scroll, press back if wrong tab/chat, or tap exact cx/cy.")
                    if (sameScreenCnt >= 4) {
                        bridge.logFromBg("Screen atak gayi thi — galti note kar ke rok diya.", "warn")
                        SelfResearchEngine.recordMistake(ctx, goal, "Stuck on $curPkg after ${hist.takeLast(2)}")
                        bridge.speakFromBg("اسکرین آگے نہیں بڑھی، میں نے یہ مسئلہ نوٹ کر لیا ہے تاکہ اگلی بار بہتر کروں۔")
                        break
                    }
                } else { lastScreenHash = hCode; sameScreenCnt = 0 }

                if (step == 1 && SelfResearchEngine.findRelevant(ctx, goal).isBlank() && cfg.optString("geminiKey").isNotBlank()) {
                    SelfResearchEngine.researchBackground(goal.take(50), cfg, ctx, bridge, false)
                }
                val prompt = """You are an Android UI Automation Agent. Goal: "$goal". Step: $step/14.
Previous actions: ${hist.takeLast(5).joinToString(" -> ")}
Screen JSON: $screen
Learned Knowledge: ${SelfResearchEngine.findRelevant(ctx, goal)}
${if (pastMistakes.isNotBlank()) "PAST MISTAKES TO AVOID:\n$pastMistakes" else ""}
${AppPlaybooks.guideFor(screen)}
Rules:
1) If goal needs opening an app and current package is NOT that app, return action="open_app" with target="app name".
2) On WhatsApp: if inside another chat/tab, go back or tap Chats, then tap Search -> type contact -> tap contact row -> type message -> ALWAYS return action="confirm_send" targeting "Send".
3) HONESTY: ONLY return action="done" when the goal is VISIBLY completed on current Screen JSON. If stuck or impossible, return action="fail" with honest reason in reply_ur.
4) NEVER tap Send/Pay/Delete/Confirm Order directly; use action="confirm_send".
Return ONLY valid JSON: {"action":"open_app|click_text|click_xy|type_text|scroll|back|home|wait|confirm_send|done|fail","target":"text or dir","text":"text to type","x":0,"y":0,"reply_ur":"short Urdu status"}"""

                val raw = callAiRaw(prompt, cfg, true) ?: break
                val clean = raw.replace(Regex("```json|```"), "").trim()
                val js = clean.indexOf('{'); val je = clean.lastIndexOf('}')
                val plan = try { JSONObject(if (js >= 0 && je > js) clean.substring(js, je + 1) else clean) } catch (_: Exception) { hist.add("BAD_JSON"); continue }
                val act = plan.optString("action", "fail")
                val target = plan.optString("target", "")
                val txt = plan.optString("text", "")
                val x = plan.optDouble("x", 0.0).toFloat()
                val y = plan.optDouble("y", 0.0).toFloat()
                val reply = plan.optString("reply_ur", "")
                VichiBubbleService.activeBubble?.setBubbleState("S$step", true)
                MainActivity.activeInstance?.evalJs("window.__onAgentTelemetry && window.__onAgentTelemetry($step, 14, ${JSONObject.quote(curPkg)}, ${JSONObject.quote(act)}, ${JSONObject.quote(reply)});")
                if (reply.isNotBlank()) bridge.logFromBg("[Step $step/14] $reply")

                when (act) {
                    "open_app" -> { hist.add("open($target)"); bridge.openApp(target, target); Thread.sleep(2200) }
                    "click_text" -> { val ok = a11y.clickByText(target); hist.add(if (ok) "click($target)" else "FAILED_CLICK($target)"); Thread.sleep(1500) }
                    "click_xy" -> { a11y.clickAt(x, y); hist.add("xy($x,$y)"); Thread.sleep(1500) }
                    "type_text" -> { val ok = a11y.typeText(txt, target); hist.add(if (ok) "type($target)" else "FAILED_TYPE($target)"); Thread.sleep(1100) }
                    "scroll" -> { hist.add("scroll($target)"); a11y.scroll(target.ifBlank { "down" }); Thread.sleep(1300) }
                    "back", "home" -> { hist.add(act); a11y.runGlobal(act); Thread.sleep(1200) }
                    "wait" -> { hist.add("wait"); Thread.sleep(1500) }
                    "confirm_send" -> {
                        completedCleanly = true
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
                    "done" -> {
                        completedCleanly = true
                        bridge.speakFromBg(reply.ifBlank { "کام مکمل ہو گیا۔" })
                        break
                    }
                    else -> {
                        SelfResearchEngine.recordMistake(ctx, goal, "Failed on $curPkg: $reply | ${hist.takeLast(3)}")
                        bridge.speakFromBg(reply.ifBlank { "یہ کام مکمل نہیں ہو سکا، میں نے وجہ نوٹ کر لی ہے۔" })
                        break
                    }
                }
            }
            if (!completedCleanly && isRunning && sameScreenCnt < 4) {
                SelfResearchEngine.recordMistake(ctx, goal, "Did not finish within 14 steps on ${hist.takeLast(3)}")
            }
        } catch (e: Exception) {
            bridge.logFromBg("Agent error: ${e.message}", "err")
        } finally {
            stop()
        }
    }

    private fun callAiRaw(prompt: String, cfg: JSONObject, jsonMode: Boolean): String? =
        VichiAiClient.callAi(prompt, cfg, jsonMode)
}

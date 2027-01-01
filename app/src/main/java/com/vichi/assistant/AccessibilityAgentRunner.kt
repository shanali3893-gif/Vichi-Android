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

    @Volatile private var activeTaskId = ""

    fun stop() {
        isRunning = false
        if (activeTaskId.isNotBlank()) { VichiGovernor.releaseTask(activeTaskId); activeTaskId = "" }
        VichiGovernor.setState(VichiGovernor.State.IDLE, "")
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
        if (VichiGovernor.isBusyByOther("a11y_agent")) {
            bridge.speakFromBg("ابھی دوسرا کام چل رہا ہے، پہلے اسے مکمل ہونے دیں۔")
            return JSONObject().put("ok", false).put("message", "Another task active").toString()
        }
        stop()
        activeTaskId = VichiGovernor.tryClaimTask("a11y_agent", goal) ?: ""
        VichiGovernor.setState(VichiGovernor.State.AGENT_RUNNING, goal)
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
        val hist = mutableListOf<String>(); var lastScreenHash = 0; var prevTexts = emptySet<String>(); var sameScreenCnt = 0; var taskAiCalls = 0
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
                if (VichiAgentHelper.waitIfAppLocked(a11y, bridge)) { lastScreenHash = 0; continue }
                if (curPkg == "com.android.systemui" || curPkg == "com.google.android.permissioncontroller") {
                    MainActivity.activeInstance?.evalJs("window.__onAgentTelemetry && window.__onAgentTelemetry($step, 14, 'systemui', 'swipe', 'Dismissing notification popup...');")
                    a11y.dismissHeadsUp(); Thread.sleep(800)
                    continue
                }
                if (Regex("(?i)(happy birthday|janamdin|salgirah)").containsMatchIn(screen)) {
                    MainActivity.activeInstance?.evalJs("window.__onProactiveEvent && window.__onProactiveEvent('birthday', 'Story/Status Birthday');")
                }
                val curTexts = mutableSetOf<String>()
                val nodesArr = scrObj.optJSONArray("nodes")
                if (nodesArr != null) for (ni in 0 until nodesArr.length()) {
                    val no = nodesArr.optJSONObject(ni) ?: continue
                    val tx = (no.optString("text") + "|" + no.optString("desc")).trim()
                    if (tx.length > 2) curTexts.add(tx)
                }
                val hCode = screen.hashCode()
                val unionSz = (prevTexts union curTexts).size.coerceAtLeast(1)
                val jaccard = (prevTexts intersect curTexts).size.toFloat() / unionSz
                val stalled = (hCode == lastScreenHash) || (prevTexts.isNotEmpty() && jaccard >= 0.88f && lastScreenHash != 0)
                if (stalled) {
                    sameScreenCnt++
                    if (sameScreenCnt == 2) hist.add("RECOVERY: Screen unchanged! Scroll, press back if wrong tab/chat, or tap exact cx/cy.")
                    if (sameScreenCnt >= 4) {
                        bridge.logFromBg("Screen atak gayi thi — galti note kar ke rok diya.", "warn")
                        VichiMacroEngine.demote(ctx, goal)
                        SelfResearchEngine.recordMistake(ctx, goal, "Stuck on $curPkg after ${hist.takeLast(2)}")
                        bridge.speakFromBg("اسکرین آگے نہیں بڑھی، میں نے یہ مسئلہ نوٹ کر لیا ہے تاکہ اگلی بار بہتر کروں۔")
                        break
                    }
                } else { lastScreenHash = hCode; sameScreenCnt = 0 }
                prevTexts = curTexts

                if (step == 1 && SelfResearchEngine.findRelevant(ctx, goal).isBlank() && cfg.optString("geminiKey").isNotBlank()) {
                    SelfResearchEngine.researchBackground(goal.take(50), cfg, ctx, bridge, false)
                }
                val prompt = """You are an Autonomous Android UI Automation Agent with Self-Thinking and Self-Learning capabilities. Goal: "$goal". Step: $step/14.
Previous actions: ${hist.takeLast(5).joinToString(" -> ")}
Screen JSON: $screen
TRUST RAW Screen JSON & VERIFIED EVIDENCE over any [BG-Unverified] note.\nVerified OS Evidence: ${VichiGovernor.getVerifiedEvidence(ctx, curPkg)}\nLearned Knowledge: ${SelfResearchEngine.findRelevant(ctx, goal)}
Remembered Screen Content: YT=[${VichiAgentHelper.getSeen(ctx, "youtube")}] CS=[${VichiAgentHelper.getSeen(ctx, "cloudstream")}]
${VichiAgentHelper.getLearnedAction(ctx, curPkg, "click")?.let { "LEARNED BUTTON ($curPkg): target=${it.first}\n" } ?: ""}${VichiMacroEngine.getHint(ctx, goal).let { if (it.isNotBlank()) "VERIFIED WINNING PATH HINT: $it\n" else "" }}${if (pastMistakes.isNotBlank()) "PAST MISTAKES TO AVOID:\n$pastMistakes" else ""}
${AppPlaybooks.guideFor(screen)}
Rules:
1) If goal needs opening an app and current package is NOT that app, return action="open_app" with target="app name".
2) On WhatsApp: if inside another chat/tab, go back or tap Chats, then tap Search -> type contact -> tap contact row -> type message -> ALWAYS return action="confirm_send" targeting "Send".
3) HONESTY: ONLY return action="done" when the goal is VISIBLY completed on current Screen JSON. If stuck or impossible, return action="fail" with honest reason in reply_ur.
4) NEVER tap Send/Pay/Delete/Confirm Order directly; use action="confirm_send".
Thinking Framework:
1. Examine the Goal and Screen JSON.
2. If notifications or popups are present, dismiss them first.
3. If an app lock screen appears, wait.
4. Choose the most direct, efficient action to reach the goal.
Return ONLY valid JSON: {"think":"short 1-line reason in Roman Urdu","action":"open_app|click_text|click_xy|type_text|scroll|back|home|wait|confirm_send|done|fail","target":"text or dir","text":"text to type","nx":-1,"ny":-1,"x":0,"y":0,"reply_ur":"short Urdu status"}"""

                if (++taskAiCalls > 16) { bridge.logFromBg("Task AI budget cap (16) hit.", "warn"); VichiMacroEngine.demote(ctx, goal); break }
                val needVision = sameScreenCnt >= 2 || (hist.lastOrNull()?.startsWith("FAILED_") == true)
                val shot = if (needVision) a11y.captureScreenBase64() else ""
                val raw = (if (shot.isNotBlank()) {
                    val dm = a11y.resources.displayMetrics
                    bridge.logFromBg("[Vision Fallback] Screen visually dekh raha hoon...", "warn")
                    MainActivity.activeInstance?.evalJs("window.__onAgentTelemetry && window.__onAgentTelemetry($step, 14, ${JSONObject.quote(curPkg)}, 'vision', 'Inspecting screenshot');")
                    VichiAiClient.callAiWithImage(prompt + "\nVISUAL MODE: Use attached screenshot to locate unlabeled buttons. Return normalized nx (0..1000 left-to-right) and ny (0..1000 top-to-bottom) for click_xy!", shot, cfg)
                } else callAiRaw(prompt, cfg, true))
                if (raw == null) {
                    val errM = VichiAiClient.lastError.ifBlank { "AI response null" }
                    bridge.logFromBg("Agent AI Error: $errM", "err")
                    SelfResearchEngine.recordMistake(ctx, goal, "AI failed: $errM")
                    bridge.speakFromBg("اے آئی سے رابطہ نہیں ہو سکا، اسکرین پر وجہ دیکھیں۔")
                    break
                }
                val clean = raw.replace(Regex("```json|```"), "").trim()
                val js = clean.indexOf('{'); val je = clean.lastIndexOf('}')
                val plan = try { JSONObject(if (js >= 0 && je > js) clean.substring(js, je + 1) else clean) } catch (_: Exception) { hist.add("BAD_JSON"); continue }
                val think = plan.optString("think", "")
                if (think.isNotBlank()) bridge.logFromBg("[Thinking] $think", "warn")
                val act = plan.optString("action", "fail")
                val target = plan.optString("target", "")
                val txt = plan.optString("text", "")
                val dmScr = a11y.resources.displayMetrics
                val nx = plan.optDouble("nx", -1.0).toFloat(); val ny = plan.optDouble("ny", -1.0).toFloat()
                val useNorm = nx in 1f..1000f && ny in 1f..1000f
                val x = if (useNorm) (nx / 1000f) * dmScr.widthPixels else plan.optDouble("x", 0.0).toFloat()
                val y = if (useNorm) (ny / 1000f) * dmScr.heightPixels else plan.optDouble("y", 0.0).toFloat()
                val reply = plan.optString("reply_ur", "")
                VichiBubbleService.activeBubble?.setBubbleState("S$step", true)
                MainActivity.activeInstance?.evalJs("window.__onAgentTelemetry && window.__onAgentTelemetry($step, 14, ${JSONObject.quote(curPkg)}, ${JSONObject.quote(act)}, ${JSONObject.quote(reply)});")
                if (reply.isNotBlank()) bridge.logFromBg("[Step $step/14] $reply")

                when (act) {
                    "open_app" -> { hist.add("open($target)"); bridge.openApp(target, target); Thread.sleep(2200) }
                    "click_text" -> {
                        if (Regex("\\b(pay now|send money|transfer|confirm order|uninstall|delete account|factory reset)\\b", RegexOption.IGNORE_CASE).containsMatchIn(target) || (Regex("jazzcash|easypaisa|sadapay|nayapay|meezan|hbl", RegexOption.IGNORE_CASE).containsMatchIn(curPkg) && Regex("pay|send|confirm|transfer", RegexOption.IGNORE_CASE).containsMatchIn(target))) {
                            completedCleanly = true; awaitConfirmAndClick("مالی یا اہم بٹن '$target' دبانے کی اجازت دیں؟", target); break
                        }
                        val ok = a11y.clickByText(target)
                        if (ok) {
                            hist.add("click($target)")
                            VichiAgentHelper.learnAction(ctx, curPkg, "click", target, 0f, 0f)
                            VichiGovernor.recordEvidence(ctx, curPkg, "click", target, true)
                        } else hist.add("FAILED_CLICK($target)")
                        Thread.sleep(1500)
                    }
                    "click_xy" -> {
                        a11y.clickAt(x, y)
                        hist.add("xy($x,$y)")
                        if (curPkg.isNotBlank()) VichiAgentHelper.learnAction(ctx, curPkg, "tap", "", x, y)
                        Thread.sleep(1500)
                    }
                    "type_text" -> { val ok = a11y.typeText(txt, target); hist.add(if (ok) "type($target)" else "FAILED_TYPE($target)"); Thread.sleep(1100) }
                    "scroll" -> { hist.add("scroll($target)"); a11y.scroll(target.ifBlank { "down" }); Thread.sleep(1300) }
                    "back", "home" -> { hist.add(act); a11y.runGlobal(act); Thread.sleep(1200) }
                    "wait" -> { hist.add("wait"); Thread.sleep(1500) }
                    "confirm_send" -> {
                        completedCleanly = true
                        VichiMacroEngine.recordSuccess(ctx, goal, hist)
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
                        val isActionGoal = Regex("(open|kholo|send|bhejo|claim|search|play|type|scroll|msg|message|like|follow|delete)", RegexOption.IGNORE_CASE).containsMatchIn(goal)
                        val badLast = hist.lastOrNull()?.startsWith("FAILED_") == true
                        val noProgress = isActionGoal && hist.isEmpty() && curPkg == ctx.packageName
                        if (noProgress || badLast || curPkg == "com.android.systemui") {
                            val why = if (noProgress) "Still inside V.I.C.H.I with 0 actions" else if (badLast) "Last action failed" else "Notification overlay active"
                            hist.add("EVAL_REJECTED($why)")
                            bridge.logFromBg("[Evaluator] Premature done rejected: $why", "warn")
                            continue
                        }
                        completedCleanly = true
                        VichiMacroEngine.recordSuccess(ctx, goal, hist)
                        VichiGovernor.recordEvidence(ctx, curPkg, "done", goal.take(40), true)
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

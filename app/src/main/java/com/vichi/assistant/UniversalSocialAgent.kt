package com.vichi.assistant

import android.content.Context
import org.json.JSONObject

object UniversalSocialAgent {

    private fun waitApp(pkg: String, a11y: VichiAccessibilityService, maxMs: Long = 5500L) {
        val end = System.currentTimeMillis() + maxMs
        val part = pkg.substringAfterLast('.')
        while (System.currentTimeMillis() < end) {
            val d = a11y.dumpScreenTree()
            if (d.contains(part, true) && d.length > 200) { Thread.sleep(500); return }
            Thread.sleep(400)
        }
    }

    private fun extractTexts(dumpJson: String): List<String> {
        val out = mutableListOf<String>()
        val nodes = try { JSONObject(dumpJson).optJSONArray("nodes") } catch (_: Exception) { null } ?: return out
        for (i in 0 until nodes.length()) {
            val t = nodes.optJSONObject(i)?.optString("text")?.trim() ?: ""
            if (t.length >= 8 && t !in out) out.add(t)
        }
        return out
    }

    private fun smartTap(ctx: Context, pkg: String, actionKey: String, candidates: List<String>, a11y: VichiAccessibilityService, cfg: JSONObject): Boolean {
        SocialSkillCache.getSelector(ctx, pkg, actionKey)?.let { cached ->
            if (a11y.clickByText(cached)) return true
        }
        for (c in candidates) {
            if (a11y.clickByText(c)) { SocialSkillCache.learnSelector(ctx, pkg, actionKey, c); return true }
        }
        // AI Self-Healing discovery & skill caching
        val dump = a11y.dumpScreenTree()
        val ai = YouTubeAgent.callAi("Find the UI button text/desc for '$actionKey' on this screen:\n$dump\nReturn ONLY JSON: {\"target\":\"exact text or desc\",\"x\":0,\"y\":0}",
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

    fun run(goal: String, cfg: JSONObject, runner: AccessibilityAgentRunner, a11y: VichiAccessibilityService, bridge: VichiBridge, ctx: Context): Boolean {
        val plat = SocialSkillCache.detectPlatform(goal, ctx) ?: return false
        val pkg = SocialSkillCache.resolvePackage(plat, ctx)
        val l = goal.lowercase().trim()
        if (pkg == null) {
            bridge.speakFromBg("${plat.name} فون میں انسٹال نہیں ملا۔"); return true
        }
        bridge.logFromBg("${plat.name} Agent active...", "warn")
        bridge.openApp(pkg, plat.name)
        waitApp(pkg, a11y, 5500L); if (!runner.active()) return true
        val dm = a11y.resources.displayMetrics; val w = dm.widthPixels.toFloat(); val h = dm.heightPixels.toFloat()

        // 0. Simple app open /* DM_AND_OPEN_FIX */
        if (Regex("^(?:open|launch|kholo|khol|on)?\\s*(?:${plat.name.lowercase()}|insta|fb|twitter)\\s*(?:open|kholo|khol|on|karo|kro)?$").matches(l)) {
            bridge.speakFromBg("${plat.name} کھول دیا ہے۔"); SocialSkillCache.recordUsage(ctx, plat.name, "open"); return true
        }
        // 0b. Safe DM / Message on Instagram, X, Telegram, TikTok
        val dmM = Regex("(?i)(?:dm|message|msg)\\s+(?:to\\s+)?([a-z0-9_.-]+)\\s+(?:ko\\s+)?(?:bhejo|send|likho|:)?\\s*(.+)").find(goal)
        if (dmM != null) {
            val who = dmM.groupValues[1].trim(); val msg = dmM.groupValues[2].trim()
            smartTap(ctx, pkg, "dm", listOf("Direct", "Messages", "Chat", "Inbox"), a11y, cfg); Thread.sleep(1000)
            if (smartTap(ctx, pkg, "search", listOf("Search"), a11y, cfg)) { Thread.sleep(600); a11y.typeText(who, "Search", true); Thread.sleep(1400); a11y.clickByText(who); Thread.sleep(1100) }
            if (a11y.typeText(msg, "Message", false)) {
                runner.awaitConfirmAndClick("${plat.name} پر $who کو '$msg' بھیج دوں؟ ببل پر ہاں یا نا دبائیں۔", "Send"); return true
            }
        }
        // 1. Notifications / Inbox / Comment Replies check
        if (Regex("(notification|inbox|mention|reply|replies|unread|activity)").containsMatchIn(l)) {
            smartTap(ctx, pkg, "notifications", listOf("Notifications", "Inbox", "Activity", "All"), a11y, cfg)
            Thread.sleep(1600)
            val items = extractTexts(a11y.dumpScreenTree()).take(14)
            val summary = YouTubeAgent.callAi("Summarize these ${plat.name} notifications/messages/comment replies cleanly in Roman Urdu:\n${items.joinToString("\n")}",
                cfg.optString("geminiKey"), cfg.optString("geminiModel", "gemini-3.5-flash-lite"), cfg.optString("claudeKey"), cfg.optString("claudeModel", "claude-sonnet-5-5"))
                ?: items.take(5).joinToString("\n- ", "${plat.name} Updates:\n- ")
            bridge.logFromBg(summary, "vichi"); bridge.speakFromBg("${plat.name} کے نوٹیفیکیشنز اور میسجز اسکرین پر دکھا دیے ہیں۔")
            SocialSkillCache.recordUsage(ctx, plat.name, "notifications"); return true
        }

        // 2. Account Switcher
        if (l.contains("account") || l.contains("switch")) {
            smartTap(ctx, pkg, "profile", listOf("Profile", "You", "Account"), a11y, cfg) || a11y.clickAt(w * 0.88f, h * 0.94f)
            Thread.sleep(1100)
            a11y.clickByText("Switch") || a11y.clickAt(w * 0.24f, h * 0.08f)
            bridge.speakFromBg("${plat.name} اکاؤنٹ سوئچر کھول دیا ہے۔"); return true
        }

        // 3. Quick Social Actions (Like, Follow, Save/Bookmark)
        if (Regex("\\b(like|pasand)\\b").containsMatchIn(l)) { smartTap(ctx, pkg, "like", listOf("Like"), a11y, cfg); bridge.speakFromBg("لائک کر دیا ہے۔"); return true }
        if (Regex("\\b(follow|subscribe)\\b").containsMatchIn(l)) { smartTap(ctx, pkg, "follow", listOf("Follow", "Subscribe"), a11y, cfg); bridge.speakFromBg("فالو کر دیا ہے۔"); return true }
        if (Regex("\\b(save|bookmark)\\b").containsMatchIn(l)) { smartTap(ctx, pkg, "save", listOf("Save", "Bookmark", "Add to Favorites"), a11y, cfg); bridge.speakFromBg("محفوظ کر لیا ہے۔"); return true }

        // 4. Safe Comment / Post / Reply (ALWAYS confirm via Bubble HAAN/NA)
        val postM = Regex("(?i)(?:comment|reply|post|tweet|likho|bhejo)\\s*(?:karo|kro|:)?\\s*(.+)").find(goal)
        if (Regex("\\b(comment|reply|post|tweet)\\b").containsMatchIn(l) && postM != null) {
            val txt = postM.groupValues[1].trim()
            smartTap(ctx, pkg, "comment", listOf("Comment", "Reply", "Create", "Post"), a11y, cfg)
            Thread.sleep(1000)
            if (a11y.typeText(txt, "", false)) {
                val btn = if (plat.name in listOf("Telegram", "Instagram")) "Send" else if (plat.name == "X") "Reply" else "Post"
                runner.awaitConfirmAndClick("${plat.name} پر '$txt' پوسٹ کر دوں؟ ببل پر ہاں یا نا دبائیں۔", btn)
                return true
            }
        }

        // 5. Search & Browse / Show Results
        if (Regex("(search|dhoondo|dhundo|dikhao|find|trending)").containsMatchIn(l)) {
            val q = goal.replace(Regex("(?i)\\b(${plat.name}|insta|fb|twitter|par|pe|mein|me|search|dhoondo|dhundo|dikhao|find|karo|kro)\\b"), " ").replace(Regex("\\s+"), " ").trim()
            if (!smartTap(ctx, pkg, "search", listOf("Search and explore", "Search", "Explore"), a11y, cfg)) {
                a11y.clickAt(w * 0.30f, h * 0.94f)
            }
            Thread.sleep(900)
            if (q.isNotBlank()) { a11y.clickByText("Search"); Thread.sleep(400); a11y.typeText(q, "Search", true); Thread.sleep(2200) }
            val items = extractTexts(a11y.dumpScreenTree()).take(6)
            if (items.isNotEmpty()) bridge.logFromBg("${plat.name} Results:\n" + items.joinToString("\n- ", "- "), "vichi")
            SocialSkillCache.recordUsage(ctx, plat.name, "search")
            bridge.speakFromBg("${plat.name} پر نتائج سامنے ہیں۔"); return true
        }

        // 6. Reels / Feed Smart Scroll (duration-aware)
        if (Regex("(reel|feed|scroll|chalao|video|spotlight|for you)").containsMatchIn(l)) {
            if (plat.name == "Instagram" || plat.name == "Facebook") { smartTap(ctx, pkg, "reels", listOf("Reels", "Video"), a11y, cfg); Thread.sleep(1500) }
            val sec = (Regex("(\\d+)\\s*(?:sec|s\\b)").find(l)?.groupValues?.get(1)?.toIntOrNull() ?: 13).coerceIn(4, 40)
            for (i in 1..6) {
                for (s in 1..sec) { if (!runner.active()) return true; Thread.sleep(1000) }
                a11y.scroll("down"); Thread.sleep(800)
            }
            SocialSkillCache.recordUsage(ctx, plat.name, "scroll")
            bridge.speakFromBg("${plat.name} فیڈ مکمل ہو گیا۔"); return true
        }

        // Fallback to AI Loop with Platform Playbook + Self-Learning
        return false
    }
}

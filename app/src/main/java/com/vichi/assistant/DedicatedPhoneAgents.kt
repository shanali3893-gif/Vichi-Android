package com.vichi.assistant

object DedicatedPhoneAgents {

    fun tryRun(goal: String, runner: AccessibilityAgentRunner, a11y: VichiAccessibilityService, bridge: VichiBridge): Boolean {
        val l = goal.lowercase().trim()
        if (Regex("(instagram|insta|reels|shorts|tiktok).*(scroll|chalao|dikhao|next|swipe)|scroll.*(reel|short|video)", RegexOption.IGNORE_CASE).containsMatchIn(l)) {
            runReels(l, runner, a11y, bridge); return true
        }
        if (l.contains("whatsapp") && Regex("(msg|message|bhej|likh|send|chat)", RegexOption.IGNORE_CASE).containsMatchIn(l)) {
            return runWhatsApp(goal, runner, a11y, bridge)
        }
        return false
    }

    private fun waitForApp(pkgPart: String, a11y: VichiAccessibilityService, maxMs: Long = 5500L) {
        val end = System.currentTimeMillis() + maxMs
        while (System.currentTimeMillis() < end) {
            val dump = a11y.dumpScreenTree()
            if (dump.contains(pkgPart, ignoreCase = true) && dump.length > 180) { Thread.sleep(600); return }
            Thread.sleep(450)
        }
    }

    private fun runReels(l: String, runner: AccessibilityAgentRunner, a11y: VichiAccessibilityService, bridge: VichiBridge) {
        val pkg = when {
            l.contains("youtube") || l.contains("shorts") -> "com.google.android.youtube"
            l.contains("tiktok") -> "com.zhiliaoapp.musically"
            else -> "com.instagram.android"
        }
        val tab = if (pkg.contains("youtube")) "Shorts" else "Reels"
        val secMatch = Regex("(\\d+)\\s*(?:sec|second|s\\b)", RegexOption.IGNORE_CASE).find(l)
        val watchSec = (secMatch?.groupValues?.get(1)?.toIntOrNull() ?: 14).coerceIn(4, 45)
        bridge.logFromBg("Reels Agent: $tab khol kar har reel ($watchSec s) ke baad scroll karega.", "warn")
        bridge.openApp(pkg, tab)
        waitForApp(pkg.substringAfterLast('.'), a11y, 6000L)
        if (!runner.active()) return
        if (!pkg.contains("musically")) {
            if (!a11y.clickByText(tab) && pkg.contains("instagram")) {
                val dm = a11y.resources.displayMetrics
                a11y.clickAt(dm.widthPixels * 0.70f, dm.heightPixels * 0.94f)
            }
            Thread.sleep(1600)
        }
        for (i in 1..6) {
            for (s in 1..watchSec) {
                if (!runner.active()) return
                Thread.sleep(1000)
                val dump = a11y.dumpScreenTree()
                if (dump.contains("Watch again", true) || dump.contains("Replay", true)) break
            }
            if (!runner.active()) break
            bridge.logFromBg("Reel $i poori -> agla reel...")
            a11y.scroll("down")
            Thread.sleep(900)
        }
        bridge.speakFromBg("ریلز اسکرول مکمل ہو گیا۔")
    }

    private fun parseWhatsApp(goal: String): Pair<String, String>? {
        var s = goal.trim()
        s = s.replace(Regex("(?i)^.*?(whatsapp|واٹس ایپ)\\s*"), "")
        s = s.replace(Regex("(?i)^(?:ab|hai|phone|open|launch|kholo|khol|krke|karke|kar\\s*ke|par|pe|mein|me|aur|\\s)+"), "")
        val msgSplit = Regex("(?i)\\b(?:msg|message)\\s*(?:bhejo|send\\s*k[ae]?ro|k[ae]?ro|likho|likh\\s*do|bhej\\s*do)?\\s*(?:ke|ki|:)?\\s*").split(s, 2)
        if (msgSplit.size == 2) {
            val left = msgSplit[0].trim(); val afterMsg = msgSplit[1].trim()
            val contact = left.split(Regex("(?i)\\s+(?:ki\\s+chat|ko|ka|par|pe|se)\\b"), 2)[0]
                .replace(Regex("(?i)\\b(ab|hai|phone|khol|kholo|open|use|usay|unko|krke|karke|kar|ki|ko)\\b"), " ").replace(Regex("\\s+"), " ").trim()
            val msgRaw = if (afterMsg.isNotBlank()) afterMsg else left.split(Regex("(?i)\\s+ko\\s+"), 2).getOrNull(1)?.trim() ?: ""
            val msg = msgRaw.trim('"', '\'', '\u201C', '\u201D', ' ')
            if (contact.isNotBlank() && msg.isNotBlank()) return contact to msg
        }
        return null
    }

    private fun runWhatsApp(goal: String, runner: AccessibilityAgentRunner, a11y: VichiAccessibilityService, bridge: VichiBridge): Boolean {
        val parsed = parseWhatsApp(goal) ?: return false
        val (contact, msg) = parsed
        bridge.logFromBg("WhatsApp Agent: '$contact' dhoondh raha hoon...", "warn")
        bridge.openApp("com.whatsapp", "WhatsApp")
        VichiAgentHelper.waitIfAppLocked(a11y, bridge)
        waitForApp("whatsapp", a11y, 5500L)
        if (!runner.active()) return true
        if (!a11y.dumpScreenTree().contains("com.whatsapp", true)) { bridge.logFromBg("WhatsApp lock/background mein hai — typing rok di.", "warn"); return false }

        var opened = a11y.clickByText(contact)
        if (!opened) {
            var srch = a11y.clickByText("Ask Meta AI or Search") || a11y.clickByText("Search")
            if (!srch) {
                a11y.runGlobal("back"); Thread.sleep(700); a11y.clickByText("Chats"); Thread.sleep(600)
                opened = a11y.clickByText(contact)
                if (!opened) srch = a11y.clickByText("Ask Meta AI or Search") || a11y.clickByText("Search")
            }
            if (!srch) {
                val dm = a11y.resources.displayMetrics
                srch = a11y.clickAt(dm.widthPixels * 0.82f, dm.heightPixels * 0.08f)
            }
            Thread.sleep(900)
            a11y.typeText(contact, "")
            Thread.sleep(1500)
            if (!opened) opened = a11y.clickByText(contact)
        }
        Thread.sleep(1400)
        if (!runner.active()) return true

        if (!a11y.dumpScreenTree().contains("com.whatsapp", true)) { bridge.logFromBg("WhatsApp foreground nahi raha — typing cancelled.", "warn"); return false }
        if (!a11y.typeText(msg, "Message")) {
            bridge.logFromBg("Chat box nahi mila - AI Playbook fallback chal raha hai...", "warn")
            return false
        }
        Thread.sleep(700)
        runner.awaitConfirmAndClick("$contact کو '$msg' بھیج دوں؟ ببل پر ہاں یا نا دبائیں۔", "Send")
        return true
    }
}

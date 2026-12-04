package com.vichi.assistant

object DedicatedPhoneAgents {

    fun tryRun(goal: String, runner: AccessibilityAgentRunner, a11y: VichiAccessibilityService, bridge: VichiBridge): Boolean {
        val l = goal.lowercase().trim()
        if (Regex("(instagram|insta|reels|shorts|tiktok).*(scroll|chalao|dikhao|next|swipe)|scroll.*(reel|short|video)", RegexOption.IGNORE_CASE).containsMatchIn(l)) {
            runReels(l, runner, a11y, bridge)
            return true
        }
        if (l.contains("whatsapp") && Regex("(msg|message|bhej|likh|send|chat)", RegexOption.IGNORE_CASE).containsMatchIn(l)) {
            return runWhatsApp(goal, runner, a11y, bridge)
        }
        return false
    }

    private fun runReels(l: String, runner: AccessibilityAgentRunner, a11y: VichiAccessibilityService, bridge: VichiBridge) {
        val pkg = when {
            l.contains("youtube") || l.contains("shorts") -> "com.google.android.youtube"
            l.contains("tiktok") -> "com.zhiliaoapp.musically"
            else -> "com.instagram.android"
        }
        val tab = if (pkg.contains("youtube")) "Shorts" else "Reels"
        bridge.logFromBg("Reels Agent: $pkg khol raha hoon...", "warn")
        bridge.openApp(pkg, tab)
        Thread.sleep(2600)
        if (!runner.active()) return
        if (!pkg.contains("musically")) {
            a11y.clickByText(tab)
            Thread.sleep(1500)
        }
        for (i in 1..4) {
            if (!runner.active()) break
            bridge.logFromBg("Reels swipe $i/4...")
            a11y.scroll("down")
            Thread.sleep(3000)
        }
        bridge.speakFromBg("ریلز اسکرول مکمل ہو گیا۔")
    }

    private fun parseWhatsApp(goal: String): Pair<String, String>? {
        var s = goal.trim()
        s = s.replace(Regex("(?i)^.*?(whatsapp|واٹس ایپ)\\s*"), "")
        s = s.replace(Regex("(?i)^(open|launch|kholo|khol|krke|karke|kar\\s*ke|par|pe|mein|me|aur|\\s)+"), "")
        val msgSplit = Regex("(?i)\\b(?:msg|message)\\s*(?:bhejo|send\\s*k[ae]?ro|k[ae]?ro|likho|likh\\s*do|bhej\\s*do)?\\s*(?:ke|ki|:)?\\s*").split(s, 2)
        if (msgSplit.size == 2) {
            val left = msgSplit[0].trim()
            val afterMsg = msgSplit[1].trim()
            val contact = left.split(Regex("(?i)\\s+(?:ki\\s+chat|ko|ka|par|pe|se)\\b"), 2)[0]
                .replace(Regex("(?i)\\b(khol|kholo|open|use|usay|unko|krke|karke)\\b"), "").trim()
            val msg = if (afterMsg.isNotBlank()) afterMsg else {
                val koParts = left.split(Regex("(?i)\\s+ko\\s+"), 2)
                if (koParts.size == 2) koParts[1].trim() else ""
            }
            if (contact.isNotBlank() && msg.isNotBlank()) return contact to msg
        }
        return null
    }

    private fun runWhatsApp(goal: String, runner: AccessibilityAgentRunner, a11y: VichiAccessibilityService, bridge: VichiBridge): Boolean {
        val parsed = parseWhatsApp(goal) ?: return false
        val (contact, msg) = parsed
        bridge.logFromBg("WhatsApp Agent: '$contact' ko '$msg'", "warn")
        bridge.openApp("com.whatsapp", "WhatsApp")
        Thread.sleep(2400)
        if (!runner.active()) return true

        var opened = a11y.clickByText(contact)
        if (!opened) {
            if (!a11y.clickByText("Search")) a11y.clickByText("Ask Meta AI or Search")
            Thread.sleep(900)
            a11y.typeText(contact, "Search")
            Thread.sleep(1400)
            opened = a11y.clickByText(contact)
        }
        Thread.sleep(1400)
        if (!runner.active()) return true

        if (!a11y.typeText(msg, "Message")) {
            bridge.logFromBg("Chat box nahi mila ($contact). AI Agent try kar raha hoon...", "warn")
            return false
        }
        Thread.sleep(700)
        runner.awaitConfirmAndClick("$contact کو '$msg' بھیج دوں؟ ببل پر ہاں یا نا دبائیں۔", "Send")
        return true
    }
}

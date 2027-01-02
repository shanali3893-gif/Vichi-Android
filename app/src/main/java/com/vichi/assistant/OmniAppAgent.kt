package com.vichi.assistant

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONObject

object OmniAppAgent {

    private fun waitPkg(part: String, a11y: VichiAccessibilityService, maxMs: Long = 4500L) { VichiAgentHelper.emitStep(part, "open", "Opening $part..."); VichiAgentHelper.waitApp(a11y, part, maxMs) }

    fun tryRun(goal: String, cfg: JSONObject, runner: AccessibilityAgentRunner, a11y: VichiAccessibilityService, bridge: VichiBridge, ctx: Context): Boolean {
        val l = goal.lowercase().trim()

        // 1. Quick Settings & Hardware Toggles
        val tiles = mapOf(
            "location" to listOf("Location"), "gps" to listOf("Location"),
            "bluetooth" to listOf("Bluetooth"), "hotspot" to listOf("Hotspot", "Mobile hotspot"),
            "airplane" to listOf("Airplane mode", "Flight mode"), "auto rotate" to listOf("Auto-rotate"),
            "dnd" to listOf("Do Not Disturb"), "do not disturb" to listOf("Do Not Disturb"),
            "eye comfort" to listOf("Eye comfort", "Night Light"), "screen record" to listOf("Screen record", "Screen recorder"),
            "screen cast" to listOf("Cast", "Screencast"), "quick share" to listOf("Quick Share", "Nearby Share")
        )
        if (l.contains("key bar") || l.contains("quick setting") || l.contains("quick bar")) { DeviceQuickController.readQuickBar(bridge); return true }
        if (l.contains("flashlight") || l.contains("torch")) { DeviceQuickController.toggleQuickTile(listOf("Flashlight", "Torch"), bridge); return true }
        if (l.contains("mic access") || l.contains("camera access") || l.contains("device control")) {
            val k = if (l.contains("mic")) "Mic access" else if (l.contains("camera")) "Camera access" else "Device control"
            DeviceQuickController.toggleQuickTile(listOf(k), bridge); return true
        }
        if (l.contains("screenshot") || l.contains("screen shot")) { DeviceQuickController.takeScreenshot(bridge); return true }
        for ((k, names) in tiles) {
            if (l.contains(k) && Regex("(on|off|band|chalu|toggle|karo|kro)").containsMatchIn(l)) {
                val wantOn = if (Regex("\\b(on|chalu)\\b").containsMatchIn(l)) true else if (Regex("\\b(off|band)\\b").containsMatchIn(l)) false else null
                DeviceQuickController.toggleQuickTile(names, bridge, wantOn); return true
            }
        }
        if (l.contains("developer option") || l.contains("gaming setting")) { DeviceQuickController.openDevOptions(ctx, bridge); return true }
        if (l.contains("battery") && Regex("(optimize|faltu|background|drain|usage)").containsMatchIn(l)) {
            DeviceQuickController.openBatterySettings(ctx, bridge); Thread.sleep(1600)
            val dump = a11y.dumpScreenTree()
            val apps = try { val ns = JSONObject(dump).optJSONArray("nodes"); (0 until (ns?.length() ?: 0)).mapNotNull { ns?.optJSONObject(it)?.optString("text")?.trim() }.filter { it.length in 3..30 && !it.contains("battery", true) }.distinct().take(6) } catch (_: Exception) { emptyList() }
            if (apps.isNotEmpty()) bridge.logFromBg("Battery Screen Apps: " + apps.joinToString(", "), "vichi")
            return if (Regex("(optimize|restrict|band|stop)").containsMatchIn(l)) false else true
        }

        // 2. Simosa / My Zong Daily MB Claim & Streak
        if (l.contains("simosa") || (l.contains("zong") && Regex("(mb|claim|streak|step|bundle|balance)").containsMatchIn(l))) {
            val isSim = l.contains("simosa"); val appPkg = if (isSim) "com.jazz.jazzworld" else "my zong"; val appName = if (isSim) "Simosa" else "My Zong"
            bridge.logFromBg("$appName Agent: MB claim/check shuru...", "warn")
            if (!JSONObject(bridge.openApp(appPkg, appName)).optBoolean("ok", false)) { if (!JSONObject(bridge.openApp(appName.lowercase(), appName)).optBoolean("ok", false)) { bridge.speakFromBg("$appName انسٹال نہیں ملا۔"); return true } }
            waitPkg(if (isSim) "jazzworld" else "zong", a11y, 5000L); if (!runner.active()) return true
            if (l.contains("step")) { a11y.clickByText("Step Counter"); return true }
            if (l.contains("streak") || l.contains("claim") || l.contains("mb")) {
                var claimedAny = false
                if (a11y.clickByText("Daily Rewards") || a11y.clickByText("Claim it Now") || a11y.clickByText("Free MBs")) {
                    Thread.sleep(1300)
                    a11y.clickByText("Claim it Now") || a11y.clickByText("50 MB") || a11y.clickByText("100 MB") || a11y.clickByText("25 MB") || a11y.clickByText("120 MB")
                    Thread.sleep(1200)
                    if (a11y.clickByText("CLAIM NOW") || a11y.clickByText("Claim Now") || a11y.clickByText("Collect")) { claimedAny = true; Thread.sleep(1100); a11y.clickByText("CLOSE") || a11y.clickByText("Close") }
                }
                if (isSim) {
                    Thread.sleep(700)
                    if (a11y.clickByText("Daily Check-In") || a11y.clickByText("Check-In")) {
                        Thread.sleep(1200)
                        val dm = a11y.resources.displayMetrics
                        if (a11y.clickByText("CHECK-IN") || a11y.clickByText("Check-In") || a11y.clickAt(dm.widthPixels * 0.50f, dm.heightPixels * 0.44f)) { claimedAny = true; Thread.sleep(1100) }
                    }
                    if (claimedAny) {
                        a11y.runGlobal("home")
                        bridge.speakFromBg("سموسا کے فری ایم بی کلیم اور ڈیلی چیک ان مکمل کر کے ایپ بند کر دی ہے۔")
                        return true
                    }
                }
                if (VichiNotifBrainService.lastOtp.isNotBlank() && VichiNotifBrainService.lastOtpSource.contains("simosa", true)) {
                    a11y.typeText(VichiNotifBrainService.lastOtp, "", false)
                }
                if (!claimedAny) return false
                bridge.speakFromBg("$appName کلیم مکمل ہو گیا۔")
            }
            return true
        }

        // 3. Gmail / Email OTP & Spam Cleaner
        if (l.contains("gmail") || l.contains("email")) {
            bridge.openApp("com.google.android.gm", "Gmail"); waitPkg("gm", a11y, 4500L)
            if (l.contains("report spam") || l.contains("spam kar")) { runner.awaitConfirmAndClick("کیا اس ای میل کو سپیم رپورٹ کر دوں؟ ببل پر ہاں یا نا دبائیں۔", "Report spam"); return true }
            if (l.contains("spam") || l.contains("delete") || l.contains("fazol") || l.contains("clean")) {
                a11y.clickByText("Search in mail") || a11y.clickByText("Search")
                Thread.sleep(600); a11y.typeText("unsubscribe", "Search", true); Thread.sleep(1800)
                bridge.logFromBg("Promotional/fazol emails dhoondh li hain.", "vichi")
                runner.awaitConfirmAndClick("کیا میں فضول ای میلز کو منتخب کر کے ڈیلیٹ کر دوں؟ ببل پر ہاں یا نا دبائیں۔", "Delete")
            } else if (l.contains("account") || l.contains("sab")) {
                val dm = a11y.resources.displayMetrics; a11y.clickAt(dm.widthPixels * 0.90f, dm.heightPixels * 0.065f)
                Thread.sleep(900); bridge.speakFromBg("جی میل اکاؤنٹ سوئچر کھول دیا ہے، سب اکاؤنٹس دیکھ لیں۔")
            } else if (l.contains("otp") || l.contains("code") || l.contains("login")) {
                var otp = VichiNotifBrainService.lastOtp
                if (otp.isBlank()) {
                    a11y.clickByText("Search in mail") || a11y.clickByText("Search"); Thread.sleep(600)
                    a11y.typeText("verification code", "Search", true); Thread.sleep(1900)
                    val m = Regex("(?i)(?:code|otp|pin)[^\\d]{0,16}(\\d{4,8})").find(a11y.dumpScreenTree())
                    otp = m?.groupValues?.get(1) ?: ""
                    if (otp.isNotBlank()) { VichiNotifBrainService.lastOtp = otp; VichiNotifBrainService.lastOtpSource = "Gmail" }
                }
                if (otp.isNotBlank()) { bridge.logFromBg("Gmail OTP Ready: $otp", "vichi"); bridge.speakFromBg("جی میل سے او ٹی پی کوڈ $otp مل گیا ہے۔") }
                else { bridge.speakFromBg("جی میل میں نیا کوڈ نہیں ملا، اے آئی سے کوشش کر رہا ہوں۔"); return false }
            } else {
                val otp = VichiNotifBrainService.lastOtp
                bridge.speakFromBg(if (otp.isNotBlank()) "آخری او ٹی پی کوڈ $otp ہے۔" else "جی میل کھول دیا ہے۔")
            }
            return true
        }

        // 4. Google Drive & Docs
        if (l.contains("drive") || l.contains("docs") || l.contains("manga") || l.contains("document")) {
            val isDocs = l.contains("docs") || l.contains("manga") || l.contains("novel")
            val pkg = if (isDocs) "com.google.android.apps.docs.editors.docs" else "com.google.android.apps.docs"
            bridge.openApp(pkg, if (isDocs) "Docs" else "Drive"); waitPkg("docs", a11y, 4500L)
            val q = goal.replace(Regex("(?i)\\b(google|drive|docs|mein|me|kholo|dikhao|search|file|folder|open|karo|kro)\\b"), " ").trim()
            if (q.isNotBlank() && !l.contains("storage")) {
                a11y.clickByText("Search") ; Thread.sleep(600); a11y.typeText(q, "Search", true)
            }
            bridge.speakFromBg(if (isDocs) "گوگل ڈاکس کھول دیا ہے۔" else "گوگل ڈرائیو کھول دیا ہے۔")
            return true
        }

        // 5. Camera Modes & Settings
        if (l.contains("camera") && Regex("(night|slow|portrait|pro|qr|time lapse|video|shutter|120fps|setting|photo)").containsMatchIn(l)) {
            bridge.openApp("camera", "Camera"); Thread.sleep(1800)
            if (l.contains("setting") || l.contains("shutter") || l.contains("120fps")) {
                val dm = a11y.resources.displayMetrics; a11y.clickAt(dm.widthPixels * 0.94f, dm.heightPixels * 0.06f)
                Thread.sleep(900); if (l.contains("shutter")) a11y.clickByText("Shutter sound")
            } else {
                listOf("Portrait", "Pro", "Photo", "Video", "Slow motion", "Night pro", "QR Code", "Time lapse").firstOrNull { l.contains(it.lowercase()) }?.let { m ->
                    if (!a11y.clickByText(m)) { a11y.clickByText("More"); Thread.sleep(700); a11y.clickByText(m) }
                }
            }
            bridge.speakFromBg("کیمرہ موڈ سیٹ کر دیا ہے۔"); return true
        }

        // 6. Sound Recorder, ChatGPT, Play Store, YouTube Music, Maps
        if (l.contains("sound recorder") || l.contains("audio record") || l.contains("recording")) {
            bridge.openApp("recorder", "Recorder"); Thread.sleep(1400)
            if (l.contains("start") || l.contains("shuru")) { val dm = a11y.resources.displayMetrics; a11y.clickAt(dm.widthPixels * 0.48f, dm.heightPixels * 0.86f) }
            bridge.speakFromBg("ساؤنڈ ریکارڈر کھول دیا ہے۔"); return true
        }
        if (l.contains("chatgpt")) {
            bridge.openApp("com.openai.chatgpt", "ChatGPT"); waitPkg("chatgpt", a11y, 4500L)
            val q = goal.replace(Regex("(?i)\\b(chatgpt|se|ko|par|open|kholo|poochho|pucho|edit|karwao)\\b"), " ").trim()
            if (l.contains("photo") || l.contains("image") || l.contains("edit")) { val dm = a11y.resources.displayMetrics; a11y.clickAt(dm.widthPixels * 0.08f, dm.heightPixels * 0.90f); Thread.sleep(700); a11y.clickByText("Photos") }
            if (q.length > 3) { a11y.clickByText("Ask ChatGPT"); Thread.sleep(500); a11y.typeText(q, "Ask ChatGPT", true) }
            bridge.speakFromBg("چیٹ جی پی ٹی کھول دیا ہے۔"); return true
        }
        if (l.contains("play store") || l.contains("playstore")) {
            bridge.openApp("com.android.vending", "Play Store"); waitPkg("vending", a11y, 4500L)
            val q = goal.replace(Regex("(?i)\\b(play\\s*store|playstore|par|pe|search|install|update|karo|kro|app)\\b"), " ").trim()
            if (q.isNotBlank()) { a11y.clickByText("Search apps"); Thread.sleep(600); if (!a11y.typeText(q, "Search", true)) return false; Thread.sleep(1600) }
            if (l.contains("install")) runner.awaitConfirmAndClick("کیا میں '$q' انسٹال کر دوں؟ ببل پر ہاں یا نا دبائیں۔", "Install")
            else bridge.speakFromBg("پلے سٹور پر سرچ کر دیا ہے۔")
            return true
        }
        if (l.contains("youtube music") || l.contains("yt music")) {
            bridge.openApp("com.google.android.apps.youtube.music", "YT Music"); waitPkg("music", a11y, 4500L)
            listOf("Energize", "Relax", "Feel good", "Party", "Workout").firstOrNull { l.contains(it.lowercase()) }?.let { a11y.clickByText(it) }
            bridge.speakFromBg("یوٹیوب میوزک کھول دیا ہے۔"); return true
        }
        if (l.contains("map") || l.contains("direction") || l.contains("rasta")) {
            val dest = goal.replace(Regex("(?i)\\b(google|maps?|direction|directions|rasta|dikhao|batao|ka|ki|ke|to|par)\\b"), " ").trim()
            if (dest.isNotBlank()) {
                val i = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${Uri.encode(dest)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { ctx.startActivity(i) } catch (_: Exception) { bridge.openMap(dest) }
                bridge.speakFromBg("$dest کا راستہ گوگل میپس پر لگا دیا ہے۔"); return true
            }
        }
        if (l.contains("user change") || l.contains("switch user")) { DeviceQuickController.toggleQuickTile(listOf("User", "Guest", "Multiple users"), bridge); return true }
        if (l.contains("etransit") || l.contains("t-cash") || l.contains("bus route")) {
            bridge.openApp("etransit", "eTransit Punjab"); waitPkg("transit", a11y, 4500L)
            if (l.contains("route")) a11y.clickByText("Routes") else if (l.contains("journey")) a11y.clickByText("Plan Journey")
            bridge.speakFromBg("ای ٹرانزٹ پنجاب کھول دیا ہے۔"); return true
        }
        if (l.contains("stopwatch") || l.contains("bedtime") || (l.contains("clock") && l.contains("timer"))) {
            bridge.openApp("clock", "Clock"); Thread.sleep(1200)
            listOf("Stopwatch", "Bedtime", "Timers", "Alarms").firstOrNull { l.contains(it.lowercase().dropLast(1)) }?.let { a11y.clickByText(it) }
            if (l.contains("start")) { Thread.sleep(500); a11y.clickByText("Start") }
            bridge.speakFromBg("کلاک ٹیب کھول دیا ہے۔"); return true
        }
        if (l.contains("contact") && Regex("(create|new|add|dhoondo|search)").containsMatchIn(l)) {
            bridge.openApp("contacts", "Contacts"); Thread.sleep(1200)
            if (l.contains("create") || l.contains("new") || l.contains("add")) a11y.clickByText("Create new contact")
            else {
                val q = goal.replace(Regex("(?i)\\b(contacts?|mein|me|search|dhoondo|find)\\b"), " ").trim()
                if (q.isNotBlank()) { a11y.clickByText("Search contacts"); Thread.sleep(500); a11y.typeText(q, "Search", true) }
            }
            bridge.speakFromBg("کانٹیکٹس کھول دیے ہیں۔"); return true
        }
        if (l.contains("file manager") || l.contains("storage folder")) {
            bridge.openApp("file manager", "File Manager"); Thread.sleep(1200)
            val q = goal.replace(Regex("(?i)\\b(file\\s*manager|storage|folder|mein|me|kholo|search|dikhao)\\b"), " ").trim()
            if (q.isNotBlank()) { a11y.clickByText(q) || a11y.clickByText("Search") }
            bridge.speakFromBg("فائل مینیجر کھول دیا ہے۔"); return true
        }
        return false
    }
}

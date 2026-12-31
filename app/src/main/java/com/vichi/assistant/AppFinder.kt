package com.vichi.assistant

import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject

object AppFinder {

    data class Hit(val label: String, val pkg: String, val score: Int)

    private val FILLER = setOf(
        "open", "launch", "start", "kholo", "kholna", "khol", "kholein", "kholiye", "chalao", "chalana", "chala",
        "karo", "kar", "kardo", "do", "de", "ko", "ka", "ki", "ke", "mera", "meri", "mere", "app", "please", "plz",
        "کھولو", "کھولیں", "کھول", "چلاؤ", "کو", "کا", "کی", "کے", "میرا", "میری", "کرو"
    )

    private fun norm(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }

    private val ALIAS: Map<String, String> = run {
        val m = HashMap<String, String>()
        fun a(label: String, vararg keys: String) { for (k in keys) m[norm(k)] = norm(label) }
        a("whatsapp", "watsapp", "whatsap", "whatsup", "wp", "واٹس ایپ", "واٹس اپ", "واٹساپ", "وہاٹس ایپ")
        a("instagram", "insta", "instagrm", "انسٹاگرام", "انسٹا", "انسٹاگرم")
        a("facebook", "fb", "فیس بک", "فیسبک", "فیس بوک")
        a("youtube", "yt", "you tube", "یوٹیوب", "یوٹوب")
        a("chrome", "browser", "کروم", "براؤزر")
        a("telegram", "ٹیلیگرام", "ٹیلگرام")
        a("tiktok", "ٹک ٹاک")
        a("snapchat", "snap", "سنیپ چیٹ")
        a("gmail", "mail", "email", "جی میل", "جیمیل")
        a("maps", "map", "نقشہ", "گوگل میپس")
        a("play store", "store", "playstore", "پلے سٹور")
        a("jazzcash", "jazz cash", "جیز کیش")
        a("easypaisa", "easy paisa", "ایزی پیسہ")
        a("contacts", "contact", "رابطے", "کانٹیکٹس")
        a("clock", "alarm", "گھڑی")
        a("files", "file manager", "فائلز")
        a("photos", "gallery", "تصاویر")
        a("music", "گانے", "میوزک")
        a("simosa", "samosa", "simusa", "semosa", "samosaa", "simossa", "سموسا")
        a("my zong", "zong", "myzong", "زونگ")
        a("cloudstream", "cloud stream", "cluad stream", "claude stream", "claudstream", "class team", "club stream", "cloud steam", "cloudstrim")
        m
    }

    private fun lev(a: String, b: String): Int {
        if (a == b) return 0
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val tmp = dp[j]
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + (if (a[i - 1] == b[j - 1]) 0 else 1))
                prev = tmp
            }
        }
        return dp[b.length]
    }

    private fun score(q: String, label: String, pkg: String): Int {
        val l = norm(label)
        if (l.isEmpty() || q.isEmpty()) return 0
        if (l == q) return 100
        if (q.length >= 3 && l.startsWith(q)) return 80
        if (q.length >= 3 && l.contains(q)) return 65
        if (l.length >= 4 && q.contains(l)) return 55
        if (q.length >= 4 && pkg.lowercase().replace(".", "").contains(q)) return 45
        if (q.length >= 4) {
            val d = lev(q, l)
            if (d <= (if (q.length >= 7) 2 else 1)) return 50 - d * 3
        }
        return 0
    }

    fun search(ctx: Context, query: String, limit: Int): List<Hit> {
        val pm = ctx.packageManager
        val toks = Regex("[^\\p{L}\\p{M}\\p{N}]+").split(query.lowercase()).filter { it.isNotBlank() && it !in FILLER }
        if (toks.isEmpty()) return emptyList()
        val cands = LinkedHashSet<String>()
        cands.add(norm(toks.joinToString("")))
        for (t in toks) if (t.length >= 2) cands.add(norm(t))
        val mapped = cands.map { ALIAS[it] ?: it }
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val out = ArrayList<Hit>()
        for (ri in pm.queryIntentActivities(main, 0)) {
            val pkg = ri.activityInfo.packageName
            if (pkg == ctx.packageName) continue
            val label = ri.loadLabel(pm).toString()
            var best = 0
            mapped.forEachIndexed { idx, c ->
                val s = score(c, label, pkg) - (if (idx == 0) 0 else 5)
                if (s > best) best = s
            }
            if (best >= 58) out.add(Hit(label, pkg, best))
        }
        return out.sortedWith(compareByDescending<Hit> { it.score }.thenBy { it.label.length }).take(limit)
    }

    fun launchIntent(ctx: Context, query: String, name: String): Intent? {
        val pm = ctx.packageManager
        if (query.contains('.')) {
            val direct = pm.getLaunchIntentForPackage(query.trim())
            if (direct != null) return direct
        }
        var hits = search(ctx, query, 3)
        if (hits.isEmpty() && name.isNotBlank() && name != query) hits = search(ctx, name, 3)
        val top = hits.firstOrNull() ?: return null
        return pm.getLaunchIntentForPackage(top.pkg)
    }

    @Suppress("DEPRECATION")
    fun listGames(ctx: Context): String {
        val pm = ctx.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val seen = HashSet<String>(); val arr = JSONArray()
        val rx = Regex("(pubg|bgmi|free\\s*fire|ludo|clash|cod|call of duty|minecraft|roblox|subway|candy|temple|efootball|fifa|carrom|8 ball|pool|chess|cricket|gta|asphalt|mobile legends|brawl|among us|game)", RegexOption.IGNORE_CASE)
        for (ri in pm.queryIntentActivities(main, 0)) {
            val ai = ri.activityInfo.applicationInfo ?: continue
            val pkg = ri.activityInfo.packageName
            if (!seen.add(pkg) || pkg == ctx.packageName) continue
            val label = ri.loadLabel(pm).toString()
            val isGame = (android.os.Build.VERSION.SDK_INT >= 26 && ai.category == android.content.pm.ApplicationInfo.CATEGORY_GAME) ||
                ((ai.flags and android.content.pm.ApplicationInfo.FLAG_IS_GAME) != 0) || rx.containsMatchIn(label) || rx.containsMatchIn(pkg)
            if (isGame) arr.put(JSONObject().put("label", label).put("pkg", pkg))
        }
        return arr.toString()
    }

    fun pickBestSpeechCandidate(ctx: Context, candidates: List<String>?, fallback: String): String {
        if (candidates.isNullOrEmpty()) return fallback
        if (candidates.size == 1) return candidates[0]
        val vocab = setOf("cloudstream", "cloud stream", "simosa", "samosa", "whatsapp", "youtube", "gallery", "tasveer", "photo", "video", "reminder", "zong", "instagram", "history", "dhoondo", "dhundho", "holodesk", "holo desk", "applock", "app lock")
        var best = candidates[0]
        var bestScore = -1
        candidates.forEachIndexed { idx, raw ->
            val l = raw.lowercase()
            var sc = (candidates.size - idx) * 2
            for (v in vocab) if (l.contains(v)) sc += 25
            val hits = search(ctx, raw, 1)
            if (hits.isNotEmpty()) sc += hits[0].score / 3
            if (sc > bestScore) { bestScore = sc; best = raw }
        }
        return best
    }

    fun toJson(hits: List<Hit>): String {
        val arr = JSONArray()
        for (h in hits) arr.put(JSONObject().put("label", h.label).put("pkg", h.pkg).put("score", h.score))
        return arr.toString()
    }
}

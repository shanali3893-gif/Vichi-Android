package com.vichi.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

object VichiGovernor {
    enum class State { IDLE, LISTENING, SPEAKING, WAITING_UNLOCK, AGENT_RUNNING, GALLERY_SCAN, CONFIRMING }

    @Volatile private var curState = State.IDLE
    @Volatile private var curTaskId = ""
    @Volatile private var curOwner = ""
    @Volatile private var curGoal = ""
    @Volatile private var curExpiryMs = 0L

    private val callLog = HashMap<String, MutableList<Long>>()
    private val recentClaims = HashMap<String, Long>()
    @Volatile private var dedupedCount = 0

    @Synchronized
    fun claimOnce(key: String, ttlMs: Long = 3500L): Boolean {
        val norm = key.lowercase().replace(Regex("[^a-z0-9\u0600-\u06FF]+"), " ").trim().take(80)
        if (norm.isBlank()) return true
        val now = System.currentTimeMillis()
        recentClaims.entries.removeAll { it.value < now }
        if (recentClaims.containsKey(norm)) { dedupedCount++; return false }
        recentClaims[norm] = now + ttlMs
        return true
    }

    fun getVerifiedEvidence(ctx: Context, pkg: String): String {
        if (pkg.isBlank()) return ""
        val p = ctx.getSharedPreferences("vichi_evidence_board", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        return p.all.values.mapNotNull {
            try {
                val o = JSONObject(it as String)
                if (o.optString("pkg") == pkg && now - o.optLong("ts", 0L) < 86400_000L && o.optBoolean("ok"))
                    "${o.optString("act")}:${o.optString("txt")}" else null
            } catch (_: Exception) { null }
        }.take(4).joinToString(", ")
    }

    @Synchronized
    fun setState(s: State, detail: String = "") {
        curState = s
        MainActivity.activeInstance?.evalJs(
            "window.__onVichiState && window.__onVichiState(${JSONObject.quote(s.name)}, ${JSONObject.quote(detail.take(60))});"
        )
    }

    @Synchronized
    fun isBusyByOther(owner: String): Boolean {
        val now = System.currentTimeMillis()
        if (curTaskId.isBlank() || now >= curExpiryMs) return false
        return curOwner != owner
    }

    @Synchronized
    fun tryClaimTask(owner: String, goal: String, ttlMs: Long = 90_000L): String? {
        val now = System.currentTimeMillis()
        if (curTaskId.isNotBlank() && now < curExpiryMs && curOwner != owner) return null
        val id = "t_" + UUID.randomUUID().toString().take(8)
        curTaskId = id; curOwner = owner; curGoal = goal.take(80); curExpiryMs = now + ttlMs
        return id
    }

    @Synchronized
    fun releaseTask(taskId: String) {
        if (taskId.isNotBlank() && taskId == curTaskId) {
            curTaskId = ""; curOwner = ""; curGoal = ""; curExpiryMs = 0L
        }
    }

    @Synchronized
    fun forceReleaseAll() {
        curTaskId = ""; curOwner = ""; curGoal = ""; curExpiryMs = 0L
        setState(State.IDLE, "")
    }

    @Synchronized
    fun allowAiCall(lane: String): Boolean {
        val now = System.currentTimeMillis()
        val cut = now - 60_000L
        fun bucket(k: String) = callLog.getOrPut(k) { mutableListOf() }.apply { removeAll { it < cut } }
        val inter = bucket("INTERACTIVE")
        val gal = bucket("GALLERY")
        val hlp = bucket("AGENT_HELPER")
        val pdf = bucket("PDF_SUMMARY")
        val bg = bucket("BACKGROUND")
        val key = lane.uppercase()
        return when (key) {
            "BACKGROUND" -> { if (inter.size >= 14 || bg.size >= 4) false else { bg.add(now); true } }
            "GALLERY" -> { if (gal.size >= 10 || inter.size >= 20) false else { gal.add(now); true } }
            "AGENT_HELPER" -> { if (hlp.size >= 10 || inter.size >= 18) false else { hlp.add(now); true } }
            "PDF_SUMMARY" -> { if (pdf.size >= 6 || inter.size >= 20) false else { pdf.add(now); true } }
            else -> { if (inter.size >= 24) false else { inter.add(now); true } }
        }
    }

    private val BANNED_OPINIONS = listOf("probably", "i think", "maybe worked", "looks done", "should be fine", "assumed")
    @Volatile private var cascadeRejected = 0

    fun isEvidenceClean(pkg: String, text: String): Boolean {
        val ok = pkg.contains('.') && text.trim().length >= 3 && BANNED_OPINIONS.none { it in text.lowercase() }
        if (!ok) cascadeRejected++
        return ok
    }

    fun evaluateRuleHealth(conf: Double, verifyCnt: Int, failCnt: Int, ageDays: Long, ttlDays: Int): Pair<Double, String> {
        val decayed = (conf - ageDays * 0.008).coerceIn(0.05, 1.0)
        val failRatio = if (verifyCnt + failCnt == 0) 0.0 else failCnt.toDouble() / (verifyCnt + failCnt)
        val st = when { ageDays >= ttlDays && verifyCnt < 3 -> "PRUNED"; decayed < 0.35 || failRatio >= 0.45 -> "DEMOTED"; else -> "ACTIVE" }
        return decayed to st
    }

    fun recordEvidence(ctx: Context, pkg: String, action: String, verifiedText: String, ok: Boolean) {
        if (!isEvidenceClean(pkg, verifiedText)) return
        val p = ctx.getSharedPreferences("vichi_evidence_board", Context.MODE_PRIVATE)
        val rec = JSONObject().put("ts", System.currentTimeMillis()).put("pkg", pkg)
            .put("act", action).put("txt", verifiedText.take(60)).put("ok", ok).toString()
        p.edit().putString("${pkg}_${action}", rec).apply()
    }

    fun pruneStale(ctx: Context): String {
        val now = System.currentTimeMillis()
        var removed = 0
        val evP = ctx.getSharedPreferences("vichi_evidence_board", Context.MODE_PRIVATE)
        val evEd = evP.edit()
        for ((k, v) in evP.all) {
            val ts = try { JSONObject(v as String).optLong("ts", 0L) } catch (_: Exception) { 0L }
            if (ts == 0L || now - ts > 14 * 86400_000L) { evEd.remove(k); removed++ }
        }
        evEd.apply()
        val kbP = ctx.getSharedPreferences("vichi_learned_kb", Context.MODE_PRIVATE)
        val kbEd = kbP.edit()
        for ((k, v) in kbP.all) {
            val ts = (v as? String)?.substringBefore("|", "0")?.toLongOrNull() ?: 0L
            if (ts > 0 && now - ts > 7 * 86400_000L) { kbEd.remove(k); removed++ }
        }
        kbEd.apply()
        try {
            val f = File(ctx.filesDir, "vichi_evolution_log.md")
            if (f.exists()) {
                val lines = f.readLines()
                if (lines.size > 40) { f.writeText(lines.takeLast(40).joinToString("\n") + "\n"); removed += (lines.size - 40) }
            }
        } catch (_: Exception) {}
        return JSONObject().put("ok", true).put("pruned", removed).toString()
    }

    @Synchronized
    fun statusJson(ctx: Context): String {
        val now = System.currentTimeMillis(); val cut = now - 60_000L
        fun cnt(k: String) = callLog[k]?.count { it >= cut } ?: 0
        val evCnt = ctx.getSharedPreferences("vichi_evidence_board", Context.MODE_PRIVATE).all.size
        return JSONObject()
            .put("state", curState.name)
            .put("owner", curOwner.ifBlank { "none" })
            .put("goal", curGoal)
            .put("rpm_interactive", "${cnt("INTERACTIVE")}/24")
            .put("rpm_gallery", "${cnt("GALLERY")}/10")
            .put("rpm_helper", "${cnt("AGENT_HELPER")}/10")
            .put("rpm_background", "${cnt("BACKGROUND")}/4")
            .put("deduped_count", dedupedCount)
            .put("cascade_blocked", cascadeRejected)
            .put("evidence_count", evCnt)
            .toString()
    }
}

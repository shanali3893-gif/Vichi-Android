package com.vichi.assistant

import org.json.JSONArray
import org.json.JSONObject

object TrajectoryEvalEngine {
    fun runAllJson(): String {
        val arr = JSONArray()
        fun add(name: String, ok: Boolean, detail: String) = arr.put(JSONObject().put("name", name).put("passed", ok).put("detail", detail))
        // T1: Mutex blocks duplicate owner
        val id1 = VichiGovernor.tryClaimTask("eval_a", "wa_msg", 2000L)
        val id2 = VichiGovernor.tryClaimTask("eval_b", "wa_msg", 2000L)
        if (id1 != null) VichiGovernor.releaseTask(id1)
        add("Single-Owner Mutex", id1 != null && id2 == null, "eval_b blocked while eval_a holds lock")
        // T2: Banned opinion blocked (Information Cascade shield)
        add("Cascade Opinion Shield", !VichiGovernor.isEvidenceClean("com.jazz.jazzworld", "Probably worked maybe claimed") && VichiGovernor.isEvidenceClean("com.jazz.jazzworld", "Claim it Now!"), "Rejects AI hedge opinions, accepts raw node")
        // T3: Rule decay demotes flaky skill
        val (_, st) = VichiGovernor.evaluateRuleHealth(0.30, 1, 3, 12, 10)
        add("Rule Decay Demotion", st == "PRUNED" || st == "DEMOTED", "Flaky stale rule status=$st")
        // T4: Idempotency claimOnce blocks double-tap
        val k = "eval_dup_${System.currentTimeMillis()}"
        add("Invoice Dedupe (claimOnce)", VichiGovernor.claimOnce(k, 2000L) && !VichiGovernor.claimOnce(k, 2000L), "Second identical command skipped")
        // T5: Priority quota lane active
        add("Quota Priority Lane", VichiGovernor.allowAiCall("INTERACTIVE"), "Interactive lane reserved")
        return JSONObject().put("ok", true).put("passed", (0 until arr.length()).count { arr.getJSONObject(it).getBoolean("passed") }).put("total", arr.length()).put("results", arr).toString()
    }
}

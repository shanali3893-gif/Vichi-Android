package com.vichi.assistant.db

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object VichiDbMigrationHelper {
    suspend fun migrateOnceIfNeeded(ctx: Context) {
        val flag = ctx.getSharedPreferences("vichi_prefs", Context.MODE_PRIVATE)
        if (flag.getBoolean("migrated_v8_db", false)) return
        val dao = VichiDatabase.getInstance(ctx).vichiDao()
        try {
            val evSp = ctx.getSharedPreferences("vichi_evidence_board", Context.MODE_PRIVATE)
            for ((_, v) in evSp.all) {
                val o = try { JSONObject(v as String) } catch (_: Exception) { continue }
                dao.insertEvidence(EvidenceEntity(
                    taskId = "legacy", sourcePkg = o.optString("pkg", "unknown"),
                    screenNodeText = o.optString("txt", ""),
                    clickOutcome = if (o.optBoolean("ok", true)) "OK" else "FAIL",
                    timestampMs = o.optLong("ts", System.currentTimeMillis())
                ))
            }
            val pqSp = ctx.getSharedPreferences("vichi_proactive_queue", Context.MODE_PRIVATE)
            val pqArr = try { JSONArray(pqSp.getString("items", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
            for (i in 0 until pqArr.length()) {
                val o = pqArr.optJSONObject(i) ?: continue
                dao.insertProactive(ProactiveEventEntity(
                    eventType = o.optString("kind", "EVENT").uppercase(),
                    title = o.optString("kind", "Alert"),
                    detail = o.optString("data", ""),
                    createdAtMs = o.optLong("ts", System.currentTimeMillis())
                ))
            }
            val ef = File(ctx.filesDir, "evolution_queue.json")
            if (ef.exists()) {
                val ea = try { JSONArray(ef.readText()) } catch (_: Exception) { JSONArray() }
                for (i in 0 until ea.length()) {
                    val o = ea.optJSONObject(i) ?: continue
                    dao.insertEvolution(EvolutionItemEntity(
                        title = o.optString("title", "Upgrade"),
                        reason = o.optString("reason", ""),
                        priority = o.optString("priority", "MED"),
                        status = o.optString("status", "PENDING"),
                        createdAtMs = o.optLong("ts", System.currentTimeMillis())
                    ))
                }
            }
            flag.edit().putBoolean("migrated_v8_db", true).apply()
        } catch (_: Exception) {}
    }
}

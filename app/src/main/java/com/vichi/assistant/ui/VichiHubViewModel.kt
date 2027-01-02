package com.vichi.assistant.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vichi.assistant.PdfReaderEngine
import com.vichi.assistant.SelfResearchEngine
import com.vichi.assistant.StepTrackerEngine
import com.vichi.assistant.TrajectoryEvalEngine
import com.vichi.assistant.VichiGovernor
import com.vichi.assistant.db.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class VichiHubViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = VichiDatabase.getInstance(app).vichiDao()
    private val pdfEngine = PdfReaderEngine(app)

    val evidence = dao.observeEvidence().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val rules = dao.observeRules().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val proactive = dao.observeProactive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val catalog = dao.observeCatalog().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val evolution = dao.observeEvolution().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val logs = dao.observeLogs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val banner = MutableStateFlow<String?>(null)
    val govJson = MutableStateFlow("{}")
    val evalJson = MutableStateFlow("{}")
    val stepText = MutableStateFlow("Tap Check Steps (100% Offline)")
    val runActive = MutableStateFlow(false)
    val pdfUri = MutableStateFlow<Uri?>(null)
    val pdfName = MutableStateFlow("")
    val pdfPage = MutableStateFlow(0)
    val pdfTotal = MutableStateFlow(0)
    val pdfBmp = MutableStateFlow<Bitmap?>(null)
    val switchLog = MutableStateFlow("")
    val mediaOut = MutableStateFlow("")
    val kitsText = MutableStateFlow("No saved kits")
    val criticOut = MutableStateFlow("")
    val pdfSummary = MutableStateFlow("")
    val pdfBusy = MutableStateFlow(false)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            VichiDbMigrationHelper.migrateOnceIfNeeded(app)
            seedIfEmpty()
            refreshGov()
        }
    }

    private suspend fun seedIfEmpty() {
        if (dao.countRules() == 0) {
            dao.insertRule(GovernanceRuleEntity(kind = "RULE", title = "QuickTile ON/OFF Check", actionSummary = "Verify tile state before tap to stop double-toggles.", confidence = 0.98, verifyCount = 20, ttlDays = 90, origin = "v8.0-CORE"))
            dao.insertRule(GovernanceRuleEntity(kind = "SKILL", title = "Simosa Daily MB Claim", actionSummary = "Open com.jazz.jazzworld, check Claim it Now!, normalize nx/ny coords.", confidence = 0.88, verifyCount = 6, ttlDays = 45, origin = "MACRO"))
        }
        if (dao.countProactive() == 0) {
            dao.insertProactive(ProactiveEventEntity(eventType = "SIMOSA_ROUTINE", title = "Daily Simosa MB & Streak", detail = "Auto-claim if unlocked, else notify.", triggerHour = 9, triggerMinute = 0, status = "SCHEDULED"))
        }
        if (dao.countEvolution() == 0) {
            dao.insertEvolution(EvolutionItemEntity(title = "Full Compose Launch Mode", reason = "Promote VichiHubActivity as default once phone-tested", priority = "P1", status = "PENDING"))
        }
    }

    fun clearBanner() { banner.value = null }
    fun refreshGov() {
        govJson.value = VichiGovernor.statusJson(getApplication())
        switchLog.value = com.vichi.assistant.VichiAiClient.getSwitchLog().ifBlank { "No model switches yet" }
    }
    fun clearSwitches() { com.vichi.assistant.VichiAiClient.clearSwitchLog(); refreshGov() }
    fun buildMedia(med: String, idea: String, kitName: String) {
        val kit = if (kitName.isNotBlank()) com.vichi.assistant.VichiConsistencyVault.getKit(getApplication(), kitName) else null
        val j = JSONObject(com.vichi.assistant.VichiMediaStudio.buildPackageJson(med, idea, "9:16", "8s", kit))
        val v = j.getJSONObject("variants"); val qa = j.getJSONObject("validator")
        mediaOut.value = "[${j.getString("medium")} | ${j.getString("primaryModel")} -> ${j.getString("fallbackModel")} | QA ${qa.getInt("score")}/10]\nSAFE: ${v.getString("safe")}\nBOLD: ${v.getString("bold")}\nEXP: ${v.getString("experimental")}\nNEG: ${j.getString("negative")}"
    }
    fun checkMedia(med: String, prompt: String) {
        val r = com.vichi.assistant.VichiMediaStudio.validatePrompt(med, prompt, "")
        mediaOut.value = "[QA ${r.score}/10 | ${r.passedCount}/12 passed]\n" + (if (r.issues.isEmpty()) "ALL 12 CHECKS PASSED!" else r.issues.joinToString("\n"))
    }
    fun saveKit(name: String, locked: String) {
        if (name.isBlank() || locked.isBlank()) return
        com.vichi.assistant.VichiConsistencyVault.saveKit(getApplication(), name, JSONObject().put("lockedBlock", locked).toString())
        refreshKits(); banner.value = "Kit saved: $name"
    }
    fun refreshKits() {
        val arr = try { JSONArray(com.vichi.assistant.VichiConsistencyVault.listJson(getApplication())) } catch (_: Exception) { JSONArray() }
        val lines = mutableListOf<String>()
        for (i in 0 until arr.length()) { val o = arr.optJSONObject(i) ?: continue; lines.add("${o.optString("name")}: ${o.optString("lockedBlock")}") }
        kitsText.value = if (lines.isEmpty()) "No saved kits" else lines.joinToString("\n")
    }
    fun runCritic6D(text: String, med: String) {
        val j = JSONObject(com.vichi.assistant.VichiMasterOs.scoreCritic6D(text, med))
        criticOut.value = "[${if (j.getBoolean("passedAll")) "PASS" else "REWRITE"}] ${j.getJSONObject("scores")}\n${j.getString("biggestImprovement")}"
    }

    fun logCmd(cmd: String, owner: String, out: String) {
        viewModelScope.launch(Dispatchers.IO) { dao.insertLog(CommandLogEntity(commandText = cmd, owner = owner, outcome = out)) }
    }

    fun addEvidence(pkg: String, node: String, outcome: String) {
        if (!VichiGovernor.isEvidenceClean(pkg, node)) {
            banner.value = "Blocked Information Cascade: unverified opinion or invalid package!"
            refreshGov(); return
        }
        viewModelScope.launch(Dispatchers.IO) {
            dao.insertEvidence(EvidenceEntity(taskId = "hub", sourcePkg = pkg.trim(), screenNodeText = node.trim(), clickOutcome = outcome))
            banner.value = "Verified evidence saved to vichi_v8.db"
            refreshGov()
        }
    }

    fun runPrune() {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            var ch = 0
            for (r in dao.getAllRulesOnce()) {
                val days = ((now - r.updatedAtMs) / 86_400_000L).coerceAtLeast(0L)
                val (nc, ns) = VichiGovernor.evaluateRuleHealth(r.confidence, r.verifyCount, r.failCount, days, r.ttlDays)
                if (ns != r.status || kotlin.math.abs(nc - r.confidence) > 0.01) {
                    dao.updateRule(r.copy(confidence = nc, status = ns)); ch++
                }
            }
            VichiGovernor.pruneStale(getApplication())
            refreshGov()
            banner.value = "Prune sweep complete: $ch rule(s) updated"
        }
    }

    fun bumpRule(r: GovernanceRuleEntity, ok: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val nv = r.verifyCount + if (ok) 1 else 0
            val nf = r.failCount + if (ok) 0 else 1
            val nc = (r.confidence + if (ok) 0.04 else -0.15).coerceIn(0.05, 1.0)
            val (_, ns) = VichiGovernor.evaluateRuleHealth(nc, nv, nf, 0L, r.ttlDays)
            dao.updateRule(r.copy(verifyCount = nv, failCount = nf, confidence = nc, status = ns, updatedAtMs = System.currentTimeMillis()))
            banner.value = "${r.title} -> $ns"
        }
    }

    fun testMutexDemo() {
        val k = "demo_${System.currentTimeMillis() % 999}"
        val a = VichiGovernor.tryClaimTask("supervisor", k, 8000L)
        val b = VichiGovernor.tryClaimTask("bubble_dup", k, 8000L)
        if (a != null) VichiGovernor.releaseTask(a)
        refreshGov()
        banner.value = if (a != null && b == null) "Mutex OK: duplicate owner blocked!" else "Another task holds lock"
    }

    fun summarizePdf() {
        val bmp = pdfBmp.value ?: return
        if (pdfBusy.value) return
        pdfBusy.value = true; pdfSummary.value = ""
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cfgStr = getApplication<Application>().getSharedPreferences("vichi_prefs", android.content.Context.MODE_PRIVATE).getString("agent_cfg", "{}") ?: "{}"
                val cfg = try { JSONObject(cfgStr) } catch (_: Exception) { JSONObject() }
                if (cfg.optString("geminiKey").isBlank()) { pdfSummary.value = "Settings (HUD) mein Gemini API Key daalein."; return@launch }
                val baos = java.io.ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 68, baos)
                val b64 = android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
                val raw = com.vichi.assistant.VichiAiClient.callAiWithImage("Summarize this PDF page (${pdfName.value}, p${pdfPage.value + 1}/${pdfTotal.value}) in crisp Roman Urdu bullets. Return JSON: {\"summary\":\"...\"}", b64, cfg, "PDF_SUMMARY")
                val clean = raw?.replace(Regex("```json|```"), "")?.trim() ?: ""
                pdfSummary.value = if (clean.isBlank()) "Summary unavailable: ${com.vichi.assistant.VichiAiClient.lastError}" else try { JSONObject(clean).optString("summary", clean) } catch (_: Exception) { clean }
                refreshGov()
            } finally { pdfBusy.value = false }
        }
    }

    fun runEvals() { evalJson.value = TrajectoryEvalEngine.runAllJson(); refreshGov(); banner.value = "Trajectory evals complete!" }

    fun testSteps() {
        StepTrackerEngine.getSummary(getApplication()) { js ->
            val o = try { JSONObject(js) } catch (_: Exception) { JSONObject() }
            runActive.value = o.optBoolean("sessionActive", false); stepText.value = "Today: ${o.optInt("steps", 0)} steps (Walk ${o.optString("km", "0.00")} / Run ${o.optString("runKm", "0.00")} km)"
        }
    }
    fun startRun() { StepTrackerEngine.startSession(getApplication(), "run") { runActive.value = true; stepText.value = "Session ACTIVE (100% Offline) — tap Stop when done"; banner.value = "Offline Walk/Run started!" } }
    fun stopRun() {
        StepTrackerEngine.stopSession(getApplication()) { js ->
            val o = try { JSONObject(js) } catch (_: Exception) { JSONObject() }
            runActive.value = false; stepText.value = "${o.optInt("steps", 0)} steps | ${o.optString("km", "0.00")} km (${o.optString("mode")}) | ${o.optString("mins", "0")}m"
            banner.value = stepText.value
        }
    }

    fun openPdf(uri: Uri, pageIdx: Int = 0) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = pdfEngine.renderBitmap(uri, pageIdx)
            if (res == null) { banner.value = "PDF open error"; return@launch }
            pdfUri.value = uri; pdfName.value = res.first; pdfTotal.value = res.second; pdfPage.value = pageIdx.coerceIn(0, res.second - 1); pdfBmp.value = res.third; pdfSummary.value = ""
        }
    }

    fun addProactive(title: String, hr: Int, min: Int) {
        if (title.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            dao.insertProactive(ProactiveEventEntity(eventType = "CUSTOM", title = title.trim(), detail = "Saved in vichi_v8.db", triggerHour = hr, triggerMinute = min))
            banner.value = "Saved proactive event"
        }
    }
    fun delProactive(id: Long) { viewModelScope.launch(Dispatchers.IO) { dao.deleteProactive(id) } }

    fun addCatalog(title: String, url: String) {
        if (title.isBlank() || url.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            dao.insertCatalog(DriveCatalogEntity(category = "DRIVE", title = title.trim(), urlOrPath = url.trim()))
            banner.value = "Catalog saved"
        }
    }
    fun delCatalog(id: Long) { viewModelScope.launch(Dispatchers.IO) { dao.deleteCatalog(id) } }

    fun setEvoStatus(item: EvolutionItemEntity, st: String) {
        viewModelScope.launch(Dispatchers.IO) { dao.updateEvolution(item.copy(status = st)); banner.value = "${item.title} -> $st" }
    }

    fun exportEvoJson(onReady: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val arr = JSONArray()
            dao.getAllEvolutionOnce().forEach { arr.put(JSONObject().put("title", it.title).put("reason", it.reason).put("priority", it.priority).put("status", it.status)) }
            val extra = SelfResearchEngine.getEvolutionQueue(getApplication())
            onReady(JSONObject().put("schema", "vichi_v8_evo").put("roomItems", arr).put("legacyQueue", extra).toString(2))
        }
    }
}

package com.vichi.assistant

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VichiV8UnitTest {

    @Test
    fun mutexBlocksDuplicateOwner() {
        VichiGovernor.forceReleaseAll()
        val l1 = VichiGovernor.tryClaimTask("owner_a", "wa_msg", 5000L)
        val l2 = VichiGovernor.tryClaimTask("owner_b", "wa_msg", 5000L)
        assertNotNull(l1)
        assertNull(l2)
        if (l1 != null) VichiGovernor.releaseTask(l1)
    }

    @Test
    fun claimOncePreventsDuplicateInvoice() {
        val k = "junit_dup_${System.nanoTime()}"
        assertTrue(VichiGovernor.claimOnce(k, 4000L))
        assertFalse(VichiGovernor.claimOnce(k, 4000L))
    }

    @Test
    fun evidenceFilterBlocksInformationCascadeOpinions() {
        assertFalse(VichiGovernor.isEvidenceClean("com.jazz.jazzworld", "Probably worked maybe claimed"))
        assertFalse(VichiGovernor.isEvidenceClean("invalidpkg", "Claim it Now!"))
        assertTrue(VichiGovernor.isEvidenceClean("com.jazz.jazzworld", "Claim it Now!"))
    }

    @Test
    fun ruleDecayDemotesOrPrunesFlakyRule() {
        val (_, st1) = VichiGovernor.evaluateRuleHealth(0.30, 1, 3, 12L, 10)
        assertTrue("Expected DEMOTED/PRUNED but got $st1", st1 == "PRUNED" || st1 == "DEMOTED")
        val (conf2, st2) = VichiGovernor.evaluateRuleHealth(0.95, 10, 0, 2L, 30)
        assertEquals("ACTIVE", st2)
        assertTrue(conf2 > 0.90)
    }

    @Test
    fun quotaGovernorReservesInteractiveLane() {
        var bgBlocked = false
        for (i in 1..6) {
            if (!VichiGovernor.allowAiCall("BACKGROUND")) bgBlocked = true
        }
        assertTrue("Background lane must cap at 4/min", bgBlocked)
        assertTrue("Interactive priority lane must remain open", VichiGovernor.allowAiCall("INTERACTIVE"))
    }

    @Test
    fun trajectoryEvalEnginePassesAll() {
        VichiGovernor.forceReleaseAll()
        val obj = JSONObject(TrajectoryEvalEngine.runAllJson())
        assertTrue(obj.getBoolean("ok"))
        assertEquals(obj.getInt("total"), obj.getInt("passed"))
    }

    @Test
    fun specialistRegistry96HasAll11MissingPdfRoles() {
        val all = com.vichi.assistant.ui.SpecialistRegistry96.all
        assertEquals(96, all.size)
        val names = all.map { it.name }.toSet()
        listOf(
            "Physiologist", "Psychologist", "Model QR Specialist", "Minimal Charge Engineer",
            "Executive Summary Generator", "Instagram Curation", "Civil Engineer",
            "Voice AI Integration Engineer", "Private Domain Operator", "Roblox System Scripter",
            "French Consulting Market Navigator", "Filament Optimization Specialist"
        ).forEach { assertTrue("Missing role: $it", it in names) }
    }

    @Test
    fun specialistRegistry96LazyRouterSavesTokens() {
        val (picked, saved) = com.vichi.assistant.ui.SpecialistRegistry96.route("3d print filament pla warping")
        assertTrue(picked.isNotEmpty() && picked.size <= 2)
        assertTrue("Expected >= 85% saved, got $saved%", saved >= 85)
    }

    @Test
    fun masterOsCasualFastPathUsesZeroKernel() {
        val p = VichiMasterOs.detectModes("Assalamualaikum")
        assertEquals(VichiMasterOs.Depth.FAST, p.depth)
        assertEquals("", p.kernel)
        assertTrue(p.modes.isEmpty())
    }

    @Test
    fun masterOsParsesMultipleSlashModesAndStripsThem() {
        val p = VichiMasterOs.detectModes("/Beast /Strategist /Check fix kotlin bug in api")
        assertEquals(VichiMasterOs.Depth.MASTER, p.depth)
        assertEquals("CODING", p.taskType)
        assertTrue(VichiMasterOs.OsMode.BEAST in p.modes)
        assertTrue(VichiMasterOs.OsMode.STRATEGIST in p.modes)
        assertTrue(VichiMasterOs.OsMode.CHECK in p.modes)
        assertFalse("/Beast" in p.cleanInput)
        assertTrue(p.kernel.contains("MASTER OS"))
    }

    @Test
    fun masterOsRoutesTasksToJan2027VerifiedPools() {
        assertEquals("gemini-4-carbon", VichiMasterOs.modelPoolFor("CODING").first())
        assertEquals("gemini-helium", VichiMasterOs.modelPoolFor("RESEARCH").first())
        assertEquals("gemini-nano-banana-3", VichiMasterOs.modelPoolFor("IMAGE").first())
        assertEquals("gemini-3.8-flash-lite-tts", VichiMasterOs.modelPoolFor("TTS").first())
        assertEquals("gemini-transcribe-1", VichiMasterOs.modelPoolFor("TRANSCRIBE").first())
    }

    @Test
    fun masterOsNeverIncludesRetiredOrBadModels() {
        listOf("CHAT", "CODING", "RESEARCH", "IMAGE", "TTS", "TRANSCRIBE").forEach { t ->
            val pool = VichiAiClient.resolvePool(t, "antigravity-preview-09-2026")
            assertFalse("antigravity must be blocked", pool.any { it.contains("antigravity") })
            assertFalse("2.5-flash must not appear", pool.any { it == "gemini-2.5-flash" })
        }
    }

    @Test
    fun aiClientSwitchLogRecordsExactFormatAndCapsAt30() {
        VichiAiClient.clearSwitchLog()
        for (i in 1..35) VichiAiClient.recordSwitch("model_$i", "model_${i + 1}", "HTTP_429")
        val lines = VichiAiClient.getSwitchLog().lines().filter { it.isNotBlank() }
        assertEquals(30, lines.size)
        assertTrue(lines.last().startsWith("[MODEL_SWITCH] from=model_35 to=model_36 reason=HTTP_429 time="))
    }

    @Test
    fun mediaStudioBuilds3VariantsForAll5Mediums() {
        listOf("IMAGE", "VIDEO", "AUDIO", "VOICE", "EDIT").forEach { m ->
            val j = JSONObject(VichiMediaStudio.buildPackageJson(m, "futuristic Lahore night market", "9:16", "8s", null))
            assertEquals(m, j.getString("medium"))
            val v = j.getJSONObject("variants")
            assertTrue(v.getString("safe").length > 30)
            assertTrue(v.getString("bold").length > 30)
            assertTrue(v.getString("experimental").length > 30)
            assertTrue(j.getString("primaryModel").isNotBlank())
            assertTrue(j.getString("fallbackModel").isNotBlank())
        }
    }

    @Test
    fun mediaStudioErrorPlaybookCatchesNegationTextAndFeatureMismatch() {
        val r1 = VichiMediaStudio.validatePrompt("VIDEO", "no blur no text overlay showing 5 people fighting", "veo")
        assertFalse(r1.ok)
        assertTrue(r1.issues.any { it.startsWith("#2") })
        assertTrue(r1.issues.any { it.startsWith("#8") })
        assertTrue(r1.issues.any { it.startsWith("#9") })

        val r2 = VichiMediaStudio.validatePrompt("IMAGE", "transparent background SVG layers 8K logo", "gemini-2.5-flash-image")
        assertTrue(r2.issues.any { it.startsWith("#10") })
    }

    @Test
    fun mediaStudioAutoFixesNegationAndRoutesCorrectModels() {
        val r = VichiMediaStudio.validatePrompt("IMAGE", "no blur product shot", "gemini-nano-banana-3")
        assertTrue(r.autoFixed.contains("razor-sharp"))
        assertEquals("gemini-nano-banana-3", VichiMediaStudio.primaryModelFor("IMAGE").first)
        assertEquals("lyria-4", VichiMediaStudio.primaryModelFor("AUDIO").first)
    }

    @Test
    fun mediaStudioLocksConsistencyKitBlock() {
        val kit = JSONObject().put("lockedBlock", "[CHAR: Ali, black jacket, silver watch]")
        val j = JSONObject(VichiMediaStudio.buildPackageJson("IMAGE", "Ali walking in rain", "9:16", "8s", kit))
        assertTrue(j.getBoolean("kitApplied"))
        assertTrue(j.getJSONObject("variants").getString("safe").contains("silver watch"))
    }

    @Test
    fun mediaStudioFlagsOver95WordPrompt() {
        val longP = (1..105).joinToString(" ") { "word$it" }
        val r = VichiMediaStudio.validatePrompt("IMAGE", longP, "gemini-nano-banana-3")
        assertTrue(r.issues.any { it.startsWith("#12") })
    }

    @Test
    fun mediaStudioGoodNanoBananaPromptPassesCleanly() {
        val good = "Editorial close-up 50mm lens, \"V.I.C.H.I cyan orb\", matte glass texture, softbox rim light, transparent background layers SVG 8K."
        val r = VichiMediaStudio.validatePrompt("IMAGE", good, "gemini-nano-banana-3")
        assertTrue("Expected ok=true, issues=${r.issues}", r.ok)
        assertEquals(10, r.score)
    }

    @Test
    fun masterOsHandoffContainsAll15RequiredSections() {
        val h = VichiMasterOs.buildHandoff("Add Voice Notes Search")
        listOf("GOAL:", "CONTEXT:", "STACK & CONSTRAINTS:", "RESEARCH SUMMARY:", "ADR:", "DATA & API CONTRACTS:", "AUTH MATRIX:", "NFR BUDGETS:", "FILE PLAN:", "IMPLEMENTATION STEPS:", "EDGE CASES:", "VERIFICATION:", "LANDING COPY & AD ANGLES:", "DEPENDENCIES & ROLLBACK:", "EVOLUTION NOTE:").forEach { sec ->
            assertTrue("Missing handoff section: $sec", h.contains(sec))
        }
    }

    @Test
    fun masterOsFeatureContractGuardsUnshippedRoadmap() {
        val unshipped = VichiMasterOs.buildFeatureContract("Cloud Voice Clone", false)
        assertTrue(unshipped.contains("ROADMAP - DO NOT ADVERTISE"))
        val shipped = VichiMasterOs.buildFeatureContract("Offline Step Tracker", true)
        assertTrue(shipped.contains("9:16 / 1:1 / 16:9"))
        assertFalse(shipped.contains("ROADMAP - DO NOT ADVERTISE"))
    }

    @Test
    fun masterOsCritic6DScoresWeakOutputBelow8() {
        val j = JSONObject(VichiMasterOs.scoreCritic6D("no blur todo", "VIDEO"))
        assertFalse(j.getBoolean("passedAll"))
        assertTrue(j.getJSONArray("rewriteHints").length() >= 3)
    }

    @Test
    fun masterOsCritic6DPassesCompleteSpecAbove8() {
        val good = "Android Kotlin Compose 320px/768px/1280px CI junit contract schema ADR \"VichiGovernor\", fallback retry offline timeout rollback error guard edge test using gemini-4-carbon -> gemini-helium."
        val j = JSONObject(VichiMasterOs.scoreCritic6D(good, "CODE"))
        assertTrue("Expected passedAll=true, hints=${j.getJSONArray("rewriteHints")}", j.getBoolean("passedAll"))
    }

    @Test
    fun masterOsCritic6DMediaPlatformFitChecksRatioAndDuration() {
        val goodMedia = "Shot 1 close-up 35mm lens rim light \"cyan orb\", Consistency Kit locked seed, positive crisp focus fallback gemini-nano-banana-3, 9:16 8s safe zone."
        val j = JSONObject(VichiMasterOs.scoreCritic6D(goodMedia, "VIDEO"))
        assertTrue(j.getJSONObject("scores").getInt("platformFit") >= 8)
        assertTrue(j.getJSONObject("scores").getInt("modelFit") >= 8)
    }

    @Test
    fun endToEndMediaPackageToCritic6DHasAllDimensions() {
        val pkg = JSONObject(VichiMediaStudio.buildPackageJson("VIDEO", "futuristic bike", "9:16", "8s", null))
        val safe = pkg.getJSONObject("variants").getString("safe") + " model=" + pkg.getString("primaryModel")
        val cr = JSONObject(VichiMasterOs.scoreCritic6D(safe, "VIDEO"))
        val sc = cr.getJSONObject("scores")
        listOf("clarity", "specificity", "consistency", "errorRisk", "modelFit", "platformFit").forEach {
            assertTrue("Missing critic dim: $it", sc.has(it))
        }
    }


    @Test
    fun masterOsParsesHyphenatedSlashModes() {
        val p = VichiMasterOs.detectModes("/analyze-prompt /self-thinking /self-learning design api")
        assertTrue(VichiMasterOs.OsMode.ANALYZE_PROMPT in p.modes)
        assertTrue(VichiMasterOs.OsMode.SELF_THINKING in p.modes)
        assertTrue(VichiMasterOs.OsMode.SELF_LEARNING in p.modes)
    }

    @Test
    fun masterOsCritic6DScoresShortPromptBelow8() {
        val j = JSONObject(VichiMasterOs.scoreCritic6D("make a cool video app fast please", "CODE"))
        assertTrue(j.getJSONObject("scores").getInt("clarity") < 8)
        assertFalse(j.getBoolean("passedAll"))
    }

    @Test
    fun mediaStudioVideoHasShotListAndFixesWatermark() {
        val pkg = JSONObject(VichiMediaStudio.buildPackageJson("VIDEO", "bike drift", "9:16", "8s", null))
        assertEquals(3, pkg.getJSONObject("technical").getJSONArray("shotList").length())
        val r = VichiMediaStudio.validatePrompt("IMAGE", "no watermark product shot", "gemini-nano-banana-3")
        assertTrue(r.autoFixed.contains("clean unmarked frame"))
    }
}

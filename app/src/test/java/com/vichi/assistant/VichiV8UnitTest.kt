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
}

package com.vichi.assistant

import org.json.JSONArray
import org.json.JSONObject

object VichiMasterOs {
    enum class OsMode(val tag: String, val directive: String) {
        THINKING_HARDER("/thinking", "Decompose sub-problems, state trade-offs, show crisp reasoning."),
        BEAST("/beast", "Maximum depth: complete implementation/output, zero TODOs, edge cases & tests."),
        BIZARRE("/bizarre", "Include 1 unconventional alternative with clear trade-offs."),
        CHECK("/check", "Audit for types, null safety, errors, security, perf, edge cases; list fixes."),
        EXPERT("/expert", "Use precise engineering/film/design/music terminology."),
        STRATEGIST("/strategist", "State goal, constraints, chosen approach, 1 rejected alt & why."),
        RESEARCH("/research", "Synthesize verified findings; mark uncertain facts VERIFY or RESEARCH_LIMITED."),
        ANALYZE("/analyze", "Restate goal in 1 sentence; list in-scope vs out-of-scope & assumptions."),
        ANALYZE_PROMPT("/analyze-prompt", "Extract GOAL, CONTEXT, CONSTRAINTS, ACCEPTANCE CRITERIA."),
        SELF_THINKING("/self-thinking", "Score 1-10 (Clarity/Specificity/Consistency/ErrorRisk/ModelFit/PlatformFit); fix <8."),
        SELF_LEARNING("/self-learning", "Record Evolution Note: learned, upgrade next, safe back-port."),
        HANDOFF("/handoff", "Output self-contained handoff block for sub-agent/AI Studio with contracts & rollback.")
    }

    enum class Depth { FAST, MASTER }

    data class ModePlan(
        val modes: List<OsMode>,
        val taskType: String,
        val depth: Depth,
        val cleanInput: String,
        val kernel: String
    )

    private val CASUAL_RX = Regex("""^(?:assalam\w*|wa\s*alaikum\w*|salam|hi+|hy+|hey+|hello|kya\s*haal|kaise\s*ho|thanks|shukriya|theek|ok|acha|haan|na|nahi|bye|good\s*(?:morning|night))[\s!.?]*$""", RegexOption.IGNORE_CASE)

    private val SLASH_RULES: List<Pair<Regex, OsMode>> = listOf(
        Regex("""(?i)/thinking[\s_-]+harder\b""") to OsMode.THINKING_HARDER,
        Regex("""(?i)/thinking\b""") to OsMode.THINKING_HARDER,
        Regex("""(?i)/beast\b""") to OsMode.BEAST,
        Regex("""(?i)/bizarre\b""") to OsMode.BIZARRE,
        Regex("""(?i)/check(?:\s*&\s*edit(?:\s*code)?)?\b""") to OsMode.CHECK,
        Regex("""(?i)/expert(?:\s*coder)?\b""") to OsMode.EXPERT,
        Regex("""(?i)/strategist\b""") to OsMode.STRATEGIST,
        Regex("""(?i)/research\b""") to OsMode.RESEARCH,
        Regex("""(?i)/analyze[\s_-]+prompt\b""") to OsMode.ANALYZE_PROMPT,
        Regex("""(?i)/analyze\b""") to OsMode.ANALYZE,
        Regex("""(?i)/self[\s_-]*thinking\b""") to OsMode.SELF_THINKING,
        Regex("""(?i)/self[\s_-]*learning\b""") to OsMode.SELF_LEARNING,
        Regex("""(?i)/(?:handoff|professional\s+instructions(?:\s+generator)?)\b""") to OsMode.HANDOFF
    )

    fun modelPoolFor(taskType: String): List<String> = when (taskType.uppercase()) {
        "CODING", "ARCHITECTURE" -> listOf("gemini-4-carbon", "gemini-helium", "gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.5-flash-lite")
        "RESEARCH" -> listOf("gemini-helium", "gemini-4-carbon", "gemini-3.8-flash", "gemini-4-hydrogen", "gemini-3.5-flash-lite")
        "IMAGE" -> listOf("gemini-nano-banana-3", "gemini-nano-banana-2.1", "gemini-3.1-flash-image", "gemini-2.5-flash-image")
        "TTS" -> listOf("gemini-3.8-flash-lite-tts", "gemini-3.8-flash-tts")
        "TRANSCRIBE" -> listOf("gemini-transcribe-1")
        else -> listOf("gemini-3.5-flash-lite", "gemini-helium", "gemini-3.8-flash", "gemini-4-hydrogen", "gemini-2.5-flash-lite")
    }

    fun detectTaskType(text: String): String {
        val l = text.lowercase()
        return when {
            Regex("""\b(handoff|instructions\s+for\s+agent|sub-agent)\b""").containsMatchIn(l) -> "HANDOFF"
            Regex("""\b(code|kotlin|gradle|bug|api|schema|sql|room|compose|python|js|refactor|commit|diff)\b""").containsMatchIn(l) -> "CODING"
            Regex("""\b(research|compare|benchmark|leaderboard|changelog|docs)\b""").containsMatchIn(l) -> "RESEARCH"
            Regex("""\b(image\s*prompt|photo\s*prompt|logo|poster|thumbnail|transparent|svg|8k|edit\s*photo)\b""").containsMatchIn(l) -> "IMAGE"
            Regex("""\b(video\s*prompt|shot\s*list|reel\s*script|storyboard|b-roll|9:16|camera\s*move)\b""").containsMatchIn(l) -> "VIDEO"
            Regex("""\b(music|song|bpm|loop|lyria|sound\s*design|audio\s*arc)\b""").containsMatchIn(l) -> "AUDIO"
            Regex("""\b(voiceover|tts|dubbing|pronunciation|whisper|narration)\b""").containsMatchIn(l) -> "VOICE"
            Regex("""\b(ad\s*angle|landing\s*copy|hook|cta|campaign)\b""").containsMatchIn(l) -> "AD"
            else -> "CHAT"
        }
    }

    fun detectModes(raw: String): ModePlan {
        var clean = raw.trim()
        val picked = LinkedHashSet<OsMode>()
        for ((rx, mode) in SLASH_RULES) {
            if (rx.containsMatchIn(clean)) {
                picked.add(mode)
                clean = rx.replace(clean, " ").replace(Regex("""\s+"""), " ").trim()
            }
        }
        val taskType = if (picked.contains(OsMode.HANDOFF)) "HANDOFF" else detectTaskType(clean)
        val isCasual = picked.isEmpty() && taskType == "CHAT" && (clean.length < 30 && CASUAL_RX.matches(clean))
        if (isCasual) return ModePlan(emptyList(), "CHAT", Depth.FAST, clean, "")

        val depth = if (picked.isNotEmpty() || taskType != "CHAT") Depth.MASTER else Depth.FAST
        if (depth == Depth.FAST) return ModePlan(emptyList(), "CHAT", Depth.FAST, clean, "")

        val lines = mutableListOf(
            "[V.I.C.H.I MASTER OS | task=$taskType | depth=MASTER]",
            "Guardrails: Never invent APIs/versions/paths. Mark uncertain items ASSUMPTION: or VERIFY:. Prefer positive constraints & minimal diffs."
        )
        if (picked.isNotEmpty()) lines.add("Modes: " + picked.joinToString(" | ") { "${it.tag}: ${it.directive}" })
        if (taskType == "AD") lines.add("Ad Rule: Hook(0-3s)/Body/CTA, 9:16/1:1/16:9. Zero unbuilt claims; mark unbuilt ROADMAP - DO NOT ADVERTISE.")
        if (taskType == "HANDOFF") lines.add("Include: GOAL/CONTEXT/STACK/ADR/CONTRACTS/FILE PLAN/EDGE CASES/VERIFICATION/ROLLBACK/EVOLUTION NOTE.")
        return ModePlan(picked.toList(), taskType, depth, clean.ifBlank { raw.trim() }, lines.joinToString("\n"))
    }

    fun buildHandoff(goal: String, stack: String = "Android Kotlin 2.1.10 / Compose BOM 2025.02 / Room 2.6.1 / compileSdk 35"): String {
        val g = goal.trim().ifBlank { "Define feature goal" }
        val pool = modelPoolFor("CODING").joinToString(" -> ")
        return """
            |GOAL: $g
            |CONTEXT: V.I.C.H.I v8.1 Hybrid (WebView Arc-Reactor/HoloDesk + Native Compose M3 Obsidian Hub + Room vichi_v8.db)
            |STACK & CONSTRAINTS: $stack | Minimal diffs, no invented APIs/versions, mark unsure VERIFY:
            |RESEARCH SUMMARY: Verify latest docs/compatibility before coding; mark RESEARCH_LIMITED if offline.
            |ADR: Context -> Decision -> Alternatives (1 rejected & why) -> Consequences -> Status
            |DATA & API CONTRACTS: Types/DTOs, endpoints, methods, error codes, idempotency, pagination, DB indexes & migrations
            |AUTH MATRIX: Permissions, session/token lifecycle, route-boundary checks, secrets via env/prefs only
            |NFR BUDGETS: p95 latency, APK/bundle size, WCAG AA, OWASP Top 10, quota lanes, rate limiting
            |FILE PLAN: Exact files to create/modify + dependency order + why
            |IMPLEMENTATION STEPS: Small reversible atomic steps (loading/empty/error/retry states)
            |EDGE CASES: blank, whitespace, max-length, unicode/emoji, duplicate, offline, permission denied, timeout, quota exceeded, 320/768/1280px
            |VERIFICATION: Automated JUnit/Node tests + manual check + compileDebugKotlin/testDebugUnitTest
            |LANDING COPY & AD ANGLES: Hook(0-3s)/Body/CTA tied ONLY to shipped features (unbuilt = ROADMAP - DO NOT ADVERTISE)
            |DEPENDENCIES & ROLLBACK: Exact deps (VERIFY if unsure) + safe schema/commit rollback steps
            |EVOLUTION NOTE: What worked, what failed, upgrade next, safe back-port | Model Pool: $pool
        """.trimMargin()
    }

    fun buildFeatureContract(feature: String, shipped: Boolean): String {
        val f = feature.trim().ifBlank { "Unnamed Feature" }
        val adBlock = if (shipped) {
            "Hook(0-3s): \"$f is live on V.I.C.H.I!\" | Angle 1: Speed & automation | Angle 2: Offline reliability | Formats: 9:16 / 1:1 / 16:9 safe zones"
        } else {
            "ROADMAP - DO NOT ADVERTISE (not shipped yet; zero unbuilt claims allowed)"
        }
        return """
            |CROSS-LINKING CONTRACT: $f
            |(a) Code/Schema Changes: List exact Kotlin/JS/Room/Manifest diffs (minimal & reversible)
            |(b) Shared Types / API Contract: Match @JavascriptInterface <-> JS calls & error codes
            |(c) QA / Edge-Case Checklist: [ ] blank [ ] max-length [ ] unicode [ ] duplicate [ ] offline [ ] perm-denied [ ] timeout [ ] quota [ ] back-button [ ] 320/768/1280px [ ] contrast
            |(d) Landing Copy & Ad Angles: $adBlock
            |(e) Dependency & Rollback Note: Revert commit/migration safely if CI fails
        """.trimMargin()
    }

    fun scoreCritic6D(text: String, medium: String = "CODE"): String {
        val t = text.trim()
        val l = t.lowercase()
        val m = medium.uppercase()
        val words = t.split(Regex("""\s+""")).filter { it.isNotBlank() }.size
        val isMedia = m in listOf("IMAGE", "VIDEO", "AUDIO", "VOICE", "EDIT")

        val clarity = when { words < 6 -> 4; words <= 11 -> 6; words in 12..140 -> 9; words <= 260 -> 8; else -> 7 }
        val specificity = (4 +
            (if (Regex("""\b(\d+mm|lens|fps|bpm|dp|px|ms|p95|9:16|16:9|1:1|api|room|json|kotlin|verify|test)\b""").containsMatchIn(l)) 3 else 0) +
            (if (Regex("""["\u201C][^"\u201D]{2,}["\u201D]|contract|schema|formula|shot\s*\d""").containsMatchIn(l)) 2 else 0)).coerceIn(1, 10)
        val consistency = (5 +
            (if (Regex("""\b(kit|locked|seed|reference|turnaround|contract|adr|shared|sync|single)\b""").containsMatchIn(l)) 4 else 0)).coerceIn(1, 10)
        val errorRisk = (5 +
            (if (Regex("""\b(error|fallback|retry|edge|timeout|offline|rollback|guard|validate|null|permission|quota|negative)\b""").containsMatchIn(l)) 4 else 0) -
            (if (Regex("""\b(no\s+blur|todo|tbd|maybe|probably)\b""").containsMatchIn(l)) 2 else 0)).coerceIn(1, 10)
        val modelFit = (5 +
            (if (Regex("""\b(gemini-|claude-|lyria-|veo|nano-banana|transcribe|media3|vosk)\b""").containsMatchIn(l)) 4 else 0)).coerceIn(1, 10)
        val platformFit = if (isMedia) {
            (5 + (if (Regex("""\b(9:16|16:9|1:1|4k|1080p|safe\s*zone|loop|duration|\d+s)\b""").containsMatchIn(l)) 4 else 0)).coerceIn(1, 10)
        } else {
            (5 + (if (Regex("""\b(android|webview|compose|320|768|1280|mobile|sdk|ci|junit)\b""").containsMatchIn(l)) 4 else 0)).coerceIn(1, 10)
        }

        val scores = linkedMapOf(
            "clarity" to clarity, "specificity" to specificity, "consistency" to consistency,
            "errorRisk" to errorRisk, "modelFit" to modelFit, "platformFit" to platformFit
        )
        val hints = JSONArray()
        if (clarity < 8) hints.put("Clarity: keep concise structured bullets (12-140 words core).")
        if (specificity < 8) hints.put("Specificity: add concrete lens/ratio/API/schema/test details & quote key terms.")
        if (consistency < 8) hints.put("Consistency: attach Consistency Kit / locked block / shared contract.")
        if (errorRisk < 8) hints.put("ErrorRisk: add fallback, edge cases, rollback & remove vague/TODO/negation-only words.")
        if (modelFit < 8) hints.put("ModelFit: name exact verified primary + fallback model.")
        if (platformFit < 8) hints.put(if (isMedia) "PlatformFit: specify 9:16/1:1/16:9, duration & safe zones." else "PlatformFit: specify Android SDK/Compose/mobile constraints & CI test.")

        val passedAll = scores.values.all { it >= 8 }
        val weakest = scores.minByOrNull { it.value }?.key ?: "none"
        return JSONObject()
            .put("medium", m).put("passedAll", passedAll).put("weakest", weakest)
            .put("scores", JSONObject(scores as Map<*, *>))
            .put("rewriteHints", hints)
            .put("biggestImprovement", if (passedAll) "All 6 dimensions >= 8/10." else "Raise '$weakest' to >= 8/10 first.")
            .toString()
    }

    fun routeJson(raw: String): String {
        val plan = detectModes(raw)
        return JSONObject()
            .put("taskType", plan.taskType)
            .put("depth", plan.depth.name)
            .put("cleanInput", plan.cleanInput)
            .put("kernel", plan.kernel)
            .put("modes", JSONArray(plan.modes.map { it.tag }))
            .put("pool", JSONArray(modelPoolFor(plan.taskType)))
            .toString()
    }
}

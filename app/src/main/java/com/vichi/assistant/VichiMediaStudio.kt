package com.vichi.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object VichiMediaStudio {
    data class ValidationReport(val ok: Boolean, val score: Int, val passedCount: Int, val issues: List<String>, val autoFixed: String)

    fun normalizeMedium(raw: String): String {
        val l = raw.lowercase()
        return when {
            l.contains("video") || l.contains("reel") || l.contains("shot") -> "VIDEO"
            l.contains("music") || l.contains("audio") || l.contains("song") || l.contains("loop") -> "AUDIO"
            l.contains("voice") || l.contains("tts") || l.contains("dub") || l.contains("narration") -> "VOICE"
            l.contains("edit") || l.contains("post") || l.contains("cut") || l.contains("color") -> "EDIT"
            else -> "IMAGE"
        }
    }

    fun primaryModelFor(medium: String): Pair<String, String> = when (normalizeMedium(medium)) {
        "VIDEO" -> "gemini-4-live / video-capable Gemini" to "gemini-omni-1.2-flash"
        "AUDIO" -> "lyria-4" to "gemini-pro-latest"
        "VOICE" -> "gemini-3.8-flash-tts" to "gemini-3.8-flash-lite-tts"
        "EDIT" -> "Media3 Transformer + gemini-nano-banana-3" to "gemini-3.1-flash-image"
        else -> "gemini-nano-banana-3" to "gemini-nano-banana-2.1"
    }

    fun validatePrompt(medium: String, prompt: String, model: String = ""): ValidationReport {
        val m = normalizeMedium(medium)
        val p = prompt.trim()
        val l = p.lowercase()
        val chosenModel = model.ifBlank { primaryModelFor(m).first }.lowercase()
        val issues = mutableListOf<String>()
        val words = p.split(Regex("""\s+""")).filter { it.isNotBlank() }.size

        // 1. Too many beats/ideas
        if (Regex("""\b(and\s+then|after\s+that|meanwhile|suddenly)\b""").findAll(l).count() >= 2)
            issues.add("#1 Split multi-beat prompt into separate shots/generations.")
        // 2. Negation-only trap
        val hasNeg = Regex("""\b(no\s+blur|no\s+text|no\s+watermark|no\s+grain|don't|do\s+not|without\s+\w+|avoid\s+\w+)\b""").containsMatchIn(l)
        val hasPos = Regex("""\b(sharp|crisp|clean|natural|detailed|focused|balanced)\b""").containsMatchIn(l)
        if (hasNeg && !hasPos) issues.add("#2 Negation-only wording found: add positive framing + move bans to Negative field.")
        // 3. Vague style
        if (m in listOf("IMAGE", "VIDEO") && !Regex("""\b(\d+mm|lens|wide|medium|close-up|golden\s*hour|softbox|rim\s*light|neon|overcast|grain|matte|glossy|texture|push\s*in|tracking|handheld|pan|tilt|drone|rack\s*focus)\b""").containsMatchIn(l))
            issues.add("#3 Vague style: specify shot size, lens/movement, lighting, and texture.")
        // 4. Character consistency
        if (Regex("""\b(series|episode|scene\s*\d|same\s+character|turnaround)\b""").containsMatchIn(l) && !Regex("""\b(locked|reference|sheet|card|seed)\b""").containsMatchIn(l))
            issues.add("#4 Character drift risk: attach Consistency Kit (card + turnaround + seed).")
        // 5. Bad anatomy/hands/text
        if (Regex("""\b(holding\s+sign|hands\s+close|six\s+fingers|text\s+on\s+shirt)\b""").containsMatchIn(l))
            issues.add("#5 Anatomy/text risk: simplify hand pose and fix text in post.")
        // 6. Scene inconsistency
        if (m == "VIDEO" && Regex("""\b(sequence|continuation|next\s+scene)\b""").containsMatchIn(l) && !Regex("""\b(first|last|frame|extension|reference)\b""").containsMatchIn(l))
            issues.add("#6 Scene drift risk: lock first/last frame or use scene extension.")
        // 7. Audio mismatch
        if (m == "VIDEO" && Regex("""\b(dialogue|speak|talk|sing|whisper)\b""").containsMatchIn(l) && !Regex("""\b(native|post|ambience|tone|pace)\b""").containsMatchIn(l))
            issues.add("#7 Audio mismatch: specify native vs post audio, ambience, tone & pace.")
        // 8. On-screen text errors
        if (m == "VIDEO" && Regex("""\b(text\s+overlay|caption|subtitle|written\s+words|title\s+card)\b""").containsMatchIn(l))
            issues.add("#8 On-screen text risk: render text in post-production, not in generator.")
        // 9. Overstuffed multi-person shot
        if (Regex("""\b([4-9]|\d{2})\s+(people|persons|characters|fighters)\b|crowd\s+fight|group\s+choreography""").containsMatchIn(l))
            issues.add("#9 Overstuffed multi-person shot: split into individual shots.")
        // 10. Model feature mismatch
        if (m == "IMAGE" && Regex("""\b(layers?|transparent|alpha|svg|8k)\b""").containsMatchIn(l) && !chosenModel.contains("nano-banana-3"))
            issues.add("#10 Feature mismatch: layers/alpha/SVG/8K require gemini-nano-banana-3 (or VERIFY).")
        // 11. Fallback presence note (checked cleanly at package level)
        if (primaryModelFor(m).second.isBlank()) issues.add("#11 Missing fallback model.")
        // 12. Prompt too long core (>95 words)
        if (m in listOf("IMAGE", "VIDEO") && words > 95)
            issues.add("#12 Core prompt too long ($words words): keep core 70-80 words and layer details.")

        var fixed = p
        if (hasNeg && !hasPos) {
            fixed = fixed.replace(Regex("""(?i)\b(no\s+blur|without\s+blur|no\s+noise)\b"""), "razor-sharp focus, clean texture")
                .replace(Regex("""(?i)\b(no\s+text|without\s+text)\b"""), "clean uncluttered surface").replace(Regex("""(?i)\b(no\s+watermark|without\s+watermark)\b"""), "clean unmarked frame").replace(Regex("""(?i)\b(no\s+grain|without\s+grain)\b"""), "clean smooth digital finish")
        }
        val score = (10 - issues.size).coerceIn(1, 10)
        return ValidationReport(issues.isEmpty(), score, 12 - issues.size, issues, fixed)
    }

    fun buildPackageJson(medium: String, idea: String, ratio: String = "9:16", duration: String = "8s", kit: JSONObject? = null): String {
        val m = normalizeMedium(medium)
        val cleanIdea = idea.trim().ifBlank { "cinematic subject" }
        val (primary, fallback) = primaryModelFor(m)
        val locked = kit?.optString("lockedBlock", "")?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
        val negDefault = "blurry, deformed hands, extra fingers, garbled text, watermark, oversaturated plastic skin, flicker"
        val variants = JSONObject()
        val tech = JSONObject().put("medium", m).put("ratio", ratio).put("duration", duration).put("seed", "LOCKED_OR_LOG_SEED").put("primary", primary).put("fallback", fallback)

        when (m) {
            "IMAGE" -> {
                variants.put("safe", "Editorial photorealistic medium shot, eye-level, \"$cleanIdea\"$locked, clean balanced studio background, softbox key light, 50mm lens, natural skin and fabric texture, restrained color grading, crisp commercial detail, $ratio.")
                variants.put("bold", "Cinematic low-angle hero portrait, \"$cleanIdea\"$locked, atmospheric moody background, dramatic cyan-gold rim light, 35mm anamorphic lens, subtle film grain, deep contrast palette, ultra-sharp focal plane, $ratio.")
                variants.put("experimental", "High-fashion surreal double-exposure framing, \"$cleanIdea\"$locked, minimalist geometric backdrop, hard prism neon edge light, 85mm shallow depth of field, tactile matte finish, bold split-complementary color, $ratio.")
                tech.put("resolution", "2K/4K (8K/alpha/layers supported on gemini-nano-banana-3)")
            }
            "VIDEO" -> {
                variants.put("safe", "\"$cleanIdea\"$locked performing one clear steady action, clean modern setting, medium shot, slow smooth push in, soft natural key light, crisp cinematic realism, native subtle ambience audio, $duration, $ratio safe zone.")
                variants.put("bold", "\"$cleanIdea\"$locked performing one sharp decisive motion, dramatic urban night setting, low-angle tracking shot, whip-pan reveal into rim light, high-contrast filmic grade, punchy SFX post-ready, $duration, $ratio safe zone.")
                variants.put("experimental", "\"$cleanIdea\"$locked moving gently across reflective space, abstract architectural setting, tight close-up rack focus into slow pull out, moody neon haze, stylized 24fps arc, layered ambient drone audio, $duration, $ratio.")
                tech.put("shotList", JSONArray().put("Shot 1 (0-3s): hook action, medium/close, push in, ambience").put("Shot 2 (3-6s): main beat, tracking move, cut on action").put("Shot 3 (6-8s): payoff frame, lock logo, render text in post"))
            }
            "AUDIO" -> {
                variants.put("safe", "Modern ambient electronic, calm focused mood, 92 BPM, A minor, warm analog pads + soft pluck + muted kick, intro-build-chorus-outro, instrumental, clean 0-3s hook/3-10s lift/10-30s resolve, seamless loop, $duration.")
                variants.put("bold", "Hybrid cinematic trap-synth, energetic determined mood, 128 BPM, D minor, brass stabs + punchy sub + crisp hats, sharp build-drop-bridge-outro, clean master headroom, strong 0-3s impact, $duration.")
                variants.put("experimental", "Organic lo-fi glitch percussion with bowed cello harmonics, mysterious mood, 108 BPM, F# minor, sparse shifting groove, evolving texture arc, seamless loop, $duration.")
            }
            "VOICE" -> {
                variants.put("safe", "Warm baritone narrator, 28-38 range, natural Pakistani Urdu / Roman Urdu accent, [calm] steady empathetic emotion, measured pace, close condenser mic dry room, clear pauses between beats, clean broadcast delivery.")
                variants.put("bold", "Confident crisp creator voice, 22-30 range, bilingual Urdu-English mix, energetic focused tone with deliberate emphasis, brisk punchy pace, studio podcast mic, tight beat-by-beat rhythm.")
                variants.put("experimental", "Intimate late-night storyteller, soft textured voice, [whisper] opening rising into [warm] clarity, slow reflective pauses, close-proximity room warmth, conversational cinema feel.")
            }
            else -> {
                variants.put("safe", "Order: rough cut -> rhythm -> color -> sound design -> text -> export. Match cuts on action, normalize FPS/color space, duck music under voice (-12dB), keep EDL with prompt/model/seed/take.")
                variants.put("bold", "Order: high-impact 1.5s hook rough cut -> beat-synced jump cuts -> teal-amber grade -> layered risers/whooshes -> bold safe-zone post captions -> 1080p export, EDL logged.")
                variants.put("experimental", "Order: J-cut/L-cut audio-led rough cut -> asymmetric rhythm pause -> desaturated monochrome + single cyan accent -> minimal foley tension -> clean kinetic title in post -> export.")
            }
        }
        val report = validatePrompt(m, variants.getString("safe"), primary)
        val qa = JSONArray().apply { report.issues.forEach { put(it) } }
        return JSONObject()
            .put("medium", m).put("primaryModel", primary).put("fallbackModel", fallback)
            .put("variants", variants).put("negative", negDefault).put("technical", tech)
            .put("kitApplied", kit != null && locked.isNotBlank())
            .put("validator", JSONObject().put("ok", report.ok).put("score", report.score).put("passed", report.passedCount).put("issues", qa))
            .toString()
    }
}

object VichiConsistencyVault {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vichi_consistency_kits", Context.MODE_PRIVATE)
    fun saveKit(ctx: Context, name: String, jsonStr: String): Boolean {
        val k = name.trim().lowercase().replace(Regex("""[^a-z0-9_-]+"""), "_")
        if (k.isBlank()) return false
        return try {
            val o = JSONObject(jsonStr)
            o.put("name", name.trim()).put("updatedAt", System.currentTimeMillis())
            prefs(ctx).edit().putString(k, o.toString()).apply(); true
        } catch (_: Exception) { false }
    }
    fun getKit(ctx: Context, name: String): JSONObject? {
        val k = name.trim().lowercase().replace(Regex("""[^a-z0-9_-]+"""), "_")
        val raw = prefs(ctx).getString(k, null) ?: return null
        return try { JSONObject(raw) } catch (_: Exception) { null }
    }
    fun listJson(ctx: Context): String {
        val arr = JSONArray()
        for ((_, v) in prefs(ctx).all) try { arr.put(JSONObject(v as String)) } catch (_: Exception) {}
        return arr.toString()
    }
    fun deleteKit(ctx: Context, name: String): Boolean {
        val k = name.trim().lowercase().replace(Regex("""[^a-z0-9_-]+"""), "_")
        prefs(ctx).edit().remove(k).apply(); return true
    }
}

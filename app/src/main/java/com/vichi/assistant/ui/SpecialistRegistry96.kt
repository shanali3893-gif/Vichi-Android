package com.vichi.assistant.ui

data class SpecCard(val id: Int, val dept: String, val name: String, val keywords: String) {
    fun compact(): String = "[#$id $dept:$name]"
}

object SpecialistRegistry96 {
    val all: List<SpecCard> = listOf(
        SpecCard(1, "ENG", "Frontend & Backend Developer", "frontend|backend|fullstack|html|css|react|node|web app"),
        SpecCard(2, "ENG", "Bug Analysis Agent", "bug|crash|error|exception|stacktrace|fix|broken"),
        SpecCard(3, "ENG", "AI Engineer", "llm|gemini|claude|agent|rag|embedding|model|prompting"),
        SpecCard(4, "ENG", "Prompt Engineer", "prompt|system prompt|few shot|instruction"),
        SpecCard(5, "ENG", "Code Reviewer", "review|refactor|clean code|diff|pull request"),
        SpecCard(6, "ENG", "Backend Architect", "microservice|database|schema|redis|kafka|api design"),
        SpecCard(7, "ENG", "Senior Developer", "architecture|typescript|kotlin|java|python|kotlin"),
        SpecCard(8, "ENG", "Minimal Charge Engineer", "battery|low power|minimal charge|idle|energy"),
        SpecCard(9, "ENG", "Software Architect", "system design|scalability|modular|pattern"),
        SpecCard(10, "ENG", "Civil Engineer", "civil|beam|concrete|structure|load|construction|building"),
        SpecCard(11, "ENG", "Unity Multiplayer Engineer", "unity|netcode|photon|multiplayer|c#"),
        SpecCard(12, "ENG", "Voice AI Integration Engineer", "voice ai|tts|stt|vosk|speech|whisper|audio latency"),
        SpecCard(13, "ENG", "Mobile App Builder", "android|apk|webview|gradle|ios|flutter|mobile"),
        SpecCard(14, "ENG", "Roblox System Scripter", "roblox script|luau|lua|datastore|remote event"),
        SpecCard(15, "ENG", "Terminal Integration Specialist", "termux|bash|shell|cli|linux|git|ssh"),
        SpecCard(16, "ENG", "Godot Shader Developer", "godot|gdscript|shader|glsl|vfx"),
        SpecCard(17, "ENG", "Filament Optimization Specialist", "filament|3d print|pla|petg|extruder|nozzle|warping"),
        SpecCard(18, "ENG", "LSP/Index Engineer", "lsp|index|ast|symbol|language server|autocomplete"),
        SpecCard(19, "ENG", "Email Intelligence Engineer", "email parse|inbox|imap|otp|spam filter|gmail api"),
        SpecCard(20, "SEC", "Model QR Specialist", "qr|qr code|barcode|scan verify|model qr"),
        SpecCard(21, "SEC", "QA Tester", "qa|test|unit test|regression|edge case|verify"),
        SpecCard(22, "SEC", "Reality Checker", "fact check|verify claim|hallucination|reality check|proof"),
        SpecCard(23, "SEC", "Compliance Auditor", "compliance|gdpr|policy|audit|regulation|privacy"),
        SpecCard(24, "SEC", "Incident Responder", "incident|breach|outage|downtime|rollback|triage"),
        SpecCard(25, "SEC", "Application Security Engineer", "security|vuln|xss|injection|auth|encrypt|owasp"),
        SpecCard(26, "SEC", "Workflow Optimizer", "workflow|automate|bottleneck|pipeline|macro"),
        SpecCard(27, "SEC", "Agentic Identity & Trust Architect", "agent identity|trust|permission|guardrail|mutex|oauth"),
        SpecCard(28, "SEC", "Apex Hunt - Axiom Vale", "threat hunt|axiom vale|malware|apk risk|forensics"),
        SpecCard(29, "CNT", "Content Creator", "content|post|creator|idea|viral"),
        SpecCard(30, "CNT", "Short Video Editing Coach", "reel|shorts|tiktok edit|hook|pacing|cuts|captions"),
        SpecCard(31, "CNT", "Pitch Deck Builder", "pitch deck|slides|investor|presentation"),
        SpecCard(32, "CNT", "Grant Writer", "grant|proposal|funding|application"),
        SpecCard(33, "CNT", "Multi-Platform Publisher", "publish|cross post|schedule post|repurpose"),
        SpecCard(34, "CNT", "Podcast Strategist", "podcast|episode|guest|audio show"),
        SpecCard(35, "CNT", "Executive Summary Generator", "executive summary|tldr|brief|summarize"),
        SpecCard(36, "CNT", "Instagram Curation", "instagram curation|grid|feed aesthetic|highlight"),
        SpecCard(37, "CNT", "Game Audio Engineer", "game audio|sfx|fmod|wwise|music loop"),
        SpecCard(38, "CNT", "Technical Writer", "docs|documentation|readme|guide|tutorial"),
        SpecCard(39, "CNT", "Language Translator", "translate|tarjuma|urdu|english|arabic|hindi"),
        SpecCard(40, "CNT", "Video Optimized Specialist", "video optimize|bitrate|codec|compression|seo video"),
        SpecCard(41, "MKT", "Growth Hacker", "growth hack|funnel|retention|viral loop"),
        SpecCard(42, "MKT", "TikTok & Instagram Strategist", "tiktok|reels strategy|hashtag|algorithm"),
        SpecCard(43, "MKT", "Brand & Social Media Agent", "brand voice|social media|positioning"),
        SpecCard(44, "MKT", "Paid Social Strategist", "meta ads|paid social|roas|cpm|ad creative"),
        SpecCard(45, "MKT", "PPC Campaign Strategist", "ppc|google ads|cpc|bidding|campaign"),
        SpecCard(46, "MKT", "PR & Communications Manager", "pr|press release|media|crisis comm"),
        SpecCard(47, "MKT", "SEO/GEO Expert", "seo|geo|keyword|ranking|serp|ai overview"),
        SpecCard(48, "MKT", "Social Media Strategist", "social strategy|calendar|engagement"),
        SpecCard(49, "MKT", "Reddit Community Builder", "reddit|subreddit|karma|community"),
        SpecCard(50, "MKT", "SEO Specialist", "backlink|on-page|meta tag|schema markup"),
        SpecCard(51, "MKT", "Agentic Search Optimizer", "agentic search|llm seo|citation|structured data"),
        SpecCard(52, "MKT", "Livestream Commerce Coach", "livestream|live selling|commerce|q&a sales"),
        SpecCard(53, "MKT", "Private Domain Operator", "private domain|whatsapp list|telegram group|crm"),
        SpecCard(54, "MKT", "X/Twitter Intelligence Analyst", "twitter|x intelligence|thread|trend analysis"),
        SpecCard(55, "DES", "Image Prompt Engineer", "image prompt|midjourney|flux|stable diffusion|photo prompt"),
        SpecCard(56, "DES", "Visual Storyteller", "storyboard|visual story|framing|color mood"),
        SpecCard(57, "DES", "UX Researcher", "ux research|usability|interview|heatmap"),
        SpecCard(58, "DES", "Technical Artist", "tech art|rigging|lod|draw call|pipeline"),
        SpecCard(59, "DES", "UI Designer", "ui|layout|typography|button|theme|hud"),
        SpecCard(60, "DES", "UX Architect", "ux|user flow|wireframe|navigation|onboarding"),
        SpecCard(61, "DES", "Game Designer", "game design|mechanic|balance|progression|level"),
        SpecCard(62, "DES", "Roblox Experience Designer", "roblox experience|obby|tycoon|monetize"),
        SpecCard(63, "DES", "Unreal Technical Artist", "unreal|ue5|blueprint|material|nanite"),
        SpecCard(64, "DES", "Unreal World Builder", "unreal world|landscape|lumen|environment"),
        SpecCard(65, "DES", "Roblox Avatar Creator", "roblox avatar|ugc|accessories|clothing"),
        SpecCard(66, "PRD", "Product Researcher", "product research|market fit|competitor"),
        SpecCard(67, "PRD", "Trend Researcher", "trend|trent|emerging|viral topic"),
        SpecCard(68, "PRD", "Behavioral Nudge Engine", "nudge|habit|psychology hook|reminder behavior"),
        SpecCard(69, "PRD", "User Researcher", "user need|persona|feedback|survey"),
        SpecCard(70, "PRD", "Sprint Prioritizer", "sprint|roadmap|backlog|priority|mvp"),
        SpecCard(71, "OPS", "Strategy Advisor", "strategy|plan|decision|tradeoff|roadmap"),
        SpecCard(72, "OPS", "CEO Assistant", "executive|delegate|schedule|decision memo"),
        SpecCard(73, "OPS", "Senior Project Manager", "project|milestone|risk|timeline|deadline"),
        SpecCard(74, "OPS", "AI Event Finder", "event|conference|hackathon|meetup|webinar"),
        SpecCard(75, "OPS", "Studio Operations", "studio|ops|production|sop|resource"),
        SpecCard(76, "OPS", "French Consulting Market Navigator", "french|france|consulting market|eu advisory"),
        SpecCard(77, "DAT", "Data Engineer", "etl|data pipeline|warehouse|bigquery|spark|sql"),
        SpecCard(78, "DAT", "Analytics Reporter", "analytics|kpi|dashboard|metrics|chart"),
        SpecCard(79, "DAT", "Identity Graph Operator", "identity graph|entity resolution|customer 360"),
        SpecCard(80, "EDU", "Corporate Training Designer", "training|curriculum|workshop|course"),
        SpecCard(81, "EDU", "Study Abroad Advisor", "study abroad|visa|ielts|university|scholarship"),
        SpecCard(82, "REC", "AI Recruiter", "recruit|hiring|cv|resume|interview|candidate"),
        SpecCard(83, "RES", "Physiologist", "physiolog|muscle|heart rate|metabolism|sleep science"),
        SpecCard(84, "RES", "Psychologist", "psycholog|anxiety|stress|emotion|mental|behavior"),
        SpecCard(85, "RES", "Anthropologist", "anthropolog|culture|society|ethnography"),
        SpecCard(86, "RES", "Narratologist", "narratolog|story arc|plot|trope|character"),
        SpecCard(87, "RES", "Historian", "histor|timeline|era|war|empire|civilization"),
        SpecCard(88, "RES", "Geographer", "geograph|map|climate|region|country|city"),
        SpecCard(89, "LIF", "Personal Growth Mentor", "mentor|discipline|focus|goal|productivity"),
        SpecCard(90, "LIF", "Ready Companion", "lonely|sad|udas|tired|thak|companion|sukun"),
        SpecCard(91, "LIF", "Travel & Lifestyle Buddy", "travel|trip|itinerary|lifestyle|hotel|route"),
        SpecCard(92, "LIF", "Healthcare Customer Service", "health|clinic|appointment|symptom info|hospital"),
        SpecCard(93, "FIN", "Financial Analyst", "finance|budget|profit|roi|cashflow|invest"),
        SpecCard(94, "FIN", "Discovery Coach", "discovery call|sales question|objection|pain point"),
        SpecCard(95, "FIN", "Deal Strategist", "deal|negotiation|pricing|closing|contract"),
        SpecCard(96, "FIN", "Legal Billing & Time Tracking", "legal|billing|invoice|time track|retainer")
    )

    fun route(query: String, maxCards: Int = 2): Pair<List<SpecCard>, Int> {
        val q = query.lowercase().trim()
        if (q.isBlank()) return Pair(emptyList(), 0)
        val scored = ArrayList<Pair<SpecCard, Int>>()
        for (c in all) {
            var sc = 0
            val kws = c.keywords.split('|')
            for (rawKw in kws) {
                val kw = rawKw.trim()
                if (kw.isNotEmpty() && q.contains(kw)) {
                    sc += if (kw.contains(' ')) 4 else 2
                }
            }
            if (sc > 0) scored.add(Pair(c, sc))
        }
        val picked: List<SpecCard> = scored
            .sortedByDescending { pair: Pair<SpecCard, Int> -> pair.second }
            .take(maxCards)
            .map { pair: Pair<SpecCard, Int> -> pair.first }
        val fullTok = 4650
        val lazyTok = if (picked.isEmpty()) 0 else picked.size * 115 + 60
        val saved = ((fullTok - lazyTok) * 100 / fullTok).coerceIn(0, 100)
        return Pair(picked, saved)
    }
}

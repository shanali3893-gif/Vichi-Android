(function () {
  const SPECS = [["ENG", "Frontend & Backend Developer", "frontend|backend|fullstack|html|css|react|node|web app"], ["ENG", "Bug Analysis Agent", "bug|crash|error|exception|stacktrace|fix|broken"], ["ENG", "AI Engineer", "llm|gemini|claude|agent|rag|embedding|model|prompting"], ["ENG", "Prompt Engineer", "prompt|system prompt|few shot|instruction"], ["ENG", "Code Reviewer", "review|refactor|clean code|diff|pull request"], ["ENG", "Backend Architect", "microservice|database|schema|redis|kafka|api design"], ["ENG", "Senior Developer", "architecture|typescript|kotlin|java|python|kotlin"], ["ENG", "Minimal Charge Engineer", "battery|low power|minimal charge|idle|energy"], ["ENG", "Software Architect", "system design|scalability|modular|pattern"], ["ENG", "Civil Engineer", "civil|beam|concrete|structure|load|construction|building"], ["ENG", "Unity Multiplayer Engineer", "unity|netcode|photon|multiplayer|c#"], ["ENG", "Voice AI Integration Engineer", "voice ai|tts|stt|vosk|speech|whisper|audio latency"], ["ENG", "Mobile App Builder", "android|apk|webview|gradle|ios|flutter|mobile"], ["ENG", "Roblox System Scripter", "roblox script|luau|lua|datastore|remote event"], ["ENG", "Terminal Integration Specialist", "termux|bash|shell|cli|linux|git|ssh"], ["ENG", "Godot Shader Developer", "godot|gdscript|shader|glsl|vfx"], ["ENG", "Filament Optimization Specialist", "filament|3d print|pla|petg|extruder|nozzle|warping"], ["ENG", "LSP/Index Engineer", "lsp|index|ast|symbol|language server|autocomplete"], ["ENG", "Email Intelligence Engineer", "email parse|inbox|imap|otp|spam filter|gmail api"], ["SEC", "Model QR Specialist", "qr|qr code|barcode|scan verify|model qr"], ["SEC", "QA Tester", "qa|test|unit test|regression|edge case|verify"], ["SEC", "Reality Checker", "fact check|verify claim|hallucination|reality check|proof"], ["SEC", "Compliance Auditor", "compliance|gdpr|policy|audit|regulation|privacy"], ["SEC", "Incident Responder", "incident|breach|outage|downtime|rollback|triage"], ["SEC", "Application Security Engineer", "security|vuln|xss|injection|auth|encrypt|owasp"], ["SEC", "Workflow Optimizer", "workflow|automate|bottleneck|pipeline|macro"], ["SEC", "Agentic Identity & Trust Architect", "agent identity|trust|permission|guardrail|mutex|oauth"], ["SEC", "Apex Hunt - Axiom Vale", "threat hunt|axiom vale|malware|apk risk|forensics"], ["CNT", "Content Creator", "content|post|creator|idea|viral"], ["CNT", "Short Video Editing Coach", "reel|shorts|tiktok edit|hook|pacing|cuts|captions"], ["CNT", "Pitch Deck Builder", "pitch deck|slides|investor|presentation"], ["CNT", "Grant Writer", "grant|proposal|funding|application"], ["CNT", "Multi-Platform Publisher", "publish|cross post|schedule post|repurpose"], ["CNT", "Podcast Strategist", "podcast|episode|guest|audio show"], ["CNT", "Executive Summary Generator", "executive summary|tldr|brief|summarize"], ["CNT", "Instagram Curation", "instagram curation|grid|feed aesthetic|highlight"], ["CNT", "Game Audio Engineer", "game audio|sfx|fmod|wwise|music loop"], ["CNT", "Technical Writer", "docs|documentation|readme|guide|tutorial"], ["CNT", "Language Translator", "translate|tarjuma|urdu|english|arabic|hindi"], ["CNT", "Video Optimized Specialist", "video optimize|bitrate|codec|compression|seo video"], ["MKT", "Growth Hacker", "growth hack|funnel|retention|viral loop"], ["MKT", "TikTok & Instagram Strategist", "tiktok|reels strategy|hashtag|algorithm"], ["MKT", "Brand & Social Media Agent", "brand voice|social media|positioning"], ["MKT", "Paid Social Strategist", "meta ads|paid social|roas|cpm|ad creative"], ["MKT", "PPC Campaign Strategist", "ppc|google ads|cpc|bidding|campaign"], ["MKT", "PR & Communications Manager", "pr|press release|media|crisis comm"], ["MKT", "SEO/GEO Expert", "seo|geo|keyword|ranking|serp|ai overview"], ["MKT", "Social Media Strategist", "social strategy|calendar|engagement"], ["MKT", "Reddit Community Builder", "reddit|subreddit|karma|community"], ["MKT", "SEO Specialist", "backlink|on-page|meta tag|schema markup"], ["MKT", "Agentic Search Optimizer", "agentic search|llm seo|citation|structured data"], ["MKT", "Livestream Commerce Coach", "livestream|live selling|commerce|q&a sales"], ["MKT", "Private Domain Operator", "private domain|whatsapp list|telegram group|crm"], ["MKT", "X/Twitter Intelligence Analyst", "twitter|x intelligence|thread|trend analysis"], ["DES", "Image Prompt Engineer", "image prompt|midjourney|flux|stable diffusion|photo prompt"], ["DES", "Visual Storyteller", "storyboard|visual story|framing|color mood"], ["DES", "UX Researcher", "ux research|usability|interview|heatmap"], ["DES", "Technical Artist", "tech art|rigging|lod|draw call|pipeline"], ["DES", "UI Designer", "ui|layout|typography|button|theme|hud"], ["DES", "UX Architect", "ux|user flow|wireframe|navigation|onboarding"], ["DES", "Game Designer", "game design|mechanic|balance|progression|level"], ["DES", "Roblox Experience Designer", "roblox experience|obby|tycoon|monetize"], ["DES", "Unreal Technical Artist", "unreal|ue5|blueprint|material|nanite"], ["DES", "Unreal World Builder", "unreal world|landscape|lumen|environment"], ["DES", "Roblox Avatar Creator", "roblox avatar|ugc|accessories|clothing"], ["PRD", "Product Researcher", "product research|market fit|competitor"], ["PRD", "Trend Researcher", "trend|trent|emerging|viral topic"], ["PRD", "Behavioral Nudge Engine", "nudge|habit|psychology hook|reminder behavior"], ["PRD", "User Researcher", "user need|persona|feedback|survey"], ["PRD", "Sprint Prioritizer", "sprint|roadmap|backlog|priority|mvp"], ["OPS", "Strategy Advisor", "strategy|plan|decision|tradeoff|roadmap"], ["OPS", "CEO Assistant", "executive|delegate|schedule|decision memo"], ["OPS", "Senior Project Manager", "project|milestone|risk|timeline|deadline"], ["OPS", "AI Event Finder", "event|conference|hackathon|meetup|webinar"], ["OPS", "Studio Operations", "studio|ops|production|sop|resource"], ["OPS", "French Consulting Market Navigator", "french|france|consulting market|eu advisory"], ["DAT", "Data Engineer", "etl|data pipeline|warehouse|bigquery|spark|sql"], ["DAT", "Analytics Reporter", "analytics|kpi|dashboard|metrics|chart"], ["DAT", "Identity Graph Operator", "identity graph|entity resolution|customer 360"], ["EDU", "Corporate Training Designer", "training|curriculum|workshop|course"], ["EDU", "Study Abroad Advisor", "study abroad|visa|ielts|university|scholarship"], ["REC", "AI Recruiter", "recruit|hiring|cv|resume|interview|candidate"], ["RES", "Physiologist", "physiolog|muscle|heart rate|metabolism|sleep science"], ["RES", "Psychologist", "psycholog|anxiety|stress|emotion|mental|behavior"], ["RES", "Anthropologist", "anthropolog|culture|society|ethnography"], ["RES", "Narratologist", "narratolog|story arc|plot|trope|character"], ["RES", "Historian", "histor|timeline|era|war|empire|civilization"], ["RES", "Geographer", "geograph|map|climate|region|country|city"], ["LIF", "Personal Growth Mentor", "mentor|discipline|focus|goal|productivity"], ["LIF", "Ready Companion", "lonely|sad|udas|tired|thak|companion|sukun"], ["LIF", "Travel & Lifestyle Buddy", "travel|trip|itinerary|lifestyle|hotel|route"], ["LIF", "Healthcare Customer Service", "health|clinic|appointment|symptom info|hospital"], ["FIN", "Financial Analyst", "finance|budget|profit|roi|cashflow|invest"], ["FIN", "Discovery Coach", "discovery call|sales question|objection|pain point"], ["FIN", "Deal Strategist", "deal|negotiation|pricing|closing|contract"], ["FIN", "Legal Billing & Time Tracking", "legal|billing|invoice|time track|retainer"]];
  const SKILLS = {
    code: 'bug-analysis, architecture-design, debugging, web/app-builder, lsp-index',
    media: 'image-editing, video-gen, canvas/slides-design, social-content',
    research: 'deep-research, rag-pipeline, planning-with-files, spec-state-audit',
    growth: 'seo-audit, brainstorming, agent-orchestration, browser-use',
    ops: 'whatsapp-automation, scheduler, translator, find-skills'
  };
  const CASUAL_RX = /^(?:assalam\w*|wa\s*alaikum\w*|salam|hi+|hy+|hey+|hello|kya\s*haal|kaise\s*ho|thanks|shukriya|theek|ok|acha|haan|na|nahi|bye|good\s*(?:morning|night))[\s!.?]*$/i;

  function pickSpecs(text) {
    const t = String(text || '').trim();
    if (!t || (t.length < 28 && CASUAL_RX.test(t))) return [];
    const l = t.toLowerCase();
    const scored = [];
    for (let i = 0; i < SPECS.length; i++) {
      const s = SPECS[i], kws = s[2].split('|');
      let sc = 0;
      for (let k = 0; k < kws.length; k++) {
        const w = kws[k].trim();
        if (w && l.includes(w)) sc += (w.indexOf(' ') >= 0 ? 4 : 2);
      }
      if (sc > 0) scored.push({ s, sc });
    }
    scored.sort((a, b) => b.sc - a.sc);
    return scored.slice(0, 2).map(x => x.s);
  }

  function pickSkill(picked) {
    if (!picked.length) return '';
    const d = picked[0][0];
    if (d === 'ENG' || d === 'SEC' || d === 'DAT') return SKILLS.code;
    if (d === 'CNT' || d === 'DES') return SKILLS.media;
    if (d === 'RES' || d === 'EDU') return SKILLS.research;
    if (d === 'MKT' || d === 'PRD' || d === 'FIN') return SKILLS.growth;
    return SKILLS.ops;
  }

  let forced = null;
  function buildCard(userText) {
    const picked = forced ? [forced] : pickSpecs(userText);
    if (!picked.length) return '';
    const names = picked.map(x => `${x[0]}:${x[1]}`).join(' | ');
    const sk = pickSkill(picked);
    return `\n\n[V.I.C.H.I Master Brain — Active: ${names} | Skills: ${sk}. Verify facts, avoid guessing, give crisp actionable output.]`;
  }

  function openMasterHub(q = '') {
    let ov = document.getElementById('vmbOv');
    if (!ov) {
      ov = document.createElement('div'); ov.id = 'vmbOv';
      ov.style.cssText = 'position:fixed;inset:0;z-index:9999;background:rgba(2,8,15,.94);display:flex;align-items:center;justify-content:center;padding:12px;direction:ltr;text-align:left';
      document.body.appendChild(ov);
    }
    const draw = (filter) => {
      const fl = String(filter || '').trim().toLowerCase();
      const list = SPECS.filter(s => !fl || s[1].toLowerCase().includes(fl) || s[0].toLowerCase().includes(fl) || s[2].includes(fl));
      ov.innerHTML = `<div style="width:95%;max-width:460px;max-height:86vh;overflow:auto;background:#031321;border:1px solid #00e5ff;padding:14px;color:#d8f6ff;font-family:monospace">
        <div style="display:flex;justify-content:space-between;color:#00e5ff;font-family:Orbitron,sans-serif;font-size:12px;margin-bottom:6px"><span>MASTER BRAIN v2 // ${SPECS.length} SPECIALISTS</span><button class="hud-btn danger" id="vmbCls">X</button></div>
        <div style="font-size:10px;color:#9ed8ea;margin-bottom:6px">Teamily Ref: 90b10655-8ce1-4ed9-b642-a40d813c2962 | Mode: ${forced ? forced[1] : 'LAZY AUTO-ROUTE'}</div>
        <div style="display:flex;gap:6px;margin-bottom:8px">
          <input id="vmbSrch" dir="auto" value="${fl.replace(/"/g, '&quot;')}" placeholder="Search 96 specialists..." style="flex:1;background:#020b14;border:1px solid rgba(0,229,255,.35);color:#fff;padding:6px;font-size:11px">
          <button class="hud-btn ${!forced ? 'active' : ''}" id="vmbAuto">AUTO</button>
        </div>
        <div id="vmbList">${list.map((s) => `<div style="border:1px solid rgba(0,229,255,.2);padding:6px 8px;margin-bottom:5px;cursor:pointer;background:${forced === s ? 'rgba(0,229,255,.2)' : 'rgba(0,0,0,.3)'}" data-sr="${SPECS.indexOf(s)}"><span style="color:#ffb300;font-size:10px">[${s[0]}]</span> <b style="color:#00e5ff;font-size:11px">${s[1]}</b></div>`).join('')}</div>
      </div>`;
      ov.style.display = 'flex';
      ov.querySelector('#vmbCls').onclick = () => { ov.style.display = 'none'; };
      ov.querySelector('#vmbAuto').onclick = () => { forced = null; ov.style.display = 'none'; window.logTerminal?.('Master Brain v2: Lazy Auto-Route ON.'); };
      const si = ov.querySelector('#vmbSrch');
      si.oninput = () => {
        const v = si.value.trim().toLowerCase();
        const isR = /[\u0600-\u06FF]/.test(si.value); si.dir = isR ? 'rtl' : 'ltr';
        const sub = SPECS.filter(s => !v || s[1].toLowerCase().includes(v) || s[0].toLowerCase().includes(v) || s[2].includes(v));
        const le = ov.querySelector('#vmbList');
        if (le) {
          le.innerHTML = sub.map(s => `<div style="border:1px solid rgba(0,229,255,.2);padding:6px 8px;margin-bottom:5px;cursor:pointer;background:${forced === s ? 'rgba(0,229,255,.2)' : 'rgba(0,0,0,.3)'}" data-sr="${SPECS.indexOf(s)}"><span style="color:#ffb300;font-size:10px">[${s[0]}]</span> <b style="color:#00e5ff;font-size:11px">${s[1]}</b></div>`).join('');
          bindRows();
        }
      };
      const bindRows = () => ov.querySelectorAll('[data-sr]').forEach(el => {
        el.onclick = () => {
          forced = SPECS[+el.getAttribute('data-sr')]; ov.style.display = 'none';
          window.logTerminal?.('Master Brain Locked: ' + forced[1], 'vichi');
          window.speak?.('[warm] ' + forced[1] + ' اسپیشلسٹ موڈ آن کر دیا ہے۔', 'warm');
        };
      });
      bindRows();
    };
    draw(q);
  }

  window.VichiMasterBrain = { count: SPECS.length, pickSpecs, buildCard, openMasterHub };

  const origAsk = window.askBrain;
  window.askBrain = async function (userText) {
    if (!origAsk) return null;
    const card = buildCard(userText);
    return origAsk(card ? userText + card : userText);
  };

  const prevRun = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();
    if (/^(master\s*agent|specialists?|agents?\s*directory|squad\s*hub|team\s*agents?)/i.test(l)) {
      window.logTerminal?.('> ' + cmd, 'user'); openMasterHub();
      return window.speak?.('[warm] ماسٹر برین ٹو کھول دیا ہے، چھیانوے اسپیشلسٹس تیار ہیں۔', 'warm');
    }
    return prevRun(raw);
  };
})();

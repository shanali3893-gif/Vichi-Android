(function () {
  const DEPTS = [
    { id: 'eng', name: 'Engineering & AI (16)', kw: /code|dev|bug|api|backend|frontend|sql|python|node|typescript|mobile|app|lsp|index|terminal|architect|ai|prompt|charge/i,
      roles: 'AI Engineer, Software/Backend Architect, Senior Full-Stack Dev, Mobile App Builder, Bug Analysis & Code Reviewer, Prompt Engineer, Terminal & LSP/Index Engineer, Email Intelligence Engineer' },
    { id: 'sec', name: 'IT, Security & QA (7)', kw: /security|hack|qa|test|audit|compliance|incident|qr|workflow|axiom|hunt|trust|identity/i,
      roles: 'Application Security Engineer, Axiom Vale Threat Hunter, QA Tester, Compliance Auditor, Incident Responder, Reality Checker, Agentic Identity & Workflow Optimizer' },
    { id: 'content', name: 'Content & Creation (11)', kw: /content|script|reel|video|pitch|deck|podcast|grant|writer|translate|story|hook|repurpose|audio/i,
      roles: 'Content Creator, Short Video Editing & Optimization Coach, Pitch Deck Builder, Multi-Platform Publisher, Podcast Strategist, Technical & Grant Writer, Language Translator, Game Audio Engineer' },
    { id: 'mkt', name: 'Marketing & Growth (12)', kw: /market|seo|geo|growth|social|brand|pr|ad|ppc|reddit|twitter|x\b|tiktok|instagram|commerce|livestream|domain/i,
      roles: 'Growth Hacker, SEO/GEO & Agentic Search Specialist, Social Media & TikTok/Instagram Strategist, Brand/PR Manager, PPC & Paid Social Strategist, Reddit Community & X Intelligence Analyst, Livestream Commerce Coach' },
    { id: 'design', name: 'Design, Art & Games (11)', kw: /design|ui|ux|image|visual|art|game|unity|unreal|godot|roblox|shader|avatar|canvas|infographic/i,
      roles: 'UI/UX Architect & Researcher, Image Prompt Engineer, Visual Storyteller, Technical Artist, Game Designer, Unity Multiplayer / Unreal / Godot Shader / Roblox Experience & Avatar Developer' },
    { id: 'prod', name: 'Product & Strategy (10)', kw: /product|strategy|ceo|project|sprint|trend|nudge|event|french|operation|launch|plan/i,
      roles: 'CEO Assistant, Strategy Advisor, Senior Project Manager, Product & User Researcher, Trend Researcher, Behavioral Nudge Engine, Sprint Prioritizer, Studio Operations, AI Event Finder' },
    { id: 'fin', name: 'Finance, Legal & Sales (5)', kw: /finance|money|budget|account|deal|sales|legal|billing|contract|price/i,
      roles: 'Financial Analyst, Accounting Assistant, Deal Strategist, Sales Discovery Coach, Legal Billing & Compliance Advisor' },
    { id: 'data', name: 'Data & Analytics (4)', kw: /data|analytics|report|metric|graph|identity|sql|chart/i,
      roles: 'Data Engineer, Analytics Reporter, Identity Graph Operator, RAG Knowledge Pipeline Engineer' },
    { id: 'res', name: 'Research & Edu (7)', kw: /research|study|abroad|psych|anthropolog|histor|geograph|narrat|train|teach/i,
      roles: 'Deep Researcher, Psychologist, Anthropologist, Historian, Geographer, Narratologist, Study Abroad & Corporate Training Advisor' },
    { id: 'life', name: 'Life, Travel & Health (4)', kw: /life|health|travel|fitness|mentor|habit|companion|career|recruiting|hir/i,
      roles: 'Personal Growth Mentor, Travel & Lifestyle Buddy, Healthcare Support, AI Recruiter, Ready Companion' }
  ];
  const SKILLS_20 = '20 Official Skills: planning-with-files, find-skills, brainstorming, spec-state-audit, architecture-design, bug-analysis, web/app-builder, debugging, image-editing, video-gen, canvas/slides-design, social-content, whatsapp-automation, deep-research, rag-pipeline, seo-audit, agent-orchestration, browser-use, scheduler, translator.';

  function routeExpert(text) {
    const matched = DEPTS.filter(d => d.kw.test(text)).slice(0, 2);
    const chosen = matched.length ? matched : [DEPTS[5], DEPTS[0]];
    return chosen.map(d => `[${d.name}: ${d.roles}]`).join(' ');
  }

  let forcedDept = null;
  function openMasterHub() {
    let ov = document.getElementById('vmbOv');
    if (!ov) { ov = document.createElement('div'); ov.id = 'vmbOv'; ov.style.cssText = 'position:fixed;inset:0;z-index:9999;background:rgba(2,8,15,.93);display:flex;align-items:center;justify-content:center;padding:12px'; document.body.appendChild(ov); }
    ov.innerHTML = `<div style="width:95%;max-width:450px;max-height:86vh;overflow:auto;background:#031321;border:1px solid #00e5ff;padding:14px;color:#d8f6ff;font-family:monospace">
      <div style="display:flex;justify-content:space-between;color:#00e5ff;font-family:Orbitron,sans-serif;font-size:12px;margin-bottom:8px"><span>MASTER AGENT // 85+ SPECIALISTS</span><button class="hud-btn danger" id="vmbCls">X</button></div>
      <div style="font-size:11px;color:#9ed8ea;margin-bottom:8px">Teamily Ref ID: 90b10655-8ce1-4ed9-b642-a40d813c2962 | Mode: ${forcedDept ? forcedDept.name : 'AUTO-ROUTER'}</div>
      <button class="hud-btn ${!forcedDept ? 'active' : ''}" id="vmbAuto" style="width:100%;margin-bottom:8px">AUTO-ROUTE ALL 85+ AGENTS</button>
      ${DEPTS.map((d, i) => `<div style="border:1px solid rgba(0,229,255,.22);padding:7px;margin-bottom:6px;cursor:pointer;background:${forcedDept === d ? 'rgba(0,229,255,.18)' : 'rgba(0,0,0,.3)'}" data-md="${i}"><div style="color:#00e5ff;font-size:12px;font-weight:bold">${d.name}</div><div style="font-size:10px;color:#9ed8ea;margin-top:2px">${d.roles}</div></div>`).join('')}
    </div>`;
    ov.style.display = 'flex';
    ov.querySelector('#vmbCls').onclick = () => { ov.style.display = 'none'; };
    ov.querySelector('#vmbAuto').onclick = () => { forcedDept = null; ov.style.display = 'none'; window.logTerminal?.('Master Brain: Auto-Route ON.'); };
    ov.querySelectorAll('[data-md]').forEach(el => {
      el.onclick = () => { forcedDept = DEPTS[+el.getAttribute('data-md')]; ov.style.display = 'none'; window.logTerminal?.('Master Brain Locked: ' + forcedDept.name, 'vichi'); window.speak?.('[warm] ' + forcedDept.name + ' اسپیشلسٹ موڈ آن کر دیا ہے۔', 'warm'); };
    });
  }

  const origAsk = window.askBrain;
  window.askBrain = async function (userText) {
    if (!origAsk) return null;
    const spec = forcedDept ? `[${forcedDept.name}: ${forcedDept.roles}]` : routeExpert(userText);
    const enriched = `${userText}\n\n[V.I.C.H.I Master Brain Active Specialists: ${spec} | ${SKILLS_20} Give crisp, high-level actionable output.]`;
    return origAsk(enriched);
  };

  const prevRun = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();
    if (/^(master\s*agent|specialists?|agents?\s*directory|squad\s*hub|team\s*agents?)/i.test(l)) {
      window.logTerminal?.('> ' + cmd, 'user'); openMasterHub();
      return window.speak?.('[warm] ماسٹر ایجنٹ ڈائریکٹری کھول دی ہے، پچاسی سے زائد اسپیشلسٹس تیار ہیں۔', 'warm');
    }
    return prevRun(raw);
  };
})();

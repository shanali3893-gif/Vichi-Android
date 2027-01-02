(function () {
  const MEM2_KEY = 'vichi_mem_v2', OBS_KEY = 'vichi_observer_v1';
  const loadMem2 = () => JSON.parse(localStorage.getItem(MEM2_KEY) || '{"facts":[]}');
  const saveMem2 = (m) => { m.facts = m.facts.slice(-30); localStorage.setItem(MEM2_KEY, JSON.stringify(m)); };
  const loadObs = () => Object.assign({ count: 0, ver: 1, cmds: {} }, JSON.parse(localStorage.getItem(OBS_KEY) || '{}'));
  const getCfg = () => { try { return JSON.parse(localStorage.getItem('vichi_config_v1') || '{}'); } catch { return {}; } };
  const getPro = () => { try { return JSON.parse(localStorage.getItem('vichi_pro_cfg_v1') || '{}'); } catch { return {}; } };
  const log = (t, ty = 'vichi') => window.logTerminal && window.logTerminal(t, ty);
  const say = (u, e = 'calm') => window.speak && window.speak(u, e);

  // Headroom Compressor: trims history bloat to save 60-80% tokens
  function headroomCompress(hist) {
    return (hist || []).slice(-10).map(m => ({
      role: m.role === 'user' ? 'user' : 'model',
      parts: [{ text: String(m.text || '').replace(/\s+/g, ' ').slice(0, 420) }]
    }));
  }

  // Task Observer: learns frequent habits & upgrades skill level
  function observeTask(cmd) {
    const o = loadObs();
    o.count++;
    const key = cmd.toLowerCase().split(/\s+/).slice(0, 2).join(' ');
    o.cmds[key] = (o.cmds[key] || 0) + 1;
    o.ver = 1 + Math.floor(o.count / 15);
    localStorage.setItem(OBS_KEY, JSON.stringify(o));
  }

  const stripTags = (s) => String(s || '').replace(/\[(calm|warm|empathetic|curious|cheerful|serious|soft)\]/gi, '').replace(/\s+/g, ' ').trim();
  const cleanUserPrompt = (s) => String(s || '').replace(/\n\n\[(V\.I\.C\.H\.I Master Brain|Active Custom Agent)[\s\S]*/g, '').trim();
  function saveTurn(cleanU, disp, tag, col) {
    try {
      const m = Object.assign({ history: [], lastMood: 'peaceful' }, JSON.parse(localStorage.getItem('vichi_memory_v1') || '{}'));
      m.history.push({ role: 'user', text: cleanU }, { role: 'model', text: disp });
      m.history = m.history.slice(-14);
      localStorage.setItem('vichi_memory_v1', JSON.stringify(m));
      const cnt = (parseInt(localStorage.getItem('vichi_turn_cnt') || '0', 10) || 0) + 1;
      localStorage.setItem('vichi_turn_cnt', String(cnt));
      if (cnt % 10 === 0 && navigator.onLine && window.VichiAI && m.history.length >= 6) {
        const snippet = m.history.slice(-10).map(x => `${x.role}: ${x.text}`).join('\n');
        VichiAI.askText(`Extract 1-3 permanent user preferences, goals, or personal facts from this chat. Return ONLY JSON array of short strings (e.g. ["User likes anime in Hindi"]). If none, return [].\n${snippet}`, { jsonMode: true, lane: 'BACKGROUND' }).then(raw => {
          try {
            const arr = JSON.parse(String(raw || '').replace(/```json|```/g, '').trim());
            if (Array.isArray(arr) && arr.length) {
              const m2 = loadMem2();
              arr.forEach(f => { const s = String(f || '').trim(); if (s.length > 4 && !/\b(otp|pin|password|api\s*key|sk-|aiza|reminder\s*set|sent\s*message|opened\s+app)\b/i.test(s) && !m2.facts.includes(s)) m2.facts.push(s); });
              m2.facts = m2.facts.slice(-40); localStorage.setItem(MEM2_KEY, JSON.stringify(m2));
              log('[Memory Consolidated] ' + arr.join(' | '), 'vichi');
            }
          } catch {}
        });
      }
    } catch {}
    const vn = document.getElementById('valNet'); if (vn) vn.textContent = tag;
    const bb = document.getElementById('brainBadge'); if (bb) { bb.textContent = 'BRAIN: ' + tag; bb.style.color = col; }
  }

  // Unified Multi-Model AI Gateway with Quota/429/503 Cooldown Auto-Rotation
  const aiCooldown = new Map();
  const GEMINI_POOL = ['gemini-3.5-flash-lite', 'gemini-helium', 'gemini-3.8-flash', 'gemini-4-hydrogen', 'gemini-2.5-flash-lite'];
  const IMAGE_POOL = ['gemini-nano-banana-3', 'gemini-nano-banana-2.1', 'gemini-3.1-flash-image', 'gemini-2.5-flash-image'];
  const CODING_POOL = ['gemini-4-carbon', 'gemini-helium', 'gemini-4-hydrogen', 'gemini-3.8-flash', 'gemini-3.5-flash-lite'];
  const RESEARCH_POOL = ['gemini-helium', 'gemini-4-carbon', 'gemini-3.8-flash', 'gemini-4-hydrogen', 'gemini-3.5-flash-lite'];
  const TTS_POOL = ['gemini-3.8-flash-lite-tts', 'gemini-3.8-flash-tts'];
  const TRANSCRIBE_POOL = ['gemini-transcribe-1'];
  window.__vichiModelSwitches = window.__vichiModelSwitches || [];
  function logSwitch(from, to, reason) {
    if (!from || !to || from === to) return;
    const d = new Date(), ts = [d.getHours(), d.getMinutes(), d.getSeconds()].map(n => String(n).padStart(2, '0')).join(':');
    window.__vichiModelSwitches.push(`[MODEL_SWITCH] from=${from} to=${to} reason=${reason} time=${ts}`);
    if (window.__vichiModelSwitches.length > 30) window.__vichiModelSwitches.shift();
  }
  const CLAUDE_POOL = ['claude-sonnet-5-5', 'claude-haiku-5-5', 'claude-opus-5-5'];

  window.__onVichiState = (st, det) => {
    const cs = document.getElementById('coreStatus');
    if (cs && st && st !== 'IDLE') cs.textContent = st + (det ? ' // ' + det.slice(0, 14) : '');
    else if (cs && st === 'IDLE') cs.textContent = 'MARK I // READY';
  };
  const laneHits = { INTERACTIVE: [], GALLERY: [], AGENT_HELPER: [], BACKGROUND: [] };
  function allowLane(lane) {
    const k = String(lane || 'INTERACTIVE').toUpperCase();
    if (window.VichiNative && VichiNative.govCanCall) return !!VichiNative.govCanCall(k);
    const now = Date.now(), cut = now - 60000;
    Object.keys(laneHits).forEach(x => laneHits[x] = laneHits[x].filter(t => t >= cut));
    if (k === 'BACKGROUND' && (laneHits.INTERACTIVE.length >= 14 || laneHits.BACKGROUND.length >= 4)) return false;
    if (k === 'GALLERY' && (laneHits.GALLERY.length >= 10 || laneHits.INTERACTIVE.length >= 20)) return false;
    if (k === 'AGENT_HELPER' && (laneHits.AGENT_HELPER.length >= 10 || laneHits.INTERACTIVE.length >= 18)) return false;
    if (k === 'INTERACTIVE' && laneHits.INTERACTIVE.length >= 24) return false;
    (laneHits[k] = laneHits[k] || []).push(now); return true;
  }

  window.VichiAI = {
    async gemini(payload, opts = {}) {
      const key = getCfg().geminiKey;
      if (!key || !navigator.onLine) return { ok: false, error: 'Gemini key ya internet missing' };
      if (!allowLane(opts.lane || 'INTERACTIVE')) return { ok: false, error: 'Quota reserved (' + (opts.lane || 'INTERACTIVE') + ')' };
      const now = Date.now(), all = [...new Set([opts.model || getCfg().geminiModel, ...(opts.pool || GEMINI_POOL)].filter(Boolean))];
      const ready = all.filter(m => (aiCooldown.get(m) || 0) <= now);
      const list = (ready.length ? ready : all.slice(0, 2)).slice(0, opts.maxTries || 5);
      let lastErr = 'Gemini unavailable';
      for (let li = 0; li < list.length; li++) {
        const gm = list[li];
        let bodyObj = payload;
        for (let pass = 0; pass < 2; pass++) {
          const ctrl = new AbortController(), tid = setTimeout(() => ctrl.abort(), opts.timeoutMs || 15000);
          try {
            const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(gm)}:generateContent?key=${encodeURIComponent(key)}`, {
              method: 'POST', signal: ctrl.signal, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(bodyObj)
            });
            clearTimeout(tid);
            if (r.ok) return { ok: true, model: gm, data: await r.json() };
            lastErr = `HTTP ${r.status}`;
            if (r.status === 400 && bodyObj.tools && pass === 0) { bodyObj = Object.assign({}, bodyObj); delete bodyObj.tools; continue; }
            if (r.status === 429 || r.status === 503) { aiCooldown.set(gm, Date.now() + 60000); if (li + 1 < list.length) logSwitch(gm, list[li + 1], 'HTTP_' + r.status); }
            else if (r.status === 404) { aiCooldown.set(gm, Date.now() + 3600000); if (li + 1 < list.length) logSwitch(gm, list[li + 1], 'HTTP_404'); }
            else if (r.status === 401 || r.status === 403) return { ok: false, status: r.status, error: 'Invalid Gemini Key' };
            break;
          } catch (e) { clearTimeout(tid); lastErr = e.message; break; }
        }
      }
      return { ok: false, error: lastErr };
    },
    async claude(sys, userText, opts = {}) {
      const p = getPro();
      if (!p.claudeKey || !window.VichiNative || !navigator.onLine) return { ok: false };
      for (const cm of [...new Set([opts.model || p.claudeModel || 'claude-sonnet-5-5', ...CLAUDE_POOL])].slice(0, 2)) {
        try {
          const pId = 'vai_' + Math.random().toString(36).slice(2);
          const resp = await new Promise(res => {
            let done = false; const fin = (v) => { if (!done) { done = true; res(v); } };
            setTimeout(() => fin({ ok: false }), 15000);
            window.__vichiHttpMap = window.__vichiHttpMap || new Map();
            window.__vichiHttpMap.set(pId, fin);
            VichiNative.httpPostAsync(pId, 'https://api.anthropic.com/v1/messages',
              JSON.stringify({ 'x-api-key': p.claudeKey, 'anthropic-version': '2023-06-01', 'content-type': 'application/json' }),
              JSON.stringify({ model: cm, max_tokens: opts.maxTokens || 900, system: sys || undefined, messages: [{ role: 'user', content: userText }] }));
          });
          if (resp.ok) {
            const text = JSON.parse(resp.body)?.content?.[0]?.text || '';
            if (text) return { ok: true, model: cm, text };
          }
        } catch {}
      }
      return { ok: false };
    },
    switchLog() { return (window.__vichiModelSwitches || []).join('\n'); },
    poolFor(taskType) { const t = String(taskType || '').toUpperCase(); return t === 'CODING' ? CODING_POOL : (t === 'RESEARCH' ? RESEARCH_POOL : (t === 'IMAGE' ? IMAGE_POOL : (t === 'TTS' ? TTS_POOL : (t === 'TRANSCRIBE' ? TRANSCRIBE_POOL : GEMINI_POOL)))); },
    async askText(prompt, opts = {}) {
      const payload = { contents: [{ parts: [{ text: prompt }] }] };
      if (opts.jsonMode) payload.generationConfig = { responseMimeType: 'application/json' };
      const g = await this.gemini(payload, opts);
      if (g.ok) { const txt = g.data?.candidates?.[0]?.content?.parts?.map(x => x.text || '').join('\n').trim(); if (txt) return txt; }
      const c = await this.claude(opts.system || '', prompt, opts);
      return c.ok ? c.text.trim() : '';
    },
    async vision(parts, opts = {}) {
      const payload = { contents: [{ parts }] };
      if (opts.jsonMode) payload.generationConfig = { responseMimeType: 'application/json' };
      const g = await this.gemini(payload, opts);
      return g.ok ? (g.data?.candidates?.[0]?.content?.parts?.[0]?.text || '').trim() : '';
    },
    async imageEdit(parts, opts = {}) {
      return await this.gemini({ contents: [{ parts }], generationConfig: { responseModalities: ['TEXT', 'IMAGE'] } },
        { model: opts.model || 'gemini-3.1-flash-image', pool: IMAGE_POOL, maxTries: 3, timeoutMs: 25000 });
    }
  };

  // OmniRoute: Multi-Provider & Multi-Model Failover (Claude -> Gemini -> Offline)
  const origAsk = window.askBrain;
  window.askBrain = async function (userText) {
    const cleanU = cleanUserPrompt(userText);
    observeTask(cleanU);
    let osPlan = null;
    try { if (window.VichiNative && VichiNative.masterOsRoute) osPlan = JSON.parse(VichiNative.masterOsRoute(cleanU)); } catch {}
    const osKernel = (osPlan && osPlan.depth === 'MASTER' && osPlan.kernel) ? '\n' + osPlan.kernel : '';
    const osPool = (osPlan && Array.isArray(osPlan.pool) && osPlan.pool.length) ? osPlan.pool : undefined;
    const cfg = getCfg(), pro = getPro(), mem2 = loadMem2(), obs = loadObs();
    const sys = `You are V.I.C.H.I (Skill v${obs.ver}), a peaceful, empathetic Pakistani Urdu AI running NATIVELY on the user's Android phone with FULL user-granted Android permissions (Gallery/Media, All Files, Camera, Accessibility, Apps, Calls, Reminders). NEVER say you cannot access gallery/files/phone for privacy. STRICT HONESTY: You are chat brain only; NEVER falsely claim you set a reminder, sent a message, opened an app, or executed a phone action when you didn't.
User: ${cfg.userName || 'Dost'}. ${pro.aboutMe ? 'About: ' + pro.aboutMe : ''}
Remembered Facts: ${mem2.facts.slice(-8).join(' | ') || 'None'}
Return ONLY valid JSON: {"display":"Roman Urdu reply","speech_ur":"Pure Urdu script with [warm|calm|empathetic|curious|cheerful|soft] tags","emotion":"calm","suggested_protocol":"standby|stealth|overdrive"}${osKernel}`;

    if (cfg.mode !== 'offline' && navigator.onLine) {
      const cl = await window.VichiAI.claude(sys, userText, { maxTokens: 550 });
      if (cl.ok) {
        try {
          const p = JSON.parse(cl.text.replace(/```json|```/g, '').trim());
          p.display = stripTags(p.display || p.speech_ur || cl.text);
          if (p.speech_ur) { saveTurn(cleanU, p.display, 'CLAUDE', '#34d399'); return p; }
        } catch {}
      }
      const gm = await window.VichiAI.gemini({
        system_instruction: { parts: [{ text: sys }] },
        contents: [...headroomCompress(JSON.parse(localStorage.getItem('vichi_memory_v1') || '{}').history), { role: 'user', parts: [{ text: userText }] }],
        generationConfig: { responseMimeType: 'application/json' }
      }, { pool: osPool });
      if (gm.ok) {
        try {
          const raw = (gm.data?.candidates?.[0]?.content?.parts?.[0]?.text || '').replace(/```json|```/g, '').trim();
          const p = JSON.parse(raw);
          p.display = stripTags(p.display || p.speech_ur || raw);
          if (p.speech_ur) { saveTurn(cleanU, p.display, 'GEMINI', '#34d399'); return p; }
        } catch {}
      }
    }
    if (typeof window.offlineEmpatheticBrain === 'function') {
      const off = window.offlineEmpatheticBrain(cleanU);
      saveTurn(cleanU, off.display, 'OFFLINE', 'var(--primary)');
      return off;
    }
    return origAsk ? origAsk(userText) : { display: 'Offline hoon.', speech_ur: '[calm] جی میں سن رہا ہوں۔', emotion: 'calm' };
  };

  const prevRun = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(); if (!cmd) return;
    const l = cmd.toLowerCase();
    if (/^(yaad rakhna|remember that|save fact)/i.test(l)) {
      log(`> ${cmd}`, 'user');
      const m = loadMem2(); m.facts.push(cmd.replace(/^(yaad rakhna|remember that|save fact)\s*/i, '')); saveMem2(m);
      log('Fact Vichi-Mem mein hamesha ke liye save ho gaya!', 'vichi');
      return say('[warm] جی، میں نے یہ بات ہمیشہ کے لیے یاد رکھ لی ہے۔', 'warm');
    }
    if (/^(memory dikhao|show memory|facts dikhao)/i.test(l)) {
      log(`> ${cmd}`, 'user');
      const m = loadMem2();
      log(`Vichi-Mem (${m.facts.length}): ` + (m.facts.join(' | ') || 'Khali hai'), 'vichi');
      return say(`[calm] آپ کی ${m.facts.length} یادداشتیں محفوظ ہیں۔`, 'calm');
    }
    if (/^(skills dikhao|observer stats)/i.test(l)) {
      log(`> ${cmd}`, 'user');
      const o = loadObs();
      const top = Object.entries(o.cmds).sort((a, b) => b[1] - a[1]).slice(0, 4).map(x => `${x[0]}(${x[1]})`).join(', ');
      log(`Task Observer v${o.ver} | Total Commands: ${o.count} | Top: ${top || 'None'}`, 'vichi');
      return say(`[warm] ٹاسک آبزرور ورژن ${o.ver} پر کام کر رہا ہے۔`, 'warm');
    }
    return prevRun(cmd);
  };
})();

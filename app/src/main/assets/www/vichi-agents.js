(function () {
  if (!window.VichiNative) return;

  const PRO_KEY = 'vichi_pro_cfg_v1';
  const STYLE_KEY = 'vichi_style_sheet_v1';
  const loadPro = () => Object.assign({
    aboutMe: '', niche: 'Tech & AI Content', claudeKey: '', claudeModel: 'claude-sonnet-5-5'
  }, JSON.parse(localStorage.getItem(PRO_KEY) || '{}'));
  const savePro = (o) => localStorage.setItem(PRO_KEY, JSON.stringify(o));
  const getCfg = () => { try { return JSON.parse(localStorage.getItem('vichi_config_v1') || '{}'); } catch { return {}; } };
  const log = (t, type = 'vichi') => window.logTerminal && window.logTerminal(t, type);
  const say = (u, e = 'calm') => window.speak && window.speak(u, e);

  // 1. Native HTTP Promise Bridge (Claude & Web)
  const httpWaiters = window.__vichiHttpMap = window.__vichiHttpMap || new Map();
  const prevHttpDone = window.__onNativeHttpDone;
  window.__onNativeHttpDone = (reqId, ok, status, body) => {
    const fn = httpWaiters.get(reqId);
    if (fn) { httpWaiters.delete(reqId); fn({ ok, status, st: status, body }); return; }
    if (prevHttpDone) prevHttpDone(reqId, ok, status, body);
  };
  const nativePost = (url, headers, bodyObj) => new Promise((res) => {
    const id = 'p_' + Math.random().toString(36).slice(2);
    httpWaiters.set(id, res);
    VichiNative.httpPostAsync(id, url, JSON.stringify(headers), JSON.stringify(bodyObj));
  });
  const nativeGet = (url) => new Promise((res) => {
    const id = 'g_' + Math.random().toString(36).slice(2);
    httpWaiters.set(id, res);
    VichiNative.httpGetAsync(id, url);
  });

  async function callClaude(sys, userText, modelOverride) {
    const p = loadPro();
    if (window.VichiAI && p.claudeKey) { const r = await VichiAI.claude(sys + (p.aboutMe ? '\nUser Memory: ' + p.aboutMe : ''), userText, { model: modelOverride }); if (r.ok) return r.text; }
    if (!p.claudeKey) throw new Error('Settings mein Claude API Key daalein');
    const r = await nativePost('https://api.anthropic.com/v1/messages', {
      'x-api-key': p.claudeKey, 'anthropic-version': '2023-06-01', 'content-type': 'application/json'
    }, {
      model: modelOverride || p.claudeModel || 'claude-sonnet-5-5', max_tokens: 1200,
      system: sys + (p.aboutMe ? `\nUser Memory: ${p.aboutMe}` : ''),
      messages: [{ role: 'user', content: userText }]
    });
    if (!r.ok) throw new Error(`Claude HTTP ${r.status}: ${r.body.slice(0, 120)}`);
    return JSON.parse(r.body)?.content?.[0]?.text || '';
  }

  async function callGemini(model, payload) {
    if (window.VichiAI) { const r = await VichiAI.gemini(payload, { model }); if (r.ok) return r.data; throw new Error(r.error || 'Gemini error'); }
    const key = getCfg().geminiKey;
    if (!key) throw new Error('Settings mein Gemini API Key daalein');
    const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(key)}`;
    const r = await fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload) });
    if (!r.ok) throw new Error(`Gemini HTTP ${r.status}`);
    return r.json();
  }

  // 2. UI Controls Injection (Wake, Bubble, Vision, Claude Settings, Memory)
  const topCtrl = document.querySelector('.top-controls');
  if (topCtrl) {
    const mkBtn = (id, label, fn) => {
      const b = document.createElement('button'); b.type = 'button'; b.className = 'hud-btn';
      b.id = id; b.textContent = label; b.onclick = fn; topCtrl.appendChild(b); return b;
    };
    mkBtn('btnWake', 'WAKE: OFF', () => {
      const lang = getCfg().micLang || 'en-IN';
      if (VichiNative.isWakeModeRunning()) { VichiNative.stopWakeMode(); syncStates(); }
      else { VichiNative.startWakeMode(lang); setTimeout(syncStates, 300); log('Wake Mode ON! Bolein: "Hy Vichi..."'); }
    });
    mkBtn('btnBubble', 'BUBBLE: OFF', () => {
      if (VichiNative.isBubbleRunning()) { VichiNative.stopBubble(); syncStates(); }
      else {
        const res = JSON.parse(VichiNative.startBubble());
        if (!res.ok) log(res.message, 'warn');
        setTimeout(syncStates, 300);
      }
    });
    mkBtn('btnVision', 'VISION', () => { log('Camera khol raha hoon...', 'warn'); VichiNative.takeVisionPhoto(); });
  }

  function syncStates() {
    const bw = document.getElementById('btnWake'), bb = document.getElementById('btnBubble');
    const wOn = VichiNative.isWakeModeRunning(), bOn = VichiNative.isBubbleRunning();
    if (bw) { bw.textContent = wOn ? 'WAKE: ON' : 'WAKE: OFF'; bw.classList.toggle('active', wOn); }
    if (bb) { bb.textContent = bOn ? 'BUBBLE: ON' : 'BUBBLE: OFF'; bb.classList.toggle('active', bOn); }
  }
  window.__onWakeState = syncStates;
  window.__onBubbleState = syncStates;
  setTimeout(syncStates, 500);

  const modalCard = document.querySelector('#settingsModal .modal-card');
  const modalActions = document.querySelector('#settingsModal .modal-actions');
  if (modalCard && modalActions) {
    const wrap = document.createElement('div');
    wrap.innerHTML = `
      <div class="field-group"><label class="field-label">ABOUT ME (Always Remembered Memory)</label>
      <input class="hud-input" id="cfgAboutMe" placeholder="Apne baare mein likhein (kaam, hobbies, style)..." /></div>
      <div class="field-group"><label class="field-label">CREATOR NICHE (Social Agents)</label>
      <input class="hud-input" id="cfgNiche" placeholder="Tech, Gaming, Islamic, Business..." /></div>
      <div class="field-group"><label class="field-label">CLAUDE API KEY (Optional — Anthropic Agents)</label>
      <input class="hud-input" id="cfgClaudeKey" type="password" placeholder="sk-ant-..." /></div>
      <div class="field-group"><label class="field-label">CLAUDE AGENT MODEL</label>
      <select class="hud-select" id="cfgClaudeModel">
        <option value="claude-sonnet-5-5">claude-sonnet-5-5 (Best Agent Balance)</option>
        <option value="claude-opus-5-5">claude-opus-5-5 (Deep Coding & Strategy)</option>
        <option value="claude-haiku-5-5">claude-haiku-5-5 (Ultra Fast)</option>
        <option value="claude-fable-5-2">claude-fable-5-2 (Max Reasoning)</option>
      </select></div>`;
    modalCard.insertBefore(wrap, modalActions);

    document.getElementById('btnSettings')?.addEventListener('click', () => {
      const p = loadPro();
      document.getElementById('cfgAboutMe').value = p.aboutMe;
      document.getElementById('cfgNiche').value = p.niche;
      document.getElementById('cfgClaudeKey').value = p.claudeKey;
      document.getElementById('cfgClaudeModel').value = p.claudeModel;
    });
    document.getElementById('btnSaveSettings')?.addEventListener('click', () => {
      savePro({
        aboutMe: document.getElementById('cfgAboutMe').value.trim(),
        niche: document.getElementById('cfgNiche').value.trim(),
        claudeKey: document.getElementById('cfgClaudeKey').value.trim(),
        claudeModel: document.getElementById('cfgClaudeModel').value
      });
    });
  }

  // 3. Wake-Word, Bubble & Vision Callbacks
  window.__onWakeTriggered = (trailing) => {
    VichiNative.setBubbleState('ON', true);
    if (trailing && trailing.trim()) {
      window.runCommand(trailing.trim());
    } else {
      say('[warm] جی فرمائیے؟', 'warm');
      const prevDone = window.__onNativeTtsDone; let fired = false; const go = () => { if (fired) return; fired = true; window.__onNativeTtsDone = prevDone; setTimeout(() => document.getElementById('btnNativeMic')?.click(), 220); }; window.__onNativeTtsDone = () => { prevDone && prevDone(); go(); }; setTimeout(go, 2600);
    }
    setTimeout(() => VichiNative.setBubbleState('V', false), 3500);
  };
  window.__onBubbleTap = () => window.__onWakeTriggered('');
  const startupCmd = VichiNative.consumePendingWakeCmd();
  if (startupCmd) setTimeout(() => window.__onWakeTriggered(startupCmd), 1000);

  let pendingVisionPrompt = 'Yeh image dekho aur Roman Urdu mein tafseel se batao isme kya hai.';
  window.__onCameraVisionResult = async (b64) => {
    if (!b64) { log('Camera capture cancel hui.', 'warn'); return; }
    log('Vision AI tasveer analyze kar raha hai...', 'warn');
    try {
      const p = loadPro();
      const d = await callGemini(getCfg().geminiModel || 'gemini-3.5-flash-lite', {
        contents: [{ parts: [{ text: `${pendingVisionPrompt} ${p.aboutMe ? '(User: ' + p.aboutMe + ')' : ''}` }, { inlineData: { mimeType: 'image/jpeg', data: b64 } }] }]
      });
      const ans = d?.candidates?.[0]?.content?.parts?.[0]?.text || 'Samajh nahi aaya.';
      log(ans, 'vichi');
      say('[warm] جی میں نے تصویر دیکھ لی ہے۔ تفصیل اسکرین پر موجود ہے۔', 'warm');
    } catch (e) { log('Vision error: ' + e.message, 'err'); }
  };

  // 4. Online Deep Research (Gemini Google Search + Wikipedia + Claude Verifier)
  async function runDeepResearch(query) {
    log(`Deep Research shuru: "${query}"...`, 'warn');
    VichiNative.setBubbleState('WEB', true);
    let report = '', sources = [];
    try {
      if (getCfg().geminiKey) {
        const d = await callGemini('gemini-3.8-flash', {
          contents: [{ parts: [{ text: `Research thoroughly and answer in clear Roman Urdu with bullet points: ${query}` }] }],
          tools: [{ google_search: {} }]
        });
        report = d?.candidates?.[0]?.content?.parts?.map(x => x.text || '').join('\n') || '';
        const chunks = d?.candidates?.[0]?.groundingMetadata?.groundingChunks || [];
        sources = chunks.map(c => c.web ? `${c.web.title}: ${c.web.uri}` : '').filter(Boolean).slice(0, 4);
      }
      if (!report) {
        const w = await nativeGet(`https://en.wikipedia.org/api/rest_v1/page/summary/${encodeURIComponent(query.replace(/research|search karo/gi, '').trim())}`);
        if (w.ok) { const j = JSON.parse(w.body); report = j.extract || ''; if (j.content_urls?.desktop?.page) sources.push(j.content_urls.desktop.page); }
      }
      if (loadPro().claudeKey && report) {
        report = await callClaude('You are a Verifier & Strategist Agent. Refine this live web research into crisp Roman Urdu.', `Topic: ${query}\nFindings:\n${report}`);
      }
      log((report || 'Koi live result nahi mila.') + (sources.length ? '\nSources:\n' + sources.join('\n') : ''), 'vichi');
      say('[warm] آن لائن ریسرچ مکمل ہو گئی ہے، تفصیل اور لنکس اسکرین پر دیکھیں۔', 'warm');
    } catch (e) { log('Research error: ' + e.message, 'err'); }
    VichiNative.setBubbleState('V', false);
  }

  // 5. Claude 6-Agent Social & Reel Director Pipeline
  async function runSocialSquad(goal) {
    const p = loadPro();
    log('6-Agent Social & Reel Squad activate ho raha hai...', 'warn');
    VichiNative.setBubbleState('AI', true);
    try {
      const style = localStorage.getItem(STYLE_KEY) || 'Bold Urdu/Hinglish Hook, Fast 1.5s Cuts, Word-by-Word Yellow/White Captions, High Energy';
      const prompt = `Run a 5-stage pipeline for Niche="${p.niche}", Style="${style}", Goal="${goal}":
1) Researcher: Viral angle
2) Hook Scorer: 3 hooks with score/10
3) Script & Word-by-Word Captions
4) 6-Card Storyboard (Hook, Setup, Step1, Step2, Proof, CTA) + suggested Media3 filter (warm/cyber/bright)
Respond concisely in Roman Urdu.`;
      let out = '';
      if (p.claudeKey) out = await callClaude('You are Claude Social Media & AI Video Director Agent.', prompt);
      else {
        const d = await callGemini(getCfg().geminiModel || 'gemini-3.5-flash-lite', { contents: [{ parts: [{ text: prompt }] }] });
        out = d?.candidates?.[0]?.content?.parts?.[0]?.text || '';
      }
      log(out, 'vichi');
      say('[cheerful] آپ کا پورا اسکرپٹ اور اسٹوری بورڈ تیار ہے، اسکرین پر چیک کر کے اپروو کریں۔', 'cheerful');
    } catch (e) { log('Agent error: ' + e.message, 'err'); }
    VichiNative.setBubbleState('V', false);
  }

  // 6. Hook Master Router
  const prevRun = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim();
    if (!cmd) return;
    const l = cmd.toLowerCase();

    if (/^(research|online research|search karo|google search|taaza khabar)/i.test(l) || /(research karo|online dhundo|کی تحقیق)/i.test(l)) {
      log(`> ${cmd}`, 'user'); return runDeepResearch(cmd);
    }
    if (/(claude|social agent|reel edit|viral script|storyboard|style sheet|agent squad)/i.test(l)) {
      log(`> ${cmd}`, 'user'); return runSocialSquad(cmd);
    }
    if (/(show vichi|dekho yeh kya|camera vision|yeh kya hai|photo dekho)/i.test(l)) {
      log(`> ${cmd}`, 'user'); pendingVisionPrompt = cmd; VichiNative.takeVisionPhoto(); return;
    }
    const mapM = l.match(/(?:rasta dikhao|navigate to|map kholo|directions to)\s+(.+)/i);
    if (mapM) {
      log(`> ${cmd}`, 'user'); VichiNative.openMap(mapM[1]);
      return say(`[warm] ${mapM[1]} کا راستہ گوگل میپس پر کھول رہا ہوں۔`, 'warm');
    }
    const playM = l.match(/(?:youtube par|gaana chalao|song chalao|play)\s+(.+)/i);
    if (playM && !/game|timer/i.test(l)) {
      log(`> ${cmd}`, 'user'); VichiNative.playMediaQuery(playM[1]);
      return say('[warm] یوٹیوب پر سرچ کر رہا ہوں۔', 'warm');
    }
    if (/^(wake on|hy vichi on)/i.test(l)) {
      log(`> ${cmd}`, 'user'); VichiNative.startWakeMode(getCfg().micLang || 'en-IN'); syncStates();
      return say('[warm] ویک ورڈ موڈ آن کر دیا ہے۔', 'warm');
    }
    if (/^(wake off|hy vichi off)/i.test(l)) {
      log(`> ${cmd}`, 'user'); VichiNative.stopWakeMode(); syncStates();
      return say('[calm] ویک ورڈ موڈ بند کر دیا ہے۔', 'calm');
    }
    if (/^(bubble on)/i.test(l)) {
      log(`> ${cmd}`, 'user'); const r = JSON.parse(VichiNative.startBubble()); syncStates();
      if (!r.ok) log(r.message, 'warn'); return;
    }
    if (/^(bubble off)/i.test(l)) { log(`> ${cmd}`, 'user'); VichiNative.stopBubble(); syncStates(); return; }

    return prevRun(cmd);
  };
})();

(function () {
  window.__vichiHttpMap = window.__vichiHttpMap || new Map();
  const prevHttp = window.__onNativeHttpDone;
  window.__onNativeHttpDone = (id, ok, st, body) => {
    const fn = window.__vichiHttpMap.get(id);
    if (fn) { window.__vichiHttpMap.delete(id); fn({ ok, st, body }); return; }
    if (prevHttp) prevHttp(id, ok, st, body);
  };

  if (!window.VichiNative) return;

  const getCfg = () => {
    try { return JSON.parse(localStorage.getItem('vichi_config_v1') || '{}'); } catch { return {}; }
  };
  const say = (ur, emo = 'calm') => window.speak ? window.speak(ur, emo) : null;
  const log = (t, type = 'vichi') => window.logTerminal ? window.logTerminal(t, type) : null;

  function setNativeBadge() {
    const b = document.getElementById('bridgeBadge');
    if (b) { b.textContent = 'NATIVE APK: LIVE'; b.style.color = '#34d399'; }
  }
  setNativeBadge();
  setInterval(setNativeBadge, 4000);

  // 1. Replace Termux HTTP deviceAction with Native Kotlin Bridge
  window.checkBridge = async () => { setNativeBadge(); return false; };
  window.deviceAction = async (action, params = {}) => {
    try {
      if (action === 'torch') return JSON.parse(VichiNative.torch(params.state || 'on'));
      if (action === 'volume') return JSON.parse(VichiNative.setVolume(typeof params.level === 'number' ? params.level : -1, params.delta || 0));
      if (action === 'brightness') return JSON.parse(VichiNative.setBrightness(params.level || 50));
      if (action === 'battery') return JSON.parse(VichiNative.getBattery());
      if (action === 'openApp') return JSON.parse(VichiNative.openApp(params.app || '', params.name || 'App'));
      if (action === 'call') return JSON.parse(VichiNative.callNumber(params.number || ''));
      if (action === 'tts') return JSON.parse(VichiNative.ttsSpeak(params.text || '', params.pitch || 0.94, params.rate || 0.88));
      if (action === 'diag') return { ok: true, torchAvailable: true, sttAvailable: true };
    } catch (e) { return { ok: false, message: e.message }; }
    return { ok: false, message: 'Unsupported action' };
  };

  // 2. Native Android SpeechRecognizer (Works cleanly inside APK)
  let nativeListening = false;
  function startVoiceNative() {
    if (window.stopAllSpeech) window.stopAllSpeech();
    VichiNative.ttsStop();
    const cfg = getCfg();
    nativeListening = true;
    const cs = document.getElementById('coreStatus');
    if (cs) cs.textContent = 'LISTENING...';
    const b = document.getElementById('btnNativeMic');
    if (b) { b.classList.add('active'); b.textContent = 'SUN RAHA...'; }
    VichiNative.startVoice(cfg.micLang || 'en-IN');
  }

  window.__onNativeVoiceResult = (text) => {
    nativeListening = false;
    const b = document.getElementById('btnNativeMic');
    if (b) { b.classList.remove('active'); b.textContent = 'SPEAK'; }
    if (text && text.trim()) window.runCommand(text.trim());
  };
  window.__onNativeVoiceError = (msg) => {
    nativeListening = false;
    const b = document.getElementById('btnNativeMic');
    if (b) { b.classList.remove('active'); b.textContent = 'SPEAK'; }
    log(msg, 'warn');
  };

  ['btnNativeMic'].forEach(id => {
    const el = document.getElementById(id);
    if (el) el.addEventListener('click', (e) => {
      e.preventDefault(); e.stopImmediatePropagation();
      if (nativeListening) { VichiNative.stopVoice(); nativeListening = false; }
      else startVoiceNative();
    }, true);
  });

  // 3. Native & ElevenLabs TTS Hook /* ELEVEN_AUTO_V3 */
  let activeElevenAudio = null;
  const setSpeakUi = (on) => {
    try { if (typeof isSpeaking !== 'undefined') isSpeaking = !!on; } catch {}
    const cs = document.getElementById('coreStatus');
    if (cs) cs.textContent = on ? 'SPEAKING // TAP TO STOP' : 'MARK I // READY';
  };
  const prevTtsDone = window.__onNativeTtsDone;
  window.__onNativeTtsDone = () => { setSpeakUi(false); if (prevTtsDone) prevTtsDone(); };
  const origStopSpeech = window.stopAllSpeech;
  window.stopAllSpeech = function () {
    if (activeElevenAudio) { try { activeElevenAudio.pause(); activeElevenAudio.src = ''; } catch {} activeElevenAudio = null; }
    try { VichiNative.ttsStop(); } catch {}
    setSpeakUi(false);
    if (origStopSpeech) origStopSpeech();
  };

  async function playElevenDirect(text, key, voiceId) {
    const url = 'https://api.elevenlabs.io/v1/text-to-speech/' + encodeURIComponent(voiceId.trim());
    const call = (modelId) => fetch(url, {
      method: 'POST',
      headers: { 'xi-api-key': key.trim(), 'Content-Type': 'application/json', 'Accept': 'audio/mpeg' },
      body: JSON.stringify({ text, model_id: modelId, voice_settings: { stability: 0.52, similarity_boost: 0.80 } })
    });
    let r = await call('eleven_multilingual_v2');
    if (r.status === 400 || r.status === 422) r = await call('eleven_flash_v2_5');
    if (!r.ok) { let d = ''; try { d = (await r.text()).slice(0, 90); } catch {} throw new Error('HTTP ' + r.status + ' ' + d); }
    const aUrl = URL.createObjectURL(await r.blob());
    return await new Promise((resolve) => {
      const a = new Audio(aUrl);
      activeElevenAudio = a; setSpeakUi(true);
      const done = (ok) => { if (activeElevenAudio === a) activeElevenAudio = null; URL.revokeObjectURL(aUrl); setSpeakUi(false); resolve(ok); };
      a.onended = () => done(true); a.onerror = () => done(false);
      a.play().catch(() => done(false));
    });
  }

  window.speak = async function (taggedUrdu, emo) {
    if (typeof SoundFX !== 'undefined' && !SoundFX.isEnabled()) return;
    const cfg = getCfg();
    const plain = String(taggedUrdu || '').replace(/\[(calm|warm|empathetic|curious|cheerful|serious|soft)\]/gi, '').replace(/\s+/g, ' ').trim();
    if (!plain) return;
    window.stopAllSpeech();
    if ((cfg.voiceEngine === 'elevenlabs' || cfg.voiceEngine === 'auto') && cfg.elevenKey && cfg.elevenVoice && navigator.onLine) {
      try { if (await playElevenDirect(plain, cfg.elevenKey, cfg.elevenVoice)) return; }
      catch (e) { if (!window.__elevenWarned) { window.__elevenWarned = true; log('ElevenLabs issue (' + e.message + ') - system voice active.', 'warn'); } }
    }
    setSpeakUi(true);
    VichiNative.ttsSpeak(plain, 0.96, 0.92);
  };

  // 4. Async Native Callbacks
  let pendingConfirm = null;
  window.__onDeleteDone = (res) => {
    log(res.message, res.ok ? 'vichi' : 'err');
    say(res.ok ? '[warm] ڈپلیکیٹ فائلز صاف کر دی گئی ہیں۔' : '[serious] فائلز ڈیلیٹ نہیں ہو سکیں۔', 'warm');
  };
  window.__onMediaEditDone = (res) => {
    log(res.ok ? `Video edit complete! Saved: Movies/VICHI/${res.name}` : res.message, res.ok ? 'vichi' : 'err');
    say(res.ok ? '[cheerful] ویڈیو ایڈٹ ہو کر گیلری میں محفوظ ہو گئی ہے۔' : '[serious] ویڈیو ایڈٹ میں مسئلہ آیا۔', res.ok ? 'cheerful' : 'serious');
  };

  async function geminiCall(model, body) {
    if (window.VichiAI) { const r = await VichiAI.gemini(body, { model, pool: /image/i.test(model) ? ['gemini-3.1-flash-image', 'gemini-nano-banana-3', 'gemini-2.5-flash-image'] : undefined }); if (r.ok) return r.data; throw new Error(r.error || 'Gemini error'); }
    const key = getCfg().geminiKey;
    if (!key) throw new Error('Settings mein Gemini API key daalein');
    const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(key)}`;
    const r = await fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
    if (!r.ok) throw new Error('Gemini HTTP ' + r.status);
    return r.json();
  }

  async function runAiPhotoEdit(prompt) {
    const latest = JSON.parse(VichiNative.getLatestMedia('image'));
    if (!latest.ok) { log(latest.message, 'err'); return; }
    const b64Obj = JSON.parse(VichiNative.readPhotoBase64(latest.uri));
    if (!b64Obj.ok) { log('Photo read nahi hui.', 'err'); return; }
    log(`AI Photo Edit shuru (${latest.name})...`, 'warn');
    try {
      const data = await geminiCall('gemini-3.1-flash-image', {
        contents: [{ parts: [{ text: (window.VichiPromptPro ? VichiPromptPro.enhance(prompt) : prompt) }, { inlineData: { mimeType: 'image/jpeg', data: b64Obj.base64 } }] }],
        generationConfig: { responseModalities: ['TEXT', 'IMAGE'] }
      });
      const imgPart = data?.candidates?.[0]?.content?.parts?.find(p => p.inlineData?.data);
      if (!imgPart) throw new Error('AI ne edited photo wapas nahi bheji');
      const saved = JSON.parse(VichiNative.saveBase64Photo(imgPart.inlineData.data, 'VICHI_AI'));
      log(saved.ok ? `AI Edited Photo saved: Pictures/VICHI/${saved.name}` : 'Save error', saved.ok ? 'vichi' : 'err');
      say(saved.ok ? '[cheerful] آپ کی تصویر اے آئی سے ایڈٹ کر کے گیلری میں محفوظ کر دی ہے۔' : '[serious] تصویر محفوظ نہیں ہو سکی۔', 'cheerful');
    } catch (e) {
      log(`Gemini Edit unavailable (${e.message}) — Smart Fallback: ChatGPT ya Offline Filter...`, 'warn');
      if (/chatgpt|best\s*app/i.test(prompt)) { VichiNative.openApp('com.openai.chatgpt', 'ChatGPT'); say('[warm] جیمنی ایڈٹ دستیاب نہیں، چیٹ جی پی ٹی کھول دیا ہے۔', 'warm'); }
      else { const fb = /warm/i.test(prompt) ? 'warm' : (/black|bw/i.test(prompt) ? 'bw' : 'bright'); const fr = JSON.parse(VichiNative.editPhotoFilter(latest.uri, fb)); if (fr.ok) { log('Auto Offline Filter applied: ' + fr.name, 'vichi'); say('[warm] اے آئی کوٹا کے باعث آف لائن فلٹر لگا کر محفوظ کر دیا ہے۔', 'warm'); } }
    }
  }

  function getAgentCfgJson() {
    let pro = {};
    try { pro = JSON.parse(localStorage.getItem('vichi_pro_cfg_v1') || '{}'); } catch {}
    return JSON.stringify(Object.assign({}, getCfg(), pro));
  }
  try { VichiNative.saveAgentCfg && VichiNative.saveAgentCfg(getAgentCfgJson()); } catch {}
  document.getElementById('btnSaveSettings')?.addEventListener('click', () => {
    setTimeout(() => { try { VichiNative.saveAgentCfg && VichiNative.saveAgentCfg(getAgentCfgJson()); } catch {} }, 150);
  });

  async function runPhoneAgent(goal) {
    const res = JSON.parse(VichiNative.startAgent(goal, getAgentCfgJson()));
    if (!res.ok) {
      log(res.message || 'Agent start nahi hua.', 'warn');
      say('[serious] ' + (res.message || 'فون ایجنٹ شروع نہیں ہو سکا۔'), 'serious');
    }
  }

  function parseQuickReminderTime(txt) {
    const now = Date.now();
    const minM = txt.match(/(\d+)\s*(?:min|minute|منٹ)/i);
    if (minM) return now + parseInt(minM[1], 10) * 60000;
    const hrM = txt.match(/(\d+)\s*(?:hr|hour|ghante|گھنٹے)/i);
    if (hrM) return now + parseInt(hrM[1], 10) * 3600000;
    const clk = txt.match(/(\d{1,2})(?::(\d{2}))?\s*(am|pm|baje|bhaje)?/i);
    if (clk && (clk[3] || /kal|tomorrow|subah|subha|sham|shaam|raat|aaj/i.test(txt))) {
      let h = parseInt(clk[1], 10), m = parseInt(clk[2] || '0', 10);
      if (/pm|sham|shaam|raat/i.test(txt) && h >= 1 && h <= 11) h += 12;
      else if (/am|subah|subha/i.test(txt) && h === 12) h = 0;
      const d = new Date(); d.setHours(h, m, 0, 0);
      if (/kal|tomorrow|کل/i.test(txt) || d.getTime() <= now) d.setDate(d.getDate() + 1);
      return d.getTime();
    }
    if (/kal|tomorrow|کل/i.test(txt)) return now + 24 * 3600000;
    return now + 60000;
  }

  function extractReminderTask(cmd) {
    let s = String(cmd || '').trim();
    const keM = s.match(/(?:reminder|remind|yaad\s*dila\w*|set\s*k\w*|lagao|krwao|karwao).*?\b(?:ke|ki|that)\s+(.+)$/i);
    if (keM && keM[1].trim().length >= 4) s = keM[1].trim();
    s = s.replace(/\b(\d+\s*(?:min|minute|hr|hour|ghante)\s*(?:baad|bad)?|\d{1,2}(?::\d{2})?\s*(?:am|pm|baje|bhaje)?|kal|aaj|tomorrow|subah|subha|sham|shaam|raat|is\s*time\s*(?:pe|par)?)\b/gi, ' ');
    s = s.replace(/\b(mujhe|muje|mujhko|ye|yeh|reminder|remind|yaad\s*dilao|yaad\s*dila\s*do|yaad\s*rakhna|set\s*karo|set\s*kro|lagao|krwao|karwao|kar\s*do|kardo|karo|kro|please|plz|bhai|ke|ki)\b/gi, ' ');
    s = s.replace(/^(maine|main\s*ne|humne|apne)\s+/i, '').replace(/\s+/g, ' ').replace(/[.,!?۔]+$/g, '').trim().replace(/\s+(ka|ki|ke)$/i, '').trim();
    if (!s || s.length < 3) return String(cmd || '').trim();
    return s.charAt(0).toUpperCase() + s.slice(1);
  }

  /* VICHI_SELF_CTRL_V1 */
  window.__onLiveProgress = (tag, pct, txt) => {
    const id = 'prog_' + tag;
    let el = document.getElementById(id);
    const box = document.getElementById('terminalLog');
    if (!el && box) { el = document.createElement('div'); el.id = id; el.className = 'log-entry warn'; box.appendChild(el); }
    if (el) { el.textContent = '[V.I.C.H.I] ' + txt; if (box) box.scrollTop = box.scrollHeight; }
  };

  let pendingGamePick = null;
  const prevRunNative = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim();
    if (!cmd) return;
    const l = cmd.toLowerCase();
    if (/^(settings?\s*(kholo|open|dikhao)|open\s*settings?)/i.test(l)) { document.getElementById('btnSettings')?.click(); return say('[warm] سیٹنگز کھول دی ہیں۔', 'warm'); }
    if (/^(settings?\s*(band|close)|close\s*settings?)/i.test(l)) { document.getElementById('closeSettings')?.click(); return say('[calm] سیٹنگز بند کر دی ہیں۔', 'calm'); }
    if (/^(perms?|permissions?|hub)\s*(kholo|open|dikhao)|open\s*(perms?|permissions?)/i.test(l)) { window.vichiPerms?.show(true); return say('[warm] پرمیشنز پینل کھول دیا ہے۔', 'warm'); }
    if (/^(perms?|permissions?|hub)\s*(band|close)|close\s*(perms?|permissions?)/i.test(l)) { window.vichiPerms?.show(false); return say('[calm] پرمیشنز پینل بند کر دیا ہے۔', 'calm'); }
    if (/^(panels?\s*(kholo|open|band|close|toggle))/i.test(l)) { document.getElementById('btnPanels')?.click(); return say('[calm] پینلز ٹوگل کر دیے ہیں۔', 'calm'); }
    if (/^(voice\s*(on|off|band|chalu))/i.test(l)) { document.getElementById('btnAudio')?.click(); return; }
    if (/(search|google|dhundo|dhoondho).*(chrome|browser|website|site)|\b[a-z0-9-]+\.(com|pk|io|org|net|ai)\b/i.test(l)) {
      const dom = cmd.match(/([a-z0-9-]+\.(?:com|pk|io|org|net|ai)(?:\/\S*)?)/i)?.[1];
      const q = cmd.replace(/\b(search|in|on|chrome|browser|website|site|karo|kro|open|google)\b/gi, ' ').trim();
      const url = dom ? 'https://' + dom : 'https://www.google.com/search?q=' + encodeURIComponent(q || cmd);
      if (VichiNative.openUrl) VichiNative.openUrl(url); else { VichiNative.openApp('com.android.chrome', 'Chrome'); window.open(url, '_blank'); }
      return say('[warm] کروم میں کھول رہا ہوں۔', 'warm');
    }
    if (pendingGamePick && pendingGamePick.length) {
      const list = pendingGamePick; pendingGamePick = null;
      const numM = l.match(/\b(\d+|pehli|first|1st|doosri|second|2nd|teesri|third|3rd)\b/);
      let hit = null;
      if (numM) {
        const idx = /pehli|first|1st/.test(numM[1]) ? 0 : (/doosri|second|2nd/.test(numM[1]) ? 1 : (/teesri|third|3rd/.test(numM[1]) ? 2 : parseInt(numM[1], 10) - 1));
        if (list[idx]) hit = list[idx];
      }
      if (!hit) hit = list.find(g => g.label.toLowerCase().includes(l) || l.includes(g.label.toLowerCase()));
      if (hit) {
        log('> ' + cmd, 'user'); VichiNative.openApp(hit.pkg, hit.label);
        return say('[warm] ' + hit.label + ' کھول رہا ہوں۔', 'warm');
      }
    }
    if (/\b(lock\s*screen|screen\s*lock|phone\s*lock|screen\s*band)\b|اسکرین لاک/i.test(l)) {
      log('> ' + cmd, 'user');
      if (!VichiNative.isAccessibilityEnabled()) { VichiNative.openAccessibilitySettings(); return say('[serious] اسکرین لاک کے لیے ایکسیسیبلٹی آن کریں۔', 'serious'); }
      const r = JSON.parse(VichiNative.a11yGlobal('lock'));
      log(r.ok ? 'Screen lock kar di.' : 'Lock failed (Android 9+ zaroori hai).');
      return say(r.ok ? '[calm] اسکرین لاک کر دی ہے۔' : '[serious] اسکرین لاک نہیں ہو سکی۔', 'calm');
    }
    if (/(game\s*khel|play\s*game|games?\s*dikhao|kaun\s*si\s*game|koi\s*game)/i.test(l)) {
      log('> ' + cmd, 'user');
      const games = JSON.parse(VichiNative.listGames ? VichiNative.listGames() : '[]');
      if (!games.length) { log('Phone mein koi installed game nahi mili.', 'warn'); return say('[calm] آپ کے فون میں کوئی گیم انسٹال نہیں ملی۔', 'calm'); }
      pendingGamePick = games;
      const names = games.slice(0, 6).map((g, i) => (i + 1) + '. ' + g.label).join(', ');
      log('Installed Games: ' + names, 'vichi');
      return say('[curious] آپ کے فون میں یہ گیمز ہیں: ' + games.slice(0, 5).map(g => g.label).join('، ') + '۔ بتائیے کون سی کھولوں؟', 'curious');
    }
    return prevRunNative(cmd);
  };
  // 5. V.I.C.H.I v4 Master Command Router
  const origRun = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim();
    if (!cmd) return;
    const lower = cmd.toLowerCase();

    if (pendingConfirm) {
      log(`> ${cmd}`, 'user');
      if (/^(yes|haan|han|ji|ok|karo|bhej|delete|ہاں|جی)/i.test(lower)) {
        const act = pendingConfirm; pendingConfirm = null;
        if (act.type === 'delete_dups') VichiNative.deleteDuplicates();
        else if (act.type === 'a11y_click') {
          VichiNative.a11yClickText(act.target);
          log('Confirmed & executed!', 'vichi');
          say('[warm] جی بالکل، کر دیا ہے۔', 'warm');
        }
        return;
      }
      if (/^(no|nahi|mat|cancel|chhoro|نہیں)/i.test(lower)) {
        pendingConfirm = null;
        log('Action cancel kar diya gaya.', 'vichi');
        say('[calm] ٹھیک ہے، منسوخ کر دیا ہے۔', 'calm');
        return;
      }
    }

    if (/(duplicate|faltu|storage saaf|junk|ڈپلیکیٹ)/i.test(lower)) {
      log(`> ${cmd}`, 'user');
      log('Duplicate photos & videos scan kar raha hoon...', 'warn');
      const r = JSON.parse(VichiNative.scanDuplicates());
      if (!r.duplicateCount) {
        log('Koi duplicate photo ya video nahi mili! Storage clean hai.', 'vichi');
        return say('[warm] کوئی ڈپلیکیٹ فائل نہیں ملی، آپ کی اسٹوریج صاف ہے۔', 'warm');
      }
      pendingConfirm = { type: 'delete_dups' };
      log(`${r.duplicateCount} duplicate files mili (${r.wastedMB} MB). Kya main delete kar doon? Haan/Na bolein.`, 'warn');
      return say(`[curious] ${r.duplicateCount} ڈپلیکیٹ فائلیں ملی ہیں جن سے ${r.wastedMB} ایم بی ضائع ہو رہی ہے۔ کیا میں انہیں ڈیلیٹ کر دوں؟ ہاں یا نہ بولیں۔`, 'curious');
    }

    if (/(malware|virus|security scan|app scan|وائرس|مالویئر)/i.test(lower)) {
      log(`> ${cmd}`, 'user');
      const r = JSON.parse(VichiNative.scanMalware());
      if (!r.flaggedCount) {
        log(`${r.scannedApps} apps scan huin — koi khatarnak malware app nahi mili!`, 'vichi');
        return say(`[cheerful] ${r.scannedApps} ایپس اسکین کی گئیں، کوئی مشکوک یا خطرناک ایپ نہیں ملی۔`, 'cheerful');
      }
      const list = r.flagged.map(a => `${a.name} [${a.risk}: ${a.reasons}]`).join(' | ');
      log(`Alert (${r.flaggedCount} risky apps): ${list}`, 'err');
      return say(`[serious] خبردار! ${r.flaggedCount} مشکوک ایپس ملی ہیں۔ اسکرین پر تفصیل دیکھیں۔`, 'serious');
    }

    if (/(reminders dikhao|list reminders|all reminders)/i.test(lower)) {
      log(`> ${cmd}`, 'user');
      const r = JSON.parse(VichiNative.listReminders());
      log(`Saved Reminders (${r.reminders.length}): ` + r.reminders.map(x => `${x.title}${x.message ? ': ' + x.message : ''} (${new Date(x.triggerAtMs).toLocaleString()})`).join(', '), 'vichi');
      return say(`[calm] آپ کے ${r.reminders.length} ریمائنڈر محفوظ ہیں۔`, 'calm');
    }

    if (/(remind|yaad dila|birthday|game event|یاد دلا|سالگرہ)/i.test(lower)) {
      log(`> ${cmd}`, 'user');
      const tMs = parseQuickReminderTime(cmd);
      const cleanTask = extractReminderTask(cmd);
      const cat = /birthday|سالگرہ/i.test(lower) ? 'Birthday' : (/game|event/i.test(lower) ? 'Game Event' : 'Reminder');
      if (/\b(daily|roz|har\s*roz)\b/i.test(lower) && VichiNative.setDailyCustomReminder) { const dt = new Date(tMs); VichiNative.setDailyCustomReminder(cleanTask, dt.getHours(), dt.getMinutes()); } else VichiNative.scheduleReminder('', cat, cleanTask, tMs, cat);
      const when = new Date(tMs).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
      log(`${cat} set for ${when}: "${cleanTask}"`, 'vichi');
      return say(`[warm] ٹھیک ہے، ${when} کے لیے ریمائنڈر سیٹ کر دیا ہے: ${cleanTask}`, 'warm');
    }

    if (/(phone update|system update|software update|اپڈیٹ چیک)/i.test(lower)) {
      log(`> ${cmd}`, 'user');
      const u = JSON.parse(VichiNative.checkUpdates());
      const apps = u.recentAppUpdates.map(a => `${a.app} v${a.version}`).join(', ');
      log(`${u.device} | Android ${u.androidVersion} | Patch: ${u.securityPatch} | Recent Updates: ${apps}`, 'vichi');
      return say(`[calm] آپ کا فون اینڈرائیڈ ${u.androidVersion} پر ہے اور سیکیورٹی پیچ ${u.securityPatch} ہے۔`, 'calm');
    }

    if (/(video trim|video cut|video mute|video compress|video.*speed|slow\s*motion|ویڈیو)/i.test(lower)) {
      log(`> ${cmd}`, 'user');
      const v = JSON.parse(VichiNative.getLatestMedia('video'));
      if (!v.ok) { log(v.message, 'err'); return; }
      const m = lower.match(/(\d+)\s*(?:se|to|-)\s*(\d+)/i);
      const startMs = m ? parseInt(m[1], 10) * 1000 : 0;
      const endMs = m ? parseInt(m[2], 10) * 1000 : 0;
      const mute = /mute|awaz band/i.test(lower);
      const comp = /compress|chota|720/i.test(lower);
      const spM = lower.match(/(\d(?:\.\d+)?)\s*x/); const spd = spM ? parseFloat(spM[1]) : (/slow/i.test(lower) ? 0.5 : (/fast/i.test(lower) ? 1.5 : 1.0));
      log(`Media3 Video Edit (${spd}x): ${v.name}...`, 'warn');
      VichiNative.editVideo(v.uri, startMs, endMs, mute, comp, spd);
      return say('[calm] ویڈیو ایڈٹ شروع کر دیا ہے، مکمل ہونے پر بتا دوں گا۔', 'calm');
    }

    if (/(photo|pic|tasveer|تصویر).*(filter|bw|black|warm|cyber|bright)/i.test(lower)) {
      log(`> ${cmd}`, 'user');
      const p = JSON.parse(VichiNative.getLatestMedia('image'));
      if (!p.ok) { log(p.message, 'err'); return; }
      const f = /black|bw/i.test(lower) ? 'bw' : (/warm/i.test(lower) ? 'warm' : (/cyber/i.test(lower) ? 'cyber' : 'bright'));
      const res = JSON.parse(VichiNative.editPhotoFilter(p.uri, f));
      log(res.ok ? `Filter applied! Saved Pictures/VICHI/${res.name}` : res.message, res.ok ? 'vichi' : 'err');
      return say(res.ok ? '[warm] تصویر پر فلٹر لگا کر محفوظ کر دیا ہے۔' : '[serious] فلٹر نہیں لگ سکا۔', 'warm');
    }

    if (/(photo|pic|tasveer|تصویر).*(edit|ai|blur|studio|background|ایڈٹ)/i.test(lower)) {
      log(`> ${cmd}`, 'user');
      return runAiPhotoEdit(cmd);
    }

    if (/(whatsapp|instagram|insta|youtube|facebook|tiktok|telegram|chrome).*(msg|message|chat|bhej|likh|send|status|updates?|dekhao|dikhao|check|scroll|reel|like|comment|follow|story|search|type|khol\s*ke|krke|karke|aur)/i.test(lower) || /(msg|message)\s*(bhejo|send|karo|kro|likho)|type\s*k[ae]?ro|screen\s*par|tap\s*k[ae]?ro|reels?\s*scroll|scroll\s*k[ae]?ro/i.test(lower)) {
      log(`> ${cmd}`, 'user');
      return runPhoneAgent(cmd);
    }

    if (/(strategy|plan banao|tactics|حکمت عملی)/i.test(lower)) {
      log(`> ${cmd}`, 'user');
      const cfg = getCfg();
      if (cfg.geminiKey && navigator.onLine) {
        log('Strategy tayyar kar raha hoon...', 'warn');
        try {
          const out = await geminiCall(cfg.geminiModel || 'gemini-4-hydrogen', {
            contents: [{ parts: [{ text: `Create a sharp, practical, numbered strategy in Roman Urdu for: ${cmd}. Also provide a 2-sentence pure Urdu voice summary.` }] }]
          });
          const txt = out?.candidates?.[0]?.content?.parts?.[0]?.text || 'Strategy ready.';
          log(txt, 'vichi');
          return say('[warm] میں نے آپ کے لیے بہترین حکمت عملی تیار کر دی ہے، اسکرین پر دیکھیں۔', 'warm');
        } catch {}
      }
      log('Offline Strategy Framework: 1) Goal define karein 2) Top 3 bottlenecks hatayein 3) Daily 25-min focused execution 4) Har raat review.', 'vichi');
      return say('[calm] آف لائن اسٹریٹیجی تیار کر دی ہے۔', 'calm');
    }

    return origRun(cmd);
  };
})();

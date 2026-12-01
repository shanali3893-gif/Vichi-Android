(function () {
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

  ['btnNativeMic', 'btnMic'].forEach(id => {
    const el = document.getElementById(id);
    if (el) el.addEventListener('click', (e) => {
      e.preventDefault(); e.stopImmediatePropagation();
      if (nativeListening) { VichiNative.stopVoice(); nativeListening = false; }
      else startVoiceNative();
    }, true);
  });

  // 3. Offline Native Urdu TTS fallback hook
  const origSpeak = window.speak;
  window.speak = async function (taggedUrdu, emo) {
    const cfg = getCfg();
    if (cfg.voiceEngine === 'termux' || (!navigator.onLine && cfg.voiceEngine !== 'browser')) {
      const plain = String(taggedUrdu || '').replace(/\[(calm|warm|empathetic|curious|cheerful|serious|soft)\]/gi, '').trim();
      if (plain) VichiNative.ttsSpeak(plain, 0.94, 0.88);
      return;
    }
    return origSpeak.call(this, taggedUrdu, emo);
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
        contents: [{ parts: [{ text: prompt }, { inlineData: { mimeType: 'image/jpeg', data: b64Obj.base64 } }] }],
        generationConfig: { responseModalities: ['TEXT', 'IMAGE'] }
      });
      const imgPart = data?.candidates?.[0]?.content?.parts?.find(p => p.inlineData?.data);
      if (!imgPart) throw new Error('AI ne edited photo wapas nahi bheji');
      const saved = JSON.parse(VichiNative.saveBase64Photo(imgPart.inlineData.data, 'VICHI_AI'));
      log(saved.ok ? `AI Edited Photo saved: Pictures/VICHI/${saved.name}` : 'Save error', saved.ok ? 'vichi' : 'err');
      say(saved.ok ? '[cheerful] آپ کی تصویر اے آئی سے ایڈٹ کر کے گیلری میں محفوظ کر دی ہے۔' : '[serious] تصویر محفوظ نہیں ہو سکی۔', 'cheerful');
    } catch (e) {
      log(`AI Image fallback: ${e.message}. Offline filter use ho sakta hai ("photo warm/bw filter").`, 'err');
    }
  }

  async function runPhoneAgent(goal) {
    if (!VichiNative.isAccessibilityEnabled()) {
      log('Phone control ke liye Accessibility ON karein (Agar blocked ho to App Info -> 3 dots -> Allow Restricted Settings).', 'warn');
      say('[serious] اس کام کے لیے ایکسیسیبلٹی سیٹنگ آن کریں۔', 'serious');
      VichiNative.openAccessibilitySettings();
      return;
    }
    const cfg = getCfg();
    if (!cfg.geminiKey || !navigator.onLine) {
      log('Multi-step app agent ke liye Gemini Key aur Internet zaroori hai.', 'warn');
      return;
    }
    log('V.I.C.H.I. Agent screen par kaam shuru kar raha hai...', 'warn');
    for (let step = 0; step < 6; step++) {
      const screen = VichiNative.a11yDumpScreen();
      const prompt = `You are an Android UI Automation Agent. Goal: "${goal}".
Current Screen JSON: ${screen}
Rules: NEVER click Send/Pay/Delete buttons directly—instead return action="confirm_send" with a question!
Return ONLY JSON: {"action":"open_app|click_text|type_text|scroll|confirm_send|done","target":"app pkg or button text","text":"text to type","reply_ur":"short Urdu status"}`;
      const res = await geminiCall(cfg.geminiModel || 'gemini-3.5-flash-lite', {
        contents: [{ parts: [{ text: prompt }] }],
        generationConfig: { responseMimeType: 'application/json' }
      });
      const plan = JSON.parse((res?.candidates?.[0]?.content?.parts?.[0]?.text || '{}').replace(/```json|```/g, '').trim());
      if (plan.action === 'open_app') VichiNative.openApp(plan.target, plan.target);
      else if (plan.action === 'click_text') VichiNative.a11yClickText(plan.target);
      else if (plan.action === 'type_text') VichiNative.a11yTypeText(plan.text || '', plan.target || '');
      else if (plan.action === 'scroll') VichiNative.a11yScroll(plan.target || 'down');
      else if (plan.action === 'confirm_send') {
        pendingConfirm = { type: 'a11y_click', target: plan.target || 'Send' };
        log(plan.reply_ur || 'Message type ho gaya hai—kya main Send daba doon? Haan/Na bolein.', 'warn');
        say('[curious] میسج ٹائپ ہو گیا ہے، کیا میں سینڈ بٹن دبا دوں؟ ہاں یا نہ بولیں۔', 'curious');
        return;
      } else {
        log(plan.reply_ur || 'Kaam mukammal ho gaya.', 'vichi');
        say('[warm] آپ کا کام مکمل ہو گیا ہے۔', 'warm');
        return;
      }
      await new Promise(r => setTimeout(r, 1400));
    }
  }

  function parseQuickReminderTime(txt) {
    const now = Date.now();
    const minM = txt.match(/(\d+)\s*(?:min|minute|منٹ)/i);
    if (minM) return now + parseInt(minM[1], 10) * 60000;
    const hrM = txt.match(/(\d+)\s*(?:hr|hour|ghante|گھنٹے)/i);
    if (hrM) return now + parseInt(hrM[1], 10) * 3600000;
    if (/kal|tomorrow|کل/i.test(txt)) return now + 24 * 3600000;
    return now + 60000;
  }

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
      log(`Saved Reminders (${r.reminders.length}): ` + r.reminders.map(x => `${x.title} (${new Date(x.triggerAtMs).toLocaleString()})`).join(', '), 'vichi');
      return say(`[calm] آپ کے ${r.reminders.length} ریمائنڈر محفوظ ہیں۔`, 'calm');
    }

    if (/(remind|yaad dila|birthday|game event|یاد دلا|سالگرہ)/i.test(lower)) {
      log(`> ${cmd}`, 'user');
      const tMs = parseQuickReminderTime(cmd);
      const cat = /birthday|سالگرہ/i.test(lower) ? 'Birthday' : (/game|event/i.test(lower) ? 'Game Event' : 'Reminder');
      VichiNative.scheduleReminder('', cat, cmd, tMs, cat);
      const when = new Date(tMs).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
      log(`${cat} set for ${when}: "${cmd}"`, 'vichi');
      return say(`[warm] ٹھیک ہے، ${when} کے لیے ریمائنڈر سیٹ کر دیا ہے۔`, 'warm');
    }

    if (/(phone update|system update|software update|اپڈیٹ چیک)/i.test(lower)) {
      log(`> ${cmd}`, 'user');
      const u = JSON.parse(VichiNative.checkUpdates());
      const apps = u.recentAppUpdates.map(a => `${a.app} v${a.version}`).join(', ');
      log(`${u.device} | Android ${u.androidVersion} | Patch: ${u.securityPatch} | Recent Updates: ${apps}`, 'vichi');
      return say(`[calm] آپ کا فون اینڈرائیڈ ${u.androidVersion} پر ہے اور سیکیورٹی پیچ ${u.securityPatch} ہے۔`, 'calm');
    }

    if (/(video trim|video cut|video mute|video compress|ویڈیو)/i.test(lower)) {
      log(`> ${cmd}`, 'user');
      const v = JSON.parse(VichiNative.getLatestMedia('video'));
      if (!v.ok) { log(v.message, 'err'); return; }
      const m = lower.match(/(\d+)\s*(?:se|to|-)\s*(\d+)/i);
      const startMs = m ? parseInt(m[1], 10) * 1000 : 0;
      const endMs = m ? parseInt(m[2], 10) * 1000 : 0;
      const mute = /mute|awaz band/i.test(lower);
      const comp = /compress|chota|720/i.test(lower);
      log(`Media3 Video Edit shuru: ${v.name}...`, 'warn');
      VichiNative.editVideo(v.uri, startMs, endMs, mute, comp, 1.0);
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

    if (/(whatsapp par|msg bhejo|message bhejo|type karo|screen par|tap karo|scroll)/i.test(lower)) {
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

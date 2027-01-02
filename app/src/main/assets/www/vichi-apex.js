(function () {
  if (!window.VichiNative) return;
  const N = window.VichiNative;
  const say = (t, e = 'calm') => window.speak && window.speak(t, e);
  const log = (t, ty = 'vichi') => window.logTerminal && window.logTerminal(t, ty);

  function cfgJson() {
    let c = {}, p = {};
    try { c = JSON.parse(localStorage.getItem('vichi_config_v1') || '{}'); } catch {}
    try { p = JSON.parse(localStorage.getItem('vichi_pro_cfg_v1') || '{}'); } catch {}
    return JSON.stringify(Object.assign({}, c, p));
  }

  let pendingAlarm = null, pendingBday = null;
  setTimeout(() => { const tc = document.querySelector('.top-controls'); if (tc && !document.getElementById('btnV8Hub') && N.openV8Hub) { const b = document.createElement('button'); b.type = 'button'; b.className = 'hud-btn active'; b.id = 'btnV8Hub'; b.textContent = 'V8 HUB'; b.onclick = () => N.openV8Hub(); tc.appendChild(b); } }, 800);
  window.__onAgentTelemetry = (step, max, pkg, act, st) => {
    const shortPkg = String(pkg || '').split('.').pop() || 'screen';
    const txt = `AGENT [${step}/${max}] ${shortPkg} -> ${act}${st ? ': ' + st : ''}`;
    if (window.__onLiveProgress) window.__onLiveProgress('AGENT', Math.round((step / max) * 100), txt);
  };
  window.__onVichiOtp = (code, src) => {
    log(`OTP Detected (${src}): ${code} — "OTP daal do" bolein.`, 'warn');
  };
  window.__onProactiveEvent = (kind, data) => {
    if (kind === 'alarm') {
      const [hm, title] = String(data).split('|');
      const [h, m] = (hm || '5:0').split(':').map(x => parseInt(x, 10) || 0);
      pendingAlarm = { h, m, title: title || 'Match/Plan' };
      log(`Proactive Alarm Offer: ${title} -> ${h}:${String(m).padStart(2, '0')} AM lagayein? (Haan/Na)`, 'warn');
    } else if (kind === 'birthday') {
      pendingBday = data;
      log(`Birthday Detected: ${data} — "Calendar mein add karo" bolein.`, 'warn');
    }
  };
  window.__onStepSession = (r) => { const d = JSON.parse(r || '{}'); if (!d.ok) return log(d.message || 'Sensor unavailable', 'warn'); if (typeof d.km !== 'undefined') { const m = `OFFLINE ${String(d.mode || 'walk').toUpperCase()}: ${d.steps} steps | ${d.km} km | ${d.mins} min | ~${d.kcal} kcal`; log(m, 'vichi'); say(`[cheerful] آپ نے ${d.steps} قدم، یعنی ${d.km} کلومیٹر مکمل کیے۔`, 'cheerful'); } else log(`Offline ${d.mode} tracking ACTIVE (zero internet needed)!`, 'vichi'); };
  window.__onStepSummary = (r) => { const d = JSON.parse(r || '{}'); log(`Today Offline: ${d.steps || 0} steps (~${d.km || '0.00'} km)` + (d.sessionActive ? ` | Active Session: ${d.sessionSteps} steps (~${d.sessionKm} km)` : ''), 'vichi'); say(`[warm] آج آپ نے ${d.steps || 0} قدم یعنی ${d.km || 0} کلومیٹر چلے ہیں۔`, 'warm'); };
  window.__onStepsResult = (steps) => {
    const msg = steps >= 0 ? `Aaj abhi tak ${steps} steps count hue hain.` : 'Is device mein hardware step sensor nahi mila (My Zong Step Counter check karein).';
    log(msg, 'vichi'); say(steps >= 0 ? `[warm] آج ابھی تک ${steps} اسٹیپس ہو چکے ہیں۔` : '[calm] ہارڈویئر اسٹیپ سینسر نہیں ملا۔', 'warm');
  };

  async function selfGeneratePatch(req) {
    let c = {}; try { c = JSON.parse(localStorage.getItem('vichi_config_v1') || '{}'); } catch {}
    if (!c.geminiKey) return log('Self-coding ke liye Gemini key daalein.', 'warn');
    log('Termux ke liye khud feature code likh raha hoon...', 'warn');
    try {
      const pr = `Generate a safe Termux python/bash patch script for ~/VichiAndroid to add: "${req}". Include python3 ~/test_v6_integrity.py verification at the end, and NEVER run git push automatically. Return ONLY raw script.`;
      const txt = window.VichiAI ? await VichiAI.askText(pr) : await (await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(c.geminiModel || 'gemini-3.5-flash-lite')}:generateContent?key=${encodeURIComponent(c.geminiKey)}`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ contents: [{ parts: [{ text: pr }] }] }) })).json().then(d => d?.candidates?.[0]?.content?.parts?.[0]?.text || '');
      const code = txt.replace(/```[a-z]*|```/gi, '').trim();
      if (code) N.sendPatchToTermux(code);
    } catch (e) { log('Code gen error: ' + e.message, 'err'); }
  }

  const prev = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();

    if (pendingAlarm) {
      if (/^(yes|haan|han|ji|ok|laga|karo|ہاں)/i.test(l)) { const a = pendingAlarm; pendingAlarm = null; N.setSystemAlarm(a.h, a.m, a.title); return; }
      if (/^(no|nahi|mat|cancel|نہیں)/i.test(l)) { pendingAlarm = null; return say('[calm] ٹھیک ہے، الارم منسوخ کر دیا۔', 'calm'); }
    }

    if (/(briefing|morning\s*brief|aaj\s*ka\s*status|daily\s*brief)/i.test(l)) {
      log('> ' + cmd, 'user');
      const bat = JSON.parse(N.getBattery ? N.getBattery() : '{}')?.data?.percentage ?? '--';
      const rems = JSON.parse(N.listReminders ? N.listReminders() : '{}')?.reminders?.length ?? 0;
      const notifs = JSON.parse(N.getRecentNotifications ? N.getRecentNotifications() : '[]').length;
      const otp = JSON.parse(N.getLastOtp ? N.getLastOtp() : '{}')?.code || 'None';
      const kb = N.getLearnedSummary ? N.getLearnedSummary() : '';
      log(`DAILY BRIEF | Battery: ${bat}% | Reminders: ${rems} | Notifs: ${notifs} | OTP: ${otp}\nLearned KB: ${kb}`, 'vichi');
      N.readHardwareSteps && N.readHardwareSteps();
      return say(`[warm] بریفنگ: بیٹری ${bat} فیصد، ${rems} ریمائنڈرز، اور ${notifs} حالیہ نوٹیفیکیشنز ہیں۔ کیا میں سموسا یا زونگ ایم بی کلیم چیک کروں؟`, 'warm');
    }
    if (/(kya\s*seekha|learned\s*knowledge|saved\s*knowledge)/i.test(l)) {
      log('> ' + cmd, 'user');
      const kb = N.getLearnedSummary ? N.getLearnedSummary() : 'None';
      log('Self-Learned Knowledge: ' + kb, 'vichi');
      return say('[warm] میں نے یہ موضوعات سیکھ کر محفوظ کیے ہیں، اسکرین پر دیکھیں۔', 'warm');
    }
    if (/(otp|verification\s*code|pin)\s*(batao|dekho|kya hai|daal|paste|likho|fill)/i.test(l) && !/gmail/i.test(l)) {
      log('> ' + cmd, 'user');
      const o = JSON.parse(N.getLastOtp ? N.getLastOtp() : '{}');
      if (!o.code) { log('Abhi koi naya OTP notification nahi aaya.', 'warn'); return say('[calm] ابھی کوئی نیا او ٹی پی نہیں ملا۔', 'calm'); }
      if (/(daal|paste|likho|fill)/i.test(l)) N.typeLastOtp();
      log(`Last OTP (${o.source}): ${o.code}`, 'vichi');
      return say(`[warm] آخری او ٹی پی کوڈ ${o.code} ہے۔`, 'warm');
    }

    if (/(kitne\s*steps|step\s*count|steps\s*batao|qadam)/i.test(l) && !/zong/i.test(l)) {
      log('> ' + cmd, 'user'); N.readHardwareSteps && N.readHardwareSteps(); return;
    }

    const alarmM = l.match(/(?:subah|subha|sham|raat|kal)?\s*(\d{1,2})(?::(\d{2}))?\s*(am|pm|baje|bhaje).*alarm/i) || l.match(/alarm.*(\d{1,2})(?::(\d{2}))?\s*(am|pm|baje|bhaje)?/i);
    if (alarmM) {
      log('> ' + cmd, 'user');
      let h = parseInt(alarmM[1], 10); const m = parseInt(alarmM[2] || '0', 10);
      if (/pm|sham|raat/i.test(l) && h < 12) h += 12;
      N.setSystemAlarm(h, m, cmd); return;
    }

    if (/calendar.*(birthday|event|add|reminder)|birthday.*calendar/i.test(l)) {
      log('> ' + cmd, 'user');
      const title = pendingBday || cmd.replace(/calendar|mein|me|add|karo|kro|set/gi, ' ').trim() || 'Birthday';
      pendingBday = null; N.addCalendarEvent(title, cmd, Date.now() + 86400000); return;
    }

    if (/^(?:vichi\s*ruko|agent\s*(?:band|stop|roko)|stop\s*agent|ruko)$/i.test(l)) { log('> ' + cmd, 'user'); N.stopAgent && N.stopAgent(); window.stopAllSpeech && window.stopAllSpeech(); return say('[calm] جی، تمام ایجنٹس اور آواز روک دی ہے۔', 'calm'); }
    if (/(clipboard|copy\s*(?:kya|kiya)\s*hai).*(padho|parho|dekho|batao|analyze|translate)/i.test(l)) {
      log('> ' + cmd, 'user'); const cb = N.getClipboardText ? N.getClipboardText() : '';
      if (!cb) { log('Clipboard khali hai.', 'warn'); return say('[calm] کلپ بورڈ خالی ہے۔', 'calm'); }
      log('Clipboard: ' + cb.slice(0, 300), 'vichi');
      if (/(analyze|translate|explain)/i.test(l) && window.VichiAI) { const ans = await VichiAI.askText('Explain or translate this copied text concisely in Roman Urdu:\n' + cb.slice(0, 2000)); if (ans) { log(ans, 'vichi'); return say('[warm] کلپ بورڈ کا خلاصہ اسکرین پر ہے۔', 'warm'); } }
      return say('[warm] کلپ بورڈ کا متن اسکرین پر دکھا دیا ہے۔', 'warm');
    }
    if (/\bpdf\b/i.test(l) && /(dhoondo|dhundo|find|search|padho|parho|read|summary|summarize|dikhao|open|kholo)/i.test(l)) {
      log('> ' + cmd, 'user');
      const q = cmd.replace(/\b(pdf|dhoondo|dhundo|find|search|padho|parho|read|summary|summarize|dikhao|open|kholo|meri|mera|download|wali|ka|ki|ke|ko|se|karo|kro)\b/gi, ' ').trim();
      const res = JSON.parse(N.findPdfs ? N.findPdfs(q) : '{"ok":false,"items":[]}');
      if (!res.ok || !res.items || !res.items.length) { log('Koi matching PDF file nahi mili.', 'warn'); return say('[calm] فون میں یہ پی ڈی ایف فائل نہیں ملی۔', 'calm'); }
      const item = res.items[0];
      log(`PDF Found (${res.items.length}): ${item.name} (${item.sizeKB}KB)`, 'vichi');
      if (/(open|kholo)/i.test(l) && !/(padho|parho|read|summary|summarize)/i.test(l)) { N.openMediaUri(item.uri); return say('[warm] پی ڈی ایف کھول دی ہے۔', 'warm'); }
      if (window.VichiAI && navigator.onLine && N.renderPdfPage) {
        log('PDF pages render aur summarize ho rahe hain...', 'warn');
        const parts = [{ text: `Read and summarize this PDF (${item.name}) concisely in Roman Urdu bullets + 1 short Urdu summary.` }];
        for (let i = 0; i < 3; i++) {
          const pg = JSON.parse(N.renderPdfPage(item.uri, i));
          if (!pg.ok || !pg.b64) break;
          parts.push({ inlineData: { mimeType: 'image/jpeg', data: pg.b64 } });
          if (i + 1 >= (pg.pageCount || 1)) break;
        }
        const sum = await VichiAI.vision(parts, { timeoutMs: 25000 });
        if (sum) { log(sum, 'vichi'); return say('[warm] پی ڈی ایف کا خلاصہ اسکرین پر موجود ہے۔', 'warm'); }
      }
      N.openMediaUri(item.uri); return say('[warm] پی ڈی ایف کھول دی ہے۔', 'warm');
    }
    if (/(proactive|pending)\s*(events?|alerts?|updates?)/i.test(l)) {
      log('> ' + cmd, 'user');
      const arr = JSON.parse(N.getProactiveEvents ? N.getProactiveEvents() : '[]');
      if (/clear|saaf/i.test(l)) { N.clearProactiveEvents && N.clearProactiveEvents(); return log('Proactive queue clear kar di.', 'vichi'); }
      log(arr.length ? arr.map(x => `[${x.kind}] ${x.data}`).join('\n') : 'Koi pending proactive alert nahi.', 'vichi');
      return say(arr.length ? `[warm] آپ کے ${arr.length} پرو ایکٹو الرٹس محفوظ ہیں۔` : '[calm] کوئی نیا الرٹ نہیں ہے۔', 'calm');
    }
    if (/(?:daily|roz|har\s*roz).*(simosa|zong)|(simosa|zong).*(routine|auto)/i.test(l)) {
      log('> ' + cmd, 'user');
      const app = /zong/i.test(l) ? 'zong' : 'simosa';
      const on = !/\b(off|band|cancel|stop)\b/i.test(l);
      const hm = l.match(/(\d{1,2})(?::(\d{2}))?\s*(am|pm|baje)?/);
      let h = hm ? parseInt(hm[1], 10) : 9, m = hm && hm[2] ? parseInt(hm[2], 10) : 0;
      if (hm && /pm|sham|raat/i.test(l) && h < 12) h += 12;
      if (N.setDailyRoutine) N.setDailyRoutine(app, h, m, on);
      log(`Daily ${app.toUpperCase()} Routine ${on ? 'ON (' + h + ':' + String(m).padStart(2, '0') + ')' : 'OFF'}`, 'vichi');
      return say(on ? `[warm] روزانہ ${app} روٹین سیٹ کر دی ہے۔` : `[calm] روزانہ ${app} روٹین بند کر دی ہے۔`, 'warm');
    }
    if (/\bcatalog\b|\bmanga\s*list\b/i.test(l)) {
      log('> ' + cmd, 'user');
      const ck = 'vichi_drive_index', list = JSON.parse(localStorage.getItem(ck) || '[]');
      if (/(add|save|likh)/i.test(l)) {
        const entry = cmd.replace(/.*?(?:add|save|likh)\s*(?:karo|kro)?\s*/i, '').trim();
        if (entry) { list.unshift({ txt: entry, ts: Date.now() }); localStorage.setItem(ck, JSON.stringify(list.slice(0, 60))); log('Catalog saved: ' + entry, 'vichi'); return say('[warm] کیٹلاگ میں محفوظ کر لیا ہے۔', 'warm'); }
      }
      log(list.length ? list.map((x, i) => `${i + 1}. ${x.txt}`).join('\n') : 'Catalog khali hai ("catalog add <naam/link>" bolein).', 'vichi');
      return say('[warm] کیٹلاگ اسکرین پر دکھا دیا ہے۔', 'warm');
    }
    if (/(model\s*switch|switch\s*log|routing\s*log)/i.test(l)) {
      log('> ' + cmd, 'user');
      const nl = N.getModelSwitchLog ? N.getModelSwitchLog() : '';
      const wl = window.VichiAI && VichiAI.switchLog ? VichiAI.switchLog() : '';
      log('Native Switches:\n' + (nl || 'None') + '\nWeb Switches:\n' + (wl || 'None'), 'vichi');
      return say('[warm] ماڈل سوئچ لاگ اسکرین پر دکھا دیا ہے۔', 'warm');
    }
    if (/^(?:\/handoff\b|handoff\s*prompt)/i.test(l) && N.buildHandoffPrompt) {
      log('> ' + cmd, 'user');
      const goal = cmd.replace(/^(?:\/handoff|handoff\s*prompt(?:\s*banao)?)\s*/i, '').trim() || 'Next V.I.C.H.I upgrade';
      const out = N.buildHandoffPrompt(goal, 'Android Kotlin 2.1.10 / Compose BOM 2025.02 / Room 2.6.1 / compileSdk 35');
      try { navigator.clipboard?.writeText(out); } catch {}
      log(out, 'vichi');
      return say('[warm] سیلف کنٹینڈ ہینڈ آف پرامپٹ تیار کر کے کلپ بورڈ میں کاپی کر دیا ہے۔', 'warm');
    }
    if (/^(?:\/feature\b|feature\s*contract)/i.test(l) && N.buildFeatureContract) {
      log('> ' + cmd, 'user');
      const shipped = !/\b(roadmap|planned|unbuilt|upcoming)\b/i.test(l);
      const name = cmd.replace(/^(?:\/feature|feature\s*contract)\s*/i, '').replace(/\b(roadmap|planned|unbuilt|upcoming|shipped)\b/gi, '').trim() || 'Feature';
      log(N.buildFeatureContract(name, shipped), 'vichi');
      return say('[warm] کراس لنکنگ کانٹریکٹ اسکرین پر دکھا دیا ہے۔', 'warm');
    }
    if (/^(?:\/critic\b|score\s*karo|critic\s*score)/i.test(l) && N.scoreCritic6D) {
      log('> ' + cmd, 'user');
      const med = /\b(image|photo)\b/i.test(l) ? 'IMAGE' : (/\b(video|reel)\b/i.test(l) ? 'VIDEO' : 'CODE');
      const body = cmd.replace(/^(?:\/critic|score\s*karo|critic\s*score)\s*/i, '').trim();
      const cr = JSON.parse(N.scoreCritic6D(body, med));
      const sc = Object.entries(cr.scores || {}).map(([k, v]) => `${k}:${v}`).join(' | ');
      log(`[CRITIC ${cr.passedAll ? 'PASS' : 'REWRITE'}] ${sc}\n${cr.biggestImprovement}\n${(cr.rewriteHints || []).join('\n')}`, cr.passedAll ? 'vichi' : 'warn');
      return say(cr.passedAll ? '[cheerful] کریٹک اسکور تمام شعبوں میں آٹھ یا زیادہ ہے۔' : '[calm] کچھ شعبوں کو بہتر کرنے کی ضرورت ہے، تفصیل اسکرین پر ہے۔', 'calm');
    }
    if (/^master\s*os\b/i.test(l) && N.masterOsRoute) {
      log('> ' + cmd, 'user');
      log('Master OS Route: ' + N.masterOsRoute(cmd.replace(/^master\s*os\s*/i, '')), 'vichi');
      return say('[warm] ماسٹر او ایس روٹ اسکرین پر ہے۔', 'warm');
    }
    if (/(governance|quota|budget)\s*(status|check|dikhao|prune)/i.test(l)) {
      log('> ' + cmd, 'user');
      if (/prune/i.test(l) && N.govPrune) { const pr = JSON.parse(N.govPrune()); log('Pruned stale records: ' + pr.pruned, 'vichi'); }
      const gs = N.govStatus ? N.govStatus() : '{}'; log('Governor Status: ' + gs, 'vichi');
      return say('[warm] گورننس اور کوٹا اسٹیٹس اسکرین پر دکھا دیا ہے۔', 'warm');
    }
    if (/(evolution\s*queue|missing\s*features?|upgrade\s*list)/i.test(l)) {
      log('> ' + cmd, 'user');
      const q = JSON.parse(N.getEvolutionQueue ? N.getEvolutionQueue() : '[]');
      log(q.length ? q.map((x, i) => `${i + 1}. [${x.priority}] ${x.title} — ${x.reason}`).join('\n') : 'Evolution queue khali hai.', 'vichi');
      return say(q.length ? `[warm] ایوولیوشن کیو میں ${q.length} آئٹمز محفوظ ہیں۔` : '[calm] ایوولیوشن کیو خالی ہے۔', 'warm');
    }
    if (/^(?:run(?:ning)?|walk(?:ing)?)\s*(?:shuru|start|on)/i.test(l)) { log('> ' + cmd, 'user'); N.startStepSession && N.startStepSession(/run/i.test(l) ? 'run' : 'walk'); return say('[warm] آف لائن اسٹیپ اور کلومیٹر ٹریکنگ شروع کر دی ہے۔', 'warm'); }
    if (/^(?:run(?:ning)?|walk(?:ing)?)\s*(?:khatam|stop|band|end)/i.test(l)) { log('> ' + cmd, 'user'); N.stopStepSession && N.stopStepSession(); return; }
    if (/(?:kitne\s*km|km\s*chale|walk\s*summary|running\s*summary|step\s*summary)/i.test(l)) { log('> ' + cmd, 'user'); N.getStepSummary && N.getStepSummary(); return; }
    if (/^(?:night(?:ly)?\s*step|step\s*alert)\s*(on|off)/i.test(l)) { log('> ' + cmd, 'user'); const on = /on/i.test(l); N.setNightStepAlert && N.setNightStepAlert(21, 0, on); return log('Nightly 9:00 PM Offline Step Summary: ' + (on ? 'ON' : 'OFF'), 'vichi'); }
    if (/^(?:v8\s*hub|compose\s*hub|hub\s*kholo|dashboard|open\s*hub)/i.test(l) && N.openV8Hub) { log('> ' + cmd, 'user'); N.openV8Hub(); return say('[warm] وی ایٹ نیٹیو ہب کھول دیا ہے۔', 'warm'); }
    if (/^(?:evals?|run\s*evals?|self\s*test)/i.test(l)) { log('> ' + cmd, 'user'); const er = JSON.parse(N.runTrajectoryEvals ? N.runTrajectoryEvals() : '{}'); log(`Trajectory Evals: ${er.passed}/${er.total}\n` + (er.results || []).map(x => `${x.passed ? 'PASS' : 'FAIL'} - ${x.name}: ${x.detail}`).join('\n'), 'vichi'); return say(`[warm] پانچ میں سے ${er.passed || 0} ایویل ٹیسٹ پاس ہو گئے ہیں۔`, 'warm'); }
    if (/(galtiyan|mistakes?|evolution\s*log|error\s*log)\s*(dikhao|batao|show|padho|parho)?/i.test(l)) {
      log('> ' + cmd, 'user');
      const ev = N.getEvolutionLog ? N.getEvolutionLog() : 'Log available nahi.';
      log('Evolution & Mistakes Log:\n' + ev, 'vichi');
      return say('[warm] میں نے اپنی غلطیوں اور سیکھنے کا لاگ اسکرین پر دکھا دیا ہے۔', 'warm');
    }
    if (/(background.*research|browser.*research|chrome.*research|seekho|learn.*about|collect\s*info)/i.test(l)) {
      log('> ' + cmd, 'user');
      const q = cmd.replace(/background|browser|chrome|mein|me|research|seekho|learn|about|collect|info|karo|kro/gi, ' ').trim();
      N.researchBackground(q || cmd, cfgJson());
      if (/(browser|chrome)/i.test(l) && N.openUrl) N.openUrl('https://www.google.com/search?q=' + encodeURIComponent(q || cmd));
      return;
    }

    if (/(termux.*code|khud\s*code|self\s*code|feature\s*code)/i.test(l)) {
      log('> ' + cmd, 'user'); return selfGeneratePatch(cmd);
    }

    const isSysAction = /(screenshot|key\s*bar|quick\s*setting|simosa|zong|etransit|t-cash|user\s*change|switch\s*user|developer\s*option|gaming\s*setting|kholo|open|on|off|band|chalu|toggle|clean|spam|delete|search|dikhao|check|otp|install|update|edit|photo|start|mode|setting|pucho|poochho|storage|optimize|drain|karo|kro|rasta|direction)/i.test(l);
    if (isSysAction && /(key\s*bar|quick\s*setting|user\s*change|mic\s*access|camera\s*access|device\s*control|flashlight|stopwatch|bedtime|etransit|file\s*manager|create.*contact|report\s*spam|screenshot|location|bluetooth|hotspot|airplane|auto\s*rotate|dnd|do not disturb|eye\s*comfort|screen\s*record|screen\s*cast|quick\s*share|developer\s*option|gaming\s*setting|battery.*(optimize|faltu|drain)|simosa|zong|gmail|email|drive|docs|manga|camera.*(night|slow|portrait|pro|qr|time lapse|shutter|120fps)|sound\s*recorder|audio\s*record|chatgpt|play\s*store|playstore|youtube\s*music|yt\s*music|direction|rasta|user\s*change|switch\s*user|etransit|t-cash|stopwatch|bedtime|contacts?.*(create|new|search)|file\s*manager)/i.test(l)) {
      log('> ' + cmd, 'user');
      if (/(direction|rasta)/i.test(l) && N.isAccessibilityEnabled && !N.isAccessibilityEnabled() && N.openMap) { const dest = cmd.replace(/\b(google|maps?|direction|directions|rasta|dikhao|batao|ka|ki|ke|to|par)\b/gi, ' ').trim(); if (dest) { N.openMap(dest); return say('[warm] گوگل میپس پر راستہ کھول رہا ہوں۔', 'warm'); } }
      const res = JSON.parse(N.startAgent(cmd, cfgJson()));
      if (!res.ok) { log(res.message || 'Accessibility ON karein.', 'warn'); say('[serious] پہلے ایکسیسیبلٹی آن کریں۔', 'serious'); }
      return;
    }
    return prev(raw);
  };
})();

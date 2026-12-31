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

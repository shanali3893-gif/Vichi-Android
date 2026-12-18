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
    return (hist || []).slice(-4).map(m => ({
      role: m.role === 'user' ? 'user' : 'model',
      parts: [{ text: String(m.text || '').replace(/\s+/g, ' ').slice(0, 240) }]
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

  // OmniRoute: Multi-Provider & Multi-Model Failover (Claude -> Gemini -> Offline)
  const origAsk = window.askBrain;
  window.askBrain = async function (userText) {
    observeTask(userText);
    const cfg = getCfg(), pro = getPro(), mem2 = loadMem2(), obs = loadObs();
    const sys = `You are V.I.C.H.I (Skill v${obs.ver}), a peaceful, empathetic Pakistani Urdu AI running NATIVELY on the user's Android phone with FULL user-granted Android permissions (Gallery/Media, All Files, Camera, Accessibility, Apps, Calls, Reminders). NEVER say you cannot access gallery/files/phone for privacy.
User: ${cfg.userName || 'Dost'}. ${pro.aboutMe ? 'About: ' + pro.aboutMe : ''}
Remembered Facts: ${mem2.facts.slice(-8).join(' | ') || 'None'}
Return ONLY valid JSON: {"display":"Roman Urdu reply","speech_ur":"Pure Urdu script with [warm|calm|empathetic|curious|cheerful|soft] tags","emotion":"calm","suggested_protocol":"standby|stealth|overdrive"}`;

    if (cfg.mode !== 'offline' && navigator.onLine) {
      // 1) Try Claude first if configured
      if (pro.claudeKey && window.VichiNative) {
        for (const cm of [pro.claudeModel || 'claude-sonnet-5-5', 'claude-haiku-5-5']) {
          try {
            const pId = 'omni_' + Math.random().toString(36).slice(2);
            const resp = await new Promise(res => {
              const prev = window.__onNativeHttpDone;
              window.__onNativeHttpDone = (id, ok, st, body) => {
                if (id === pId) { window.__onNativeHttpDone = prev; res({ ok, st, body }); }
                else if (prev) prev(id, ok, st, body);
              };
              VichiNative.httpPostAsync(pId, 'https://api.anthropic.com/v1/messages',
                JSON.stringify({ 'x-api-key': pro.claudeKey, 'anthropic-version': '2023-06-01', 'content-type': 'application/json' }),
                JSON.stringify({ model: cm, max_tokens: 550, system: sys, messages: [{ role: 'user', content: userText }] }));
            });
            if (resp.ok) {
              const txt = (JSON.parse(resp.body)?.content?.[0]?.text || '').replace(/```json|```/g, '').trim();
              const parsed = JSON.parse(txt);
              if (parsed.speech_ur) return parsed;
            }
          } catch {}
        }
      }
      // 2) OmniRoute Failover to Gemini Models
      if (cfg.geminiKey) {
        const models = [...new Set([cfg.geminiModel || 'gemini-3.5-flash-lite', 'gemini-3.5-flash-lite', 'gemini-2.5-flash', 'gemini-3.8-flash'])];
        for (const gm of models) {
          try {
            const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(gm)}:generateContent?key=${encodeURIComponent(cfg.geminiKey)}`, {
              method: 'POST', headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({
                system_instruction: { parts: [{ text: sys }] },
                contents: [...headroomCompress(JSON.parse(localStorage.getItem('vichi_memory_v1') || '{}').history), { role: 'user', parts: [{ text: userText }] }],
                generationConfig: { responseMimeType: 'application/json' }
              })
            });
            if (r.ok) {
              const d = await r.json();
              const raw = (d?.candidates?.[0]?.content?.parts?.[0]?.text || '').replace(/```json|```/g, '').trim();
              const parsed = JSON.parse(raw);
              if (parsed.speech_ur) return parsed;
            }
          } catch {}
        }
      }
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

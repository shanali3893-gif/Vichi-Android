(function () {
  if (!window.VichiNative) return;
  const N = window.VichiNative, KEY = 'vichi_yt_brain_v1';
  const say = (t, e = 'calm') => window.speak && window.speak(t, e);
  const log = (t, ty = 'vichi') => window.logTerminal && window.logTerminal(t, ty);

  const loadBrain = () => {
    try {
      const b = JSON.parse(localStorage.getItem(KEY) || '{}');
      return {
        growth: b.growth || ['AI Agents & Tech', 'Android Coding', 'Productivity & Focus', 'Islamic History'],
        entertainment: b.entertainment || ['Black Clover Anime', 'Spider-Verse Explained', 'BTTH Hindi', 'Football Highlights'],
        learned: b.learned || [],
        musicPref: b.musicPref || 'ask'
      };
    } catch { return { growth: ['AI Agents'], entertainment: ['Anime Hindi'], learned: [], musicPref: 'ask' }; }
  };
  const saveBrain = (b) => { b.learned = b.learned.slice(-35); localStorage.setItem(KEY, JSON.stringify(b)); };
  const cfgObj = () => { try { return JSON.parse(localStorage.getItem('vichi_config_v1') || '{}'); } catch { return {}; } };
  function cfgJson() {
    let p = {}; try { p = JSON.parse(localStorage.getItem('vichi_pro_cfg_v1') || '{}'); } catch {}
    return JSON.stringify(Object.assign({}, cfgObj(), p));
  }

  function learnTopic(cmd) {
    if (/^__yt_pick:/i.test(cmd)) return;
    const b = loadBrain(), l = cmd.toLowerCase();
    const isG = /(ai|code|coding|tech|study|quran|islamic|business|skill|learn|fitness|productivity|history|science|growth)/i.test(l);
    const bucket = isG ? b.growth : b.entertainment;
    const clean = cmd.replace(/\b(youtube|yt|par|pe|play|chalao|lagao|search|dikhao|show|song|without music|with music|vocals only)\b/gi, ' ').replace(/\s+/g, ' ').trim();
    if (clean.length > 3 && !bucket.some(x => x.toLowerCase() === clean.toLowerCase())) bucket.unshift(clean);
    b.growth = b.growth.slice(0, 14); b.entertainment = b.entertainment.slice(0, 14);
    b.learned.push({ q: clean, cat: isG ? 'growth' : 'entertainment', ts: Date.now() });
    saveBrain(b);
  }

  function runYtAgent(goal) {
    learnTopic(goal);
    if (N.isAccessibilityEnabled && !N.isAccessibilityEnabled() && !/^__yt_pick:/i.test(goal) && !/(skip\s*ad|subs|sync|shorts|notification|comment)/i.test(goal)) {
      const q = goal.replace(/\b(youtube|yt|par|pe|mein|me|play|chalao|lagao|search|karo|kro|official song|vocals only)\b/gi, ' ').replace(/\s+/g, ' ').trim();
      if (q && N.playMediaQuery) { N.playMediaQuery(q); return say('[warm] یوٹیوب میں سرچ کھول رہا ہوں، آٹو پلے کے لیے ایکسیسیبلٹی آن کریں۔', 'warm'); }
    }
    const res = JSON.parse(N.startAgent(goal, cfgJson()));
    if (!res.ok) { log(res.message || 'Accessibility ON karein.', 'warn'); say('[serious] پہلے ایکسیسیبلٹی آن کریں۔', 'serious'); }
  }

  let pendingPickCount = 0;
  window.__onYtResultsShown = (cnt) => { pendingPickCount = cnt || 0; };
  window.__onYtLearnedSync = (rawJson) => {
    try {
      const d = JSON.parse(rawJson), b = loadBrain();
      (d.growth || []).forEach(t => { if (t && !b.growth.includes(t)) b.growth.unshift(t); });
      (d.entertainment || []).forEach(t => { if (t && !b.entertainment.includes(t)) b.entertainment.unshift(t); });
      b.growth = b.growth.slice(0, 14); b.entertainment = b.entertainment.slice(0, 14); saveBrain(b);
    } catch {}
  };

  async function autoPickWhenBored() {
    const b = loadBrain(), hr = new Date().getHours(), c = cfgObj();
    let pick = '', reason = '';
    if (c.geminiKey && navigator.onLine) {
      try {
        if (window.VichiAI) { const qt = await VichiAI.askText(`Pick best YouTube query (hour=${hr}, music=${b.musicPref}). Growth:${b.growth.join(',')} Ent:${b.entertainment.join(',')}. Return ONLY JSON: {"query":"search query","reason_ur":"1 short Urdu line"}`, { jsonMode: true }); if (qt) { const j = JSON.parse(qt.replace(/```json|```/g, '').trim()); pick = j.query || ''; reason = j.reason_ur || ''; } }
        if (!pick) { const pr = `User is bored and doesn't know what to watch (hour=${hr}, musicPref=${b.musicPref}).
Growth list: ${b.growth.join(', ')}
Entertainment list: ${b.entertainment.join(', ')}
Recent history: ${b.learned.slice(-6).map(x => x.q).join(', ')}
Pick the single best video/song search query right now (respecting musicPref if song). Return ONLY JSON: {"query":"search query","reason_ur":"1 short warm Urdu sentence why"}`;
        const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(c.geminiModel || 'gemini-3.5-flash-lite')}:generateContent?key=${encodeURIComponent(c.geminiKey)}`, {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ contents: [{ parts: [{ text: pr }] }], generationConfig: { responseMimeType: 'application/json' } })
        });
        if (r.ok) {
          const j = JSON.parse(((await r.json())?.candidates?.[0]?.content?.parts?.[0]?.text || '').replace(/```json|```/g, '').trim());
          pick = j.query || ''; reason = j.reason_ur || '';
        } }
      } catch {}
    }
    if (!pick) {
      const pool = (hr >= 6 && hr < 17) ? b.growth.concat(b.entertainment) : b.entertainment.concat(b.growth);
      pick = pool[Math.floor(Math.random() * Math.min(4, pool.length))] || 'AI Agents explained';
      reason = `آپ کی پسندیدہ لسٹ سے "${pick}" منتخب کیا ہے۔`;
    }
    log(`Autonomous Pick: "${pick}"`, 'vichi');
    say(`[warm] ${reason}`, 'warm');
    return runYtAgent(`YouTube par ${pick} play karo`);
  }

  function openListsModal() {
    let ov = document.getElementById('vytOv');
    if (!ov) { ov = document.createElement('div'); ov.id = 'vytOv'; ov.style.cssText = 'position:fixed;inset:0;z-index:9999;background:rgba(2,8,15,.92);display:flex;align-items:center;justify-content:center;padding:12px'; document.body.appendChild(ov); }
    const draw = () => {
      const b = loadBrain();
      const mkRows = (cat, arr) => arr.map((x, i) => `<div style="display:flex;justify-content:space-between;align-items:center;padding:5px 0;border-bottom:1px solid rgba(0,229,255,.15);font-size:12px"><span>${x}</span><div style="display:flex;gap:4px"><button class="hud-btn active" data-yp="${x}" style="padding:3px 7px">PLAY</button><button class="hud-btn danger" data-yd="${cat}:${i}" style="padding:3px 7px">X</button></div></div>`).join('');
      ov.innerHTML = `<div style="width:94%;max-width:440px;max-height:85vh;overflow:auto;background:#031321;border:1px solid #00e5ff;padding:14px;color:#d8f6ff;font-family:monospace">
        <div style="display:flex;justify-content:space-between;color:#00e5ff;font-family:Orbitron,sans-serif;font-size:12px;margin-bottom:8px"><span>YOUTUBE AI TASTE HUB</span><button class="hud-btn danger" id="vytCls">X</button></div>
        <div style="display:flex;gap:6px;flex-wrap:wrap;margin-bottom:8px">
          <button class="hud-btn active" id="vytSync">SYNC HOME</button>
          <button class="hud-btn" id="vytSubs">SUBS & REPLIES</button>
          <button class="hud-btn" id="vytMus">MUSIC: ${b.musicPref.toUpperCase()}</button>
        </div>
        <div style="color:#34d399;font-size:11px;margin:6px 0">GROWTH LIST</div>${mkRows('growth', b.growth)}
        <div style="color:#ffb300;font-size:11px;margin:10px 0 6px">ENTERTAINMENT LIST</div>${mkRows('entertainment', b.entertainment)}
        <button class="hud-btn active" id="vytAdd" style="width:100%;margin-top:10px">+ ADD TOPIC</button></div>`;
      ov.style.display = 'flex';
      ov.querySelector('#vytCls').onclick = () => { ov.style.display = 'none'; };
      ov.querySelector('#vytSync').onclick = () => { ov.style.display = 'none'; runYtAgent('YouTube sync home suggestions'); };
      ov.querySelector('#vytSubs').onclick = () => { ov.style.display = 'none'; runYtAgent('YouTube notifications comment reply'); };
      ov.querySelector('#vytMus').onclick = () => { const nb = loadBrain(), ord = ['ask', 'without', 'with']; nb.musicPref = ord[(ord.indexOf(nb.musicPref) + 1) % 3]; saveBrain(nb); draw(); };
      ov.querySelector('#vytAdd').onclick = () => { const t = prompt('Topic/Creator likhein:'); if (!t) return; const g = confirm('OK = Growth List, Cancel = Entertainment List'); const nb = loadBrain(); (g ? nb.growth : nb.entertainment).unshift(t.trim()); saveBrain(nb); draw(); };
      ov.querySelectorAll('[data-yp]').forEach(el => { el.onclick = () => { ov.style.display = 'none'; runYtAgent('YouTube par ' + el.getAttribute('data-yp') + ' play karo'); }; });
      ov.querySelectorAll('[data-yd]').forEach(el => { el.onclick = () => { const [c, i] = el.getAttribute('data-yd').split(':'); const nb = loadBrain(); nb[c].splice(+i, 1); saveBrain(nb); draw(); }; });
    };
    draw();
  }

  let pendingMusicQ = null;
  const prev = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();

    if (pendingPickCount > 0) {
      const m = l.match(/^(?:number\s*)?(\d|pehli|first|1st|doosri|second|2nd|teesri|third|3rd|chauthi|4th|panchvi|5th)\b/);
      if (m) {
        pendingPickCount = 0; log('> ' + cmd, 'user');
        const idx = /pehli|first|1/.test(m[1]) ? 0 : (/doosri|second|2/.test(m[1]) ? 1 : (/teesri|third|3/.test(m[1]) ? 2 : (/chauthi|4/.test(m[1]) ? 3 : 4)));
        return runYtAgent('YouTube __yt_pick:' + idx);
      }
      pendingPickCount = 0;
    }

    if (pendingMusicQ !== null) {
      const q = pendingMusicQ; pendingMusicQ = null;
      if (/cancel|chhoro|nahi/i.test(l)) return say('[calm] ٹھیک ہے، منسوخ کر دیا۔', 'calm');
      const noMus = /(without|bina|vocal|acapella|naat|nasheed|بغیر)/i.test(l);
      const b = loadBrain(); b.musicPref = noMus ? 'without' : 'with'; saveBrain(b);
      const finalQ = q || (b.entertainment.find(x => /song|naat|nasheed|atif|arijit/i.test(x)) || 'Atif Aslam');
      return runYtAgent(`YouTube par ${finalQ} ${noMus ? 'vocals only without music' : 'official song'} play karo`);
    }

    if (/(youtube\s*(lists?|hub)|growth\s*list|entertainment\s*list)/i.test(l)) { log('> ' + cmd, 'user'); openListsModal(); return say('[warm] یوٹیوب ٹیسٹ ہب کھول دیا ہے۔', 'warm'); }
    if (/(bore\s*ho\s*raha|bor\s*ho\s*rha|kya\s*dekhun|kuch\s*acha\s*lagao|suggest\s*video|mood\s*nahi|(?:koi|kuch)\s*(?:ach[aei]|acch[aei]|behtreen|mast|badhiya)\s*(?:si|sa)?\s*video|(?:youtube|yt).*\b(?:history|adhori|wahi\s*se|suggestion)\b)/i.test(l)) { log('> ' + cmd, 'user'); return /(history|adhori|wahi\s*se|suggestion)/i.test(l) ? runYtAgent('YouTube smart_auto: ' + cmd) : autoPickWhenBored(); }

    if (/(song|gaana|gana|singer|nasheed|naat|گانا)/i.test(l) && !/(game|cloudstream|whatsapp)/i.test(l)) {
      log('> ' + cmd, 'user');
      if (/(without\s*music|bina\s*music|vocals|acapella|with\s*music)/i.test(l)) return runYtAgent('YouTube par ' + cmd);
      const cleanQ = cmd.replace(/\b(koi|ek|acha|achha|song|songs|gaana|gana|sunao|sunna|hai|play|chalao|lagao|youtube|par|mujhe)\b/gi, ' ').replace(/\s+/g, ' ').trim();
      const b = loadBrain();
      if (b.musicPref !== 'ask' && cleanQ.length >= 2) return runYtAgent(`YouTube par ${cleanQ} ${b.musicPref === 'without' ? 'vocals only without music' : 'official song'} play karo`);
      pendingMusicQ = cleanQ;
      log('With Music chahiye ya Without Music (Vocals only)?', 'vichi');
      return say('[curious] میوزک کے ساتھ سننا ہے یا بغیر میوزک ووکلز اونلی؟', 'curious');
    }

    if (/(youtube|\byt\b|skip\s*ad|ad\s*skip|next\s*video|agli\s*video|subscription|comment\s*reply)/i.test(l) || (/shorts/i.test(l) && !/instagram|insta|reel/i.test(l))) {
      log('> ' + cmd, 'user');
      return runYtAgent(/youtube|\byt\b/i.test(l) ? cmd : ('YouTube ' + cmd));
    }
    return prev(raw);
  };
})();

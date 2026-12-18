(function () {
  if (!window.VichiNative) return;
  const N = window.VichiNative, KEY = 'vichi_cs_brain_v1';
  const say = (t, e = 'calm') => window.speak && window.speak(t, e);
  const log = (t, ty = 'vichi') => window.logTerminal && window.logTerminal(t, ty);

  const loadB = () => {
    try {
      const b = JSON.parse(localStorage.getItem(KEY) || '{}');
      return {
        movies: b.movies || ['Captain America', 'Spider-Verse', 'Inception'],
        anime: b.anime || ['Black Clover', 'Solo Leveling', 'Naruto'],
        series: b.series || ['Stranger Things', 'Loki'],
        audio: b.audio || 'hindi',
        learned: b.learned || []
      };
    } catch { return { movies: ['Inception'], anime: ['Black Clover'], series: ['Loki'], audio: 'hindi', learned: [] }; }
  };
  const saveB = (b) => { b.learned = (b.learned || []).slice(-30); localStorage.setItem(KEY, JSON.stringify(b)); };
  const cfgObj = () => { try { return JSON.parse(localStorage.getItem('vichi_config_v1') || '{}'); } catch { return {}; } };
  function cfgJson() {
    let p = {}; try { p = JSON.parse(localStorage.getItem('vichi_pro_cfg_v1') || '{}'); } catch {}
    return JSON.stringify(Object.assign({}, cfgObj(), p));
  }

  function learnCs(cmd) {
    if (/^CloudStream __cs_pick:/i.test(cmd)) return;
    const b = loadB(), l = cmd.toLowerCase();
    const bucket = /anime|cartoon/i.test(l) ? b.anime : (/series|season|episode|ep\b/i.test(l) ? b.series : b.movies);
    const clean = cmd.replace(/\b(cloud\s*stream|cloudstream|par|pe|play|chalao|lagao|search|dikhao|show|movie|anime|series|hindi|english)\b/gi, ' ').replace(/—.*$/, '').replace(/\s+/g, ' ').trim();
    if (clean.length > 2 && !bucket.some(x => x.toLowerCase() === clean.toLowerCase())) bucket.unshift(clean);
    b.movies = b.movies.slice(0, 12); b.anime = b.anime.slice(0, 12); b.series = b.series.slice(0, 12);
    b.learned.push({ q: clean, ts: Date.now() }); saveB(b);
  }

  function startStreamAgent(goal) {
    learnCs(goal);
    const res = JSON.parse(N.startAgent(goal, cfgJson()));
    if (!res.ok) { log(res.message || 'Accessibility ON karein.', 'warn'); say('[serious] پہلے ایکسیسیبلٹی آن کریں۔', 'serious'); }
  }

  let pendingPick = 0, pendingTitle = null;
  window.__onCsResultsShown = (c) => { pendingPick = c || 0; };
  window.__onCsLearnedSync = (raw) => {
    try {
      const d = JSON.parse(raw), b = loadB();
      ['movies', 'anime', 'series'].forEach(k => (d[k] || []).forEach(t => { if (t && !b[k].includes(t)) b[k].unshift(t); b[k] = b[k].slice(0, 12); }));
      saveB(b);
    } catch {}
  };

  async function autoPickStream() {
    const b = loadB(), c = cfgObj();
    let pick = '', reason = '';
    if (c.geminiKey && navigator.onLine) {
      try {
        const pr = `User wants a movie/anime/series on CloudStream (audio=${b.audio}). Movies:${b.movies.join(',')} Anime:${b.anime.join(',')} Series:${b.series.join(',')}. Pick ONE best title. Return JSON: {"title":"exact title","reason_ur":"short Urdu line"}`;
        const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(c.geminiModel || 'gemini-3.5-flash-lite')}:generateContent?key=${encodeURIComponent(c.geminiKey)}`, {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ contents: [{ parts: [{ text: pr }] }], generationConfig: { responseMimeType: 'application/json' } })
        });
        if (r.ok) { const j = JSON.parse(((await r.json())?.candidates?.[0]?.content?.parts?.[0]?.text || '').replace(/```json|```/g, '').trim()); pick = j.title || ''; reason = j.reason_ur || ''; }
      } catch {}
    }
    if (!pick) { const all = b.anime.concat(b.movies, b.series); pick = all[Math.floor(Math.random() * Math.min(5, all.length))] || 'Black Clover'; reason = `آپ کی لسٹ سے "${pick}" چلا رہا ہوں۔`; }
    log(`CloudStream Auto-Pick: ${pick}`, 'vichi'); say(`[warm] ${reason}`, 'warm');
    return startStreamAgent(`CloudStream par ${pick} ${b.audio} play karo`);
  }

  function openCsHub() {
    let ov = document.getElementById('vcsOv');
    if (!ov) { ov = document.createElement('div'); ov.id = 'vcsOv'; ov.style.cssText = 'position:fixed;inset:0;z-index:9999;background:rgba(2,8,15,.92);display:flex;align-items:center;justify-content:center;padding:12px'; document.body.appendChild(ov); }
    const draw = () => {
      const b = loadB();
      const rows = (k, arr) => arr.map((x, i) => `<div style="display:flex;justify-content:space-between;padding:4px 0;border-bottom:1px solid rgba(0,229,255,.15);font-size:12px"><span>${x}</span><div style="display:flex;gap:4px"><button class="hud-btn active" data-cp="${x}" style="padding:3px 7px">PLAY</button><button class="hud-btn danger" data-cd="${k}:${i}" style="padding:3px 7px">X</button></div></div>`).join('');
      ov.innerHTML = `<div style="width:94%;max-width:440px;max-height:85vh;overflow:auto;background:#031321;border:1px solid #00e5ff;padding:14px;color:#d8f6ff;font-family:monospace">
        <div style="display:flex;justify-content:space-between;color:#00e5ff;font-family:Orbitron,sans-serif;font-size:12px;margin-bottom:8px"><span>CLOUDSTREAM AI HUB</span><button class="hud-btn danger" id="vcsCls">X</button></div>
        <div style="display:flex;gap:6px;flex-wrap:wrap;margin-bottom:8px">
          <button class="hud-btn active" id="vcsSync">SYNC HOME</button>
          <button class="hud-btn" id="vcsDl">DOWNLOADS</button>
          <button class="hud-btn" id="vcsAud">AUDIO: ${b.audio.toUpperCase()}</button>
        </div>
        <div style="color:#34d399;font-size:11px;margin:5px 0">MOVIES</div>${rows('movies', b.movies)}
        <div style="color:#00e5ff;font-size:11px;margin:8px 0 5px">ANIME</div>${rows('anime', b.anime)}
        <div style="color:#ffb300;font-size:11px;margin:8px 0 5px">SERIES</div>${rows('series', b.series)}</div>`;
      ov.style.display = 'flex';
      ov.querySelector('#vcsCls').onclick = () => { ov.style.display = 'none'; };
      ov.querySelector('#vcsSync').onclick = () => { ov.style.display = 'none'; startStreamAgent('CloudStream sync trending'); };
      ov.querySelector('#vcsDl').onclick = () => { ov.style.display = 'none'; startStreamAgent('CloudStream downloads'); };
      ov.querySelector('#vcsAud').onclick = () => { const nb = loadB(); nb.audio = nb.audio === 'hindi' ? 'english' : 'hindi'; saveB(nb); draw(); };
      ov.querySelectorAll('[data-cp]').forEach(el => { el.onclick = () => { ov.style.display = 'none'; startStreamAgent('CloudStream par ' + el.getAttribute('data-cp') + ' play karo'); }; });
      ov.querySelectorAll('[data-cd]').forEach(el => { el.onclick = () => { const [k, i] = el.getAttribute('data-cd').split(':'); const nb = loadB(); nb[k].splice(+i, 1); saveB(nb); draw(); }; });
    };
    draw();
  }

  const prev = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();
    if (pendingPick > 0) {
      const m = l.match(/^(?:number\s*)?(\d|pehli|first|1st|doosri|second|2nd|teesri|third|3rd|chauthi|4th|panchvi|5th)\b/);
      if (m) { pendingPick = 0; log('> ' + cmd, 'user'); const idx = /pehli|first|1/.test(m[1]) ? 0 : (/doosri|second|2/.test(m[1]) ? 1 : (/teesri|third|3/.test(m[1]) ? 2 : (/chauthi|4/.test(m[1]) ? 3 : 4))); return startStreamAgent('CloudStream __cs_pick:' + idx); }
      pendingPick = 0;
    }
    if (pendingTitle) {
      const t = pendingTitle; pendingTitle = null;
      if (/^(cancel|chhoro|nahi|mat|نہیں)/i.test(l)) return say('[calm] ٹھیک ہے، منسوخ کر دیا۔', 'calm');
      log('> ' + cmd, 'user'); return startStreamAgent(`CloudStream par ${t} — ${cmd}`);
    }
    if (/(cloud\s*stream|cloudstream)\s*(hub|lists?)/i.test(l)) { log('> ' + cmd, 'user'); openCsHub(); return say('[warm] کلاؤڈ اسٹریم ہب کھول دیا ہے۔', 'warm'); }
    if (/(cloud\s*stream|cloudstream|movie|anime|series).*(suggest|kya dekhun|bore|recommend)/i.test(l)) { log('> ' + cmd, 'user'); return autoPickStream(); }

    if (/(cloud\s*stream|cloudstream|next\s*episode|agla\s*episode|skip\s*intro)/i.test(l)) {
      log('> ' + cmd, 'user');
      const isNav = /(download|watching|plan to watch|completed|favorites|library|extension|repo|subtitle|next\s*episode|agla\s*episode|search|resume|continue|sync|trending|skip\s*intro|aage|peeche|speed|bookmark|dikhao|show|list)/i.test(l);
      const hasDet = /(season|episode|ep\b|movie|film|jisme|jis\s*mein|scene|yaad|wala|wali|grimoire|fight|ending|part)/i.test(l);
      if (!isNav && !hasDet && /(play|lagao|chalao|dekhna|watch)/i.test(l) && !/^(cloud\s*stream|cloudstream)\s*(kholo|open|on)?$/i.test(l)) {
        const clean = cmd.replace(/\b(cloud\s*stream|cloudstream|par|pe|mein|me|play|lagao|chalao|dekhna|hai|karo|kro)\b/gi, ' ').replace(/\s+/g, ' ').trim();
        if (clean) { pendingTitle = clean; log(`"${clean}" ke liye Season/Episode ya last scene batayein (ya "movie hai" bolein).`, 'vichi'); return say(`[curious] ${clean} مووی ہے یا سیریز؟ اگر ایپیسوڈ یاد نہیں تو آخری سین بتا دیں۔`, 'curious'); }
      }
      return startStreamAgent(cmd);
    }
    return prev(raw);
  };
})();

(function () {
  if (!window.VichiNative) return;
  const N = window.VichiNative;
  const say = (t, e = 'calm') => window.speak && window.speak(t, e);
  const log = (t, ty = 'vichi') => window.logTerminal && window.logTerminal(t, ty);
  const cfg = () => { try { return JSON.parse(localStorage.getItem('vichi_config_v1') || '{}'); } catch { return {}; } };
  const pro = () => { try { return JSON.parse(localStorage.getItem('vichi_pro_cfg_v1') || '{}'); } catch { return {}; } };

  function nativeGet(url) {
    return new Promise((res) => {
      const id = 'nx_' + Math.random().toString(36).slice(2);
      if (window.__vichiHttpMap) window.__vichiHttpMap.set(id, res);
      N.httpGetAsync(id, url);
    });
  }

  async function askTextAI(prompt) {
    if (window.VichiAI) { const t = await VichiAI.askText(prompt); if (t) return t; }
    const c = cfg(), p = pro();
    if (c.geminiKey && navigator.onLine) {
      for (const m of [...new Set([c.geminiModel || 'gemini-3.5-flash-lite', 'gemini-2.5-flash'])]) {
        try {
          const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(m)}:generateContent?key=${encodeURIComponent(c.geminiKey)}`, {
            method: 'POST', headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ contents: [{ parts: [{ text: prompt }] }] })
          });
          if (!r.ok) continue;
          const d = await r.json();
          const txt = d?.candidates?.[0]?.content?.parts?.[0]?.text;
          if (txt) return txt.trim();
        } catch {}
      }
    }
    if (p.claudeKey && navigator.onLine) {
      try {
        const pid = 'nxc_' + Math.random().toString(36).slice(2);
        const r = await new Promise((res) => {
          const prev = window.__onNativeHttpDone;
          window.__onNativeHttpDone = (rid, ok, st, body) => {
            if (rid === pid) { window.__onNativeHttpDone = prev; res({ ok, body }); }
            else if (prev) prev(rid, ok, st, body);
          };
          N.httpPostAsync(pid, 'https://api.anthropic.com/v1/messages',
            JSON.stringify({ 'x-api-key': p.claudeKey, 'anthropic-version': '2023-06-01', 'content-type': 'application/json' }),
            JSON.stringify({ model: p.claudeModel || 'claude-sonnet-5-5', max_tokens: 900, messages: [{ role: 'user', content: prompt }] }));
        });
        if (r.ok) return JSON.parse(r.body)?.content?.[0]?.text || '';
      } catch {}
    }
    return '';
  }

  function previewHtml(title, html) {
    let ov = document.getElementById('vnxWebOv');
    if (!ov) {
      ov = document.createElement('div'); ov.id = 'vnxWebOv';
      ov.style.cssText = 'position:fixed;inset:0;z-index:9999;background:rgba(2,8,15,.95);display:flex;flex-direction:column;padding:10px';
      document.body.appendChild(ov);
    }
    const fname = title.toLowerCase().replace(/[^a-z0-9]+/g, '-').slice(0, 24) + '.html';
    ov.innerHTML = `<div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:8px;color:#00e5ff;font-family:Orbitron,sans-serif;font-size:12px"><span>WEB BUILDER // ${fname}</span><div style="display:flex;gap:6px"><button class="hud-btn active" id="vnxSave">SAVE HTML</button><button class="hud-btn danger" id="vnxCls">X</button></div></div><iframe id="vnxFr" style="flex:1;border:1px solid #00e5ff;background:#fff"></iframe>`;
    ov.style.display = 'flex';
    document.getElementById('vnxFr').srcdoc = html;
    document.getElementById('vnxCls').onclick = () => { ov.style.display = 'none'; };
    document.getElementById('vnxSave').onclick = () => {
      const r = JSON.parse(N.saveDownloadFile(fname, html));
      log(r.ok ? `Saved: Downloads/VICHI/${r.name}` : r.message, r.ok ? 'vichi' : 'err');
      say(r.ok ? '[warm] ویب پیج ڈاؤنلوڈز فولڈر میں محفوظ کر دیا ہے۔' : '[serious] فائل محفوظ نہیں ہو سکی۔', 'warm');
    };
  }

  const prev = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();
    const urlM = cmd.match(/https?:\/\/\S+/i);
    if (urlM && /(analyze|read|padho|parho|summary|summarize|explain|kya hai|دیکھو|پڑھو)/i.test(l)) {
      log('> ' + cmd, 'user'); log('Link fetch aur analyze kar raha hoon...', 'warn');
      const r = await nativeGet(urlM[0]);
      if (!r.ok) { log('Link fetch nahi hua (HTTP ' + r.st + ')', 'err'); return say('[serious] لنک کھل نہیں سکا۔', 'serious'); }
      const txt = r.body.replace(/<script[\s\S]*?<\/script>|<style[\s\S]*?<\/style>/gi, ' ').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim().slice(0, 9000);
      const ans = await askTextAI(`Summarize this webpage clearly in Roman Urdu (5 bullets + 1-line Urdu summary):\n${txt}`) || txt.slice(0, 400);
      log(ans, 'vichi'); return say('[warm] لنک کا خلاصہ اسکرین پر موجود ہے۔', 'warm');
    }
    if (/^(reddit|social\s*collect)\b/i.test(l) || /reddit\s*(par|pe|search)/i.test(l)) {
      log('> ' + cmd, 'user');
      const q = cmd.replace(/reddit|social\s*collect|par|pe|search|karo|kro/gi, ' ').trim();
      const r = await nativeGet('https://www.reddit.com/search.json?limit=6&sort=relevance&q=' + encodeURIComponent(q));
      if (!r.ok) { log('Reddit search fail hua.', 'err'); return; }
      const posts = (JSON.parse(r.body)?.data?.children || []).map((c, i) => `${i + 1}. [r/${c.data.subreddit}] ${c.data.title} (Score ${c.data.score})`);
      log(posts.join('\n') || 'Koi post nahi mili.', 'vichi');
      return say(`[warm] ریڈٹ سے ${posts.length} نتائج مل گئے ہیں، اسکرین پر دیکھیں۔`, 'warm');
    }
    if (/(prompt\s*(enhance|pro|better|improve|behtar)|enhance\s*prompt)/i.test(l)) {
      log('> ' + cmd, 'user');
      const ans = await askTextAI(`Rewrite this into a production-grade prompt. For realistic human video/photo ALWAYS include: ${window.VichiPromptPro?.REALISTIC_5 || ''}. For animated/anime video ALWAYS include: ${window.VichiPromptPro?.ANIME_5 || ''}.\nRequest: ${cmd}`);
      log(ans || 'AI key chahiye.', 'vichi'); return say('[warm] بہتر پرامپٹ تیار ہے۔', 'warm');
    }
    if (/^(translate|tarjuma)\b/i.test(l) || /translate\s*(karo|kro|into|to)/i.test(l)) {
      log('> ' + cmd, 'user');
      const ans = await askTextAI(`Translate accurately keeping natural tone (output ONLY the translation):\n${cmd}`);
      log(ans || 'Translate nahi ho saka.', 'vichi'); return say(ans || '[calm] ترجمہ تیار ہے۔', 'calm');
    }
    if (/(website|web\s*page|landing\s*page|html\s*page)\s*(banao|create|build|design)/i.test(l)) {
      log('> ' + cmd, 'user'); log('Webpage generate kar raha hoon...', 'warn');
      let html = await askTextAI(`Build a single-file modern responsive dark-cyan HTML5+CSS webpage for: "${cmd}". Return ONLY complete raw <!doctype html>...</html> code without markdown fences.`);
      html = html.replace(/^```html\s*/i, '').replace(/```$/i, '').trim();
      if (!/<html/i.test(html)) html = `<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${cmd}</title><style>body{margin:0;font-family:system-ui;background:#030b14;color:#d8f6ff;padding:32px;text-align:center}h1{color:#00e5ff}.card{max-width:680px;margin:24px auto;padding:24px;border:1px solid #00e5ff;border-radius:14px;background:#061826}</style></head><body><h1>${cmd}</h1><div class="card"><p>Generated by V.I.C.H.I Web Builder</p></div></body></html>`;
      previewHtml(cmd, html); return say('[cheerful] ویب پیج تیار ہے اور اسکرین پر دکھا رہا ہوں۔', 'cheerful');
    }
    if (/^(nexus\s*skills|all\s*skills|skills\s*list)/i.test(l)) {
      log('V.I.C.H.I + Nexus v2.0 Native Skills: Gallery AI Search, Photo AI Edit/Filters, Video Trim/Mute/720p, URL Analyzer, Reddit Search, Prompt Enhancer, Translator, Webpage Builder, WhatsApp/Reels Agents, Call Assistant, Calibration, Holodesk!', 'vichi');
      return say('[warm] تمام سکلز اسکرین پر دکھا دی گئی ہیں۔', 'warm');
    }
    return prev(raw);
  };
})();

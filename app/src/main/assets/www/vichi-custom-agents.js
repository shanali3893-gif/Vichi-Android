(function () {
  const KEY = 'vichi_custom_agents_v1';
  const load = () => {
    try {
      const a = JSON.parse(localStorage.getItem(KEY) || '[]');
      if (Array.isArray(a) && a.length) {
        return a.map(x => (x && x.status === 'FETCHING...') ? Object.assign({}, x, { status: x.prompt ? 'READY' : 'TAP LOAD TO RETRY' }) : x);
      }
    } catch {}
    return [{ id: 'ag_1', name: 'Agent 1', source: '', prompt: '', enabled: true, status: 'EMPTY' }];
  };
  const save = (arr) => localStorage.setItem(KEY, JSON.stringify(arr));
  const esc = (s) => String(s || '').replace(/[&<>"']/g, m => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[m]));

  function nativeGetText(url) {
    return new Promise((res) => {
      let settled = false;
      const done = (v) => { if (!settled) { settled = true; res(v); } };
      setTimeout(() => done({ ok: false, st: 408, body: 'Request timeout' }), 15000);
      if (window.VichiNative && VichiNative.httpGetAsync) {
        const id = 'ag_' + Math.random().toString(36).slice(2);
        window.__vichiHttpMap = window.__vichiHttpMap || new Map();
        window.__vichiHttpMap.set(id, done);
        VichiNative.httpGetAsync(id, url);
      } else {
        fetch(url).then(async r => done({ ok: r.ok, st: r.status, body: await r.text() })).catch(e => done({ ok: false, st: 0, body: e.message }));
      }
    });
  }
  function cleanExtracted(raw) {
    let txt = String(raw || '');
    if (/<html|<body/i.test(txt)) {
      txt = txt.replace(/<script[\s\S]*?<\/script>|<style[\s\S]*?<\/style>/gi, ' ').replace(/<[^>]+>/g, ' ');
    }
    return txt.replace(/\s+/g, ' ').trim();
  }

  async function resolveAgent(idx) {
    const arr = load(), ag = arr[idx];
    if (!ag) return;
    const src = (ag.source || '').trim();
    if (!src) { ag.prompt = ''; ag.status = 'EMPTY'; save(arr); renderAgents(); return; }

    if (!/^https?:\/\//i.test(src)) {
      ag.prompt = src.slice(0, 4500);
      ag.status = src.length >= 15 ? 'READY' : 'TOO SHORT';
      save(arr); renderAgents(); return;
    }

    ag.status = 'FETCHING...'; save(arr); renderAgents();
    const r = await nativeGetText(src);
    const clean = cleanExtracted(r.body);
    if (!r.ok || clean.length < 80 || /sign\s*in|log\s*in|enable javascript|captcha/i.test(clean.slice(0, 350))) {
      ag.status = 'LOGIN/JS LINK - PASTE PROMPT';
      save(arr); renderAgents();
      window.logTerminal && window.logTerminal(`"${ag.name}" link private/JS hai — Doc khol kar System Prompt copy-paste karein.`, 'warn');
      return;
    }
    ag.prompt = clean.slice(0, 4500);
    const nm = clean.match(/(?:name|naam)\s*[:\-"]+\s*([A-Za-z0-9 _-]{2,28})/i);
    if (nm && /^Agent \d+$/i.test(ag.name)) ag.name = nm[1].trim();
    ag.status = 'READY';
    save(arr); renderAgents();
    window.logTerminal && window.logTerminal(`Agent "${ag.name}" load ho gaya (${ag.prompt.length} chars)!`, 'vichi');
  }

  function renderAgents() {
    const box = document.getElementById('vpAgentsMount');
    if (!box) return;
    const arr = load();
    let h = '<div class="vp-h" style="margin-top:14px"><span>CUSTOM AGENTS (LINKS & PROMPTS)</span><span>' + arr.filter(x => x.enabled && x.prompt).length + ' ON</span></div>';
    arr.forEach((ag, i) => {
      const ok = ag.status === 'READY';
      h += `<div style="border:1px solid rgba(0,229,255,.25);padding:8px;margin-bottom:8px;background:rgba(0,0,0,.3)">
        <div style="display:flex;gap:6px;align-items:center;margin-bottom:6px">
          <input data-ai="${i}" data-f="name" value="${esc(ag.name)}" placeholder="Agent Name" style="flex:1;min-width:0;background:#020b14;border:1px solid rgba(0,229,255,.3);color:#fff;padding:4px 6px;font-size:12px">
          <button type="button" class="vp-sw ${ag.enabled ? 'on' : ''}" data-atog="${i}">${ag.enabled ? 'ON' : 'OFF'}</button>
          <button type="button" class="hud-btn danger" data-adel="${i}" style="padding:4px 7px">X</button>
        </div>
        <textarea data-ai="${i}" data-f="source" rows="2" placeholder="Paste Agent Link (https://...) OR System Prompt..." style="width:100%;background:#020b14;border:1px solid rgba(0,229,255,.3);color:#bff;padding:5px;font-size:11px;resize:vertical">${esc(ag.source)}</textarea>
        <div style="display:flex;justify-content:space-between;align-items:center;margin-top:5px;gap:6px">
          <span style="font-size:10px;color:${ok ? '#00e676' : '#ffb300'}">${esc(ag.status)}</span>
          <button type="button" class="hud-btn" data-aload="${i}" style="padding:4px 9px">LOAD / SAVE</button>
        </div>
      </div>`;
    });
    h += '<button type="button" class="hud-btn active" id="vpAddAgentBtn" style="width:100%;margin-top:2px">+ ADD AGENT LINK</button>';
    box.innerHTML = h;
  }

  document.addEventListener('click', (e) => {
    const t = e.target;
    if (t.id === 'vpAddAgentBtn') {
      const arr = load();
      arr.push({ id: 'ag_' + Date.now(), name: 'Agent ' + (arr.length + 1), source: '', prompt: '', enabled: true, status: 'EMPTY' });
      save(arr); renderAgents(); return;
    }
    const tog = t.getAttribute && t.getAttribute('data-atog');
    if (tog !== null) { const arr = load(); arr[+tog].enabled = !arr[+tog].enabled; save(arr); renderAgents(); return; }
    const del = t.getAttribute && t.getAttribute('data-adel');
    if (del !== null) { const arr = load(); arr.splice(+del, 1); save(arr.length ? arr : [{ id: 'ag_1', name: 'Agent 1', source: '', prompt: '', enabled: true, status: 'EMPTY' }]); renderAgents(); return; }
    const ld = t.getAttribute && t.getAttribute('data-aload');
    if (ld !== null) { resolveAgent(+ld); }
  });

  document.addEventListener('input', (e) => {
    const t = e.target, idx = t.getAttribute && t.getAttribute('data-ai'), fld = t.getAttribute && t.getAttribute('data-f');
    if (idx === null || !fld) return;
    const arr = load(); if (!arr[+idx]) return;
    arr[+idx][fld] = t.value;
    if (fld === 'source' && !/^https?:\/\//i.test(t.value.trim()) && t.value.trim().length >= 15) {
      arr[+idx].prompt = t.value.trim().slice(0, 4500);
      arr[+idx].status = 'READY';
    }
    save(arr);
  });

  window.__mountCustomAgents = renderAgents;

  const origAsk = window.askBrain;
  window.askBrain = async function (userText) {
    const active = load().filter(a => a.enabled && a.prompt);
    if (!active.length || !origAsk) return origAsk(userText);
    const uLow = String(userText || '').toLowerCase();
    const matched = active.filter(a => /agent\s*mode/i.test(uLow) || String(a.name || '').toLowerCase().split(/\s+/).some(w => w.length >= 4 && uLow.includes(w)));
    if (!matched.length) return origAsk(userText);
    const rules = matched.map(a => `[${a.name}]: ${a.prompt.slice(0, 700)}`).join('\n');
    const augmented = `${userText}\n\n[Optional Custom Skill — ONLY use if user explicitly asked; NEVER mention nexus.sh or scripts not in user message]:\n${rules.slice(0, 1200)}`;
    return origAsk(augmented);
  };
})();

(function () {
  if (!window.VichiNative) return;
  const N = window.VichiNative;
  const say = (t, e = 'calm') => window.speak && window.speak(t, e);
  const log = (t, ty = 'vichi') => window.logTerminal && window.logTerminal(t, ty);
  const cfg = () => { try { return JSON.parse(localStorage.getItem('vichi_config_v1') || '{}'); } catch { return {}; } };

  const css = `
    #vgOv{position:fixed;inset:0;z-index:9998;background:rgba(2,8,15,.94);display:none;align-items:center;justify-content:center;padding:12px}
    #vgOv.on{display:flex}.vg-box{width:96%;max-width:460px;max-height:88vh;overflow:auto;background:#031321;border:1px solid #00e5ff;padding:12px;box-shadow:0 0 24px rgba(0,229,255,.35);color:#d8f6ff;font-family:monospace}
    .vg-h{display:flex;justify-content:space-between;align-items:center;color:#00e5ff;font-family:Orbitron,sans-serif;font-size:12px;margin-bottom:8px}
    .vg-bar,.vg-acts{display:flex;gap:6px;flex-wrap:wrap;margin-bottom:8px}.vg-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:6px}
    .vg-card{position:relative;border:1px solid rgba(0,229,255,.3);background:#020a12;cursor:pointer;overflow:hidden;text-align:center;font-size:10px}
    .vg-card img{width:100%;height:96px;object-fit:cover;display:block}
    .vg-dur{position:absolute;top:4px;right:4px;background:rgba(0,0,0,.78);color:#00e5ff;padding:1px 4px;font-size:9px}
    .vg-big{width:100%;max-height:50vh;object-fit:contain;border:1px solid #00e5ff;background:#000;display:block;margin-bottom:8px}
  `;
  const st = document.createElement('style'); st.textContent = css; document.head.appendChild(st);
  const ov = document.createElement('div'); ov.id = 'vgOv';
  ov.innerHTML = '<div class="vg-box"><div class="vg-h"><span id="vgTitle">GALLERY // V.I.C.H.I</span><button type="button" class="hud-btn danger" id="vgClose">X</button></div><div id="vgBody"></div></div>';
  document.body.appendChild(ov);
  let scanStop = false;
  document.getElementById('vgClose').onclick = () => { scanStop = true; ov.classList.remove('on'); };

  function showSingle(item, note) {
    const isVid = !!item.isVideo;
    document.getElementById('vgTitle').textContent = (item.name || (isVid ? 'VIDEO' : 'PHOTO')).slice(0, 26);
    if (isVid) {
      document.getElementById('vgBody').innerHTML = `
        ${item.b64 ? `<img class="vg-big" src="data:image/jpeg;base64,${item.b64}">` : ''}
        <div style="font-size:11px;margin-bottom:8px;color:#9ed8ea">VIDEO | ${item.durSec || 0}s | ${item.sizeKB || 0}KB</div>
        <div class="vg-acts"><button type="button" class="hud-btn active" id="vgPlay">PLAY</button><button type="button" class="hud-btn" id="vgTrim">TRIM 0-10s</button><button type="button" class="hud-btn" id="vgMute">MUTE</button><button type="button" class="hud-btn" id="vgComp">720P</button></div>`;
      document.getElementById('vgPlay').onclick = () => N.openMediaUri(item.uri);
      document.getElementById('vgTrim').onclick = () => { log('Trim 0-10s shuru...', 'warn'); N.editVideo(item.uri, 0, 10000, false, false, 1.0); };
      document.getElementById('vgMute').onclick = () => { log('Mute shuru...', 'warn'); N.editVideo(item.uri, 0, 0, true, false, 1.0); };
      document.getElementById('vgComp').onclick = () => { log('720p compress shuru...', 'warn'); N.editVideo(item.uri, 0, 0, false, true, 1.0); };
    } else {
      const full = JSON.parse(N.readPhotoBase64(item.uri));
      const src = 'data:image/jpeg;base64,' + (full.ok && full.base64 ? full.base64 : item.b64);
      document.getElementById('vgBody').innerHTML = `
        <img class="vg-big" src="${src}">
        <div style="font-size:11px;margin-bottom:8px;color:#9ed8ea">${note || ((item.album || 'Gallery') + ' | ' + (item.sizeKB || 0) + 'KB')}</div>
        <div class="vg-acts"><button type="button" class="hud-btn active" id="vgOpen">OPEN</button><button type="button" class="hud-btn" id="vgWarm">WARM</button><button type="button" class="hud-btn" id="vgBw">B&W</button><button type="button" class="hud-btn" id="vgCyber">CYBER</button><button type="button" class="hud-btn active" id="vgAi">AI EDIT</button></div>`;
      document.getElementById('vgOpen').onclick = () => N.openMediaUri(item.uri);
      ['Warm:warm', 'Bw:bw', 'Cyber:cyber'].forEach(p => { const [id, f] = p.split(':'); document.getElementById('vg' + id).onclick = () => { const r = JSON.parse(N.editPhotoFilter(item.uri, f)); log(r.ok ? 'Saved: ' + r.name : r.message); }; });
      document.getElementById('vgAi').onclick = async () => {
        const key = cfg().geminiKey; if (!key) return log('Settings mein Gemini key daalein.', 'warn');
        const pr = prompt('Is photo mein kya AI edit karna hai? (e.g. Studio lighting, Blur background)');
        if (!pr) return;
        log('AI Photo Edit chal raha hai...', 'warn');
        try {
          const imgParts = [{ text: (window.VichiPromptPro ? VichiPromptPro.enhance(pr) : pr) }, { inlineData: { mimeType: 'image/jpeg', data: (full.ok && full.base64) ? full.base64 : item.b64 } }];
          const gr = window.VichiAI ? await VichiAI.imageEdit(imgParts) : { ok: false };
          const d = gr.ok ? gr.data : await (await fetch('https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-image:generateContent?key=' + encodeURIComponent(key), { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ contents: [{ parts: imgParts }], generationConfig: { responseModalities: ['TEXT', 'IMAGE'] } }) })).json();
          const part = d?.candidates?.[0]?.content?.parts?.find(x => x.inlineData?.data);
          if (!part) return log('AI image wapas nahi aayi (' + (gr.error || 'Try again') + ')', 'err');
          const sv = JSON.parse(N.saveBase64Photo(part.inlineData.data, 'VICHI_AI'));
          log(sv.ok ? 'AI Photo Saved: Pictures/VICHI/' + sv.name : 'Save failed', sv.ok ? 'vichi' : 'err');
          if (sv.ok) { showSingle({ uri: sv.uri, name: sv.name, b64: part.inlineData.data }); say('[cheerful] اے آئی ایڈٹ مکمل ہو کر گیلری میں محفوظ ہو گیا ہے۔', 'cheerful'); }
        } catch (e) { log('AI Edit error: ' + e.message, 'err'); }
      };
    }
    ov.classList.add('on');
  }

  window.__onMediaPicked = (uri, mime) => {
    const isVid = String(mime || '').startsWith('video/');
    showSingle({ uri, name: isVid ? 'Picked Video' : 'Picked Photo', isVideo: isVid, b64: '' });
    say('[warm] فائل منتخب کر لی گئی ہے۔', 'warm');
  };

  function openGrid(type = 'all', offset = 0, acc = []) {
    const r = JSON.parse(N.searchGalleryThumbs(type, '', offset, 15));
    const items = acc.concat(r.ok ? r.items : []);
    document.getElementById('vgTitle').textContent = `MEDIA (${items.length}/${r.totalCount || items.length})`;
    const body = document.getElementById('vgBody');
    body.innerHTML = `
      <div class="vg-bar">
        <button type="button" class="hud-btn ${type === 'all' ? 'active' : ''}" id="vgAll">ALL</button>
        <button type="button" class="hud-btn ${type === 'image' ? 'active' : ''}" id="vgImg">PHOTOS</button>
        <button type="button" class="hud-btn ${type === 'video' ? 'active' : ''}" id="vgVid">VIDEOS</button>
        <button type="button" class="hud-btn" id="vgPick">PICK FILE</button>
      </div>
      <div class="vg-grid">${items.map((it, i) => `<div class="vg-card" data-gi="${i}">${it.b64 ? `<img src="data:image/jpeg;base64,${it.b64}">` : '<div style="padding:36px 4px">MEDIA</div>'}${it.isVideo ? `<span class="vg-dur">${it.durSec}s</span>` : ''}<div style="padding:3px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${it.name}</div></div>`).join('')}</div>
      ${r.hasMore ? '<button type="button" class="hud-btn active" id="vgMore" style="width:100%;margin-top:8px">LOAD MORE</button>' : ''}`;
    document.getElementById('vgAll').onclick = () => openGrid('all', 0, []);
    document.getElementById('vgImg').onclick = () => openGrid('image', 0, []);
    document.getElementById('vgVid').onclick = () => openGrid('video', 0, []);
    document.getElementById('vgPick').onclick = () => N.pickMedia('all');
    const mr = document.getElementById('vgMore'); if (mr) mr.onclick = () => openGrid(type, offset + 15, items);
    body.querySelectorAll('[data-gi]').forEach(el => { el.onclick = () => showSingle(items[+el.getAttribute('data-gi')]); });
    ov.classList.add('on');
  }

  async function askVisionBatch(items, goal) {
    const key = cfg().geminiKey; if (!key || !navigator.onLine) return null;
    const parts = [{ text: `Deeply analyze person, gender, hand/bodyparts, clothing, background, place, friends, objects or video moment matching: "${goal}". Inspect ${items.length} thumbnails (0..${items.length - 1}). Return ONLY JSON {"index": number (-1 if none), "reason_ur": "short Urdu reason"}.` }];
    items.forEach((it, idx) => { if (it.b64) { parts.push({ text: `Item ${idx} (${it.isVideo ? 'VIDEO' : 'PHOTO'} ${it.name}):` }); parts.push({ inlineData: { mimeType: 'image/jpeg', data: it.b64 } }); } });
    if (window.VichiAI) { try { const vt = await VichiAI.vision(parts, { jsonMode: true }); if (vt) return JSON.parse(vt.replace(/```json|```/g, '').trim()); } catch {} }
    for (const m of [...new Set([cfg().geminiModel || 'gemini-3.5-flash-lite', 'gemini-2.5-flash'])]) {
      try {
        const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(m)}:generateContent?key=${encodeURIComponent(key)}`, {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ contents: [{ parts }], generationConfig: { responseMimeType: 'application/json' } })
        });
        if (!r.ok) continue;
        const d = await r.json();
        return JSON.parse((d?.candidates?.[0]?.content?.parts?.[0]?.text || '').replace(/```json|```/g, '').trim());
      } catch {}
    }
    return null;
  }

  async function findInGallery(goal) {
    const type = /video|videos|ویڈیو/i.test(goal) && !/photo|pic|tasveer/i.test(goal) ? 'video' : (/photo|pic|tasveer/i.test(goal) && !/video/i.test(goal) ? 'image' : 'all');
    if (/(select|pick|chuno|منتخب)/i.test(goal)) { N.pickMedia(type); return say('[warm] گیلری پکر کھول دیا ہے۔', 'warm'); }
    if (/^(google\s*photos|gallery|photos?|pics?|tasveer|videos?)\s*(kholo|open|dikhao|show)$/i.test(goal.trim())) {
      openGrid(type, 0, []); return say('[warm] آپ کی پوری گیلری کھول دی ہے۔', 'warm');
    }
    const kw = goal.replace(/\b(google\s*photos|gallery|photos?|pics?|tasveer|tasveerein|videos?|meri|mere|ek|wo|dhoondo|dhundo|find|search|dikhao|dekho|show|kholo|open|nikalo|kahan|hai|lao|chahiye|batao|jisme|jis\s*mein|wala|wali|se|mein|me|aur|ko|ka|ki|ke)\b/gi, ' ').replace(/\s+/g, ' ').trim();
    if ((!cfg().geminiKey || !navigator.onLine) && kw.length >= 3 && !/\d+\s*frame|shirt|selfie/i.test(kw)) {
      const fast = JSON.parse(N.searchGalleryThumbs(type, kw.split(' ')[0], 0, 12));
      if (fast.ok && fast.items && fast.items.length) {
        log(`Filename match (${fast.items.length}): ${fast.items[0].name}`, 'vichi');
        showSingle(fast.items[0], 'Name/Album match');
        return say('[warm] تصویر مل گئی ہے، اسکرین پر دکھا رہا ہوں۔', 'warm');
      }
    }
    if (!cfg().geminiKey || !navigator.onLine) {
      log('Visual AI search ke liye Gemini Key aur internet chahiye — poori gallery khol raha hoon.', 'warn');
      openGrid(type, 0, []);
      return say('[calm] اے آئی سرچ کے لیے انٹرنیٹ اور جیمنی کی ضروری ہے، فی الحال پوری گیلری کھول دی ہے۔', 'calm');
    }
    scanStop = false;
    document.getElementById('vgTitle').textContent = 'AI GALLERY SCAN...';
    document.getElementById('vgBody').innerHTML = '<div id="vgProg" style="margin-bottom:10px">Scanning all media...</div><button type="button" class="hud-btn danger" id="vgStopScan">STOP SCAN</button>';
    document.getElementById('vgStopScan').onclick = () => { scanStop = true; openGrid(type, 0, []); };
    ov.classList.add('on');
    say('[calm] میں پوری گیلری اسکین کر کے ڈھونڈ رہا ہوں۔', 'calm');

    for (let off = 0; !scanStop && off < 80; off += 10) {
      const r = JSON.parse(N.searchGalleryThumbs(type, '', off, 10));
      if (!r.ok || !r.items.length) break;
      const tot = r.totalCount || off + r.items.length;
      const pEl = document.getElementById('vgProg'); if (pEl) pEl.textContent = `Scanning ${off + 1}-${off + r.items.length} of ${tot} files...`;
      const hit = await askVisionBatch(r.items, goal);
      if (scanStop) return;
      if (hit && hit.index >= 0 && r.items[hit.index]) {
        const found = r.items[hit.index];
        log(`Mil gayi (${off + hit.index + 1}/${tot}): ${found.name}`, 'vichi');
        showSingle(found, hit.reason_ur || '');
        return say(`[warm] فائل مل گئی ہے، اسکرین پر دکھا رہا ہوں۔ ${hit.reason_ur || ''}`, 'warm');
      }
      if (!r.hasMore) break;
    }
    if (!scanStop) { openGrid(type, 0, []); return say('[curious] میچ نہیں ملا، پوری گیلری گرڈ کھول دی ہے۔', 'curious'); }
  }

  const prev = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();
    const isMediaEdit = /\b(edit|filter|bw|black|warm|cyber|bright|blur|studio|trim|cut|mute|compress|720)\b/i.test(l);
    if (!isMediaEdit && (
      /(google\s*photos|gallery|photos?|pics?|tasveer|tasveerein|videos?|selfie|گیلری|تصویر).*(dhoondo|dhundo|find|search|dikhao|dekho|show|kholo|open|nikalo|select|pick|chuno|kahan|lao|chahiye|batao|jisme|jis\s*mein|wala|wali|frames?|ڈھونڈ|دکھا|کھول)/i.test(l) ||
      /(dhoondo|dhundo|find|dikhao|nikalo|select|pick|lao|kahan|ڈھونڈ).*(pic|photo|tasveer|video|gallery|selfie|تصویر)/i.test(l)
    )) {
      log('> ' + cmd, 'user'); return findInGallery(cmd);
    }
    return prev(raw);
  };
})();

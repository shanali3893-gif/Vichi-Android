(function () {
  if (!window.VichiNative) return;
  const N = window.VichiNative;
  const say = (t, e = 'calm') => window.speak && window.speak(t, e);
  const log = (t, ty = 'vichi') => window.logTerminal && window.logTerminal(t, ty);
  const cfg = () => { try { return JSON.parse(localStorage.getItem('vichi_config_v1') || '{}'); } catch { return {}; } };

  const css = `
    #vgOv{position:fixed;inset:0;z-index:9998;background:rgba(2,8,15,.94);display:none;align-items:center;justify-content:center;padding:12px}
    #vgOv.on{display:flex}.vg-box{width:96%;max-width:460px;max-height:88vh;overflow:auto;background:#031321;border:1px solid #00e5ff;padding:12px;box-shadow:0 0 24px rgba(0,229,255,.35);color:#d8f6ff;font-family:monospace}
    .vg-h{display:flex;justify-content:space-between;align-items:center;color:#00e5ff;font-family:Orbitron,sans-serif;font-size:12px;margin-bottom:10px}
    .vg-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:6px}
    .vg-card{border:1px solid rgba(0,229,255,.3);background:#020a12;cursor:pointer;overflow:hidden;text-align:center;font-size:10px}
    .vg-card img{width:100%;height:96px;object-fit:cover;display:block}
    .vg-big{width:100%;max-height:52vh;object-fit:contain;border:1px solid #00e5ff;background:#000;display:block;margin-bottom:8px}
    .vg-acts{display:flex;gap:6px;flex-wrap:wrap}
  `;
  const st = document.createElement('style'); st.textContent = css; document.head.appendChild(st);
  const ov = document.createElement('div'); ov.id = 'vgOv';
  ov.innerHTML = '<div class="vg-box"><div class="vg-h"><span id="vgTitle">GALLERY // V.I.C.H.I</span><button type="button" class="hud-btn danger" id="vgClose">X</button></div><div id="vgBody"></div></div>';
  document.body.appendChild(ov);
  document.getElementById('vgClose').onclick = () => ov.classList.remove('on');

  function showSingle(item, note) {
    const full = JSON.parse(N.readPhotoBase64(item.uri));
    const src = 'data:image/jpeg;base64,' + (full.ok && full.base64 ? full.base64 : item.b64);
    document.getElementById('vgTitle').textContent = (item.name || 'PHOTO').slice(0, 26);
    document.getElementById('vgBody').innerHTML = `
      <img class="vg-big" src="${src}">
      <div style="font-size:11px;margin-bottom:8px;color:#9ed8ea">${note || (item.album + ' | ' + item.sizeKB + 'KB')}</div>
      <div class="vg-acts">
        <button type="button" class="hud-btn active" id="vgOpen">OPEN IN GALLERY</button>
        <button type="button" class="hud-btn" id="vgWarm">WARM FILTER</button>
        <button type="button" class="hud-btn" id="vgBw">B&W FILTER</button>
      </div>`;
    document.getElementById('vgOpen').onclick = () => N.openMediaUri(item.uri);
    document.getElementById('vgWarm').onclick = () => { const r = JSON.parse(N.editPhotoFilter(item.uri, 'warm')); log(r.ok ? 'Saved: ' + r.name : r.message); };
    document.getElementById('vgBw').onclick = () => { const r = JSON.parse(N.editPhotoFilter(item.uri, 'bw')); log(r.ok ? 'Saved: ' + r.name : r.message); };
    ov.classList.add('on');
  }

  function showGrid(items, title) {
    document.getElementById('vgTitle').textContent = title || 'GALLERY (' + items.length + ')';
    const body = document.getElementById('vgBody');
    body.innerHTML = '<div class="vg-grid">' + items.map((it, i) =>
      `<div class="vg-card" data-gi="${i}">${it.b64 ? `<img src="data:image/jpeg;base64,${it.b64}">` : '<div style="padding:36px 4px">VIDEO</div>'}<div style="padding:3px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${it.name}</div></div>`
    ).join('') + '</div>';
    body.querySelectorAll('[data-gi]').forEach(el => {
      el.onclick = () => {
        const it = items[+el.getAttribute('data-gi')];
        if (it.b64) showSingle(it); else N.openMediaUri(it.uri);
      };
    });
    ov.classList.add('on');
  }

  async function askVisionBatch(items, goal) {
    const key = cfg().geminiKey;
    if (!key || !navigator.onLine) return null;
    const parts = [{ text: `User wants to find a photo from gallery: "${goal}". Look at these ${items.length} numbered images (0 to ${items.length - 1}). If ANY image matches, return ONLY JSON {"index": number, "reason_ur": "short Urdu reason"}. If none match, return {"index": -1, "reason_ur": ""}.` }];
    items.forEach((it, idx) => {
      if (it.b64) {
        parts.push({ text: `Image ${idx} (${it.name}, ${it.album}):` });
        parts.push({ inlineData: { mimeType: 'image/jpeg', data: it.b64 } });
      }
    });
    const models = [...new Set([cfg().geminiModel || 'gemini-3.5-flash-lite', 'gemini-2.5-flash'])];
    for (const m of models) {
      try {
        const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(m)}:generateContent?key=${encodeURIComponent(key)}`, {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ contents: [{ parts }], generationConfig: { responseMimeType: 'application/json' } })
        });
        if (!r.ok) continue;
        const d = await r.json();
        const txt = (d?.candidates?.[0]?.content?.parts?.[0]?.text || '').replace(/```json|```/g, '').trim();
        return JSON.parse(txt);
      } catch {}
    }
    return null;
  }

  async function findInGallery(goal) {
    const isVid = /video|videos|ویڈیو/i.test(goal);
    const simpleOpen = /^(gallery|photos?|pics?|tasveer|videos?)\s*(kholo|open|dikhao|show)$/i.test(goal.trim());
    if (simpleOpen || isVid) {
      const r = JSON.parse(N.searchGalleryThumbs(isVid ? 'video' : 'image', '', 0, 18));
      if (!r.ok || !r.items.length) { log('Gallery mein koi media nahi mili.', 'warn'); return say('[calm] گیلری میں کوئی تصویر یا ویڈیو نہیں ملی۔', 'calm'); }
      showGrid(r.items, isVid ? 'RECENT VIDEOS' : 'RECENT PHOTOS');
      return say('[warm] آپ کی گیلری کھول دی ہے۔ کسی بھی فائل پر ٹیپ کریں۔', 'warm');
    }

    log('Gallery AI Search: recent photos scan kar raha hoon...', 'warn');
    say('[calm] میں آپ کی گیلری میں تصویر ڈھونڈ رہا ہوں۔', 'calm');
    for (let off = 0; off < 24; off += 8) {
      const r = JSON.parse(N.searchGalleryThumbs('image', '', off, 8));
      if (!r.ok || !r.items.length) break;
      const hit = await askVisionBatch(r.items, goal);
      if (hit && hit.index >= 0 && r.items[hit.index]) {
        const found = r.items[hit.index];
        log(`Mil gayi: ${found.name} (${found.album}) — ${hit.reason_ur || ''}`, 'vichi');
        showSingle(found, hit.reason_ur || '');
        return say(`[warm] تصویر مل گئی ہے، اسکرین پر دکھا رہا ہوں۔ ${hit.reason_ur || ''}`, 'warm');
      }
    }
    const fallback = JSON.parse(N.searchGalleryThumbs('image', '', 0, 18));
    if (fallback.ok && fallback.items.length) showGrid(fallback.items, 'RECENT PHOTOS (SELECT ONE)');
    log('Exact match recent 24 photos mein nahi mila — recent gallery grid khol di hai.', 'warn');
    return say('[curious] حالیہ چوبیس تصاویر میں وہ فوٹو نہیں ملی، گیلری گرڈ کھول دی ہے۔', 'curious');
  }

  const prev = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();
    if (/(gallery|photos?|pics?|tasveer|tasveerein|videos?|گیلری|تصویر).*(dhoondo|dhundo|find|search|dikhao|dekho|show|kholo|open|nikalo|jisme|jis\s*mein|wala|wali|ڈھونڈ|دکھا|کھول)/i.test(l) ||
        /(dhoondo|dhundo|find|dikhao|nikalo|ڈھونڈ).*(pic|photo|tasveer|video|gallery|تصویر)/i.test(l)) {
      log('> ' + cmd, 'user');
      return findInGallery(cmd);
    }
    return prev(raw);
  };
})();

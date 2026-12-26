(function () {
  if (!window.VichiNative || !VichiNative.appLockState) return;
  const N = window.VichiNative;
  const say = (t, e = 'calm') => window.speak && window.speak(t, e);
  const log = (t, ty = 'vichi') => window.logTerminal && window.logTerminal(t, ty);

  const css = `
    #valOv{position:fixed;inset:0;z-index:9999;background:rgba(2,8,15,.92);display:none;align-items:center;justify-content:center;padding:12px}
    #valOv.on{display:flex}.val-box{width:95%;max-width:440px;max-height:86vh;overflow:auto;background:#031321;border:1px solid #00e5ff;padding:14px;box-shadow:0 0 22px rgba(0,229,255,.35);color:#d8f6ff;font-family:monospace;direction:ltr;text-align:left}
    .val-h{display:flex;justify-content:space-between;align-items:center;color:#00e5ff;font-family:Orbitron,sans-serif;font-size:12px;margin-bottom:10px}
    .val-row{display:flex;justify-content:space-between;align-items:center;padding:7px 0;border-bottom:1px solid rgba(0,229,255,.15);gap:8px;font-size:12px}
    .val-in{width:100%;background:#020b14;border:1px solid rgba(0,229,255,.35);color:#fff;padding:7px;font-size:12px;margin-bottom:8px}
  `;
  const st = document.createElement('style'); st.textContent = css; document.head.appendChild(st);
  const ov = document.createElement('div'); ov.id = 'valOv';
  ov.innerHTML = '<div class="val-box"><div class="val-h"><span>V.I.C.H.I // APP LOCK</span><button type="button" class="hud-btn danger" id="valClose">X</button></div><div id="valBody"></div></div>';
  document.body.appendChild(ov);
  let verified = false, searchQ = '';
  document.getElementById('valClose').onclick = () => { verified = false; ov.classList.remove('on'); };

  function render() {
    const body = document.getElementById('valBody');
    const stData = JSON.parse(N.appLockState());
    const a11y = N.isAccessibilityEnabled && N.isAccessibilityEnabled();

    if (!stData.hasPin) {
      body.innerHTML = `<div style="margin-bottom:8px;color:#ffb300">Pehle apna 4-6 digit Master PIN set karein:</div>
        <input id="valPin1" class="val-in" type="password" inputmode="numeric" maxlength="6" placeholder="Enter 4-6 digit PIN">
        <button type="button" class="hud-btn active" id="valSavePin" style="width:100%">SET PIN & CONTINUE</button>`;
      document.getElementById('valSavePin').onclick = () => {
        const p = document.getElementById('valPin1').value.trim();
        if (!N.appLockSetPin(p)) return log('4 se 6 digits ka PIN daalein!', 'warn');
        verified = true; render();
      };
      return;
    }

    if (!verified) {
      body.innerHTML = `<div style="margin-bottom:8px;color:#9ed8ea">App Lock settings kholne ke liye PIN daalein:</div>
        <input id="valPinChk" class="val-in" type="password" inputmode="numeric" maxlength="6" placeholder="Master PIN">
        <button type="button" class="hud-btn active" id="valUnlockMgr" style="width:100%">UNLOCK MANAGER</button>`;
      document.getElementById('valUnlockMgr').onclick = () => {
        const p = document.getElementById('valPinChk').value.trim();
        if (!N.appLockVerifyPin(p)) return log('Galat PIN!', 'err');
        verified = true; render();
      };
      return;
    }

    const apps = (stData.apps || []).filter(a => !searchQ || a.label.toLowerCase().includes(searchQ));
    body.innerHTML = `${!a11y ? '<div style="border:1px solid #ffb300;padding:7px;margin-bottom:8px;color:#ffd666;font-size:11px">App Lock ke liye PERMS mein Accessibility ON karein!</div>' : ''}
      <div style="display:flex;gap:6px;margin-bottom:8px">
        <button type="button" class="hud-btn ${stData.bio ? 'active' : ''}" id="valBio" style="flex:1">FINGERPRINT: ${stData.bio ? 'ON' : 'OFF'}</button>
        <button type="button" class="hud-btn" id="valChPin">CHANGE PIN</button>
      </div>
      <input id="valSrch" class="val-in" dir="ltr" style="direction:ltr;text-align:left" value="${searchQ.replace(/"/g, '&quot;')}" placeholder="App search karein (WhatsApp, Gallery...)">
      <div id="valList">${apps.map(a => `<div class="val-row"><span>${a.label}</span><button type="button" class="hud-btn ${a.locked ? 'active' : ''}" data-lk="${a.pkg}" data-st="${a.locked ? 1 : 0}">${a.locked ? 'LOCKED' : 'OPEN'}</button></div>`).join('')}</div>`;

    document.getElementById('valBio').onclick = () => { N.appLockSetBio(!stData.bio); render(); };
    document.getElementById('valChPin').onclick = () => {
      const np = prompt('Naya 4-6 digit PIN likhein:');
      if (np && N.appLockSetPin(np)) log('PIN update ho gaya!', 'vichi');
    };
    const srch = document.getElementById('valSrch');
    srch.oninput = () => { const isRtl = /[\u0600-\u06FF]/.test(srch.value); srch.dir = isRtl ? 'rtl' : 'ltr'; srch.style.textAlign = isRtl ? 'right' : 'left'; searchQ = srch.value.trim().toLowerCase(); const fl = (stData.apps || []).filter(a => !searchQ || a.label.toLowerCase().includes(searchQ)); const listEl = document.getElementById('valList'); if (listEl) { listEl.innerHTML = fl.map(a => `<div class="val-row"><span>${a.label}</span><button type="button" class="hud-btn ${a.locked ? 'active' : ''}" data-lk="${a.pkg}" data-st="${a.locked ? 1 : 0}">${a.locked ? 'LOCKED' : 'OPEN'}</button></div>`).join(''); listEl.querySelectorAll('[data-lk]').forEach(b => { b.onclick = () => { N.appLockToggle(b.getAttribute('data-lk'), b.getAttribute('data-st') !== '1'); render(); }; }); } };
    body.querySelectorAll('[data-lk]').forEach(b => {
      b.onclick = () => {
        const pkg = b.getAttribute('data-lk'), next = b.getAttribute('data-st') !== '1';
        N.appLockToggle(pkg, next); render();
      };
    });
  }

  window.openVichiAppLock = () => { verified = false; searchQ = ''; render(); ov.classList.add('on'); };

  const prev = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();
    if (/^(app\s*lock|locked\s*apps|apps?\s*lock)\s*(kholo|open|dikhao|show|settings?)?$/i.test(l)) {
      log('> ' + cmd, 'user'); window.openVichiAppLock();
      return say('[warm] ایپ لاک مینیجر کھول دیا ہے۔', 'warm');
    }
    const lockM = l.match(/^(?:(.+?)\s+(?:ko\s+)?lock\s*(?:karo|kro|lagao|kardo)|lock\s+(.+?))$/i);
    if (lockM && !/screen|phone/i.test(l)) {
      log('> ' + cmd, 'user');
      const q = (lockM[1] || lockM[2] || '').trim();
      const hits = JSON.parse(N.findApps ? N.findApps(q) : '[]');
      if (!hits.length) { log(`"${q}" app nahi mili.`, 'warn'); return say('[serious] یہ ایپ نہیں ملی۔', 'serious'); }
      const top = hits[0], res = JSON.parse(N.appLockToggle(top.pkg, true));
      if (res.needPin) { window.openVichiAppLock(); return say('[curious] ایپ لاک کرنے سے پہلے اپنا پن سیٹ کریں۔', 'curious'); }
      log(`${top.label} LOCKED!`, 'vichi');
      return say(`[warm] ${top.label} کو لاک کر دیا گیا ہے۔`, 'warm');
    }
    const unlM = l.match(/^(?:(.+?)\s+(?:se\s+)?(?:unlock\s*(?:karo|kro|kardo)|lock\s*hatao)|unlock\s+(.+?))$/i);
    if (unlM && !/screen|phone/i.test(l)) {
      log('> ' + cmd, 'user'); window.openVichiAppLock();
      return say('[calm] سیکیورٹی کے لیے ایپ لاک مینیجر میں پن ڈال کر ان لاک کریں۔', 'calm');
    }
    return prev(raw);
  };
})();

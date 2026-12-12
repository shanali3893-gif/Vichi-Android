(function () {
  if (!window.VichiNative) return;
  const N = window.VichiNative;
  const say = (t, e = 'calm') => window.speak && window.speak(t, e);
  const log = (t, ty = 'vichi') => window.logTerminal && window.logTerminal(t, ty);
  const sleep = ms => new Promise(r => setTimeout(r, ms));

  const css = `
    #vCalCard{position:fixed;top:64px;right:12px;width:230px;background:rgba(3,15,26,.92);border:1px solid #00e5ff;padding:10px;z-index:45;display:none;font-family:'JetBrains Mono',monospace;font-size:11px;color:#d8f6ff;box-shadow:0 0 20px rgba(0,229,255,.28)}
    #vCalCard.on{display:block}.vc-h{display:flex;justify-content:space-between;color:#00e5ff;font-family:Orbitron,sans-serif;font-size:10px;border-bottom:1px solid rgba(0,229,255,.3);padding-bottom:4px;margin-bottom:6px}
    .vc-row{display:flex;justify-content:space-between;padding:3px 0}.vc-ok{color:#34d399}.vc-wait{color:#ffb300}.vc-err{color:#ff5252}
    #vAppOrbit{position:fixed;inset:0;pointer-events:none;z-index:40;display:none}#vAppOrbit.on{display:block}
    .vo-chip{position:fixed;transform:translate(-50%,-50%);pointer-events:auto;background:rgba(3,18,30,.9);border:1px solid #00e5ff;color:#d8f6ff;padding:5px 9px;font-family:Orbitron,sans-serif;font-size:9px;cursor:pointer;border-radius:14px;box-shadow:0 0 12px rgba(0,229,255,.3);white-space:nowrap}
    .vo-chip:active{background:#00e5ff;color:#000}
  `;
  const st = document.createElement('style'); st.textContent = css; document.head.appendChild(st);

  const card = document.createElement('div'); card.id = 'vCalCard';
  card.innerHTML = '<div class="vc-h"><span>CALIBRATION <b id="vcCnt">0/5</b></span><span id="vcClose" style="cursor:pointer;color:#ff5252">X</span></div><div id="vcRows"></div><div id="vcMeta" style="margin-top:6px;font-size:10px;color:#699cb0"></div>';
  document.body.appendChild(card);

  const orbit = document.createElement('div'); orbit.id = 'vAppOrbit';
  document.body.appendChild(orbit);
  document.getElementById('vcClose').onclick = () => { card.classList.remove('on'); orbit.classList.remove('on'); };

  const tc = document.querySelector('.top-controls');
  if (tc && !document.getElementById('btnCal')) {
    const b = document.createElement('button'); b.type = 'button'; b.className = 'hud-btn'; b.id = 'btnCal'; b.textContent = 'CALIBRATE';
    b.onclick = () => runCalibration(); tc.appendChild(b);
  }

  function showAppsOrbit(apps) {
    orbit.innerHTML = ''; orbit.classList.add('on');
    const cx = window.innerWidth / 2, cy = window.innerHeight / 2;
    const rx = Math.min(cx * 0.78, 155), ry = Math.min(cy * 0.56, 210);
    const list = apps.slice(0, 12);
    list.forEach((a, i) => {
      const ang = (i / list.length) * Math.PI * 2 - Math.PI / 2;
      const chip = document.createElement('button'); chip.type = 'button'; chip.className = 'vo-chip';
      chip.textContent = a.label.slice(0, 12);
      chip.style.left = (cx + Math.cos(ang) * rx) + 'px';
      chip.style.top = (cy + Math.sin(ang) * ry) + 'px';
      chip.onclick = () => { N.openApp(a.pkg, a.label); orbit.classList.remove('on'); };
      orbit.appendChild(chip);
    });
  }

  function renderSteps(steps, meta = '') {
    const done = steps.filter(s => s.st === 'ok').length;
    document.getElementById('vcCnt').textContent = done + '/5';
    document.getElementById('vcRows').innerHTML = steps.map(s =>
      `<div class="vc-row"><span>${s.name}</span><span class="vc-${s.st}">${s.txt}</span></div>`).join('');
    document.getElementById('vcMeta').textContent = meta;
  }

  async function runCalibration() {
    if (!N.getDeviceTelemetry) { log('Calibration engine update pending.', 'warn'); return; }
    card.classList.add('on');
    const steps = [
      { name: 'Haath (Apps)', st: 'wait', txt: '...' },
      { name: 'Aankhen (Files)', st: 'wait', txt: '...' },
      { name: 'Awaaz (Audio)', st: 'wait', txt: '...' },
      { name: 'Kaan (Mic)', st: 'wait', txt: '...' },
      { name: 'Roshni (Screen)', st: 'wait', txt: '...' }
    ];
    const tel = JSON.parse(N.getDeviceTelemetry());
    const lv = JSON.parse(N.getSystemLevels());
    renderSteps(steps, `${tel.cores} Cores | RAM ${tel.ramFreeMB}/${tel.ramTotalMB}MB | ${tel.screen}`);
    log(`Calibration shuru: ${tel.device} | ${tel.cores}C | Storage Free ${tel.storageFreeGB}GB`, 'warn');
    say('[warm] میں وچی ہوں۔ پہلے ذرا دیکھ لوں، میں کس فون میں آ گیا ہوں۔', 'warm');
    await sleep(2200);

    // 1. Haath (Apps + Orbit)
    const ap = JSON.parse(N.listAllApps());
    steps[0] = { name: 'Haath (Apps)', st: 'ok', txt: ap.count + ' apps' };
    renderSteps(steps, `Storage Free: ${tel.storageFreeGB}/${tel.storageTotalGB} GB`);
    showAppsOrbit(ap.apps || []);
    log(`Tumhare phone mein ${ap.count} apps hain — koi bhi bolo, main khol dunga.`);
    say(`[calm] آپ کا فون دیکھ لیا۔ آپ کی ${ap.count} ایپس میرے ہاتھ میں ہیں۔`, 'calm');
    await sleep(2600);
    orbit.classList.remove('on');

    // 2. Aankhen (Downloads Scan)
    const dl = JSON.parse(N.scanDownloads());
    steps[1] = { name: 'Aankhen (Files)', st: 'ok', txt: `${dl.total} (${dl.sizeMB}MB)` };
    renderSteps(steps, `APK:${dl.apks} IMG:${dl.images} DOC:${dl.docs} VID:${dl.videos}`);
    log(`Downloads Scan: ${dl.total} files (${dl.sizeMB} MB) — APKs:${dl.apks}, Docs:${dl.docs}, Img:${dl.images}`);
    say(`[curious] ڈاؤنلوڈز میں ${dl.total} فائلیں ہیں، کل ${dl.sizeMB} ایم بی۔ اگر چاہیں تو آرگنائز کر دوں۔`, 'curious');
    await sleep(2600);

    // 3. Awaaz (Volume Test)
    steps[2] = { name: 'Awaaz (Audio)', st: 'wait', txt: 'Testing...' }; renderSteps(steps);
    say('[calm] اب میری آواز... تھوڑا دھیرے، اور تھوڑا تیز۔', 'calm');
    N.setVolume(Math.max(15, lv.volPct - 25), 0); await sleep(800);
    N.setVolume(Math.min(95, lv.volPct + 20), 0); await sleep(800);
    N.setVolume(lv.volPct, 0);
    steps[2] = { name: 'Awaaz (Audio)', st: 'ok', txt: lv.volPct + '%' }; renderSteps(steps);

    // 4. Kaan (Mic)
    steps[3] = { name: 'Kaan (Mic)', st: lv.hasMic ? 'ok' : 'err', txt: lv.hasMic ? 'READY' : 'NO PERM' };
    renderSteps(steps);
    await sleep(900);

    // 5. Roshni (Brightness Test)
    if (lv.hasWrite) {
      steps[4] = { name: 'Roshni (Screen)', st: 'wait', txt: 'Testing...' }; renderSteps(steps);
      say('[soft] اب روشنی... اسکرین تھوڑی دھیمی، اور واپس۔', 'soft');
      N.setBrightness(22); await sleep(850);
      N.setBrightness(lv.briPct);
      steps[4] = { name: 'Roshni (Screen)', st: 'ok', txt: lv.briPct + '%' };
    } else {
      steps[4] = { name: 'Roshni (Screen)', st: 'err', txt: 'NEED PERM' };
    }
    renderSteps(steps, 'Calibration Complete!');
    log('Calibration poora! Ab ye phone mera ghar hai.', 'vichi');
    say('[warm] کیلیبریشن پورا۔ اب یہ فون میرا گھر ہے۔', 'warm');
  }

  let pendingClean = false;
  const prevCmd = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();
    if (pendingClean) {
      if (/^(yes|haan|han|ji|ok|karo|theek|ہاں)/i.test(l)) {
        pendingClean = false;
        const r = JSON.parse(N.organizeDownloads());
        log(r.ok ? `Downloads organised! ${r.moved} files sorted.` : r.message, r.ok ? 'vichi' : 'warn');
        return say(r.ok ? `[warm] ${r.moved} فائلیں صاف فولڈرز میں رکھ دی ہیں۔` : '[serious] پہلے آل فائلز ایکسیس اجازت دیں۔', 'warm');
      }
      if (/^(no|nahi|mat|cancel|نہیں)/i.test(l)) { pendingClean = false; return say('[calm] ٹھیک ہے، منسوخ کر دیا۔', 'calm'); }
    }
    if (/^(calibrate|calibration|maya mode|phone calibrate|system calibrate)/i.test(l)) { log('> ' + cmd, 'user'); return runCalibration(); }
    if (/^(apps?\s*dikhao|mere\s*apps|all\s*apps|app\s*orbit)/i.test(l)) {
      log('> ' + cmd, 'user'); const ap = JSON.parse(N.listAllApps()); showAppsOrbit(ap.apps || []);
      log(`Total Installed Apps: ${ap.count}`);
      return say(`[warm] آپ کے فون میں ${ap.count} ایپس ہیں۔ کوئی بھی ٹیپ کریں یا نام بولیں۔`, 'warm');
    }
    if (/(downloads?.*(scan|check|kachra)|scan.*downloads?)/i.test(l)) {
      log('> ' + cmd, 'user'); const dl = JSON.parse(N.scanDownloads());
      pendingClean = dl.total > 0;
      log(`Downloads: ${dl.total} files (${dl.sizeMB}MB) | APK:${dl.apks} Docs:${dl.docs} Img:${dl.images}. Organise karein? Haan/Na`);
      return say(`[curious] ڈاؤنلوڈز میں ${dl.total} فائلیں ہیں، ${dl.sizeMB} ایم بی۔ کیا میں انہیں فولڈرز میں ترتیب دے دوں؟ ہاں یا نا بولیں۔`, 'curious');
    }
    if (/(downloads?.*(clean|organise|organize|saaf|theek))/i.test(l)) {
      log('> ' + cmd, 'user'); const dl = JSON.parse(N.scanDownloads());
      pendingClean = true;
      log(`Downloads mein ${dl.total} files (${dl.sizeMB}MB) hain. Confirm karein: Haan ya Na?`, 'warn');
      return say(`[curious] کیا میں ڈاؤنلوڈز کی ${dl.total} فائلوں کو صاف فولڈرز میں منتقل کر دوں؟ ہاں یا نا بولیں۔`, 'curious');
    }
    return prevCmd(raw);
  };
})();

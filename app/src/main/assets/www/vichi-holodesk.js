(function () {
  const S = window.VichiHoloShapes;
  const hc = document.getElementById('holoCanvas') || document.createElement('canvas');
  hc.id = 'holoCanvas';
  hc.style.cssText = 'position:fixed;inset:0;width:100%;height:100%;z-index:2;pointer-events:none;display:none;';
  if (!hc.parentNode) document.body.appendChild(hc);
  const ctx = hc.getContext('2d');

  let active = false, mode = 'sword1', pts = S.makePoints('sword1');
  let rotX = 0.2, rotY = 0, targetRotX = 0.2, targetRotY = 0, scale = 1, targetScale = 1;
  let posX = window.innerWidth / 2, posY = window.innerHeight / 2, targetPosX = posX, targetPosY = posY;
  let latestLm = null, camStream = null, hands = null, mpReady = false, mpBusy = false, lastMpMs = 0, nativeOk = false;
  let fingerBuf = [], punchArmed = false, reactorCharge = 0, smokeAlpha = 0, postBlastUntil = 0;
  let triArmed = false, sphereUnlocked = false, sphereGrow = 1, slashes = [], tipTrail = [], lastSlashMs = 0;
  let statusNote = 'STARTING AI TRACKER...';

  const vid = document.createElement('video'); vid.playsInline = true; vid.muted = true;
  function resize() { hc.width = window.innerWidth; hc.height = window.innerHeight; }
  window.addEventListener('resize', resize); resize();
  function setMode(m) { if (S.LABELS[m] && m !== mode) { mode = m; pts = S.makePoints(m); } }
  function dist(a, b) { return Math.hypot(a.x - b.x, a.y - b.y); }

  function countFingers(lm) {
    let f = 0; const w = lm[0];
    [[8, 6], [12, 10], [16, 14], [20, 18]].forEach(([t, p]) => { if (dist(w, lm[t]) > dist(w, lm[p]) * 1.12) f++; });
    if (dist(lm[4], lm[17]) > dist(lm[3], lm[17]) * 1.14 && dist(lm[4], lm[5]) > dist(lm[2], lm[5]) * 0.88) f++;
    return f;
  }

  function detectSlash(tip) {
    const now = Date.now();
    tipTrail.push({ x: 1 - tip.x, y: tip.y, t: now });
    tipTrail = tipTrail.filter(p => now - p.t < 240);
    if (tipTrail.length < 3 || now - lastSlashMs < 500) return false;
    const a = tipTrail[0], b = tipTrail[tipTrail.length - 1];
    const dx = b.x - a.x, dy = b.y - a.y, adx = Math.abs(dx), ady = Math.abs(dy);
    if (adx > 0.065 && ady > 0.065) {
      lastSlashMs = now; slashes.push({ type: 'cross', life: 1 }); tipTrail = []; return true;
    }
    if (adx > 0.085 && ady < adx * 0.65) {
      lastSlashMs = now; slashes.push({ type: 'horiz', life: 1 }); tipTrail = []; return true;
    }
    return false;
  }

  function processLandmarks(lm) {
    if (!active || !lm || lm.length < 21) return;
    latestLm = lm;
    const ax = mode === 'sword1' ? lm[8].x * 0.55 + lm[9].x * 0.45 : lm[0].x * 0.35 + lm[9].x * 0.65;
    const ay = mode === 'sword1' ? lm[8].y * 0.55 + lm[9].y * 0.45 : lm[0].y * 0.35 + lm[9].y * 0.65;
    const nx = Math.max(0.06, Math.min(0.94, 0.5 + (0.5 - ax) * 1.25));
    const ny = Math.max(0.08, Math.min(0.92, 0.5 + (ay - 0.5) * 1.25));
    targetPosX = nx * hc.width; targetPosY = ny * hc.height;
    targetRotY = (0.5 - ax) * 3.4; targetRotX = (ay - 0.5) * 2.4;

    const palmSz = Math.max(0.055, dist(lm[0], lm[9]));
    targetScale = Math.max(0.38, Math.min(2.45, 0.18 / palmSz)); // Far=BIG, Close=SMALL

    const dTI = dist(lm[4], lm[8]) / palmSz, dTM = dist(lm[4], lm[12]) / palmSz;
    const f = countFingers(lm);
    fingerBuf.push(f); if (fingerBuf.length > 3) fingerBuf.shift();
    const stable = fingerBuf.length >= 2 && fingerBuf.every(v => v === f);

    if (dTI < 0.58 && dTM < 0.64 && f <= 3) triArmed = true;

    if (stable && f === 0) {
      punchArmed = true; sphereUnlocked = false;
      reactorCharge = Math.min(1, reactorCharge + 0.085);
      setMode('reactor');
    } else if (stable && f >= 1) {
      if (punchArmed) {
        punchArmed = false;
        if (reactorCharge > 0.16) { smokeAlpha = 0.96; postBlastUntil = Date.now() + 5500; setMode('reactor_shield'); }
        reactorCharge = 0;
      }
      if (f === 1) {
        const slashed = detectSlash(lm[8]);
        if (slashed) postBlastUntil = 0;
        setMode(Date.now() < postBlastUntil ? 'reactor_shield' : 'sword1');
      } else if (f === 2) {
        postBlastUntil = 0; sphereUnlocked = false; setMode('swords');
      } else if (f === 3) {
        postBlastUntil = 0;
        if (triArmed && dTI > 0.66 && dTM > 0.72) {
          triArmed = false; sphereUnlocked = true; sphereGrow = 0.22; setMode('sphere');
        } else if (sphereUnlocked) setMode('sphere');
      } else if (Date.now() < postBlastUntil) {
        setMode('reactor_shield');
      }
    }
  }

  window.__onNativeHand = function (arr) {
    if (!active) return;
    if (!nativeOk) { nativeOk = true; statusNote = 'OFFLINE AI ACTIVE'; stopWebCam(); }
    if (!arr || arr.length < 42) { latestLm = null; return; }
    const lm = []; for (let i = 0; i < 42; i += 2) lm.push({ x: arr[i], y: arr[i + 1] });
    processLandmarks(lm);
  };
  window.__onNativeHandStatus = function (msg) { statusNote = msg || statusNote; };
  window.__onNativeHandFallback = function () { if (active && !nativeOk) startOnlineWeb(); };

  function stopWebCam() { if (camStream) { camStream.getTracks().forEach(t => t.stop()); camStream = null; } }

  async function startOnlineWeb() {
    if (camStream || !navigator.onLine) { if (!navigator.onLine) statusNote = 'OFFLINE: INTERNET ON KAREIN'; return; }
    statusNote = 'ONLINE AI LOADING...';
    if (!mpReady) {
      const sc = document.createElement('script');
      sc.src = 'https://cdn.jsdelivr.net/npm/@mediapipe/hands@0.4.1675469240/hands.js';
      sc.onload = () => {
        try {
          hands = new window.Hands({ locateFile: f => 'https://cdn.jsdelivr.net/npm/@mediapipe/hands@0.4.1675469240/' + f });
          hands.setOptions({ maxNumHands: 1, modelComplexity: 0, minDetectionConfidence: 0.6, minTrackingConfidence: 0.55 });
          hands.onResults(res => { mpBusy = false; const lm = res.multiHandLandmarks && res.multiHandLandmarks[0]; if (lm && !nativeOk) processLandmarks(lm); else if (!lm && !nativeOk) latestLm = null; });
          mpReady = true; statusNote = 'ONLINE AI ACTIVE';
        } catch {}
      };
      document.head.appendChild(sc);
    }
    try { camStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user', width: 240, height: 180 } }); vid.srcObject = camStream; await vid.play(); } catch {}
  }

  function startHolo() {
    active = true; window.__holoActive = true; nativeOk = false;
    punchArmed = false; reactorCharge = 0; smokeAlpha = 0; triArmed = false; sphereUnlocked = false;
    posX = targetPosX = hc.width / 2; posY = targetPosY = hc.height / 2; hc.style.display = 'block';
    const b = document.getElementById('btnHolo'); if (b) { b.textContent = 'HOLO: ON'; b.classList.add('active'); }
    const st = window.VichiNative && VichiNative.startHandTrack ? VichiNative.startHandTrack() : 'none';
    if (st === 'none' || st === 'need_perm') startOnlineWeb();
    requestAnimationFrame(loop);
  }

  function stopHolo() {
    active = false; window.__holoActive = false; latestLm = null; hc.style.display = 'none';
    const b = document.getElementById('btnHolo'); if (b) { b.textContent = 'HOLODESK'; b.classList.remove('active'); }
    try { window.VichiNative && VichiNative.stopHandTrack && VichiNative.stopHandTrack(); } catch {}
    stopWebCam();
  }

  function drawHandSkeleton(lm) {
    if (!lm) return;
    const links = [[0,1],[1,2],[2,3],[3,4],[0,5],[5,6],[6,7],[7,8],[5,9],[9,10],[10,11],[11,12],[9,13],[13,14],[14,15],[15,16],[13,17],[17,18],[18,19],[19,20],[0,17]];
    ctx.strokeStyle = punchArmed ? 'rgba(255,179,0,0.8)' : 'rgba(0,229,255,0.65)'; ctx.lineWidth = 2.2; ctx.beginPath();
    links.forEach(([a, b]) => { ctx.moveTo((1 - lm[a].x) * hc.width, lm[a].y * hc.height); ctx.lineTo((1 - lm[b].x) * hc.width, lm[b].y * hc.height); });
    ctx.stroke(); ctx.fillStyle = '#ffb300';
    [4, 8, 12, 16, 20].forEach(i => { ctx.beginPath(); ctx.arc((1 - lm[i].x) * hc.width, lm[i].y * hc.height, 4.5, 0, Math.PI * 2); ctx.fill(); });
  }
  function loop(now) {
    if (!active) return;
    if (mpBusy && now - lastMpMs > 1800) mpBusy = false;
      if (!nativeOk && mpReady && hands && camStream && vid.readyState >= 2 && !mpBusy && now - lastMpMs > 70) {
      lastMpMs = now; mpBusy = true; hands.send({ image: vid }).catch(() => { mpBusy = false; });
    }
    posX += (targetPosX - posX) * 0.32; posY += (targetPosY - posY) * 0.32;
    rotX += (targetRotX - rotX) * 0.18; rotY += (targetRotY - rotY) * 0.18 + (mode === 'reactor' ? 0.20 : 0.018);
    scale += (targetScale - scale) * 0.16;
    if (sphereUnlocked && sphereGrow < 1) sphereGrow += (1 - sphereGrow) * 0.075;
    slashes = slashes.map(s => ({ ...s, life: s.life - 0.085 })).filter(s => s.life > 0);

    ctx.clearRect(0, 0, hc.width, hc.height);
    const R = Math.min(hc.width, hc.height) * 0.25 * scale;
    S.drawShape(ctx, mode, pts, rotX, rotY, posX, posY, R, now, { charge: reactorCharge, slashes, grow: sphereGrow });
    drawHandSkeleton(latestLm);

    if (smokeAlpha > 0.01) {
      const sg = ctx.createRadialGradient(posX, posY, 10, posX, posY, Math.max(hc.width, hc.height) * 0.9);
      sg.addColorStop(0, `rgba(255,255,255,${smokeAlpha})`); sg.addColorStop(1, `rgba(215,245,255,${smokeAlpha * 0.85})`);
      ctx.fillStyle = sg; ctx.fillRect(0, 0, hc.width, hc.height); smokeAlpha *= 0.90;
    }
    ctx.fillStyle = punchArmed ? '#ffb300' : '#00e5ff'; ctx.font = '600 11px Orbitron, monospace'; ctx.textAlign = 'center';
    ctx.fillText((S.LABELS[mode] || mode) + ' // ' + statusNote, hc.width / 2, hc.height * 0.21);
    requestAnimationFrame(loop);
  }

  const topCtrl = document.querySelector('.top-controls');
  if (topCtrl && !document.getElementById('btnHolo')) {
    const b = document.createElement('button'); b.type = 'button'; b.className = 'hud-btn'; b.id = 'btnHolo'; b.textContent = 'HOLODESK';
    b.onclick = () => active ? stopHolo() : startHolo(); topCtrl.appendChild(b);
  }
  const prevRun = window.runCommand;
  window.runCommand = async function (raw) {
    const l = (raw || '').toLowerCase().trim();
    if (/^(holo\s*desk|holo\s*disk|holidays?|hollow\s*desk|halo\s*desk|follow\s*desk|activate\s*holodesk|3d)\s*(on|kholo|chalao|start)?$/i.test(l)) { startHolo(); return window.speak && window.speak('[warm] ہولوڈیسک آن کر دیا ہے۔', 'warm'); }
    if (/^(holo\s*desk|holo\s*disk|holidays?|hollow\s*desk|halo\s*desk|3d)\s*(off|band|close|stop)$/i.test(l)) { stopHolo(); return window.speak && window.speak('[calm] ہولوڈیسک بند کر دیا ہے۔', 'calm'); }
    return prevRun(raw);
  };
})();

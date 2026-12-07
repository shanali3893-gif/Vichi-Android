(function () {
  const S = window.VichiHoloShapes;
  const hc = document.getElementById('holoCanvas') || document.createElement('canvas');
  hc.id = 'holoCanvas';
  hc.style.cssText = 'position:fixed;inset:0;width:100%;height:100%;z-index:2;pointer-events:none;display:none;';
  if (!hc.parentNode) document.body.appendChild(hc);
  const ctx = hc.getContext('2d');

  let active = false, mode = 'sphere', pts = S.makePoints('sphere');
  let rotX = 0.2, rotY = 0, targetRotX = 0.2, targetRotY = 0, scale = 1, targetScale = 1;
  let posX = window.innerWidth / 2, posY = window.innerHeight / 2, targetPosX = posX, targetPosY = posY;
  let camStream = null, hands = null, mpReady = false, mpBusy = false, lastMpMs = 0, latestLm = null;
  let fingerBuf = [], fistArmed = false, reactorCharge = 0, flashAlpha = 0, spiritReadyUntil = 0;
  let slashes = [], tipTrail = [], lastSlashMs = 0, statusNote = 'AI HAND LOADING...';

  const vid = document.createElement('video'); vid.playsInline = true; vid.muted = true;
  function resize() { hc.width = window.innerWidth; hc.height = window.innerHeight; }
  window.addEventListener('resize', resize); resize();
  function setMode(m) { if (S.LABELS[m] && m !== mode) { mode = m; pts = S.makePoints(m); } }
  function dist(a, b) { return Math.hypot(a.x - b.x, a.y - b.y); }

  function countFingers(lm) {
    let f = 0; const w = lm[0];
    [[8, 6], [12, 10], [16, 14], [20, 18]].forEach(([t, p]) => { if (dist(w, lm[t]) > dist(w, lm[p]) * 1.12) f++; });
    if (dist(lm[4], lm[17]) > dist(lm[3], lm[17]) * 1.15 && dist(lm[4], lm[5]) > dist(lm[2], lm[5]) * 0.9) f++;
    return f;
  }

  function detectSlash(tip) {
    const now = Date.now();
    tipTrail.push({ x: 1 - tip.x, y: tip.y, t: now });
    tipTrail = tipTrail.filter(p => now - p.t < 260);
    if (tipTrail.length < 3 || now - lastSlashMs < 550) return;
    const first = tipTrail[0], last = tipTrail[tipTrail.length - 1];
    const dx = last.x - first.x, dy = last.y - first.y;
    if (Math.abs(dx) > 0.11 && Math.abs(dy) > 0.08) {
      lastSlashMs = now; slashes.push({ type: 'cross', life: 1 }); tipTrail = [];
    } else if (dy > 0.14 && Math.abs(dx) < 0.08) {
      lastSlashMs = now; slashes.push({ type: 'vert', life: 1 }); tipTrail = [];
    }
  }

  function loadMediaPipe() {
    if (mpReady) { statusNote = 'SKELETON READY'; return; }
    if (!navigator.onLine) { statusNote = 'INTERNET ON KAREIN (AI SKELETON)'; return; }
    const sc = document.createElement('script');
    sc.src = 'https://cdn.jsdelivr.net/npm/@mediapipe/hands@0.4.1675469240/hands.js';
    sc.onload = () => {
      try {
        hands = new window.Hands({ locateFile: f => 'https://cdn.jsdelivr.net/npm/@mediapipe/hands@0.4.1675469240/' + f });
        hands.setOptions({ maxNumHands: 1, modelComplexity: 0, minDetectionConfidence: 0.6, minTrackingConfidence: 0.55 });
        hands.onResults(res => {
          mpBusy = false;
          const lm = res.multiHandLandmarks && res.multiHandLandmarks[0];
          latestLm = lm || null;
          if (!lm) return;
          const anchor = lm[9];
          targetPosX = (1 - anchor.x) * hc.width;
          targetPosY = anchor.y * hc.height;
          targetRotY = (0.5 - anchor.x) * 3.2;
          targetRotX = (anchor.y - 0.5) * 2.2;

          // Far from camera = BIG, Close to camera = SMALL
          const palmSz = Math.max(0.08, dist(lm[0], lm[9]));
          targetScale = Math.max(0.42, Math.min(2.2, 0.34 / palmSz));

          const f = countFingers(lm);
          fingerBuf.push(f); if (fingerBuf.length > 3) fingerBuf.shift();
          const stable = fingerBuf.length >= 2 && fingerBuf.every(v => v === f);

          if (stable && f === 0) {
            fistArmed = true;
            reactorCharge = Math.min(1, reactorCharge + 0.08);
            setMode('reactor');
          } else if (stable && f >= 1) {
            if (fistArmed) {
              fistArmed = false;
              if (reactorCharge > 0.25) {
                flashAlpha = 0.94;
                spiritReadyUntil = Date.now() + 14000;
              }
              reactorCharge = 0;
            }
            if (f === 1) {
              if (Date.now() < spiritReadyUntil) setMode('spirit');
              else { setMode('sword1'); detectSlash(lm[8]); }
            } else {
              setMode(S.MODES[Math.min(5, f)]);
            }
          }
        });
        mpReady = true; statusNote = 'AI SKELETON ACTIVE';
      } catch { statusNote = 'HAND LOAD ERROR'; }
    };
    document.head.appendChild(sc);
  }

  function drawHandSkeleton(lm) {
    if (!lm) return;
    const links = [[0,1],[1,2],[2,3],[3,4],[0,5],[5,6],[6,7],[7,8],[5,9],[9,10],[10,11],[11,12],[9,13],[13,14],[14,15],[15,16],[13,17],[17,18],[18,19],[19,20],[0,17]];
    ctx.strokeStyle = fistArmed ? 'rgba(255,179,0,0.75)' : 'rgba(0,229,255,0.55)'; ctx.lineWidth = 2.2;
    ctx.beginPath();
    links.forEach(([a, b]) => { ctx.moveTo((1 - lm[a].x) * hc.width, lm[a].y * hc.height); ctx.lineTo((1 - lm[b].x) * hc.width, lm[b].y * hc.height); });
    ctx.stroke();
    ctx.fillStyle = '#ffb300';
    [4, 8, 12, 16, 20].forEach(i => { ctx.beginPath(); ctx.arc((1 - lm[i].x) * hc.width, lm[i].y * hc.height, 4.5, 0, Math.PI * 2); ctx.fill(); });
  }

  async function startHolo() {
    active = true; window.__holoActive = true; fistArmed = false; reactorCharge = 0; flashAlpha = 0;
    posX = targetPosX = hc.width / 2; posY = targetPosY = hc.height / 2;
    hc.style.display = 'block';
    const b = document.getElementById('btnHolo'); if (b) { b.textContent = 'HOLO: ON'; b.classList.add('active'); }
    loadMediaPipe();
    try {
      camStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user', width: 160, height: 120 } });
      vid.srcObject = camStream; await vid.play();
    } catch {}
    requestAnimationFrame(loop);
  }

  function stopHolo() {
    active = false; window.__holoActive = false; hc.style.display = 'none'; latestLm = null;
    const b = document.getElementById('btnHolo'); if (b) { b.textContent = 'HOLODESK'; b.classList.remove('active'); }
    if (camStream) { camStream.getTracks().forEach(t => t.stop()); camStream = null; }
  }

  function loop(now) {
    if (!active) return;
    if (mpReady && hands && camStream && vid.readyState >= 2 && !mpBusy && now - lastMpMs > 75) {
      lastMpMs = now; mpBusy = true;
      hands.send({ image: vid }).catch(() => { mpBusy = false; });
    }
    posX += (targetPosX - posX) * 0.24; posY += (targetPosY - posY) * 0.24;
    rotX += (targetRotX - rotX) * 0.16; rotY += (targetRotY - rotY) * 0.16 + (mode === 'reactor' ? 0.18 : 0.016);
    scale += (targetScale - scale) * 0.14;
    slashes = slashes.map(s => ({ ...s, life: s.life - 0.08 })).filter(s => s.life > 0);

    ctx.clearRect(0, 0, hc.width, hc.height);
    const R = Math.min(hc.width, hc.height) * 0.27 * scale;
    S.drawShape(ctx, mode, pts, rotX, rotY, posX, posY, R, now, { charge: reactorCharge, slashes });
    drawHandSkeleton(latestLm);

    if (flashAlpha > 0.01) {
      ctx.fillStyle = `rgba(225, 248, 255, ${flashAlpha})`;
      ctx.fillRect(0, 0, hc.width, hc.height);
      flashAlpha *= 0.89;
    }
    ctx.fillStyle = fistArmed ? '#ffb300' : '#00e5ff'; ctx.font = '600 11px Orbitron, monospace'; ctx.textAlign = 'center';
    ctx.fillText((S.LABELS[mode] || mode) + ' // ' + statusNote, hc.width / 2, hc.height * 0.86);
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
    if (/^(holodesk on|activate holodesk|3d on)/i.test(l)) { startHolo(); return window.speak && window.speak('[warm] ہولوڈیسک آن کر دیا ہے۔', 'warm'); }
    if (/^(holodesk off|3d off)/i.test(l)) { stopHolo(); return window.speak && window.speak('[calm] ہولوڈیسک بند کر دیا ہے۔', 'calm'); }
    return prevRun(raw);
  };
})();

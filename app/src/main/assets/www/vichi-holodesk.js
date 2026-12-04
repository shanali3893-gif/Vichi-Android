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
  let camStream = null, hands = null, mpReady = false, mpBusy = false, latestLm = null;
  let fingerBuf = [], lastSwitchMs = 0, unlocked = false, fistArmed = false, spawnBurst = 0;

  const vid = document.createElement('video'); vid.playsInline = true; vid.muted = true;
  const mCan = document.createElement('canvas'); mCan.width = 48; mCan.height = 36;
  const mCtx = mCan.getContext('2d', { willReadFrequently: true });
  let prevFrame = null;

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

  function loadMediaPipe() {
    if (mpReady || !navigator.onLine) return;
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
          targetRotY = (0.5 - anchor.x) * 3.4;
          targetRotX = (anchor.y - 0.5) * 2.4;

          const palmSz = Math.max(0.05, dist(lm[0], lm[9]));
          const pinchNorm = dist(lm[4], lm[8]) / palmSz;
          const thumbActive = dist(lm[4], lm[9]) > palmSz * 0.52 || dist(lm[4], lm[5]) > palmSz * 0.45;
          const f = countFingers(lm);
          fingerBuf.push(f); if (fingerBuf.length > 4) fingerBuf.shift();
          const stable = fingerBuf.length >= 3 && fingerBuf.every(v => v === f);

          if (stable && f === 0) {
            fistArmed = true; targetScale = 0.68;
            if (unlocked) setMode('reactor');
          } else if (stable && f >= 1) {
            if (fistArmed) { unlocked = true; fistArmed = false; spawnBurst = 1.4; }
            if (unlocked && Date.now() - lastSwitchMs > 500) {
              lastSwitchMs = Date.now();
              setMode(S.MODES[Math.min(5, f)]);
            }
            if (thumbActive || f >= 2) targetScale = Math.max(0.45, Math.min(2.15, 0.25 + pinchNorm * 1.35));
          }
        });
        mpReady = true;
      } catch {}
    };
    document.head.appendChild(sc);
  }

  function fallbackMotion() {
    if (!camStream || vid.readyState < 2) return;
    mCtx.drawImage(vid, 0, 0, 48, 36);
    const data = mCtx.getImageData(0, 0, 48, 36).data;
    if (prevFrame) {
      let sx = 0, sy = 0, cnt = 0;
      for (let i = 0; i < data.length; i += 4) {
        if (Math.abs(data[i] - prevFrame[i]) + Math.abs(data[i + 1] - prevFrame[i + 1]) > 45) {
          const p = i >> 2; sx += 48 - (p % 48); sy += Math.floor(p / 48); cnt++;
        }
      }
      if (cnt > 28) {
        targetPosX = (sx / cnt / 48) * hc.width; targetPosY = (sy / cnt / 36) * hc.height;
        targetRotY += ((sx / cnt) / 48 - 0.5) * 0.22;
      }
    }
    prevFrame = new Uint8ClampedArray(data);
  }

  function drawHandSkeleton(lm) {
    if (!lm) return;
    const links = [[0,1],[1,2],[2,3],[3,4],[0,5],[5,6],[6,7],[7,8],[5,9],[9,10],[10,11],[11,12],[9,13],[13,14],[14,15],[15,16],[13,17],[17,18],[18,19],[19,20],[0,17]];
    ctx.strokeStyle = fistArmed ? 'rgba(255,179,0,0.65)' : 'rgba(0,229,255,0.45)'; ctx.lineWidth = 2;
    ctx.beginPath();
    links.forEach(([a, b]) => { ctx.moveTo((1 - lm[a].x) * hc.width, lm[a].y * hc.height); ctx.lineTo((1 - lm[b].x) * hc.width, lm[b].y * hc.height); });
    ctx.stroke();
    ctx.fillStyle = '#ffb300';
    [4, 8, 12, 16, 20].forEach(i => { ctx.beginPath(); ctx.arc((1 - lm[i].x) * hc.width, lm[i].y * hc.height, 4.5, 0, Math.PI * 2); ctx.fill(); });
  }

  async function startHolo() {
    active = true; unlocked = false; fistArmed = false; spawnBurst = 0;
    posX = targetPosX = hc.width / 2; posY = targetPosY = hc.height / 2;
    hc.style.display = 'block';
    const b = document.getElementById('btnHolo'); if (b) { b.textContent = 'HOLO: ON'; b.classList.add('active'); }
    loadMediaPipe();
    try {
      camStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user', width: 320, height: 240 } });
      vid.srcObject = camStream; await vid.play();
    } catch {}
    requestAnimationFrame(loop);
  }

  function stopHolo() {
    active = false; hc.style.display = 'none'; latestLm = null;
    const b = document.getElementById('btnHolo'); if (b) { b.textContent = 'HOLODESK'; b.classList.remove('active'); }
    if (camStream) { camStream.getTracks().forEach(t => t.stop()); camStream = null; }
    prevFrame = null;
  }

  window.addEventListener('touchmove', e => {
    if (!active || !e.touches[0]) return;
    unlocked = true;
    targetPosX = e.touches[0].clientX; targetPosY = e.touches[0].clientY;
    targetRotY += 0.08; targetRotX = (e.touches[0].clientY / window.innerHeight - 0.5) * 1.4;
    if (e.touches.length >= 1 && e.touches.length <= 5) setMode(S.MODES[e.touches.length]);
  }, { passive: true });

  function loop(now) {
    if (!active) return;
    if (mpReady && hands && camStream && vid.readyState >= 2 && !mpBusy) {
      mpBusy = true; hands.send({ image: vid }).catch(() => { mpBusy = false; });
    } else if (!mpReady) { fallbackMotion(); if (!latestLm) unlocked = true; }

    if (!latestLm && mpReady) { targetPosX = hc.width / 2; targetPosY = hc.height / 2; }
    posX += (targetPosX - posX) * 0.22; posY += (targetPosY - posY) * 0.22;
    rotX += (targetRotX - rotX) * 0.15; rotY += (targetRotY - rotY) * 0.15 + (latestLm ? 0.005 : 0.015);
    scale += (targetScale - scale) * 0.14;
    spawnBurst *= 0.88;

    ctx.clearRect(0, 0, hc.width, hc.height);
    const R = Math.min(hc.width, hc.height) * 0.27 * scale * (1 + spawnBurst * 0.45);
    if (unlocked) {
      S.drawShape(ctx, mode, pts, rotX, rotY, posX, posY, R, now);
    } else {
      ctx.strokeStyle = fistArmed ? '#ffb300' : '#00e5ff'; ctx.lineWidth = 2.2;
      ctx.beginPath(); ctx.arc(posX, posY, 36 + Math.sin(now * 0.008) * 6, 0, Math.PI * 2); ctx.stroke();
    }
    drawHandSkeleton(latestLm);

    ctx.fillStyle = fistArmed ? '#ffb300' : '#00e5ff'; ctx.font = '600 11px Orbitron, monospace'; ctx.textAlign = 'center';
    const msg = unlocked ? (S.LABELS[mode] + ' // PINCH ZOOM') : (fistArmed ? 'ARMED! AB HAATH KHOLEIN' : 'MUTTHI BAND KAR KE KHOLEIN');
    ctx.fillText(msg, hc.width / 2, hc.height * 0.86);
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
    if (/^(holodesk on|activate holodesk|3d on)/i.test(l)) { startHolo(); return window.speak && window.speak('[warm] ہولوڈیسک آن ہے۔ مٹھی بند کر کے کھولیں۔', 'warm'); }
    if (/^(holodesk off|3d off)/i.test(l)) { stopHolo(); return window.speak && window.speak('[calm] ہولوڈیسک بند کر دیا ہے۔', 'calm'); }
    const hit = S.MODES.find(m => l.includes(m) || (m === 'swords' && l.includes('sword')));
    if (hit && /^(shape|mode|holo|show|swords|cube|dna|galaxy|reactor|sphere)/i.test(l)) {
      if (!active) startHolo(); unlocked = true; setMode(hit); return;
    }
    return prevRun(raw);
  };
})();

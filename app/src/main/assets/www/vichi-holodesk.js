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
  let camStream = null, unlocked = false, fistArmed = false, spawnBurst = 0, compactFrames = 0, openFrames = 0;

  const vid = document.createElement('video'); vid.playsInline = true; vid.muted = true;
  const mCan = document.createElement('canvas'); mCan.width = 64; mCan.height = 48;
  const mCtx = mCan.getContext('2d', { willReadFrequently: true });
  let prevFrame = null, lastTrackMs = 0, lastPinchDist = 0;

  function resize() { hc.width = window.innerWidth; hc.height = window.innerHeight; }
  window.addEventListener('resize', resize); resize();
  function setMode(m) { if (S.LABELS[m] && m !== mode) { mode = m; pts = S.makePoints(m); } }

  function trackFastHand(now) {
    if (!camStream || vid.readyState < 2 || now - lastTrackMs < 33) return;
    lastTrackMs = now;
    mCtx.drawImage(vid, 0, 0, 64, 48);
    const data = mCtx.getImageData(0, 0, 64, 48).data;
    let sx = 0, sy = 0, cnt = 0, minX = 64, maxX = 0, minY = 48, maxY = 0;
    for (let y = 0; y < 48; y++) {
      for (let x = 0; x < 64; x++) {
        const i = (y * 64 + x) * 4, r = data[i], g = data[i + 1], b = data[i + 2];
        const cb = 128 - 0.1687 * r - 0.3313 * g + 0.5 * b;
        const cr = 128 + 0.5 * r - 0.4187 * g - 0.0813 * b;
        const isSkin = r > 70 && g > 40 && b > 20 && cb >= 77 && cb <= 127 && cr >= 133 && cr <= 175;
        const moved = prevFrame ? (Math.abs(r - prevFrame[i]) + Math.abs(g - prevFrame[i + 1]) > 38) : false;
        if (isSkin && (moved || !prevFrame || cnt < 900)) {
          const mx = 63 - x;
          sx += mx; sy += y; cnt++;
          if (mx < minX) minX = mx; if (mx > maxX) maxX = mx;
          if (y < minY) minY = y; if (y > maxY) maxY = y;
        }
      }
    }
    prevFrame = new Uint8ClampedArray(data);
    if (cnt > 35 && cnt < 2200) {
      const nx = sx / cnt / 64, ny = sy / cnt / 48;
      targetPosX = nx * hc.width;
      targetPosY = ny * hc.height;
      targetRotY = (nx - 0.5) * 3.2;
      targetRotX = (ny - 0.5) * 2.2;
      const bw = Math.max(1, maxX - minX + 1), bh = Math.max(1, maxY - minY + 1);
      const fill = cnt / (bw * bh);
      const spread = Math.max(0.45, Math.min(2.0, (bw + bh) / 36));
      targetScale = spread;
      if (fill > 0.58 && bw < 22) {
        compactFrames++; openFrames = 0;
        if (compactFrames >= 4) { fistArmed = true; if (unlocked) setMode('reactor'); }
      } else if (fill < 0.48) {
        openFrames++; compactFrames = 0;
        if (openFrames >= 4 && fistArmed) {
          unlocked = true; fistArmed = false; spawnBurst = 1.35;
          const idx = Math.min(5, Math.max(1, Math.round((1 - fill) * 9)));
          setMode(S.MODES[idx]);
        }
      }
    }
  }

  async function startHolo() {
    active = true; window.__holoActive = true;
    unlocked = false; fistArmed = false; spawnBurst = 0;
    posX = targetPosX = hc.width / 2; posY = targetPosY = hc.height / 2;
    hc.style.display = 'block';
    const b = document.getElementById('btnHolo'); if (b) { b.textContent = 'HOLO: ON'; b.classList.add('active'); }
    try {
      camStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user', width: 160, height: 120 } });
      vid.srcObject = camStream; await vid.play();
    } catch {}
    requestAnimationFrame(loop);
  }

  function stopHolo() {
    active = false; window.__holoActive = false; hc.style.display = 'none';
    const b = document.getElementById('btnHolo'); if (b) { b.textContent = 'HOLODESK'; b.classList.remove('active'); }
    if (camStream) { camStream.getTracks().forEach(t => t.stop()); camStream = null; }
    prevFrame = null;
  }

  window.addEventListener('touchstart', e => {
    if (!active) return;
    if (e.touches.length === 2) lastPinchDist = Math.hypot(e.touches[0].clientX - e.touches[1].clientX, e.touches[0].clientY - e.touches[1].clientY);
    if (e.touches.length >= 1 && e.touches.length <= 5) { unlocked = true; setMode(S.MODES[e.touches.length]); }
  }, { passive: true });

  window.addEventListener('touchmove', e => {
    if (!active || !e.touches[0]) return;
    unlocked = true;
    if (e.touches.length === 2) {
      const d = Math.hypot(e.touches[0].clientX - e.touches[1].clientX, e.touches[0].clientY - e.touches[1].clientY);
      if (lastPinchDist > 0) targetScale = Math.max(0.45, Math.min(2.1, targetScale * (d / lastPinchDist)));
      lastPinchDist = d;
    } else {
      targetPosX = e.touches[0].clientX; targetPosY = e.touches[0].clientY;
      targetRotY += 0.09; targetRotX = (e.touches[0].clientY / window.innerHeight - 0.5) * 1.6;
    }
  }, { passive: true });

  function loop(now) {
    if (!active) return;
    trackFastHand(now);
    posX += (targetPosX - posX) * 0.22; posY += (targetPosY - posY) * 0.22;
    rotX += (targetRotX - rotX) * 0.16; rotY += (targetRotY - rotY) * 0.16 + 0.014;
    scale += (targetScale - scale) * 0.14; spawnBurst *= 0.88;

    ctx.clearRect(0, 0, hc.width, hc.height);
    const R = Math.min(hc.width, hc.height) * 0.27 * scale * (1 + spawnBurst * 0.45);
    if (unlocked) {
      S.drawShape(ctx, mode, pts, rotX, rotY, posX, posY, R, now);
    } else {
      ctx.strokeStyle = fistArmed ? '#ffb300' : '#00e5ff'; ctx.lineWidth = 2.5;
      ctx.beginPath(); ctx.arc(posX, posY, 34 + Math.sin(now * 0.008) * 6, 0, Math.PI * 2); ctx.stroke();
    }
    ctx.fillStyle = fistArmed ? '#ffb300' : '#00e5ff'; ctx.font = '600 11px Orbitron, monospace'; ctx.textAlign = 'center';
    const msg = unlocked ? (S.LABELS[mode] + ' // 60FPS') : (fistArmed ? 'ARMED! HAATH KHOLEIN YA TOUCH KAREIN' : 'MUTTHI BAND KAR KE KHOLEIN (YA TOUCH)');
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
    if (/^(holodesk on|activate holodesk|3d on)/i.test(l)) { startHolo(); return window.speak && window.speak('[warm] ہولوڈیسک آن ہے۔ مٹھی بند کر کے کھولیں یا اسکرین ٹچ کریں۔', 'warm'); }
    if (/^(holodesk off|3d off)/i.test(l)) { stopHolo(); return window.speak && window.speak('[calm] ہولوڈیسک بند کر دیا ہے۔', 'calm'); }
    const hit = S.MODES.find(m => l.includes(m) || (m === 'swords' && l.includes('sword')));
    if (hit && /^(shape|mode|holo|show|swords|cube|dna|galaxy|reactor|sphere)/i.test(l)) {
      if (!active) startHolo(); unlocked = true; setMode(hit); return;
    }
    return prevRun(raw);
  };
})();

(function () {
  const hc = document.createElement('canvas');
  hc.id = 'holoCanvas';
  hc.style.cssText = 'position:fixed;inset:0;width:100%;height:100%;z-index:2;pointer-events:none;display:none;';
  document.body.appendChild(hc);

  const ctx = hc.getContext('2d');
  let active = false, mode = 'sphere', rotY = 0, rotX = 0, burst = 0, camStream = null;
  const pts = Array.from({ length: 160 }, (_, i) => {
    const phi = Math.acos(1 - 2 * (i + 0.5) / 160), th = Math.PI * (1 + Math.sqrt(5)) * i;
    return { bx: Math.sin(phi) * Math.cos(th), by: Math.cos(phi), bz: Math.sin(phi) * Math.sin(th), c: i % 3 === 0 ? '#ffb300' : (i % 5 === 0 ? '#34d399' : '#00e5ff') };
  });

  const vid = document.createElement('video');
  vid.playsInline = true; vid.muted = true;
  const mCan = document.createElement('canvas'); mCan.width = 48; mCan.height = 36;
  const mCtx = mCan.getContext('2d', { willReadFrequently: true });
  let prevFrame = null;

  function resize() { hc.width = window.innerWidth; hc.height = window.innerHeight; }
  window.addEventListener('resize', resize); resize();

  async function startHolo() {
    active = true; hc.style.display = 'block';
    const b = document.getElementById('btnHolo'); if (b) { b.textContent = 'HOLO: ON'; b.classList.add('active'); }
    try {
      camStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user', width: 160, height: 120 } });
      vid.srcObject = camStream; await vid.play();
    } catch {}
    loop();
  }

  function stopHolo() {
    active = false; hc.style.display = 'none';
    const b = document.getElementById('btnHolo'); if (b) { b.textContent = 'HOLODESK'; b.classList.remove('active'); }
    if (camStream) { camStream.getTracks().forEach(t => t.stop()); camStream = null; }
    prevFrame = null;
  }

  window.addEventListener('touchmove', (e) => {
    if (!active || !e.touches[0]) return;
    rotY += 0.08; rotX = (e.touches[0].clientY / window.innerHeight - 0.5) * 1.4;
    if (e.touches.length >= 2) { mode = 'firework'; burst = 1.6; }
  }, { passive: true });

  function trackHandMotion() {
    if (!camStream || vid.readyState < 2) return;
    mCtx.drawImage(vid, 0, 0, 48, 36);
    const data = mCtx.getImageData(0, 0, 48, 36).data;
    if (prevFrame) {
      let sumX = 0, sumY = 0, cnt = 0;
      for (let y = 0; y < 36; y++) for (let x = 0; x < 48; x++) {
        const idx = (y * 48 + x) * 4;
        const diff = Math.abs(data[idx] - prevFrame[idx]) + Math.abs(data[idx + 1] - prevFrame[idx + 1]);
        if (diff > 45) { sumX += (48 - x); sumY += y; cnt++; }
      }
      if (cnt > 28) {
        const nx = (sumX / cnt) / 48 - 0.5, ny = (sumY / cnt) / 36 - 0.5;
        rotY += nx * 0.14; rotX += (ny - rotX) * 0.12;
        if (cnt > 380) { mode = 'firework'; burst = 1.8; }
        else if (cnt > 90 && mode === 'firework' && burst < 0.2) mode = 'vortex';
      }
    }
    prevFrame = new Uint8ClampedArray(data);
  }

  function loop() {
    if (!active) return;
    trackHandMotion();
    ctx.clearRect(0, 0, hc.width, hc.height);
    const cx = hc.width / 2, cy = hc.height / 2, R = Math.min(hc.width, hc.height) * 0.31 * (1 + burst);
    rotY += mode === 'vortex' ? 0.045 : 0.015;
    burst = Math.max(0, burst * 0.94);
    if (burst < 0.05 && mode === 'firework') mode = 'sphere';

    const cyc = Math.cos(rotY), sys = Math.sin(rotY), cxc = Math.cos(rotX), sxc = Math.sin(rotX);
    pts.forEach((p, i) => {
      let x = p.bx, y = p.by, z = p.bz;
      if (mode === 'vortex') { const a = i * 0.2 + rotY * 2; x = Math.cos(a) * (0.4 + (i % 10) * 0.07); z = Math.sin(a) * (0.4 + (i % 10) * 0.07); }
      const x1 = x * cyc - z * sys, z1 = x * sys + z * cyc;
      const y2 = y * cxc - z1 * sxc, z2 = y * sxc + z1 * cxc;
      const sc = 1.6 / (2.6 - z2);
      ctx.fillStyle = p.c; ctx.globalAlpha = Math.max(0.25, (z2 + 1.2) / 2.2);
      ctx.beginPath(); ctx.arc(cx + x1 * R * sc, cy + y2 * R * sc, Math.max(1.5, 3.2 * sc), 0, Math.PI * 2); ctx.fill();
    });
    ctx.globalAlpha = 1;
    requestAnimationFrame(loop);
  }

  const topCtrl = document.querySelector('.top-controls');
  if (topCtrl) {
    const b = document.createElement('button'); b.type = 'button'; b.className = 'hud-btn';
    b.id = 'btnHolo'; b.textContent = 'HOLODESK';
    b.onclick = () => active ? stopHolo() : startHolo();
    topCtrl.appendChild(b);
  }

  const prevRun = window.runCommand;
  window.runCommand = async function (raw) {
    const l = (raw || '').toLowerCase().trim();
    if (/^(holodesk on|activate holodesk|3d on)/i.test(l)) { startHolo(); return window.speak && window.speak('[warm] ہولو ڈیسک تھری ڈی موڈ آن کر دیا ہے۔', 'warm'); }
    if (/^(holodesk off|3d off)/i.test(l)) { stopHolo(); return window.speak && window.speak('[calm] ہولو ڈیسک بند کر دیا ہے۔', 'calm'); }
    if (/^(firework|burst)/i.test(l)) { if (!active) startHolo(); mode = 'firework'; burst = 1.8; return; }
    if (/^(vortex|sphere)/i.test(l)) { if (!active) startHolo(); mode = l.includes('vortex') ? 'vortex' : 'sphere'; return; }
    return prevRun(raw);
  };
})();

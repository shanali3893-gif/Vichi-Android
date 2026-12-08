(function () {
  const N = 220;
  const MODES = ['reactor', 'reactor_shield', 'sword1', 'swords', 'sphere'];
  const LABELS = {
    reactor:        '0 FINGERS // ARC REACTOR CHARGING',
    reactor_shield: 'BLAST SHIELD // ARC REACTOR SPHERE',
    sword1:         '1 FINGER // ANIME SWORD (CROSS & HORIZ SLASH)',
    swords:         '2 FINGERS // FLYING MINI SWORDS',
    sphere:         '3 FINGERS // HOLO SPHERE'
  };

  function makePoints(mode) {
    const pts = [];
    for (let i = 0; i < N; i++) {
      const f = i / N, c = i % 4 === 0 ? '#ffb300' : (i % 7 === 0 ? '#34d399' : '#00e5ff');
      let x = 0, y = 0, z = 0;
      if (mode === 'reactor' || mode === 'reactor_shield') {
        const ring = i % 3, a = f * Math.PI * 2 * (ring + 1), rad = ring === 0 ? 0.28 : (ring === 1 ? 0.56 : 0.88);
        x = Math.cos(a) * rad; y = Math.sin(a) * rad; z = (ring - 1) * 0.14;
      } else {
        const phi = Math.acos(1 - 2 * (i + 0.5) / N), th = Math.PI * (1 + Math.sqrt(5)) * i;
        x = Math.sin(phi) * Math.cos(th); y = Math.cos(phi); z = Math.sin(phi) * Math.sin(th);
      }
      pts.push({ x, y, z, c, i });
    }
    return pts;
  }

  function proj(x, y, z, cyc, sys, cxc, sxc, cx, cy, R) {
    const x1 = x * cyc - z * sys, z1 = x * sys + z * cyc;
    const y2 = y * cxc - z1 * sxc, z2 = y * sxc + z1 * cxc;
    const sc = 1.65 / (2.7 - z2);
    return { sx: cx + x1 * R * sc, sy: cy + y2 * R * sc, sc, z2 };
  }

  function drawAnimeSword(ctx, cx, cy, R, now, slashes) {
    const fy = cy + Math.sin(now * 0.0042) * 9, tilt = Math.sin(now * 0.0022) * 0.08;
    ctx.save(); ctx.translate(cx, fy); ctx.rotate(tilt);
    const L = R * 1.18;
    ctx.shadowBlur = 18; ctx.shadowColor = '#00e5ff';
    ctx.fillStyle = '#e6fbff';
    ctx.beginPath(); ctx.moveTo(0, -L * 0.80); ctx.lineTo(L * 0.08, L * 0.25); ctx.lineTo(-L * 0.08, L * 0.25); ctx.closePath(); ctx.fill();
    ctx.strokeStyle = '#00e5ff'; ctx.lineWidth = 2.2; ctx.stroke();
    ctx.fillStyle = '#ffb300'; ctx.fillRect(-L * 0.23, L * 0.24, L * 0.46, L * 0.06);
    ctx.fillStyle = '#38bdf8'; ctx.fillRect(-L * 0.04, L * 0.30, L * 0.08, L * 0.23);
    for (let s = 0; s < 6; s++) {
      const a = now * 0.004 + s * 1.05, rx = Math.cos(a) * L * 0.28, ry = -L * 0.25 + Math.sin(a * 1.7) * L * 0.35;
      ctx.fillStyle = s % 2 ? '#ffb300' : '#00e5ff'; ctx.beginPath(); ctx.arc(rx, ry, 2.2, 0, Math.PI * 2); ctx.fill();
    }
    ctx.restore();
    slashes.forEach(sl => {
      ctx.save(); ctx.globalAlpha = sl.life; ctx.strokeStyle = '#ecfcff'; ctx.shadowBlur = 24; ctx.shadowColor = '#00e5ff';
      ctx.lineWidth = 6.5 * sl.life + 1;
      const d = R * 1.55 * (1.22 - sl.life * 0.3);
      ctx.beginPath();
      if (sl.type === 'cross') {
        ctx.moveTo(cx - d, cy - d); ctx.lineTo(cx + d, cy + d);
        ctx.moveTo(cx + d, cy - d); ctx.lineTo(cx - d, cy + d);
      } else {
        ctx.moveTo(cx - d * 1.25, cy); ctx.quadraticCurveTo(cx, cy - 28 * sl.life, cx + d * 1.25, cy);
      }
      ctx.stroke(); ctx.restore();
    });
  }

  function drawSphereShield(ctx, cx, cy, R, now) {
    ctx.save();
    const sr = R * (1.28 + Math.sin(now * 0.006) * 0.035);
    const g = ctx.createRadialGradient(cx, cy, sr * 0.5, cx, cy, sr);
    g.addColorStop(0, 'rgba(0,229,255,0.03)'); g.addColorStop(0.85, 'rgba(0,229,255,0.20)'); g.addColorStop(1, 'rgba(224,251,255,0.55)');
    ctx.fillStyle = g; ctx.beginPath(); ctx.arc(cx, cy, sr, 0, Math.PI * 2); ctx.fill();
    ctx.strokeStyle = '#00e5ff'; ctx.lineWidth = 2.1; ctx.beginPath(); ctx.arc(cx, cy, sr, 0, Math.PI * 2); ctx.stroke();
    for (let i = 0; i < 3; i++) {
      ctx.save(); ctx.translate(cx, cy); ctx.rotate(now * 0.0018 * (i % 2 ? -1 : 1) + i * 1.05);
      ctx.strokeStyle = i === 1 ? 'rgba(255,179,0,0.6)' : 'rgba(0,229,255,0.65)'; ctx.lineWidth = 1.4;
      ctx.beginPath(); ctx.ellipse(0, 0, sr * 0.96, sr * (0.28 + i * 0.18), 0, 0, Math.PI * 2); ctx.stroke();
      ctx.restore();
    }
    ctx.restore();
  }

  function drawShape(ctx, mode, pts, rotX, rotY, cx, cy, R, now, extra) {
    if (mode === 'sword1') { drawAnimeSword(ctx, cx, cy, R, now, extra.slashes || []); return; }
    const effR = mode === 'sphere' ? R * (extra.grow || 1) : R;
    const cyc = Math.cos(rotY), sys = Math.sin(rotY), cxc = Math.cos(rotX), sxc = Math.sin(rotX);
    const lim = mode === 'swords' ? 48 : pts.length;
    for (let k = 0; k < lim; k++) {
      const p = pts[k]; let px = p.x, py = p.y, pz = p.z;
      if (mode === 'swords') {
        const a = (k / 48) * Math.PI * 2 + now * 0.0024;
        const rad = 0.54 + (k % 3) * 0.22 + Math.sin(now * 0.0055 + k) * 0.24;
        px = Math.cos(a) * rad; pz = Math.sin(a) * rad + Math.cos(now * 0.004 + k) * 0.18; py = Math.sin(a * 2 + k + now * 0.003) * 0.30;
      } else if (mode === 'sphere') {
        const pulse = 1 + Math.sin(now * 0.0045 + k * 0.25) * 0.05;
        px *= pulse; py *= pulse; pz *= pulse;
      }
      const o = proj(px, py, pz, cyc, sys, cxc, sxc, cx, cy, effR);
      ctx.globalAlpha = Math.max(0.26, Math.min(1, (o.z2 + 1.25) / 2.2));
      if (mode === 'swords') {
        ctx.save(); ctx.translate(o.sx, o.sy); ctx.rotate(Math.atan2(o.sy - cy, o.sx - cx) + Math.PI / 2);
        const sz = Math.max(8, 16 * o.sc); ctx.strokeStyle = p.c; ctx.lineWidth = 2; ctx.beginPath();
        ctx.moveTo(0, -sz); ctx.lineTo(0, sz * 0.5); ctx.moveTo(-sz * 0.28, sz * 0.2); ctx.lineTo(sz * 0.28, sz * 0.2); ctx.stroke();
        ctx.restore();
      } else {
        ctx.fillStyle = p.c; ctx.beginPath(); ctx.arc(o.sx, o.sy, Math.max(1.6, 3.3 * o.sc), 0, Math.PI * 2); ctx.fill();
      }
    }
    if (mode === 'reactor' && extra.charge > 0.04) {
      const g = ctx.createRadialGradient(cx, cy, 2, cx, cy, effR * 0.46 * extra.charge);
      g.addColorStop(0, '#ffffff'); g.addColorStop(0.5, '#00e5ff'); g.addColorStop(1, 'rgba(0,229,255,0)');
      ctx.globalAlpha = 0.92; ctx.fillStyle = g; ctx.beginPath(); ctx.arc(cx, cy, effR * 0.46 * extra.charge, 0, Math.PI * 2); ctx.fill();
    }
    if (mode === 'reactor_shield') drawSphereShield(ctx, cx, cy, effR, now);
    ctx.globalAlpha = 1;
  }

  window.VichiHoloShapes = { MODES, LABELS, makePoints, drawShape };
})();

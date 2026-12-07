(function () {
  const N = 220;
  const MODES = ['reactor', 'sword1', 'swords', 'mandala', 'cube', 'sphere'];
  const LABELS = {
    reactor: '0 FINGERS // ARC REACTOR CHARGING',
    sword1:  '1 FINGER  // ANIME SWORD (SLASH READY)',
    spirit:  '1 FINGER  // SPIRIT ENERGY BALL',
    swords:  '2 FINGERS // FLYING SWORDS SWARM',
    mandala: '3 FINGERS // CYBER MANDALA SHIELD',
    cube:    '4 FINGERS // 3D CAD CUBE',
    sphere:  '5 FINGERS // HOLO SPHERE'
  };

  function makePoints(mode) {
    const pts = [];
    for (let i = 0; i < N; i++) {
      const f = i / N, c = i % 4 === 0 ? '#ffb300' : (i % 7 === 0 ? '#34d399' : '#00e5ff');
      let x = 0, y = 0, z = 0;
      if (mode === 'reactor') {
        const ring = i % 3, a = f * Math.PI * 2 * (ring + 1), rad = ring === 0 ? 0.30 : (ring === 1 ? 0.60 : 0.92);
        x = Math.cos(a) * rad; y = Math.sin(a) * rad; z = (ring - 1) * 0.14;
      } else if (mode === 'cube') {
        const face = i % 6, u = ((i * 37) % 100) / 50 - 1, v = ((i * 73) % 100) / 50 - 1, s = 0.66;
        if (face === 0) { x = s; y = u * s; z = v * s; } else if (face === 1) { x = -s; y = u * s; z = v * s; }
        else if (face === 2) { y = s; x = u * s; z = v * s; } else if (face === 3) { y = -s; x = u * s; z = v * s; }
        else if (face === 4) { z = s; x = u * s; y = v * s; } else { z = -s; x = u * s; y = v * s; }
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
    const fy = cy + Math.sin(now * 0.0035) * 9, tilt = Math.sin(now * 0.002) * 0.08;
    ctx.save(); ctx.translate(cx, fy); ctx.rotate(tilt);
    const L = R * 1.15;
    ctx.shadowBlur = 18; ctx.shadowColor = '#00e5ff';
    ctx.fillStyle = '#dff8ff';
    ctx.beginPath(); ctx.moveTo(0, -L * 0.78); ctx.lineTo(L * 0.08, L * 0.25); ctx.lineTo(-L * 0.08, L * 0.25); ctx.closePath(); ctx.fill();
    ctx.strokeStyle = '#00e5ff'; ctx.lineWidth = 2.2; ctx.stroke();
    ctx.fillStyle = '#ffb300'; ctx.fillRect(-L * 0.22, L * 0.24, L * 0.44, L * 0.06);
    ctx.fillStyle = '#38bdf8'; ctx.fillRect(-L * 0.04, L * 0.30, L * 0.08, L * 0.22);
    ctx.restore();
    slashes.forEach(sl => {
      ctx.save(); ctx.globalAlpha = sl.life; ctx.strokeStyle = '#e0fbff'; ctx.shadowBlur = 22; ctx.shadowColor = '#00e5ff';
      ctx.lineWidth = 6 * sl.life + 1;
      const d = R * 1.45 * (1.2 - sl.life * 0.3);
      ctx.beginPath();
      if (sl.type === 'cross') {
        ctx.moveTo(cx - d, cy - d); ctx.lineTo(cx + d, cy + d);
        ctx.moveTo(cx + d, cy - d); ctx.lineTo(cx - d, cy + d);
      } else {
        ctx.moveTo(cx, cy - d * 1.2); ctx.quadraticCurveTo(cx + 26, cy, cx, cy + d * 1.2);
      }
      ctx.stroke(); ctx.restore();
    });
  }

  function drawSpiritBall(ctx, cx, cy, R, now, charge) {
    const spin = now * 0.006, ballY = cy - R * 0.55;
    ctx.save();
    for (let i = 0; i < 65; i++) {
      const t = ((i / 65) + now * 0.0007) % 1;
      const a = t * Math.PI * 10 + spin, rad = (1 - t * 0.68) * R * 0.72;
      const px = cx + Math.cos(a) * rad, py = cy + R * 0.55 - t * R * 1.1;
      ctx.fillStyle = i % 3 === 0 ? '#ffffff' : '#00e5ff'; ctx.globalAlpha = 0.35 + t * 0.65;
      ctx.beginPath(); ctx.arc(px, py, 2.2 + t * 2, 0, Math.PI * 2); ctx.fill();
    }
    const br = R * (0.28 + 0.14 * charge + Math.sin(now * 0.01) * 0.03);
    const g = ctx.createRadialGradient(cx, ballY, 2, cx, ballY, br * 1.5);
    g.addColorStop(0, '#ffffff'); g.addColorStop(0.45, '#00e5ff'); g.addColorStop(1, 'rgba(0,136,255,0)');
    ctx.globalAlpha = 0.95; ctx.fillStyle = g;
    ctx.beginPath(); ctx.arc(cx, ballY, br * 1.5, 0, Math.PI * 2); ctx.fill();
    ctx.restore();
  }

  function drawMandala(ctx, cx, cy, R, now) {
    ctx.save(); ctx.translate(cx, cy);
    [0.95, 0.68, 0.40].forEach((rr, idx) => {
      ctx.save(); ctx.rotate(now * (idx % 2 === 0 ? 0.0022 : -0.003));
      ctx.strokeStyle = idx === 1 ? '#ffb300' : '#00e5ff'; ctx.lineWidth = 2;
      ctx.beginPath(); ctx.arc(0, 0, R * rr, 0, Math.PI * 2); ctx.stroke();
      const sides = 6 + idx * 2;
      ctx.beginPath();
      for (let i = 0; i <= sides; i++) {
        const a = (i / sides) * Math.PI * 2, px = Math.cos(a) * R * rr, py = Math.sin(a) * R * rr;
        if (i === 0) ctx.moveTo(px, py); else ctx.lineTo(px, py);
      }
      ctx.stroke(); ctx.restore();
    });
    ctx.restore();
  }

  function drawShape(ctx, mode, pts, rotX, rotY, cx, cy, R, now, extra) {
    if (mode === 'sword1') { drawAnimeSword(ctx, cx, cy, R, now, extra.slashes || []); return; }
    if (mode === 'spirit') { drawSpiritBall(ctx, cx, cy, R, now, extra.charge || 0.8); return; }
    if (mode === 'mandala') { drawMandala(ctx, cx, cy, R, now); return; }

    const cyc = Math.cos(rotY), sys = Math.sin(rotY), cxc = Math.cos(rotX), sxc = Math.sin(rotX);
    if (mode === 'cube') {
      const s = 0.66, corners = [[-s,-s,-s],[s,-s,-s],[s,s,-s],[-s,s,-s],[-s,-s,s],[s,-s,s],[s,s,s],[-s,s,s]];
      const p = corners.map(v => proj(v[0], v[1], v[2], cyc, sys, cxc, sxc, cx, cy, R));
      ctx.strokeStyle = '#00e5ff'; ctx.lineWidth = 1.8; ctx.globalAlpha = 0.75; ctx.beginPath();
      [[0,1],[1,2],[2,3],[3,0],[4,5],[5,6],[6,7],[7,4],[0,4],[1,5],[2,6],[3,7]].forEach(([a,b]) => { ctx.moveTo(p[a].sx, p[a].sy); ctx.lineTo(p[b].sx, p[b].sy); });
      ctx.stroke();
    }
    const lim = mode === 'swords' ? 48 : pts.length;
    for (let k = 0; k < lim; k++) {
      const p = pts[k]; let px = p.x, py = p.y, pz = p.z;
      if (mode === 'swords') {
        const a = (k / 48) * Math.PI * 2 + now * 0.0022;
        const rad = 0.52 + (k % 3) * 0.22 + Math.sin(now * 0.005 + k) * 0.20;
        px = Math.cos(a) * rad; pz = Math.sin(a) * rad; py = Math.sin(a * 2 + k + now * 0.003) * 0.30;
      }
      const o = proj(px, py, pz, cyc, sys, cxc, sxc, cx, cy, R);
      ctx.globalAlpha = Math.max(0.25, Math.min(1, (o.z2 + 1.25) / 2.2));
      if (mode === 'swords') {
        ctx.save(); ctx.translate(o.sx, o.sy); ctx.rotate(Math.atan2(o.sy - cy, o.sx - cx) + Math.PI / 2);
        const sz = Math.max(8, 16 * o.sc); ctx.strokeStyle = p.c; ctx.lineWidth = 2; ctx.beginPath();
        ctx.moveTo(0, -sz); ctx.lineTo(0, sz * 0.5); ctx.moveTo(-sz * 0.28, sz * 0.2); ctx.lineTo(sz * 0.28, sz * 0.2); ctx.stroke();
        ctx.restore();
      } else {
        ctx.fillStyle = p.c; ctx.beginPath(); ctx.arc(o.sx, o.sy, Math.max(1.5, 3.2 * o.sc), 0, Math.PI * 2); ctx.fill();
      }
    }
    if (mode === 'reactor' && extra.charge > 0.05) {
      const g = ctx.createRadialGradient(cx, cy, 2, cx, cy, R * 0.42 * extra.charge);
      g.addColorStop(0, '#ffffff'); g.addColorStop(0.5, '#00e5ff'); g.addColorStop(1, 'rgba(0,229,255,0)');
      ctx.globalAlpha = 0.9; ctx.fillStyle = g; ctx.beginPath(); ctx.arc(cx, cy, R * 0.42 * extra.charge, 0, Math.PI * 2); ctx.fill();
    }
    ctx.globalAlpha = 1;
  }

  window.VichiHoloShapes = { MODES, LABELS, makePoints, drawShape };
})();

(function () {
  const N = 260;
  const MODES = ['reactor', 'swords', 'dna', 'galaxy', 'cube', 'sphere'];
  const LABELS = {
    reactor: '0 FINGERS // ARC REACTOR',
    swords:  '1 FINGER  // FLYING SWORDS',
    dna:     '2 FINGERS // DNA HELIX',
    galaxy:  '3 FINGERS // SPIRAL GALAXY',
    cube:    '4 FINGERS // 3D CAD CUBE',
    sphere:  '5 FINGERS // HOLO SPHERE'
  };

  function makePoints(mode) {
    const pts = [];
    for (let i = 0; i < N; i++) {
      const f = i / N;
      const c = i % 4 === 0 ? '#ffb300' : (i % 7 === 0 ? '#34d399' : '#00e5ff');
      let x = 0, y = 0, z = 0;
      if (mode === 'reactor') {
        const ring = i % 3, a = f * Math.PI * 2 * (ring + 1);
        const rad = ring === 0 ? 0.32 : (ring === 1 ? 0.62 : 0.92);
        x = Math.cos(a) * rad; y = Math.sin(a) * rad; z = (ring - 1) * 0.14;
      } else if (mode === 'swords') {
        const idx = i % 48, a = (idx / 48) * Math.PI * 2;
        const rad = 0.55 + (idx % 3) * 0.22;
        x = Math.cos(a) * rad; y = ((idx % 5) - 2) * 0.18; z = Math.sin(a) * rad;
      } else if (mode === 'dna') {
        const strand = i % 2 === 0 ? 1 : -1;
        const t = (f - 0.5) * 3.6, a = t * 3.4 + (strand < 0 ? Math.PI : 0);
        x = Math.cos(a) * 0.52; y = t * 0.52; z = Math.sin(a) * 0.52;
      } else if (mode === 'galaxy') {
        const arm = i % 3, r = Math.sqrt(f) * 1.05;
        const a = r * 4.5 + (arm * Math.PI * 2) / 3;
        x = Math.cos(a) * r; y = (Math.random() - 0.5) * 0.14 * (1.1 - r); z = Math.sin(a) * r;
      } else if (mode === 'cube') {
        const face = i % 6, u = ((i * 37) % 100) / 50 - 1, v = ((i * 73) % 100) / 50 - 1, s = 0.68;
        if (face === 0) { x = s; y = u * s; z = v * s; }
        else if (face === 1) { x = -s; y = u * s; z = v * s; }
        else if (face === 2) { y = s; x = u * s; z = v * s; }
        else if (face === 3) { y = -s; x = u * s; z = v * s; }
        else if (face === 4) { z = s; x = u * s; y = v * s; }
        else { z = -s; x = u * s; y = v * s; }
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

  function drawShape(ctx, mode, pts, rotX, rotY, cx, cy, R, now) {
    const cyc = Math.cos(rotY), sys = Math.sin(rotY), cxc = Math.cos(rotX), sxc = Math.sin(rotX);
    if (mode === 'cube') {
      const s = 0.68, corners = [[-s,-s,-s],[s,-s,-s],[s,s,-s],[-s,s,-s],[-s,-s,s],[s,-s,s],[s,s,s],[-s,s,s]];
      const p = corners.map(v => proj(v[0], v[1], v[2], cyc, sys, cxc, sxc, cx, cy, R));
      const edges = [[0,1],[1,2],[2,3],[3,0],[4,5],[5,6],[6,7],[7,4],[0,4],[1,5],[2,6],[3,7]];
      ctx.strokeStyle = '#00e5ff'; ctx.lineWidth = 1.8; ctx.globalAlpha = 0.72;
      ctx.beginPath();
      edges.forEach(([a, b]) => { ctx.moveTo(p[a].sx, p[a].sy); ctx.lineTo(p[b].sx, p[b].sy); });
      ctx.stroke();
    }
    const lim = mode === 'swords' ? 48 : pts.length;
    for (let k = 0; k < lim; k++) {
      const p = pts[k];
      let px = p.x, py = p.y, pz = p.z;
      if (mode === 'swords') {
        const a = (k / 48) * Math.PI * 2 + now * 0.0016;
        const rad = 0.56 + (k % 3) * 0.22;
        px = Math.cos(a) * rad; pz = Math.sin(a) * rad; py = Math.sin(a * 2 + k) * 0.28;
      }
      const o = proj(px, py, pz, cyc, sys, cxc, sxc, cx, cy, R);
      ctx.globalAlpha = Math.max(0.25, Math.min(1, (o.z2 + 1.25) / 2.2));
      if (mode === 'swords') {
        ctx.save(); ctx.translate(o.sx, o.sy);
        ctx.rotate(Math.atan2(o.sy - cy, o.sx - cx) + Math.PI / 2);
        const sz = Math.max(8, 16 * o.sc);
        ctx.strokeStyle = p.c; ctx.lineWidth = 2;
        ctx.beginPath(); ctx.moveTo(0, -sz); ctx.lineTo(0, sz * 0.5);
        ctx.moveTo(-sz * 0.28, sz * 0.2); ctx.lineTo(sz * 0.28, sz * 0.2); ctx.stroke();
        ctx.restore();
      } else {
        ctx.fillStyle = p.c;
        ctx.beginPath(); ctx.arc(o.sx, o.sy, Math.max(1.5, 3.3 * o.sc), 0, Math.PI * 2); ctx.fill();
      }
    }
    ctx.globalAlpha = 1;
  }

  window.VichiHoloShapes = { MODES, LABELS, makePoints, drawShape };
})();

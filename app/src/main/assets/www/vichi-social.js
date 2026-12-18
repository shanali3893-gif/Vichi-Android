(function () {
  if (!window.VichiNative) return;
  const N = window.VichiNative, KEY = 'vichi_social_brain_v1';
  const say = (t, e = 'calm') => window.speak && window.speak(t, e);
  const log = (t, ty = 'vichi') => window.logTerminal && window.logTerminal(t, ty);

  const loadS = () => { try { return JSON.parse(localStorage.getItem(KEY) || '{"platforms":{},"topics":[]}'); } catch { return { platforms: {}, topics: [] }; } };
  const saveS = (d) => { d.topics = (d.topics || []).slice(-30); localStorage.setItem(KEY, JSON.stringify(d)); };
  function cfgJson() {
    let c = {}, p = {};
    try { c = JSON.parse(localStorage.getItem('vichi_config_v1') || '{}'); } catch {}
    try { p = JSON.parse(localStorage.getItem('vichi_pro_cfg_v1') || '{}'); } catch {}
    return JSON.stringify(Object.assign({}, c, p));
  }

  function learnSocial(cmd) {
    const d = loadS(), m = cmd.match(/(instagram|insta|tiktok|facebook|fb|twitter|x\b|telegram|reddit|threads|linkedin|snapchat|pinterest)/i);
    if (m) { const p = m[1].toLowerCase(); d.platforms[p] = (d.platforms[p] || 0) + 1; }
    d.topics.push({ q: cmd.slice(0, 80), ts: Date.now() }); saveS(d);
  }

  const prev = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();
    const isSocial = /(instagram|insta|tiktok|facebook|\bfb\b|twitter|\bx par\b|telegram|reddit app|threads|linkedin|snapchat|pinterest|social\s*(notification|feed|stats|brain))/i.test(l) ||
      (/\b(follow|bookmark|like|comment|reply|inbox|mentions)\b/i.test(l) && !/(youtube|\byt\b|whatsapp|cloudstream)/i.test(l));

    if (/^social\s*(stats|brain|history|skills)$/i.test(l)) {
      const d = loadS();
      const top = Object.entries(d.platforms).sort((a, b) => b[1] - a[1]).map(x => `${x[0]}(${x[1]})`).join(', ') || 'None yet';
      log(`Social Self-Learning Stats | Top Platforms: ${top} | Learned Commands: ${d.topics.length}`, 'vichi');
      return say('[warm] سوشل ایجنٹ کے اعداد و شمار اسکرین پر دکھا دیے ہیں۔', 'warm');
    }

    if (isSocial) {
      log('> ' + cmd, 'user'); learnSocial(cmd);
      const res = JSON.parse(N.startAgent(cmd, cfgJson()));
      if (!res.ok) { log(res.message || 'Accessibility ON karein.', 'warn'); say('[serious] پہلے ایکسیسیبلٹی آن کریں۔', 'serious'); }
      return;
    }
    return prev(raw);
  };
})();

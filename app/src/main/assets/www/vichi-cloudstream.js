(function () {
  if (!window.VichiNative) return;
  const N = window.VichiNative;
  const say = (t, e = 'calm') => window.speak && window.speak(t, e);
  const log = (t, ty = 'vichi') => window.logTerminal && window.logTerminal(t, ty);
  let pendingTitle = null;

  function cfgJson() {
    let c = {}, p = {};
    try { c = JSON.parse(localStorage.getItem('vichi_config_v1') || '{}'); } catch {}
    try { p = JSON.parse(localStorage.getItem('vichi_pro_cfg_v1') || '{}'); } catch {}
    return JSON.stringify(Object.assign({}, c, p));
  }

  function startStreamAgent(goal) {
    const res = JSON.parse(N.startAgent(goal, cfgJson()));
    if (!res.ok) { log(res.message || 'Accessibility ON karein.', 'warn'); say('[serious] پہلے ایکسیسیبلٹی آن کریں۔', 'serious'); }
  }

  const prev = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();

    if (pendingTitle) {
      const title = pendingTitle; pendingTitle = null;
      if (/^(cancel|chhoro|nahi|mat|نہیں)/i.test(l)) { return say('[calm] ٹھیک ہے، منسوخ کر دیا۔', 'calm'); }
      log('> ' + cmd, 'user');
      return startStreamAgent(`CloudStream par ${title} — ${cmd}`);
    }

    if (/(cloud\s*stream|cloudstream|next\s*episode|agla\s*episode)/i.test(l)) {
      log('> ' + cmd, 'user');
      const isNav = /(download|watching|plan to watch|completed|favorites|library|extension|repo|subtitle|next\s*episode|agla\s*episode|search)/i.test(l);
      const hasDetail = /(season|episode|ep\b|movie|film|jisme|jis\s*mein|scene|yaad|wala|wali|grimoire|fight|ending|part)/i.test(l);
      if (!isNav && !hasDetail && /(play|lagao|chalao|dekhna|watch)/i.test(l) && !/^(cloud\s*stream|cloudstream)\s*(kholo|open|on)?$/i.test(l)) {
        const cleanTitle = cmd.replace(/\b(cloud\s*stream|cloudstream|par|pe|mein|me|play|lagao|chalao|dekhna|hai|karo|kro)\b/gi, ' ').replace(/\s+/g, ' ').trim();
        if (cleanTitle) {
          pendingTitle = cleanTitle;
          log(`"${cleanTitle}" ke liye Season/Episode ya last yaad scene batayein (ya "movie hai" bolein).`, 'vichi');
          return say(`[curious] ${cleanTitle} مووی ہے یا سیریز؟ اگر ایپیسوڈ یاد نہیں تو آخری سین بتا دیں، میں خود ڈھونڈ لوں گا۔`, 'curious');
        }
      }
      return startStreamAgent(cmd);
    }
    return prev(raw);
  };
})();

(function () {
  const REALISTIC_5 = [
    'slow handheld camera movement with subtle natural hand shake',
    'visible skin pores, natural skin texture, and subtle imperfections',
    'natural weight shifting, realistic body movement, and physically accurate clothing motion',
    'subtle eye crinkle, slight cheek movement, and a natural soft smile',
    '35mm anamorphic lens, natural depth of field, subtle lens distortion, and realistic focus transition'
  ].join(', ');

  const ANIME_5 = [
    'cinematic keyframe animation with smooth 24fps motion arcs',
    'consistent character linework and expressive anime eye highlights',
    'fluid cloth, hair, and cape secondary physics motion',
    'dynamic sakuga lighting, volumetric rim glow, and atmospheric particles',
    'virtual 35mm anime camera tracking with shallow depth-of-field rack focus'
  ].join(', ');

  function isAnimated(txt) {
    return /\b(animat\w*|anime|cartoon|3d|pixar|ghibli|manga|chibi|illustrated|cgi|stylized)\b/i.test(txt);
  }

  function enhance(raw, forceMode = '') {
    const clean = String(raw || '').trim();
    if (!clean || /\braw\s*prompt\b/i.test(clean)) return clean;
    const anim = forceMode ? forceMode === 'animated' : isAnimated(clean);
    const pack = anim ? ANIME_5 : REALISTIC_5;
    if (clean.includes('35mm anamorphic') || clean.includes('sakuga lighting')) return clean;
    return `${clean}, ${pack}`;
  }

  window.VichiPromptPro = { REALISTIC_5, ANIME_5, enhance, isAnimated };

  const prev = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();
    if (/(video|animated|anime|realistic|image|cinematic)\s*prompt\s*(banao|create|likho|do|generate)/i.test(l)) {
      window.logTerminal?.('> ' + cmd, 'user');
      const idea = cmd.replace(/\b(video|animated|anime|realistic|image|cinematic|prompt|banao|create|likho|do|generate|ka|ke|ki|ek|for)\b/gi, ' ').replace(/\s+/g, ' ').trim() || 'cinematic street scene';
      const mode = isAnimated(l) ? 'animated' : 'realistic';
      const out = enhance(idea, mode);
      try { navigator.clipboard?.writeText(out); } catch {}
      window.logTerminal?.(`[${mode.toUpperCase()} PRO PROMPT — Copied]:\n${out}`, 'vichi');
      return window.speak?.('[warm] پرو پرامپٹ تیار کر کے اسکرین پر دکھا دیا ہے اور کلپ بورڈ میں کاپی کر دیا ہے۔', 'warm');
    }
    return prev(raw);
  };
})();

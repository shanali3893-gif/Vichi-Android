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

  function detectMedium(l) {
    if (/\b(video|reel|shot\s*list|b-roll)\b/i.test(l)) return 'VIDEO';
    if (/\b(music|audio|song|bpm|loop|lyria)\b/i.test(l)) return 'AUDIO';
    if (/\b(voice|tts|dub|narration|voiceover)\b/i.test(l)) return 'VOICE';
    if (/\b(edit\s*plan|post\s*plan|rough\s*cut|edl)\b/i.test(l)) return 'EDIT';
    return 'IMAGE';
  }

  function validateLocal(medium, prompt) {
    const issues = [];
    const l = String(prompt || '').toLowerCase();
    const words = String(prompt || '').trim().split(/\s+/).filter(Boolean).length;
    if (/\b(no\s+blur|no\s+text|without\s+\w+|don't)\b/i.test(l) && !/\b(sharp|crisp|clean|focused)\b/i.test(l)) issues.push('#2 Negation-only wording: add positive framing.');
    if ((medium === 'IMAGE' || medium === 'VIDEO') && !/\b(\d+mm|lens|wide|medium|close-up|golden|softbox|rim|neon|grain|texture|tracking|handheld|pan|tilt)\b/i.test(l)) issues.push('#3 Add shot size, lens/move, light & texture.');
    if (medium === 'VIDEO' && /\b(text\s+overlay|subtitle|caption|title\s+card)\b/i.test(l)) issues.push('#8 Render on-screen text in post.');
    if ((medium === 'IMAGE' || medium === 'VIDEO') && words > 95) issues.push('#12 Trim core idea to 70-80 words.');
    return { ok: !issues.length, score: Math.max(1, 10 - issues.length), passed: 12 - issues.length, issues, autoFixed: prompt };
  }

  function buildPackage(medium, idea, ratio = '9:16', duration = '8s', kitName = '') {
    if (window.VichiNative && VichiNative.buildMediaPackage) {
      try { return JSON.parse(VichiNative.buildMediaPackage(medium, idea, ratio, duration, kitName)); } catch {}
    }
    const base = enhance(idea, isAnimated(idea) ? 'animated' : 'realistic');
    return { medium, primaryModel: medium === 'IMAGE' ? 'gemini-nano-banana-3' : 'gemini-4-live', fallbackModel: 'gemini-3.5-flash-lite', variants: { safe: base, bold: base + ', dramatic rim light', experimental: base + ', stylized lens' }, negative: 'blurry, extra fingers, watermark', validator: validateLocal(medium, base) };
  }

  window.VichiPromptPro = { REALISTIC_5, ANIME_5, enhance, isAnimated, detectMedium, validateLocal, buildPackage };

  const prev = window.runCommand;
  window.runCommand = async function (raw) {
    const cmd = (raw || '').trim(), l = cmd.toLowerCase();
    const log = (m, t = 'vichi') => window.logTerminal?.(m, t);
    const say = (u, e = 'warm') => window.speak?.(u, e);

    if (/(?:character\s*card|consistency\s*kit)\s*(?:save|add)/i.test(l) && window.VichiNative?.saveConsistencyKit) {
      log('> ' + cmd, 'user');
      const body = cmd.replace(/.*?(?:save|add)\s*(?:karo|kro)?\s*/i, '').trim();
      const [nm, ...rest] = body.split(':');
      const name = (nm || 'hero').trim(), locked = rest.join(':').trim() || body;
      VichiNative.saveConsistencyKit(name, JSON.stringify({ lockedBlock: locked }));
      log(`Consistency Kit Saved: "${name}" -> ${locked}`, 'vichi');
      return say('[warm] کنسسٹنسی کٹ محفوظ کر لی ہے، اگلی شاٹس میں یہی لاک رہے گی۔');
    }
    if (/(?:consistency\s*kits?|kits?\s*dikhao|character\s*cards?)/i.test(l) && window.VichiNative?.listConsistencyKits) {
      log('> ' + cmd, 'user');
      const kits = JSON.parse(VichiNative.listConsistencyKits() || '[]');
      log(kits.length ? kits.map((k, i) => `${i + 1}. ${k.name}: ${k.lockedBlock || ''}`).join('\n') : 'Abhi koi Consistency Kit save nahi hai.', 'vichi');
      return say('[warm] کنسسٹنسی کٹس اسکرین پر دکھا دی ہیں۔');
    }
    if (/(?:prompt\s*(?:check|validate|audit)|(?:check|validate)\s*prompt)/i.test(l)) {
      log('> ' + cmd, 'user');
      const m = detectMedium(l);
      const txt = cmd.replace(/(?:prompt\s*(?:check|validate|audit)|(?:check|validate)\s*prompt)\s*(?:karo|kro|:)?/i, '').trim();
      const r = window.VichiNative?.validateMediaPrompt ? JSON.parse(VichiNative.validateMediaPrompt(m, txt, '')) : validateLocal(m, txt);
      log(`[${m} Pre-Flight ${r.score}/10 | ${r.passed}/12 rules]\n` + (r.issues.length ? r.issues.join('\n') : 'ALL 12 CHECKS PASSED!'), r.ok ? 'vichi' : 'warn');
      return say(`[warm] پرامپٹ چیک مکمل: اسکور دس میں سے ${r.score}۔`);
    }
    if (/(?:video|animated|anime|realistic|image|cinematic|music|audio|voice|tts|edit)\s*(?:prompt|plan)\s*(?:banao|create|likho|do|generate)/i.test(l)) {
      log('> ' + cmd, 'user');
      const m = detectMedium(l);
      const ratio = /16:9/.test(l) ? '16:9' : (/1:1/.test(l) ? '1:1' : '9:16');
      const idea = cmd.replace(/\b(video|animated|anime|realistic|image|cinematic|music|audio|voice|tts|edit|prompt|plan|banao|create|likho|do|generate|ka|ke|ki|ek|for|9:16|16:9|1:1)\b/gi, ' ').replace(/\s+/g, ' ').trim() || 'cinematic scene';
      const kitM = cmd.match(/\bkit\s+([a-z0-9_-]+)/i); const kitName = kitM ? kitM[1] : ''; const pkg = buildPackage(m, idea.replace(/\bkit\s+[a-z0-9_-]+/i, '').trim() || idea, ratio, '8s', kitName);
      const out = `[${m} STUDIO | ${pkg.primaryModel} -> ${pkg.fallbackModel} | QA ${pkg.validator.score}/10]\nSAFE: ${pkg.variants.safe}\nBOLD: ${pkg.variants.bold}\nEXP: ${pkg.variants.experimental}\nNEG: ${pkg.negative}`;
      try { navigator.clipboard?.writeText(pkg.variants.safe); } catch {}
      log(out, 'vichi');
      return say(`[warm] ${m} کے تینوں ویرینٹس تیار ہیں اور سیف پرامپٹ کاپی کر دیا ہے۔`);
    }
    return prev(raw);
  };
})();

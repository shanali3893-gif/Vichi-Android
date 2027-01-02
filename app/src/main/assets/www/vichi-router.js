(function () {
  var STRONG = /\b(open|launch|start|run|kholo|kholna|khol|kholein|kholiye|kholdo|chalao|chalana|chala|chalado)\b|کھولو|کھولیں|کھول|چلاؤ/i;
  var WEAK = /\bon\s*(kro|kr|karo|kar|kardo|do)\b|\bon\s+kar\s+do\b|آن\s*کرو/i;
  var OPENV = /\b(open|launch|kholo|khol|kholna|kholein|kholiye)\b|کھول/i;
  var SKIP = /\b(torch|flash|flashlight|wifi|wi-fi|bluetooth|hotspot|airplane|mic|microphone|volume|brightness|bubble|wake|holo|holodesk|vision|scan|battery|silent|dnd|location|gps|nfc|panels?|settings|terminal|memory|notes?|reminders?|stealth|combat|overdrive|standby|protocol|diagnostic|voice|gallery|photos?|pics?|tasveer|tasveerein|videos?|perms|permissions?|calibrat\w*|lock|unlock|games?|website|webpage|reddit|translate|prompt|cinematic|nexus|skills?|youtube|yt|song|gaana|gana|singer|subscription|bore|growth|entertainment|tiktok|facebook|fb|twitter|telegram|threads|linkedin|snapchat|pinterest|simosa|zong|gmail|drive|docs|chatgpt|playstore|recorder|calendar|alarm|location|bluetooth|hotspot|screenshot|otp|steps|developer|battery|research|termux|eye\s*comfort|screen\s*record|screen\s*cast|quick\s*share|auto\s*rotate|camera\s*access|mic\s*access|device\s*control|user\s*change|quick\s*bar|quick\s*setting|briefing|master\s*agent|specialists?|knowledge|etransit|stopwatch|bedtime|shorts|cloudstream|cloud\s*stream|anime|episode|handoff|critic|consistency|model\s*switch|master\s*os)\b/i;
  var VERBS_G = /\b(open|launch|start|run|kholo|kholna|khol|kholein|kholiye|kholdo|chalao|chalana|chala|chalado|on)\b|کھولو|کھولیں|کھول|چلاؤ|آن/gi;
  var NOISE_G = /\b(kro|kr|karo|kar|kardo|do|de|ko|ka|ki|ke|mera|meri|mere|app|please|plz|zara|jaldi|bhai|vichi|hey|hy|hi|yaar|na)\b|کرو|کو|کا|کی|کے|میرا|میری/gi;

  function say(msg) {
    try { (window.logTerminal || window.log || console.log)(msg); } catch (e) {}
    try { if (window.speak) window.speak('[calm] ' + msg, 'calm'); } catch (e) {}
  }
  function clean(s) { return s.replace(VERBS_G, ' ').replace(NOISE_G, ' ').replace(/\s+/g, ' ').trim(); }

  async function tryOpen(raw) {
    var s = String(raw || '').trim();
    if (!s || s.length > 80) return false;
    var strong = STRONG.test(s), weak = !strong && WEAK.test(s);
    if (!strong && !weak) return false;
    if (SKIP.test(s)) return false;
    /* MULTI_STEP_GUARD */ if (/\b(msg|message|send|bhejo|likho|type|scroll|reels|comment|comments|like|likes|follow|follows|notifications?|inbox|replies|search|dhoondo|dhundo|dikhao|kar|karke|krke|aur|mein|par)\b|میسج|بھیجو|سکرول/i.test(s)) return false;
    var N = window.VichiNative;
    if (!N || !N.findApps || !N.openApp) return false;
    var target = clean(s);
    if (!target) return false;
    var hits = [];
    try { hits = JSON.parse(N.findApps(target)); } catch (e) {}
    var top = hits && hits[0];
    if (top && top.score >= (strong ? 62 : 82)) {
      var r = {};
      try { r = JSON.parse(N.openApp(top.pkg, top.label)); } catch (e) {}
      if (r && r.ok === false) say(top.label + ' nahi khul saki.');
      else say(top.label + ' khul raha hai.');
      return true;
    }
    if (strong && OPENV.test(s) && target.split(' ').length <= 2) {
      say(target + ' naam ki app installed nahi mili.');
      return true;
    }
    return false;
  }

  function normCmd(raw) {
    var s = String(raw || '').trim();
    s = s.replace(/^(?:hey|hy|hi|ok|okay|suno|o)?\s*(?:vichi|vicky|viki|vichy|bichi|witchy|avicii|avichi|vici)\s+[,:]?\s*/i, '');
    s = s.replace(/\b(cluad\s*stream|claude\s*stream|claud\s*stream|cloud\s*strim|cloud\s*steam|cloud\s*extreme|clod\s*stream|close\s*stream|class\s*team|club\s*stream)\b/gi, 'CloudStream');
    s = s.replace(/\b(samosa|samoosa|semosa|simusa|samosaa|simossa)\b/gi, 'Simosa');
    s = s.replace(/\b(dhundho|dhoondho|dhundhna|dhoondna|dhundo|dhund|dhoond)\b/gi, 'dhoondo');
    s = s.replace(/\b(histry|histroy|histri)\b/gi, 'history');
    s = s.replace(/\b(gellery|galery|gallary)\b/gi, 'gallery');
    s = s.replace(/\b(whatsaap|watsapp|whatsup|wattsapp)\b/gi, 'WhatsApp');
    s = s.replace(/\b(u\s*tube|utube|youtoob)\b/gi, 'YouTube');
    return s.trim() || String(raw || '').trim();
  }
  window.__vichiNormCmd = normCmd;
  function wrap(prev) {
    var lastCmdKey = '', lastCmdTs = 0;
    var self = async function (raw) {
      var clean = normCmd(raw);
      var ck = clean.toLowerCase(), nowTs = Date.now();
      if (/^(?:now|ab|toh\s*karo(?:\s*msg)?|karo\s*msg|ab\s*karo|haan\s*karo|retry|dobara(?:\s*karo)?|phir\s*se|ab\s*phir\s*se(?:\s*yehi\s*karo)?|wahi\s*karo)$/i.test(clean)) {
        var rt = (window.VichiNative && VichiNative.getLastReminderTask) ? VichiNative.getLastReminderTask() : "";
        if (rt || window.__vichiLastCmd) { clean = rt || window.__vichiLastCmd; window.__vichiLastCmd = clean; }
      } else if (false) {
        clean = window.__vichiLastCmd;
        try { window.logTerminal && window.logTerminal('Retrying last: ' + clean, 'warn'); } catch (e) {}
      } else if (/(whatsapp|instagram|simosa|zong|youtube|cloudstream|gallery|reminder|alarm|pdf|status|msg|message|claim|open|kholo)/i.test(clean)) {
        window.__vichiLastCmd = clean;
      }
      if (/\b(?:msg|message)\b.*(?:bhej\w*|send|likh\w*|karo|kro)\s+([^"\u201C]+)$/i.test(clean) && !/["\u201C]/.test(clean)) {
        var mm = clean.match(/\b(?:msg|message)\s+(?:bhej\w*|send\s*k\w*|likh\w*|k[ae]?ro)?\s*(?:ke|ki|:)?\s+(.+)$/i);
        if (mm && mm[1] && mm[1].trim().length >= 2) clean = clean.slice(0, clean.lastIndexOf(mm[1])) + '"' + mm[1].trim() + '"';
      }
      ck = clean.toLowerCase();
      if (ck && !/^(?:vichi\s*)?(?:ruko|stop|agent\s*band)/.test(ck)) {
        if (ck === lastCmdKey && nowTs - lastCmdTs < 2500) return;
        lastCmdKey = ck; lastCmdTs = nowTs;
      }
      try { if (await tryOpen(clean)) return; } catch (e) {}
      return prev ? prev.call(this, clean) : undefined;
    };
    self.__vr = true;
    return self;
  }
  function install() {
    if (window.runCommand && window.runCommand.__vr) return;
    window.runCommand = wrap(window.runCommand);
  }
  install();
  setTimeout(install, 1500);
  setTimeout(install, 4000);

  var wd = null;
  function watch() {
    var b = document.getElementById('btnNativeMic');
    if (!b || b.__vw) return;
    b.__vw = 1;
    new MutationObserver(function () {
      clearTimeout(wd);
      if (!/SUN RAHA/i.test(b.textContent)) return;
      wd = setTimeout(function () {
        if (!/SUN RAHA/i.test(b.textContent)) return;
        try { window.VichiNative.stopVoice(); } catch (e) {}
        if (window.__onNativeVoiceError) window.__onNativeVoiceError('Speech error: timeout (awaaz nahi aayi, dobara SPEAK dabayein)');
      }, 14000);
    }).observe(b, { childList: true, characterData: true, subtree: true });
  }
  setTimeout(watch, 1000);
})();

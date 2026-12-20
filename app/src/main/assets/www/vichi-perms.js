(function () {
  function br() { return window.VichiNative || window.VichiBridge || null; }
  var ROWS = [
    ["RECORD_AUDIO", "Microphone (awaaz)"],
    ["CAMERA", "Camera (Vision / Holodesk)"],
    ["PHONE_ASSISTANT", "Call Assistant (Caller ID / Answer / Cut)"],
    ["CALL_PHONE", "Direct Call"],
    ["MEDIA", "Photos / Videos"],
    ["NOTIFICATIONS", "Notifications"],
    ["OVERLAY", "Bubble (Display over apps)"],
    ["ACCESSIBILITY", "Screen Control & Reading"],
    ["WRITE_SETTINGS", "Brightness / System Settings"],
    ["ALL_FILES", "All Files Access"],
    ["NOTIF_LISTENER", "Notification / OTP / Email Brain"],
    ["SMS_STEPS", "SMS, Steps & Calendar"],
    ["EXACT_ALARM", "Exact Alarms & Reminders"]
  ];
  var TOGGLES = [
    ["wake_now", "Hy Vichi (Wake Anywhere)", "Kahien bhi 'Hy Vichi' bol kar jagayein"],
    ["bubble_on_wake", "Bubble on Hy Vichi", "App na khule — sirf Cyan Orb bubble mein sune", true],
    ["bubble_while_work", "Bubble While Working", "Agent kaam karte waqt 3D Cyan Orb dikhe", true],
    ["call_assistant", "Call Assistant", "Call par naam bataye + ANS / SPK / MUTE / CUT", false],
    ["bubble_now", "Floating Cyan Orb HUD", "Screen par hamesha bubble rakhein"]
  ];
  var css = [
    ".vp-ov{position:fixed;inset:0;z-index:9999;background:rgba(0,8,16,.88);display:none;align-items:center;justify-content:center}",
    ".vp-ov.on{display:flex}",
    ".vp-box{width:92%;max-width:440px;max-height:86%;overflow:auto;background:#031321;border:1px solid #00e5ff;box-shadow:0 0 18px rgba(0,229,255,.35);padding:14px;font-family:monospace;color:#bff}",
    ".vp-h{display:flex;justify-content:space-between;align-items:center;color:#00e5ff;letter-spacing:1.5px;margin:8px 0;font-weight:bold}",
    ".vp-row{display:flex;align-items:center;gap:10px;padding:8px 0;border-bottom:1px solid rgba(0,229,255,.15);font-size:13px}",
    ".vp-dot{width:10px;height:10px;border-radius:50%;flex:none}",
    ".vp-dot.g{background:#00e676;box-shadow:0 0 8px #00e676}.vp-dot.r{background:#ff5252;box-shadow:0 0 8px #ff5252}",
    ".vp-name{flex:1}.vp-sub{display:block;font-size:11px;color:#7aa8bd;margin-top:2px}.vp-ok{color:#00e676}",
    ".vp-sw{min-width:52px;text-align:center;padding:5px 8px;border:1px solid rgba(0,229,255,.4);background:rgba(0,0,0,.45);color:#7aa8bd;cursor:pointer;font-size:11px}",
    ".vp-sw.on{border-color:#00e5ff;background:rgba(0,229,255,.22);color:#fff;box-shadow:0 0 10px rgba(0,229,255,.35)}",
    ".vp-note{margin-top:10px;padding:8px;border:1px solid #ffb400;color:#ffd666;font-size:12px;line-height:1.5}"
  ].join("");

  function getTVal(b, k, def) {
    if (k === "wake_now") return !!(b.isWakeModeRunning && b.isWakeModeRunning());
    if (k === "bubble_now") return !!(b.isBubbleRunning && b.isBubbleRunning());
    return b.getPrefBool ? b.getPrefBool(k, !!def) : !!def;
  }

  function render() {
    var b = br(), box = document.getElementById("vpList"), pb = document.getElementById("btnPerms");
    if (!b || !b.getAllPermissionStatuses) { if (box) box.innerHTML = '<div class="vp-note">Native bridge nahi mila.</div>'; return -1; }
    var s = {}; try { s = JSON.parse(b.getAllPermissionStatuses()); } catch (e) {}
    var ok = 0, h = '<div class="vp-h"><span>ASSISTANT BEHAVIOUR</span></div>';
    TOGGLES.forEach(function (t) {
      var on = getTVal(b, t[0], t[3]);
      h += '<div class="vp-row"><div class="vp-name">' + t[1] + '<span class="vp-sub">' + t[2] + '</span></div>' +
           '<button type="button" class="vp-sw ' + (on ? 'on' : '') + '" data-t="' + t[0] + '">' + (on ? 'ON' : 'OFF') + '</button></div>';
    });
    h += '<div class="vp-h" style="margin-top:12px"><span>SYSTEM PERMISSIONS</span><span id="vpCount"></span></div>';
    ROWS.forEach(function (r) {
      var g = !!s[r[0]]; if (g) ok++;
      h += '<div class="vp-row"><span class="vp-dot ' + (g ? "g" : "r") + '"></span><span class="vp-name">' + r[1] + '</span>' +
           (g ? '<span class="vp-ok">OK</span>' : '<button type="button" class="hud-btn" data-k="' + r[0] + '">ALLOW</button>') + '</div>';
    });
    if (!s.ACCESSIBILITY) {
      h += '<div class="vp-note">ACCESSIBILITY blocked ho to APP INFO -> 3 dots -> Allow restricted settings -> Accessibility ON karein.<br><br><button type="button" class="hud-btn" data-k="APPINFO">APP INFO</button></div>';
    }
    if (box) box.innerHTML = h;
    var c = document.getElementById("vpCount"); if (c) c.textContent = ok + "/" + ROWS.length;
    if (pb) { pb.textContent = (ok === ROWS.length) ? "PERMS: OK" : "PERMS " + ok + "/" + ROWS.length; pb.classList.toggle("active", ok === ROWS.length); }
    return ok;
  }

  function togglePref(k) {
    var b = br(); if (!b) return;
    if (k === "wake_now") {
      if (b.isWakeModeRunning && b.isWakeModeRunning()) b.stopWakeMode();
      else { var cfg = {}; try { cfg = JSON.parse(localStorage.getItem("vichi_config_v1") || "{}"); } catch (e) {} b.startWakeMode(cfg.micLang || "en-IN"); }
    } else if (k === "bubble_now") {
      if (b.isBubbleRunning && b.isBubbleRunning()) b.stopBubble(); else b.startBubble();
    } else if (b.setPrefBool) {
      var next = !b.getPrefBool(k, k !== "call_assistant");
      b.setPrefBool(k, next);
      if (k === "call_assistant" && next && b.openPermSetting) b.openPermSetting("PHONE_ASSISTANT");
    }
    setTimeout(render, 250);
  }

  var tm = null;
  function show(on) {
    var ov = document.getElementById("vpOv"); if (!ov) return;
    ov.classList.toggle("on", on);
    if (tm) { clearInterval(tm); tm = null; }
    if (on) { render(); window.__mountCustomAgents && window.__mountCustomAgents(); tm = setInterval(render, 1500); }
  }

  function build() {
    if (document.getElementById("vpOv")) return;
    var st = document.createElement("style"); st.textContent = css; document.head.appendChild(st);
    var ov = document.createElement("div"); ov.id = "vpOv"; ov.className = "vp-ov";
    ov.innerHTML = '<div class="vp-box"><div class="vp-h"><span>V.I.C.H.I // ASSISTANT HUB</span><div style="display:flex;gap:6px"><button type="button" class="hud-btn" id="vpAppLockBtn">APP LOCK</button><button type="button" class="hud-btn danger" id="vpClose">X</button></div></div><div id="vpList"></div><div id="vpAgentsMount"></div></div>';
    document.body.appendChild(ov);
    ov.addEventListener("click", function (e) {
      var t = e.target;
      if (t.id === "vpAppLockBtn") { show(false); window.openVichiAppLock && window.openVichiAppLock(); return; }
      if (t === ov || t.id === "vpClose") { show(false); return; }
      var tk = t.getAttribute && t.getAttribute("data-t"); if (tk) { togglePref(tk); return; }
      var k = t.getAttribute && t.getAttribute("data-k"); if (k && br()?.openPermSetting) br().openPermSetting(k);
    });
    var sb = document.getElementById("btnSettings");
    var pb = document.createElement("button"); pb.type = "button"; pb.className = "hud-btn"; pb.id = "btnPerms"; pb.textContent = "PERMS";
    pb.onclick = function () { show(true); };
    if (sb && sb.parentNode) sb.parentNode.insertBefore(pb, sb.nextSibling);
    else { pb.style.cssText = "position:fixed;top:8px;right:8px;z-index:9999"; document.body.appendChild(pb); }
  }

  var prev = window.__onAppResume;
  window.__onAppResume = function () { render(); if (typeof prev === "function") try { prev(); } catch (e) {} };
  window.vichiPerms = { show: show, refresh: render };
  setTimeout(function () {
    build();
    var ok = render();
    try { if (ok >= 0 && ok < ROWS.length && !localStorage.getItem("vp_seen")) { localStorage.setItem("vp_seen", "1"); show(true); } } catch (e) {}
  }, 900);
})();

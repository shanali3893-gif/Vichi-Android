(function(){
var NAME="VichiNative";
function br(){return window[NAME]||window.VichiBridge||window.VichiNative||window.Android||null;}
var ROWS=[["RECORD_AUDIO","Microphone (awaaz)"],["CAMERA","Camera"],["CALL_PHONE","Call karna"],["MEDIA","Photos / Videos"],["NOTIFICATIONS","Notifications"],["OVERLAY","Bubble (draw over apps)"],["ACCESSIBILITY","Accessibility (phone control)"],["WRITE_SETTINGS","System settings badalna"],["ALL_FILES","All files access"],["EXACT_ALARM","Exact alarm / reminders"]];
var css=[
".vp-ov{position:fixed;top:0;left:0;right:0;bottom:0;z-index:99999;background:rgba(0,8,16,.88);display:none;align-items:center;justify-content:center}",
".vp-ov.on{display:flex}",
".vp-box{width:92%;max-width:440px;max-height:86%;overflow:auto;background:#031321;border:1px solid #00e5ff;box-shadow:0 0 18px rgba(0,229,255,.35);padding:14px;font-family:monospace;color:#bff}",
".vp-h{display:flex;justify-content:space-between;align-items:center;color:#00e5ff;letter-spacing:2px;margin-bottom:10px}",
".vp-row{display:flex;align-items:center;gap:10px;padding:8px 0;border-bottom:1px solid rgba(0,229,255,.15);font-size:14px}",
".vp-dot{width:12px;height:12px;border-radius:50%;flex:none}",
".vp-dot.g{background:#00e676;box-shadow:0 0 8px #00e676}",
".vp-dot.r{background:#ff5252;box-shadow:0 0 8px #ff5252}",
".vp-name{flex:1}.vp-ok{color:#00e676}",
".vp-note{margin-top:10px;padding:8px;border:1px solid #ffb400;color:#ffd666;font-size:12px;line-height:1.5}"
].join("");
function render(){
  var b=br(),box=document.getElementById("vpList"),pb=document.getElementById("btnPerms");
  if(!b||!b.getAllPermissionStatuses){
    if(box) box.innerHTML='<div class="vp-note">Native bridge nahi mila (browser mode ya naam alag hai).</div>';
    return -1;
  }
  var s={};try{s=JSON.parse(b.getAllPermissionStatuses());}catch(e){}
  var ok=0,h="";
  ROWS.forEach(function(r){
    var g=!!s[r[0]];if(g)ok++;
    h+='<div class="vp-row"><span class="vp-dot '+(g?"g":"r")+'"></span><span class="vp-name">'+r[1]+'</span>'+(g?'<span class="vp-ok">OK</span>':'<button type="button" class="hud-btn" data-k="'+r[0]+'">ALLOW</button>')+'</div>';
  });
  if(!s.ACCESSIBILITY) h+='<div class="vp-note">ACCESSIBILITY grey ya blocked ho to: APP INFO kholo, upar 3 dots dabao, "Allow restricted settings" chuno. Phir Accessibility mein V.I.C.H.I ON karo.<br><br><button type="button" class="hud-btn" data-k="APPINFO">APP INFO</button></div>';
  if(box) box.innerHTML=h;
  var c=document.getElementById("vpCount");if(c)c.textContent=" "+ok+"/"+ROWS.length;
  if(pb){pb.textContent=(ok===ROWS.length)?"PERMS: OK":"PERMS "+ok+"/"+ROWS.length;pb.classList.toggle("active",ok===ROWS.length);}
  return ok;
}
var tm=null;
function show(on){
  var ov=document.getElementById("vpOv");if(!ov)return;
  ov.classList.toggle("on",on);
  if(tm){clearInterval(tm);tm=null;}
  if(on){render();tm=setInterval(render,1500);}
}
function build(){
  if(document.getElementById("vpOv"))return;
  var st=document.createElement("style");st.textContent=css;document.head.appendChild(st);
  var ov=document.createElement("div");ov.id="vpOv";ov.className="vp-ov";
  ov.innerHTML='<div class="vp-box"><div class="vp-h"><span>PERMISSIONS &amp; SETUP<b id="vpCount"></b></span><button type="button" class="hud-btn danger" id="vpClose">X</button></div><div id="vpList"></div></div>';
  document.body.appendChild(ov);
  ov.addEventListener("click",function(e){
    var t=e.target;
    if(t===ov||t.id==="vpClose"){show(false);return;}
    var k=t.getAttribute&&t.getAttribute("data-k");
    if(k){var b=br();if(b&&b.openPermSetting)b.openPermSetting(k);}
  });
  var sb=document.getElementById("btnSettings");
  var pb=document.createElement("button");pb.type="button";pb.className="hud-btn";pb.id="btnPerms";pb.textContent="PERMS";
  pb.onclick=function(){show(true);};
  if(sb&&sb.parentNode)sb.parentNode.insertBefore(pb,sb.nextSibling);
  else{pb.style.cssText="position:fixed;top:8px;right:8px;z-index:9999";document.body.appendChild(pb);}
}
var prev=window.__onAppResume;
window.__onAppResume=function(){render();if(typeof prev==="function"){try{prev();}catch(e){}}};
window.vichiPerms={show:show,refresh:render};
setTimeout(function(){
  build();
  var ok=render();
  try{if(ok>=0&&ok<ROWS.length&&!localStorage.getItem("vp_seen")){localStorage.setItem("vp_seen","1");show(true);}}catch(e){}
},900);
})();

// ---- recording
async function vsMics(root) {
  try {
    const ds = (await navigator.mediaDevices.enumerateDevices()).filter((d) => d.kind === "audioinput");
    const sel = $(".vs-mic", root); if (!sel) return;
    const was = sel.value;
    sel.innerHTML = `<option value="">The Mac's default</option>${ds.map((d, n) => `<option value="${esc(d.deviceId)}">${esc(d.label || `Microphone ${n + 1}`)}</option>`).join("")}`;
    sel.value = was;
  } catch { /* no list */ }
}
async function vsRecord(root) {
  if (VS_REC.rec) return vsStopRec(root);
  if (VS_REC.starting) return;   // (code review 2026-12-08 #23) a press during the count-in is ignored: it used to open a second microphone
  if (!navigator.mediaDevices?.getUserMedia || !window.MediaRecorder) return toast("This browser can't record here.");
  VS_REC.starting = true; $(".vs-rec", root)?.classList.add("starting");   // (2026-12-25) typing() holds page redraws during the count-in too: one used to end it silently
  try { await vsRecordStart(root); } finally { VS_REC.starting = false; $(".vs-rec", root)?.classList.remove("starting"); }
}
async function vsRecordStart(root) {
  const state = $(".vs-rec-state", root);
  VS_REC.stream?.getTracks().forEach((t) => t.stop()); VS_REC.stream = null;   // never two microphone streams at once
  try {
    const mic = $(".vs-mic", root).value, ns = $(".vs-bns", root).checked;
    VS_REC.stream = await navigator.mediaDevices.getUserMedia({ audio: { ...(mic ? { deviceId: { exact: mic } } : {}), noiseSuppression: ns, echoCancellation: false, autoGainControl: false } });
  } catch (e) { state.textContent = "The microphone isn't allowed: allow it for this page in the browser (the address bar's 🎤), then try again."; return; }
  vsMics(root);
  const bk = !!VS.st?.backing?.audio && !!audioOf(VS.st.backing.audio);   // (2026-12-30) backing music: its own count-in, on its beat
  VS_REC.backingAt = null;
  if (!bk && $(".vs-countin", root).checked) {
    const c = $(".vs-count", root); c.hidden = false;
    for (const n of [3, 2, 1]) { c.textContent = n; await new Promise((r) => setTimeout(r, 650)); if (!vsLive(root)) { vsStop(); return; } }
    c.hidden = true;
  }
  const mime = ["audio/webm;codecs=opus", "audio/mp4", "audio/ogg;codecs=opus", "audio/webm"].find((m) => MediaRecorder.isTypeSupported?.(m)) || "";
  const rec = VS_REC.rec = new MediaRecorder(VS_REC.stream, mime ? { mimeType: mime } : undefined);
  VS_REC.chunks = []; VS_REC.t0 = performance.now(); VS_REC.pausedFor = 0; VS_REC.paused = false;
  rec.ondataavailable = (e) => { if (e.data.size) VS_REC.chunks.push(e.data); };
  rec.onstop = () => {
    const type = rec.mimeType || mime || "audio/webm", ext = type.includes("mp4") ? "m4a" : type.includes("ogg") ? "ogg" : "webm";
    const blob = new Blob(VS_REC.chunks, { type }), n = VS.st.pieces.filter((p) => p.piece).length + 1;
    vsMeterOff(); VS_REC.stream?.getTracks().forEach((t) => t.stop()); VS_REC.stream = null; VS_REC.rec = null;
    root.querySelector(".vs-rec").classList.remove("on"); $(".vs-pause", root).hidden = true;
    const at = VS_REC.backingAt; vsBackingStop(); VS_REC.backingAt = null;
    if (blob.size > 2000) vsAddPiece(root, blob, `Take ${n}`, `take-${n}.${ext}`, at != null ? { backing_at: at } : {}); else state.textContent = "That take was empty.";
  };
  if (bk) { state.textContent = "Counting in…"; await vsBackingRecord(rec); if (!vsLive(root)) { vsStop(); return; } }
  rec.start(250);
  root.querySelector(".vs-rec").classList.add("on"); $(".vs-pause", root).hidden = false; $(".vs-pause", root).textContent = "⏸ Pause";
  state.textContent = "Recording… press ■ (or R) to stop.";
  vsMeterOn(root);
  const pr = $(".vs-prompter", root), wpm = Number($(".vs-wpm", root).value), words = (VS.opts.script || "").split(/\s+/).filter(Boolean).length;
  pr.scrollTop = 0;
  VS_REC.tick = setInterval(() => {
    const el = (performance.now() - VS_REC.t0 - VS_REC.pausedFor - (VS_REC.paused ? performance.now() - VS_REC.pausedAt : 0)) / 1000;
    $(".vs-time", root).textContent = `${Math.floor(el / 60)}:${(el % 60).toFixed(1).padStart(4, "0")}`;
    if ($(".vs-roll", root).checked && words && !VS_REC.paused) { const span = pr.scrollHeight - pr.clientHeight, dur = words / wpm * 60; pr.scrollTop = Math.min(span, span * el / Math.max(1, dur)); }
    if (el > 600) vsStopRec(root);   // 10 minutes a take at most
  }, 100);
}
function vsStopRec(root) { clearInterval(VS_REC.tick); if (VS_REC.rec && VS_REC.rec.state !== "inactive") VS_REC.rec.stop(); $(".vs-rec-state", root).textContent = "Bringing it in…"; }
function vsMeterOn(root) {
  try {
    const ac = vsAc(); ac.resume?.();
    const src = ac.createMediaStreamSource(VS_REC.stream), an = ac.createAnalyser(); an.fftSize = 1024; src.connect(an); VS_REC.an = { src, an };
    const buf = new Float32Array(an.fftSize), bar = $(".vs-meter i", root), meter = $(".vs-meter", root);
    const loop = () => { an.getFloatTimeDomainData(buf); let pk = 0, sum = 0; for (const v of buf) { pk = Math.max(pk, Math.abs(v)); sum += v * v; }
      const db = 20 * Math.log10(Math.sqrt(sum / buf.length) || 1e-5); bar.style.width = Math.max(0, Math.min(100, (db + 60) / 60 * 100)) + "%";
      meter.classList.toggle("hot", pk > 0.97); VS_REC.raf = requestAnimationFrame(loop); };
    loop();
  } catch { /* no meter */ }
}
function vsMeterOff() { cancelAnimationFrame(VS_REC.raf); try { VS_REC.an?.src.disconnect(); } catch { /* gone */ } VS_REC.an = null;
  const bar = $(".vs-meter i"); if (bar) bar.style.width = "0"; $(".vs-meter")?.classList.remove("hot"); }
function vsStop() {   // the pop-up closed: the microphone and any sound stop
  clearInterval(VS_REC.tick); vsMeterOff();
  if (VS_REC.rec && VS_REC.rec.state !== "inactive") { VS_REC.rec.onstop = null; VS_REC.rec.stop(); }
  VS_REC.stream?.getTracks().forEach((t) => t.stop()); VS_REC.stream = null; VS_REC.rec = null;
  VS.audio?.pause(); VS.audio = null;
  vsBackingStop();
}
function vsPlay(url, from = 0, to = 0, btn = null, onTime = null) {
  const unmark = (b) => { b.classList.remove("vs-playing"); b.textContent = b.dataset.label || "▶"; };
  if (VS.audio) { const was = VS.audio; was.pause(); VS.audio = null; was._end?.(); $$(".vs-playing").forEach(unmark); if (was._url === url && (was._btn === btn || !btn)) return; }
  const a = new Audio(url); a._url = url; a._btn = btn; VS.audio = a;
  a.currentTime = from;
  if (btn) { btn.dataset.label ||= btn.textContent; btn.classList.add("vs-playing"); btn.textContent = btn.dataset.label.length > 2 ? "⏸ Stop" : "⏸"; }
  const end = () => { a._end = null; if (VS.audio === a) VS.audio = null; if (btn) unmark(btn); onTime?.(-1); };
  a._end = end;
  a.ontimeupdate = () => { onTime?.(a.currentTime); if (to > 0 && a.currentTime >= to) { a.pause(); end(); } };
  a.onended = end;
  a.play().catch(end);
}


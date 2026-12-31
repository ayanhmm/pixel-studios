// ---- A recording in the voice sample window (2026-12-31, owner: "the user can also select/trim a audio from the library"): the sound it
// comes from, its waveform with the part that is kept, and ▶ for that part. r: {url, duration, name} as saved, and {audio, from, to, full}
// once a Library sound is chosen (the studio cuts its own copy when the window is saved; the sound itself stays as it is).
const VSM_MOST = 30, VSM_LEAST = 1;
function vsmRecording(r, key) {
  if (!r.url) return `<div class="vsm-rec" data-rec="${key}"><button type="button" class="ghost small vsm-pick">Choose from the Library…</button></div>`;
  return `<div class="vsm-rec" data-rec="${key}"><div class="row vsm-line"><button type="button" class="au-play vsm-part" data-tip="Hear the part that is kept" aria-label="Hear the part that is kept">▶</button><canvas class="vsm-wave ${r.audio ? "trims" : ""}" height="52"></canvas></div>
    <div class="row vsm-line">${r.audio ? `<label>From <input type="number" class="vsm-from" min="0" max="${r.full}" step="any" value="${r.from}"> s</label><label>to <input type="number" class="vsm-to" min="0" max="${r.full}" step="any" value="${r.to}"> s</label>` : ""}
      <span class="muted vsm-say"></span><button type="button" class="ghost small vsm-pick">${r.audio ? "Another sound…" : "Replace…"}</button></div></div>`;
}
// box: what holds it; again(): draws it anew after another sound is chosen; changed(): the part was moved
function vsmWireRecording(box, r, again, changed = () => {}) {
  const cv = $(".vsm-wave", box), full = () => r.audio ? r.full : r.duration, a = () => r.audio ? r.from : 0, b = () => r.audio ? r.to : r.duration;
  $(".vsm-pick", box).onclick = async () => {
    const id = await pickAudio({ title: "Choose a recording of one person speaking", over: true }), au = id && audioOf(id);
    if (!au || !box.isConnected) return;
    const full = Math.floor((au.duration || 0) * 100) / 100;
    if (full < VSM_LEAST) return toast("That sound is too short: a second or more of speech is needed.");
    Object.assign(r, { audio: id, url: audUrl(au), full, from: 0, to: Math.min(full, VSM_MOST), name: au.name, said: r.said || (au.lyrics || (au.words || []).map((w) => w.word || w.text || "").join(" ")).trim().slice(0, 600) });
    listenStop("pick"); again();
  };
  if (!cv) return;
  let peaks = [];
  const draw = (at = -1) => { if (!cv.isConnected) return; drawWave(cv, peaks, a() / full(), b() / full(), at);
    $(".vsm-say", box).textContent = r.audio ? `${(r.to - r.from).toFixed(1)} s of “${r.name}”` : `${secs(r.duration)} s`; };
  soundPeaks(r.url).then((p) => { peaks = p; draw(); }); draw();
  const set = (from, to) => {
    r.from = Math.max(0, Math.min(r.full - VSM_LEAST, Math.round(from * 100) / 100)); r.to = Math.min(r.full, Math.max(r.from + VSM_LEAST, Math.round(to * 100) / 100));
    $(".vsm-from", box).value = r.from; $(".vsm-to", box).value = r.to; draw(); changed();
  };
  // an end that is moved pushes the other one along when the part would be longer than a voice model takes
  const start = (x) => { const f = Math.min(x, r.to - VSM_LEAST); set(f, Math.min(r.to, f + VSM_MOST)); }, end = (x) => { const t = Math.max(x, r.from + VSM_LEAST); set(Math.max(r.from, t - VSM_MOST), t); };
  if (r.audio) {
    $(".vsm-from", box).onchange = (e) => start(Number(e.target.value) || 0); $(".vsm-to", box).onchange = (e) => end(Number(e.target.value) || r.full);
    cv.onpointerdown = (e) => {
      const q = cv.getBoundingClientRect(), at = (x) => Math.max(0, Math.min(1, (x - q.left) / q.width)) * r.full, x0 = at(e.clientX), move = Math.abs(x0 - r.from) <= Math.abs(x0 - r.to) ? start : end;
      listenStop("pick"); cv.setPointerCapture?.(e.pointerId); move(x0); cv.onpointermove = (m) => move(at(m.clientX));
    };
    cv.onpointerup = cv.onpointercancel = () => { cv.onpointermove = null; };
  }
  $(".vsm-part", box).onclick = (e) => {
    const to = b(), au = playToggle(`rec:${r.url}`, r.url, { btn: e.currentTarget, drop: true, tag: "pick", stop: () => draw(), time: (p) => { if (p.currentTime >= to - 0.02) return listenStop("pick"); draw(p.currentTime / full()); } });
    if (au && a() > 0) au.currentTime = a();
  };
}

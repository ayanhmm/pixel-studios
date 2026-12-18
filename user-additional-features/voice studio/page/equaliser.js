// ------------------------------------------------------------ 🎚 Equaliser (2026-12-18, asked by the owner)
// Up to 8 bands (low cut, low shelf, bell, notch, high shelf, high cut) drawn as one curve you drag: left and right moves
// a band, up and down raises or lowers it, the wheel makes a bell or notch wider or narrower. While you change it you
// hear it live, with the browser's own filters; the studio then makes the sound with ffmpeg's matching filters (the
// same frequencies, gains and widths). Our own code; the layout follows weq8 (github.com/teropa/weq8, ISC licence),
// nothing copied. GET/POST/DELETE voice-studio/eq/…
const EQ = { cat: null };
const EQ_TYPES = { low_cut: ["Low cut", "highpass"], low_shelf: ["Low shelf", "lowshelf"], bell: ["Bell", "peaking"], notch: ["Notch", "notch"], high_shelf: ["High shelf", "highshelf"], high_cut: ["High cut", "lowpass"] };
const EQ_GAIN = ["low_shelf", "bell", "high_shelf"], EQ_Q = ["bell", "notch"];
const EQ_MIN = 20, EQ_MAX = 20000, EQ_DB = 18;
async function eqLoad(again) {
  if (again || !EQ.cat) EQ.cat = await fetch("/api/voice-studio/eq").then((r) => r.ok ? r.json() : null).catch(() => null);
  return EQ.cat;
}
const eqAll = () => EQ.cat?.equalisers || [];
const eqOf = (id) => eqAll().find((e) => e.id === id);
const eqName = (v) => !v || v === "off" ? "off" : typeof v === "object" ? "your own settings" : eqOf(v)?.name || v;
const eqCopy = (e) => ({ bands: (e?.bands || []).map((b) => ({ ...b })), gain: e?.gain || 0 });
// a select's options: Off, the ready-made ones, yours; the chosen one kept even when it isn't in the list (yet). sel null:
// none chosen (a video's Setup, where an empty first option means the level above's)
function eqOptions(sel, { off = "Off", custom = false } = {}) {
  const ready = eqAll().filter((e) => e.built_in), mine = eqAll().filter((e) => !e.built_in), v = sel === null ? null : typeof sel === "object" && sel ? "custom" : sel || "off";
  const opt = (id, l) => `<option value="${esc(id)}" ${v === id ? "selected" : ""}>${esc(l)}</option>`;
  return opt("off", off) + (custom && v === "custom" ? opt("custom", "Your own settings (not saved)") : "")
    + (ready.length ? `<optgroup label="Ready-made">${ready.map((e) => opt(e.id, e.name)).join("")}</optgroup>` : "")
    + (mine.length ? `<optgroup label="Yours">${mine.map((e) => opt(e.id, `★ ${e.name}`)).join("")}</optgroup>` : "")
    + (v && v !== "off" && v !== "custom" && !eqOf(v) ? opt(v, v) : "");
}

// ---- the curve: each band as the browser's filter (24 dB cuts are two), their responses multiplied
const eqX = (f, w) => Math.log(f / EQ_MIN) / Math.log(EQ_MAX / EQ_MIN) * w, eqF = (x, w) => EQ_MIN * Math.pow(EQ_MAX / EQ_MIN, Math.max(0, Math.min(1, x / w)));
const eqY = (db, h) => h / 2 - db / EQ_DB * (h / 2 - 8), eqDb = (y, h) => (h / 2 - y) / (h / 2 - 8) * EQ_DB;
function eqNode(ctx, b) {
  const n = ctx.createBiquadFilter();
  n.type = EQ_TYPES[b.type][1]; n.frequency.value = b.freq;
  if (EQ_GAIN.includes(b.type)) n.gain.value = b.gain || 0;
  // the browser's cuts take q in dB: -3.01 dB is the gentle Butterworth curve ffmpeg's two-pole cut makes
  n.Q.value = EQ_Q.includes(b.type) ? b.q || 1 : b.type.endsWith("_cut") ? -3.0103 : 1;
  return n;
}
function eqResponse(st, freqs) {
  const out = new Float32Array(freqs.length).fill(st.gain || 0);
  const Ctx = window.OfflineAudioContext || window.webkitOfflineAudioContext;
  if (!Ctx) return out;
  const ctx = EQ.ctx ||= new Ctx(1, 128, 48000), mag = new Float32Array(freqs.length), ph = new Float32Array(freqs.length);
  for (const b of st.bands) {
    if (b.on === false) continue;
    eqNode(ctx, b).getFrequencyResponse(freqs, mag, ph);
    const times = b.type.endsWith("_cut") && Number(b.slope) === 24 ? 2 : 1;
    for (let i = 0; i < freqs.length; i++) out[i] += times * 20 * Math.log10(Math.max(1e-6, mag[i]));
  }
  return out;
}
function eqDraw(cv, st, hot) {
  const dpr = window.devicePixelRatio || 1, w = cv.clientWidth || 600, h = cv.clientHeight || 200;
  cv.width = w * dpr; cv.height = h * dpr;
  const g = cv.getContext?.("2d"); if (!g) return;
  g.scale(dpr, dpr); g.clearRect(0, 0, w, h);
  const css = getComputedStyle(cv), line = css.getPropertyValue("--line") || "#8884", fg = css.getPropertyValue("--accent") || "#4a8cff";
  g.strokeStyle = line; g.fillStyle = css.color; g.font = "10px system-ui"; g.lineWidth = 1;
  for (const f of [50, 100, 200, 500, 1000, 2000, 5000, 10000]) { const x = eqX(f, w); g.beginPath(); g.moveTo(x, 0); g.lineTo(x, h); g.stroke(); g.fillText(f >= 1000 ? `${f / 1000}k` : String(f), x + 2, h - 3); }
  for (const db of [-12, -6, 0, 6, 12]) { const y = eqY(db, h); g.beginPath(); g.moveTo(0, y); g.lineTo(w, y); g.stroke(); g.fillText(`${db > 0 ? "+" : ""}${db}`, 2, y - 2); }
  const n = Math.max(64, Math.floor(w)), freqs = new Float32Array(n);
  for (let i = 0; i < n; i++) freqs[i] = eqF(i / (n - 1) * w, w);
  const db = eqResponse(st, freqs);
  g.strokeStyle = fg; g.lineWidth = 2; g.beginPath();
  for (let i = 0; i < n; i++) { const x = i / (n - 1) * w, y = Math.max(0, Math.min(h, eqY(db[i], h))); i ? g.lineTo(x, y) : g.moveTo(x, y); }
  g.stroke();
  st.bands.forEach((b, i) => {
    const x = eqX(b.freq, w), y = eqY(EQ_GAIN.includes(b.type) ? b.gain || 0 : 0, h);
    g.beginPath(); g.arc(x, y, i === hot ? 8 : 6, 0, Math.PI * 2);
    g.fillStyle = b.on === false ? line : fg; g.fill();
    g.fillStyle = "#fff"; g.font = "bold 9px system-ui"; g.fillText(String(i + 1), x - 2.5, y + 3);
  });
}

// ---- the editor: the curve, a row for each band, the output; onChange(st) after each change
function eqEditor(host, start, onChange) {
  const st = eqCopy(start), lim = EQ.cat?.limits || { bands: 8 };
  let hot = -1, drag = -1;
  const rows = () => st.bands.map((b, i) => `<div class="row eq-band" data-i="${i}" style="gap:6px;flex-wrap:wrap;align-items:center;margin-top:4px"><b style="width:16px">${i + 1}</b>
      <select class="eq-type" aria-label="Kind of band" style="width:auto">${Object.entries(EQ_TYPES).map(([k, [l]]) => `<option value="${k}" ${b.type === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <label>Hz <input type="number" class="eq-freq" min="20" max="20000" step="1" value="${Math.round(b.freq)}" style="width:76px"></label>
      ${EQ_GAIN.includes(b.type) ? `<label>dB <input type="number" class="eq-gain" min="-18" max="18" step="0.5" value="${b.gain || 0}" style="width:64px"></label>` : ""}
      ${EQ_Q.includes(b.type) ? `<label>Width (q) <input type="number" class="eq-q" min="0.1" max="10" step="0.1" value="${b.q || 1}" style="width:60px"></label>` : ""}
      ${b.type.endsWith("_cut") ? `<select class="eq-slope" aria-label="How steep" style="width:auto">${[12, 24].map((s) => `<option value="${s}" ${Number(b.slope || 12) === s ? "selected" : ""}>${s} dB an octave</option>`).join("")}</select>` : ""}
      <label class="check" style="margin:0"><input type="checkbox" class="eq-on" ${b.on === false ? "" : "checked"}> On</label>
      <button type="button" class="mini-btn eq-del" aria-label="Take band ${i + 1} out" data-tip="Take it out">${ICON.cross}</button></div>`).join("") || `<div class="muted" style="font-size:12px">No bands: flat. Click the curve to add one.</div>`;
  host.innerHTML = `<div class="eq-ed"><canvas class="eq-curve" style="width:100%;height:200px;display:block;border:1px solid var(--line);border-radius:8px;cursor:crosshair;touch-action:none" aria-label="The equaliser's curve: drag a numbered point"></canvas>
    <div class="muted" style="font-size:12px;margin:4px 0">Drag a point: left and right for where, up and down for more or less. The wheel on a bell or notch makes it wider or narrower. Click the curve to add a bell.</div>
    <div class="eq-rows"></div>
    <div class="row" style="gap:10px;margin-top:8px;align-items:center;flex-wrap:wrap"><button type="button" class="ghost small eq-add">＋ A band</button>
      <label>Output <input type="range" class="eq-out" min="-12" max="12" step="0.5" value="${st.gain}" style="width:140px"> <span class="eq-outv">${st.gain} dB</span></label>
      <button type="button" class="ghost small eq-flat" data-tip="Every band out">↺ Flat</button></div></div>`;
  const cv = $(".eq-curve", host), draw = () => eqDraw(cv, st, hot), paint = () => { $(".eq-rows", host).innerHTML = rows(); draw(); };
  const changed = (again) => { if (again) paint(); else draw(); onChange?.(st); };
  const at = (e) => { const r = cv.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top, r.width, r.height]; };
  const near = (x, y, w, h) => st.bands.findIndex((b) => Math.hypot(eqX(b.freq, w) - x, eqY(EQ_GAIN.includes(b.type) ? b.gain || 0 : 0, h) - y) < 12);
  cv.addEventListener("pointerdown", (e) => {
    const [x, y, w, h] = at(e); drag = near(x, y, w, h);
    if (drag < 0) {
      if (st.bands.length >= lim.bands) return toast(`At most ${lim.bands} bands.`);
      st.bands.push({ type: "bell", freq: Math.round(eqF(x, w)), gain: Math.round(eqDb(y, h) * 2) / 2, q: 1 }); drag = st.bands.length - 1; changed(true);
    }
    cv.setPointerCapture?.(e.pointerId);
  });
  cv.addEventListener("pointermove", (e) => {
    const [x, y, w, h] = at(e);
    if (drag < 0) { const k = near(x, y, w, h); if (k !== hot) { hot = k; draw(); } return; }
    const b = st.bands[drag]; b.freq = Math.round(eqF(x, w));
    if (EQ_GAIN.includes(b.type)) b.gain = Math.max(-EQ_DB, Math.min(EQ_DB, Math.round(eqDb(y, h) * 2) / 2));
    const row = $(`.eq-band[data-i="${drag}"]`, host);
    if (row) { $(".eq-freq", row).value = b.freq; const gi = $(".eq-gain", row); if (gi) gi.value = b.gain; }
    changed(false);
  });
  const up = () => { drag = -1; };
  cv.addEventListener("pointerup", up); cv.addEventListener("pointercancel", up);
  cv.addEventListener("wheel", (e) => {
    const [x, y, w, h] = at(e), k = near(x, y, w, h); if (k < 0 || !EQ_Q.includes(st.bands[k].type)) return;
    e.preventDefault(); const b = st.bands[k];
    b.q = Math.max(0.1, Math.min(10, Math.round((b.q || 1) * (e.deltaY > 0 ? 0.9 : 1.1) * 100) / 100));
    const qi = $(`.eq-band[data-i="${k}"] .eq-q`, host); if (qi) qi.value = b.q;
    changed(false);
  }, { passive: false });
  host.addEventListener("input", (e) => {
    const t = e.target, row = t.closest(".eq-band"), b = row ? st.bands[Number(row.dataset.i)] : null, num = (lo, hi, d) => Math.max(lo, Math.min(hi, Number(t.value) || d));
    if (t.matches(".eq-out")) { st.gain = Number(t.value); $(".eq-outv", host).textContent = `${st.gain} dB`; return changed(false); }
    if (!b) return;
    if (t.matches(".eq-type")) { b.type = t.value; if (EQ_GAIN.includes(b.type)) b.gain ??= 0; else delete b.gain; if (EQ_Q.includes(b.type)) b.q ??= b.type === "notch" ? 10 : 1; else delete b.q; if (b.type.endsWith("_cut")) b.slope ??= 12; else delete b.slope; return changed(true); }
    if (t.matches(".eq-freq")) b.freq = num(20, 20000, 1000);
    if (t.matches(".eq-gain")) b.gain = num(-18, 18, 0);
    if (t.matches(".eq-q")) b.q = num(0.1, 10, 1);
    if (t.matches(".eq-slope")) b.slope = Number(t.value);
    if (t.matches(".eq-on")) { if (t.checked) delete b.on; else b.on = false; }
    changed(false);
  });
  host.addEventListener("click", (e) => {
    const t = e.target.closest("button"); if (!t) return;
    if (t.matches(".eq-del")) { st.bands.splice(Number(t.closest(".eq-band").dataset.i), 1); changed(true); }
    if (t.matches(".eq-add")) { if (st.bands.length >= lim.bands) return toast(`At most ${lim.bands} bands.`); st.bands.push({ type: "bell", freq: 1000, gain: 0, q: 1 }); changed(true); }
    if (t.matches(".eq-flat")) { st.bands = []; st.gain = 0; $(".eq-out", host).value = 0; $(".eq-outv", host).textContent = "0 dB"; changed(true); }
  });
  paint();
  return { st, set: (e) => { Object.assign(st, eqCopy(e)); $(".eq-out", host).value = st.gain; $(".eq-outv", host).textContent = `${st.gain} dB`; paint(); } };
}

// ---- live listening: an <audio> through the browser's filters, rebuilt as the bands change (bypass: as it is)
function eqLive(au, st, bypass) {
  const Ctx = window.AudioContext || window.webkitAudioContext; if (!Ctx || !au) return;
  const L = au._eq ||= (() => { const ctx = EQ.live ||= new Ctx(); return { ctx, src: ctx.createMediaElementSource(au), nodes: [] }; })();
  L.ctx.resume?.();
  L.src.disconnect(); L.nodes.forEach((n) => n.disconnect());
  L.nodes = [];
  if (!bypass) for (const b of st.bands) { if (b.on === false) continue; L.nodes.push(eqNode(L.ctx, b)); if (b.type.endsWith("_cut") && Number(b.slope) === 24) L.nodes.push(eqNode(L.ctx, b)); }
  const out = L.ctx.createGain(); out.gain.value = bypass ? 1 : Math.pow(10, (st.gain || 0) / 20); L.nodes.push(out);
  [L.src, ...L.nodes].reduce((a, b) => { a.connect(b); return b; }).connect(L.ctx.destination);
}

// ---- 🎚 The equaliser on its own: try one on any Catalog audio, keep it as yours, or save the audio through it as a new one
async function equaliserDialog(opts = {}) {
  const cat = await eqLoad(true);
  if (!cat) { toast("The equaliser can't be reached: is the voice studio add-on running?"); return; }
  const auds = (S.audio || []).slice().sort((a, b) => a.name.localeCompare(b.name));
  let cur = typeof opts.start === "string" ? opts.start : opts.start ? "custom" : "voice_clarity", bypass = false;
  const first = cur === "custom" ? opts.start : eqOf(cur);
  modal(`<h2>🎚 Equaliser${opts.audio ? ` for “${esc(short(audioOf(opts.audio)?.name || "", 50))}”` : ""}</h2>
    <div class="muted" style="font-size:13px;margin-bottom:8px">More or less of each part of the sound: low rumble, boomy “mud”, the presence that makes words clear, the air on top. Hear it live as you change it; the audio you start from is never changed. ${help("Low cut takes out everything below it (rumble, handling noise). A shelf raises or lowers everything below (low shelf) or above (high shelf) it. A bell raises or lowers around one frequency; its width (q) says how wide. A notch takes out one narrow frequency, such as mains hum at 50 Hz. High cut takes out everything above it (hiss).")}</div>
    <div class="row eq-chips" style="gap:6px;flex-wrap:wrap" data-nodirty></div>
    <div class="muted eq-about" style="font-size:12px;margin:4px 0 8px"></div>
    <div class="eq-host"></div>
    <div class="row" style="gap:8px;margin-top:10px;align-items:center;flex-wrap:wrap"><label>Try it on <select class="eq-aud" style="max-width:280px"><option value="">Pick an audio from Catalog → Audios</option>${auds.map((a) => `<option value="${esc(a.id)}" ${a.id === opts.audio ? "selected" : ""}>${a.kind === "voice" ? "🎙" : a.kind === "effect" ? "🔊" : "🎵"} ${esc(short(a.name, 50))}</option>`).join("")}</select></label>
      <button type="button" class="tog small eq-by" aria-pressed="false" data-tip="Hear the audio as it is, then turn this off to hear the equaliser again">A/B: as it is</button></div>
    <audio class="eq-audio" controls style="width:100%;margin-top:6px" hidden></audio>
    <div class="row eq-mine" style="gap:6px;margin-top:10px;flex-wrap:wrap;align-items:center"></div>
    <div class="row eq-save" style="gap:8px;margin-top:12px;flex-wrap:wrap;align-items:end"><label style="flex:1;min-width:180px">Name<br><input class="eq-name" maxlength="80" style="width:100%"></label>
      <label style="flex:1;min-width:160px">Tags<br><input class="eq-tags" maxlength="200" placeholder="e.g. narration, clean" style="width:100%"></label>
      <button type="button" class="eq-keep-audio" data-tip="The whole audio through this equaliser, saved as a new audio in Catalog → Audios (stereo stays stereo)">💾 Save as a new audio</button></div>`, () => true, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), q1 = (s) => root.querySelector(s), au = q1(".eq-audio");
  const ed = eqEditor(q1(".eq-host"), first, () => { cur = "custom"; chips(); if (!au.hidden) eqLive(au, ed.st, bypass); });
  const chips = () => {
    q1(".eq-chips").innerHTML = eqAll().map((e) => `<button type="button" class="tog small eq-chip" data-e="${esc(e.id)}" aria-pressed="${cur === e.id}" data-tip="${esc(e.about || "One of yours")}">${e.built_in ? "" : "★ "}${esc(e.name)}</button>`).join("");
    q1(".eq-about").textContent = cur === "custom" ? "Your own settings: ＋ Keep as my equaliser to use them again (on voices, voice cards and videos)." : eqOf(cur)?.about || "";
    const mine = cur !== "custom" && !eqOf(cur)?.built_in ? eqOf(cur) : null;
    q1(".eq-mine").innerHTML = `<input class="eq-mname" maxlength="40" placeholder="${mine ? esc(mine.name) : "A name, e.g. My narrator EQ"}" aria-label="The equaliser's name" style="width:220px"><button type="button" class="ghost small eq-mkeep">＋ Keep as my equaliser</button>
      ${mine ? `<button type="button" class="ghost small eq-mupd" data-tip="Give “${esc(mine.name)}” these settings">💾 Update “${esc(short(mine.name, 24))}”</button><button type="button" class="ghost small eq-mdel">🗑 Delete it</button>` : ""}`;
    const aud = audioOf(q1(".eq-aud").value), nm = q1(".eq-name");
    if (aud && (!nm.value || nm.dataset.auto === "1")) { nm.value = `${short(aud.name, 60)} (${cur === "custom" ? "equalised" : eqName(cur).toLowerCase()})`; nm.dataset.auto = "1"; }
    q1(".eq-keep-audio").disabled = !aud;
  };
  const pick = (id) => { cur = id; ed.set(eqOf(id)); chips(); if (!au.hidden) eqLive(au, ed.st, bypass); };
  const spec = () => cur === "custom" ? { bands: ed.st.bands, gain: ed.st.gain } : cur;
  const load = () => { const a = audioOf(q1(".eq-aud").value); au.hidden = !a; if (a) { au.src = audUrl(a); eqLive(au, ed.st, bypass); } chips(); };
  q1(".eq-chips").onclick = (e) => { const b = e.target.closest(".eq-chip"); if (b) pick(b.dataset.e); };
  q1(".eq-aud").onchange = load;
  q1(".eq-by").onclick = (e) => { bypass = !bypass; e.target.setAttribute("aria-pressed", String(bypass)); if (!au.hidden) eqLive(au, ed.st, bypass); };
  q1(".eq-name").oninput = (e) => { e.target.dataset.auto = "0"; };
  q1(".eq-mine").onclick = async (e) => {
    const t = e.target.closest("button"); if (!t) return;
    const mine = eqOf(cur), name = q1(".eq-mname").value.trim();
    let d = null;
    if (t.matches(".eq-mkeep")) { if (!name) { toast("Give it a name."); q1(".eq-mname").focus(); return; } d = await call("POST", "voice-studio/eq/presets", { name, bands: ed.st.bands, gain: ed.st.gain }).catch(() => null); if (d) { toast(`“${name}” is one of your equalisers now`); cur = d.equaliser.id; } }
    if (t.matches(".eq-mupd") && mine) { d = await call("POST", "voice-studio/eq/presets", { id: mine.id, ...(name ? { name } : {}), bands: ed.st.bands, gain: ed.st.gain }).catch(() => null); if (d) toast(`“${d.equaliser.name}” has these settings now`); }
    if (t.matches(".eq-mdel") && mine) {
      if (!confirm(`Delete your equaliser “${mine.name}”? Voices and audios already made with it stay as they are; voice cards and videos that use it play without it.`)) return;
      d = await call("DELETE", `voice-studio/eq/presets/${encodeURIComponent(mine.id)}`).catch(() => null); if (d) { toast(`Deleted “${mine.name}”`); cur = "custom"; }
    }
    if (d) { await eqLoad(true); chips(); opts.changed?.(); }
  };
  q1(".eq-keep-audio").onclick = async (e) => {
    const a = audioOf(q1(".eq-aud").value), name = q1(".eq-name").value.trim();
    if (!a) return toast("Pick the audio to save first.");
    if (!name) { toast("Give the new audio a name."); q1(".eq-name").focus(); return; }
    e.target.disabled = true; e.target.textContent = "Saving…";
    const d = await call("POST", "voice-studio/eq/save", { audio: a.id, eq: spec(), name, tags: q1(".eq-tags").value.split(",").map((x) => x.trim()).filter(Boolean) }).catch(() => null);
    e.target.disabled = false; e.target.textContent = "💾 Save as a new audio";
    if (!d) return;
    toast(`“${name}” is in Catalog → Audios (“${short(a.name, 40)}” stays as it was)`);
    au.pause(); MODAL.dirty = false; $("#modal").close(); opts.saved?.(d);
  };
  load();
}
eqLoad();   // so the selects that offer equalisers (a video's Setup, a voice card's effects) have them at hand

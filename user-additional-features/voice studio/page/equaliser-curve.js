// ------------------------------------------------------------ 🎚 The equaliser's curve (redesigned 2026-12-25, owner)
// Three ways to change the same settings, plainest first: the six parts of the sound in words (less − or more ＋), the curve (drag a
// point), and the picked point's own sliders. While a sound plays, what is heard moves behind the curve. Used by the Equaliser window
// (equaliser-window.js) and by the voice studio's Finish tab (studio/polish.js): eqEditor(host, start, onChange) → {st, set, listen}.
const EQ_COLOURS = ["#e0527a", "#d97a1f", "#a88a12", "#2f9e5b", "#1a93a6", "#4a78f0", "#8656e8", "#c04fc4"];
// the parts of a sound: name, from, to (Hz), what is there, and the band ＋ or − makes when there is none yet
const EQ_ZONES = [["Rumble", 20, 90, "Deep thumps, traffic, handling noise", "low_shelf", 80], ["Warmth", 90, 250, "The full, close part of a voice; bass", "bell", 150], ["Boxy", 250, 600, "Boomy, muddy, like in a small room", "bell", 380],
  ["Body", 600, 2000, "The middle of a voice and of most instruments", "bell", 1100], ["Clarity", 2000, 6000, "What makes words easy to follow", "bell", 3200], ["Air", 6000, 20000, "Breath, sparkle and hiss", "high_shelf", 9000]];
const EQ_SHAPES = { low_cut: "M2 17C6 17 7 7 11 7H26", low_shelf: "M2 15H8C13 15 13 7 18 7H26", bell: "M2 14H7C12 14 11 5 14 5S16 14 21 14H26", notch: "M2 7H9C13 7 13 18 14 18S15 7 19 7H26", high_shelf: "M2 15H10C15 15 15 7 20 7H26", high_cut: "M2 7H17C21 7 22 17 26 17" };
const EQ_SAY = { low_cut: "Takes out everything below it", low_shelf: "Raises or lowers everything below it", bell: "Raises or lowers around it", notch: "Takes out one narrow tone, such as hum", high_shelf: "Raises or lowers everything above it", high_cut: "Takes out everything above it" };
const EQ_F = { freq: { k: "freq", label: "Where", lo: 20, hi: 20000, step: 1, unit: "Hz", scale: "log", ends: ["lower", "higher"], def: 1000 }, gain: { k: "gain", label: "How much", lo: -18, hi: 18, step: 0.5, unit: "dB", scale: "lin", ends: ["less", "more"], def: 0 },
  q: { k: "q", label: "How narrow", lo: 0.1, hi: 10, step: 0.1, unit: "", scale: "log", ends: ["wide", "narrow"], def: 1 } };
const eqAt = (b, w, h) => [eqX(b.freq, w), eqY(EQ_GAIN.includes(b.type) ? b.gain || 0 : 0, h)];
const eqFreqs = (n) => Float32Array.from({ length: n }, (_, i) => eqF(i / (n - 1) * n, n));

function eqDraw(cv, st, hot, spectrum = null) {
  cv.redrawColours = () => eqDraw(cv, st, hot, spectrum);   // (2026-12-30) drawn again when the studio's colours change
  const dpr = window.devicePixelRatio || 1, w = cv.clientWidth || 600, h = cv.clientHeight || 260;
  if (cv.width !== Math.round(w * dpr) || cv.height !== Math.round(h * dpr)) { cv.width = Math.round(w * dpr); cv.height = Math.round(h * dpr); }
  const g = cv.getContext?.("2d"); if (!g) return;
  g.setTransform(dpr, 0, 0, dpr, 0, 0); g.clearRect(0, 0, w, h);
  const css = getComputedStyle(cv), v = (n, or) => css.getPropertyValue(n).trim() || or, line = v("--line", "#888"), fg = v("--accent", "#4a8cff"), muted = v("--muted", "#888"), zero = eqY(0, h);
  const paint = (alpha, colour, what) => { g.globalAlpha = alpha; g.fillStyle = colour; what(); g.globalAlpha = 1; };
  EQ_ZONES.forEach(([, a, b], i) => { if (i % 2) paint(0.35, v("--panel2", "#8882"), () => g.fillRect(eqX(a, w), 0, eqX(b, w) - eqX(a, w), h)); });
  if (spectrum) paint(0.22, fg, () => {   // what is playing, as soft bars
    for (let i = 0, bars = Math.floor(w / 7); i < bars; i++) {
      const a = Math.floor(eqF(i / bars * w, w) / spectrum.hz), b = Math.min(spectrum.data.length - 1, Math.ceil(eqF((i + 1) / bars * w, w) / spectrum.hz)); let top = 0;
      for (let k = a; k <= b; k++) top = Math.max(top, spectrum.data[k]);
      const y = top / 255 * h * 0.92; g.fillRect(i / bars * w + 1, h - y, 5, y);
    }
  });
  g.font = "10.5px system-ui"; g.lineWidth = 1; g.strokeStyle = line; g.fillStyle = muted;
  for (const db of [-12, -6, 0, 6, 12]) { const y = Math.round(eqY(db, h)) + 0.5; g.globalAlpha = db ? 0.5 : 1; g.beginPath(); g.moveTo(0, y); g.lineTo(w, y); g.stroke(); g.globalAlpha = 1; g.fillText(db > 0 ? "+" + db : String(db), 5, y - 4); }
  for (const f of [100, 1000, 10000]) g.fillText(f >= 1000 ? `${f / 1000} kHz` : `${f} Hz`, eqX(f, w) + 4, 13);
  const n = Math.max(64, Math.floor(w)), freqs = eqFreqs(n), yAt = (db) => Math.max(1, Math.min(h - 1, eqY(db, h)));
  const path = (db) => { g.beginPath(); for (let i = 0; i < n; i++) { const x = i / (n - 1) * w; i ? g.lineTo(x, yAt(db[i])) : g.moveTo(x, yAt(db[i])); } };
  const fill = (db, colour, alpha) => { path(db); g.lineTo(w, zero); g.lineTo(0, zero); g.closePath(); paint(alpha, colour, () => g.fill()); };
  if (st.bands[hot] && st.bands[hot].on !== false) fill(eqResponse({ bands: [st.bands[hot]], gain: 0 }, freqs), EQ_COLOURS[hot % 8], 0.3);   // what the picked point does
  const all = eqResponse(st, freqs); fill(all, fg, 0.13);
  path(all); g.strokeStyle = fg; g.lineWidth = 2.5; g.lineJoin = "round"; g.stroke();
  g.font = "700 11px system-ui"; g.textAlign = "center"; g.textBaseline = "middle";
  st.bands.forEach((b, i) => {
    const [x, y] = eqAt(b, w, h), c = EQ_COLOURS[i % 8], dot = (r) => { g.beginPath(); g.arc(x, y, r, 0, 7); g.fill(); };
    if (i === hot) paint(0.28, c, () => dot(18));
    paint(1, b.on === false ? muted : c, () => dot(i === hot ? 13 : 10));
    g.fillStyle = "#fff"; g.fillText(String(i + 1), x, y + 0.5);
  });
  g.textAlign = "start"; g.textBaseline = "alphabetic";
}
// A small picture of an equaliser's curve, for its card
function eqPicture(e) {
  const n = 40, w = 96, h = 34, db = eqResponse({ bands: e.bands || [], gain: 0 }, eqFreqs(n)), y = (d) => (h / 2 - Math.max(-9, Math.min(9, d)) / 9 * (h / 2 - 3)).toFixed(1);
  const line = [...db].map((d, i) => `${i ? "L" : "M"}${(i / (n - 1) * w).toFixed(1)} ${y(d)}`).join("");
  return `<svg viewBox="0 0 ${w} ${h}" preserveAspectRatio="none" aria-hidden="true"><path d="${line}L${w} ${h / 2}L0 ${h / 2}Z" fill="currentColor" opacity=".18"/><path d="${line}" fill="none" stroke="currentColor" stroke-width="2" vector-effect="non-scaling-stroke"/></svg>`;
}

const eqSayDb = (d) => { const x = Math.round(d * 2) / 2; return x === 0 ? "as it is" : `${x > 0 ? "+" : "−"}${Math.abs(x)} dB`; };
// The picked point's panel: every point as a numbered button, then what the point does and its sliders
function eqPanelHtml(st, hot, most) {
  const b = st.bands[hot], steep = Number(b?.slope || 12);
  return `<div class="eq-pts" role="group" aria-label="Points">${st.bands.map((x, i) => `<button type="button" class="eq-pt ${i === hot ? "on" : ""} ${x.on === false ? "off" : ""}" data-p="${i}" style="--c:${EQ_COLOURS[i % 8]}" aria-pressed="${i === hot}" aria-label="Point ${i + 1}: ${EQ_TYPES[x.type][0]}">${i + 1}</button>`).join("")}<button type="button" class="eq-pt eq-add" aria-label="Add a point" data-tip="Add a point (or press the curve)" ${st.bands.length >= most ? "disabled" : ""}>＋</button></div>
    ${b ? `<div class="eq-kinds" role="group" aria-label="What the point does">${Object.entries(EQ_TYPES).map(([k, [l]]) => `<button type="button" class="eq-kind ${b.type === k ? "on" : ""}" data-kind="${k}" aria-pressed="${b.type === k}" data-tip="${esc(EQ_SAY[k])}"><svg viewBox="0 0 28 22" aria-hidden="true"><path d="${EQ_SHAPES[k]}" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>${l}</button>`).join("")}</div>
    <div class="eq-say">${EQ_SAY[b.type]}.</div>
    ${sdSlider(EQ_F.freq, b.freq)}${EQ_GAIN.includes(b.type) ? sdSlider(EQ_F.gain, b.gain || 0) : ""}${EQ_Q.includes(b.type) ? sdSlider(EQ_F.q, b.q || 1) : ""}
    ${b.type.endsWith("_cut") ? `<div class="seg eq-slopes" role="group" aria-label="How steep">${[[12, "Gentle"], [24, "Steep"]].map(([s, l]) => `<button type="button" class="seg-b ${steep === s ? "on" : ""}" data-slope="${s}" aria-pressed="${steep === s}">${l}</button>`).join("")}</div>` : ""}
    <div class="eq-acts"><label class="check"><input type="checkbox" role="switch" class="eq-on" ${b.on === false ? "" : "checked"}> On</label><button type="button" class="ghost small eq-del">Take it out</button></div>`
    : `<div class="eq-none"><b>No point picked</b><span>Press the curve to add one and drag it, or use − and ＋ under the curve.</span></div>`}`;
}
// Another kind of point: only the settings that kind has
function eqSetKind(b, kind) {
  b.type = kind;
  if (EQ_GAIN.includes(kind)) b.gain ??= 0; else delete b.gain;
  if (EQ_Q.includes(kind)) b.q ??= kind === "notch" ? 10 : 1; else delete b.q;
  if (kind.endsWith("_cut")) b.slope ??= 12; else delete b.slope;
}

function eqEditor(host, start, onChange) {
  const st = eqCopy(start), most = EQ.cat?.limits?.bands || 8, clampDb = (d) => Math.max(-EQ_DB, Math.min(EQ_DB, d));
  let hot = st.bands.length ? 0 : -1, drag = -1, heard = null, raf = 0;
  host.innerHTML = `<div class="eq-ed"><div class="eq-main"><canvas class="eq-curve" tabindex="0" aria-label="The equaliser's curve: drag a numbered point. Arrow keys move the picked point, Delete takes it out"></canvas>
      <div class="eq-zones">${EQ_ZONES.map(([name, a, b, say], i) => `<div class="eq-zone" data-z="${i}" style="flex:${Math.log(b / a).toFixed(3)} 1 0" data-tip="${esc(say)}"><b>${name}</b><span class="eq-zv"></span><span class="eq-zb"><button type="button" class="eq-less" aria-label="Less ${name.toLowerCase()}">−</button><button type="button" class="eq-more" aria-label="More ${name.toLowerCase()}">＋</button></span></div>`).join("")}</div>
      <div class="eq-under"><label class="eq-outl" data-tip="How loud the whole sound comes out">Loudness <input type="range" class="eq-out" min="-12" max="12" step="0.5"> <span class="eq-outv"></span></label><button type="button" class="ghost small eq-flat" data-tip="Take every point out">Start flat</button></div></div>
    <div class="eq-side"></div></div>`;
  const cv = $(".eq-curve", host), side = $(".eq-side", host);
  const zoneBand = ([, a, b]) => st.bands.find((x) => x.on !== false && EQ_GAIN.includes(x.type) && x.freq >= a && x.freq < b);
  const draw = () => eqDraw(cv, st, hot, heard && !heard.au.paused ? heard : null);
  const show = () => {
    draw(); $(".eq-out", host).value = st.gain; $(".eq-outv", host).textContent = eqSayDb(st.gain);
    const db = eqResponse({ ...st, gain: 0 }, Float32Array.from(EQ_ZONES, ([, a, b]) => Math.sqrt(a * b)));
    $$(".eq-zone", host).forEach((z, i) => { const own = zoneBand(EQ_ZONES[i]), d = own ? own.gain || 0 : db[i]; $(".eq-zv", z).textContent = d < -18 ? "cut" : eqSayDb(d); z.classList.toggle("up", d >= 0.25); z.classList.toggle("down", d <= -0.25); });
  };
  const panel = () => { sdRedraw(side, eqPanelHtml(st, hot, most)); sdSliders(side, Object.values(EQ_F), (f, v) => { const b = st.bands[hot]; if (b && b[f.k] !== v) { b[f.k] = v; changed(false); } }); };
  const changed = (again) => { if (again) panel(); show(); onChange?.(st); };
  const pick = (i) => { if (i !== hot) { hot = i; panel(); draw(); } };
  const add = (b) => { if (st.bands.length >= most) { toast(`At most ${most} points.`); return false; } st.bands.push(b); hot = st.bands.length - 1; return true; };
  const out = () => { if (hot < 0) return; st.bands.splice(hot, 1); hot = Math.min(hot, st.bands.length - 1); changed(true); };
  const at = (e) => { const r = cv.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top, r.width, r.height]; };
  const near = (x, y, w, h) => { let best = -1, d = 20; st.bands.forEach((b, i) => { const [bx, by] = eqAt(b, w, h), k = Math.hypot(bx - x, by - y); if (k < d) { d = k; best = i; } }); return best; };
  const move = (b, x, y, w, h) => { b.freq = sdRound(EQ_F.freq, eqF(x, w)); if (EQ_GAIN.includes(b.type)) b.gain = clampDb(Math.round(eqDb(y, h) * 2) / 2); };
  cv.addEventListener("pointerdown", (e) => {
    const [x, y, w, h] = at(e), k = near(x, y, w, h);
    if (k >= 0) pick(k); else { const b = { type: "bell", freq: 1000, gain: 0, q: 1 }; move(b, x, y, w, h); if (!add(b)) return; changed(true); }
    drag = hot; cv.setPointerCapture?.(e.pointerId);
  });
  cv.addEventListener("pointermove", (e) => {
    const p = at(e); if (drag < 0) { cv.style.cursor = near(...p) < 0 ? "crosshair" : "grab"; return; }
    move(st.bands[drag], ...p); changed(true);
  });
  const up = () => { drag = -1; };
  cv.addEventListener("pointerup", up); cv.addEventListener("pointercancel", up);
  cv.addEventListener("wheel", (e) => {
    const k = near(...at(e)), b = st.bands[k]; if (!b || !EQ_Q.includes(b.type)) return;
    e.preventDefault(); pick(k); b.q = Math.max(0.1, Math.min(10, Math.round((b.q || 1) * (e.deltaY > 0 ? 0.9 : 1.1) * 100) / 100)); changed(true);
  }, { passive: false });
  cv.addEventListener("keydown", (e) => {
    const b = st.bands[hot]; if (!b) return;
    if (e.key === "Delete" || e.key === "Backspace") { e.preventDefault(); return out(); }
    const [dx, dy] = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, 1], ArrowDown: [0, -1] }[e.key] || []; if (dx === undefined) return;
    e.preventDefault(); if (dx) b.freq = Math.max(EQ_MIN, Math.min(EQ_MAX, Math.round(b.freq * (dx > 0 ? 1.06 : 1 / 1.06)))); else if (EQ_GAIN.includes(b.type)) b.gain = clampDb((b.gain || 0) + dy * 0.5); changed(true);
  });
  host.oninput = (e) => { if (e.target.matches(".eq-out")) { st.gain = Number(e.target.value); changed(false); } };
  host.onchange = (e) => { const b = st.bands[hot]; if (b && e.target.matches(".eq-on")) { if (e.target.checked) delete b.on; else b.on = false; changed(true); } };
  host.onclick = (e) => {
    const t = e.target.closest("button"), b = st.bands[hot]; if (!t) return;
    if (t.matches(".eq-add")) { if (add({ type: "bell", freq: 1000, gain: 0, q: 1 })) changed(true); }
    else if (t.matches(".eq-pt")) pick(Number(t.dataset.p));
    else if (t.matches(".eq-del")) out();
    else if (t.matches(".eq-flat")) { st.bands = []; st.gain = 0; hot = -1; changed(true); }
    else if (t.dataset.slope) { b.slope = Number(t.dataset.slope); changed(true); }
    else if (t.dataset.kind) { eqSetKind(b, t.dataset.kind); changed(true); }
    else if (t.matches(".eq-less, .eq-more")) {   // a part of the sound, a little less or more: its own point, made when there is none
      const z = EQ_ZONES[Number(t.closest(".eq-zone").dataset.z)]; let x = zoneBand(z);
      if (!x) { x = { type: z[4], freq: z[5], gain: 0, ...(z[4] === "bell" ? { q: 1 } : {}) }; if (!add(x)) return; }
      x.gain = clampDb((x.gain || 0) + (t.matches(".eq-more") ? 1.5 : -1.5)); hot = st.bands.indexOf(x); changed(true);
    }
  };
  const tick = () => { if (heard && !heard.au.paused && cv.isConnected) { heard.an.getByteFrequencyData(heard.data); draw(); raf = requestAnimationFrame(tick); } else { raf = 0; draw(); } };
  // listen(audio element, analyser): its sound moves behind the curve while it plays
  const listen = (au, an) => { if (!an) return; const go = () => { if (!raf) tick(); }; if (heard?.an !== an) { heard = { au, an, data: new Uint8Array(an.frequencyBinCount), hz: an.context.sampleRate / an.fftSize }; au.addEventListener("play", go); } if (!au.paused) go(); };
  new ResizeObserver(draw).observe(cv);
  panel(); show();
  return { st, listen, set: (e) => { Object.assign(st, eqCopy(e)); hot = st.bands.length ? 0 : -1; panel(); show(); } };
}

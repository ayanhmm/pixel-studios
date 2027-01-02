// ------------------------------------------------------------ 🔊 A sound effect's layers: their pictures and settings (2026-12-25, owner)
// Each layer is drawn as its own shape over time (how it swells, holds and dies away, with its repeats), so a sound can be read
// before it is heard. The window that uses these is sound-recipes.js; the studio checks every value again (RecipeValidator).
// (2027-01-02) each sound source's colour and wave, found by its id (the server's name); its name and what it is:
// lists/sound-parts.json (/lists.js). sxSources(): id → [plain name, colour, its wave, what it is], in the list's order
const SX_LOOK = {
  sine: ["#5b8cff", "M2 11C6 1 10 1 14 11S22 21 26 11"],
  triangle: ["#2fb7c9", "M2 11L8 4L20 18L26 11"],
  square: ["#9a6bf5", "M2 17V5H10V17H18V5H26V17"],
  saw: ["#d56bd8", "M2 17L10 5V17L18 5V17L26 5V17"],
  "noise-white": ["#f0963c", "M2 11l2-7 2 13 2-10 2 9 2-12 2 14 2-9 2 6 2-10 2 12 2-6"],
  "noise-pink": ["#4fbf7a", "M2 11l3-5 3 9 3-7 3 6 3-8 3 9 3-5 3 3"],
  "noise-brown": ["#d2694a", "M2 9c3-6 4 9 7 5s4-10 7-2 4 8 10-1"] };
const sxSources = () => Object.fromEntries((LISTS_NOW()["sound-parts"]?.sources || []).filter((x) => SX_LOOK[x.id]).map((x) => [x.id, [x.name, ...SX_LOOK[x.id], x.about]]));
const sxNoise = (l) => l.source.startsWith("noise");
const sxWave = (k) => `<svg viewBox="0 0 28 22" aria-hidden="true"><path d="${sxSources()[k][2]}" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>`;
const SX_KEYS = {   // a layer's sliders by part (see sdSlider, sound-player.js). g: inside filter, echo or repeat; tone: not for noises
  sound: [{ k: "gain", label: "Volume", lo: 0, hi: 100, step: 1, unit: "%", scale: "lin", def: 80, tip: "How loud this layer is against the others" }, { k: "freq", label: "Pitch", lo: 20, hi: 12000, step: 1, unit: "Hz", scale: "log", def: 440, ends: ["low", "high"], tone: true }, { k: "freq_end", label: "Glides to", lo: 20, hi: 12000, step: 1, unit: "Hz", scale: "log", def: 220, opt: true, tone: true, tip: "The pitch slides here while it plays: a drop, a rise, a zap" },
    { k: "harmonics", label: "Richness", lo: 1, hi: 8, step: 1, scale: "lin", def: 1, ends: ["plain", "rich"], only: "sine" }, { k: "wobble_depth", label: "Wobble", lo: 0, hi: 50, step: 1, unit: "%", scale: "lin", def: 0, ends: ["steady", "wavering"], tone: true }, { k: "wobble_rate", label: "Wobble speed", lo: 0.1, hi: 30, step: 0.1, unit: "a second", scale: "log", def: 5, tone: true, when: (l) => l.wobble_depth > 0 }],
  shape: [{ k: "start", label: "Starts at", lo: 0, hi: 10, step: 0.01, unit: "s", scale: "cube", def: 0 }, { k: "attack", label: "Swells in", lo: 0, hi: 5, step: 0.001, unit: "s", scale: "cube", def: 0.005, ends: ["sudden", "slow"] }, { k: "hold", label: "Stays loud", lo: 0, hi: 10, step: 0.01, unit: "s", scale: "cube", def: 0 },
    { k: "decay", label: "Dies away", lo: 0.01, hi: 10, step: 0.01, unit: "s", scale: "cube", def: 0.3, ends: ["short", "long"] }, { k: "dur", label: "Cut off after", lo: 0.01, hi: 10, step: 0.01, unit: "s", scale: "cube", def: 1, opt: true, tip: "Off: it rings to the end of the sound" }, { k: "release", label: "Fade at the end", lo: 0, hi: 5, step: 0.01, unit: "s", scale: "cube", def: 0.02 }],
  filter: [{ g: "filter", k: "freq", label: "Where it cuts", lo: 20, hi: 16000, step: 1, unit: "Hz", scale: "log", def: 1000 }, { g: "filter", k: "freq_end", label: "Slides to", lo: 20, hi: 16000, step: 1, unit: "Hz", scale: "log", def: 4000, opt: true, tip: "The cut moves here while it plays: what makes a whoosh pass by" }, { g: "filter", k: "q", label: "Sharpness", lo: 0.3, hi: 12, step: 0.1, scale: "log", def: 0.8, ends: ["smooth", "ringing"] }],
  echo: [{ g: "echo", k: "delay", label: "Every", lo: 0.02, hi: 1, step: 0.01, unit: "s", scale: "lin", def: 0.2 }, { g: "echo", k: "feedback", label: "How long it stays", lo: 0, hi: 0.85, step: 0.05, scale: "lin", def: 0.4, ends: ["once", "many times"] }],
  repeat: [{ g: "repeat", k: "count", label: "Times", lo: 2, hi: 8, step: 1, scale: "lin", def: 2 }, { g: "repeat", k: "every", label: "Every", lo: 0.02, hi: 5, step: 0.01, unit: "s", scale: "cube", def: 0.3 }] };
const SX_DEF = { filter: { type: "low", freq: 1000, q: 0.8 }, echo: { delay: 0.2, feedback: 0.4 }, repeat: { count: 2, every: 0.3 } };
const SX_FILTERS = [["", "Full"], ["low", "Muffled"], ["high", "Thin"], ["band", "Narrow"]];

// One layer's outline over `length` seconds in a w × h box: loud is tall (the same rule as RecipeSynth's)
function sxShape(l, length, w, h) {
  const from = l.start || 0, end = Math.min(length, l.dur ? from + l.dur : length), a = l.attack ?? 0.005, hold = l.hold || 0, d = l.decay ?? 0.3, rel = l.release ?? 0.02, tall = Math.sqrt((l.gain ?? 80) / 100) * (h / 2 - 1);
  const loud = (t) => { const s = t - from; if (s < 0 || t > end) return 0; const x = s < a ? s / a : s < a + hold ? 1 : Math.exp(-(s - a - hold) / d); return x * (rel > 0 ? Math.min(1, (end - t) / rel) : 1); };
  const n = Math.max(24, Math.round(w / 3)), times = l.repeat?.count || 1, every = l.repeat?.every || 0, f = (x) => x.toFixed(1), pts = [];
  for (let i = 0; i <= n; i++) {   // the loudest of four moments for each point, so a short click still shows
    let m = 0; for (let j = 0; j < 4; j++) for (let k = 0; k < times; k++) m = Math.max(m, loud((i + j / 4) / n * length - k * every));
    pts.push([i / n * w, m * tall]);
  }
  return `M${pts.map(([x, y]) => `${f(x)} ${f(h / 2 - y)}`).join("L")}L${pts.reverse().map(([x, y]) => `${f(x)} ${f(h / 2 + y)}`).join("L")}Z`;
}
// A whole sound as one small picture: its layers over each other
const sxPicture = (r, w = 120, h = 44) => `<svg viewBox="0 0 ${w} ${h}" preserveAspectRatio="none" aria-hidden="true"><path d="M0 ${h / 2}H${w}" stroke="currentColor" opacity=".25"/>${r.layers.map((l) => `<path d="${sxShape(l, r.length || 2, w, h)}" fill="${sxSources()[l.source][1]}" opacity=".62"/>`).join("")}</svg>`;
const sxHz = (l) => sxNoise(l) ? l.filter ? `around ${Math.round(l.filter.freq)} Hz` : "" : `${Math.round(l.freq || 440)}${l.freq_end ? ` → ${Math.round(l.freq_end)}` : ""} Hz`;
const sxLayerRow = (l, i, st, on) => `<div class="sx-layer ${on ? "on" : ""}" data-i="${i}" style="--c:${sxSources()[l.source][1]}">
  <button type="button" class="sx-pick" aria-pressed="${on}" aria-label="Layer ${i + 1}: ${sxSources()[l.source][0]}"><span class="sx-ic">${sxWave(l.source)}</span><span class="sx-ln"><b>${sxSources()[l.source][0]}</b><small>${sxHz(l)}</small></span></button>
  <div class="sx-track" data-tip="Drag to start it earlier or later"><svg viewBox="0 0 600 44" preserveAspectRatio="none" aria-hidden="true"><path d="${sxShape(l, st.length, 600, 44)}" fill="var(--c)"/></svg></div>
  <button type="button" class="mini-btn sx-copy" aria-label="Copy layer ${i + 1}" data-tip="A copy of it" ${st.layers.length >= 8 ? "disabled" : ""}>${lineIcon("duplicate", 16)}</button><button type="button" class="mini-btn sx-del" aria-label="Take layer ${i + 1} out" data-tip="Take it out" ${st.layers.length < 2 ? "disabled" : ""}>${ICON.cross}</button></div>`;
const sxFields = (l, part) => SX_KEYS[part].filter((f) => !(f.tone && sxNoise(l)) && !(f.only && f.only !== l.source) && !(f.when && !f.when(l)));
// The picked layer's settings: what it is made of, then four boxes
function sxPanelHtml(l, i) {
  const sliders = (part) => sxFields(l, part).map((f) => sdSlider(f, f.g ? l[f.g]?.[f.k] : l[f.k])).join(""), type = l.filter?.type || "";
  const box = (part, name, inner) => `<section class="sx-box" data-part="${part}"><h4>${name}</h4>${inner}</section>`;
  const more = (g, name) => `<div data-part="${g}"><label class="check"><input type="checkbox" role="switch" class="sx-has" data-has="${g}" ${l[g] ? "checked" : ""}> ${name}</label>${l[g] ? sliders(g) : ""}</div>`;
  return `<div class="sx-kinds" role="group" aria-label="What layer ${i + 1} is made of">${Object.entries(sxSources()).map(([k, [n, c, , say]]) => `<button type="button" class="sx-kind ${k === l.source ? "on" : ""}" data-src="${k}" style="--c:${c}" aria-pressed="${k === l.source}" data-tip="${esc(say)}">${sxWave(k)}${n}</button>`).join("")}</div>
    <div class="sx-boxes">${box("sound", "Sound", sliders("sound"))}${box("shape", "Shape in time", sliders("shape"))}
      ${box("filter", "Tone", `<div class="seg sx-filters" role="group" aria-label="Tone">${SX_FILTERS.map(([k, n]) => `<button type="button" class="seg-b ${type === k ? "on" : ""}" data-filter="${k}" aria-pressed="${type === k}">${n}</button>`).join("")}</div>${l.filter ? sliders("filter") : ""}`)}
      <section class="sx-box"><h4>Again and again</h4>${more("echo", "Echo")}${more("repeat", "Repeat")}</section></div>`;
}

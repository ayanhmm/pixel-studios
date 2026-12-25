// ------------------------------------------------------------ 🎚 Equaliser (2026-12-18, asked by the owner)
// Up to 8 bands (low cut, low shelf, bell, notch, high shelf, high cut) drawn as one curve you drag: left and right moves
// a band, up and down raises or lowers it, the wheel makes a bell or notch wider or narrower. While you change it you
// hear it live, with the browser's own filters; the studio then makes the sound with ffmpeg's matching filters (the
// same frequencies, gains and widths). Our own code; the layout follows weq8 (github.com/teropa/weq8, ISC licence),
// nothing copied. GET/POST/DELETE voice-studio/eq/…
// Here: the list, the filters and listening. The curve you drag is equaliser-curve.js, the window equaliser-window.js (2026-12-25).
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
// ---- live listening: an <audio> through the browser's filters, rebuilt as the bands change (bypass: as it is).
// Gives back the analyser its sound passes last, for the moving picture behind the curve
function eqLive(au, st, bypass) {
  const Ctx = window.AudioContext || window.webkitAudioContext; if (!Ctx || !au) return;
  const L = au._eq ||= (() => { const ctx = EQ.live ||= new Ctx(); const an = ctx.createAnalyser(); an.fftSize = 4096; an.connect(ctx.destination); return { ctx, an, src: ctx.createMediaElementSource(au), nodes: [] }; })();
  L.ctx.resume?.();
  L.src.disconnect(); L.nodes.forEach((n) => n.disconnect());
  L.nodes = [];
  if (!bypass) for (const b of st.bands) { if (b.on === false) continue; L.nodes.push(eqNode(L.ctx, b)); if (b.type.endsWith("_cut") && Number(b.slope) === 24) L.nodes.push(eqNode(L.ctx, b)); }
  const out = L.ctx.createGain(); out.gain.value = bypass ? 1 : Math.pow(10, (st.gain || 0) / 20); L.nodes.push(out);
  [L.src, ...L.nodes].reduce((a, b) => { a.connect(b); return b; }).connect(L.an);
  return L.an;
}

eqLoad();   // so the selects that offer equalisers (a video's Setup, a voice card's effects) have them at hand

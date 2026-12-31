// ---- Audio bridge: the section's picture. Seconds along the top; the video's scenes as blocks, each with its number, its length
// and its voice as a bar inside (so what may not be cut is seen); under them the song's wave with its beats (dots; strong
// beats bigger, with a line); and a line with a handle where each scene ends. Colours from the studio's variables only.
const ABS_LANES = { ruler: 20, scenes: 58 };   // px; the song has the rest
// What the picture shows now: the end being dragged, else a choice not saved yet, else the video as saved.
const absNow = (P) => P.drag || (P.D.before ? null : P.preview) || P.lengths;
const absFrames = (s) => Math.round(s * 30);
// Starts from lengths, rounded to frames as the studio makes scenes (30 a second).
function absStarts(lengths) { let f = 0; return lengths.map((l) => { const s = f / 30; f += absFrames(l); return s; }); }
const absTotal = (lengths) => lengths.reduce((f, l) => f + absFrames(l), 0) / 30;
// The part of the video on screen: {from, span} in seconds (the whole video until zoomed).
function absView(P) {
  const whole = Math.max(1, absTotal(P.lengths), absTotal(absNow(P))) * 1.02, v = P.D.view;
  if (!v) return { from: 0, span: whole, whole };
  const span = Math.min(whole, Math.max(2, v.span));
  return { from: Math.max(0, Math.min(whole - span, v.from)), span, whole };
}
const absX = (v, t, w) => ((t - v.from) / v.span) * w;
const absT = (v, x, w) => v.from + (x / w) * v.span;
function absZoom(P, by) {
  const v = absView(P), span = Math.min(v.whole, Math.max(2, v.span * by)), mid = P.D.sel >= 0 ? absStarts(absNow(P))[P.D.sel] : v.from + v.span / 2;
  P.D.view = span >= v.whole ? null : { span, from: Math.max(0, mid - span / 2) };
  absDraw(P);
}
function absDraw(P) {
  const cv = P.cv;
  if (!cv?.isConnected) return;
  cv.redrawColours = () => absDraw(P);   // drawn again when the studio's colours change
  const dpr = window.devicePixelRatio || 1, w = cv.clientWidth || 600, h = cv.clientHeight || 190;
  if (cv.width !== Math.round(w * dpr) || cv.height !== Math.round(h * dpr)) { cv.width = Math.round(w * dpr); cv.height = Math.round(h * dpr); }
  const g = cv.getContext("2d");
  if (!g) return;
  g.setTransform(dpr, 0, 0, dpr, 0, 0);
  g.clearRect(0, 0, w, h);
  const v = absView(P), c = (n, d) => abColour(cv, n, d), font = getComputedStyle(cv).fontFamily || "sans-serif";
  const col = { text: c("--text", "#222"), muted: c("--muted", "#888"), accent: c("--accent", "#36c"), line: c("--line", "#ccc"), warn: c("--warn", "#c80"), panel: c("--panel", "#fff"), ok: c("--ok", "#2a7") };
  const top = ABS_LANES.ruler, song = top + ABS_LANES.scenes, lengths = absNow(P), starts = absStarts(lengths);
  absRuler(g, v, w, col, font);
  absWave(P, g, v, w, song, h, col);
  lengths.forEach((l, i) => absScene(P, g, v, w, i, starts[i], absFrames(l) / 30, top, song, col, font));
  // where each scene ends: one line through the song, with a handle to take hold of
  lengths.forEach((l, i) => {
    const x = Math.round(absX(v, starts[i] + absFrames(l) / 30, w)) + 0.5;
    if (x < -6 || x > w + 6) return;
    const on = P.D.sel === i, fixed = P.scenes[i].fixed || P.D.keep.has(P.scenes[i].id);
    g.strokeStyle = g.fillStyle = fixed ? col.muted : col.accent; g.lineWidth = on ? 3 : 2;
    g.beginPath(); g.moveTo(x, top); g.lineTo(x, h); g.stroke();
    if (!fixed) { g.beginPath(); g.roundRect(x - 5, song - 8, 10, 16, 3); g.fill(); }
  });
  if (P.at != null || P.D.at) {   // where it is playing
    const x = absX(v, P.at ?? P.D.at, w);
    g.strokeStyle = col.text; g.lineWidth = 1.5; g.beginPath(); g.moveTo(x, 0); g.lineTo(x, h); g.stroke();
    g.fillStyle = col.text; g.beginPath(); g.moveTo(x - 5, 0); g.lineTo(x + 5, 0); g.lineTo(x, 7); g.fill();
  }
  const where = P.host.querySelector(".abs-where");
  if (where) { where.hidden = v.span >= v.whole - 0.01; where.value = String(Math.round((v.from / Math.max(0.001, v.whole - v.span)) * 1000)); }
}
function absRuler(g, v, w, col, font) {
  const every = [0.5, 1, 2, 5, 10, 15, 30, 60, 120].find((s) => (s / v.span) * w > 54) || 300;
  g.font = `11px ${font}`; g.textBaseline = "middle"; g.textAlign = "left"; g.fillStyle = col.muted; g.strokeStyle = col.line; g.lineWidth = 1;
  for (let t = Math.ceil(v.from / every) * every; t <= v.from + v.span; t += every) {
    const x = Math.round(absX(v, t, w)) + 0.5;
    g.beginPath(); g.moveTo(x, 12); g.lineTo(x, ABS_LANES.ruler); g.stroke();
    g.fillText(t >= 60 ? `${Math.floor(t / 60)}:${String(Math.round(t % 60)).padStart(2, "0")}` : `${+t.toFixed(1)} s`, x + 4, 9);
  }
}
function absWave(P, g, v, w, y, h, col) {
  const { peaks = [], rate = 100 } = P.wave || {}, dots = y + 20, base = h - 6, tall = base - dots - 10;
  g.fillStyle = col.muted; g.globalAlpha = 0.45;
  for (let x = 0; x < w; x++) {
    const t = absT(v, x, w);
    if (t < 0 || t > P.partEnd) continue;
    const a = Math.floor((P.from + t) * rate), z = Math.max(a + 1, Math.floor((P.from + absT(v, x + 1, w)) * rate));
    let p = 0;
    for (let i = Math.max(0, a); i < Math.min(peaks.length, z); i++) p = Math.max(p, peaks[i]);
    const ph = (p / 100) * tall;
    if (ph > 0.5) g.fillRect(x, base - ph, 1, ph);
  }
  g.globalAlpha = 1;
  const strong = new Set(P.strong.map((s) => s.toFixed(3))), close = (w / v.span) * (P.beats.length > 1 ? P.beats[1] - P.beats[0] : 1) < 7;
  P.beats.forEach((b) => {
    const x = absX(v, b, w), s = strong.has(b.toFixed(3));
    if (x < -4 || x > w + 4 || (close && !s)) return;   // too close together to tell apart: the strong ones only
    if (s) { g.strokeStyle = col.text; g.globalAlpha = 0.35; g.lineWidth = 1; g.beginPath(); g.moveTo(x, dots); g.lineTo(x, h); g.stroke(); g.globalAlpha = 1; }
    g.fillStyle = s ? col.text : col.muted; g.beginPath(); g.arc(x, dots, s ? 4 : 2.2, 0, 7); g.fill();
  });
}
function absScene(P, g, v, w, i, start, len, y, y2, col, font) {
  const s = P.scenes[i], x0 = absX(v, start, w), x1 = absX(v, start + len, w), wide = x1 - x0, on = P.D.sel === i;
  if (x1 < 0 || x0 > w) return;
  const short = s.least > len + 1 / 30, kept = s.fixed || P.D.keep.has(s.id);
  g.save(); g.beginPath(); g.rect(x0 + 1, y, Math.max(1, wide - 2), y2 - y - 8); g.clip();
  g.fillStyle = on ? col.accent : i % 2 ? col.line : col.panel; g.globalAlpha = on ? 0.22 : 0.75; g.fillRect(x0, y, wide, y2 - y); g.globalAlpha = 1;
  g.textBaseline = "middle"; g.textAlign = "left"; g.fillStyle = col.text;
  const left = Math.max(x0, 0) + 7;
  if (wide > 16) { g.font = `600 13px ${font}`; g.fillText(`${i + 1}`, left, y + 13); }
  if (wide > 62) { g.font = `12px ${font}`; g.fillStyle = col.muted; g.textAlign = "right"; g.fillText(`${kept ? "kept · " : ""}${absSecs(len)}`, Math.min(x1, w) - 9, y + 13); }
  if (s.voice > 0) {   // its voice: from a moment into the scene, for as long as it speaks
    const a = absX(v, start + s.least - s.voice, w), z = absX(v, start + s.least, w);
    g.fillStyle = short ? col.warn : col.ok; g.beginPath(); g.roundRect(a, y + 28, Math.max(2, z - a), 10, 4); g.fill();
  }
  g.restore();
  g.strokeStyle = on ? col.accent : short ? col.warn : col.line; g.lineWidth = on || short ? 2 : 1; g.strokeRect(x0 + 1, y + 0.5, Math.max(1, wide - 2), y2 - y - 9);
}

// ---- Audio bridge: the strip's picture. The part of the song the video uses, its wave and its beats (strong ones taller),
// and the video's scenes as blocks along it. A scene's end can be dragged (or moved a beat at a time with the arrow keys);
// it snaps to a beat, a strong beat or nowhere, as the strip's Snap says. Colours from the studio's variables only.
const ABS_EDGE = 8;   // how near an edge (px) a press must be to drag it
// The seconds the picture spans: the video, or the song's part if that is longer.
const absSpan = (P) => Math.max(1, ...P.scenes.map((s) => s.start + s.length), P.partEnd || 0);
const absX = (P, t, w) => (t / absSpan(P)) * w;
const absT = (P, x, w) => (x / w) * absSpan(P);
// Starts from lengths, rounded to frames as the studio makes scenes (30 a second).
const absFrames = (s) => Math.round(s * 30);
function absStarts(lengths) { let f = 0; return lengths.map((l) => { const s = f / 30; f += absFrames(l); return s; }); }
// The time an edge goes to: the nearest beat at least half a second after the scene's start (strong beats only, or none).
function absSnap(P, t, lo) {
  const list = P.snap === "strong" ? P.strong : P.snap === "all" ? P.beats : [];
  let best = null;
  for (const b of list) if (b >= lo - 1e-9 && (best == null || Math.abs(b - t) < Math.abs(best - t))) best = b;
  return best == null || P.snap === "off" ? Math.max(lo, Math.round(t * 30) / 30) : best;
}
function absDraw(P, cv) {
  cv.redrawColours = () => absDraw(P, cv);   // (2026-12-30) drawn again when the studio's colours change
  const dpr = window.devicePixelRatio || 1, w = cv.clientWidth || 600, h = cv.clientHeight || 120;
  if (cv.width !== Math.round(w * dpr) || cv.height !== Math.round(h * dpr)) { cv.width = Math.round(w * dpr); cv.height = Math.round(h * dpr); }
  const g = cv.getContext("2d");
  if (!g) return;
  g.setTransform(dpr, 0, 0, dpr, 0, 0);
  g.clearRect(0, 0, w, h);
  const c = (n, d) => abColour(cv, n, d);
  const text = c("--text", "#222"), muted = c("--muted", "#888"), accent = c("--accent", "#36c"), line = c("--line", "#ccc"), warn = c("--warn", "#c80"), panel = c("--panel", "#fff");
  const band = Math.round(h * 0.38), mid = band + (h - band) / 2;
  // the song's wave, from the part's start
  const { peaks = [], rate = 100 } = P.wave || {};
  g.fillStyle = muted; g.globalAlpha = 0.5;
  for (let x = 0; x < w; x++) {
    const a = Math.floor((P.from + absT(P, x, w)) * rate), z = Math.max(a + 1, Math.floor((P.from + absT(P, x + 1, w)) * rate));
    let p = 0;
    for (let i = Math.max(0, a); i < Math.min(peaks.length, z); i++) p = Math.max(p, peaks[i]);
    const ph = (p / 100) * ((h - band) * 0.42);
    if (ph > 0.5) g.fillRect(x, mid - ph, 1, ph * 2);
  }
  g.globalAlpha = 1;
  const strong = new Set(P.strong.map((s) => s.toFixed(3)));
  P.beats.forEach((b) => {
    const x = Math.round(absX(P, b, w)) + 0.5, s = strong.has(b.toFixed(3)), top = s ? band : band + (h - band) * 0.25;
    g.strokeStyle = s ? text : accent; g.lineWidth = s ? 2 : 1;
    g.beginPath(); g.moveTo(x, top); g.lineTo(x, s ? h : h - (h - band) * 0.25); g.stroke();
  });
  // the scenes: blocks along the top, a preview of suggested cuts drawn dashed over them
  const lengths = P.drag || P.lengths, starts = absStarts(lengths);
  g.font = `12px ${getComputedStyle(cv).fontFamily || "sans-serif"}`; g.textBaseline = "middle";
  lengths.forEach((l, i) => {
    const x0 = absX(P, starts[i], w), x1 = absX(P, starts[i] + absFrames(l) / 30, w), s = P.scenes[i];
    g.fillStyle = i % 2 ? line : panel; g.fillRect(x0, 2, Math.max(1, x1 - x0 - 1), band - 6);
    g.strokeStyle = line; g.lineWidth = 1; g.strokeRect(x0 + 0.5, 2.5, Math.max(1, x1 - x0 - 2), band - 7);
    g.fillStyle = s.fixed ? muted : text;
    if (x1 - x0 > 30) { g.save(); g.beginPath(); g.rect(x0 + 2, 2, x1 - x0 - 6, band - 6); g.clip(); g.fillText(s.name, x0 + 6, band / 2); g.restore(); }
    const edge = Math.round(x1) - 0.5;
    g.strokeStyle = P.sel === i ? accent : s.off_beat && !P.drag ? warn : text; g.lineWidth = P.sel === i ? 3 : 2;
    g.beginPath(); g.moveTo(edge, 0); g.lineTo(edge, h); g.stroke();
  });
  if (P.preview) {
    const ps = absStarts(P.preview);
    g.setLineDash([4, 3]); g.strokeStyle = warn; g.lineWidth = 2;
    P.preview.forEach((l, i) => { const x = Math.round(absX(P, ps[i] + absFrames(l) / 30, w)) - 0.5; g.beginPath(); g.moveTo(x, 0); g.lineTo(x, h); g.stroke(); });
    g.setLineDash([]);
  }
}
// Dragging and keys on the strip's canvas. done(lengths) saves (after a drag ends, or a moment after the last key).
function absWire(P, cv, done) {
  const redraw = () => absDraw(P, cv);
  const edgeAt = (x) => {
    const starts = absStarts(P.lengths), w = cv.clientWidth || 600;
    let best = -1, d = ABS_EDGE;
    P.lengths.forEach((l, i) => { const e = absX(P, starts[i] + absFrames(l) / 30, w), dd = Math.abs(e - x); if (!P.scenes[i].fixed && dd <= d) { d = dd; best = i; } });
    return best;
  };
  const moveEdge = (i, t) => {
    const starts = absStarts(P.drag || P.lengths), lo = starts[i] + 0.5, end = absSnap(P, t, lo);
    const next = (P.drag || P.lengths).slice();
    next[i] = Math.round((end - starts[i]) * 30) / 30;
    P.drag = next; redraw();
  };
  cv.addEventListener("pointerdown", (e) => {
    const x = e.offsetX, i = edgeAt(x);
    if (i < 0) return;
    P.sel = i; P.drag = P.lengths.slice(); cv.setPointerCapture?.(e.pointerId); redraw();
    const move = (m) => moveEdge(i, absT(P, m.offsetX, cv.clientWidth || 600));
    const up = () => { cv.removeEventListener("pointermove", move); cv.removeEventListener("pointerup", up); const d = P.drag; P.drag = null; if (d && d.some((l, k) => Math.abs(l - P.lengths[k]) > 1e-3)) done(d); else redraw(); };
    cv.addEventListener("pointermove", move); cv.addEventListener("pointerup", up);
  });
  cv.addEventListener("pointermove", (e) => { if (!P.drag) cv.style.cursor = edgeAt(e.offsetX) >= 0 ? "ew-resize" : "default"; });
  let wait = 0;
  cv.addEventListener("keydown", (e) => {
    const movable = P.scenes.map((s, i) => (s.fixed ? -1 : i)).filter((i) => i >= 0);
    if (!movable.length) return;
    if (e.key === "Tab") return;
    if (P.sel == null || !movable.includes(P.sel)) P.sel = movable[0];
    if (e.key === "[" || e.key === "]") { const k = movable.indexOf(P.sel) + (e.key === "]" ? 1 : -1); P.sel = movable[(k + movable.length) % movable.length]; redraw(); e.preventDefault(); return; }
    if (e.key !== "ArrowLeft" && e.key !== "ArrowRight") return;
    e.preventDefault();
    const cur = P.drag || P.lengths, starts = absStarts(cur), end = starts[P.sel] + absFrames(cur[P.sel]) / 30;
    const list = P.snap === "strong" ? P.strong : P.beats, step = P.snap === "off" || !list.length ? (e.key === "ArrowRight" ? 1 / 30 : -1 / 30) : 0;
    const to = step ? end + step : (e.key === "ArrowRight" ? list.find((b) => b > end + 1 / 60) : [...list].reverse().find((b) => b < end - 1 / 60));
    if (to == null) return;
    moveEdge(P.sel, to);
    clearTimeout(wait);
    wait = setTimeout(() => { const d = P.drag; P.drag = null; if (d) done(d); }, 700);
  });
  new ResizeObserver(redraw).observe(cv);
  redraw();
}

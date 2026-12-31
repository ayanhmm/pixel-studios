// ---- Audio bridge: drawing the beat tool. The song's wave across the canvas, a line at each beat (a strong beat's line
// taller and bolder), the chosen beat picked out, and the moving line while it plays. Colours come from the studio's own
// variables, read each time it draws, so light, dark and any colour theme look right.
const abColour = (el, name, dflt) => getComputedStyle(el).getPropertyValue(name).trim() || dflt;
// The canvas's x of a time, and the time of an x, for the part of the song on screen.
const abX = (T, t, w) => ((t - T.from) / T.span) * w;
const abT = (T, x, w) => T.from + (x / w) * T.span;
function abDraw(T, cv) {
  cv.redrawColours = () => abDraw(T, cv);   // (2026-12-30) drawn again when the studio's colours change
  const dpr = window.devicePixelRatio || 1, w = cv.clientWidth || 600, h = cv.clientHeight || 140;
  if (cv.width !== Math.round(w * dpr) || cv.height !== Math.round(h * dpr)) { cv.width = Math.round(w * dpr); cv.height = Math.round(h * dpr); }
  const g = cv.getContext("2d");
  if (!g) return;
  g.setTransform(dpr, 0, 0, dpr, 0, 0);
  g.clearRect(0, 0, w, h);
  const text = abColour(cv, "--text", "#222"), muted = abColour(cv, "--muted", "#888"), accent = abColour(cv, "--accent", "#36c"), line = abColour(cv, "--line", "#ccc"), warn = abColour(cv, "--warn", "#c80");
  const mid = h / 2;
  // the wave: one bar per pixel, its loudest moment
  g.fillStyle = muted;
  g.globalAlpha = 0.55;
  const { peaks = [], rate = 100 } = T.wave || {};
  for (let x = 0; x < w; x++) {
    const a = Math.floor(abT(T, x, w) * rate), z = Math.max(a + 1, Math.floor(abT(T, x + 1, w) * rate));
    let p = 0;
    for (let i = Math.max(0, a); i < Math.min(peaks.length, z); i++) p = Math.max(p, peaks[i]);
    const ph = (p / 100) * (h * 0.42);
    if (ph > 0.5) g.fillRect(x, mid - ph, 1, ph * 2);
  }
  g.globalAlpha = 1;
  g.fillStyle = line;
  g.fillRect(0, mid, w, 1);
  // the beats
  T.beats.forEach((b, i) => {
    if (b.t < T.from - 0.05 || b.t > T.from + T.span + 0.05) return;
    const x = Math.round(abX(T, b.t, w)) + 0.5, tall = b.s ? h : h * 0.55, top = (h - tall) / 2;
    g.strokeStyle = i === T.sel ? warn : b.s ? text : accent;
    g.lineWidth = i === T.sel ? 3 : b.s ? 2 : 1;
    g.beginPath(); g.moveTo(x, top); g.lineTo(x, top + tall); g.stroke();
  });
  // where it's playing
  if (T.at != null && T.at >= T.from && T.at <= T.from + T.span) {
    const x = Math.round(abX(T, T.at, w)) + 0.5;
    g.strokeStyle = warn; g.lineWidth = 1; g.setLineDash([4, 3]);
    g.beginPath(); g.moveTo(x, 0); g.lineTo(x, h); g.stroke();
    g.setLineDash([]);
  }
}
// The beat under an x (within 6 pixels), or -1.
function abHit(T, x, w) {
  let best = -1, gap = 7;
  T.beats.forEach((b, i) => { const d = Math.abs(abX(T, b.t, w) - x); if (d < gap) { gap = d; best = i; } });
  return best;
}
// Words for the screen reader and the hover help: where the view is, and the chosen beat.
function abSay(T) {
  const n = T.beats.length, s = T.sel >= 0 ? T.beats[T.sel] : null;
  return s ? `Beat ${T.sel + 1} of ${n}, at ${s.t.toFixed(2)} s${s.s ? ", a strong beat" : ""}` : n ? `${n} beats. Choose one with the arrow keys.` : "No beats yet.";
}
// The canvas's mouse and keys. Click a line to choose it (or a gap to play from there), drag it to move it, double-click a
// gap to add a beat. Keys: ← → choose the beat before or after, Shift with them moves it by 10 ms, Delete, S strong or not,
// A add, T tap along, Space play or pause, ⌘Z undo, ⇧⌘Z redo.
function abWireCanvas(cv, T, dur, k) {
  let drag = null;
  const xOf = (e) => e.clientX - cv.getBoundingClientRect().left, w = () => cv.clientWidth || 600;
  cv.addEventListener("pointerdown", (e) => {
    cv.focus();
    const x = xOf(e), i = abHit(T, x, w());
    if (i >= 0) { T.sel = i; drag = { i, moved: false }; cv.setPointerCapture?.(e.pointerId); }
    else { T.sel = -1; if (!k.playing()) T.at = Math.max(0, Math.min(dur, abT(T, x, w()))); }
    k.draw();
  });
  cv.addEventListener("pointermove", (e) => {
    if (!drag) return;
    const t = abT(T, xOf(e), w());
    if (!drag.moved) { drag.moved = true; k.change(() => abMove(T.beats, drag.i, t, dur)); } else { abMove(T.beats, drag.i, t, dur); k.draw(); }
  });
  const up = () => { if (drag?.moved) k.changed(); drag = null; };
  cv.addEventListener("pointerup", up);
  cv.addEventListener("pointercancel", up);
  cv.addEventListener("dblclick", (e) => {
    const x = xOf(e);
    if (abHit(T, x, w()) >= 0) return;
    k.change(() => { T.sel = abAdd(T.beats, abT(T, x, w()), dur); });
  });
  cv.addEventListener("keydown", (e) => {
    const n = T.beats.length, i = T.sel, key = e.key.toLowerCase(), cmd = e.metaKey || e.ctrlKey;
    let done = true;
    if (cmd && key === "z") (e.shiftKey ? k.redo : k.undo)();
    else if (cmd) done = false;
    else if ((e.key === "ArrowRight" || e.key === "ArrowLeft") && e.shiftKey && i >= 0) k.change(() => abMove(T.beats, i, T.beats[i].t + (e.key === "ArrowRight" ? 0.01 : -0.01), dur));
    else if (e.key === "ArrowRight") k.pick(n ? Math.min(n - 1, i + 1) : -1);
    else if (e.key === "ArrowLeft") k.pick(n ? Math.max(0, i < 0 ? 0 : i - 1) : -1);
    else if ((e.key === "Delete" || e.key === "Backspace") && i >= 0) k.change(() => { T.beats.splice(i, 1); T.sel = Math.min(i, T.beats.length - 1); });
    else if (key === "s" && i >= 0) k.change(() => { T.beats[i].s = !T.beats[i].s; });
    else if (key === "a") k.change(() => { T.sel = abAdd(T.beats, T.at ?? T.from + T.span / 2, dur); });
    else if (key === "t") k.tap();
    else if (e.key === " ") k.play();
    else done = false;
    if (done) { e.preventDefault(); e.stopPropagation(); }
  });
  if (window.ResizeObserver) new ResizeObserver(() => k.draw()).observe(cv);
}

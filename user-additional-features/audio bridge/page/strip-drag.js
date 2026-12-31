// ---- Audio bridge: the mouse and keys on the picture. A press on a scene chooses it; on the seconds it moves the playing line;
// on a scene's end it drags it, stopping at beats. With the picture focused: [ and ] choose a scene, ← → move its end a beat,
// Space plays. While a choice is being looked at, a drag changes that; otherwise it saves as one step.
const ABS_EDGE = 9;   // how near an end (px) a press must be to drag it
const absHeld = (P, i) => P.scenes[i].fixed || P.D.keep.has(P.scenes[i].id);
const absSnapList = (P) => (P.D.snap === "strong" ? P.strong : P.D.snap === "off" ? [] : P.beats);
// Where a dragged end goes: the nearest beat at least half a second after the scene starts (or anywhere, when nothing stops it).
function absSnap(P, t, lo) {
  let best = null;
  for (const b of absSnapList(P)) if (b >= lo - 1e-9 && (best == null || Math.abs(b - t) < Math.abs(best - t))) best = b;
  return best ?? Math.max(lo, Math.round(t * 30) / 30);
}
function absMoveEnd(P, i, t) {
  const cur = absNow(P), start = absStarts(cur)[i], next = cur.slice();
  next[i] = Math.round((absSnap(P, t, start + 0.5) - start) * 30) / 30;
  P.drag = next;
}
// One beat later or earlier (a frame when nothing stops it).
function absStep(P, i, dir) {
  const cur = absNow(P), start = absStarts(cur)[i], end = start + absFrames(cur[i]) / 30, list = absSnapList(P);
  const to = !list.length ? end + dir / 30 : dir > 0 ? list.find((b) => b > end + 1 / 60) : [...list].reverse().find((b) => b < end - 1 / 60 && b >= start + 0.5);
  if (to != null) absMoveEnd(P, i, to);
}
// A drag or a step is done: part of the choice being looked at, or saved.
function absDone(P, label) {
  const d = P.drag, from = P.D.before ? P.lengths : P.preview || P.lengths;
  P.drag = null;
  if (!d || !d.some((l, k) => Math.abs(l - from[k]) > 1e-3)) return P.say();
  if (P.preview || !P.saved) { P.preview = d; P.D.before = false; return P.say(); }
  P.lengths = d;   // shown at once; drawn again when it is saved
  P.say();
  return absApply(P, d, label);
}
function absChoose1(P, i) {
  P.D.sel = i;
  const v = absView(P), starts = absStarts(absNow(P));
  if (P.D.view && i >= 0 && (starts[i] < v.from || starts[i] > v.from + v.span)) P.D.view = { ...P.D.view, from: Math.max(0, starts[i] - v.span / 4) };
  P.say();
}
function absWire(P) {
  const cv = P.cv, wide = () => cv.clientWidth || 600;
  const at = (x) => absT(absView(P), x, wide());
  const edgeAt = (x) => {
    const lengths = absNow(P), starts = absStarts(lengths), v = absView(P);
    let best = -1, d = ABS_EDGE;
    lengths.forEach((l, i) => { const dd = Math.abs(absX(v, starts[i] + absFrames(l) / 30, wide()) - x); if (!absHeld(P, i) && dd <= d) { d = dd; best = i; } });
    return best;
  };
  const sceneAt = (x) => { const lengths = absNow(P), starts = absStarts(lengths), t = at(x); return lengths.findIndex((l, i) => t >= starts[i] && t < starts[i] + l); };
  const follow = (move, up) => {
    const end = () => { cv.removeEventListener("pointermove", move); cv.removeEventListener("pointerup", end); cv.removeEventListener("pointercancel", end); up?.(); };
    cv.addEventListener("pointermove", move); cv.addEventListener("pointerup", end); cv.addEventListener("pointercancel", end);
  };
  cv.addEventListener("pointerdown", (e) => {
    if (e.button) return;
    cv.setPointerCapture?.(e.pointerId);
    const ruler = e.offsetY < ABS_LANES.ruler, i = ruler ? -1 : edgeAt(e.offsetX);
    if (ruler) { const seek = (m) => P.seek(Math.max(0, at(m.offsetX))); seek(e); return follow(seek); }
    if (i < 0) return absChoose1(P, sceneAt(e.offsetX));
    absStop(); P.D.sel = i; P.host.dataset.keepPage = "";
    P.hold = absView(P);   // the picture keeps still while an end is dragged
    P.D.view = P.D.view || { from: 0, span: P.hold.whole };
    const all = P.hold.span >= P.hold.whole - 0.01;
    follow((m) => { absMoveEnd(P, i, at(m.offsetX)); absChosen(P); absDraw(P); }, () => { delete P.host.dataset.keepPage; if (all) P.D.view = null; absDone(P, "Moved a scene's end to a beat"); });
  });
  cv.addEventListener("pointermove", (e) => { if (!P.drag) cv.style.cursor = e.offsetY < ABS_LANES.ruler ? "pointer" : edgeAt(e.offsetX) >= 0 ? "ew-resize" : "pointer"; });
  cv.addEventListener("wheel", (e) => {   // sideways: along the video, when zoomed in
    if (!P.D.view || Math.abs(e.deltaX) <= Math.abs(e.deltaY)) return;
    e.preventDefault();
    const v = absView(P);
    P.D.view = { span: v.span, from: Math.max(0, v.from + (e.deltaX / wide()) * v.span) }; absDraw(P);
  }, { passive: false });
  P.host.querySelector(".abs-where").oninput = (e) => { const v = absView(P); P.D.view = { span: v.span, from: (Number(e.target.value) / 1000) * (v.whole - v.span) }; absDraw(P); };
  let wait = 0;
  cv.addEventListener("keydown", (e) => {
    const n = P.scenes.length, i = P.D.sel;
    if (e.metaKey || e.ctrlKey || e.altKey || !n) return;
    if (e.key === " ") { e.preventDefault(); return P.press.play(); }
    if (e.key === "[" || e.key === "]") { e.preventDefault(); return absChoose1(P, i < 0 ? 0 : (i + (e.key === "]" ? 1 : n - 1)) % n); }
    if (e.key !== "ArrowLeft" && e.key !== "ArrowRight") return;
    e.preventDefault();
    if (i < 0 || absHeld(P, i)) return absChoose1(P, i < 0 ? 0 : i);
    absStep(P, i, e.key === "ArrowRight" ? 1 : -1); absChosen(P); absDraw(P);
    clearTimeout(wait); wait = setTimeout(() => absDone(P, "Moved a scene's end to a beat"), 700);
  });
  new ResizeObserver(() => absDraw(P)).observe(cv);
}

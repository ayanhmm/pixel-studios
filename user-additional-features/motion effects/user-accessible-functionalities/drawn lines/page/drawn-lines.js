// ---- Motion effects → Drawn lines (2026-12-12): a line drawn on with the text, as if by a pen: an underline, a
// highlighter stroke, a strike-through or a scribble under each line of the text, or a box or a circle round all of it.
// It starts once the text is all in (in captions, with each group of words as it is said). Its timing is baked into
// keyframes, so a frame depends only on its time.
//  - Underline, Highlight, Strike, Scribble: the inline text's own background, one copy on each line it wraps onto
//    (box-decoration-break: clone), growing from the left (background-size). A text over three lines gets three lines.
//  - Box, Circle: an SVG round the whole text, uncovered by a sweep round its middle (clip-path), so the stroke keeps
//    its width however the box is stretched (vector-effect: non-scaling-stroke) and nothing depends on the path's length.

// band: how tall the line is (em) and where it sits (background-position y); paint(c): its CSS image in colour c.
const MFX_LINES = {
  "Underline": { band: [0.09, "100%"], paint: (c) => `linear-gradient(${c},${c})` },
  "Highlight": { band: [0.62, "78%"], paint: (c) => `linear-gradient(${c}73,${c}73)` },   // (45% see-through, under the letters)
  "Strike": { band: [0.08, "58%"], paint: (c) => `linear-gradient(${c},${c})` },
  "Scribble": { band: [0.3, "100%"], paint: (c) => `repeating-linear-gradient(115deg,transparent 0 .05em,${c} .05em .12em,transparent .12em .22em)` },   // (the pattern keeps its size as it grows)
  "Box": { d: "M3 4 L97 3 L98 96 L2 97 Z", w: 0.07 },
  "Circle": { d: null, w: 0.08 },   // (an oval, a little more than once round, like a pen)
};
const mfxOval = () => { const pts = []; for (let i = 0; i <= 60; i++) { const a = -Math.PI * 0.75 + (i / 60) * Math.PI * 2.08; pts.push({ x: 50 + 54 * Math.cos(a) * (1 + 0.04 * (i / 60)), y: 50 + 58 * Math.sin(a) }); } return mfxPathD(pts, false, 1); };
// The part of a box uncovered after a share p of a sweep round its middle, starting up and to the left (where the box
// and the oval start), as a polygon of always the same number of points (so it moves smoothly between keyframes).
const mfxSweep = (p) => {
  const pts = ["50% 50%"], from = -Math.PI * 0.78, n = 16;
  for (let i = 0; i <= n; i++) { const a = from + (p * Math.PI * 2.1) * (i / n); pts.push(`${mfxNum(50 + 160 * Math.cos(a), 1)}% ${mfxNum(50 + 160 * Math.sin(a), 1)}%`); }
  return `clip-path:polygon(${pts.join(",")})`;
};

(globalThis.mfxRegister || ((e) => (globalThis.MFX_WAITING ||= []).push(e)))({   // (see core/registry.js)
  id: "drawn-lines", pic: "pen", name: "Drawn lines", order: 20, parts: ["big_text", "captions"],
  looks: Object.keys(MFX_LINES).map((n) => ({ name: n, settings: { fx_line: n } })),
  wrap(ctx, part, info, html) {
    const kind = mfxVal(ctx, part, "fx_line", "None"), L = mfxPick(MFX_LINES, kind);
    if (!L) return null;
    const colour = /^#[0-9a-f]{6}$/i.test(mfxVal(ctx, part, "fx_line_colour", "")) ? mfxVal(ctx, part, "fx_line_colour") : "#ff5a5f";
    const time = mfxNumOf(ctx, part, "fx_line_time", 0.6), ease = mfxEase("Smooth");
    // once the text is all in (ends: when the last of it has come in); in captions, inside the group's own time
    let at = Math.max(info.start + (part === "captions" ? 0.1 : 0), (info.ends ?? info.start) - 0.25);
    if (part === "captions" && Number.isFinite(info.end)) at = Math.max(info.start, Math.min(at, info.end - time));
    if (L.band) {
      const [h, y] = L.band, name = mfxKeyframes(ctx, `dl-${kind.toLowerCase()}`, mfxBake((p) => `background-size:${mfxNum(ease(p) * 100, 2)}% ${h}em`, 20));
      return `<span style="background-image:${L.paint(colour)};background-repeat:no-repeat;background-position:0 ${y};background-size:0% ${h}em;-webkit-box-decoration-break:clone;box-decoration-break:clone;animation:${mfxAnim(name, time, at)}">${html}</span>`;
    }
    const name = mfxKeyframes(ctx, "dl-sweep", mfxBake((p) => mfxSweep(ease(p)), 32));
    const svg = `<svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true" style="position:absolute;left:-.45em;top:-.25em;width:calc(100% + .9em);height:calc(100% + .5em);overflow:visible;pointer-events:none;animation:${mfxAnim(name, time, at)}"><path d="${L.d || mfxOval()}" fill="none" stroke="${colour}" stroke-linecap="round" stroke-linejoin="round" vector-effect="non-scaling-stroke" style="stroke-width:${L.w}em"/></svg>`;
    return `<span style="position:relative;display:inline-block;isolation:isolate">${html}${svg}</span>`;
  },
});

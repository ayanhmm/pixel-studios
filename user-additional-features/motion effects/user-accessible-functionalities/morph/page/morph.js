// ---- Motion effects → Morph (2026-12-12): a shape behind the big text (a circle, a star, a heart, a speech
// bubble…) that pops in and then melts into another shape. Both outlines are resampled to the same number of evenly
// spaced points, turned to go the same way round, started at the point that keeps every point's journey shortest, and
// blended. The blend is baked into keyframes of the path's d (path("…")), so a frame depends only on its time. Written
// here after the idea of Anime.js's morphTo (MIT); no code of it is used. The studio's ◐ morphs (look filters in a
// scene's Images tab) are something else and stay as they are.

const MFX_MORPH_POINTS = 48;
const mfxRing = (n, r) => Array.from({ length: n }, (_, i) => { const a = -Math.PI / 2 + (i / n) * Math.PI * 2, k = r(i, a); return { x: 50 + 50 * k * Math.cos(a), y: 50 + 50 * k * Math.sin(a) }; });
// The outlines, in a 0–100 box, starting at the top and going clockwise.
const MFX_SHAPES = {
  "Circle": () => mfxRing(96, () => 1),
  "Square": () => { const s = [[8, 8], [92, 8], [92, 92], [8, 92]], out = []; s.forEach((p, i) => { const q = s[(i + 1) % 4]; for (let k = 0; k < 24; k++) out.push({ x: p[0] + (q[0] - p[0]) * k / 24, y: p[1] + (q[1] - p[1]) * k / 24 }); }); return out.slice(12).concat(out.slice(0, 12)); },
  "Star": () => mfxRing(10, (i) => (i % 2 ? 0.45 : 1)),
  "Heart": () => Array.from({ length: 120 }, (_, i) => { const t = Math.PI + (i / 120) * Math.PI * 2; return { x: 50 + 3 * 16 * Math.sin(t) ** 3, y: 46 - 3 * (13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)) }; }),
  "Burst": () => mfxRing(24, (i) => (i % 2 ? 0.72 : 1)),
  "Blob": () => mfxRing(96, (i, a) => 0.86 + 0.08 * Math.sin(3 * a + 0.5) + 0.06 * Math.cos(5 * a)),
  "Speech bubble": () => [[10, 8], [90, 8], [96, 14], [96, 70], [90, 76], [44, 76], [24, 96], [30, 76], [10, 76], [4, 70], [4, 14]].map(([x, y]) => ({ x, y })),
};
// A shape as MFX_MORPH_POINTS points (the same shape always gives the same points).
const mfxShape = (name) => mfxResample(MFX_SHAPES[name](), MFX_MORPH_POINTS);

(globalThis.mfxRegister || ((e) => (globalThis.MFX_WAITING ||= []).push(e)))({   // (see core/registry.js)
  id: "morph", pic: "morph", name: "Morph", order: 30, parts: ["big_text"],
  looks: [["Circle", "Star"], ["Blob", "Heart"], ["Square", "Circle"], ["Burst", "Speech bubble"], ["Speech bubble", "Stays the same"]].map(([a, b]) => ({ name: b === "Stays the same" ? a : `${a} to ${b}`, settings: { fx_shape: a, fx_shape_to: b } })),
  wrap(ctx, part, info, html) {
    const from = mfxVal(ctx, part, "fx_shape", "None");
    if (!mfxPick(MFX_SHAPES, from)) return null;
    const to0 = mfxVal(ctx, part, "fx_shape_to", "Stays the same"), to = mfxPick(MFX_SHAPES, to0) && to0 !== from ? to0 : "";
    const colour = /^#[0-9a-f]{6}$/i.test(mfxVal(ctx, part, "fx_shape_colour", "")) ? mfxVal(ctx, part, "fx_shape_colour") : "#2b2d42";
    const time = mfxNumOf(ctx, part, "fx_morph_time", 1.2), a = mfxShape(from), pop = mfxEase("Back"), melt = mfxEase("Smooth");
    const anims = [mfxAnim(mfxKeyframes(ctx, "mo-pop", mfxBake((p) => `scale:${mfxNum(Math.max(0, pop(p)))}`, 16)), 0.5, info.start)];
    let d = mfxPathD(a);
    if (to) {
      const b = mfxAlign(a, mfxShape(to));
      anims.push(mfxAnim(mfxKeyframes(ctx, `mo-${from}-${to}`.replace(/[^a-z0-9-]/gi, "").toLowerCase(), mfxBake((p) => `d:path("${mfxPathD(mfxBlendPts(a, b, melt(p)), true, 1)}")`, 16)), time, Math.max(info.start + 0.6, info.ends)));
    }
    const svg = `<svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true" style="position:absolute;left:-.6em;top:-.45em;width:calc(100% + 1.2em);height:calc(100% + .9em);overflow:visible;z-index:-1;pointer-events:none;animation:${anims[0]}"><path d="${d}" fill="${colour}"${anims[1] ? ` style="animation:${anims[1]}"` : ""}/></svg>`;
    return `<span style="position:relative;display:inline-block;isolation:isolate">${svg}${html}</span>`;
  },
});

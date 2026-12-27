// ---- Video styles → Minimal Counter Story (2026-12-27): a scene as a clean, flat explainer built round one number.
// The background becomes one plain colour with a few simple shapes (circles and blocks) on it, the cast and things can
// become flat shapes of one colour, and the big text becomes a very large, heavy number or word in the accent colour.
// The movement jumps 15 (or 10) times a second. Captions stay clear above it. Every shape comes from the seed.
const MC_FIGURES = { "As they are": "", "Flat dark shapes": "brightness(0)", "Flat light shapes": "brightness(0) invert(1)" };

(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "minimal-counter-story",
  frames: (set) => vstMovement(set.movement),
  look(ctx, set, seed) {
    const P = SCENE_PART_CLASSES, S_ = ctx.S_, r = vstNumbers(seed), n = Math.round(set.shapes);
    // a few circles and rounded blocks in the accent colour, faint, in places from the seed
    const shapes = Array.from({ length: n }, () => {
      const x = vstRound(r() * 100, 1), y = vstRound(r() * 100, 1), size = vstRound(8 + r() * 22, 1), a = vstRound(0.12 + r() * 0.16, 2), tint = `color-mix(in srgb,${set.accent} ${Math.round(a * 100)}%,transparent)`;
      return r() < 0.5 ? `radial-gradient(circle at ${x}% ${y}%,${tint} 0 ${size / 2}cqh,transparent ${size / 2 + 0.1}cqh)`
        : `linear-gradient(${tint},${tint}) ${x}% ${y}%/${size}cqh ${vstRound(size * (0.4 + r() * 0.6), 1)}cqh no-repeat`;
    });
    const out = { css: "", cam: "", camAnims: [], over: "", root: "vst-minimal-counter-story" };
    // the plain background: one colour and the shapes, over the scene's own picture and its moving parts
    out.css = `${S_} ${P.background}{background:${[...shapes, set.background].join(",")}!important;filter:none!important}${S_} ${P.background}>*,${S_} ${P.elements}{visibility:hidden}`;
    if (vstBackgroundLeft(ctx, 0)) {   // (a 3D scene: its people are in it, so it stays, paler, on the plain colour)
      out.css = `${S_} ${P.background}{opacity:${vstBackgroundLeft(ctx, 0)};filter:saturate(.7) brightness(1.1)!important}`;
      out.cam = `background:${set.background};`;
    }
    const flat = MC_FIGURES[set.figures] || "";
    if (flat) out.css += `${S_} ${P.cast},${S_} ${P.things}{filter:${flat}}`;
    // the big text: a very large heavy number or word, with figures that all take the same width (so a count lines up)
    // The size is the template's own times Big text size, but never so large that its longest word leaves the picture.
    const own = Number(ctx.num?.("big_text", "size", 6)) || 6, big = vstRound(own * (1 + set.number_size / 100 * 1.5), 2), longest = Math.max(1, ...String(ctx.content?.text || "").split(/\s+/).map((w) => w.length));
    out.css += `${S_} ${P.bigText}{color:${set.accent}!important;background:none!important;font-family:'Helvetica Neue',Arial,sans-serif!important;font-weight:900!important;font-size:min(${big}cqh,${vstRound(86 / (longest * 0.6), 2)}cqw)!important;font-variant-numeric:tabular-nums;letter-spacing:-.02em;line-height:1;text-shadow:none!important;-webkit-text-stroke:0!important}`;
    out.css += vstCaptionEdge(S_);
    out.over = `<div class="vst-look" style="position:absolute;inset:0;pointer-events:none"></div>`;
    return out;
  },
});

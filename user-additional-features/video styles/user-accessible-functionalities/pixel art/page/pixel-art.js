// ---- Video styles → Pixel Art (2026-12-27): a scene as an old game screen. The pictures (background, cast and things)
// are drawn in big square pixels and a small set of colours, the big text in a blocky letter, and the movement can jump
// 10 or 15 times a second. Captions stay clear above it. Nothing here changes from frame to frame by chance.
//
// The pixels: an SVG filter that takes one colour from the middle of each square and spreads it over the square. Its
// sizes are parts of the picture (objectBoundingBox), not screen pixels, so a small preview and the made video have the
// same number of pixels. A square needs the picture's shape, so there is one filter for a wide picture, one for a
// square one and one for a tall one, and the scene's own frame (a size container) picks which.
const PX_SHAPES = [["wide", 16 / 9, ""], ["square", 1, "(aspect-ratio < 1.4)"], ["tall", 9 / 16, "(aspect-ratio < 0.8)"]];

(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "pixel-art",
  frames: (set) => vstMovement(set.movement),
  look(ctx, set, seed) {
    const P = SCENE_PART_CLASSES, S_ = ctx.S_, down = Math.round(set.pixels), levels = Math.round(set.colours);
    const steps = Array.from({ length: levels }, (_, i) => vstRound(i / (levels - 1), 3)).join(" ");
    const at = vstNumbers(seed)(), filter = (name, ratio) => {   // (the Variation moves where in each square its colour is taken)
      const fy = 1 / down, fx = fy / ratio, f = (x) => vstRound(x, 6);   // one square, as a part of the picture's width and height
      return `<filter id="${ctx.id}-vst-px-${name}" x="0" y="0" width="1" height="1" primitiveUnits="objectBoundingBox" color-interpolation-filters="sRGB">`
        + `<feFlood x="${f(fx * (0.2 + at * 0.6))}" y="${f(fy * (0.2 + at * 0.6))}" width="${f(fx / 8)}" height="${f(fy / 8)}" flood-color="#000"/>`
        + `<feComposite width="${f(fx)}" height="${f(fy)}"/><feTile result="dots"/><feComposite in="SourceGraphic" in2="dots" operator="in"/>`
        + `<feMorphology operator="dilate" radius="${f(fx / 2)} ${f(fy / 2)}"/>`
        + `<feComponentTransfer><feFuncR type="discrete" tableValues="${steps}"/><feFuncG type="discrete" tableValues="${steps}"/><feFuncB type="discrete" tableValues="${steps}"/></feComponentTransfer></filter>`;
    };
    const defs = `<svg width="0" height="0" style="position:absolute" aria-hidden="true">${PX_SHAPES.map(([n, r]) => filter(n, r)).join("")}</svg>`;
    const pick = PX_SHAPES.map(([n, , q]) => { const rule = `${S_} ${P.pictures}{filter:url(#${ctx.id}-vst-px-${n}) saturate(${vstRound(set.saturation / 100 * 2, 2)})!important}`; return q ? `@container ${q}{${rule}}` : rule; }).join("");
    const out = { css: pick, cam: "", camAnims: [], over: defs, root: "vst-pixel-art" };
    if (set.block_letters) out.css += `${S_} ${P.bigText}{font-family:'Courier New',Courier,monospace!important;font-weight:700!important;letter-spacing:.06em;text-transform:uppercase;text-shadow:.08em .08em 0 #000!important;-webkit-text-stroke:0!important}`;
    const lines = set.scanlines ? `background:repeating-linear-gradient(transparent 0 ${vstRound(50 / down, 3)}%,rgba(0,0,0,.18) ${vstRound(50 / down, 3)}% ${vstRound(100 / down, 3)}%)` : "";
    out.over += `<div class="vst-look" style="position:absolute;inset:0;pointer-events:none;${lines}"></div>`;
    return out;
  },
});

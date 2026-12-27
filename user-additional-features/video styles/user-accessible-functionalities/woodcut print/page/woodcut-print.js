// ---- Video styles → Woodcut Print (2026-12-27): a scene as a print cut in wood. The pictures lose their colours and keep
// only a few ink shades (from the ink colour to the paper colour, nothing in between), the darks get carved lines across
// them, the characters can be printed in a second ink, and the paper's grain shows through. The movement jumps 10 (or 15)
// times a second. Captions stay clear above it. The lines' angle and the paper come from the seed.
const wcRgb = (h) => { const m = /^#?([0-9a-f]{6})$/i.exec(h || ""); const n = m ? parseInt(m[1], 16) : 0; return [n >> 16 & 255, n >> 8 & 255, n & 255].map((x) => x / 255); };

(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "woodcut-print",
  frames: (set) => vstMovement(set.movement),
  look(ctx, set, seed) {
    const P = SCENE_PART_CLASSES, S_ = ctx.S_, r = vstNumbers(seed), L = Math.max(2, Math.min(4, Math.round(set.shades)));
    // a filter that turns a picture grey, keeps L shades and paints them from one ink to the paper
    const filter = (name, inkHex) => {
      const ink = wcRgb(inkHex), paper = wcRgb(set.paper);
      const tbl = (c) => Array.from({ length: L }, (_, k) => vstRound(ink[c] + (paper[c] - ink[c]) * k / (L - 1), 3)).join(" ");
      return `<filter id="${ctx.id}-vst-wc-${name}" color-interpolation-filters="sRGB">`
        + `<feColorMatrix type="matrix" values=".3 .59 .11 0 0 .3 .59 .11 0 0 .3 .59 .11 0 0 0 0 0 1 0"/>`
        + `<feComponentTransfer>${["R", "G", "B"].map((c) => `<feFunc${c} type="gamma" exponent=".62"/>`).join("")}</feComponentTransfer>`   // (lighter first: most pictures are darker than half, and came out as one block of ink)
        + `<feComponentTransfer><feFuncR type="linear" slope="${vstRound(1 + set.contrast / 100, 2)}" intercept="${vstRound(-set.contrast / 200, 2)}"/><feFuncG type="linear" slope="${vstRound(1 + set.contrast / 100, 2)}" intercept="${vstRound(-set.contrast / 200, 2)}"/><feFuncB type="linear" slope="${vstRound(1 + set.contrast / 100, 2)}" intercept="${vstRound(-set.contrast / 200, 2)}"/></feComponentTransfer>`
        + `<feComponentTransfer><feFuncR type="discrete" tableValues="${tbl(0)}"/><feFuncG type="discrete" tableValues="${tbl(1)}"/><feFuncB type="discrete" tableValues="${tbl(2)}"/></feComponentTransfer>`
        + `</filter>`;
    };
    const second = set.second_ink;
    const defs = `<svg width="0" height="0" style="position:absolute" aria-hidden="true">${filter("ink", set.ink)}${second ? filter("second", set.second_colour) : ""}</svg>`;
    // one ink: over the whole picture. Two: on each part by itself, since a filter over everything would turn the second ink back into the first
    const print = (name) => `filter:url(#${ctx.id}-vst-wc-${name})`, rim = vstOutline(0.22, set.paper);   // (a rim of bare paper round each figure, as a carver leaves)
    const rules = second ? [`${S_} ${P.background},${S_} ${P.elements}{${print("ink")}!important}`, `${S_} ${P.things}{${print("ink")} ${rim}}`, `${S_} ${P.cast}{${print("second")} ${rim}}`]
      : [`${S_} ${P.pictures}{${print("ink")}!important}`, `${S_} ${P.cast},${S_} ${P.things}{filter:${rim}}`];
    rules.push(vstCaptionEdge(S_));
    // the big text on a slip of paper: ink on ink can't be read
    rules.push(`${S_} ${P.bigText}{background:${set.paper}!important;padding:.3em .4em;font-family:Georgia,'Times New Roman',serif!important;font-weight:700!important;color:${set.ink}!important;text-shadow:none!important;-webkit-text-stroke:0!important;letter-spacing:.02em}`);
    // the carved lines: thin paper-coloured lines laid over the darks only (multiply would darken the paper; screen lightens the darks)
    const angle = Math.round(-30 + r() * 60), gap = vstRound(0.9 - set.lines / 100 * 0.5, 3), w = vstRound(gap * 0.22, 3);
    const lines = set.lines > 0 ? `<div class="vst-wc-lines" style="position:absolute;inset:0;background:repeating-linear-gradient(${angle}deg,transparent 0 ${gap}cqh,${set.paper} ${gap}cqh ${vstRound(gap + w, 3)}cqh);mix-blend-mode:lighten;opacity:${vstRound(0.15 + set.lines / 100 * 0.4, 2)}"></div>` : "";
    const grain = `<div style="position:absolute;inset:0;background-image:${vstPaperImage(seed, 0.4)};background-size:420px 420px;mix-blend-mode:multiply;opacity:.6"></div>`;
    return { css: rules.join(""), cam: `background:${set.paper};`, camAnims: [], over: `${defs}<div class="vst-look" style="position:absolute;inset:0;pointer-events:none">${lines}${grain}</div>`, root: "vst-woodcut-print" };
  },
});

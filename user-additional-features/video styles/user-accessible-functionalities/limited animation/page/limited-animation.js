// ---- Video styles → Limited Animation (2026-12-27): a scene as quick TV cartoon animation. Each pose is held for two
// or three pictures (15 or 10 a second), the cast and things get a bold outline, colours go flat in a few bands, and
// speed lines can rush across the picture. Captions stay clear above it. Every frame comes from the scene's time and
// its seed.
(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "limited-animation",
  frames: (set) => vstMovement(set.movement),
  look(ctx, set, seed) {
    const P = SCENE_PART_CLASSES, S_ = ctx.S_, fps = vstMovement(set.movement) || 10, n = 6, loop = (n / fps).toFixed(3);
    const kf = (name, body) => { const nm = `${ctx.id}-vst-la-${name}`; ctx.kf.push(`@keyframes ${nm}{${body}}`); return `${nm} ${loop}s linear 0s infinite both`; };
    const line = vstRound(set.outline / 100 * 0.5, 3), bands = Math.round(set.bands), fid = `${ctx.id}-vst-la-flat`;
    // flat colour: each channel cut into a few bands (an SVG filter in the scene itself); 9 leaves the colours alone. The
    // Variation moves each band's shade a little, from the seed.
    const shade = vstNumbers(seed + 9), steps = Array.from({ length: bands }, (_, i) => vstRound(Math.min(1, Math.max(0, i / (bands - 1) + (shade() - 0.5) * 0.06)), 3)).join(" ");
    const defs = bands < 9 ? `<svg width="0" height="0" style="position:absolute" aria-hidden="true"><filter id="${fid}" color-interpolation-filters="sRGB"><feComponentTransfer><feFuncR type="discrete" tableValues="${steps}"/><feFuncG type="discrete" tableValues="${steps}"/><feFuncB type="discrete" tableValues="${steps}"/></feComponentTransfer></filter></svg>` : "";
    // the outline: four sharp shadows of the outline's colour, one on each side
    const o = `${line}cqh`, outline = line > 0 ? [`${o} 0`, `-${o} 0`, `0 ${o}`, `0 -${o}`].map((d) => `drop-shadow(${d} 0 ${set.outline_colour})`).join(" ") : "";
    const out = { css: "", cam: `filter:${defs ? `url(#${fid}) ` : ""}saturate(${vstRound(0.4 + set.colour / 100 * 1.2, 2)}) contrast(1.08);`, camAnims: [], over: "", root: "vst-limited-animation" };
    if (outline) out.css = `${S_} ${P.cast},${S_} ${P.things}{filter:${outline}}`;
    let speed = "";
    if (set.speed_lines) {
      // thin light streaks across the picture, in other places on each frame
      const lines = vstFrameLoop(seed, n, (i, r) => `background-position:0 ${vstRound(r() * 100, 1)}%,0 ${vstRound(r() * 100, 1)}%,0 ${vstRound(r() * 100, 1)}%`);
      speed = `<div class="vst-la-speed" style="position:absolute;inset:0;background-image:linear-gradient(transparent 49%,rgba(255,255,255,.55) 50%,transparent 51%),linear-gradient(transparent 49.5%,rgba(255,255,255,.4) 50%,transparent 50.5%),linear-gradient(transparent 49%,rgba(255,255,255,.5) 50%,transparent 51%);background-size:100% 17%,100% 23%,100% 31%;opacity:.6;animation:${kf("speed", lines)}"></div>`;
    }
    out.over = `${defs}<div class="vst-look" style="position:absolute;inset:0;pointer-events:none">${speed}</div>`;
    return out;
  },
});

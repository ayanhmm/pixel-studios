// ---- Video styles → Stop Motion Play (2026-12-27): a scene as a little stop-motion film made on a table. The movement
// jumps 10 (or 15) times a second, the whole picture shifts and the light changes a hair on every frame (as when each
// frame is a new photo), the characters and things stand a little crooked (each its own way) and get a clay or felt
// surface, and the corners fall into soft shadow, like a small set lit by a lamp. Captions stay clear above it. Every
// jitter comes from the seed and the frame's number.
const SMP_SURFACES = {
  "Clay": (seed, s) => `${vstSvgUrl(`<svg xmlns='http://www.w3.org/2000/svg' width='300' height='300'><filter id='c'><feTurbulence type='fractalNoise' baseFrequency='.012' numOctaves='3' seed='${seed % 1000}'/><feDiffuseLighting lighting-color='#fff' surfaceScale='${vstRound(2 + s * 4, 1)}'><feDistantLight azimuth='225' elevation='55'/></feDiffuseLighting></filter><rect width='300' height='300' filter='url(#c)'/></svg>`)}`,
  "Felt": (seed, s) => vstGrainImage(seed, "dark", 0.3 + s * 0.4),
};

(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "stop-motion-play",
  frames: (set) => vstMovement(set.movement),
  look(ctx, set, seed) {
    const P = SCENE_PART_CLASSES, S_ = ctx.S_, fps = vstMovement(set.movement) || 10, n = 10, loop = (n / fps).toFixed(3), r = vstNumbers(seed);
    const jit = set.jitter / 100, tilt = set.tilt / 100, surf = set.surface_strength / 100;
    const kf = (name, body) => { const nm = `${ctx.id}-vst-smp-${name}`; ctx.kf.push(`@keyframes ${nm}{${body}}`); return `${nm} ${loop}s linear 0s infinite both`; };
    const out = { css: "", cam: "filter:saturate(1.08) contrast(1.04);", camAnims: [], over: "", root: "vst-stop-motion-play" };
    // the photo's shift and light, new on each frame
    if (jit > 0) out.camAnims.push(kf("shift", vstFrameLoop(seed, n, (i, rr) => `translate:${vstRound((rr() - 0.5) * 0.35 * jit, 3)}% ${vstRound((rr() - 0.5) * 0.35 * jit, 3)}%;scale:${vstRound(1 + rr() * 0.004 * jit, 4)}`)));
    // each character and thing a little crooked, its own way (rotate is its own property, so their moves still play)
    const rules = [];
    if (tilt > 0) {
      for (let i = 0; i < 8; i++) rules.push(`${S_} ${P.cast}${i}{rotate:${vstRound((r() - 0.5) * 5 * tilt, 2)}deg}`);
      for (let i = 0; i < 6; i++) rules.push(`${S_} ${P.things}.t${i}{rotate:${vstRound((r() - 0.5) * 7 * tilt, 2)}deg}`);
    }
    rules.push(`${S_} ${P.cast},${S_} ${P.things}{filter:drop-shadow(.4cqh .6cqh .5cqh rgba(20,12,4,.45))}`);
    out.css = rules.join("");
    const make = SMP_SURFACES[set.surface];
    const surface = make && surf > 0 ? `<div class="vst-smp-surface" style="position:absolute;inset:0;background-image:${make(seed, surf)};background-size:${set.surface === "Clay" ? "300px 300px" : "240px 240px"};mix-blend-mode:${set.surface === "Clay" ? "soft-light" : "multiply"};opacity:${vstRound(0.35 + surf * 0.45, 2)}"></div>` : "";
    const light = jit > 0 ? `<div class="vst-smp-light" style="position:absolute;inset:0;background:#000;animation:${kf("light", vstFrameLoop(seed + 3, n, (i, rr) => `opacity:${vstRound(rr() * 0.06 * jit, 3)}`))}"></div>` : "";
    out.over = `<div class="vst-look" style="position:absolute;inset:0;pointer-events:none">${surface}<div style="position:absolute;inset:0;background:radial-gradient(ellipse at 50% 40%,transparent 50%,rgba(25,15,5,${vstRound(0.2 + set.lamp / 100 * 0.45, 2)}) 100%)"></div>${light}</div>`;
    return out;
  },
});

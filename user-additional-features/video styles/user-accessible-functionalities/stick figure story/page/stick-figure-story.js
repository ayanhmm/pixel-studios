// ---- Video styles → Stick Figure Story (2026-12-27): a scene told with stick figures on paper. Each character is drawn
// as a stick figure of our own (a set of poses: standing, waving, pointing, cheering, thinking), standing where the
// character stands and moving as it moves; with "Swing arms and legs" its pose changes every few frames. The background
// fades to plain paper, things turn into pencil lines, and the movement jumps 10 (or 15) times a second. Captions stay
// clear above it. A figure's pose comes from the scene's seed and its place in the cast, never from chance.
//
// A pose: lines and a circle in a 100 × 200 box (the box a character stands in), drawn with the figure's ink colour.
const SF_POSES = {
  stand: "M50 62 L50 130 M50 82 L30 118 M50 82 L70 118 M50 130 L36 192 M50 130 L64 192",
  wave: "M50 62 L50 130 M50 82 L30 118 M50 82 L74 70 L80 40 M50 130 L36 192 M50 130 L64 192",
  point: "M50 62 L50 130 M50 82 L32 116 M50 82 L94 82 M50 130 L38 192 M50 130 L62 192",
  cheer: "M50 62 L50 130 M50 82 L24 46 M50 82 L76 46 M50 130 L32 192 M50 130 L68 192",
  think: "M50 62 L50 130 M50 82 L28 116 M50 82 L72 100 L60 56 M50 130 L40 192 M50 130 L60 192",
  step: "M50 62 L50 130 M50 82 L28 104 M50 82 L72 110 M50 130 L24 186 M50 130 L72 190",
  stride: "M50 62 L50 130 M50 82 L68 106 M50 82 L32 112 M50 130 L70 186 M50 130 L30 190",
};
const SF_STILL = ["stand", "wave", "point", "cheer", "think"];
const sfFigure = (pose, ink, width) => vstSvgUrl(`<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 100 200'><g fill='none' stroke='${ink}' stroke-width='${width}' stroke-linecap='round' stroke-linejoin='round'><circle cx='50' cy='40' r='20'/><path d='${SF_POSES[pose]}'/></g></svg>`);

(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "stick-figure-story",
  frames: (set) => vstMovement(set.movement),
  look(ctx, set, seed) {
    const P = SCENE_PART_CLASSES, S_ = ctx.S_, fps = vstMovement(set.movement) || 10, r = vstNumbers(seed), width = vstRound(4 + set.line / 100 * 6, 1);
    const kf = (name, body) => { const nm = `${ctx.id}-vst-stick-${name}`; ctx.kf.push(`@keyframes ${nm}{${body}}`); return nm; };
    const out = { css: "", cam: "", camAnims: [], over: "", root: "vst-stick-figure-story" };
    // the character's own picture stays where it is (so it keeps its place and its moves) but can't be seen; the figure
    // is drawn over the same box
    const rules = [`${S_} ${P.cast}>*{opacity:0}`, `${S_} ${P.cast}::after{content:"";position:absolute;inset:0;background:center bottom/contain no-repeat;pointer-events:none}`];
    for (let i = 0; i < 8; i++) {
      const ink = set.colours ? `hsl(${Math.round(r() * 360)} 60% 34%)` : set.ink, still = SF_STILL[Math.floor(r() * SF_STILL.length)];
      if (set.swing) {
        // the walk: four poses, each held for a few frames, then round again
        const cycle = [still, "step", "stand", "stride"], hold = 3 / fps;
        const body = cycle.map((p, k) => `${vstRound(k * 25, 2)}%{background-image:${sfFigure(p, ink, width)};animation-timing-function:steps(1, jump-end)}`).join("");
        rules.push(`${S_} ${P.cast}${i}::after{animation:${kf(`walk${i}`, body)} ${vstRound(hold * 4, 3)}s linear ${vstRound(-r() * hold * 4, 3)}s infinite both}`);
      } else rules.push(`${S_} ${P.cast}${i}::after{background-image:${sfFigure(still, ink, width)}}`);
    }
    // the rest: plain paper behind, things as pencil lines
    rules.push(`${S_} ${P.background}{filter:grayscale(1) contrast(.45) brightness(1.5)!important;opacity:${vstRound(vstBackgroundLeft(ctx, 1 - set.paper / 100 * 0.85), 2)}}`);
    rules.push(`${S_} ${P.bigText}{color:${set.ink}!important;text-shadow:none!important;-webkit-text-stroke:0!important}`, vstCaptionEdge(S_));
    rules.push(`${S_} ${P.things}{filter:grayscale(1) contrast(1.6) brightness(1.15)}`);
    out.css = rules.join("");
    out.cam = "background:#f7f4ec;";
    out.over = `<div class="vst-look" style="position:absolute;inset:0;pointer-events:none;background-image:${vstPaperImage(seed, 0.35)};background-size:420px 420px;mix-blend-mode:multiply;opacity:.5"></div>`;
    return out;
  },
});

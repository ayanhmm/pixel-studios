// ---- Video styles → Sketch Note (2026-12-27): a scene as hand-drawn notes in a notebook. The pictures turn to pencil
// (grey, strong lines, a little colour kept if you like), on lined or squared paper; the lines "boil" (shift a hair
// from frame to frame, as hand-drawn lines do), and the big text becomes a handwritten note on a sticky slip, a little
// tilted. The movement jumps 10 (or 15) times a second. Captions stay clear above it. Every wobble comes from the seed.
const SN_PAPERS = {
  "Lined": (c) => `repeating-linear-gradient(transparent 0 3.6cqh,${c} 3.6cqh 3.75cqh)`,
  "Squared": (c) => `repeating-linear-gradient(transparent 0 3.6cqh,${c} 3.6cqh 3.75cqh),repeating-linear-gradient(90deg,transparent 0 3.6cqh,${c} 3.6cqh 3.75cqh)`,
  "Plain": () => "none",
};

(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "sketch-note",
  frames: (set) => vstMovement(set.movement),
  look(ctx, set, seed) {
    const P = SCENE_PART_CLASSES, S_ = ctx.S_, fps = vstMovement(set.movement) || 10, n = 3, loop = (n / fps).toFixed(3), boil = set.boil / 100;
    const pencil = `grayscale(${vstRound(1 - set.colour / 100, 2)}) contrast(1.35) brightness(1.08)`;
    const out = { css: "", cam: `filter:${pencil};`, camAnims: [], over: "", root: "vst-sketch-note" };
    // the boil: three filters (each frame's filter also carries the pencil look, which it replaces while it plays) that push the outlines a little, each with its own noise from the seed, one per frame
    let defs = "";
    if (boil > 0) {
      const fid = (i) => `${ctx.id}-vst-sn-boil${i}`;
      defs = `<svg width="0" height="0" style="position:absolute" aria-hidden="true">${[0, 1, 2].map((i) => `<filter id="${fid(i)}" x="-3%" y="-3%" width="106%" height="106%"><feTurbulence type="fractalNoise" baseFrequency=".04" numOctaves="1" seed="${(seed + i * 17) % 1000}" result="n"/><feDisplacementMap in="SourceGraphic" in2="n" scale="${vstRound(1 + boil * 4, 1)}" xChannelSelector="R" yChannelSelector="G"/></filter>`).join("")}</svg>`;
      const body = [0, 1, 2].map((i) => `${vstRound(i / n * 100, 3)}%{filter:url(#${fid(i)}) ${pencil};animation-timing-function:steps(1, jump-end)}`).join("");
      const nm = `${ctx.id}-vst-sn-boil`; ctx.kf.push(`@keyframes ${nm}{${body}}`);
      out.camAnims.push(`${nm} ${loop}s linear 0s infinite both`);
    }
    // the paper: its colour behind the pictures (they are laid on it with multiply), its lines over them
    const paper = (SN_PAPERS[set.paper] || SN_PAPERS.Lined)("rgba(70,110,170,.22)");
    out.over = `${defs}<div class="vst-look" style="position:absolute;inset:0;pointer-events:none"><div class="vst-sn-paper" style="position:absolute;inset:0;background:${paper},#f6f1e3;mix-blend-mode:multiply"></div><div class="vst-sn-fibres" style="position:absolute;inset:0;background-image:${vstPaperImage(seed, 0.3)};background-size:420px 420px;mix-blend-mode:multiply;opacity:.6"></div></div>`;
    // the big text as a handwritten note on a sticky slip, tilted by the seed
    if (set.note) {
      const tilt = vstRound((vstNumbers(seed + 5)() - 0.5) * 6, 2);
      out.css = `${S_} ${P.bigText}{background:${set.note_colour}!important;color:#2a2a2a!important;font-family:'Segoe Print','Bradley Hand','Comic Sans MS',cursive!important;font-weight:400!important;text-shadow:none!important;-webkit-text-stroke:0!important;padding:.45em .6em;border-radius:.1em;box-shadow:.1em .2em .35em rgba(0,0,0,.25);rotate:${tilt}deg}`;
    }
    return out;
  },
});

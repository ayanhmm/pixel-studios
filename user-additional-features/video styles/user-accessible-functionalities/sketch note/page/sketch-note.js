// ---- Video styles → Sketch Note (2026-12-27): a scene as hand-drawn notes in a notebook. The pictures turn to pencil
// (lines where shapes meet, over a pale wash, a little colour kept if you like), on lined or squared paper; the lines "boil" (shift a hair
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
    // the pencil: the picture divided by a blurred copy of itself, so flat parts turn to paper and edges to lines, over a
    // pale wash of its shades (a dark picture becomes a drawing too: only raising the contrast made it black)
    const pid = `${ctx.id}-vst-sn-pencil`, pencil = `url(#${pid})`, wash = (t) => ["R", "G", "B"].map((c) => `<feFunc${c} type="linear" ${t}/>`).join("");
    const pencilDef = `<filter id="${pid}" x="0" y="0" width="1" height="1" primitiveUnits="objectBoundingBox" color-interpolation-filters="sRGB">`
      + `<feColorMatrix type="saturate" values="0"/><feComponentTransfer result="grey">${wash(`slope=".86" intercept=".14"`)}</feComponentTransfer>`
      + `<feComponentTransfer>${wash(`slope="-1" intercept="1"`)}</feComponentTransfer><feGaussianBlur stdDeviation=".006 .004" result="soft"/>`
      + `<feBlend in="soft" in2="grey" mode="color-dodge"/><feComponentTransfer result="lines">${wash(`slope="2.6" intercept="-1.6"`)}</feComponentTransfer>`
      + `<feColorMatrix in="SourceGraphic" type="saturate" values="${vstRound(set.colour / 100 * 1.6, 2)}"/><feComponentTransfer result="wash">${wash(`slope=".4" intercept=".6"`)}</feComponentTransfer>`
      + `<feBlend in="lines" in2="wash" mode="multiply"/></filter>`;
    const out = { css: "", cam: `filter:${pencil};`, camAnims: [], over: "", root: "vst-sketch-note" };
    // the boil: three filters (each frame's filter also carries the pencil look, which it replaces while it plays) that push the outlines a little, each with its own noise from the seed, one per frame
    let defs = pencilDef;
    if (boil > 0) {
      const fid = (i) => `${ctx.id}-vst-sn-boil${i}`;
      defs += `${[0, 1, 2].map((i) => `<filter id="${fid(i)}" x="-3%" y="-3%" width="106%" height="106%"><feTurbulence type="fractalNoise" baseFrequency=".04" numOctaves="1" seed="${(seed + i * 17) % 1000}" result="n"/><feDisplacementMap in="SourceGraphic" in2="n" scale="${vstRound(1 + boil * 4, 1)}" xChannelSelector="R" yChannelSelector="G"/></filter>`).join("")}`;
      const body = [0, 1, 2].map((i) => `${vstRound(i / n * 100, 3)}%{filter:${pencil} url(#${fid(i)});animation-timing-function:steps(1, jump-end)}`).join("");
      const nm = `${ctx.id}-vst-sn-boil`; ctx.kf.push(`@keyframes ${nm}{${body}}`);
      out.camAnims.push(`${nm} ${loop}s linear 0s infinite both`);
    }
    // the paper: its colour behind the pictures (they are laid on it with multiply), its lines over them
    const paper = (SN_PAPERS[set.paper] || SN_PAPERS.Lined)("rgba(70,110,170,.22)");
    out.over = `<svg width="0" height="0" style="position:absolute" aria-hidden="true">${defs}</svg><div class="vst-look" style="position:absolute;inset:0;pointer-events:none"><div class="vst-sn-paper" style="position:absolute;inset:0;background:${paper},#f6f1e3;mix-blend-mode:multiply"></div><div class="vst-sn-fibres" style="position:absolute;inset:0;background-image:${vstPaperImage(seed, 0.3)};background-size:420px 420px;mix-blend-mode:multiply;opacity:.6"></div></div>`;
    out.css = vstCaptionEdge(S_);
    // the big text as a handwritten note on a sticky slip, tilted by the seed
    if (set.note) {
      const tilt = vstRound((vstNumbers(seed + 5)() - 0.5) * 6, 2);
      out.css += `${S_} ${P.bigText}{background:${set.note_colour}!important;color:#2a2a2a!important;font-family:'Segoe Print','Bradley Hand','Comic Sans MS',cursive!important;font-weight:400!important;text-shadow:none!important;-webkit-text-stroke:0!important;padding:.45em .6em;border-radius:.1em;box-shadow:.1em .2em .35em rgba(0,0,0,.25);rotate:${tilt}deg}`;
    }
    return out;
  },
});

// ---- Video styles → Dark Pixel Grunge (2026-12-27): a scene as a dark, dirty pixel game. The pictures are drawn in
// big square pixels and few colours (the add-on's vstPixels, the same pixels Pixel Art uses), pushed dark and cold,
// with grime and dust that change on every frame, a heavy shadow round the edges, and the big text in a hard blocky
// letter. It looks best with artwork made for it (dark, simple shapes). The movement jumps 10 (or 15) times a second.
// Captions stay clear above it. Every speck comes from the seed and the frame's number.
const DPG_TINTS = { "Cold green": "#2f4a3a", "Rust": "#4a2a1c", "Night blue": "#1e2a44", "None": "" };

(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "dark-pixel-grunge",
  frames: (set) => vstMovement(set.movement),
  look(ctx, set, seed) {
    const P = SCENE_PART_CLASSES, S_ = ctx.S_, fps = vstMovement(set.movement) || 10, n = 10, loop = (n / fps).toFixed(3);
    const dark = set.darkness / 100, grime = set.grime / 100;
    const px = vstPixels(ctx, `${S_} ${P.pictures}`, { down: Math.round(set.pixels), levels: Math.round(set.colours), at: vstNumbers(seed)(), name: "dpg",
      more: `saturate(${vstRound(1 - dark * 0.6, 2)}) brightness(${vstRound(1 - dark * 0.45, 2)}) contrast(${vstRound(1 + dark * 0.4, 2)})` });
    const out = { css: px.css, cam: "background:#0b0c0d;", camAnims: [], over: px.defs, root: "vst-dark-pixel-grunge" };
    out.css += `${S_} ${P.bigText}{font-family:'Courier New',Courier,monospace!important;font-weight:700!important;text-transform:uppercase;letter-spacing:.08em;color:#d8d2c4!important;text-shadow:.1em .1em 0 #000,0 0 .3em rgba(0,0,0,.8)!important;-webkit-text-stroke:0!important}`;
    const tint = DPG_TINTS[set.tint];
    const parts = [];
    if (tint) parts.push(`<div style="position:absolute;inset:0;background:${tint};mix-blend-mode:color;opacity:${vstRound(0.3 + dark * 0.4, 2)}"></div>`);
    // grime: a seeded speckled picture that moves to another place on every frame
    if (grime > 0) {
      const nm = `${ctx.id}-vst-dpg-grime`;
      ctx.kf.push(`@keyframes ${nm}{${vstFrameLoop(seed + 2, n, (i, rr) => `background-position:${Math.round(rr() * 300)}px ${Math.round(rr() * 300)}px`)}}`);
      parts.push(`<div class="vst-dpg-grime" style="position:absolute;inset:0;background-image:${vstGrainImage(seed, "dark", 0.4 + grime * 0.5)};background-size:300px 300px;mix-blend-mode:multiply;opacity:${vstRound(0.3 + grime * 0.6, 2)};animation:${nm} ${loop}s linear 0s infinite both"></div>`);
      parts.push(`<div style="position:absolute;inset:0;background-image:${vstPaperImage(seed + 5, 0.6)};background-size:520px 520px;mix-blend-mode:multiply;opacity:${vstRound(grime * 0.5, 2)}"></div>`);
    }
    parts.push(`<div style="position:absolute;inset:0;background:radial-gradient(ellipse at center,transparent ${Math.round(60 - set.shadow / 100 * 35)}%,rgba(0,0,0,${vstRound(0.5 + set.shadow / 100 * 0.45, 2)}) 100%)"></div>`);
    out.over += `<div class="vst-look" style="position:absolute;inset:0;pointer-events:none">${parts.join("")}</div>`;
    return out;
  },
});

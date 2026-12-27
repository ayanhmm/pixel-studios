// ---- Video styles → Pixel Art (2026-12-27): a scene as an old game screen. The pictures (background, cast and things)
// are drawn in big square pixels and a small set of colours (the add-on's vstPixels, sized in parts of the picture so a
// preview and the made video have the same pixels), the big text in a blocky letter, and the movement can jump 10 or 15
// times a second. Captions stay clear above it. Nothing here changes from frame to frame by chance.
(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "pixel-art",
  frames: (set) => vstMovement(set.movement),
  look(ctx, set, seed) {
    const P = SCENE_PART_CLASSES, S_ = ctx.S_, down = Math.round(set.pixels);
    // (the Variation moves where in each square its colour is taken)
    const px = vstPixels(ctx, `${S_} ${P.pictures}`, { down, levels: Math.round(set.colours), at: vstNumbers(seed)(), more: `saturate(${vstRound(set.saturation / 100 * 2, 2)})` });
    const out = { css: px.css, cam: "", camAnims: [], over: px.defs, root: "vst-pixel-art" };
    if (set.block_letters) out.css += `${S_} ${P.bigText}{font-family:'Courier New',Courier,monospace!important;font-weight:700!important;letter-spacing:.06em;text-transform:uppercase;text-shadow:.08em .08em 0 #000!important;-webkit-text-stroke:0!important}`;
    const lines = set.scanlines ? `background:repeating-linear-gradient(transparent 0 ${vstRound(50 / down, 3)}%,rgba(0,0,0,.18) ${vstRound(50 / down, 3)}% ${vstRound(100 / down, 3)}%)` : "";
    out.over += `<div class="vst-look" style="position:absolute;inset:0;pointer-events:none;${lines}"></div>`;
    return out;
  },
});

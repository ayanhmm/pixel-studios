// ---- Video styles → Paper Cutout Puppet (2026-12-27): a scene as paper cutouts on a table. The cast and things get
// rough cut edges and a soft shadow on the paper behind them, the whole picture gets a paper colour and fibres, and the
// movement jumps 10 (or 15) times a second, like puppets moved by hand. Jointed characters (the studio's rigs) bend at
// their joints as usual, frame by frame. Captions stay clear above it. Every frame comes from the scene's time and seed.
const PC_PAPERS = { "Warm paper": "#f2e4c9", "White card": "#f7f5ef", "Brown kraft": "#d8b98d" };

(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "paper-cutout-puppet",
  frames: (set) => vstMovement(set.movement),
  look(ctx, set, seed) {
    const P = SCENE_PART_CLASSES, S_ = ctx.S_, edge = set.edges / 100, shadow = set.shadow / 100, texture = set.texture / 100, wobble = set.wobble / 100;
    const fid = `${ctx.id}-vst-pc-edge`, fps = vstMovement(set.movement) || 10, n = 8, loop = (n / fps).toFixed(3);
    const kf = (name, body) => { const nm = `${ctx.id}-vst-pc-${name}`; ctx.kf.push(`@keyframes ${nm}{${body}}`); return `${nm} ${loop}s linear 0s infinite both`; };
    // rough edges: the outline pushed in and out a little by fixed noise (an SVG filter in the scene itself)
    const defs = edge > 0 ? `<svg width="0" height="0" style="position:absolute" aria-hidden="true"><filter id="${fid}" x="-5%" y="-5%" width="110%" height="110%"><feTurbulence type="fractalNoise" baseFrequency="${vstRound(0.02 + edge * 0.03, 3)}" numOctaves="2" seed="${seed % 1000}" result="n"/><feDisplacementMap in="SourceGraphic" in2="n" scale="${vstRound(2 + edge * 6, 1)}" xChannelSelector="R" yChannelSelector="G"/></filter></svg>` : "";
    const sh = shadow > 0 ? `drop-shadow(${vstRound(0.3 + shadow * 0.5, 2)}cqh ${vstRound(0.4 + shadow * 0.8, 2)}cqh ${vstRound(0.3 + shadow * 0.6, 2)}cqh rgba(16,10,6,${vstRound(0.25 + shadow * 0.35, 2)}))` : "";
    const paper = PC_PAPERS[set.paper] || PC_PAPERS["Warm paper"];
    // each piece keeps a rim of its paper, as a figure cut out with scissors does
    const cut = [edge > 0 ? `url(#${fid})` : "", edge > 0 ? vstOutline(vstRound(0.12 + edge * 0.25, 2), paper) : "", sh].filter(Boolean).join(" ");
    const out = { css: "", cam: "filter:saturate(.88) contrast(1.03);", camAnims: [], over: "", root: "vst-paper-cutout-puppet" };
    if (cut) out.css = `${S_} ${P.cast},${S_} ${P.things}{filter:${cut}}`;
    if (wobble > 0) out.camAnims.push(kf("wobble", vstFrameLoop(seed, n, (i, r) => `rotate:${vstRound((r() - 0.5) * 0.5 * wobble, 3)}deg`)));
    out.over = `${defs}<div class="vst-look" style="position:absolute;inset:0;pointer-events:none">
<div class="vst-pc-tint" style="position:absolute;inset:0;background:${paper};mix-blend-mode:multiply;opacity:.55"></div>${texture > 0 ? `<div class="vst-pc-fibres" style="position:absolute;inset:0;background-image:${vstPaperImage(seed, texture)};background-size:420px 420px;mix-blend-mode:multiply;opacity:${vstRound(0.4 + texture * 0.6, 2)}"></div>` : ""}</div>`;
    return out;
  },
});

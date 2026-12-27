// ---- Video styles → Colored Shadow Puppetry (2026-12-27): a scene as a shadow play with coloured puppets. The background
// becomes a screen lit from behind (a warm glow, brightest in the middle), the cast and things become see-through
// coloured shapes, as if cut from coloured film and held against the screen, each in a colour of its own, and the lamp
// behind can flicker a little. Jointed characters (the studio's rigs) bend at their joints as usual. The movement jumps
// 15 (or 10) times a second. Captions stay clear above it. Colours and flicker come from the seed.
const CSP_GLOWS = { "Warm lamp": ["#fff3cf", "#e9a94f"], "Candle": ["#ffe2b0", "#b9612a"], "Cool light": ["#eef6ff", "#6f8fb8"] };

(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "colored-shadow-puppetry",
  frames: (set) => vstMovement(set.movement),
  look(ctx, set, seed) {
    const P = SCENE_PART_CLASSES, S_ = ctx.S_, fps = vstMovement(set.movement) || 15, n = 12, loop = (n / fps).toFixed(3), r = vstNumbers(seed);
    const [light, edge] = CSP_GLOWS[set.screen] || CSP_GLOWS["Warm lamp"], see = vstRound(0.45 + (1 - set.see_through / 100) * 0.5, 2), soft = vstRound(set.softness / 100 * 0.6, 2);
    const rules = [];
    // the screen: the scene's own background shows faintly through it, as shadows of the set
    rules.push(`${S_} ${P.background}{mix-blend-mode:multiply;filter:grayscale(1) contrast(1.3) brightness(1.5) blur(${vstRound(soft * 0.5, 2)}cqh)!important;opacity:${vstRound(vstBackgroundLeft(ctx, set.set_shadows / 100), 2)}}`);
    // each puppet a see-through colour: first one flat grey, then a hue of its own: the first from the seed, each next one a
    // good way round the circle from it, so two puppets are never nearly the same
    const first = r() * 360, hue = (k) => Math.round(first + k * 137.5) % 360;
    const gel = (hue) => `brightness(0) invert(.5) sepia(1) saturate(${vstRound(1.5 + set.colour / 100 * 6, 2)}) hue-rotate(${hue}deg) blur(${soft}cqh)`;
    for (let i = 0; i < 8; i++) rules.push(`${S_} ${P.cast}${i}{filter:${gel(hue(i))};opacity:${see};mix-blend-mode:multiply}`);
    for (let i = 0; i < 6; i++) rules.push(`${S_} ${P.things}.t${i}{filter:${gel(hue(i + 3))};opacity:${see};mix-blend-mode:multiply}`);
    const out = { css: rules.join(""), cam: `background:radial-gradient(ellipse at 50% 45%,${light} 0 35%,${edge} 100%);`, camAnims: [], over: "", root: "vst-colored-shadow-puppetry" };
    // the lamp: a little brighter and darker from frame to frame
    let lamp = "";
    if (set.flicker > 0) {
      const nm = `${ctx.id}-vst-csp-lamp`;
      ctx.kf.push(`@keyframes ${nm}{${vstFrameLoop(seed + 1, n, (i, rr) => `opacity:${vstRound(rr() * 0.22 * set.flicker / 100, 3)}`)}}`);
      lamp = `<div class="vst-csp-lamp" style="position:absolute;inset:0;background:#2a1606;animation:${nm} ${loop}s linear 0s infinite both"></div>`;
    }
    // the screen's cloth and its dark rim
    out.over = `<div class="vst-look" style="position:absolute;inset:0;pointer-events:none"><div style="position:absolute;inset:0;background-image:${vstPaperImage(seed, 0.25)};background-size:420px 420px;mix-blend-mode:multiply;opacity:.45"></div><div style="position:absolute;inset:0;background:radial-gradient(ellipse at center,transparent 55%,rgba(30,14,4,.55) 100%)"></div>${lamp}</div>`;
    return out;
  },
});

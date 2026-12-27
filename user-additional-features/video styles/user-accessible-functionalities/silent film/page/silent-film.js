// ---- Video styles → Silent Film (2026-12-27): a scene as an old film. The pictures turn grey or old brown, with grain,
// a flicker of light, a dark edge round the frame, scratches and dust, and a small wobble of the whole frame; the big
// text can become a title card (light words on black, in a frame). The movement jumps 15 (or 10) times a second.
// Captions stay as they are, clear, above all of it. Every frame comes from the scene's time and its seed.
const SF_TONES = { "Grey": "grayscale(1) contrast(1.18) brightness(.97)", "Old brown": "grayscale(1) sepia(.72) contrast(1.12) brightness(.96)" };

(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "silent-film",
  frames: (set) => vstMovement(set.movement),
  look(ctx, set, seed) {
    const P = SCENE_PART_CLASSES, S_ = ctx.S_, fps = vstMovement(set.movement) || 15, n = 12, loop = (n / fps).toFixed(3);
    const kf = (name, body) => { const nm = `${ctx.id}-vst-sf-${name}`; ctx.kf.push(`@keyframes ${nm}{${body}}`); return `${nm} ${loop}s linear 0s infinite both`; };
    const grain = set.grain / 100, flicker = set.flicker / 100, wobble = set.wobble / 100;
    const out = { css: "", cam: `filter:${SF_TONES[set.tone] || SF_TONES.Grey};`, camAnims: [], over: "", root: "vst-silent-film" };
    // the frame's wobble: a little sideways and up and down, a new place each frame
    if (wobble > 0) out.camAnims.push(kf("wobble", vstFrameLoop(seed, n, (i, r) => `translate:${vstRound((r() - 0.5) * 0.5 * wobble, 3)}% ${vstRound((r() - 0.5) * 0.7 * wobble, 3)}%`)));
    const layers = [];
    if (grain > 0) layers.push(`<div class="vst-sf-grain" style="position:absolute;inset:0;pointer-events:none;background-image:${vstGrainImage(seed, "dark", grain)},${vstGrainImage(seed + 7, "light", grain * 0.6)};background-size:240px 240px,300px 300px;opacity:${vstRound(0.35 + grain * 0.5, 2)};animation:${kf("grain", vstFrameLoop(seed + 1, n, (i, r) => `background-position:${Math.round(r() * 240)}px ${Math.round(r() * 240)}px,${Math.round(r() * 300)}px ${Math.round(r() * 300)}px`))}"></div>`);
    if (set.scratches) {
      // up to three thin lines and a few specks, in other places on each frame, now and then none
      const lines = vstFrameLoop(seed + 2, n, (i, r) => { const show = r() < 0.6; return `opacity:${show ? vstRound(0.35 + r() * 0.4, 2) : 0};background-position:${vstRound(r() * 100, 1)}% 0,${vstRound(r() * 100, 1)}% 0,${vstRound(r() * 100, 1)}% ${vstRound(r() * 100, 1)}%,${vstRound(r() * 100, 1)}% ${vstRound(r() * 100, 1)}%`; });
      layers.push(`<div class="vst-sf-dust" style="position:absolute;inset:0;pointer-events:none;background-image:linear-gradient(90deg,transparent 49.6%,rgba(240,236,225,.7) 50%,transparent 50.4%),linear-gradient(90deg,transparent 49.7%,rgba(20,18,15,.6) 50%,transparent 50.3%),radial-gradient(circle,rgba(20,18,15,.8) 0 .25cqh,transparent .35cqh),radial-gradient(circle,rgba(240,236,225,.8) 0 .2cqh,transparent .3cqh);background-size:28% 100%,41% 100%,30% 23%,37% 29%;background-repeat:no-repeat;animation:${kf("dust", lines)}"></div>`);
    }
    if (flicker > 0) layers.push(`<div class="vst-sf-flicker" style="position:absolute;inset:0;pointer-events:none;background:#000;animation:${kf("flicker", vstFrameLoop(seed + 3, n, (i, r) => `opacity:${vstRound(r() * 0.16 * flicker, 3)}`))}"></div>`);
    layers.push(`<div class="vst-sf-edge" style="position:absolute;inset:0;pointer-events:none;background:radial-gradient(ellipse at center,transparent 52%,rgba(0,0,0,${vstRound(0.25 + set.edge / 100 * 0.5, 2)}) 100%)"></div>`);
    out.over = `<div class="vst-look" style="position:absolute;inset:0;pointer-events:none">${layers.join("")}</div>`;
    // the big text as a title card: light words on black, inside a thin double frame, in an old serif letter
    if (set.title_cards) out.css = `${S_} ${P.bigText}{background:#0f0d0b!important;color:#eee6d3!important;font-family:Georgia,'Times New Roman',serif!important;font-weight:400!important;text-shadow:none!important;-webkit-text-stroke:0!important;padding:.55em .7em;left:14%;right:14%;border:.1em double #d9cfba;border-radius:.15em}`;
    return out;
  },
});

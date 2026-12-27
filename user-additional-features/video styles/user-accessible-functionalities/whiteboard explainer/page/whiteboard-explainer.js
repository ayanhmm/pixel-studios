// ---- Video styles → Whiteboard Explainer (2026-12-27): a scene drawn on a whiteboard while you watch. The background
// fades to a white board, the cast and things turn into marker drawings, and each one appears from left to right as a
// hand with a marker pen moves across it, one after another; the big text is written in marker. The movement jumps 15
// (or 10) times a second, and so does the drawing. Captions stay clear above it. Every moment comes from the scene's
// time: what has been drawn at second 3 is the same in the preview and the made video, and can be drawn first.
//
// How it appears: each picture is cut away on the right and uncovered as the pen moves. The cut's place is a number of
// the scene's (a registered custom property, animated on the camera's box), so a picture keeps its own movements and
// what is behind it stays as it is (a cover in the board's colour showed as a white box). The drawing order is the
// scene's own characters, then its things, and it is done by three quarters of the scene, however many there are. The
// hand and pen are our own drawing.
const WB_INKS = { "Black marker": "grayscale(1) contrast(1.7) brightness(1.12)", "A few colours": "saturate(.7) contrast(1.4) brightness(1.1)", "As they are": "" };
const wbHand = (ink) => vstSvgUrl(`<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 120 120'><g stroke='#3a3a3a' stroke-width='2.5' stroke-linejoin='round'><path d='M8 112 L30 86 L38 94 L16 118 Z' fill='${ink}'/><path d='M30 86 L70 46 L82 58 L42 98 Z' fill='#f4f4f4'/><path d='M70 46 L78 38 L90 50 L82 58 Z' fill='#9a9a9a'/><path d='M62 62 C74 48 98 46 108 58 C118 72 112 96 96 108 C84 116 66 112 58 100 C52 92 54 80 62 74 Z' fill='#f1c9a5'/><path d='M62 74 C58 66 64 58 72 60' fill='none'/></g></svg>`);

(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "whiteboard-explainer",
  frames: (set) => vstMovement(set.movement),
  look(ctx, set, seed) {
    const P = SCENE_PART_CLASSES, S_ = ctx.S_, fps = vstMovement(set.movement), r = vstNumbers(seed), draw = Math.max(0.2, set.draw_time), gap = draw * (1 - set.overlap / 100);
    const board = set.board, rules = [], camAnims = [];
    const timing = (secs) => fps ? `steps(${Math.max(1, Math.round(secs * fps))}, jump-end)` : "linear";
    const kf = (name, body) => { const nm = `${ctx.id}-vst-wb-${name}`; ctx.kf.push(`@keyframes ${nm}{${body}}`); return nm; };
    // (the hand isn't there before its turn: opacity 0, and no fill backwards)
    const pen = kf("pen", `from{left:0%;opacity:1}99%{opacity:1}to{left:100%;opacity:0}`);
    // the board behind, the pictures as marker drawings
    rules.push(`${S_} ${P.background}{opacity:${vstRound(vstBackgroundLeft(ctx, 1 - set.fade / 100), 2)}!important;filter:grayscale(1) contrast(.6) brightness(1.4)!important}`);
    const ink = WB_INKS[set.ink] ?? WB_INKS["Black marker"];
    if (ink) rules.push(`${S_} ${P.cast}>*,${S_} ${P.things}>*{filter:${ink}!important}`);   // (on the picture, not its box: the hand keeps its colours)
    if (set.reveal) {
      // one after another: the characters first, then the things, each taking Drawing time; the pen's path sits a
      // little higher or lower (from the seed) so it looks drawn by hand
      const count = (list, most) => Math.min(most, (list || []).length);
      const parts = [...Array.from({ length: count(ctx.content?.chars, 8) }, (_, i) => `${P.cast}${i}`), ...Array.from({ length: count(ctx.content?.things, 6) }, (_, i) => `${P.things}.t${i}`)];
      const all = draw + gap * (parts.length - 1), room = Math.max(1, ctx.D * 0.75 - set.start), fit = all > room ? room / all : 1, one = vstRound(draw * fit, 3);
      parts.forEach((sel, k) => {
        const at = vstRound(set.start + k * gap * fit, 3), y = vstRound(20 + r() * 50, 1), cut = `--${ctx.id}-wb${k}`;
        rules.push(`@property ${cut}{syntax:"<percentage>";inherits:true;initial-value:0%}`);
        camAnims.push(`${kf(`draw${k}`, `from{${cut}:100%}to{${cut}:0%}`)} ${one}s ${timing(one)} ${at}s both`);
        rules.push(`${S_} ${sel}>*{clip-path:inset(-15% var(${cut}) -15% -15%)}`);
        rules.push(`${S_} ${sel}::before{content:"";position:absolute;z-index:2;top:${y}%;width:42%;min-width:9cqh;aspect-ratio:1;margin-left:-3%;background:${wbHand(set.pen_colour)} left bottom/contain no-repeat;pointer-events:none;opacity:0;animation:${pen} ${one}s ${timing(one)} ${at}s forwards}`);
      });
    }
    rules.push(vstCaptionEdge(S_));
    // the big text in marker on the board
    rules.push(`${S_} ${P.bigText}{color:${set.pen_colour}!important;background:none!important;font-family:'Segoe Print','Bradley Hand','Comic Sans MS',cursive!important;text-shadow:none!important;-webkit-text-stroke:0!important}`);
    return { css: rules.join(""), cam: `background:${board};`, camAnims, over: `<div class="vst-look" style="position:absolute;inset:0;pointer-events:none;background:radial-gradient(ellipse at 30% 20%,rgba(255,255,255,.35),transparent 60%)"></div>`, root: "vst-whiteboard-explainer" };
  },
});

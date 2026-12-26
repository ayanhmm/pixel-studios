// Toy-style characters: faces (2026-12-26). A face is drawn from flat shapes that lie on the round head: eyes, brows, a mouth. Each shape knows where
// its line goes for each face shape the 3D player asks for (mouthOpen, blink, smile, angry, surprised, worried), so the whole eye closes and the whole mouth
// bends, instead of a patch over a painted face. A shape is {ink, top: [[x, y]…], bot: […], z, to: {shape name: {top, bot}}}, x and y in pixels
// (0 is the middle, y from the ground). Our own designs. Names start with ty.

const TY_SHAPES = ["mouthOpen", "blink", "smile", "angry", "surprised", "worried"];
const TY_INKS = { ink: "#1d1a20", white: "#ffffff", mouth: "#7c1f2b", pink: "#f08a96", glass: "#15171c", shine: "#8fa3b8" };
const TY_FACES = [["smile", "Friendly smile"], ["grin", "Big grin"], ["cool", "Sunglasses"], ["shocked", "Shocked"], ["sleepy", "Sleepy"], ["bold", "Bold"], ["sweet", "Sweet"], ["cheeky", "Cheeky"], ["none", "No face (put a picture there)"]];
const TY_N = 10, TY_EYE = [1.72, 28.05];

const tyAcross = (f) => [...Array(TY_N + 1).keys()].map((i) => f(i / TY_N * 2 - 1));
const tyEgg = (x, y, rx, ry, low = 1) => { const at = (s) => tyAcross((t) => { const a = t * Math.PI / 2; return [x + rx * Math.sin(a), y + s * ry * Math.cos(a)]; }); return { top: at(1), bot: at(-low) }; };
/** A line from the left to the right, bend up (+) or down (-) at its ends, tilt: how much higher its right end is. */
const tyLine = (x, y, half, thick, bend = 0, tilt = 0) => { const at = (s) => tyAcross((t) => [x + half * t, y + bend * t * t + tilt * t + s * thick / 2 * Math.sqrt(Math.max(0.12, 1 - t ** 6))]); return { top: at(1), bot: at(-1) }; };
const tyDot = (x, y) => tyEgg(x, y, 0, 0);
/** A mouth: half wide, its corners bend up, open (how far the lower lip hangs), round (how far the upper one rises: an O), thick (the line). grow: the hole inside the line (smaller). */
const tyMouth = (m, grow = 0) => { const at = (s) => tyAcross((t) => { const r = Math.sqrt(Math.max(0, 1 - t * t)), y = m.y + m.bend * t * t + (m.tilt || 0) * t; return [(m.half - grow) * t, s > 0 ? y + m.thick / 2 - grow + (m.round || 0) * r : y - (grow ? -m.thick / 2 + grow : m.thick / 2) - m.open * r]; }); return { top: at(1), bot: at(-1) }; };

const TY_FACE_PARTS = {
  smile: { eyes: "egg", mouth: { half: 1.65, bend: 0.75, open: 0 } },
  grin: { eyes: "egg", mouth: { half: 1.95, bend: 0.55, open: 1.15 }, teeth: true },
  cool: { eyes: "glasses", mouth: { half: 1.4, bend: 0.3, open: 0, tilt: 0.28 } },
  shocked: { eyes: "wide", brows: 0.3, mouth: { half: 0.72, bend: 0, open: 0.75, round: 0.75, y: 25.5 } },
  sleepy: { eyes: "half", mouth: { half: 0.95, bend: 0.12, open: 0 } },
  bold: { eyes: "egg", brows: 0, tilt: -0.3, mouth: { half: 1.45, bend: 0.22, open: 0, tilt: 0.12 } },
  sweet: { eyes: "lashes", mouth: { half: 1.15, bend: 0.6, open: 0 }, blush: true },
  cheeky: { eyes: "wink", mouth: { half: 1.6, bend: 0.6, open: 0.75 }, tongue: true },
};

/** The shapes of a face, each with where it goes for every face shape. */
function tyFace(id) {
  const f = TY_FACE_PARTS[id]; if (!f) return [];
  const out = [], add = (ink, z, rest, to = {}) => out.push({ ink, z, ...rest, to }), [ex, ey] = TY_EYE;
  const line = (x, half = 0.72) => tyLine(x, ey - 0.15, half, 0.24, -0.12);
  for (const s of [-1, 1]) {
    const x = s * ex, shutDot = tyDot(x, ey - 0.15);
    if (f.eyes === "glasses") { add("glass", 0.1, tyLine(x, ey, 1.5, 2, 0)); add("shine", 0.14, tyLine(x - 0.35, ey + 0.35, 0.45, 0.34, 0, 0.2)); }
    else if (f.eyes === "wink" && s < 0) add("ink", 0.05, tyLine(x, ey, 0.8, 0.28, -0.4), { surprised: tyEgg(x, ey, 0.6, 1.05), blink: tyLine(x, ey - 0.1, 0.72, 0.26, -0.2) });
    else if (f.eyes === "wide") {
      add("ink", 0.04, tyEgg(x, ey, 1.12, 1.3), { blink: line(x, 0.95) }); add("white", 0.07, tyEgg(x, ey, 0.92, 1.1), { blink: shutDot }); add("ink", 0.1, tyEgg(x, ey, 0.36, 0.44), { blink: shutDot });
    } else {
      const half = f.eyes === "half", rx = half ? 0.72 : 0.6, eye = half ? tyEgg(x, ey - 0.1, rx, 0.12, 5) : tyEgg(x, ey, rx, 1);
      add("ink", 0.05, eye, { blink: line(x), surprised: tyEgg(x, ey + 0.05, 0.72, 1.25), smile: half ? eye : tyEgg(x, ey, 0.64, 0.86), angry: tyEgg(x, ey - 0.12, 0.64, 0.5, 1.7) });
      if (!half) add("white", 0.09, tyEgg(x + 0.16, ey + 0.42, 0.19, 0.25), { blink: shutDot, surprised: tyEgg(x + 0.18, ey + 0.55, 0.24, 0.32), angry: tyDot(x + 0.1, ey + 0.05) });
      if (f.eyes === "lashes") for (const [dx, dy] of [[0.55, 0.75], [0.8, 0.35]]) add("ink", 0.05, tyLine(x + s * (dx + 0.18), ey + dy + 0.12, 0.3, 0.17, 0, s * 0.16), { blink: tyLine(x + s * (dx + 0.1), ey - 0.35, 0.26, 0.15, 0, s * -0.12) });
    }
    if (f.blush) add("pink", 0.03, tyEgg(s * 2.75, ey - 1.55, 0.62, 0.34));
    // brows: some faces wear them; on the others they only come out with a feeling
    const by = ey + 1.55 + (f.brows || 0), brow = (up, inner) => tyLine(x, by + up, 0.85, 0.3, -0.1, -s * inner), seen = f.brows !== undefined;
    if (f.eyes !== "glasses") add("ink", 0.06, seen ? brow(0, f.tilt || 0) : tyDot(x, by), { angry: brow(-0.2, -0.42), worried: brow(0.05, 0.42), surprised: brow(0.35, 0), ...(seen ? { smile: brow(0.2, 0) } : {}) });
  }
  const m = { y: 25.75, thick: 0.28, ...f.mouth }, to = { mouthOpen: { ...m, half: Math.max(0.95, m.half * 0.8), open: Math.max(1.5, m.open * 1.5), bend: m.bend * 0.6, y: m.y + 0.25, tilt: 0 },
    smile: { ...m, half: Math.max(1.75, m.half), bend: Math.max(1, m.bend + 0.2) }, angry: { ...m, half: Math.min(m.half, 1.35), bend: -0.55, open: m.open * 0.4, tilt: 0 }, surprised: { ...m, half: 0.68, bend: 0, open: 0.65, round: 0.65, y: 25.5, tilt: 0 }, worried: { ...m, half: Math.min(m.half, 1.2), bend: -0.4, open: m.open * 0.3, tilt: 0 } };
  const all = (g) => Object.fromEntries(Object.entries(to).map(([k, v]) => [k, g(v)]));
  const hole = (v) => (v.open > 0.3 ? tyMouth(v, 0.14) : { top: tyMouth(v).top.map(([x, y]) => [x * 0.9, y - v.thick / 2]), bot: tyMouth(v).top.map(([x, y]) => [x * 0.9, y - v.thick / 2]) });
  const part = (v, a, b) => { const h = hole(v), cut = (k) => h.top.map(([x, y], i) => [x + (h.bot[i][0] - x) * k, y + (h.bot[i][1] - y) * k]); return { top: cut(a), bot: cut(b) }; };   // a band of the hole: the teeth, the tongue
  add("ink", 0.04, tyMouth(m), all((v) => tyMouth(v))); add("mouth", 0.07, hole(m), all(hole));
  if (f.teeth) add("white", 0.1, part(m, 0, 0.42), all((v) => part(v, 0, 0.36)));
  add("pink", 0.1, part(m, f.tongue ? 0.4 : 0.68, 1), all((v) => part(v, f.tongue ? 0.4 : 0.68, 1)));
  return out;
}
/** Where a point of the face lies on the round head. */
const tyOnFace = ([x, y], z) => [x, y, Math.sqrt(Math.max(0, (TY_R + 0.02) ** 2 - x * x)) - 0.25 * ((y - 28) / 4) ** 2 + z];

// ---- Motion effects: the timing core (2026-12-12). Plain functions of time: easing curves, springs, stagger and
// keyframes. Nothing here reads a clock or a random number, so the same time always gives the same value, and a scene
// rendered twice comes out the same. Scenes are drawn as CSS (no scripts run in them), so an effect samples its own
// frame(t) with mfxBake into @keyframes; the renderer then plays them like every other movement.
// Ideas from Anime.js (MIT, Julian Garnier): its easings, springs and stagger. The code is written here, not copied.

const mfxClamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));
const mfxMix = (a, b, k) => a + (b - a) * k;
// a number for CSS: fixed decimals, never "-0", never "1e-7"
const mfxNum = (x, d = 3) => { const v = Math.round((Number(x) || 0) * 10 ** d) / 10 ** d; return Object.is(v, -0) ? "0" : String(v); };

// A cubic Bézier easing like CSS's cubic-bezier(x1, y1, x2, y2): t (0–1) → progress.
function mfxBezier(x1, y1, x2, y2) {
  const cx = 3 * x1, bx = 3 * (x2 - x1) - cx, ax = 1 - cx - bx, cy = 3 * y1, by = 3 * (y2 - y1) - cy, ay = 1 - cy - by;
  const X = (s) => ((ax * s + bx) * s + cx) * s, Y = (s) => ((ay * s + by) * s + cy) * s, dX = (s) => (3 * ax * s + 2 * bx) * s + cx;
  return (t) => {
    if (t <= 0) return 0;
    if (t >= 1) return 1;
    let s = t;
    for (let i = 0; i < 8; i++) { const e = X(s) - t, d = dX(s); if (Math.abs(e) < 1e-6) return Y(s); if (Math.abs(d) < 1e-6) break; s -= e / d; }
    let lo = 0, hi = 1; s = t;   // (Newton didn't settle: halve the range)
    for (let i = 0; i < 30; i++) { const x = X(s); if (Math.abs(x - t) < 1e-6) break; if (x < t) lo = s; else hi = s; s = (lo + hi) / 2; }
    return Y(s);
  };
}

// A spring (mass, stiffness, damping, starting speed), solved exactly rather than stepped, so any moment can be asked
// for on its own. at(seconds) → 0 at rest before, 1 where it settles (it may go past 1 and come back); settle: the
// seconds after which it stays within 0.1 % of 1.
function mfxSpring({ mass = 1, stiffness = 100, damping = 10, velocity = 0 } = {}) {
  const m = Math.max(0.01, mass), k = Math.max(0.01, stiffness), c = Math.max(0, damping);
  const w0 = Math.sqrt(k / m), zeta = c / (2 * Math.sqrt(k * m)), v0 = -velocity;
  let at;
  if (zeta < 1) {   // it swings past and back
    const wd = w0 * Math.sqrt(1 - zeta * zeta), B = (zeta * w0 - v0) / wd;
    at = (t) => 1 - Math.exp(-zeta * w0 * t) * (Math.cos(wd * t) + B * Math.sin(wd * t));
  } else if (zeta === 1) {
    at = (t) => 1 - Math.exp(-w0 * t) * (1 + (w0 - v0) * t);
  } else {   // it creeps in without swinging
    const r1 = -w0 * (zeta - Math.sqrt(zeta * zeta - 1)), r2 = -w0 * (zeta + Math.sqrt(zeta * zeta - 1)), A = (v0 + r2) / (r2 - r1);
    at = (t) => 1 + (A) * Math.exp(r1 * t) - (1 + A) * Math.exp(r2 * t);
  }
  const f = (t) => (t <= 0 ? 0 : at(t));
  let settle = 0.1;   // looked for in steps of 1/60 s from the end of a generous window
  for (let t = 10; t > 0; t -= 1 / 60) if (Math.abs(f(t) - 1) > 0.001) { settle = Math.min(10, t + 1 / 60); break; }
  return { at: f, settle };
}
// A spring as an easing over 0–1 (its own settle time stretched to fit).
const mfxSpringEase = (o) => { const s = mfxSpring(o); return (p) => (p >= 1 ? 1 : s.at(mfxClamp(p) * s.settle)); };

const mfxBounceOut = (p) => { const n = 7.5625, d = 2.75;
  if (p < 1 / d) return n * p * p;
  if (p < 2 / d) return n * (p -= 1.5 / d) * p + 0.75;
  if (p < 2.5 / d) return n * (p -= 2.25 / d) * p + 0.9375;
  return n * (p -= 2.625 / d) * p + 0.984375; };
// The easings, by the names the menus show (one name everywhere).
const MFX_EASINGS = {
  "Spring": mfxSpringEase({ stiffness: 180, damping: 14 }),
  "Smooth": (p) => (p < 0.5 ? 4 * p * p * p : 1 - (-2 * p + 2) ** 3 / 2),
  "Gentle": (p) => -(Math.cos(Math.PI * p) - 1) / 2,
  "Snappy": (p) => (p >= 1 ? 1 : 1 - 2 ** (-10 * p)),
  "Back": (p) => { const c = 1.70158; return 1 + (c + 1) * (p - 1) ** 3 + c * (p - 1) ** 2; },
  "Elastic": (p) => (p <= 0 ? 0 : p >= 1 ? 1 : 2 ** (-10 * p) * Math.sin((p * 10 - 0.75) * (2 * Math.PI) / 3) + 1),
  "Bounce": mfxBounceOut,
  "Linear": (p) => p,
};
const MFX_EASE_NAMES = Object.keys(MFX_EASINGS);
// An easing by name (an unknown name: Smooth), always 0 at 0 and 1 at 1.
function mfxEase(name) {
  const f = Object.hasOwn(MFX_EASINGS, name) ? MFX_EASINGS[name] : MFX_EASINGS.Smooth;   // (a name like "constructor" is no easing)
  return (p) => (p <= 0 ? 0 : p >= 1 ? 1 : f(p));
}

// Stagger: the delay of item i of n, each `each` seconds after the one before, counted from the start, the centre or
// the end; total (if given) caps the whole spread so the last one still starts by then.
function mfxStagger(i, n, { each = 0.05, from = "start", total = Infinity } = {}) {
  if (n <= 1) return 0;
  const step = Math.min(each, total / (n - 1)), mid = (n - 1) / 2;
  const k = from === "end" ? n - 1 - i : from === "center" ? Math.abs(i - mid) : i;
  return k * step;
}

// Keyframes as values over time: keys [{at: 0–1, v: number | {name: number}, ease?: easing name for the way into it}].
// The value at p (0–1), blended between the keys either side of it.
function mfxTween(keys, p) {
  if (!keys.length) return 0;
  if (p <= keys[0].at) return keys[0].v;
  const last = keys[keys.length - 1];
  if (p >= last.at) return last.v;
  let j = 1;
  while (keys[j].at < p) j++;
  const a = keys[j - 1], b = keys[j], k = mfxEase(b.ease || "Linear")((p - a.at) / Math.max(1e-9, b.at - a.at));
  if (typeof a.v === "number") return mfxMix(a.v, b.v, k);
  return Object.fromEntries(Object.keys(a.v).map((n) => [n, mfxMix(a.v[n], b.v[n] ?? a.v[n], k)]));
}

// A frame function baked into a CSS @keyframes body: frame(p) gives the declarations for progress p (0–1). Sampled at
// steps + 1 evenly spaced points (played linearly between them), so the curve is the effect's own, not CSS's. Two runs
// give exactly the same text.
function mfxBake(frame, steps = 24) {
  const n = Math.max(1, Math.round(steps)), out = [];
  for (let i = 0; i <= n; i++) out.push(`${mfxNum((i / n) * 100, 2)}%{${frame(i / n)}}`);
  return out.join("");
}
// An animation shorthand for a baked body (played linearly; held before and after).
const mfxAnim = (name, dur, delay, o = {}) => `${name} ${Math.max(0.01, dur).toFixed(3)}s linear ${Math.max(0, delay).toFixed(3)}s ${o.iter || 1} ${o.fill || "both"}${o.dir ? " " + o.dir : ""}`;

// Smooth switches (2026-12-11, owner: "they seem to be teleporting"). A movement that starts, ends or comes round away from
// where the part stands made it jump. Each such switch gets a short animation of its own, added on top of the movement
// (animation-composition: add): at the start it takes away what the movement starts with and lets it back in; before the
// end it takes the part back to rest; where a loop's last key isn't its first, it glides across. The movement's own
// frames aren't touched, one that starts and ends at rest gets nothing, and it's all CSS, so any time can be drawn.
// The 3D player does the same with the same BLEND_SECS (runtime/face-and-keys.js, PS3D.blend).
// An animation whose @keyframes name ends in "_add" is added to the ones before it on the same property (two movements
// on a part combine, as on a 3D model); any other replaces them.
const BLEND_SECS = 0.25;
const animCss = (list) => {
  const l = list.filter(Boolean);
  if (!l.length) return "";
  const how = l.map((a) => /^\S+_add /.test(a) ? "add" : "replace");
  return `animation:${l.join(",")};${how.includes("add") ? `animation-composition:${how.join(",")};` : ""}`;
};
const nearTurn = (d) => d - 360 * Math.round(d / 360);   // an angle's short way (a whole turn is no turn)
// what a value is away from rest: {rotate (deg), turn (deg, written as transform), x, y (% of the part's box), opacity}
const awayFrame = (e, k) => [
  e.rotate !== undefined ? `rotate:${(e.rotate * k).toFixed(2)}deg` : "",
  e.turn !== undefined ? `transform:rotate(${(e.turn * k).toFixed(2)}deg)` : "",
  e.x !== undefined || e.y !== undefined ? `translate:${((e.x || 0) * k).toFixed(2)}% ${((e.y || 0) * k).toFixed(2)}%` : "",
  e.opacity !== undefined ? `opacity:${(e.opacity * k).toFixed(3)}` : "",
].filter(Boolean).join(";");
// only what's really away (angles the short way)
function awayFrom(e = {}) {
  const out = {};
  Object.entries(e).forEach(([k, v]) => { const d = k === "rotate" || k === "turn" ? nearTurn(v) : v; if (Math.abs(d) > (k === "opacity" ? 0.02 : 0.05)) out[k] = d; });
  if (out.x !== undefined || out.y !== undefined) { out.x ||= 0; out.y ||= 0; }
  return Object.keys(out).length ? out : null;
}
/** The blends of one movement: it starts at `at`, each time round takes d seconds, iter times (a number or "infinite");
 *  first / last: where it is, away from rest, as a time round begins and ends. hold: it stays at its end. fresh: blend
 *  in even at the very start of the scene (new in a scene that goes on from the one before). */
// Each blend is timed exactly as the round of the movement it belongs to (the same start and length, in whole
// milliseconds as the movement is written), so a frame that lands on a start, an end or a loop's seam sees both change.
function blendAnims(A, name, { at, d, iter = 1, hold = false, first = {}, last = {}, fresh = false }) {
  const ms = (x) => Math.round(x * 1000) / 1000;
  at = ms(at); d = ms(Math.max(0.01, d));
  const total = iter === "infinite" ? Infinity : iter * d, r = Math.min(BLEND_SECS, total / 3), out = [];
  const add = (tag, frames, dur, delay, o = {}) => out.push(A(`${name}${tag}_add`, frames, dur, delay, { easing: "ease-in-out", fill: "none", neg: true, ...o }));
  const pc = (x) => (Math.max(0, Math.min(1, x)) * 100).toFixed(3);
  const i = awayFrom(first), o = hold || total === Infinity ? null : awayFrom(last);
  if (i && (at > 0.02 || (fresh && at > -0.02))) add("bi", `from{${awayFrame(i, -1)}}to{${awayFrame(i, 0)}}`, r, at);
  if (o) add("bo", `0%,${pc(1 - r / d)}%{${awayFrame(o, 0)}}100%{${awayFrame(o, -1)}}`, d, ms(at + (iter - 1) * d));   // over the last round's end
  if (iter === "infinite" || iter > 1) {
    const keys = [...new Set([...Object.keys(first), ...Object.keys(last)])];
    const jump = awayFrom(Object.fromEntries(keys.map((k) => [k, (last[k] || 0) - (first[k] || 0)])));
    if (jump) {   // every round starts where the last ended and glides to its own start; the first round has none before it
      const part = pc(Math.min(BLEND_SECS, d / 3) / d);
      add("bw", `0%{${awayFrame(jump, 1)}}${part}%,100%{${awayFrame(jump, 0)}}`, d, at, { iter });
      add("bf", `0%{${awayFrame(jump, -1)}}${part}%,100%{${awayFrame(jump, 0)}}`, d, at);
    }
  }
  return out;
}
// where one of your own movements is, away from rest, as a time round begins and ends: [first, last]
function moveEdges(st, amt, a) {
  if (st.kind === "keys") {
    const ks = keyList(st.keys, st.hold), m = st.mirror ? -1 : 1, f = (k, field, s) => (Number(k?.[field]) || 0) * s;
    return [ks[0], ks.at(-1)].map((k) => ({ rotate: f(k, "deg", amt * m), x: f(k, "x", amt * m), y: f(k, "y", amt) }));
  }
  if (st.kind === "swing") return [{ rotate: -12 * a }, { rotate: -12 * a }];
  if (st.kind === "spin") return [{ rotate: 0 }, { rotate: a < 0 ? -360 : 360 }];
  if (st.kind === "glow") { const o = Math.max(0, 1 - 0.45 * Math.abs(a)) - 1; return [{ opacity: o }, { opacity: o }]; }
  return [{}, {}];
}
// the drawn parts' own idle loops that don't begin at rest (THING_PARTS): where each begins (and ends)
const IDLE_EDGES = { tail: { turn: -14 }, "leg-l": { turn: -10 }, "leg-r": { turn: 10 }, fin: { turn: -10 }, leaves: { turn: -4 }, glow: { opacity: -0.45 } };
function idleBlend(A, name, part, at, d) {
  const e = IDLE_EDGES[part];
  return e ? blendAnims(A, name, { at, d, iter: "infinite", first: e, last: e }) : [];
}

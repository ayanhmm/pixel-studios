function tagsOfPic(pic) {
  if (pic && typeof pic === "object" && pic.tags) return pic.tags;
  const u = typeof pic === "object" ? pic?.url : pic;
  if (!u) return [];
  if (URL_TAGS[u]) return URL_TAGS[u];
  return (S.images || []).find((y) => u === "/" + y.url || u === y.url || u.endsWith("/" + y.url))?.tags || [];
}
function movesOf(pic) {
  if (pic && typeof pic === "object" && pic.moves) return pic.moves;
  const u = typeof pic === "object" ? pic?.url : pic;
  if (!u) return {};
  if (URL_MOVES[u]) return URL_MOVES[u];
  const x = (S.images || []).find((y) => u === "/" + y.url || u === y.url || u.endsWith("/" + y.url));
  return x?.moves || {};
}
// Moves of its own (✎ Edit → Movements): a part swings, nods, bobs, pulses, spins, blinks, glows or shakes, always, only
// while the narration is spoken, or only when it isn't.
// A picture's move (image.moves.custom[n]) as steps: a movement from Catalog → Templates → Movements, steps of its own
// (a movement being made), or an older single part + kind.
const movementOf = (id) => (S.movements || []).find((m) => m.id === id);
// Poses (2026-12-09, owner): ready joint angles from Catalog → Templates → Poses. poseEntry: a pose as a movement entry both
// players already play (each part held at its angles, the same fields as keys), put before every movement so they play over it.
const poseOf = (id) => (S.poses || []).find((q) => q.id === id);
const poseFits = (q, parts) => (q?.joints || []).every((j) => j.part === "whole" || j.part === "body" || parts.includes(j.part));
function poseEntry(id, type) {
  const q = id && typeof id === "object" ? id : id && poseOf(id);   // (a pose being made: the object itself)
  if (!q || moveType(q) !== type) return null;
  const at = (j, k) => { const o = { at: k }; ["deg", "swing", "twist", "x", "y"].forEach((f) => { if (Number(j[f])) o[f] = Number(j[f]); }); return o; };
  return { name: q.name, when: "always", steps: (q.joints || []).map((j) => ({ part: j.part, kind: "keys", duration: 2, keys: [at(j, 0), at(j, 1)] })) };
}
// (2026-12-03, owner) 2D and 3D movements are two types; a picture is offered, and does, only its own (Movements.TYPES)
const MOVE_TYPES = { "rigged-2d": "Drawn pictures (2D)", "3d": "3D objects" };
const moveType = (m) => m?.type || "rigged-2d";
const pictureType = (x) => x?.model ? "3d" : (x?.rig || []).length ? "rigged-2d" : "";
const typeFits = (id, type) => { const m = id ? movementOf(id) : null; return !m || moveType(m) === type; };   // an unknown or own one: left to its steps
// <option>s of movements: only those of the picture's type when it's known, else both, grouped by type
function moveOptions(list, type, sel = "") {
  const opt = (m) => `<option value="${esc(m.id)}" ${m.id === sel ? "selected" : ""}>${esc(m.name)}</option>`;
  if (type) return list.filter((m) => moveType(m) === type).map(opt).join("");
  return Object.entries(MOVE_TYPES).map(([k, l]) => { const xs = list.filter((m) => moveType(m) === k); return xs.length ? `<optgroup label="${l}">${xs.map(opt).join("")}</optgroup>` : ""; }).join("");
}
// Which steps, in order: the picture's own way (an override), else the movement's way for a kind of picture it's tagged
// with (its variants: an animal walks its own way), else the movement's own steps.
const wayFor = (m, tags = []) => (m?.variants || []).find((w) => (w.tags || []).length && w.tags.every((t) => tags.includes(t))) || null;
function moveSteps(c, tags = []) {
  if (c.steps) { const m = c.movement ? movementOf(c.movement) : null; return { steps: c.steps, when: c.when || m?.when, once: c.once ?? m?.once }; }
  if (c.movement) { const m = movementOf(c.movement), w = wayFor(m, tags); const steps = w?.steps || m?.steps; return steps ? { steps, when: c.when || w?.when || m.when, once: c.once ?? m.once } : null; }
  if (c.part && c.kind) return { steps: [{ part: c.part, kind: c.kind }], when: c.when };
  return null;
}
// Moves of its own: each step moves one named part (swing, nod, bob, pulse, spin, blink, glow, shake), so a movement can
// move several parts, and a part can do two at once (rotate, translate and scale add up, as on a 3D model; opacity:
// the later one). Each starts, ends and comes round without a jump (blend.js). Always, only while the words are spoken, or only when they aren't.
// keys (2026-12-01): a step's own keyframes [{at 0–1, deg?, x?, y?, ease?}]: turn and move (x, y: % of the part's own
// box), each key easing into the next. Amount scales them; mirror turns the other way. A first key after 0 starts from
// rest, a last before 1 goes back to the first (a loop).
// (2026-12-09) a key list as played: a first key after 0 starts from rest; a last before 1 goes back to the first (a loop),
// or, held (hold: turn to an angle and stay), stays there
function keyList(keys, hold = false) {
  const ks = [...(keys || [])].filter((k) => Number.isFinite(Number(k.at))).sort((p, q) => p.at - q.at);
  if (!ks.length) return ks;
  if (ks[0].at > 0) ks.unshift({ at: 0 });
  if (ks.at(-1).at < 1) ks.push({ ...(hold ? ks.at(-1) : ks[0]), at: 1 });
  return ks;
}
// The seven eases as curves (the same numbers as the 3D player's PS3D.curve, so a drawn coin turn and a 3D turn keep time)
const EASE_CURVES = { ease: [0.25, 0.1, 0.25, 1], in: [0.42, 0, 1, 1], out: [0, 0, 0.58, 1], "in-out": [0.42, 0, 0.58, 1], snap: [0.7, 0, 0.2, 1], back: [0.3, 1.6, 0.5, 1] };
function easeAt(name, x) {
  if (name === "linear") return x;
  const [x1, y1, x2, y2] = EASE_CURVES[name] || EASE_CURVES["in-out"], b = (p1, p2, t) => 3 * (1 - t) * (1 - t) * t * p1 + 3 * (1 - t) * t * t * p2 + t * t * t;
  let lo = 0, hi = 1, t = x;
  for (let i = 0; i < 40; i++) { t = (lo + hi) / 2; if (b(x1, x2, t) < x) lo = t; else hi = t; }
  return b(y1, y2, t);
}
function keyValAt(keys, u, field, hold = false) {
  const ks = keyList(keys, hold), of = (k) => Number(k[field]) || 0;
  if (!ks.length) return 0;
  for (let i = 1; i < ks.length; i++) if (u <= ks[i].at) { const a = ks[i - 1], b = ks[i]; return of(a) + (of(b) - of(a)) * easeAt(a.ease, (u - a.at) / Math.max(1e-6, b.at - a.at)); }
  return of(ks.at(-1));
}
// (2026-12-09, owner: "Coin turn for 2D too") a drawn character turning round (axis round): it can't really turn, so it's
// squashed to its edge and comes back mirrored, like a coin. With side and back variants (named “side…”, “back…”) each
// quarter of the turn shows the nearest view, squashed in and out of its own quarter. Sampled every 1/72 of the cycle, on
// the step's own eases: [scale frames, {front, side, back}: opacity frames, or null without views].
const COIN_N = 72;
function coinFrames(theta, views) {
  const sc = [], op = { front: [], side: [], back: [] }, pc = (j) => (j / COIN_N * 100).toFixed(2);
  const both = !!views?.side;   // the views need at least a side one; a back one is the front mirrored without it
  for (let j = 0; j <= COIN_N; j++) {
    const th = theta(j / COIN_N);
    let sx = Math.cos(th * Math.PI / 180), view = sx >= 0 || !views?.back ? "front" : "back";
    if (views?.back && !both) sx = Math.abs(sx);   // a back view, no side: the back drawn the right way round
    if (both) {
      const q = ((Math.round(th / 90) % 4) + 4) % 4, loc = th - Math.round(th / 90) * 90, sq = Math.max(0.02, Math.cos(2 * loc * Math.PI / 180));
      view = ["front", "side", views.back ? "back" : "front", "side"][q];
      sx = sq * (q === 3 || (q === 2 && !views.back) ? -1 : 1);
    }
    if (Math.abs(sx) < 0.02) sx = sx < 0 ? -0.02 : 0.02;
    sc.push(`${pc(j)}%{scale:${sx.toFixed(3)} 1}`);
    Object.keys(op).forEach((v) => op[v].push(`${pc(j)}%{opacity:${v === view ? 1 : 0}}`));
  }
  return [sc.join(""), views && (views.side || views.back) ? Object.fromEntries(Object.entries(op).filter(([v]) => v === "front" || views[v]).map(([v, l]) => [v, l.join("")])) : null];
}
const KEY_EASE = { linear: "linear", ease: "ease", in: "ease-in", out: "ease-out", "in-out": "ease-in-out", snap: "cubic-bezier(.7,0,.2,1)", back: "cubic-bezier(.3,1.6,.5,1)" };
function keysFrames(keys, amt = 1, mirror = false, hold = false) {
  const ks = keyList(keys, hold);
  if (!ks.length) return "";
  const m = mirror ? -1 : 1, f = (v) => (Number(v) || 0) * amt;
  return ks.map((k) => `${(k.at * 100).toFixed(2)}%{rotate:${(f(k.deg) * m).toFixed(2)}deg;translate:${(f(k.x) * m).toFixed(2)}% ${f(k.y).toFixed(2)}%;animation-timing-function:${KEY_EASE[k.ease] || "ease-in-out"}}`).join("");
}
function ownMoves(mv, parts, key, t0, said, P, A, tags = [], hear = null) {
  (mv.custom || []).forEach((c, n) => {
    if (c.on === false || !typeFits(c.movement, "rigged-2d")) return;
    const ms = moveSteps(c, tags);
    if (!ms) return;
    // (2026-12-01) c.element: one of a scene's moving elements (its parts are e1-wing-l…; "whole" is the element); c.from
    // with no c.to: a scene timeline entry that starts then and goes on
    const s0 = said[0]?.start ?? 0, s1 = said.at(-1)?.end ?? 0, when = c.from != null && c.to != null ? "window" : ms.when || "always", once = !!ms.once;   // once: each step one cycle
    const pOf = (p) => c.element ? (p === "whole" ? c.element : `${c.element}-${p}`) : p, tStart = c.from != null && c.to == null ? c.from : t0;
    let heard = !hear || !(c.sfx || []).length;   // its sounds (🔊), timed by its first step that's drawn
    ms.steps.forEach((st, k) => {
      if (st.kind === "show") {   // a face's (or any part's) position, shown for its duration; the part's other positions hidden meanwhile
        const lay = posLayers(parts, pOf(st.part)), tgt = lay.of(st.position);
        if (!tgt) return;
        const d = (Number(st.duration) || 1.5) / (Number(st.speed || 1) * Number(c.speed || 1)), wait = Number(st.delay) || 0, nm = `om${key}${n}x${k}`, o = { fill: "none", easing: "linear" };
        const put = (start, iter) => { P(tgt, [A(nm + "s", "0%,100%{opacity:1}", d, start, { ...o, iter })]); lay.all.filter((x) => x !== tgt).forEach((x) => P(x, [A(nm + "h", "0%,100%{opacity:0}", d, start, { ...o, iter })])); };
        const at = when === "window" ? c.from : when === "talking" ? s0 : when === "still" && said.length ? s1 : tStart;
        if (when === "talking" && !said.length) return;
        const iter = once ? 1 : when === "window" ? Math.max(1, Math.floor(Math.max(d, (c.to ?? c.from + d) - c.from) / d)) : when === "talking" ? Math.max(1, Math.floor((s1 - s0) / d)) : "infinite";
        put(at + wait, iter);
        if (!heard) { heard = true; hear(c.sfx, { start: at + wait, cycle: d, ...(iter === "infinite" ? {} : { iter }) }); }
        return;
      }
      const keyed = st.kind === "keys", f = OWN_MOVES[st.kind];
      // (2026-12-09) a whole character's turn: round is a coin turn, sideways a plain turn (as before), forward is 3D only
      const axis = (st.part === "whole" || st.part === "body") && (keyed || st.kind === "spin") ? st.axis || "" : "";
      if (axis === "forward") return;
      const part = axis ? pOf("whole") : pOf(st.part);
      if ((!f && !keyed) || (keyed && !(st.keys || []).length) || (!parts.includes(part) && part !== "whole")) return;
      const amt = Number(st.amount ?? 1) * Number(c.amount ?? 1), a = amt * (st.mirror ? -1 : 1), v = Number(st.speed || 1) * Number(c.speed || 1);
      const one = once || !!st.once || !!st.hold, fill = st.hold ? "forwards" : "none";   // once: one turn round; hold: stays at its last key
      const coin = axis === "round" ? coinFrames(keyed ? (u) => keyValAt(st.keys, u, "deg", st.hold) * a : (u) => (a < 0 ? -360 : 360) * u, P.views) : null;
      // a step's own duration (s) wins over its kind's (glow 1.6 s…), 2026-12-01; speed still divides it
      const [frames, dur0, easing] = coin ? [coin[0], keyed ? Number(st.duration) || 1.2 : 3, "linear"] : keyed ? [keysFrames(st.keys, amt, st.mirror, st.hold), Number(st.duration) || 1.2, "linear"] : f(a), dur = Number(st.duration) > 0 ? Number(st.duration) : dur0, d = dur / v, nm = `om${key}${n}x${k}`, o = { fill, easing: easing || "ease-in-out" };
      // rotate, translate and scale are added to what else moves the part (blend.js); glow (see-through) replaces
      const adds = st.kind !== "glow", tail = adds ? "_add" : "";
      // its delay (s) and phase (how far behind in its cycle: a knee a quarter behind its thigh)
      const wait = Number(st.delay) || 0, lag = ((Number(st.phase) || 0) % 1) * d;
      const iterW = one ? 1 : Math.max(1, Math.floor(Math.max(d, (c.to ?? c.from + d) - c.from) / d)), iterT = one ? 1 : Math.max(1, Math.floor((s1 - s0) / d));
      const run = (name, fr, oo = o) => when === "window" ? A(name, fr, d, c.from + wait + lag, { ...oo, iter: iterW })   // only while coming in, going out or moving across (or once: an action)
        : when === "talking" ? (said.length ? A(name, fr, d, s0 + wait + lag, { ...oo, iter: iterT }) : "")
        : one ? A(name, fr, d, (when === "still" && said.length ? s1 : tStart) + wait + lag, { ...oo, iter: 1 })
        : A(name, fr, d, (when === "still" && said.length ? s1 : tStart) + wait + (lag ? lag - d : 0), { ...oo, iter: "infinite", neg: true });   // a cycle early, so it's already in step
      if (!heard) { heard = true;
        if (when === "window") hear(c.sfx, { start: c.from, cycle: d, iter: iterW });
        else if (when === "talking") { if (said.length) hear(c.sfx, { start: s0, cycle: d, iter: iterT }); }
        else hear(c.sfx, { start: when === "still" && said.length ? s1 : tStart, cycle: d, ...(one ? { iter: 1 } : {}) }); }
      // where it starts, how long a time round takes and how many there are, as run() draws it (for the blends)
      const at0 = when === "window" ? c.from + wait + lag : when === "talking" ? s0 + wait + lag : (when === "still" && said.length ? s1 : tStart) + wait + (one ? lag : lag ? lag - d : 0);
      const iter = when === "window" ? iterW : when === "talking" ? iterT : one ? 1 : "infinite";
      const at = iter === "infinite" ? at0 : Math.max(0, at0);   // (A() starts a one-off no earlier than the scene)
      const same = [part, frames, d, at, iter].join("|");
      if ((P.seen ||= new Set()).has(same)) return;   // the very same movement given twice (the picture's and the template's) plays once, not doubled
      const main = run(nm + tail, frames);
      if (main) {
        P.seen.add(same);
        const [first, last] = coin ? [{}, {}] : moveEdges(st, amt, a);   // (a coin turn starts and ends facing us)
        P(part, [main, ...(P.noEdges ? [] : blendAnims(A, nm, { at, d, iter, hold: !!st.hold, first, last, fresh: !!c.fresh }))]);
      }
      if (coin?.[1] && main) {   // its views: the front is the picture itself; the side and back are drawn over it (sceneCharacter), each shown in its quarters
        const ov = { fill: "both", easing: "step-end" };
        P(part, [run(nm + "f", coin[1].front, ov)]);
        (P.coin ||= []).push(...["side", "back"].filter((w) => coin[1][w]).map((w) => ({ view: w, anims: [run(nm + w[0] + "s", frames, { ...o, fill: "both" }), run(nm + w[0], coin[1][w], ov)] })));
      }
    });
  });
}
// The kinds of move of your own: keyframes for an amount a (1 = as built), seconds, easing.
const OWN_MOVES = {
  swing: (a) => [`0%,100%{rotate:${(-12 * a).toFixed(1)}deg}50%{rotate:${(12 * a).toFixed(1)}deg}`, 1.2],
  nod: (a) => [`0%,100%{rotate:0deg}30%{rotate:${(8 * a).toFixed(1)}deg}60%{rotate:${(-3 * a).toFixed(1)}deg}`, 1.4],
  bob: (a) => [`0%,100%{translate:0 0}50%{translate:0 ${(-4 * a).toFixed(1)}%}`, 1.6],
  pulse: (a) => [`0%,100%{scale:1}50%{scale:${(1 + 0.08 * Math.abs(a)).toFixed(3)}}`, 1.2],
  spin: (a) => [`from{rotate:0deg}to{rotate:${a < 0 ? -360 : 360}deg}`, 3, "linear"],
  blink: () => ["0%,94%,100%{scale:1 1}97%{scale:1 .1}", 3.4, "linear"],
  glow: (a) => [`0%,100%{opacity:${Math.max(0, 1 - 0.45 * Math.abs(a)).toFixed(2)}}50%{opacity:1}`, 1.6],
  shake: (a) => [`0%,100%{translate:0 0}25%{translate:${(2 * a).toFixed(1)}% 0}75%{translate:${(-2 * a).toFixed(1)}% 0}`, 0.3],
};
// Where a part turns from when its drawing gives no data-pivot="x y" (in the SVG's own units, which is best).
const PART_ORIGIN = { head: "50% 100%", tail: "0% 50%", "wing-l": "100% 60%", "wing-r": "0% 60%", "ear-l": "50% 100%", "ear-r": "50% 100%", fin: "0% 50%", petals: "50% 100%", leaves: "50% 100%", hair: "50% 0%", cloth: "50% 0%" };
// The parts a drawn thing can name (id="ps-<part>"), and their loop: keyframes, seconds, easing. Pairs (-l, -r) are
// mirrored: wings flap together, legs take turns, eyes blink together.
const THING_PARTS = {
  tail: ["0%,100%{transform:rotate(-14deg)}50%{transform:rotate(14deg)}", 0.55],
  "wing-l": ["0%,100%{transform:rotate(0)}50%{transform:rotate(-28deg)}", 0.45],
  "wing-r": ["0%,100%{transform:rotate(0)}50%{transform:rotate(28deg)}", 0.45],
  head: ["0%,100%{transform:rotate(0)}30%{transform:rotate(-6deg)}70%{transform:rotate(5deg)}", 3.2],
  eyes: ["0%,94%,100%{transform:scaleY(1)}97%{transform:scaleY(.1)}", 3.4, "linear"],
  "eye-l": ["0%,94%,100%{transform:scaleY(1)}97%{transform:scaleY(.1)}", 3.4, "linear"],
  "eye-r": ["0%,94%,100%{transform:scaleY(1)}97%{transform:scaleY(.1)}", 3.4, "linear"],
  "ear-l": ["0%,80%,100%{transform:rotate(0)}86%{transform:rotate(-14deg)}92%{transform:rotate(4deg)}", 2.6],
  "ear-r": ["0%,80%,100%{transform:rotate(0)}86%{transform:rotate(14deg)}92%{transform:rotate(-4deg)}", 3.4],
  "leg-l": ["0%,100%{transform:rotate(-10deg)}50%{transform:rotate(10deg)}", 0.8],
  "leg-r": ["0%,100%{transform:rotate(10deg)}50%{transform:rotate(-10deg)}", 0.8],
  fin: ["0%,100%{transform:rotate(-10deg)}50%{transform:rotate(10deg)}", 1.1],
  petals: ["0%,100%{transform:scale(1)}50%{transform:scale(1.06)}", 2.8],
  leaves: ["0%,100%{transform:rotate(-4deg)}50%{transform:rotate(4deg)}", 2.4],
  hair: ["0%,100%{transform:rotate(0)}50%{transform:rotate(-1.2deg)}", 3.6],
  cloth: ["0%,100%{transform:rotate(0)}50%{transform:rotate(-3deg)}", 3],
  spin: ["from{transform:rotate(0)}to{transform:rotate(360deg)}", 3, "linear"],
  glow: ["0%,100%{opacity:.55}50%{opacity:1}", 1.6],
  flame: ["0%,100%{transform:scale(1,1)}25%{transform:scale(.94,1.08)}50%{transform:scale(1.05,.95)}75%{transform:scale(.97,1.05)}", 0.7],
};
// SVG characters' code, fetched once (scenes are drawn without waiting: a character not loaded yet shows as a picture).
const SVG_TEXT = {};
function svgChar(url) {
  if (!url || !/\.svg(\?|$)/i.test(url)) return url;
  if (typeof SVG_TEXT[url] === "string") return { url, svg: SVG_TEXT[url] };
  if (!SVG_TEXT[url]) SVG_TEXT[url] = fetch(url).then((r) => r.ok ? r.text() : "").then((t) => { SVG_TEXT[url] = /<svg[\s>]/i.test(t) ? t : ""; return SVG_TEXT[url]; }).catch(() => (SVG_TEXT[url] = ""));
  return url;
}
setTimeout(() => [...SAMPLE.chars, ...SAMPLE.things].forEach(svgChar), 0);   // the preview characters, loaded once
const svgChars = async (urls) => { await Promise.all(urls.map((u) => (svgChar(u), SVG_TEXT[u]))); return urls.map(svgChar); };

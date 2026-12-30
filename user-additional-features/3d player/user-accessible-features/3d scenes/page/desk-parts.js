// 3D scenes: the desk's own small pieces (2026-12-26): the towns to start from, the plan seen from above, moving the camera by hand, and the bits of
// form its tabs share. Names start with sc3.

/** The desk's tabs: {id, icon, label, at (its place in the row), html(D), wire(D, pane)}. Each desk-*.js puts its own here. */
const SC3_TABS = [];

/** Ready towns: a land's recipe each. Any world you saved can be used too. */
const SC3_TOWNS = [
  ["town", "Town street", { kit: "blocky-world", seed: 14, size: 40, biome: "meadow", hills: 0.1, trees: 0.35, water: "none", centre: "town", path: false, scatter: { flowers: 1, bushes: 1 } }],
  ["village", "Little village", { kit: "blocky-world", seed: 7, size: 40, biome: "meadow", hills: 0.2, trees: 0.45, water: "none", centre: "village", path: true, scatter: { flowers: 2, lamps: 1, fences: 1 } }],
  ["market", "Market square", { kit: "blocky-world", seed: 21, size: 40, biome: "meadow", hills: 0.1, trees: 0.35, water: "none", centre: "market", path: true, scatter: { crates: 2, lamps: 2, flowers: 1 } }],
  ["farm", "Farm", { kit: "blocky-world", seed: 12, size: 40, biome: "meadow", hills: 0.2, trees: 0.4, water: "none", centre: "farm", path: true, scatter: { hay: 2, pumpkins: 2, fences: 2 } }],
  ["castle", "Castle green", { kit: "blocky-world", seed: 5, size: 56, biome: "meadow", hills: 0.2, trees: 0.4, water: "none", centre: "castle", path: true, scatter: { flags: 2, flowers: 2 } }],
  ["snow", "Snowy village", { kit: "blocky-world", seed: 9, size: 40, biome: "snow", hills: 0.2, trees: 0.5, water: "none", centre: "village", path: true, scatter: { lamps: 2 } }],
  ["smooth", "Smooth village", { kit: "basic-world", seed: 7, size: 40, biome: "meadow", hills: 0.3, trees: 0.5, water: "none", centre: "village", path: true, scatter: { flowers: 2 } }],
];
const sc3Towns = () => SC3_TOWNS.filter(([, , w]) => WD_KITS[w.kit]);
const sc3World = (recipe) => wdModern({ time: "noon", weather: "clear", shape: "vertical", clouds: true, ...recipe });

const sc3Town = (id) => { const t = sc3Towns().find(([x]) => x === id); return t ? sc3World(t[2]) : null; };

/** The land seen straight from above, as a picture's address: a cut below its clouds, without the cast. */
function sc3Above(stage, px = 420) {
  const { S } = stage, { THREE } = S, n = S.w.size, was = { bg: S.scene.background, fog: S.scene.fog, w: S.renderer.domElement.width, h: S.renderer.domElement.height }, cam = new THREE.OrthographicCamera(-n / 2, n / 2, n / 2, -n / 2, 0.1, 60);
  cam.position.set(n / 2, 22.5, n / 2); cam.up.set(0, 0, -1); cam.lookAt(n / 2, 0, n / 2);
  const hide = [...stage.cast, ...(stage.props?.list || [])]; hide.forEach((a) => { a.root.visible = false; }); S.scene.fog = null; S.renderer.setSize(px, px, false); S.renderer.render(S.scene, cam);
  const url = S.renderer.domElement.toDataURL("image/jpeg", 0.85);
  S.scene.fog = was.fog; S.renderer.setSize(was.w, was.h, false); hide.forEach((a) => { a.root.visible = true; });
  return url;
}

/** Moving the camera with the mouse, a finger or the keys. now(): the camera it starts from; moved(cam): after each move; grab(event, canvas): {move(event), end()} when something in the picture is dragged instead, else null. Drag: round what it looks at; Shift or two fingers: slide; wheel: nearer and further. */
function sc3Fly(cv, now, moved, grab = () => null) {
  const held = new Map(); let gap = 0, thing = null;
  const turn = (c, dx, dy) => { const v = c.pos.map((p, i) => p - c.look[i]), r = Math.hypot(...v) || 1; let a = Math.atan2(v[0], v[2]) - dx * 0.008, e = Math.asin(v[1] / r) + dy * 0.008; e = Math.max(-0.5, Math.min(1.5, e)); return { ...c, pos: [c.look[0] + r * Math.cos(e) * Math.sin(a), c.look[1] + r * Math.sin(e), c.look[2] + r * Math.cos(e) * Math.cos(a)] }; };
  const slide = (c, dx, dy) => { const v = c.look.map((p, i) => p - c.pos[i]), r = Math.hypot(...v) || 1, k = r / (cv.clientHeight || 500) * 0.9, f = Math.hypot(v[0], v[2]) || 1, right = [-v[2] / f, 0, v[0] / f], by = [-dx * k * right[0], dy * k, -dx * k * right[2]]; return { ...c, pos: c.pos.map((p, i) => p + by[i]), look: c.look.map((p, i) => p + by[i]) }; };
  const near = (c, k) => { const v = c.pos.map((p, i) => p - c.look[i]), r = Math.hypot(...v), to = Math.max(0.6, Math.min(90, r * k)); return { ...c, pos: c.look.map((p, i) => p + v[i] * to / r) }; };
  const go = (c, fwd, side) => { const v = c.look.map((p, i) => p - c.pos[i]), f = Math.hypot(v[0], v[2]) || 1, by = [(v[0] * fwd - v[2] * side) / f, 0, (v[2] * fwd + v[0] * side) / f]; return { ...c, pos: c.pos.map((p, i) => p + by[i]), look: c.look.map((p, i) => p + by[i]) }; };
  cv.onpointerdown = (e) => { cv.setPointerCapture(e.pointerId); held.set(e.pointerId, [e.clientX, e.clientY]); gap = 0; cv.focus(); if (held.size === 1) thing = grab(e, cv); };
  cv.onpointermove = (e) => {
    const was = held.get(e.pointerId); if (!was) return; if (thing) { thing.move(e); return; }
    const dx = e.clientX - was[0], dy = e.clientY - was[1]; held.set(e.pointerId, [e.clientX, e.clientY]); if (!dx && !dy) return;
    if (held.size > 1) { const [a, b] = [...held.values()], d = Math.hypot(a[0] - b[0], a[1] - b[1]); let c = slide(now(), dx / 2, dy / 2); if (gap) c = near(c, gap / d); gap = d; moved(c); return; }
    moved(e.shiftKey || e.buttons === 2 ? slide(now(), dx, dy) : turn(now(), dx, dy));
  };
  cv.onpointerup = cv.onpointercancel = (e) => { held.delete(e.pointerId); gap = 0; const it = thing; thing = null; it?.end(); };
  cv.oncontextmenu = (e) => e.preventDefault();
  cv.onwheel = (e) => { e.preventDefault(); moved(near(now(), Math.exp(Math.max(-60, Math.min(60, e.deltaY)) * 0.004))); };
  cv.onkeydown = (e) => {
    const k = e.key.toLowerCase(), way = { w: [0.6, 0], arrowup: [0.6, 0], s: [-0.6, 0], arrowdown: [-0.6, 0], a: [0, -0.6], arrowleft: [0, -0.6], d: [0, 0.6], arrowright: [0, 0.6] }[k]; if (e.metaKey || e.ctrlKey || e.altKey) return;
    if (way) { e.preventDefault(); moved(go(now(), ...way)); } else if (k === "e" || k === "q") { const up = k === "e" ? 0.5 : -0.5, c = now(), lift = (v) => [v[0], v[1] + up, v[2]]; moved({ ...c, pos: lift(c.pos), look: lift(c.look) }); }
  };
}
const SC3_FLY_SAYS = "Drag to look round · Shift and drag to slide · wheel for nearer and further · W A S D to move";

/** A small number box with its name. */
/** The three ways a thing or somebody is turned, in degrees. cls: the start of its boxes' names; q: what is turned. */
const sc3Turns = (cls, q) => sc3Box(`${cls}turn`, "Horizontal", q.turn, { min: -360, max: 360, step: 15, unit: "°", tip: "Turned round: 0 is towards the front, 90 towards the right of the plan" }) + sc3Box(`${cls}tilt`, "Vertical", q.tilt || 0, { min: -90, max: 90, step: 5, unit: "°", tip: "Tipped towards its front (minus: back): 90 lies flat" }) + sc3Box(`${cls}roll`, "Lean", q.roll || 0, { min: -180, max: 180, step: 5, unit: "°", tip: "Leaned over to its side" });
const sc3Box = (cls, label, value, { min, max, step = 0.1, unit = "", tip = "", hold = "" } = {}) => `<label class="s3-f"${tip ? ` data-tip="${esc(tip)}"` : ""}>${esc(label)} <input type="number" form="none" class="${cls}" min="${min}" max="${max}" step="${step}" value="${esc(value)}"${hold ? ` placeholder="${esc(hold)}"` : ""}>${unit ? `<span class="muted">${unit}</span>` : ""}</label>`;
const sc3Pick = (cls, label, list, value) => `<label class="s3-f">${esc(label)} <select class="${cls}">${optionList(list, value)}</select></label>`;
/** Made of (2026-12-27, world-surface.js): a thing or a character as paper, card or felt; None keeps it as it is. */
const SC3_MADE = [["none", "As it is"], ["paper", "Paper"], ["card", "Card"], ["felt", "Felt"]];
const sc3Made = (cls, x) => sc3Pick(cls, "Made of", SC3_MADE, x.made || "none");
const sc3Cue = (value, what, x = null, marks = null) => `<label class="s3-f s3-cue" data-tip="${esc(what)} when this word is said in the scene. Here, without a voice, it follows the one before.">Starts on the word <input type="text" class="s3-word" maxlength="60" value="${esc(value || "")}" placeholder="after the one before"></label>${x ? sc3Beat(x, marks, what) : ""}`;
/** (2026-12-30) On a beat: a moment of the scene's named marks (a song's beats, for one) in place of a word. Shown when the scene has marks (Voice tab:
 *  a video's scene) or this already has a beat; the first 64 of each list. A beat these scenes don't have is kept, and named so. */
function sc3Beat(x, marks, what = "It starts") {
  const lists = Object.entries(marks && typeof marks === "object" ? marks : {}).filter(([, m]) => Array.isArray(m?.times) && m.times.length);
  if (!lists.length && !x.beat) return "";
  const opts = lists.flatMap(([name, m]) => { const label = String(m.label || name).slice(0, 40);
    return [[`mark:${name}:first`, `${label}: the first`], [`mark:${name}:last`, `${label}: the last`], ...m.times.slice(0, 64).map((t, n) => [`mark:${name}:${n}`, `${label}: number ${n + 1} (${sc3Secs(Number(t))})`])]; });
  if (x.beat && !opts.some(([v]) => v === x.beat)) opts.push([x.beat, `${typeof timeMarkLabel === "function" ? timeMarkLabel(x.beat, marks) : x.beat} (not in these scenes)`]);
  return `<label class="s3-f s3-cue" data-tip="${esc(what)} on this beat of the scene's song (choose a video's scene in the Voice tab to see its beats). Without it, it follows the one before.">On a beat <select class="s3-beat">${optionList([["", "No beat"], ...opts], x.beat || "")}</select></label>`;
}
/** Wires a beat box: choosing a beat takes the word away (one or the other), and a word takes the beat away. */
function sc3BeatWire(box, x, done) {
  const b = $(".s3-beat", box), w = $(".s3-word", box); if (!b) return;
  b.onchange = () => { if (b.value) { x.beat = b.value; delete x.word; if (w) w.value = ""; } else delete x.beat; done(); };
}
const sc3Secs = (s) => `${Math.round(s * 10) / 10} s`;

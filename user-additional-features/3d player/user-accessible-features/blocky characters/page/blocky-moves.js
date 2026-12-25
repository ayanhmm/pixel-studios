// Blocky characters: Movements (2026-12-25, owner: "add a properly functioning blocky movements tab"). Movements made for a blocky body: a head, a body,
// arms and legs that bend at the elbow and knee, and no hands, feet or fingers. Pick a kind, set its sliders, watch it on one of your blocky characters,
// and save it as an ordinary 3D movement card (Catalog → Templates → Movements). Each kind writes its own keys (no clip, no third-party code); every one
// starts at rest and comes back to rest or holds, and a walk, run or dance loops. Names start with bm.
//
// The parts it moves: arm-l/-r (the shoulder), forearm-l/-r (the elbow), leg-l/-r (the hip), shin-l/-r (the knee), spine, head, body (the whole figure).
// "-l" is the one on the screen's left (the figure's own right), as everywhere in the studio. A key's fields: deg (sideways: an arm out, the body turning),
// swing (forward and back: an arm up in front is negative; a leg forward is negative; a knee bends positive; a spine leaning forward is positive), y (the body's height:
// negative is up).

const bmSlider = (key, label, min, max, step, def) => ({ key, label, min, max, step, def });
const bmChoice = (key, label, names, def) => ({ key, label, options: Object.keys(names), names, def });
const BM_SIDE = (both) => bmChoice("hand", "Which arm (its own: its right is on the screen's left)", { right: "Its right", left: "Its left", ...(both ? { both: "Both" } : {}) }, "right");
const BM_THEN = (keep, back, def = "back") => bmChoice("then", "Then", { back, keep }, def);
const bmSides = (hand) => (hand === "both" ? ["l", "r"] : [hand === "right" ? "l" : "r"]);   // the figure's own right is on the screen's left
const bmOut = (s, a) => (s === "r" ? -a : a);   // an arm out to the side by a degrees
const bmArm = (s, o) => ({ [`arm-${s}`]: { ...(o.out != null ? { deg: bmOut(s, o.out) } : {}), swing: o.up ?? 0 }, ...(o.elbow != null ? { [`forearm-${s}`]: { swing: -o.elbow } } : {}) });
const bmArms = (sides, o) => Object.assign({}, ...sides.map((s) => bmArm(s, o)));
const bmLeg = (s, hip, knee = 0) => ({ [`leg-${s}`]: { swing: -hip }, [`shin-${s}`]: { swing: knee } });
/** Both legs bent with the feet staying on the floor (a hip angle a, a knee b): the body comes down by what that shortens them (in % of the height). */
function bmSquat(a, b) {
  const rad = Math.PI / 180;
  return { body: { y: 23.2 * (1 - Math.cos(a * rad)) + 23.9 * (1 - Math.cos((b - a) * rad)) }, ...bmLeg("l", a, b), ...bmLeg("r", a, b) };
}
const bmThen = (pose, go, v, back = go) => {
  const moments = [{ t: 0, pose: {} }, { t: go, pose }];
  if (v.then !== "keep") moments.push({ t: go + v.stay, pose }, { t: go + v.stay + back, pose: {} });
  return { moments, hold: v.then === "keep" };
};
const bmSmooth = (x) => x * x * (3 - 2 * x);
/** A way taken in a few straight pieces (what one key can't follow): [{t, pose, ease: "linear"}] from time t0. */
const bmSampled = (t0, seconds, at, pieces = 4) => Array.from({ length: pieces }, (_, i) => ({ t: t0 + seconds * (i + 1) / pieces, pose: at(bmSmooth((i + 1) / pieces)), ease: "linear" }));
/** A pose between rest (0) and a pose (1): every number scaled. */
const bmScale = (pose, f) => Object.fromEntries(Object.entries(pose).map(([p, v]) => [p, Object.fromEntries(Object.entries(v).map(([k, n]) => [k, n * f]))]));
const bmMerge = (...poses) => { const out = {}; for (const p of poses) for (const [part, v] of Object.entries(p)) out[part] = { ...(out[part] || {}), ...v }; return out; };
/** The legs and arms of one stride: one leg forward by `sw`, the other back, the arms the other way round. */
const bmStride = (sw, elbow, flip) => { const f = flip ? -1 : 1;
  return bmMerge({ "leg-l": { swing: -sw * f }, "leg-r": { swing: sw * 0.75 * f }, "shin-l": { swing: f > 0 ? 8 : 22 }, "shin-r": { swing: f > 0 ? 22 : 8 },
    "arm-l": { swing: sw * 0.9 * f }, "arm-r": { swing: -sw * 0.9 * f }, "forearm-l": { swing: -elbow * (f > 0 ? 0.3 : 1) }, "forearm-r": { swing: -elbow * (f > 0 ? 1 : 0.3) } }); };

const BM_KINDS = {
  walk: { label: "Walk", group: "Getting around", loop: true, what: "A blocky walk: the legs and arms swing in step, round and round.",
    params: [bmSlider("speed", "How fast", 0.5, 2.5, 0.1, 1), bmSlider("swing", "How far the legs swing (degrees)", 10, 60, 1, 32)],
    make: (v) => { const T = 1 / v.speed, a = bmStride(v.swing, 8, false), b = bmStride(v.swing, 8, true);
      return { moments: [{ t: 0, pose: a }, { t: T / 2, pose: b }, { t: T, pose: a }], loop: true }; } },
  run: { label: "Run", group: "Getting around", loop: true, what: "A run: bigger strides, elbows bent, leaning in.",
    params: [bmSlider("speed", "How fast", 0.5, 2.5, 0.1, 1.2), bmSlider("swing", "How far the legs swing (degrees)", 30, 80, 1, 52)],
    make: (v) => { const T = 0.7 / v.speed, lean = { spine: { swing: 10 } }, a = bmMerge(bmStride(v.swing, 85, false), lean), b = bmMerge(bmStride(v.swing, 85, true), lean);
      return { moments: [{ t: 0, pose: a }, { t: T / 2, pose: b }, { t: T, pose: a }], loop: true }; } },
  jump: { label: "Jump", group: "Getting around", what: "Crouches, springs up with the arms swinging up, and lands.",
    params: [bmSlider("height", "How high (% of its own height)", 5, 60, 1, 25), bmSlider("time", "How long it takes (seconds)", 0.6, 2.5, 0.1, 1.1)],
    make: (v) => { const k = v.time / 1.1, crouch = bmMerge(bmSquat(40, 80), { spine: { swing: 18 } }, bmArms(["l", "r"], { up: 35, out: 8 })),
      air = bmMerge({ body: { y: -v.height } }, bmLeg("l", 8, 14), bmLeg("r", 8, 14), bmArms(["l", "r"], { up: -150, out: 25 })), land = bmMerge(bmSquat(30, 60), { spine: { swing: 12 } }, bmArms(["l", "r"], { up: -20, out: 15 }));
      return { moments: [{ t: 0, pose: {} }, { t: 0.28 * k, pose: crouch }, { t: 0.58 * k, pose: air }, { t: 0.85 * k, pose: land }, { t: 1.1 * k, pose: {} }] }; } },
  turn: { label: "Turn", group: "Getting around", what: "The whole figure turns on the spot, then stays that way or turns back.",
    params: [bmSlider("angle", "Turn to (degrees: 90 faces the screen's right, -90 its left, 180 shows its back)", -360, 360, 5, 90), bmSlider("time", "How long the turn takes (seconds)", 0.3, 4, 0.1, 1),
      BM_THEN("Stay that way", "Turn back", "keep"), bmSlider("stay", "If turning back: how long it waits first (seconds)", 0.2, 8, 0.1, 1.5)],
    make: (v) => { if (!v.angle) throw new Error("Choose an angle other than 0 to turn to."); return bmThen({ body: { deg: v.angle } }, Math.max(v.time, Math.abs(v.angle) / 360), v); } },
  sit: { label: "Sit down and stand up", group: "Getting around", what: "Sits down (draw a seat behind it), then stands up or stays seated. Turn the view to see it from the side.",
    params: [bmSlider("stay", "How long it stays seated (seconds)", 0.5, 10, 0.1, 2), BM_THEN("Stay seated", "Stand up again")],
    make: (v) => { const at = (s) => bmMerge(bmSquat(90 * s, 90 * s), { spine: { swing: 3 * s + 14 * Math.sin(Math.PI * s) } }, bmArms(["l", "r"], { up: -50 * s, elbow: 40 * s }));
      const moments = [{ t: 0, pose: {}, ease: "linear" }, ...bmSampled(0, 1.2, at)];
      if (v.then !== "keep") moments.push({ t: 1.2 + v.stay, pose: at(1), ease: "linear" }, ...bmSampled(1.2 + v.stay, 1.1, (s) => at(1 - s)));
      return { moments, hold: v.then === "keep" }; } },
  raise: { label: "Raise an arm", group: "Arms", what: "An arm (or both) goes straight up: asking, volunteering, hailing, surrender.",
    params: [BM_SIDE(true), bmSlider("high", "How high (0: out in front, 100: straight up)", 0, 100, 5, 100), BM_THEN("Keep it up", "Lower it"), bmSlider("stay", "If lowered: how long it stays up first (seconds)", 0.2, 8, 0.1, 1.5)],
    make: (v) => bmThen(bmArms(bmSides(v.hand), { up: -90 - 70 * v.high / 100, out: 6 }), 0.7, v) },
  wave: { label: "Wave", group: "Arms", what: "An arm goes up beside the head and sways from side to side, then goes down.",
    params: [BM_SIDE(true), bmSlider("speed", "How fast", 0.5, 2, 0.1, 1), bmSlider("times", "How many waves", 1, 6, 1, 3)],
    make: (v) => { const sides = bmSides(v.hand), a = bmArms(sides, { up: -155, out: 12 }), b = bmArms(sides, { up: -155, out: 45 }), half = 0.3 / v.speed, moments = [{ t: 0, pose: {} }, { t: 0.6, pose: a }];
      let t = 0.6; for (let i = 0; i < v.times; i++) moments.push({ t: (t += half), pose: b }, { t: (t += half), pose: a });
      moments.push({ t: t + 0.6, pose: {} }); return { moments }; } },
  point: { label: "Point", group: "Arms", what: "An arm goes out straight and points.",
    params: [bmChoice("way", "Which way", { forward: "Forward, at the viewer", right: "To the screen's right", left: "To the screen's left", up: "Up" }, "right"), BM_SIDE(false), BM_THEN("Keep pointing", "Put the arm down"), bmSlider("stay", "If put down: how long it points first (seconds)", 0.2, 8, 0.1, 1.5)],
    make: (v) => { const s = v.way === "left" ? "r" : v.way === "right" ? "l" : bmSides(v.hand)[0], o = { forward: { up: -90 }, up: { up: -170 }, right: { up: -4, out: 90 }, left: { up: -4, out: 90 } }[v.way];
      return bmThen(bmArm(s, o), 0.6, v); } },
  clap: { label: "Clap", group: "Arms", what: "Both arms come up in front, the elbows bent, and the forearms clap.",
    params: [bmSlider("speed", "How fast", 0.5, 2.5, 0.1, 1), bmSlider("claps", "How many claps", 1, 6, 1, 4)],
    make: (v) => { const open = bmArms(["l", "r"], { up: -55, out: 22, elbow: 70 }), shut = bmArms(["l", "r"], { up: -55, out: -4, elbow: 90 }), moments = [{ t: 0, pose: {} }, { t: 0.5, pose: open }];
      let t = 0.5; for (let i = 0; i < v.claps; i++) moments.push({ t: (t += 0.25 / v.speed), pose: shut }, { t: (t += 0.25 / v.speed), pose: open });
      moments.push({ t: t + 0.5, pose: {} }); return { moments }; } },
  shrug: { label: "Shrug", group: "Arms", what: "The forearms come out, the head tilts: no idea.",
    params: [bmSlider("size", "How big", 0.3, 1.3, 0.05, 1)],
    make: (v) => { const up = bmMerge(bmArms(["l", "r"], { up: -25, out: 22, elbow: 85 }), { head: { deg: 12 } }), p = bmScale(up, v.size); return { moments: [{ t: 0, pose: {} }, { t: 0.45, pose: p }, { t: 1.35, pose: p }, { t: 1.9, pose: {} }] }; } },
  punch: { label: "Punch", group: "Fighting", what: "An arm is drawn back and thrown straight forward, the body turning with it.",
    params: [bmChoice("hand", "Which arm (its own)", { right: "Its right", left: "Its left" }, "right"), bmSlider("time", "How long it takes (seconds)", 0.4, 1.6, 0.05, 0.8)],
    make: (v) => { const s = bmSides(v.hand)[0], k = v.time / 0.8, wind = bmMerge(bmArm(s, { up: 25, elbow: 105 }), { spine: { twist: s === "l" ? -18 : 18 } }), hit = bmMerge(bmArm(s, { up: -90, elbow: 0 }), { spine: { twist: s === "l" ? 22 : -22, swing: 6 } });
      return { moments: [{ t: 0, pose: {} }, { t: 0.3 * k, pose: wind }, { t: 0.45 * k, pose: hit }, { t: 0.62 * k, pose: hit }, { t: 0.8 * k, pose: {} }] }; } },
  swing: { label: "Sword swing", group: "Fighting", what: "An arm goes up and back and swings down through: for a held sword or a blow.",
    params: [bmChoice("hand", "Which arm (its own)", { right: "Its right", left: "Its left" }, "right"), bmSlider("time", "How long it takes (seconds)", 0.5, 1.8, 0.05, 0.9)],
    make: (v) => { const s = bmSides(v.hand)[0], k = v.time / 0.9, up = bmMerge(bmArm(s, { up: -165, out: 15, elbow: 50 }), { spine: { swing: -8 } }), down = bmMerge(bmArm(s, { up: -35, out: 10, elbow: 5 }), { spine: { swing: 16 } });
      return { moments: [{ t: 0, pose: {} }, { t: 0.35 * k, pose: up }, { t: 0.5 * k, pose: down }, { t: 0.7 * k, pose: down }, { t: 0.9 * k, pose: {} }] }; } },
  hit: { label: "Hit reaction", group: "Fighting", what: "Knocked by a blow: the body jerks back, the head snaps, the arms fly out, then it recovers.",
    params: [bmSlider("strength", "How hard", 0.3, 2, 0.1, 1), bmSlider("time", "How long it takes (seconds)", 0.5, 1.6, 0.05, 0.9)],
    make: (v) => { const k = v.time / 0.9, hit = bmMerge({ spine: { swing: -22 * v.strength }, head: { swing: -22 * v.strength }, body: { y: 3 * v.strength } }, bmArms(["l", "r"], { up: -30 * v.strength, out: 40 * v.strength, elbow: 30 }), bmLeg("l", -10 * v.strength, 6), bmLeg("r", 6, 6)), after = bmScale(hit, 0.3);
      return { moments: [{ t: 0, pose: {} }, { t: 0.15 * k, pose: hit }, { t: 0.45 * k, pose: hit }, { t: 0.7 * k, pose: after }, { t: 0.9 * k, pose: {} }] }; } },
  nod: { label: "Nod or shake the head", group: "Head and body", what: "Yes (a nod) or no (the head turns side to side).",
    params: [bmChoice("which", "Which", { nod: "Nod (yes)", shake: "Shake (no)" }, "nod"), bmSlider("far", "How far (degrees)", 5, 40, 1, 18), bmSlider("times", "How many times", 1, 6, 1, 2)],
    make: (v) => { const nod = v.which === "nod", a = { head: nod ? { swing: v.far } : { twist: -v.far } }, b = { head: nod ? { swing: -v.far * 0.15 } : { twist: v.far } }, moments = [{ t: 0, pose: {} }];
      let t = 0; for (let i = 0; i < v.times; i++) moments.push({ t: (t += i || nod ? 0.3 : 0.2), pose: a }, { t: (t += nod ? 0.28 : 0.35), pose: b });
      moments.push({ t: t + 0.3, pose: {} }); return { moments }; } },
  bow: { label: "Bow", group: "Head and body", what: "Bends forward from the waist, holds, and comes up. From the front it looks like the body getting shorter.",
    params: [bmSlider("depth", "How deep (degrees)", 10, 80, 1, 40), bmSlider("stay", "How long it stays down (seconds)", 0, 5, 0.1, 0.8)],
    make: (v) => { const d = v.depth, down = { spine: { swing: d }, head: { swing: d * 0.25 }, "arm-l": { swing: -d * 0.8 }, "arm-r": { swing: -d * 0.8 } }, go = 0.5 + d / 100;
      return { moments: [{ t: 0, pose: {} }, { t: go, pose: down }, { t: go + v.stay, pose: down }, { t: go * 2 + v.stay, pose: {} }] }; } },
  dance: { label: "Dance", group: "Head and body", loop: true, what: "A bouncing dance: the knees dip, the arms pump up and down in turn, the head nods.",
    params: [bmSlider("speed", "How fast", 0.5, 2.5, 0.1, 1), bmSlider("size", "How big", 0.3, 1.3, 0.05, 1)],
    make: (v) => { const T = 1 / v.speed, a = bmMerge(bmSquat(22, 44), bmArm("l", { up: -150, out: 30, elbow: 40 }), bmArm("r", { up: -40, out: 15, elbow: 70 }), { head: { deg: 10, swing: 6 } }),
      b = bmMerge(bmSquat(22, 44), bmArm("r", { up: -150, out: 30, elbow: 40 }), bmArm("l", { up: -40, out: 15, elbow: 70 }), { head: { deg: -10, swing: 6 } }), up = bmMerge({ body: { y: -4 } }, bmArm("l", { up: -90, out: 30 }), bmArm("r", { up: -90, out: 30 }));
      const A = bmScale(a, v.size), B = bmScale(b, v.size), U = bmScale(up, v.size);
      return { moments: [{ t: 0, pose: A }, { t: T / 4, pose: U }, { t: T / 2, pose: B }, { t: T * 3 / 4, pose: U }, { t: T, pose: A }], loop: true }; } },
  idle: { label: "Idle breathing", group: "Head and body", loop: true, what: "Standing still, breathing: the chest and shoulders move a little, the arms hang loose.",
    params: [bmSlider("size", "How much", 0.3, 2, 0.1, 1), bmSlider("time", "Length of a breath (seconds)", 2, 6, 0.1, 3.5)],
    make: (v) => { const a = bmScale({ spine: { swing: 1.2 }, head: { swing: 0.8 }, "arm-l": { deg: 1.5 }, "arm-r": { deg: -1.5 }, body: { y: -0.4 } }, v.size); return { moments: [{ t: 0, pose: {} }, { t: v.time / 2, pose: a }, { t: v.time, pose: {} }], loop: true }; } },
};
const BM_GROUPS = ["Getting around", "Arms", "Fighting", "Head and body"];

const bmRound = (n) => Math.round(n * 10) / 10 || 0;
/** Moments → a movement's steps. moments: [{t, pose: {part: {deg, swing, twist, y}}, ease?}]. A part a moment doesn't name is at rest there; parts that never leave rest are left out. */
function bmSteps(moments, hold = false) {
  const total = Math.max(0.1, Math.min(20, moments.at(-1).t)), parts = [], out = [];
  for (const m of moments) for (const p of Object.keys(m.pose)) if (!parts.includes(p)) parts.push(p);
  for (const part of parts) {
    let moved = false, last = -1;
    const keys = moments.map((m) => {
      const key = { at: Math.round(Math.min(1, m.t / total) * 10000) / 10000};
      for (const [f, n] of Object.entries(m.pose[part] || {})) if (bmRound(n)) { key[f] = bmRound(n); moved = true; }
      if (m.ease) key.ease = m.ease;
      return key;
    }).filter((k) => (k.at > last ? ((last = k.at), true) : false));
    if (moved) out.push({ part, kind: "keys", duration: Math.round(total * 100) / 100, keys, ...(hold ? { hold: true } : {}) });
  }
  return out;
}
/** A kind's values with every number held to its slider's range and every choice to its list (missing ones: the default). */
function bmValues(type, values = {}) {
  const t = BM_KINDS[type]; if (!t) throw new Error("Unknown kind of blocky movement: " + String(type).slice(0, 30));
  return Object.fromEntries(t.params.map((p) => { const v = values[p.key];
    if (p.options) return [p.key, p.options.includes(v) ? v : p.def];
    const n = v === "" || v == null ? NaN : Number(v); return [p.key, Number.isFinite(n) ? Math.max(p.min, Math.min(p.max, n)) : p.def]; }));
}
/** The movement of a kind: {steps, loops, held, seconds}. Throws, in plain words, when nothing would move. */
function bmMake(type, values = {}) {
  const made = BM_KINDS[type] && BM_KINDS[type].make(bmValues(type, values)), steps = bmSteps(made.moments, !!made.hold);
  if (!steps.length) throw new Error("Nothing would move with those settings.");
  return { steps, loops: !!made.loop, held: !!made.hold, seconds: steps[0].duration };
}
const bmCharacters = () => (S.images || []).filter((x) => x.model && !x.hidden && (x.tags || []).includes("blocky character"));
/** Save a movement of a kind as a 3D movement card (Catalog → Templates → Movements); the answer of the save. */
async function bmSave(name, type, values = {}) {
  const r = bmMake(type, values), k = BM_KINDS[type];
  return call("POST", "movements", { name, description: `3D: a blocky movement (${k.label}), made with the blocky movements maker. Edit its steps like any movement.`, tags: ["3d", "made", "blocky"], type: "3d", steps: r.steps, when: "always", ...(r.loops ? {} : { once: true }) });
}

function bmOpen() {
  const people = bmCharacters();
  if (!people.length) { modal(`<h2>🏃 Blocky movements</h2><div>Build a blocky character first (Workshop → Blocky art → Characters): a movement is tried out on one.</div><div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}); return; }
  const menu = BM_GROUPS.map((g) => `<optgroup label="${esc(g)}">${Object.entries(BM_KINDS).filter(([, k]) => k.group === g).map(([id, k]) => `<option value="${id}">${esc(k.label)}</option>`).join("")}</optgroup>`).join("");
  modal(`<h2>🏃 Blocky movements ${help("Pick a kind of movement, set its sliders and watch it on one of your blocky characters. 💾 keeps it as a 3D movement (Catalog → Templates → Movements) that scenes and templates can use. Drag the picture to turn the character. The movements are made for blocky bodies: the arms and legs swing from the shoulder and hip and bend at the elbow and knee.")}</h2>
    <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end;margin:8px 0"><label>Try it on<br><select class="bm-model">${people.map((m, i) => `<option value="${i}">${esc(m.name || m.id)}</option>`).join("")}</select></label>
      <label>Kind<br><select class="bm-kind">${menu}</select></label></div>
    <div class="muted bm-what" style="font-size:13px;margin:6px 0"></div><div class="bm-sliders"></div>
    <div class="muted bm-state" style="font-size:12px;margin:8px 0"></div><div class="bm-view p3m-view" hidden></div>
    <div class="row bm-save" hidden style="gap:8px;margin-top:10px;flex-wrap:wrap;align-items:end"><label style="flex:1;min-width:180px">Name<br><input class="bm-name" maxlength="80" style="width:100%"></label><button type="button" class="bm-go">💾 Save as a movement</button></div>`, () => true, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), q = (c) => root.querySelector(c), view = {};
  let stage = null, stageFor = -1, result = null, raf = 0, values = {}, busy = 0, timer = 0;
  const stop = () => { cancelAnimationFrame(raf); raf = 0; stage?.dispose(); stage = null; stageFor = -1; };
  const watch = new MutationObserver(() => { if (!root.isConnected) { stop(); watch.disconnect(); } }); watch.observe(document.body, { childList: true, subtree: true });
  const say = (t) => { q(".bm-state").textContent = t; };
  function sliders() {
    const k = BM_KINDS[q(".bm-kind").value]; q(".bm-what").textContent = k.what; values = {};
    q(".bm-sliders").innerHTML = k.params.map((p) => p.options
      ? `<label class="p3-row">${esc(p.label)}<select data-k="${p.key}">${p.options.map((o) => `<option value="${esc(o)}"${o === p.def ? " selected" : ""}>${esc(p.names?.[o] || o)}</option>`).join("")}</select></label>`
      : `<label class="p3-row">${esc(p.label)}<input type="range" data-k="${p.key}" min="${p.min}" max="${p.max}" step="${p.step}" value="${p.def}"><input type="number" data-n="${p.key}" min="${p.min}" max="${p.max}" step="${p.step}" value="${p.def}"></label>`).join("");
    k.params.forEach((p) => { values[p.key] = p.def; });
    q(".bm-sliders").querySelectorAll("[data-k]").forEach((el) => el.oninput = el.onchange = () => {
      values[el.dataset.k] = el.type === "range" ? Number(el.value) : el.value; const n = q(`[data-n="${el.dataset.k}"]`); if (n && el !== n) n.value = el.value; schedule(); });
    q(".bm-sliders").querySelectorAll("[data-n]").forEach((el) => el.onchange = () => { const r = q(`[data-k="${el.dataset.n}"]`); r.value = el.value; values[el.dataset.n] = Number(r.value); schedule(); });
  }
  const schedule = () => { clearTimeout(timer); timer = setTimeout(run, 150); };
  async function run() {
    const my = ++busy, m = people[Number(q(".bm-model").value) || 0], type = q(".bm-kind").value;
    try {
      result = bmMake(type, values);
      if (stageFor !== Number(q(".bm-model").value)) {
        stop(); const host = q(".bm-view"); host.hidden = false; host.innerHTML = `<div class="p3m-stage"></div>`; const inner = host.firstElementChild;
        stage = await PS3D.stage(inner, { buffer: `/user-data/${m.model}`, view: m.model_meta?.view, room: true }); stageFor = Number(q(".bm-model").value);
        PS3D.orbit(inner, view, () => stage?.set(view), { after: host }); stage.set(view);
      }
    } catch (e) { if (my !== busy) return; result = null; q(".bm-save").hidden = true; cancelAnimationFrame(raf); say(e?.message === "Nothing would move with those settings." || /^Choose/.test(e?.message || "") ? e.message : "✗ " + (e?.message || e)); return; }
    if (my !== busy || !root.isConnected) return;
    say(`✓ ${BM_KINDS[type].label}, ${result.seconds} s; ${result.loops ? "loops" : result.held ? "plays once and stays there" : "plays once"}.`);
    if (!q(".bm-name").value || q(".bm-name").dataset.auto === "1") { q(".bm-name").value = "Blocky " + BM_KINDS[type].label.toLowerCase(); q(".bm-name").dataset.auto = "1"; }
    q(".bm-save").hidden = false;
    const t0 = performance.now(); cancelAnimationFrame(raf);
    const again = result.loops ? 0 : result.seconds + (result.held ? 1.8 : 0.8), moves = again ? result.steps.map((s) => ({ ...s, once: true })) : result.steps;
    const tick = () => {
      if (!stage) return;
      const t = (performance.now() - t0) / 1000, now = again ? t % again : t;
      stage.set({ moves, said: [], still: false, idle: false, blink: false }); stage.seek(now);
      stage.canvas.style.opacity = again ? Math.max(0, Math.min(1, (again - now) / 0.2, t < again ? 1 : now / 0.2)) : 1;
      raf = requestAnimationFrame(tick);
    };
    tick();
  }
  q(".bm-name").oninput = () => { q(".bm-name").dataset.auto = "0"; };
  q(".bm-kind").onchange = () => { sliders(); schedule(); }; q(".bm-model").onchange = run;
  q(".bm-go").onclick = async (e) => {
    const name = q(".bm-name").value.trim();
    if (!name) { toast("Give the movement a name first."); q(".bm-name").focus(); return; }
    if (!result) return;
    e.target.disabled = true;
    const d = await bmSave(name, q(".bm-kind").value, values).catch(() => null);
    if (!d) { e.target.disabled = false; return; }
    toast(`“${name}” is in Catalog → Templates → Movements (3D)`); stop(); MODAL.dirty = false; $("#modal").close();
  };
  sliders(); run();
}
Object.assign(ADDONS["blocky-characters"], { moves: bmOpen, makeMovement: bmSave, movementKinds: BM_KINDS, movementSteps: bmMake });

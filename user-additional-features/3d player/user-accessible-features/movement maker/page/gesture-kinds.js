// Movement maker, part 5: the everyday movements made straight from their sliders (2026-12-11, owner: "raise a hand or
// something"): raise a hand, wave, point, nod or shake the head, clap, bow, sit down and stand up, turn, shrug, reach and
// pick up. No BoneDry and no clip: each kind writes the movement's keys itself (gesture-poses.js). Every one starts at rest and
// either comes back to rest or holds where it ends, so nothing jumps. (Pose it yourself is pose-yourself.js.) Names start with p3g.

const p3gSlider = (key, label, min, max, step, def) => ({ key, label, min, max, step, def });
const p3gChoice = (key, label, names, def) => ({ key, label, options: Object.keys(names), names, def });
const P3G_HAND = (both) => p3gChoice("hand", "Which hand (its own: its right is on the screen's left)", { right: "Its right", left: "Its left", ...(both ? { both: "Both" } : {}) }, "right");
const P3G_THEN = (keep, back, def = "back") => p3gChoice("then", "Then", { back, keep }, def);
const p3gArms = (sides, pose) => Object.assign({}, ...sides.map((s) => p3gArm(s, pose)));
/** Go to a pose, then stay in it for good, or for `stay` seconds and back to rest. */
function p3gThereAndBack(pose, go, v, back = go) {
  const moments = [{ t: 0, pose: {} }, { t: go, pose }];
  if (v.then !== "keep") moments.push({ t: go + v.stay, pose }, { t: go + v.stay + back, pose: {} });
  return { moments, hold: v.then === "keep" };
}

const P3G_KINDS = {
  raise: { label: "Raise a hand", what: "A hand (or both) goes up: asking, volunteering, hailing, surrender.",
    params: [P3G_HAND(true), p3gSlider("high", "How high (0: in front of the chest, 50: beside the head, 100: straight up)", 0, 100, 5, 100),
      P3G_THEN("Keep it up", "Lower it"), p3gSlider("stay", "If lowered: how long it stays up first (seconds)", 0.2, 8, 0.1, 1.5)],
    make(v) {
      const h = v.high / 50, pose = h <= 1 ? p3gMix(P3G_POSE.raiseLow, P3G_POSE.raiseMid, h) : p3gMix(P3G_POSE.raiseMid, P3G_POSE.raiseHigh, h - 1);
      return p3gThereAndBack(p3gArms(p3gSides(v.hand), pose), 0.8, v, 0.7);
    } },
  wave: { label: "Wave", what: "A hand comes up beside the head and waves, then goes down.",
    params: [P3G_HAND(true), p3gSlider("speed", "How fast", 0.5, 2, 0.1, 1), p3gSlider("times", "How many waves", 1, 6, 1, 3)],
    make(v) {
      const sides = p3gSides(v.hand), out = p3gArms(sides, P3G_POSE.waveOut), in_ = p3gArms(sides, P3G_POSE.waveIn), half = 0.3 / v.speed;
      const moments = [{ t: 0, pose: {} }, { t: 0.6, pose: out }];
      let t = 0.6;
      for (let i = 0; i < v.times; i++) moments.push({ t: (t += half), pose: in_ }, { t: (t += half), pose: out });
      moments.push({ t: t + 0.6, pose: {} });
      return { moments };
    } },
  point: { label: "Point", what: "The arm goes out and the index finger points. Forward is straight at the viewer, so it looks short from the front.",
    params: [p3gChoice("way", "Which way", { right: "To the screen's right", left: "To the screen's left", forward: "Forward, at the viewer", up: "Up" }, "right"),
      { ...P3G_HAND(false), label: "Hand, when pointing forward or up (its own)" }, P3G_THEN("Keep pointing", "Put the hand down"), p3gSlider("stay", "If put down: how long it points first (seconds)", 0.2, 8, 0.1, 1.5)],
    make(v) {
      const side = v.way === "left" ? "l" : v.way === "right" ? "r" : p3gSide(v.hand);
      const arm = v.way === "forward" ? P3G_POSE.pointForward : v.way === "up" ? P3G_POSE.pointUp : P3G_POSE.pointSide;
      return p3gThereAndBack({ ...p3gArm(side, arm), ...p3gFingers(side, "point") }, 0.7, v);
    } },
  nod: { label: "Nod or shake the head", what: "Yes (a nod, down and up) or no (the head turns side to side).",
    params: [p3gChoice("which", "Which", { nod: "Nod (yes)", shake: "Shake (no)" }, "nod"), p3gSlider("far", "How far (degrees)", 5, 40, 1, 18), p3gSlider("times", "How many times", 1, 6, 1, 2)],
    make(v) {
      const nod = v.which === "nod", a = { head: nod ? { swing: v.far } : { twist: -v.far } }, b = { head: nod ? { swing: -v.far * 0.15 } : { twist: v.far } };
      const moments = [{ t: 0, pose: {} }];
      let t = 0;
      for (let i = 0; i < v.times; i++) moments.push({ t: (t += i || nod ? 0.3 : 0.2), pose: a }, { t: (t += nod ? 0.28 : 0.35), pose: b });
      moments.push({ t: t + 0.3, pose: {} });
      return { moments };
    } },
  clap: { label: "Clap", what: "Both hands come up in front and clap.",
    params: [p3gSlider("speed", "How fast", 0.5, 2.5, 0.1, 1), p3gSlider("claps", "How many claps", 1, 6, 1, 4), p3gSlider("height", "Hand height (0: the waist, 50: the chest, 100: the face)", 0, 100, 5, 50)],
    make(v) {
      const h = v.height / 50, at = (what) => {
        const pose = h <= 1 ? p3gMix(P3G_POSE[`clap${what}Low`], P3G_POSE[`clap${what}Mid`], h) : p3gMix(P3G_POSE[`clap${what}Mid`], P3G_POSE[`clap${what}High`], h - 1);
        return p3gArms(["l", "r"], pose);
      };
      const open = at("Open"), shut = at("Shut"), moments = [{ t: 0, pose: {} }, { t: 0.6, pose: open }];
      let t = 0.6;
      for (let i = 0; i < v.claps; i++) moments.push({ t: (t += 0.27 / v.speed), pose: shut }, { t: (t += 0.28 / v.speed), pose: open });
      moments.push({ t: t + 0.6, pose: {} });
      return { moments };
    } },
  bow: { label: "Bow", what: "Bends forward from the waist, holds, and comes up. Seen from the front, a bow looks like the body getting shorter.",
    params: [p3gSlider("depth", "How deep (degrees)", 10, 80, 1, 40), p3gSlider("stay", "How long it stays down (seconds)", 0, 5, 0.1, 0.8)],
    make(v) {
      const d = v.depth, down = { spine: { swing: d }, head: { swing: d * 0.25 }, "arm-l": { swing: -d * 0.8 }, "arm-r": { swing: -d * 0.8 } };   // (the arms stay hanging)
      const go = 0.5 + d / 100;
      return { moments: [{ t: 0, pose: {} }, { t: go, pose: down }, { t: go + v.stay, pose: down }, { t: go * 2 + v.stay, pose: {} }] };
    } },
  sit: { label: "Sit down and stand up", what: "Sits down onto a seat (draw one behind it), hands on its thighs, then stands up. Turn the view to see it from the side.",
    params: [p3gSlider("height", "Seat height (0: a low stool, 45: a chair, 100: a high stool)", 0, 100, 5, 45), p3gSlider("stay", "How long it stays seated (seconds)", 0.5, 10, 0.1, 2),
      P3G_THEN("Stay seated", "Stand up again")],
    make(v) {
      const thigh = 105 - 0.5 * v.height, knee = thigh + Math.max(0, 30 - v.height) * 0.6;
      const hands = v.height < 45 ? p3gMix(P3G_POSE.onThighLow, P3G_POSE.onThigh, v.height / 45) : p3gMix(P3G_POSE.onThigh, P3G_POSE.onThighHigh, (v.height - 45) / 55);
      const at = (s) => {
        const lean = 4 * s + 22 * Math.sin(Math.PI * s);   // forward on the way down and up, as a body does
        return { ...p3gLegs(thigh * s, knee * s), spine: { swing: lean }, head: { swing: -lean * 0.5 }, ...p3gArms(["l", "r"], p3gMix(P3G_POSE.rest, hands, s)) };
      };
      const moments = [{ t: 0, pose: {}, ease: "linear" }, ...p3gSampled(0, 1.3, at)];
      if (v.then !== "keep") moments.push({ t: 1.3 + v.stay, pose: at(1), ease: "linear" }, ...p3gSampled(1.3 + v.stay, 1.2, (s) => at(1 - s)));
      return { moments, hold: v.then === "keep" };
    } },
  turn: { label: "Turn", what: "The whole body turns on the spot, then stays that way or turns back.",
    params: [p3gSlider("angle", "Turn to (degrees: 90 faces the screen's right, -90 its left, 180 shows its back)", -360, 360, 5, 90),
      p3gSlider("time", "How long the turn takes (seconds)", 0.3, 4, 0.1, 1), P3G_THEN("Stay that way", "Turn back", "keep"), p3gSlider("stay", "If turning back: how long it waits first (seconds)", 0.2, 8, 0.1, 1.5)],
    make(v) {
      if (!v.angle) throw new Error("Choose an angle other than 0 to turn to.");
      const go = Math.max(v.time, Math.abs(v.angle) / 360);   // never so fast that it flickers round
      return p3gThereAndBack({ body: { deg: v.angle } }, go, v);
    } },
  shrug: { label: "Shrug", what: "Forearms out, palms up, head tilted: no idea.",
    params: [p3gSlider("size", "How big", 0.3, 1.3, 0.05, 1)],
    make(v) {
      const up = { ...p3gArms(["l", "r"], p3gMix(P3G_POSE.rest, P3G_POSE.shrug, v.size)), head: { deg: 12 * v.size } };
      return { moments: [{ t: 0, pose: {} }, { t: 0.45, pose: up }, { t: 1.35, pose: up }, { t: 1.9, pose: {} }] };
    } },
  reach: { label: "Reach and pick up", what: "Reaches out (bending down for something low), closes the hand on it and brings it back. The thing itself isn't drawn.",
    params: [p3gChoice("level", "Where it is", { low: "Low (on the floor)", middle: "Middle (on a table)", high: "High (on a shelf)" }, "middle"), P3G_HAND(false),
      P3G_THEN("Keep holding it", "Put the hand down", "keep")],
    make(v) {
      const side = p3gSide(v.hand), low = v.level === "low", arm = P3G_POSE[low ? "reachLow" : v.level === "high" ? "reachHigh" : "reachMid"];
      const bend = (s) => low ? { ...p3gLegs(85 * s, 130 * s), spine: { swing: 60 * s }, head: { swing: -25 * s } }
        : v.level === "high" ? { spine: { swing: -4 * s }, head: { swing: -12 * s } } : { spine: { swing: 12 * s }, head: { swing: 4 * s } };
      const there = (s) => ({ ...bend(s), ...p3gArm(side, p3gMix(P3G_POSE.rest, arm, s)) }), go = low ? 1.2 : 0.9;
      const held = { ...there(1), ...p3gFingers(side, "grab") };
      const end = v.then === "keep" ? P3G_POSE.carry : P3G_POSE.rest;
      const back = (s) => ({ ...bend(1 - s), ...p3gArm(side, p3gMix(arm, end, s)), ...p3gFingers(side, "grab", v.then === "keep" ? 1 : 1 - s) });
      return { moments: [{ t: 0, pose: {}, ease: "linear" }, ...p3gSampled(0, go, there, 3), { t: go + 0.35, pose: held }, { t: go + 0.65, pose: held, ease: "linear" },
        ...p3gSampled(go + 0.65, go, back, 3)], hold: v.then === "keep" };
    } },
};

/** A kind's values with every number held to its slider's range and every choice to its list (missing ones: the default). */
function p3gValues(type, values = {}) {
  const t = P3G_KINDS[type];
  if (!t) throw new Error("Unknown kind of movement: " + String(type).slice(0, 30));
  return Object.fromEntries(t.params.map((p) => {
    const v = values[p.key];
    if (p.options) return [p.key, p.options.includes(v) ? v : p.def];
    const n = v === "" || v == null ? NaN : Number(v);
    return [p.key, Number.isFinite(n) ? Math.max(p.min, Math.min(p.max, n)) : p.def];
  }));
}
/** The movement: {steps (an ordinary 3D movement's), loops, held, seconds}. has: the character's parts (left out: all); a
 *  step of a part it hasn't (a model without finger bones) is left out. Throws, in plain words, when nothing would move. */
function p3gMake(type, values = {}, has = null) {
  const v = p3gValues(type, values), made = P3G_KINDS[type].make(v, values);
  let steps = p3gSteps(made.moments, !!made.hold);
  if (has) steps = steps.filter((s) => s.part === "body" || has.includes(s.part));
  if (!steps.length) throw new Error(P3G_KINDS[type].nothing || "Nothing would move with those settings.");
  return { steps, loops: !!made.loop, held: !!made.hold, seconds: steps[0].duration };
}

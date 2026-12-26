// A movement made of moments (2026-12-26: the movement maker and the blocky movements each had their own copy). A moment is a time and a pose,
// {t: seconds, pose: {part: {deg, swing, twist, x, y}}, ease?}; the studio's movements are steps with keys, one step for each part that moves.
const p3Smooth = (x) => x * x * (3 - 2 * x);
const p3Round = (n) => Math.round(n * 10) / 10 || 0;
/** Moments into steps. moments: [{t: seconds, pose: {part: {deg, swing, twist, x, y}}, ease?}] in order, the first at 0; a
 *  part a moment doesn't name is at rest there. hold: it stays as the last moment leaves it. Parts that never leave rest are
 *  left out. At most 16 moments (a step's keys). */
function p3KeySteps(moments, hold = false) {
  const total = Math.max(0.1, Math.min(20, moments.at(-1).t)), parts = [];
  for (const m of moments) for (const p of Object.keys(m.pose)) if (!parts.includes(p)) parts.push(p);
  const out = [];
  for (const part of parts) {
    let moved = false, last = -1;
    const keys = moments.map((m) => {
      const key = { at: Math.round(Math.min(1, m.t / total) * 10000) / 10000 };
      for (const [f, v] of Object.entries(m.pose[part] || {})) if (p3Round(v)) { key[f] = p3Round(v); moved = true; }
      if (m.ease) key.ease = m.ease;
      return key;
    }).filter((k) => (k.at > last ? ((last = k.at), true) : false));
    if (moved) out.push({ part, kind: "keys", duration: Math.round(total * 100) / 100, keys, ...(hold ? { hold: true } : {}) });
  }
  return out;
}
/** A way from one thing to another taken in a few straight pieces, for what a single key can't follow (a sitting body's
 *  height as its knees bend): [{t, pose, ease: "linear"}] from time t0, at(0 to 1) → pose; the start itself is left out. */
function p3Sampled(t0, seconds, at, pieces = 4) {
  return Array.from({ length: pieces }, (_, i) => ({ t: t0 + seconds * (i + 1) / pieces, pose: at(p3Smooth((i + 1) / pieces)), ease: "linear" }));
}
/** The legs bent with both feet staying flat on the floor: thigh forward by a degrees, knee bent by b; the body comes down
 *  by what that shortens them (in % of the height, as a body key's y). */
function p3Legs(a, b) {
  const rad = Math.PI / 180, pose = { body: { y: 23.2 * (1 - Math.cos(a * rad)) + 23.9 * (1 - Math.cos((b - a) * rad)) } };
  for (const s of ["l", "r"]) Object.assign(pose, { [`leg-${s}`]: { swing: -a }, [`shin-${s}`]: { swing: b }, [`foot-${s}`]: { swing: a - b } });
  return pose;
}
/** Go to a pose, then stay in it for good, or for `stay` seconds and back to rest. */
function p3ThereAndBack(pose, go, v, back = go) {
  const moments = [{ t: 0, pose: {} }, { t: go, pose }];
  if (v.then !== "keep") moments.push({ t: go + v.stay, pose }, { t: go + v.stay + back, pose: {} });
  return { moments, hold: v.then === "keep" };
}
/** Plays what was made on a stage, round and round (one that plays once is shown again after a moment, fading, so it doesn't snap back). made: {steps, seconds, loops, held,
 *  always (it runs on whatever loops says)}. → stop(). */
function p3PlayMade(stage, made) {
  let raf = 0;
  const t0 = performance.now(), again = made.always || made.loops ? 0 : made.seconds + (made.held ? 1.8 : 0.8), moves = again ? made.steps.map((s) => ({ ...s, once: true })) : made.steps;
  const tick = () => {
    const t = (performance.now() - t0) / 1000, now = again ? t % again : t;
    stage.set({ moves, said: [], still: false, idle: false, blink: false }); stage.seek(now);
    stage.canvas.style.opacity = again ? Math.max(0, Math.min(1, (again - now) / 0.2, t < again ? 1 : now / 0.2)) : 1;
    raf = requestAnimationFrame(tick);
  };
  tick();
  return () => cancelAnimationFrame(raf);
}

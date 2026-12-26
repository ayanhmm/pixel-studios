// 3D scenes: riding (2026-12-27, owner: "you may add that"): somebody gets on a cart, a boat, a horse or anything else in the scene, goes wherever it goes, and gets off again. The rider's place is the carrier's
// place with a seat on top; all of it follows from the time alone. No link to the page: it also runs inside a scene being rendered. Names start with st3.

/** The seats of a scene. plans, movers: st3Plan's and st3Mover's by id (filled while the scene is built). → {at(step, t) → where a ride step's seat is, or null; facing(id, t); measure(id, root): how high its top is, once its model is there; rises: id → how much higher it is by now}. */
function st3Seats(THREE, cast, plans, movers) {
  const tops = new Map(), rises = new Map(), asked = new Set(), key = (s) => `${s.on}|${s.fwd || 0}|${s.side || 0}`, rides = cast.flatMap((c) => c.steps.filter((s) => s.do === "ride"));
  const facing = (id, t) => (movers.get(id) || plans.get(id))?.facing(t) ?? 0;
  return { rises, facing,
    at(s, t) {
      const thing = movers.get(s.on), at = thing ? thing.at(t).pos : plans.get(s.on)?.place(t); if (!at) return null;
      // which way it faces and how high it jumps can depend on the rider (it turns to them): then that is left out, so nobody waits for nobody
      let turn = 0, rise = 0; if (!asked.has(s.on)) { asked.add(s.on); try { turn = s.fwd || s.side ? facing(s.on, t) : 0; rise = rises.get(s.on)?.(t) || 0; } finally { asked.delete(s.on); } }
      const f = s.fwd || 0, d = s.side || 0; return [at[0] + Math.sin(turn) * f + Math.cos(turn) * d, at[1] + rise + (s.up ?? tops.get(key(s)) ?? 1), at[2] + Math.cos(turn) * f - Math.sin(turn) * d];
    },
    /** root stands at the middle of the world, at its own size (scale: what is still to come). */
    measure(id, root, scale = 1) {
      const mine = rides.filter((s) => s.on === id && s.up == null && !tops.has(key(s))); if (!mine.length) return; root.updateMatrixWorld(true);
      const box = new THREE.Box3().setFromObject(root, true), ray = new THREE.Raycaster();
      for (const s of mine) { ray.set(new THREE.Vector3((s.side || 0) / scale, box.max.y + 1, (s.fwd || 0) / scale), new THREE.Vector3(0, -1, 0)); const hit = ray.intersectObject(root, true)[0]; tops.set(key(s), (hit ? hit.point.y : box.max.y * 0.6) * scale); }
    } };
}
/** The cast in the order it can be planned in: who carries somebody before who rides. loop: the ids that ride each other in a circle. */
function st3Riders(cast) {
  const left = [...cast], order = [], loop = new Set();
  while (left.length) { const i = left.findIndex((c) => !c.steps.some((s) => s.do === "ride" && left.some((x) => x.id === s.on))); if (i < 0) { left.forEach((c) => loop.add(c.id)); order.push(...left); break; } order.push(...left.splice(i, 1)); }
  return { order, loop };
}
/** Getting on, being carried and getting off, as parts of somebody's way. where(t): where they are without this one; ground: st3Ground's. */
function st3Riding(seats, ground) {
  const between = (a, b, u) => { const k = st3Smooth(u), p = st3Mix(a, b, k); p[1] += Math.sin(Math.PI * k) * 0.35; return p; };
  return {
    on: (s, t0, from) => ({ t0, on: s.on, step: s, from, until: Infinity, at: (t) => { const seat = seats?.at(s, t); return seat ? between(from, seat, (t - t0) / Math.max(0.05, s.secs)) : from; } }),
    /** Where they stand once they are off at t0: beside it, on free ground. */
    beside(ride, t0) { const p = seats?.at(ride.step, t0) || ride.from, f = seats?.facing(ride.on, t0) || 0, [x, z] = ground.near(p[0] + Math.cos(f) * 1.5, p[2] - Math.sin(f) * 1.5); return [x, ground.y(x, z), z]; },
    /** From the seat, as it was at t0, to where `to(t)` says, in secs. */
    off: (ride, t0, secs, to) => (t) => { const u = (t - t0) / Math.max(0.05, secs), end = to(t); return u >= 1 ? end : between(seats?.at(ride.step, t0) || ride.from, end, u); },
  };
}
/** Rides that can't be, as st3Carry's wrong. tall(id): how high somebody or something is. */
function st3RideFaults(cast, plans, seats, loop, tall) {
  return cast.flatMap((c) => (plans.get(c.id)?.rides || []).map((r) => {
    const seat = seats.at(r.step, r.t0), say = (text) => ({ who: c.id, step: r.i, text });
    return loop.has(c.id) ? say("They ride each other: let one of them stand on the ground.") : !seat ? say("Nothing is chosen to ride on.") : Math.hypot(seat[0] - r.from[0], seat[2] - r.from[2]) > tall(c.id) * 1.5 + tall(r.on) * 0.6 ? say("It is too far away to get on: let them walk to it first.") : null;
  }).filter(Boolean));
}

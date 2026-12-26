// 3D scenes: what a body does besides the studio's movements (2026-12-26, owner: "add things that would allow creating better 3d scenes"): sit, lie down, stand up, jump, bow, shake the
// head, point, look at somebody, appear and disappear. All of it follows from the time alone. No link to the page: it also runs inside a scene being rendered. Names start with st3.
const ST3_POSES = ["sit", "lie", "ride"], ST3_UP = ["walk", "stand", "jump", "off"];   // a pose lasts until one of these, or another pose (a jump leaves a rider in the saddle)

/** Where a head turns to, and when: [{t0, to}], in order; to "": ahead. plan: st3Plan's; all: everyone's plans by id; c.looks "speaker": to whoever talks, when no step says otherwise. */
function st3Looks(c, plan, all) {
  const own = plan.steps.filter((s) => s.do === "look").map((s) => ({ t0: s.t0, own: s.to === "ahead" ? null : s.to })), out = [];
  const talks = c.looks !== "speaker" ? [] : [...all].filter(([id]) => id !== c.id).flatMap(([id, p]) => p.steps.filter((s) => s.do === "talk").map((s) => ({ t0: s.t0, talks: id })));
  let mine = null, theirs = "";
  for (const m of [...own, ...talks].sort((a, b) => a.t0 - b.t0)) { if ("own" in m) mine = m.own; else theirs = m.talks; const to = mine ?? theirs; if (to !== (out.at(-1)?.to ?? "")) out.push({ t0: m.t0, to }); }
  return out;
}
/** Which pose somebody is in, and when: [{kind, up (how high the seat is; null: as high as their knees), t0, in (how long it takes), t1, out}]. */
function st3Poses(steps) {
  const all = [...steps].sort((a, b) => a.t0 - b.t0);
  return all.map((s, i) => { if (!ST3_POSES.includes(s.do)) return null; const next = all.slice(i + 1).find((x) => ST3_POSES.includes(x.do) || (ST3_UP.includes(x.do) && !(s.do === "ride" && x.do === "jump"))); return { kind: s.do === "ride" ? s.how : s.do, up: s.do === "ride" ? 0 : s.up ?? null, t0: s.t0, in: Math.max(0.2, (s.do === "ride" ? s.t0 + s.secs : s.t1) - s.t0), t1: next?.t0 ?? Infinity, out: next?.do === "stand" || next?.do === "off" ? Math.max(0.2, next.t1 - next.t0) : 0.35 }; }).filter(Boolean);
}
const st3PoseAt = (p, t) => (t <= p.t0 ? 0 : Math.min(st3Smooth((t - p.t0) / p.in), 1 - st3Smooth((t - p.t1) / p.out)));
/** Whether something is there, and how big it is by now (it pops in and out). steps: its show and hide ones. → 0..1 */
function st3Shown(steps, t) {
  const list = steps.filter((s) => s.do === "show" || s.do === "hide").sort((a, b) => a.t0 - b.t0); if (!list.length) return 1;
  let k = list[0].do === "show" ? 0 : 1;
  for (const s of list) { if (t < s.t0) break; const u = st3Smooth((t - s.t0) / Math.max(0.05, s.t1 - s.t0)); k = s.do === "show" ? Math.max(k, u) : Math.min(k, 1 - u); }
  return k;
}

/** One body's own gestures. joints: its bones by part; turn(bone, axis, degrees); who: its group, not scaled yet; high: how tall it is made; limbs: st3Hands'; aimAt(to, t): where that is, [x, y, z] (somebody's
 *  face, a thing, the camera, a side), or null. → {pose(t) (turns the joints) → {up (in its own height), tip (degrees back), shown, low (how much lower its head is, 0..1 of its height)}, point(t) (after it stands there)}. */
function st3Gestures({ THREE, c, plan, all, joints, turn, who, high, limbs, aimAt }) {
  const X = new THREE.Vector3(1, 0, 0), Y = new THREE.Vector3(0, 1, 0), Z = new THREE.Vector3(0, 0, 1), at = (b) => b.getWorldPosition(new THREE.Vector3()).y / high, of = (d) => plan.steps.filter((s) => s.do === d);
  const looks = st3Looks(c, plan, all), poses = st3Poses(plan.steps), jumps = of("jump"), bows = of("bow"), nos = of("shake"), points = of("point"), pops = plan.steps.filter((s) => s.do === "show" || s.do === "hide");
  const legs = ["l", "r"].map((s) => [joints[`leg-${s}`], joints[`shin-${s}`]]).filter(([leg]) => leg), hip = legs.length ? at(legs[0][0]) : 0.45, knee = legs[0]?.[1] ? at(legs[0][1]) : hip * 0.5, thick = 0.07;
  const eyes = (to, t, down = 0) => {   // how far the head turns to the side and up, in degrees
    const there = to && aimAt(to, t); if (!there) return [0, 0];
    const me = plan.place(t), dx = there[0] - me[0], dz = there[2] - me[2], far = Math.hypot(dx, dz); if (far < 0.05) return [0, 0];
    const side = Math.atan2(dx, dz) - plan.facing(t), yaw = Math.atan2(Math.sin(side), Math.cos(side)) * 180 / Math.PI, up = Math.atan2(there[1] - me[1] - high * c.scale * (0.9 - down), far) * 180 / Math.PI;
    return [Math.max(-72, Math.min(72, yaw)), Math.max(-32, Math.min(32, up))];
  };
  const bump = (list, t) => { const s = list.findLast((x) => t >= x.t0 && t < x.t1); return s ? [(t - s.t0) / Math.max(0.05, s.t1 - s.t0), s] : null; };
  return {
    /** quiet: only say it, without turning any joint. */
    pose(t, quiet = false) {
      const move = quiet ? () => {} : turn; let up = 0, tip = 0, low = 0;
      for (const p of poses) { const k = st3PoseAt(p, t); if (!k) continue;
        if (p.kind === "lie") { tip -= 88 * k; up += thick * 1.2 * k; low = Math.max(low, 0.86 * k); continue; }
        if (p.kind === "stand") continue;   // (standing on what they ride)
        if (p.kind === "astride") { for (const [i, [leg, shin]] of legs.entries()) { move(leg, X, -58 * k); move(leg, Z, (i ? 30 : -30) * k); move(shin, X, 58 * k); } if (legs.length) { up -= (hip - thick) * k; low = Math.max(low, (hip - thick) * k); } continue; }
        const seat = p.up == null ? knee : p.up / (high * c.scale), hips = Math.max(thick, Math.min(hip, seat + (p.up == null ? 0 : thick))), bend = Math.max(0, Math.min(1, (hips - thick) / Math.max(0.01, knee - thick)));   // on the ground the legs lie straight out; on a chair they hang down
        for (const [leg, shin] of legs) { move(leg, X, -86 * k); move(shin, X, 86 * bend * k); }
        if (!legs.length) continue; up -= (hip - hips) * k; low = Math.max(low, (hip - hips) * k); }
      const j = bump(jumps, t); if (j) { const [u] = j, a = (u - 0.2) / 0.6; if (a > 0 && a < 1) { up += 4 * a * (1 - a) * 0.38; const k = Math.sin(a * Math.PI); for (const s of ["l", "r"]) move(joints[`arm-${s}`], X, -150 * k); for (const [leg, shin] of legs) { move(leg, X, -22 * k); move(shin, X, 38 * k); } } else if (joints.spine) move(joints.spine, X, 16 * Math.sin(Math.PI * Math.max(0, Math.min(1, u < 0.2 ? u / 0.2 : (u - 0.8) / 0.2)))); }
      const b = bump(bows, t); if (b) { const k = Math.min(st3Smooth(b[0] / 0.35), 1 - st3Smooth((b[0] - 0.65) / 0.35)); move(joints.spine || joints.head, X, 42 * k); }
      const n = bump(nos, t); if (n) move(joints.head, Y, 24 * Math.sin(n[0] * Math.PI * 5) * Math.sin(n[0] * Math.PI));
      const i = looks.findLastIndex((m) => t >= m.t0);
      if (i >= 0) { const k = st3Smooth((t - looks[i].t0) / 0.4), now = eyes(looks[i].to, t, low), was = k < 1 ? eyes(looks[i - 1]?.to, t, low) : now, [yaw, lift] = now.map((v, q) => was[q] + (v - was[q]) * k); move(joints.head, X, -lift); move(joints.head, Y, joints.neck ? yaw * 0.65 : yaw); if (joints.neck) move(joints.neck, Y, yaw * 0.35); }   // (up or down first, then round: the other way about, the head would tip over to a side)
      return { up, tip, low, shown: pops.length ? st3Shown(pops, t) : 1 };
    },
    point(t) {
      const p = bump(points, t); if (!p) return; const [u, s] = p, there = aimAt(s.to, t); if (!there) return;
      const k = Math.min(st3Smooth(u / 0.2), 1 - st3Smooth((u - 0.8) / 0.2)), v = who.worldToLocal(new THREE.Vector3(...there)); limbs.point(v.x >= 0 ? "r" : "l", v, k, t);
    },
  };
}

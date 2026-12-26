// 3D scenes: things that move by themselves (2026-12-26): a cart that drives off, a bird that flies over, a lid that spins, a tree that falls. A thing's steps follow one another like a character's; they count
// until somebody picks it up. All of it follows from the time alone. No link to the page: it also runs inside a scene being rendered. Names start with st3.

/** When a thing's steps happen and where it is: {steps, end, at(t) → {pos, turn, tip (radians), size}, place(t), facing(t), walks}. p: {x, z, up, turn, scale, steps}; ground: st3Ground's. */
function st3Mover(p, ground) {
  const hold = (v) => Math.max(0.2, Math.min(ground.size - 0.2, v)), x0 = hold(p.x), z0 = hold(p.z), start = [x0, ground.y(x0, z0) + (p.up || 0), z0], gone = [], base = (p.turn || 0) * Math.PI / 180;
  const spot = (t) => { let q = start; for (const g of gone) if (t >= g.t0) q = g.at(Math.min(t, g.step?.t1 ?? Infinity) - g.t0); return q; };
  const { list, end } = st3Order(p.steps || [], (s, t0, before) => {
    if (s.do !== "go") return s.secs;
    for (const g of gone) g.step = before[g.i];   // (a way cut short by a word stops where it was)
    const from = spot(t0), was = gone.length ? gone.at(-1).up : p.up || 0, up = s.up || 0, g = { t0, i: before.length, up, ahead: s.ahead };
    if (was < 0.05 && up < 0.05) { const w = st3Walk(ground, ground.way([from[0], from[2]], [s.x, s.z]), s.pace, s.secs); Object.assign(g, { at: w.at, secs: w.secs, len: w.len, dir: w.facing }); }   // on the ground: round what is in the way
    else { const x = hold(s.x), z = hold(s.z), to = [x, ground.y(x, z) + up, z], len = Math.hypot(...to.map((v, i) => v - from[i])), secs = s.secs > 0 ? s.secs : Math.max(0.3, len / s.pace + 0.3), dir = Math.atan2(to[0] - from[0], to[2] - from[2]);   // through the air: straight there
      Object.assign(g, { at: (u) => { const k = st3Smooth(u / secs); return from.map((v, i) => v + (to[i] - v) * k); }, secs, len: Math.hypot(to[0] - from[0], to[2] - from[2]), dir: () => dir }); }
    gone.push(g); return g.secs;
  });
  for (const g of gone) g.step = list[g.i];
  const part = (s, t) => Math.max(0, Math.min(1, (t - s.t0) / Math.max(0.05, s.t1 - s.t0)));
  const facing = (t) => { let h = base;
    list.forEach((s, i) => { if (t < s.t0) return; const g = gone.find((x) => x.i === i);
      if (g?.ahead && g.len > 0.05) h = st3Toward(h, g.dir(Math.min(t, s.t1) - s.t0), st3Smooth((t - s.t0) / 0.35));
      if (s.do === "spin") h += s.turns * 2 * Math.PI * st3Smooth(part(s, t)); });
    return h; };
  const at = (t) => { let up = 0, tip = 0, size = 1; const pos = spot(t);
    for (const s of list) { if (t < s.t0) continue; const u = part(s, t);
      if (s.do === "hop") up += 4 * u * (1 - u) * 0.9; if (s.do === "grow") size += (s.size - size) * st3Smooth(u); if (s.do === "tip") tip = Math.max(tip, u * u * Math.PI / 2); }
    return { pos: [pos[0], pos[1] + up, pos[2]], turn: facing(t), tip, size: size * st3Shown(list, t) }; };
  return { steps: list, end, at, facing, place: spot, walks: [], moves: gone.map((g) => ({ i: g.i, t0: g.t0, secs: g.secs, to: g.at(g.secs) })) };
}

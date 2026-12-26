// 3D scenes: one made from a plan in words, without the desk (2026-12-26): Auto-pilot's make_3d_scene. Places on the ground are in hundredths of the land
// (x: 0 left to 100 right, z: 0 back to 100 front), people go by their names, and shots say what they show; the numbers are worked out here, by the same
// framing as the desk's buttons, on the land itself. Names start with sc3.
//
// plan: {town (a ready one) or world (a saved world's picture id), time, weather, shape, light,
//   cast: [{character (a 3D model's id or name), name, x, z, turn, scale, steps: [{do, secs, x, z | beside (someone's name), pace, to, movement, word, together}]}],
//   shots: [{secs, who, show (SC3_FRAMES) | view (WD_VIEWS) | flight, push, word}]}

/** The scene a plan describes, whole: its cast on free ground, its shots framed. Says what is wrong with it by throwing a sentence. */
async function sc3FromPlan(plan) {
  const land = plan.world ? await wdRecipeOf(mediaOf("images", plan.world)) : sc3Town(plan.town || "village");
  if (!land) throw new Error(plan.world ? `Picture ${plan.world} isn't a world that can be used: pick one the world makers made.` : `There is no ready town “${plan.town}”.`);
  const world = wdModern({ ...land, ...Object.fromEntries(["time", "weather", "shape"].filter((k) => plan[k]).map((k) => [k, plan[k]])) }), n = world.size, on = (v, d) => st3Round(st3Num(v, 0, 100, d) / 100 * n);
  const models = wdLibrary(), who = (plan.cast || []).map((c, i) => {
    const im = models.find((x) => x.id === c.character) || models.find((x) => x.name.toLowerCase() === String(c.character || "").toLowerCase());
    if (!im) throw new Error(`There is no 3D model “${c.character}” in the library.`);
    return { id: `c${i + 1}`, image: im.id, name: c.name || im.name, x: on(c.x, 50 + i * 6), z: on(c.z, 65), turn: c.turn, scale: c.scale, plan: c.steps || [] };
  });
  const named = (name) => who.find((c) => c.name.toLowerCase() === String(name).toLowerCase()) || who.find((c) => c.id === name), known = (name, what) => { const c = named(name); if (!c) throw new Error(`${what} “${name}”, who isn't in the cast.`); return c; };
  const spot = new Map(who.map((c) => [c.id, [c.x, c.z]]));   // where each one is after the steps so far
  for (const c of who) c.steps = c.plan.map((s) => {
    const o = { ...s }; delete o.beside;
    if (s.do === "walk") { const it = s.beside ? spot.get(known(s.beside, "Someone walks to").id) : null, me = spot.get(c.id);
      if (it) { const d = Math.hypot(me[0] - it[0], me[1] - it[1]) || 1; o.x = it[0] + (me[0] - it[0]) / d * 1.8; o.z = it[1] + (me[1] - it[1]) / d * 1.8; } else { o.x = on(s.x, me[0] / n * 100); o.z = on(s.z, me[1] / n * 100); }
      spot.set(c.id, [o.x, o.z]); }
    if (s.do === "turn" && !ST3_TURNS[s.to]) o.to = known(s.to, "Someone turns to").id;
    return o;
  });
  const cast = who.map(({ plan: _, ...c }) => c), scene = st3Clean({ world, light: plan.light, cast, shots: [] }), cv = document.createElement("canvas"), box = document.createElement("div"); box.append(cv);
  const stage = await st3Stage(cv, st3Play(scene), 180, 320);
  try {
    let t = 0;
    const shots = (plan.shots || []).map((s) => {
      const at = t, secs = st3Num(s.secs, 0.3, ST3_MAX.secs, 3), o = { secs, ease: "smooth", word: s.word }; t += secs;
      if (s.flight) return { ...o, flight: s.flight, from: st3CamOf(wdCamera(stage.S.w, "front", 1)) };
      const id = s.who ? known(s.who, "A shot shows").id : "", from = id ? sc3Frame(stage, id, s.show || "half", at) : st3CamOf(wdCamera(stage.S.w, WD_VIEWS[s.view] ? s.view : "front", 1));
      return { ...o, from, ...(s.push ? { to: sc3Nearer(from) } : {}), ...(id ? { follow: { who: id, how: "along", at: stage.whereIs(id, at) } } : {}) };
    });
    const whole = st3Clean({ ...scene, shots: shots.length ? shots : sc3ThreeShots(stage, cast[0]?.id) });
    stage.shoot(st3Play(whole).shots); whole.seconds = st3Round(stage.seconds);
    return whole;
  } finally { stage.dispose(); }
}
/** A plan made and kept in the library. d: {tags, about}. → its picture. */
async function sc3Make(plan, name, d = {}) {
  const scene = await sc3FromPlan(plan);
  return sc3Keep(null, name, await sc3Picture(scene, Math.min(scene.seconds / 2, (scene.shots[0]?.secs || 1) * 0.6)), scene, d);
}

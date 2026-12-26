// 3D scenes: one made from a plan in words, without the desk (2026-12-26): Auto-pilot's make_3d_scene. Places on the ground are in hundredths of the land
// (x: 0 left to 100 right, z: 0 back to 100 front), people go by their names, and shots say what they show; the numbers are worked out here, by the same
// framing as the desk's buttons, on the land itself. Names start with sc3.
//
// plan: {town (a ready one) or world (a saved world's picture id), time, weather, shape, light,
//   cast: [{character (a 3D model's id or name), name, x, z, turn, scale, steps: [{do, secs, x, z | beside (someone's name), pace, to, movement, word, together}]}],
//   things: [{thing (a 3D model's id or name), name, x, z, up, turn, scale}] (a step hold, give or drop names one: thing; give also says to: someone),
//   shots: [{secs, who, show (SC3_FRAMES) | view (WD_VIEWS) | flight, push, word}], voice: {video, scene} (its lengths are then fitted to what is said there)}

/** The scene a plan describes, whole: its cast on free ground, its shots framed. Says what is wrong with it by throwing a sentence. */
async function sc3FromPlan(plan) {
  const land = plan.world ? await wdRecipeOf(mediaOf("images", plan.world)) : sc3Town(plan.town || "village");
  if (!land) throw new Error(plan.world ? `Picture ${plan.world} isn't a world that can be used: pick one the world makers made.` : `There is no ready town “${plan.town}”.`);
  const world = wdModern({ ...land, ...Object.fromEntries(["time", "weather", "shape"].filter((k) => plan[k]).map((k) => [k, plan[k]])) }), n = world.size, on = (v, d) => st3Round(st3Num(v, 0, 100, d) / 100 * n);
  const models = wdLibrary(), model = (v) => { const im = models.find((x) => x.id === v) || models.find((x) => x.name.toLowerCase() === String(v || "").toLowerCase()); if (!im) throw new Error(`There is no 3D model “${v}” in the library.`); return im; };
  const things = (plan.things || []).map((p, i) => { const im = model(p.thing); return { ...p, id: `p${i + 1}`, image: im.id, name: p.name || im.name, x: on(p.x, 50), z: on(p.z, 68) }; }), thingOf = (name) => { const p = things.find((x) => x.name.toLowerCase() === String(name || "").toLowerCase()); if (!p) throw new Error(`A step uses “${name || ""}”, which isn't one of the things.`); return p; };
  const who = (plan.cast || []).map((c, i) => {
    const im = model(c.character);
    return { id: `c${i + 1}`, image: im.id, name: c.name || im.name, x: on(c.x, 50 + i * 6), z: on(c.z, 65), turn: c.turn, scale: c.scale, plan: c.steps || [] };
  });
  const named = (name) => who.find((c) => c.name.toLowerCase() === String(name).toLowerCase()) || who.find((c) => c.id === name), known = (name, what) => { const c = named(name); if (!c) throw new Error(`${what} “${name}”, who isn't in the cast.`); return c; };
  const spot = new Map(who.map((c) => [c.id, [c.x, c.z]]));   // where each one is after the steps so far
  for (const c of who) c.steps = c.plan.map((s) => {
    const o = { ...s }; delete o.beside;
    if (s.do === "walk") { const it = s.beside ? spot.get(known(s.beside, "Someone walks to").id) : null, me = spot.get(c.id);
      if (it) { const d = Math.hypot(me[0] - it[0], me[1] - it[1]) || 1; o.x = it[0] + (me[0] - it[0]) / d * 1.8; o.z = it[1] + (me[1] - it[1]) / d * 1.8; } else { o.x = on(s.x, me[0] / n * 100); o.z = on(s.z, me[1] / n * 100); }
      spot.set(c.id, [o.x, o.z]); }
    if (ST3_USES.includes(s.do)) { o.prop = thingOf(s.thing).id; delete o.thing; if (s.do === "give") o.to = known(s.to, "Someone gives a thing to").id; }
    if (s.do === "turn" && !ST3_TURNS[s.to]) o.to = known(s.to, "Someone turns to").id;
    return o;
  });
  const cast = who.map(({ plan: _, ...c }) => c), voice = plan.voice ? await sc3PlanVoice(plan.voice) : null, said = voice?.said || [], scene = st3Clean({ world, light: plan.light, cast, props: things, shots: [] }), cv = document.createElement("canvas"), box = document.createElement("div"); box.append(cv);
  const stage = await st3Stage(cv, st3Play(scene, { said }), 180, 320);
  try {
    if (voice) return await sc3PlanFitted(plan, scene, stage, voice, known, cast);
    let t = 0; const shots = sc3PlanShots(plan, stage, known, (s) => { const at = t; t += st3Num(s.secs, 0.3, ST3_MAX.secs, 3); return at; });
    const whole = st3Clean({ ...scene, shots: shots.length ? shots : sc3ThreeShots(stage, cast[0]?.id) });
    stage.shoot(st3Play(whole).shots); whole.seconds = st3Round(stage.seconds);
    return whole;
  } finally { stage.dispose(); }
}
/** A plan's shots, framed where people are when each begins. begins(shot, its place) → when. */
const sc3PlanShots = (plan, stage, known, begins) => (plan.shots || []).map((s, i) => {
  const at = begins(s, i), o = { secs: st3Num(s.secs, 0.3, ST3_MAX.secs, 3), ease: "smooth", word: s.word };
  if (s.flight) return { ...o, flight: s.flight, from: st3CamOf(wdCamera(stage.S.w, "front", 1)) };
  const id = s.who ? known(s.who, "A shot shows").id : "", from = id ? sc3Frame(stage, id, s.show || "half", at) : st3CamOf(wdCamera(stage.S.w, WD_VIEWS[s.view] ? s.view : "front", 1));
  return { ...o, from, ...(s.push ? { to: sc3Nearer(from) } : {}), ...(id ? { follow: { who: id, how: "along", at: stage.whereIs(id, at) } } : {}) };
});
/** The voice a plan is fitted to: a scene of a video ({video, scene: its id or its number from 1}). */
async function sc3PlanVoice({ video, scene }) {
  const r = await call("GET", `reels/${encodeURIComponent(video)}`), c = r.clips.find((x) => x.id === scene) || r.clips[Number(scene) - 1]; if (!c) throw new Error(`That video has no scene “${scene}”.`);
  if (!c.voice?.words?.length) throw new Error("That scene has no voice yet: make its voice first, then fit the 3D scene to it."); return sc3VoiceOf(r, c);
}
/** A plan with a voice: its steps and shots fitted to it first, then framed where people really are at those moments. */
async function sc3PlanFitted(plan, scene, stage, voice, known, cast) {
  const rough = { ...scene, shots: (plan.shots || []).map((s) => ({ secs: s.secs, word: s.word, flight: "path" })) }, { scene: fitted } = sc3Fit(rough, stage, voice.said, voice.length), cv = document.createElement("canvas"); document.createElement("div").append(cv);
  const now = await st3Stage(cv, st3Play(fitted, { said: voice.said }), 180, 320);
  try {
    const shots = plan.shots?.length ? sc3PlanShots(plan, now, known, (s, i) => now.shots[i]?.t0 || 0).map((s, i) => ({ ...s, secs: fitted.shots[i]?.secs || s.secs })) : sc3ThreeShots(now, cast[0]?.id);
    const whole = st3Clean({ ...fitted, shots }); return { ...(plan.shots?.length ? whole : sc3Fit(whole, now, voice.said, voice.length).scene), seconds: voice.length };
  } finally { now.dispose(); }
}
/** What to look at in a scene made without the desk: shots that may look wrong, steps with a thing that can't be done. → sentences. */
async function sc3Look(scene, said = []) {
  const cv = document.createElement("canvas"), box = document.createElement("div"), [, w, h] = WD_SHAPES[wdModern(scene.world).shape]; box.append(cv); const stage = await st3Stage(cv, st3Play(scene, { said }), Math.round(w / 6), Math.round(h / 6));
  try { return [...stage.wrong.map((x) => `${scene.cast.find((c) => c.id === x.who)?.name}, step ${x.step + 1}: ${x.text}`), ...sc3Checks(stage, scene).map((x) => `Shot ${x.shot + 1}: ${x.text}`)]; } finally { stage.dispose(); }
}
/** A plan made and kept in the library. d: {tags, about}; looked(sentences): what may look wrong in it. → its picture. */
async function sc3Make(plan, name, d = {}, looked = () => {}) {
  const scene = await sc3FromPlan(plan); looked(await sc3Look(scene, plan.voice ? (await sc3PlanVoice(plan.voice)).said : []));
  return sc3Keep(null, name, await sc3Picture(scene, Math.min(scene.seconds / 2, (scene.shots[0]?.secs || 1) * 0.6)), scene, d);
}

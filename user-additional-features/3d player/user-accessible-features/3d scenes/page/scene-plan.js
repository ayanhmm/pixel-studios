// 3D scenes: one made from a plan in words, without the desk (2026-12-26): Auto-pilot's make_3d_scene. Places on the ground are in hundredths of the land
// (x: 0 left to 100 right, z: 0 back to 100 front), people go by their names, and shots say what they show; the numbers are worked out here, by the same
// framing as the desk's buttons, on the land itself. Names start with sc3.
//
// plan: {town (a ready one) or world (a saved world's picture id), time, weather, shape, light,
//   cast: [{character (a 3D model's id or name), name, x, z, turn, tilt, roll, scale, made? (paper|card|felt), steps: [{do, secs, x, z | beside (someone's name), pace, to, movement, word, together}]}],
//   things: [{thing (a 3D model's id or name), name, x, z, up, turn, tilt, roll, scale, wobble?: {how: gentle|strong, at? | word?}, made? (paper|card|felt)}] (a step hold, give or drop names one: thing; give also says to: someone),
//   a thing may have steps too ({do (ST3_THING_DO), x, z | beside, up, pace, ahead, turns, size, secs, word, together}); effects: [{kind (ST3_EFFECTS), on (a name) | x, z, up, size, start | word, secs}]; a shot also takes cut, look, blur, rays, shake, lean, round; a cast member looks: "speaker",
//   shots: [{secs, who, show (SC3_FRAMES) | view (WD_VIEWS) | flight, push, word}], voice: {video, scene} (its lengths are then fitted to what is said there)}
//   (2026-12-28) any step, thing step or effect may take sound: a Catalog → Audio sound by its id or name, or "none" (a movement, walk, wave or nod left without
//   one plays its movement's own sounds; anything else is quiet); sounds: false makes the whole scene quiet.

/** The scene a plan describes, whole: its cast on free ground, its shots framed. Says what is wrong with it by throwing a sentence. */
async function sc3FromPlan(plan) {
  if (plan.ready) plan = sc3ReadyPlan(plan);   // (desk-ready.js: a ready scene with these people; what else the plan says goes over it)
  const land = plan.land ? plan.land : plan.world ? await wdRecipeOf(mediaOf("images", plan.world)) : sc3Town(plan.town || "village");
  if (!land) throw new Error(plan.world ? `Picture ${plan.world} isn't a world that can be used: pick one the world makers made.` : `There is no ready town “${plan.town}”.`);
  const world = wdModern({ ...land, ...Object.fromEntries(["time", "weather", "shape"].filter((k) => plan[k]).map((k) => [k, plan[k]])) }), n = world.size, on = (v, d) => st3Round(st3Num(v, 0, 100, d) / 100 * n);
  const models = wdLibrary(), model = (v) => { const im = models.find((x) => x.id === v) || models.find((x) => x.name.toLowerCase() === String(v || "").toLowerCase()); if (!im) throw new Error(`There is no 3D model “${v}” in the library.`); return im; };
  const things = (plan.things || []).map((p, i) => { const im = model(p.thing); return { ...p, id: `p${i + 1}`, image: im.id, name: p.name || im.name, x: on(p.x, 50), z: on(p.z, 68) }; }), thingOf = (name) => { const p = things.find((x) => x.name.toLowerCase() === String(name || "").toLowerCase()); if (!p) throw new Error(`A step uses “${name || ""}”, which isn't one of the things.`); return p; };
  const who = (plan.cast || []).map((c, i) => {
    const im = model(c.character);
    return { id: `c${i + 1}`, image: im.id, name: c.name || im.name, x: on(c.x, 50 + i * 6), z: on(c.z, 65), turn: c.turn, tilt: c.tilt, roll: c.roll, scale: c.scale, looks: c.looks, made: c.made, plan: c.steps || [] };
  });
  const named = (name) => who.find((c) => c.name.toLowerCase() === String(name).toLowerCase()) || who.find((c) => c.id === name), known = (name, what) => { const c = named(name); if (!c) throw new Error(`${what} “${name}”, who isn't in the cast.`); return c; };
  /** Somebody or a thing, by name. */
  const any = (name, what) => named(name) || things.find((x) => x.name.toLowerCase() === String(name || "").toLowerCase()) || known(name, what);
  for (const p of things) if (p.steps?.length) { let last = p; p.steps = p.steps.map((s) => { if (s.do !== "go") return s; const it = s.beside ? any(s.beside, "A thing goes to") : null; return (last = { ...s, x: it ? it.x + 1.4 : on(s.x, last.x / n * 100), z: it ? it.z + 0.6 : on(s.z, last.z / n * 100) }); }); }
  const effects = (plan.effects || []).map((e) => ({ ...e, ...(e.on ? { on: any(e.on, "An effect is on").id } : { x: on(e.x, 50), z: on(e.z, 70) }) }));
  const spot = new Map(who.map((c) => [c.id, [c.x, c.z]]));   // where each one is after the steps so far
  for (const c of who) c.steps = c.plan.map((s) => {
    const o = { ...s }; delete o.beside;
    if (s.do === "walk") { const it = s.beside ? spot.get(known(s.beside, "Someone walks to").id) : null, me = spot.get(c.id);
      if (it) { const d = Math.hypot(me[0] - it[0], me[1] - it[1]) || 1; o.x = it[0] + (me[0] - it[0]) / d * 1.8; o.z = it[1] + (me[1] - it[1]) / d * 1.8; } else { o.x = on(s.x, me[0] / n * 100); o.z = on(s.z, me[1] / n * 100); }
      spot.set(c.id, [o.x, o.z]); }
    if (ST3_USES.includes(s.do)) { o.prop = thingOf(s.thing).id; delete o.thing; if (s.do === "give") o.to = known(s.to, "Someone gives a thing to").id; }
    if (s.do === "turn" && !ST3_TURNS[s.to]) o.to = known(s.to, "Someone turns to").id;
    if ((s.do === "look" && !ST3_LOOKS_TO[s.to]) || (s.do === "point" && !ST3_TURNS[s.to])) o.to = ST3_SIDES[s.to] != null ? s.to : any(s.to, `Someone's ${s.do} goes to`).id;
    if (s.do === "ride") o.on = any(s.on, "Someone rides").id;
    return o;
  });
  const cast = who.map(({ plan: _, ...c }) => c), voice = plan.voice ? await sc3PlanVoice(plan.voice) : null, said = voice?.said || [], scene = st3Clean(sc3PlanSounds({ world, light: plan.light, cast, props: things, effects, shots: [], sounds: plan.sounds !== false })), cv = document.createElement("canvas"), box = document.createElement("div"); box.append(cv);
  let stage = await st3Stage(cv, st3Play(scene, { said }), 180, 320), again = false;
  try {
    for (const x of stage.props?.list || []) { const { fit, big } = things.find((p) => p.id === x.id) || {}, p = scene.props.find((q) => q.id === x.id); if (fit || big) { p.scale = x.p.scale = st3Round(Math.max(0.1, Math.min(8, big ? big / x.big : Math.min(1, fit / x.big)))); again = true; } }   // (a ready scene's thing has to fit a hand, or carry somebody, whatever was picked)
    if (again && things.some((p) => p.big)) { const other = document.createElement("canvas"); document.createElement("div").append(other); stage.dispose(); stage = await st3Stage(other, st3Play(scene, { said }), 180, 320); }   // (whoever rides it sits as high as it is now)
    if (voice) return await sc3PlanFitted(plan, scene, stage, voice, any, cast);
    let t = 0; const shots = sc3PlanShots(plan, stage, any, (s) => { const at = t; t += st3Num(s.secs, 0.3, ST3_MAX.secs, 3); return at; });
    const whole = st3Clean({ ...scene, shots: shots.length ? shots : sc3ThreeShots(stage, cast[0]?.id) });
    stage.shoot(st3Play(whole).shots); whole.seconds = st3Round(stage.seconds);
    return whole;
  } finally { stage.dispose(); }
}
/** (2026-12-28) A plan's sounds: a step's, a thing step's or an effect's sound may name one of Catalog → Audio by its id or its name, or say "none". */
function sc3PlanSounds(scene) {
  const one = (v) => { if (v == null || v === "none") return v; const want = String(v.audio ?? v), a = (S.audio || []).find((x) => x.id === want) || (S.audio || []).find((x) => String(x.name).toLowerCase() === want.toLowerCase());
    if (!a) throw new Error(`There is no sound “${want}” in Catalog → Audio.`); return { audio: a.id, ...(v.volume != null ? { volume: v.volume } : {}) }; };
  const fix = (x) => (x.sound === undefined ? x : { ...x, sound: one(x.sound) });
  return { ...scene, cast: scene.cast.map((c) => ({ ...c, steps: (c.steps || []).map(fix) })), props: scene.props.map((p) => (p.steps ? { ...p, steps: p.steps.map(fix) } : p)), effects: scene.effects.map(fix) };
}
/** A plan's shots, framed where people are when each begins. begins(shot, its place) → when. */
const sc3PlanShots = (plan, stage, known, begins) => (plan.shots || []).map((s, i) => {
  const at = begins(s, i), o = { secs: st3Num(s.secs, 0.3, ST3_MAX.secs, 3), ease: "smooth", ...Object.fromEntries(["word", "cut", "look", "blur", "rays", "shade", "shake", "lean", "round"].filter((k) => s[k]).map((k) => [k, s[k]])) };
  if (s.show && !s.who && s.show !== "all") throw new Error("A shot with show needs who: whom to show.");
  if (s.flight) return { ...o, flight: s.flight, from: st3CamOf(wdCamera(stage.S.w, "front", 1)) };
  const whom = s.who || (s.show === "all" ? plan.cast?.[0]?.name : ""), id = whom ? known(whom, "A shot shows").id : "", from = id ? sc3Frame(stage, id, s.show || "half", at) : st3CamOf(wdCamera(stage.S.w, WD_VIEWS[s.view] ? s.view : "front", 1));
  return { ...o, from, ...(s.push ? { to: sc3Nearer(from) } : {}), ...(id && s.show !== "all" ? { follow: { who: id, how: "along", at: stage.whereIs(id, at) } } : {}) };
});
/** The voice a plan is fitted to: a scene of a video ({video, scene: its id or its number from 1}). */
async function sc3PlanVoice({ video, scene }) {
  const r = await call("GET", `reels/${encodeURIComponent(video)}`), c = r.clips.find((x) => x.id === scene) || r.clips[Number(scene) - 1]; if (!c) throw new Error(`That video has no scene “${scene}”.`);
  if (!c.voice?.words?.length) throw new Error("That scene has no voice yet: make its voice first, then fit the 3D scene to it."); return sc3VoiceOf(r, c);
}
/** A plan with a voice: its steps and shots fitted to it first, then framed where people really are at those moments. */
async function sc3PlanFitted(plan, scene, stage, voice, known, cast) {
  const rough = { ...scene, shots: (plan.shots || []).map((s) => ({ secs: s.secs, word: s.word, flight: "path" })) }, { scene: fitted } = sc3Fit(rough, stage, voice.said, voice.length, voice.marks), cv = document.createElement("canvas"); document.createElement("div").append(cv);
  const now = await st3Stage(cv, st3Play(fitted, { said: voice.said, marks: voice.marks }), 180, 320);
  try {
    const shots = plan.shots?.length ? sc3PlanShots(plan, now, known, (s, i) => now.shots[i]?.t0 || 0).map((s, i) => ({ ...s, secs: fitted.shots[i]?.secs || s.secs })) : sc3ThreeShots(now, cast[0]?.id);
    const whole = st3Clean({ ...fitted, shots }); return { ...(plan.shots?.length ? whole : sc3Fit(whole, now, voice.said, voice.length, voice.marks).scene), seconds: voice.length };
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

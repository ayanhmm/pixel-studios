// 3D scenes: what one is made of (2026-12-26, owner: "characters inside the town with camera cuts"). A 3D scene is a picture of the library
// that also carries `scene3d`: a land, a cast on it and the camera's shots. It is made in the Workshop (the add-on 3D scenes) and used as a
// scene's background, where it plays. This file holds its shape, and turns a saved one into what the player needs (st3Play). Names start with st3.
//
// scene3d: {world (a land's whole recipe), light: "soft"|"flat", cast: [{id, image (a 3D model of Library → Images), name, x, z (where, in the
//   land's own blocks), scale, turn (degrees, 0: towards the viewer), steps}], props: [{id, image, name, x, z, up (off the ground: on a table), scale, turn}] (things people can use; only when there are any), shots, seconds (how long it lasts, for lists)}
// a step:  {do (ST3_DO), secs (0: as long as it takes), together (starts with the step before), word (starts when it is said), x, z, pace (walk), to (turn), feel (face: stays until the next one), movement (move), prop (hold, give, drop), to (give: a cast id)}
// a shot:  {secs, from, to (cameras {pos, look, fov}; no `to`: it stands still), ease: "smooth"|"even", flight (one of WD_FLIGHTS, instead of from and to),
//   follow: {who (a cast id), how: "look" (turns after them)|"along" (moves with them), at (where they stood when the shot was set, so it finds them wherever a cue put them)}, word (cuts when it is said)}
const ST3_MAX = { cast: 8, steps: 20, shots: 20, secs: 60, props: 12 };
const ST3_DO = { walk: "Walk to a spot", talk: "Talk", wave: "Wave", nod: "Nod", turn: "Turn", face: "Show a feeling", move: "Do a movement", hold: "Pick up a thing", give: "Give a thing", drop: "Drop a thing", wait: "Stand still" };
const ST3_SECS = { walk: 0, talk: 3, wave: 2.2, nod: 1.4, turn: 0.5, face: 0, move: 3, hold: 0.7, give: 0.9, drop: 0.7, wait: 1 };
const ST3_PACES = { stroll: ["Slowly", 1.5], walk: ["Walking", 2.4], run: ["Running", 4.8] };
const ST3_TURNS = { camera: "To the camera", front: "To the front", right: "To its left side", back: "To the back", left: "To its right side" };
const ST3_FACES = { calm: "Calm", smile: "Happy", angry: "Angry", surprised: "Surprised", worried: "Worried" };
const ST3_USES = ["hold", "give", "drop"];   // steps with a thing
const ST3_LIGHTS = WD_LIGHTS;   // (world-light.js)

const st3Num = (v, lo, hi, d) => { const n = Number(v); return v !== null && v !== "" && Number.isFinite(n) ? Math.max(lo, Math.min(hi, n)) : d; };
const st3Round = (v) => Math.round(v * 100) / 100;
/** A camera made safe: {pos, look, fov}; null when it isn't one. */
function st3CamOf(c) {
  const three = (v) => Array.isArray(v) && v.length === 3 && v.every((n) => Number.isFinite(Number(n))) ? v.map((n) => st3Round(st3Num(n, -200, 300, 0))) : null, pos = three(c?.pos), look = three(c?.look);
  return pos && look ? { pos, look, fov: Math.round(st3Num(c.fov, 12, 100, 50)) } : null;
}
function st3StepOf(s = {}) {
  const what = ST3_DO[s.do] ? s.do : "wait", word = String(s.word || "").trim().slice(0, 60), o = { do: what, secs: st3Round(st3Num(s.secs, 0, ST3_MAX.secs, ST3_SECS[what])) };
  if (what !== "walk" && !o.secs) o.secs = ST3_SECS[what];
  if (s.together) o.together = true;
  if (word) o.word = word;
  if (what === "walk") Object.assign(o, { x: st3Round(st3Num(s.x, 0, 200, 0)), z: st3Round(st3Num(s.z, 0, 200, 0)), pace: ST3_PACES[s.pace] ? s.pace : "walk" });
  if (what === "turn") o.to = ST3_TURNS[s.to] || /^c\d+$/.test(s.to || "") ? s.to : "camera";
  if (what === "face") Object.assign(o, { secs: 0, feel: ST3_FACES[s.feel] ? s.feel : "smile" });   // (it takes no time and stays until the next one)
  if (what === "move") o.movement = String(s.movement || "").slice(0, 80);
  if (ST3_USES.includes(what)) o.prop = /^p\d+$/.test(s.prop || "") ? s.prop : "";
  if (what === "give") o.to = /^c\d+$/.test(s.to || "") ? s.to : "";
  return o;
}
function st3ShotOf(s = {}, cast = []) {
  const from = st3CamOf(s.from), to = st3CamOf(s.to), word = String(s.word || "").trim().slice(0, 60), o = { secs: st3Round(st3Num(s.secs, 0.3, ST3_MAX.secs, 3)), ease: s.ease === "even" ? "even" : "smooth" };
  if (WD_FLIGHTS[s.flight]) o.flight = s.flight; else if (from) o.from = from; else return null;
  if (to && !o.flight) o.to = to;
  if (word) o.word = word;
  if (cast.some((c) => c.id === s.follow?.who) && !o.flight) { const at = st3CamOf({ pos: s.follow.at, look: s.follow.at })?.pos; o.follow = { who: s.follow.who, how: s.follow.how === "along" ? "along" : "look", ...(at ? { at } : {}) }; }
  return o;
}
/** A list whose entries each have an id of their own: a letter and a number. */
function st3Ids(list, letter, make) {
  const ids = new Set(), own = new RegExp(`^${letter}\\d+$`);
  return list.map((c, i) => { let id = own.test(c.id || "") && !ids.has(c.id) ? c.id : ""; for (let n = i + 1; !id; n++) if (!ids.has(`${letter}${n}`)) id = `${letter}${n}`; ids.add(id); return make(c, id); });
}
/** A 3D scene made whole and safe (from a file, Auto-pilot or the maker): everything held to its range, what isn't known left out. */
function st3Clean(scene = {}) {
  const listed = (v, most) => (Array.isArray(v) ? v : []).filter((c) => c?.image).slice(0, most), spot = (c) => ({ x: st3Round(st3Num(c.x, 0, 200, 20)), z: st3Round(st3Num(c.z, 0, 200, 24)) }), size = (c) => ({ scale: st3Num(c.scale, 0.1, 8, 1), turn: Math.round(st3Num(c.turn, -360, 360, 0)) });
  const whole = (c, id) => ({ id, image: String(c.image), name: String(c.name || "").slice(0, 80), ...spot(c) });
  const cast = st3Ids(listed(scene.cast, ST3_MAX.cast), "c", (c, id) => ({ ...whole(c, id), ...size(c), steps: (Array.isArray(c.steps) ? c.steps : []).slice(0, ST3_MAX.steps).map(st3StepOf) }));
  const props = st3Ids(listed(scene.props, ST3_MAX.props), "p", (p, id) => ({ ...whole(p, id), up: st3Round(st3Num(p.up, 0, 20, 0)), ...size(p) }));
  return { world: wdModern(scene.world || {}), light: scene.light === "flat" ? "flat" : "soft", cast, ...(props.length ? { props } : {}), shots: (Array.isArray(scene.shots) ? scene.shots : []).slice(0, ST3_MAX.shots).map((s) => st3ShotOf(s, cast)).filter(Boolean), seconds: st3Round(st3Num(scene.seconds, 0, 600, 0)) };
}

// ---- when a word is said -------------------------------------------------------------------------------------------------------
const st3Plain = (w) => String(w || "").toLowerCase().normalize("NFKC").replace(/[^\p{L}\p{N}\p{M}]+/gu, "");
/** When these words are said: seconds, or null. "bread" is the first time it is said, "bread 2" the second; "fresh bread" both, one after the other. */
function st3Said(said, cue) {
  const m = /^(.*\S)\s+(\d{1,2})$/.exec(cue.trim()), all = said.map((w) => st3Plain(w.word));
  const find = (text, nth) => { const want = text.split(/\s+/).map(st3Plain).filter(Boolean); if (!want.length) return null; let n = 0;
    for (let i = 0; i + want.length <= all.length; i++) if (want.every((w, k) => all[i + k] === w) && ++n === nth) return said[i].start; return null; };
  return find(cue, 1) ?? (m ? find(m[1], +m[2]) : null);
}

/** What the player needs to play it: every model's address, every movement's steps and every word's moment, looked up here, because a scene being
 *  rendered has no library and no page around it. said: the scene's words [{word, start, end, mouth?}]; from: seconds already gone (a background kept from the scene before). */
function st3Play(scene3d, { said = [], from = 0 } = {}) {
  const s = st3Clean(scene3d), modelOf = (id) => (S.images || []).find((x) => x.id === id && x.model);
  const cue = (x) => { const at = x.word ? st3Said(said, x.word) : null; return at == null ? {} : { at: st3Round(at) }; };
  const steps = (list, tags) => list.map((x) => {
    const o = { do: x.do, secs: x.secs, ...(x.together ? { together: true } : {}), ...cue(x) };
    if (x.do === "walk") return { ...o, x: x.x, z: x.z, pace: ST3_PACES[x.pace][1] };
    if (x.do === "turn") return { ...o, to: x.to };
    if (x.do === "face") return { ...o, feel: x.feel };
    if (ST3_USES.includes(x.do)) return { ...o, prop: x.prop, ...(x.do === "give" ? { to: x.to } : {}) };
    if (x.do === "wave" || x.do === "nod") return { ...o, moves: p3Action(x.do) };
    if (x.do === "move") { const got = x.movement ? moveSteps({ movement: x.movement }, tags) : null; return { ...o, moves: got?.steps || [], ...(got?.once ? { once: true } : {}) }; }
    return o;
  });
  const { models = [], pictures = [], ...world } = s.world, shown = pictures.map((p) => (p.words ? p : { ...p, url: poImageUrl(p.image) })).filter((p) => p.words || p.url); if (shown.length) world.pictures = shown;
  const things = models.map((m) => ({ ...wdModelOf(m), glb: modelOf(m.image)?.model })).filter((m) => m.glb), props = (s.props || []).map(({ image, ...p }) => ({ ...p, glb: modelOf(image)?.model })).filter((p) => p.glb);
  return { world: { ...world, light: s.light }, walk: p3Action("walk"), ...(from ? { from: st3Round(from) } : {}), ...(things.length ? { things } : {}), ...(props.length ? { props } : {}),
    cast: s.cast.map((c) => { const im = modelOf(c.image); return im && { id: c.id, name: im.name, glb: im.model, x: c.x, z: c.z, scale: c.scale, turn: c.turn, steps: steps(c.steps, im.tags || []) }; }).filter(Boolean),
    shots: s.shots.map(({ word, ...x }) => ({ ...x, ...cue({ word }) })),
    ...(said.length && s.cast.some((c) => c.steps.some((x) => x.do === "talk")) ? { said: said.map((w) => ({ start: st3Round(w.start), end: st3Round(w.end), ...(w.mouth?.length ? { mouth: w.mouth } : {}) })) } : {}) };
}
/** A 3D scene behind a scene: the box the player draws it in (scene-render/background.js puts it over the picture). */
function st3Backdrop(scene3d, { said = [], from = 0 } = {}) {
  const play = st3Play(scene3d, { said, from }), glbs = [...new Set([...play.cast, ...(play.things || []), ...(play.props || [])].map((c) => c.glb))], pictures = (play.world.pictures || []).map((p) => p.url).filter(Boolean);
  return `<div class="ps3d-land" style="position:absolute;inset:0;overflow:hidden" data-ps3d-kit="${esc(play.world.kit)}" data-ps3d-glbs="${esc(JSON.stringify(glbs))}" ${pictures.length ? ` data-ps3d-pictures="${esc(JSON.stringify(pictures))}"` : ""} data-ps3d-land="${esc(JSON.stringify(play))}"></div>`;
}

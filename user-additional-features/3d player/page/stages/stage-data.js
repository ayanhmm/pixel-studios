// 3D scenes: what one is made of (2026-12-26, owner: "characters inside the town with camera cuts"). A 3D scene is a picture of the library
// that also carries `scene3d`: a land, a cast on it and the camera's shots. It is made in the Workshop (the add-on 3D scenes) and used as a
// scene's background, where it plays. This file holds its shape, and turns a saved one into what the player needs (st3Play). Names start with st3.
//
// scene3d: {world (a land's whole recipe), light: "soft"|"flat", cast: [{id, image (a 3D model of Library → Images), name, x, z (where, in the
//   land's own blocks), scale, turn (degrees, 0: towards the viewer), tilt and roll (degrees tipped towards the front, leaned to the right; only when set), steps}], props: [{id, image, name, x, z, up (off the ground: on a table), scale, turn, tilt, roll}] (things people can use; only when there are any), shots, seconds (how long it lasts, for lists)}
// (2026-12-26, later) a cast member may have looks: "speaker" (its head turns to whoever talks); a thing may have steps too: {do (ST3_THING_DO), secs, together, word, x, z, up, pace, ahead (it faces where it goes) (go), turns (spin), size (grow)};
// effects: [{id e1…, kind (ST3_EFFECTS), x, z, up or on (somebody or a thing), size, start (seconds) or word, secs (0: until the end)}] (only when there are any)
// a step:  {do (ST3_DO), secs (0: as long as it takes), together (starts with the step before), word (starts when it is said), x, z, pace (walk), to (turn), feel (face: stays until the next one), movement (move), prop (hold, give, drop), to (give: a cast id)}; ride: {on (a cast id or a thing's), how (ST3_RIDES), up (the seat's height; left out: on top of it), fwd, side (blocks from its middle)}, until off, a walk or another ride
// a shot:  {secs, from, to (cameras {pos, look, fov}; no `to`: it stands still), ease: "smooth"|"even", flight (one of WD_FLIGHTS, instead of from and to),
//   round (degrees it circles what it looks at), lean (degrees), shake (hand-held: ST3_SHAKES), blur (what is behind: ST3_BLURS), rays (light rays from the sun: ST3_RAYS), shade (live corner shading: ST3_SHADES, 2026-12-28), look (its colours: ST3_LOOKS), cut (how it begins: ST3_CUTS),
//   follow: {who (a cast id, or a thing's), how: "look" (turns after them)|"along" (moves with them), at (where they stood when the shot was set, so it finds them wherever a cue put them)}, word (cuts when it is said)}
const ST3_MAX = { cast: 8, steps: 20, shots: 20, secs: 60, props: 12, effects: 10 };
const ST3_DO = { walk: "Walk to a spot", talk: "Talk", wave: "Wave", nod: "Nod", turn: "Turn", face: "Show a feeling", move: "Do a movement", hold: "Pick up a thing", give: "Give a thing", drop: "Drop a thing", wait: "Stand still",
  look: "Look at", point: "Point at", shake: "Shake the head", bow: "Bow", jump: "Jump", sit: "Sit down", lie: "Lie down", stand: "Stand up", show: "Appear", hide: "Disappear", ride: "Get on and ride", off: "Get off" };
const ST3_THING_DO = { go: "Go to a spot", spin: "Spin", hop: "Hop", grow: "Grow or shrink", tip: "Fall over", show: "Appear", hide: "Disappear", wait: "Stay still" };
const ST3_THING_SECS = { go: 0, spin: 1.5, hop: 0.6, grow: 1, tip: 0.8, show: 0.35, hide: 0.35, wait: 1 };
const ST3_EFFECTS = { fire: "Fire", smoke: "Smoke", dust: "Dust cloud", sparkles: "Sparkles", burst: "Magic burst", confetti: "Confetti", petals: "Falling petals", leaves: "Falling leaves", fireflies: "Fireflies", hearts: "Hearts" };
const ST3_RIDES = { astride: "Astride, as on a horse", sit: "Sitting", stand: "Standing" };
const ST3_BLURS = { soft: "A little soft", strong: "Very soft" }, ST3_RAYS = { soft: "Soft light rays", strong: "Strong light rays" }, ST3_SHAKES = { light: "A little", strong: "A lot" };
const ST3_SHADES = { soft: "Soft corner shading", strong: "Deep corner shading" };   // (2026-12-28: where things meet, worked out from what the camera sees)
const ST3_LOOKS = Object.fromEntries(((globalThis.LISTS || {})["3d-colour-looks"]?.looks || []).filter((l) => l && typeof l.id === "string").map((l) => [l.id, l]).map(([k, l]) => [k, l.name]));   // (2027-01-02) their names: lists/3d-colour-looks.json
const ST3_CUTS = { fade: "Melts in", black: "Through black", white: "Through a white flash" };   // (left out: a plain cut)
const ST3_SECS = { walk: 0, talk: 3, wave: 2.2, nod: 1.4, turn: 0.5, face: 0, move: 3, hold: 0.7, give: 0.9, drop: 0.7, wait: 1, look: 0.4, point: 1.8, shake: 1.4, bow: 1.8, jump: 0.9, sit: 0.7, lie: 1, stand: 0.7, show: 0.35, hide: 0.35, ride: 0.9, off: 0.7 };
const ST3_PACES = { stroll: ["Slowly", 1.5], walk: ["Walking", 2.4], run: ["Running", 4.8] };
const ST3_TURNS = { camera: "To the camera", front: "To the front", right: "To its left side", back: "To the back", left: "To its right side" };
const ST3_LOOKS_TO = { ...ST3_TURNS, ahead: "Straight ahead again" };   // (or somebody, or a thing)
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
  Object.assign(o, st3CueOf(s, word));
  if (what === "walk") Object.assign(o, { x: st3Round(st3Num(s.x, 0, 200, 0)), z: st3Round(st3Num(s.z, 0, 200, 0)), pace: ST3_PACES[s.pace] ? s.pace : "walk" });
  if (what === "turn") o.to = ST3_TURNS[s.to] || /^c\d+$/.test(s.to || "") ? s.to : "camera";
  if (what === "face") Object.assign(o, { secs: 0, feel: ST3_FACES[s.feel] ? s.feel : "smile" });   // (it takes no time and stays until the next one)
  if (what === "move") o.movement = String(s.movement || "").slice(0, 80);
  if (ST3_USES.includes(what)) o.prop = /^p\d+$/.test(s.prop || "") ? s.prop : "";
  if (what === "give") o.to = /^c\d+$/.test(s.to || "") ? s.to : "";
  if (what === "look") o.to = ST3_LOOKS_TO[s.to] || /^[cp]\d+$/.test(s.to || "") ? s.to : "camera";
  if (what === "point") o.to = ST3_TURNS[s.to] || /^[cp]\d+$/.test(s.to || "") ? s.to : "front";
  if (what === "sit" && s.up != null && s.up !== "") o.up = st3Round(st3Num(s.up, 0, 10, 0));   // (left out: as high as their knees)
  if (what === "ride") { Object.assign(o, { on: /^[cp]\d+$/.test(s.on || "") ? s.on : "", how: ST3_RIDES[s.how] ? s.how : /^c/.test(s.on || "") ? "astride" : "sit" }); if (s.up != null && s.up !== "") o.up = st3Round(st3Num(s.up, 0, 20, 0));   // (left out: on top of it)
    for (const k of ["fwd", "side"]) { const v = st3Round(st3Num(s[k], -6, 6, 0)); if (v) o[k] = v; } }
  return { ...o, ...st3Sounded(s) };
}
/** A step of a thing that moves by itself. */
function st3ThingStep(s = {}) {
  const what = ST3_THING_DO[s.do] ? s.do : "wait", word = String(s.word || "").trim().slice(0, 60), o = { do: what, secs: st3Round(st3Num(s.secs, 0, ST3_MAX.secs, ST3_THING_SECS[what])) };
  if (what !== "go" && !o.secs) o.secs = ST3_THING_SECS[what];
  if (s.together) o.together = true;
  Object.assign(o, st3CueOf(s, word));
  if (what === "go") Object.assign(o, { x: st3Round(st3Num(s.x, 0, 200, 0)), z: st3Round(st3Num(s.z, 0, 200, 0)), up: st3Round(st3Num(s.up, 0, 20, 0)), pace: ST3_PACES[s.pace] ? s.pace : "walk", ...(s.ahead ? { ahead: true } : {}) });
  if (what === "spin") o.turns = st3Round(st3Num(s.turns, -20, 20, 1));
  if (what === "grow") o.size = st3Round(st3Num(s.size, 0.1, 8, 1.5));
  return { ...o, ...st3Sounded(s) };
}
/** An effect in the land. whose: the ids of the cast and the things. */
const st3EffectOf = (e, id, whose) => { const word = String(e.word || "").trim().slice(0, 60); return { id, kind: e.kind, ...(whose.includes(e.on) ? { on: e.on } : { x: st3Round(st3Num(e.x, 0, 200, 20)), z: st3Round(st3Num(e.z, 0, 200, 24)) }), up: st3Round(st3Num(e.up, 0, 20, 0)), size: st3Num(e.size, 0.2, 6, 1), start: st3Round(st3Num(e.start, 0, ST3_MAX.secs, 0)), secs: st3Round(st3Num(e.secs, 0, ST3_MAX.secs, 0)), ...st3CueOf(e, word), ...st3Sounded(e) }; };
function st3ShotOf(s = {}, cast = []) {
  const from = st3CamOf(s.from), to = st3CamOf(s.to), word = String(s.word || "").trim().slice(0, 60), o = { secs: st3Round(st3Num(s.secs, 0.3, ST3_MAX.secs, 3)), ease: s.ease === "even" ? "even" : "smooth" };
  if (WD_FLIGHTS[s.flight]) o.flight = s.flight; else if (from) o.from = from; else return null;
  if (to && !o.flight) o.to = to;
  Object.assign(o, st3CueOf(s, word));
  const round = Math.round(st3Num(s.round, -720, 720, 0)), lean = Math.round(st3Num(s.lean, -60, 60, 0)); if (round && !o.flight) o.round = round; if (lean) o.lean = lean;
  for (const [k, list] of [["shake", ST3_SHAKES], ["blur", ST3_BLURS], ["rays", ST3_RAYS], ["shade", ST3_SHADES], ["look", ST3_LOOKS], ["cut", ST3_CUTS]]) if (list[s[k]]) o[k] = s[k];
  if (cast.some((c) => c.id === s.follow?.who) && !o.flight) { const at = st3CamOf({ pos: s.follow.at, look: s.follow.at })?.pos; o.follow = { who: s.follow.who, how: s.follow.how === "along" ? "along" : "look", ...(at ? { at } : {}) }; }
  return o;
}
/** A list whose entries each have an id of their own: a letter and a number. */
function st3Ids(list, letter, make) {
  const ids = new Set(), own = new RegExp(`^${letter}\\d+$`);
  return list.map((c, i) => { let id = own.test(c.id || "") && !ids.has(c.id) ? c.id : ""; for (let n = i + 1; !id; n++) if (!ids.has(`${letter}${n}`)) id = `${letter}${n}`; ids.add(id); return make(c, id); });
}
/** The two turns beside `turn`, only when they are set. */
const st3Tip = (c) => Object.fromEntries([["tilt", 90], ["roll", 180]].map(([k, m]) => [k, Math.round(st3Num(c[k], -m, m, 0))]).filter(([, v]) => v));
/** A thing's Wobble (2026-12-27): {how: gentle|strong, at (seconds) or word (it starts when that word is said)}, or nothing when it is off. */
function st3WobbleOf(w) {
  if (!w || !["gentle", "strong"].includes(w.how)) return {};
  const word = typeof w.word === "string" ? w.word.trim().slice(0, 80) : "";
  const beat = st3CueOf(w, "").beat;
  return { wobble: { how: w.how, ...(beat ? { beat } : word ? { word } : { at: st3Round(st3Num(w.at, 0, 600, 0)) }) } };
}
/** What a thing or a cast member is made of (2026-12-27, world-surface.js): paper, card or felt, or nothing (as it is). */
const st3MadeOf = (c) => (["paper", "card", "felt"].includes(c?.made) ? { made: c.made } : {});
/** A 3D scene made whole and safe (from a file, Auto-pilot or the maker): everything held to its range, what isn't known left out. */
function st3Clean(scene = {}) {
  const listed = (v, most) => (Array.isArray(v) ? v : []).filter((c) => c?.image).slice(0, most), spot = (c) => ({ x: st3Round(st3Num(c.x, 0, 200, 20)), z: st3Round(st3Num(c.z, 0, 200, 24)) }), size = (c) => ({ scale: st3Num(c.scale, 0.1, 8, 1), turn: Math.round(st3Num(c.turn, -360, 360, 0)), ...st3Tip(c) });
  const whole = (c, id) => ({ id, image: String(c.image), name: String(c.name || "").slice(0, 80), ...spot(c) });
  const cast = st3Ids(listed(scene.cast, ST3_MAX.cast), "c", (c, id) => ({ ...whole(c, id), ...size(c), ...(c.looks === "speaker" ? { looks: "speaker" } : {}), ...st3MadeOf(c), steps: (Array.isArray(c.steps) ? c.steps : []).slice(0, ST3_MAX.steps).map(st3StepOf) }));
  const props = st3Ids(listed(scene.props, ST3_MAX.props), "p", (p, id) => ({ ...whole(p, id), up: st3Round(st3Num(p.up, 0, 20, 0)), ...size(p), ...st3WobbleOf(p.wobble), ...st3MadeOf(p), ...(Array.isArray(p.steps) && p.steps.length ? { steps: p.steps.slice(0, ST3_MAX.steps).map(st3ThingStep) } : {}) }));
  const everyone = [...cast, ...props], effects = st3Ids((Array.isArray(scene.effects) ? scene.effects : []).filter((e) => ST3_EFFECTS[e?.kind]).slice(0, ST3_MAX.effects), "e", (e, id) => st3EffectOf(e, id, everyone.map((x) => x.id)));
  return { world: wdModern(scene.world || {}), light: scene.light === "flat" ? "flat" : "soft", cast, ...(props.length ? { props } : {}), ...(effects.length ? { effects } : {}), shots: (Array.isArray(scene.shots) ? scene.shots : []).slice(0, ST3_MAX.shots).map((s) => st3ShotOf(s, everyone)).filter(Boolean), seconds: st3Round(st3Num(scene.seconds, 0, 600, 0)), ...(scene.sounds === true ? { sounds: true } : {}) };
}

// ---- on a beat (2026-12-30) ----------------------------------------------------------------------------------------------------
// A step, a thing's step, an effect, a shot or a wobble can start on one of the scene's named marks instead of a word: beat: "mark:<list>:<n|first|last>",
// the core's marks on a scene (static/js/scene-render/time-marks.js; a song's beats, for one), in the 3D scene's own seconds. Whatever writes them is not
// named here. A mark the scene doesn't have leaves the step to follow the one before, as a word that isn't said does.
const ST3_BEAT = /^mark:[a-z][a-z0-9-]{0,23}:(first|last|\d{1,3})$/;
/** A cue made safe: {beat} or {word} (a beat wins: the desk keeps one of the two), or nothing. */
const st3CueOf = (x, word) => (typeof x?.beat === "string" && ST3_BEAT.test(x.beat) ? { beat: x.beat } : word ? { word } : {});
/** Marks as moments: {"mark:beats:0": 1.2, …} (the core's reading of them, or the same done here when the core's isn't loaded). */
function st3Marks(marks) {
  if (typeof timeMarkEvents === "function") return timeMarkEvents(marks);
  const ev = {}; for (const [name, m] of Object.entries(marks && typeof marks === "object" ? marks : {})) { const ts = (Array.isArray(m?.times) ? m.times : []).map(Number).filter((t) => Number.isFinite(t) && t >= 0); ts.forEach((t, n) => { ev[`mark:${name}:${n}`] = t; }); if (ts.length) { ev[`mark:${name}:first`] = ts[0]; ev[`mark:${name}:last`] = ts.at(-1); } }
  return ev;
}
/** When something cued starts: on its beat, else on its word, else null (it follows the one before). said: the words; ev: st3Marks of the scene's marks. */
const st3CueAt = (x, said, ev) => (x?.beat ? (Number.isFinite(ev?.[x.beat]) ? ev[x.beat] : null) : x?.word ? st3Said(said, x.word) : null);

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
 *  rendered has no library and no page around it. said: the scene's words [{word, start, end, mouth?}]; from: seconds already gone (a background kept from the scene before);
 *  look: a video style's plain settings for 3D scenes (stage-style.js; 2026-12-28), null for none. */
function st3Play(scene3d, { said = [], from = 0, look = null, marks = null } = {}) {
  const s = st3Clean(scene3d), modelOf = (id) => (S.images || []).find((x) => x.id === id && x.model), ev = st3Marks(marks);
  const cue = (x) => { const at = st3CueAt(x, said, ev); return at == null ? {} : { at: st3Round(at) }; };
  const steps = (list, tags) => list.map((x) => {
    const o = { do: x.do, secs: x.secs, ...(x.together ? { together: true } : {}), ...cue(x) };
    if (x.do === "walk") return { ...o, x: x.x, z: x.z, pace: ST3_PACES[x.pace][1] };
    if (["turn", "look", "point"].includes(x.do)) return { ...o, to: x.to };
    if (x.do === "sit") return { ...o, ...(x.up != null ? { up: x.up } : {}) };
    if (x.do === "face") return { ...o, feel: x.feel };
    if (x.do === "ride") { const { word, beat, together, do: _, secs, ...own } = x; return { ...o, ...own }; }
    if (ST3_USES.includes(x.do)) return { ...o, prop: x.prop, ...(x.do === "give" ? { to: x.to } : {}) };
    if (x.do === "wave" || x.do === "nod") return { ...o, moves: p3Action(x.do) };
    if (x.do === "move") { const got = x.movement ? moveSteps({ movement: x.movement }, tags) : null; return { ...o, moves: got?.steps || [], ...(got?.once ? { once: true } : {}) }; }
    return o;
  });
  const { models = [], pictures = [], ...world } = s.world, shown = pictures.map((p) => (p.words ? p : { ...p, url: poImageUrl(p.image) })).filter((p) => p.words || p.url); if (shown.length) world.pictures = shown;
  const things = models.map((m) => ({ ...wdModelOf(m), glb: modelOf(m.image)?.model })).filter((m) => m.glb), props = (s.props || []).map(({ image, steps: own, wobble, ...p }) => ({ ...p, glb: modelOf(image)?.model, ...(wobble ? { wobble: { how: wobble.how, at: wobble.word || wobble.beat ? cue(wobble).at ?? 0 : wobble.at || 0 } } : {}), ...(own ? { steps: own.map(({ word, beat, ...x }) => ({ ...x, ...cue({ word, beat }), ...(x.pace ? { pace: ST3_PACES[x.pace][1] } : {}) })) } : {}) })).filter((p) => p.glb), effects = (s.effects || []).map(({ word, beat, ...e }) => ({ ...e, ...cue({ word, beat }) }));
  const styled = typeof st3StyleOf === "function" ? st3StyleOf(look) : null;   // (2026-12-28) a video style's plain settings (stage-style.js)
  const play = { world: { ...world, light: s.light }, walk: p3Action("walk"), ...(from ? { from: st3Round(from) } : {}), ...(styled ? { look: styled } : {}), ...(things.length ? { things } : {}), ...(props.length ? { props } : {}), ...(effects.length ? { effects } : {}),
    cast: s.cast.map((c) => { const im = modelOf(c.image); return im && { id: c.id, name: im.name, glb: im.model, x: c.x, z: c.z, scale: c.scale, turn: c.turn, ...st3Tip(c), ...(c.looks ? { looks: c.looks } : {}), ...st3MadeOf(c), steps: steps(c.steps, im.tags || []) }; }).filter(Boolean),
    shots: s.shots.map(({ word, beat, ...x }) => ({ ...x, ...cue({ word, beat }) })),
    ...(said.length && s.cast.some((c) => c.steps.some((x) => x.do === "talk")) ? { said: said.map((w) => ({ start: st3Round(w.start), end: st3Round(w.end), ...(w.mouth?.length ? { mouth: w.mouth } : {}) })) } : {}) };
  const saved = st3SavedSurfaces(play);   // (2026-12-28) a rendered video has no list of your pictures, so the saved materials it names go with it
  return saved.length ? { ...play, surfaces: saved } : play;
}
/** Your saved materials (Catalog → Images) that a play names as "saved:<id>": [{id, name, tags, file, material}], or none. */
function st3SavedSurfaces(play) {
  if (typeof wdSavedSurfaces !== "function") return [];
  const text = JSON.stringify(play);
  return wdSavedSurfaces(typeof S !== "undefined" ? S.images : []).filter((x) => text.includes(`"saved:${x.id}"`)).map((x) => ({ id: x.id, name: x.name, tags: ["surface material"], file: x.file, material: x.material }));
}
/** The files of those materials (the colour and its other maps), so a render packs them as it packs a land's pictures. */
const st3SurfaceFiles = (play) => (play.surfaces || []).flatMap((x) => [x.file, ...Object.values(x.material?.maps || {})]).filter((p) => typeof p === "string" && p).map((p) => "user-data/" + p);
/** A 3D scene behind a scene: the box the player draws it in (scene-render/background.js puts it over the picture). */
function st3Backdrop(scene3d, { said = [], from = 0, look = null, marks = null } = {}) {
  const play = st3Play(scene3d, { said, from, look, marks }), glbs = [...new Set([...play.cast, ...(play.things || []), ...(play.props || [])].map((c) => c.glb))], pictures = [...(play.world.pictures || []).map((p) => p.url).filter(Boolean), ...st3SurfaceFiles(play)];
  return `<div class="ps3d-land" style="position:absolute;inset:0;overflow:hidden" data-ps3d-kit="${esc(play.world.kit)}" data-ps3d-glbs="${esc(JSON.stringify(glbs))}" ${pictures.length ? ` data-ps3d-pictures="${esc(JSON.stringify(pictures))}"` : ""} data-ps3d-land="${esc(JSON.stringify(play))}"></div>`;
}

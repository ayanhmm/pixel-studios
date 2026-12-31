// 3D scenes: their sounds (2026-12-28, the owner's spec "Sounds in 3D scenes"). A step, a thing's step and an effect may make a sound: "Do a movement"
// plays that movement's own sounds (as the cast member's picture sets them under Movements, the one place they are set), and any of them can play a
// sound of Catalog → Audio instead, or be silent. Fire, smoke and other lasting effects, walks and a thing that goes somewhere play one sound that
// loops, with soft ends, for as long as they last; everything else plays its sound once, when the step starts. They go into the scene's timed sounds
// (ctx.moveSfx, then the server's AudioMix.withSfx), so they follow trim, speed and scene order like every other sound, and count towards its limit.
// A scene plays them only when it says so (scene3d.sounds: true): new scenes do, and an old one keeps quiet until its switch is turned on, so no
// saved scene gains a sound by being compiled again. No link to the page beyond S.audio and S.images. Names start with st3.

/** A step's, a thing step's or an effect's sound: left out (the movement's own, when it has one), "none" (silent), or {audio (a Catalog → Audio id), volume? (0–300 %)}. */
function st3SoundOf(v) {
  if (v === "none") return "none";
  const audio = typeof v === "string" ? v : typeof v?.audio === "string" ? v.audio : "";
  if (!/^[A-Za-z0-9_-]{1,80}$/.test(audio)) return undefined;
  const vol = Number(v?.volume);
  return { audio, ...(v?.volume != null && Number.isFinite(vol) ? { volume: Math.round(Math.max(0, Math.min(300, vol))) } : {}) };
}
/** The sound field, only when it is set (so a scene that has none stays exactly as it was). */
const st3Sounded = (x) => { const s = x ? st3SoundOf(x.sound) : undefined; return s === undefined ? {} : { sound: s }; };
/** Steps that keep going for a while play their chosen sound in a loop; the rest play it once. */
const ST3_LOOPED = { walk: true, ride: true, go: true };
/** Steps whose own sound comes from the cast member's picture (its Movements): a movement, and the built-in walk, wave and nod. */
const ST3_OWN_SOUND = ["move", "walk", "wave", "nod"];
/** How soft the ends of a looping sound are, and how short a sound played once may be cut (seconds). */
const ST3_LOOP_FADE = 0.3, ST3_ONCE_LEAST = 1;
/** The words each kind of step or effect suggests a sound by (its name or tags in Catalog → Audio). Suggested only: nothing is picked for you. */
const ST3_SOUND_WORDS = {
  walk: ["footstep", "step", "walk", "feet"], ride: ["hoof", "gallop", "horse", "engine", "wheel"], jump: ["jump", "hop", "boing", "land"], sit: ["sit", "chair", "creak"], lie: ["thud", "rustle"], stand: ["rustle", "cloth"],
  talk: ["murmur", "voice"], wave: ["whoosh", "swish"], bow: ["swish", "cloth"], show: ["pop", "appear", "magic", "whoosh"], hide: ["pop", "vanish", "whoosh"], hold: ["pick", "grab"], give: ["swish"], drop: ["drop", "thud", "fall"], point: ["whoosh"],
  go: ["engine", "wheel", "move", "whoosh", "fly", "wing"], spin: ["whir", "spin", "whoosh"], hop: ["boing", "hop", "bounce"], grow: ["magic", "grow", "whoosh"], tip: ["fall", "crash", "thud", "hit"],
  fire: ["fire", "crackle", "flame", "burn"], smoke: ["hiss", "steam", "smoke", "wind"], dust: ["dust", "rumble", "wind"], sparkles: ["sparkle", "chime", "twinkle", "magic"], burst: ["magic", "burst", "boom", "pop"],
  confetti: ["confetti", "party", "pop", "cheer"], petals: ["wind", "breeze", "chime"], leaves: ["leaves", "wind", "rustle"], fireflies: ["night", "cricket", "chime"], hearts: ["chime", "love", "pop"] };
/** Sounds of Catalog → Audio that suit a kind of step or effect, best first (at most `most`), never chosen for you. */
function st3SoundHints(kind, most = 6) {
  const words = ST3_SOUND_WORDS[kind] || [], text = (a) => [a.name, ...(a.tags || []), a.description || ""].join(" ").toLowerCase();
  return (typeof S !== "undefined" ? S.audio || [] : []).filter((a) => a.kind !== "voice").map((a) => ({ a, n: words.filter((w) => text(a).includes(w)).length })).filter((x) => x.n).sort((p, q) => q.n - p.n || String(p.a.name).localeCompare(q.a.name)).slice(0, most).map((x) => x.a);
}

/** When each step happens, as the player orders them (st3Order), without building the land: a walk left at "as long as it takes" is timed by the straight
 *  line from where they were, which is what the player does too unless something stands in the way (then it takes a little longer than this). */
function st3StepTimes(steps, x0, z0, pace) {
  let x = x0, z = z0;
  return st3Order(steps, (s) => {
    if (!(s.do === "walk" || s.do === "go") || s.secs > 0) { if (s.do === "walk" || s.do === "go") { x = s.x; z = s.z; } return s.secs; }
    const len = Math.hypot(s.x - x, s.z - z), speed = ST3_PACES[s.pace]?.[1] || pace; x = s.x; z = s.z;
    return s.do === "walk" ? Math.max(0.2, len / speed + 0.25) : Math.max(0.3, len / speed + 0.3);
  }).list;
}
/** The sounds a cast member's picture gives a step of its own: [sfx list, cycle] (Movements → that movement's sounds, or its built-in walk, wave or nod), or null. */
function st3OwnSounds(image, s) {
  const mv = image?.moves || {};
  if (s.do === "move") { const own = (mv.custom || []).find((m) => m.movement === s.movement && m.on !== false), got = s.movement && typeof moveSteps === "function" ? moveSteps({ movement: s.movement }, image?.tags || []) : null;
    return own?.sfx?.length ? [own.sfx, (Number(got?.steps?.[0]?.duration) || 1.2) / (Number(own.speed) || 1)] : null; }
  const built = mv.moves?.[s.do];
  return built?.on !== false && built?.sfx?.length ? [built.sfx, (s.do === "walk" ? 0.55 : Number(built.steps?.[0]?.duration) || 1.2) / (Number(built.speed) || 1)] : null;
}
/** A movement's own sounds over a step, as a drawn character's are timed (start, each time it repeats, end: sceneMoveSfx), without the scene's limit. */
function st3Heard(sfx, t0, t1, cycle, once) {
  const box = { D: 600, moveSfx: [] }, n = once ? 1 : Math.max(1, Math.floor((t1 - t0) / cycle + 1e-6));
  if (typeof sceneMoveSfx === "function") sceneMoveSfx(box, sfx, { start: t0, cycle, iter: n, end: once ? t1 : t0 + n * cycle });
  return box.moveSfx.map((x) => ({ ...x, secs: Math.max(ST3_ONCE_LEAST, st3Round(t1 - x.at)) }));
}
/** A chosen sound over [t0, t1]: one loop with soft ends, or once at the start (cut at the step's end, never shorter than ST3_ONCE_LEAST). */
const st3Chosen = (sound, t0, t1, looped) => [{ audio: sound.audio, at: st3Round(t0), ...(sound.volume != null ? { volume: sound.volume } : {}), secs: st3Round(Math.max(looped ? 0.2 : ST3_ONCE_LEAST, t1 - t0)), ...(looped ? { loop: true } : {}) }];

/**
 * Every sound of a 3D scene, in the scene's seconds: [{audio, at, volume?, secs (how long it plays), loop? (it loops for those seconds, with soft ends), skip? (seconds of
 * the sound already gone: a loop that was playing when the scene began)}], sorted by time. Only when the scene says so (scene3d.sounds) and only sounds of Catalog → Audio.
 * said: the scene's words (for steps that start on a word); marks: the scene's named marks (for those that start on a beat); from: seconds already gone (a background kept from the scene before); D: how long the scene is.
 */
function st3Sounds(scene3d, { said = [], from = 0, D = ST3_MAX.secs, marks = null } = {}) {
  if (!scene3d?.sounds) return [];
  const s = st3Clean(scene3d), known = new Set(((typeof S !== "undefined" ? S.audio : null) || []).map((a) => a.id)), out = [], end = from + D;
  const ev = st3Marks(marks), cue = (x) => st3CueAt(x, said, ev);   // (2026-12-30) on a word or on a beat
  const timed = (list) => list.map((x) => { const at = cue(x); return at == null ? x : { ...x, at }; });
  const put = (x, list) => { for (const one of list) if (known.has(one.audio)) out.push(one); };
  for (const c of s.cast) {
    const image = (typeof S !== "undefined" ? S.images || [] : []).find((x) => x.id === c.image);
    for (const st of st3StepTimes(timed(c.steps), c.x, c.z, ST3_PACES.walk[1])) {
      const t1 = Math.min(st.t1 > st.t0 ? st.t1 : st.t0 + 0.6, end);
      if (st.sound === "none" || st.t0 >= end) continue;
      if (st.sound) { put(st, st3Chosen(st.sound, st.t0, t1, !!ST3_LOOPED[st.do])); continue; }
      const own = ST3_OWN_SOUND.includes(st.do) ? st3OwnSounds(image, st) : null;
      if (own) put(st, st3Heard(own[0], st.t0, t1, Math.max(0.1, own[1]), st.do === "wave" || st.do === "nod"));
    }
  }
  for (const p of s.props || []) for (const st of st3StepTimes(timed(p.steps || []), p.x, p.z, ST3_PACES.walk[1])) {
    if (st.sound && st.sound !== "none" && st.t0 < end) put(st, st3Chosen(st.sound, st.t0, Math.min(st.t1 > st.t0 ? st.t1 : st.t0 + 0.6, end), !!ST3_LOOPED[st.do]));
  }
  for (const e of s.effects || []) {
    if (!e.sound || e.sound === "none") continue;
    const t0 = cue(e) ?? e.start, once = !!(typeof ST3_KINDS !== "undefined" && ST3_KINDS[e.kind]?.once), t1 = Math.min(e.secs > 0 ? t0 + e.secs : end, end);
    if (t0 < end) put(e, st3Chosen(e.sound, t0, once ? Math.max(t1, t0 + ST3_ONCE_LEAST) : t1, !once));
  }
  // in the scene's own time: what came before it (from) is gone; a loop that was already playing goes on from where it was
  return out.map((x) => { const at = x.at - from; if (at >= 0) return { ...x, at: st3Round(at) }; if (!x.loop || at + x.secs <= 0.2) return null; return { ...x, at: 0, secs: st3Round(x.secs + at), skip: st3Round(-at) }; })
    .filter((x) => x && x.at <= D).sort((a, b) => a.at - b.at);
}

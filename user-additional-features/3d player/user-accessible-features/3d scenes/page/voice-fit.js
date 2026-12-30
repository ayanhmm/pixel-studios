// 3D scenes: fitted to a voice (2026-12-26, owner: "stretch steps and shots to the real word times"). sc3Fit takes a scene and the words really said, and gives the shots and steps the lengths that voice asks for:
// what has a word starts on it; what is between two words is stretched or squeezed to fill the time; cuts without a word move to the nearest pause. Pure: the desk and Auto-pilot use it. Names start with sc3.
const SC3_STILL = ["wave", "nod", "turn", "face", "hold", "give", "drop", "look", "point", "shake", "bow", "jump", "sit", "lie", "stand", "show", "hide", "ride", "off", "hop", "tip"];   // gestures keep their length: a slow nod looks wrong
/** New lengths for a list (steps or shots). list: [{secs, at?, together?, kind}] with secs as they really last; end: when the scene ends. → their secs. */
function sc3Stretch(list, end) {
  const secs = list.map((s) => s.secs), starts = list.map((s, i) => i).filter((i) => i === 0 || (list[i].at != null && !list[i].together));
  starts.forEach((a, g) => {
    const b = starts[g + 1] ?? list.length, from = list[a].at ?? 0, till = b < list.length ? list[b].at : end, room = till - from; if (room <= 0.05) return;
    const chain = []; for (let i = a; i < b; i++) if (i === a || !list[i].together) chain.push(i);
    const sum = (l) => l.reduce((n, i) => n + secs[i], 0), still = chain.filter((i) => SC3_STILL.includes(list[i].kind)), walks = chain.filter((i) => list[i].kind === "walk"), rest = chain.filter((i) => !still.includes(i) && !walks.includes(i)), was = new Map(chain.map((i) => [i, secs[i]]));
    const left = room - sum(still);
    if (left < 0.4 * (walks.length + rest.length)) { const k = Math.min(1, room / Math.max(0.01, sum(chain))); chain.forEach((i) => { secs[i] *= k; }); }   // too much to do in that time: everything quicker
    else { const k = left / Math.max(0.01, sum(walks) + sum(rest)); walks.forEach((i) => { secs[i] *= Math.max(0.6, Math.min(1.5, k)); }); const more = left - sum(walks); if (rest.length) { const q = Math.max(0.05, more) / Math.max(0.01, sum(rest)); rest.forEach((i) => { secs[i] *= q; }); } }
    let lead = a; for (let i = a; i < b; i++) { if (i === a || !list[i].together) lead = i; else if (!SC3_STILL.includes(list[i].kind)) secs[i] *= secs[lead] / Math.max(0.01, was.get(lead)); }   // done at the same time: as much longer or shorter as what it goes with
  });
  return secs.map((s) => st3Round(Math.max(0, s)));
}
/** Where a voice takes a breath: the start of each word after a full stop, a comma or a gap. */
const sc3Pauses = (said) => said.filter((w, i) => i && (w.start - said[i - 1].end > 0.22 || /[.!?,;:।…]["”’)]?$/.test(said[i - 1].word))).map((w) => w.start);
/** A scene fitted. stage: built from this scene with these words; said: [{word, start, end}]; length: how long the video's scene is; marks: its named marks (on a beat).
 *  → {scene, missing (cue words this voice never says), lost (beats these scenes don't have)}. */
function sc3Fit(scene, stage, said, length, marks = null) {
  const s = st3Clean(JSON.parse(JSON.stringify(scene))), end = Math.min(ST3_MAX.secs, Math.max(0.5, length)), ev = st3Marks(marks), at = (x) => st3CueAt(x, said, ev), cued = [...s.cast.flatMap((c) => c.steps), ...(s.props || []).flatMap((p) => p.steps || []), ...(s.effects || []), ...s.shots];
  const missing = [...new Set(cued.filter((x) => x.word && at(x) == null).map((x) => x.word))], lost = [...new Set(cued.filter((x) => x.beat && at(x) == null).map((x) => x.beat))];
  for (const c of s.cast) { const now = stage.plans.get(c.id)?.steps || [], secs = sc3Stretch(c.steps.map((x, i) => ({ kind: x.do, together: x.together, at: at(x), secs: x.do === "walk" && !x.secs && now[i] ? sc3Walks(stage, c.id, i) : x.secs })), end);
    c.steps.forEach((x, i) => { if (x.do !== "face") x.secs = x.do === "walk" ? Math.max(0.3, secs[i]) : Math.max(0.1, secs[i]); }); }
  for (const p of (s.props || []).filter((x) => x.steps)) { const now = stage.movers?.get(p.id)?.steps || [], secs = sc3Stretch(p.steps.map((x, i) => ({ kind: x.do, together: x.together, at: at(x), secs: x.secs || (now[i] ? now[i].t1 - now[i].t0 : 1) })), end); p.steps.forEach((x, i) => { x.secs = Math.max(0.1, secs[i]); }); }
  const long = Math.max(0.1, stage.seconds || end); for (const e of s.effects || []) if (at(e) == null) e.start = st3Round(e.start * Math.min(4, end / long));   // (an effect without a word keeps its place in the scene)
  const secs = sc3Stretch(s.shots.map((x) => ({ kind: "shot", at: at(x), secs: x.secs })), end), breath = sc3Pauses(said); let t = 0;
  s.shots.forEach((x, i) => { if (at(x) != null) t = at(x); const next = s.shots[i + 1], cut = t + secs[i];
    if (next && at(next) == null) { const b = breath.filter((p) => Math.abs(p - cut) < 0.8 && p - t > 0.6 && t + secs[i] + secs[i + 1] - p > 0.6).sort((p, q) => Math.abs(p - cut) - Math.abs(q - cut))[0]; if (b != null) { secs[i + 1] += cut - b; secs[i] = b - t; } }
    x.secs = st3Round(Math.max(0.3, secs[i])); t += x.secs; });
  return { scene: s, missing, lost };
}
/** How long a walk takes at its own pace (a walk cut short by a word lasts less than that). */
const sc3Walks = (stage, id, i) => stage.plans.get(id).walks.find((w) => w.i === i)?.walk.secs || 1;
/** The voice a scene of a video plays through, and for how long: that scene, and those after it that keep its background. r: the whole video; c: its scene.
 *  (2026-12-30) Also their named marks, merged by name in these seconds (a step can start on a beat), and the video's music over that time, from where it
 *  is then (a song the video is cut to plays along). → {said, voices: [{url, at, skip?}], length, marks?}. */
function sc3VoiceOf(r, c) {
  const said = [], voices = [], marks = {}; let at = 0, x = c;
  for (let n = 0; x && (x === c || x.bg?.same) && n < 60; x = r.clips[r.clips.indexOf(x) + 1], n++) {
    (x.voice?.words || []).forEach((w) => said.push({ ...w, start: w.start + 0.15 + at, end: w.end + 0.15 + at })); if (x.voice?.file) voices.push({ url: `/user-data/${x.voice.file.split("/").map(encodeURIComponent).join("/")}`, at: at + 0.15 });
    for (const [name, m] of Object.entries(x.time_marks || {})) { const o = (marks[name] ||= { label: m?.label || name, times: [] }); (Array.isArray(m?.times) ? m.times : []).map(Number).filter(Number.isFinite).forEach((t) => { if (o.times.length < 400) o.times.push(st3Round(t + at)); }); }
    at += sceneSecs(x); }
  return { said, voices: [...voices, ...sc3MusicOf(r, c, at)], length: st3Round(at), ...(Object.keys(marks).length ? { marks } : {}) };
}
/** The video's music tracks heard from scene c on, for `long` seconds, in those seconds: [{url, at, skip}] (skip: seconds into the music). */
function sc3MusicOf(r, c, long) {
  const before = r.clips.slice(0, Math.max(0, r.clips.indexOf(c))).filter((x) => !x.edit?.skip).reduce((t, x) => t + sceneSecs(x), 0), out = [];
  for (const t of Array.isArray(r.audio?.tracks) ? r.audio.tracks : []) {
    const a = (S.audio || []).find((y) => y.id === t.id); if (!a || ["voice", "effect"].includes(a.kind) || t.voice) continue;
    const start = (Number(t.start) || 0) - before, end = Number(t.end) > 0 ? Number(t.end) - before : Infinity; if (end <= 0 || start >= long) continue;
    out.push({ url: audUrl(a), at: st3Round(Math.max(0, start)), skip: st3Round((Number(t.offset) || 0) + Math.max(0, -start)) });
  }
  return out;
}
/** (2026-12-30) Steps that start on a beat but come before the step ahead of them is done: [{who, i, text}] ("This walk needs 3 s, but the beat comes after 2 s."). stage: built with the marks. */
function sc3BeatWarnings(stage, scene, marks) {
  const ev = st3Marks(marks), out = [];
  for (const c of scene.cast) { const plan = stage?.plans?.get(c.id)?.steps || [];
    c.steps.forEach((x, i) => { const t = x.beat ? ev[x.beat] : null, j = i - 1, was = c.steps[j], p = plan[j]; if (!Number.isFinite(t) || !was || x.together || !p) return;
      const need = was.do === "walk" && !was.secs ? sc3Walks(stage, c.id, j) : was.secs || 0, room = t - p.t0;
      if (need - room > 0.05 && room >= 0) out.push({ who: c.id, i: j, text: `This ${was.do === "walk" ? "walk" : "step"} needs ${sc3Secs(need)}, but the beat comes after ${sc3Secs(room)}.` }); }); }
  return out;
}

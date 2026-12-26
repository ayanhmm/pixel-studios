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
/** A scene fitted. stage: built from this scene with these words; said: [{word, start, end}]; length: how long the video's scene is. → {scene, missing (cue words this voice never says)}. */
function sc3Fit(scene, stage, said, length) {
  const s = st3Clean(JSON.parse(JSON.stringify(scene))), end = Math.min(ST3_MAX.secs, Math.max(0.5, length)), at = (x) => (x.word ? st3Said(said, x.word) : null), missing = [...new Set([...s.cast.flatMap((c) => c.steps), ...(s.props || []).flatMap((p) => p.steps || []), ...(s.effects || []), ...s.shots].filter((x) => x.word && at(x) == null).map((x) => x.word))];
  for (const c of s.cast) { const now = stage.plans.get(c.id)?.steps || [], secs = sc3Stretch(c.steps.map((x, i) => ({ kind: x.do, together: x.together, at: at(x), secs: x.do === "walk" && !x.secs && now[i] ? sc3Walks(stage, c.id, i) : x.secs })), end);
    c.steps.forEach((x, i) => { if (x.do !== "face") x.secs = x.do === "walk" ? Math.max(0.3, secs[i]) : Math.max(0.1, secs[i]); }); }
  for (const p of (s.props || []).filter((x) => x.steps)) { const now = stage.movers?.get(p.id)?.steps || [], secs = sc3Stretch(p.steps.map((x, i) => ({ kind: x.do, together: x.together, at: at(x), secs: x.secs || (now[i] ? now[i].t1 - now[i].t0 : 1) })), end); p.steps.forEach((x, i) => { x.secs = Math.max(0.1, secs[i]); }); }
  const long = Math.max(0.1, stage.seconds || end); for (const e of s.effects || []) if (at(e) == null) e.start = st3Round(e.start * Math.min(4, end / long));   // (an effect without a word keeps its place in the scene)
  const secs = sc3Stretch(s.shots.map((x) => ({ kind: "shot", at: at(x), secs: x.secs })), end), breath = sc3Pauses(said); let t = 0;
  s.shots.forEach((x, i) => { if (at(x) != null) t = at(x); const next = s.shots[i + 1], cut = t + secs[i];
    if (next && at(next) == null) { const b = breath.filter((p) => Math.abs(p - cut) < 0.8 && p - t > 0.6 && t + secs[i] + secs[i + 1] - p > 0.6).sort((p, q) => Math.abs(p - cut) - Math.abs(q - cut))[0]; if (b != null) { secs[i + 1] += cut - b; secs[i] = b - t; } }
    x.secs = st3Round(Math.max(0.3, secs[i])); t += x.secs; });
  return { scene: s, missing };
}
/** How long a walk takes at its own pace (a walk cut short by a word lasts less than that). */
const sc3Walks = (stage, id, i) => stage.plans.get(id).walks.find((w) => w.i === i)?.walk.secs || 1;
/** The voice a scene of a video plays through, and for how long: that scene, and those after it that keep its background. r: the whole video; c: its scene. → {said, voices: [{url, at}], length}. */
function sc3VoiceOf(r, c) {
  const said = [], voices = []; let at = 0, x = c;
  for (let n = 0; x && (x === c || x.bg?.same) && n < 60; x = r.clips[r.clips.indexOf(x) + 1], n++) {
    (x.voice?.words || []).forEach((w) => said.push({ ...w, start: w.start + 0.15 + at, end: w.end + 0.15 + at })); if (x.voice?.file) voices.push({ url: `/user-data/${x.voice.file.split("/").map(encodeURIComponent).join("/")}`, at: at + 0.15 }); at += sceneSecs(x); }
  return { said, voices, length: st3Round(at) };
}

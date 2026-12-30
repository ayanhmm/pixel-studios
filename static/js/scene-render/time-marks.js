// ------------------------------------------------------------ Named marks on a scene (2026-12-30)
// A scene may keep lists of times of its own under a neutral name: clip.time_marks = {<name>: {label, times: [s, …]}}
// (name: a-z, 0-9 and "-", up to 24; at most 8 lists of 400 times, each 0–600 s from the scene's start). Any add-on may
// write them (Audio bridge writes a song's beats); they are saved with the video as plain times, so the video plays and
// compiles the same without the add-on that wrote them. Each time is a moment like a word: mark:<name>:<n> (from 0),
// mark:<name>:first and mark:<name>:last. A moment the scene doesn't have gives the item its usual seconds, as a
// missing word does, and the video's Alerts name it (sceneMissingMarks).
const TIME_MARK_NAME = /^[a-z][a-z0-9-]{0,23}$/, TIME_MARK_MOMENT = /^mark:([a-z][a-z0-9-]{0,23}):(first|last|\d{1,3})$/;
// the times of a scene's marks as moments: {"mark:strong:0": 1.2, …}; anything that isn't a plain time is left out
function timeMarkEvents(marks) {
  const ev = {};
  if (!marks || typeof marks !== "object" || Array.isArray(marks)) return ev;
  for (const [name, m] of Object.entries(marks)) {
    if (!TIME_MARK_NAME.test(name)) continue;
    const ts = (Array.isArray(m?.times) ? m.times : []).map(Number).filter((t) => Number.isFinite(t) && t >= 0).slice(0, 400);
    if (!ts.length) continue;
    ts.forEach((t, n) => { ev[`mark:${name}:${n}`] = t; });
    ev[`mark:${name}:first`] = ts[0]; ev[`mark:${name}:last`] = ts.at(-1);
  }
  return ev;
}
// (2026-12-30) groups of moments add-ons offer to every menu of moments (sound effects, actions, coming in, going out,
// moving across, camera, smart overlays): ADDONS[id].momentGroups(marks) → [[group label, [[when, label], …]], …].
// marks: the scene's time_marks ({} when it has none), or null in a template (no scene, so only general choices).
// Only mark: moments are taken, so an add-on can't offer what the studio can't time.
function markMomentGroups(marks) {
  const asked = typeof sceneAddOnsAsk === "function" ? sceneAddOnsAsk((a) => a.momentGroups?.(marks ?? null)) : [];
  return asked.filter(Array.isArray).flatMap((gs) => gs.filter((g) => Array.isArray(g) && typeof g[0] === "string" && Array.isArray(g[1]))
    .map(([label, xs]) => [label.slice(0, 60), xs.filter((x) => Array.isArray(x) && TIME_MARK_MOMENT.test(String(x[0]))).map(([w, l]) => [String(w), String(l || w).slice(0, 80)])])
    .filter(([, xs]) => xs.length));
}
// The mark: moments a scene's parts use that its marks don't have: [{when, label}] (its sounds, actions, cast moments,
// camera, smart overlays and voice pieces all keep their when as text, so the settings are searched as text)
function sceneMissingMarks(parts, marks) {
  const have = timeMarkEvents(marks), seen = new Set(), out = [];
  const text = JSON.stringify([parts?.settings || {}, parts?.content?.voiceMore || []]);
  for (const m of text.matchAll(/"(mark:[a-z][a-z0-9-]{0,23}:(?:first|last|\d{1,3}))"/g)) {
    const w = m[1];
    if (seen.has(w) || have[w] != null) continue;
    seen.add(w); out.push({ when: w, label: timeMarkLabel(w, marks) });
  }
  return out;
}
// "the 3rd time of Strong beats" (the list's own label when the scene has it, else its name)
function timeMarkLabel(when, marks) {
  const m = TIME_MARK_MOMENT.exec(String(when));
  if (!m) return String(when);
  const list = marks?.[m[1]]?.label || m[1].replace(/-/g, " "), at = m[2] === "first" ? "the first" : m[2] === "last" ? "the last" : `number ${Number(m[2]) + 1}`;
  return `${at} of ${list}`;
}

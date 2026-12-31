// "On a beat" in 2D (2026-12-30): the song's beats as moments in every moment menu of a scene (sounds, actions,
// coming in, going out, moving across, the camera, Smart overlays). The core asks ADDONS[id].momentGroups(marks)
// (static/js/scene-render/time-marks.js) and times the chosen moment itself, so a video plays and compiles the same
// without this add-on. A scene has the marks "beats" and "strong-beats" while its video is cut to a song (strip.js);
// a template (marks null) or a scene without them gets no group. Each moment keeps its "plus … s", before the beat too.
const AB_MOMENT_LIST = 64;   // the menu lists this many beats a scene; later ones stay usable as mark:beats:<n>
function abMomentGroups(marks) {
  if (!marks || typeof marks !== "object") return [];
  const times = (name) => (Array.isArray(marks[name]?.times) ? marks[name].times.map(Number).filter(Number.isFinite) : []);
  const beats = times("beats"), strong = times("strong-beats");
  if (!beats.length) return [];
  const at = (t) => `${Math.round(t * 100) / 100} s`;
  const list = (name, word, ts) => ts.slice(0, AB_MOMENT_LIST).map((t, n) => [`mark:${name}:${n}`, `On ${word} ${n + 1} (at ${at(t)})`]);
  return [["The song's beats", [
    ["mark:beats:first", "On the scene's first beat"], ["mark:beats:last", "On the scene's last beat"],
    ...list("beats", "beat", beats),
    ...(strong.length ? [["mark:strong-beats:first", "On the scene's first strong beat"], ...list("strong-beats", "strong beat", strong)] : []),
  ]]];
}
ADDONS["audio-bridge"].momentGroups = abMomentGroups;

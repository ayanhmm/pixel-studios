// ---- Which characters a movement is made for (2026-12-24, the owner: "movements should only be previewed for what they
// are made for … but don't block the preview, give a warning"). Three kinds of character: 3D, jointed (a drawing with elbows
// or knees) and simple rigged (whole arms and legs). A movement of only a face, head, tail or light suits any drawing with
// those parts, and the studio's own (talk, blink…) suit any at all. Nothing is refused: a preview plays, with the reason shown.
const SUIT_NAMES = { "3d": "3D characters", jointed: "jointed characters (with elbows or knees)", simple: "simple rigged characters (whole arms and legs)", any: "any drawn character" };
const SAMPLE_CHARACTER = { id: "sample", name: "Sample character", rig: ["leg-l", "leg-r", "arm-l", "arm-r", "head", "eyes", "mouth-closed", "mouth-open"], tags: [] };   // template-samples/character-a.svg
const hasJoints = (parts) => parts.some((p) => /^(forearm|shin)-[lr]$/.test(p));
const pictureKind = (x, parts = x.rig || []) => x.model ? "3d" : hasJoints(parts) ? "jointed" : "simple";
function moveKind(m, tags = []) {
  if (m.action) return "any";
  if (moveType(m) === "3d") return "3d";
  const parts = (wayFor(m, tags)?.steps || m.steps || []).map((x) => x.part);
  return hasJoints(parts) || (m.tags || []).includes("jointed") ? "jointed" : parts.some((p) => /^(arm|leg)-[lr]$/.test(p)) ? "simple" : "any";
}
/** Why this movement doesn't suit this picture, in plain words, or "" when it does. */
function moveMisfit(m, x, parts = null) {
  if (!m) return "";
  if (m.loose && (moveType(m) === "3d") === !!x.model) return "";   // the wind, the waves: any of its own type
  const have = parts || (!x.model ? x.rig || [] : addOn("3d-player")?.parts(x) || ((x.model_meta?.joints || []).length ? null : ["whole"])), kind = pictureKind(x, have || []), want = moveKind(m, x.tags || []);
  if (!m.action && want !== kind && !(want === "any" && kind !== "3d")) return `It's made for ${SUIT_NAMES[want]}, and “${x.name}” is ${{ "3d": "a 3D one", jointed: "a jointed one", simple: "a simple rigged one" }[kind]}, so it may look wrong or not move.`;
  if (!have) return "";   // (a 3D one while the 3D player is off: its parts aren't known)
  if (m.action ? moveFits(m, have) : moveFitsAll(m, have, x.tags || [])) return "";
  const steps = wayFor(m, x.tags || [])?.steps || m.steps || [], miss = (m.action ? moveParts(m) : [...new Set(steps.map((s) => s.part))]).filter((p) => !partIn(m.action ? m : { steps }, have, p));
  const named = (p) => ((S.aspects || []).find((a) => a.id === p)?.name || p).toLowerCase().split(", ").reverse().join(" ") + (!m.action && steps.some((s) => s.part === p && s.kind === "show") ? " for that face" : "");
  return miss.length ? `“${x.name}” has no ${miss.map(named).join(", ")}, so ${m.action || miss.length > 1 ? "those parts" : "that part"} of the movement won't show.` : "";
}
/** The pictures a movement can be previewed on: {fits, others}, the made-for ones apart. The sample character is one of them. */
function movePictures(m) {
  const person = (x) => x === SAMPLE_CHARACTER || (x.tags || []).includes("character");   // characters before things
  const all = [SAMPLE_CHARACTER, ...(S.images || []).filter((x) => pictureType(x) && !x.hidden && (!x.model || moveType(m) === "3d" || addOn("3d-player")))], fits = all.filter((x) => !moveMisfit(m, x)).sort((a, b) => person(b) - person(a));
  return { fits, others: all.filter((x) => !fits.includes(x)) };
}
const movePictureOptions = ({ fits, others }, sel) => [["Made for this movement", fits], ["Others (plays, with a warning)", others]].map(([l, xs]) => xs.length ? `<optgroup label="${l}">${xs.map((x) => `<option value="${esc(x.id)}" ${x.id === sel ? "selected" : ""}>${esc(short(x.name, 30))}</option>`).join("")}</optgroup>` : "").join("");
/** Shows (or empties) the warning under a preview. */
function showMisfit(box, why, more = "") { box.innerHTML = why ? `<div class="im-warn-box" role="status">⚠ ${esc(why)}${more}</div>` : ""; }

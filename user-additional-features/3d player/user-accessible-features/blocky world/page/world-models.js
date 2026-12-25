// Blocky world: your own 3D things in a land (2026-12-25, owner: "allow adding custom 3D images as well from the library"). Any 3D model of
// Catalog → Images (one you imported, a character from the 3D player, a prop, a blocky one) can stand in a world: the recipe's `models`.
// A model of the recipe: {image (its id in Catalog), name, x, z, scale, turn, walk}: x blocks to the right of the building's middle, z blocks toward the camera
// (from the path's end), scale 1 = as made, turn 0..3 quarter turns, walk = it walks from the path to the building. At most 8. This file is the list on the
// builder's page and on the 3D viewer: bwModelsHtml draws it, bwModelsWire makes it work. (bwAddCharacter and bwPlaceModels, in world-3d.js, put them in the land.) Names start with bw.
const BW_MODELS_MAX = 8;
/** The 3D models the library has: the images that carry a model file (not hidden). */
const bwLibrary = () => (S.images || []).filter((x) => x.model && !x.hidden);
/** A model entry made safe: every number held to its range, the turn to 0..3. */
function bwModelOf(m = {}) {
  const num = (v, lo, hi, d) => { const n = Number(v); return Number.isFinite(n) ? Math.max(lo, Math.min(hi, n)) : d; };
  return { image: String(m.image || ""), name: String(m.name || "").slice(0, 80), x: num(m.x, -30, 30, 0), z: num(m.z, -12, 12, 0), scale: num(m.scale, 0.1, 8, 1), turn: Math.round(num(m.turn, 0, 3, 0)) % 4, walk: !!m.walk };
}
/** A new entry for a library item, a little to the side of those already there so none stand inside another. */
function bwNewModel(im, have) { const i = have.length; return bwModelOf({ image: im.id, name: im.name, x: ((i % 2 ? 1 : -1) * Math.ceil(i / 2)) * 2.4, z: 0, scale: 1, turn: 0, walk: false }); }
/** The list: what is in the land (each with how big, where, which way, walks or stands, take out) and a menu to add one more. */
function bwModelsHtml(st) {
  const lib = bwLibrary(), rows = (st.models || []).map((m, i) => `<div class="bw-model" data-i="${i}">
      <b class="bw-mname" title="${esc(m.name)}">${esc(m.name || "A 3D thing")}${S.images?.some((x) => x.id === m.image) ? "" : ` <span class="muted">(gone from the library)</span>`}</b>
      <label>Size <input type="number" class="bw-mf" data-f="scale" min="0.1" max="8" step="0.1" value="${m.scale}"></label>
      <label>Right <input type="number" class="bw-mf" data-f="x" min="-30" max="30" step="0.5" value="${m.x}" data-tip="Blocks to the right of the building's middle (minus: left)"></label>
      <label>Forward <input type="number" class="bw-mf" data-f="z" min="-12" max="12" step="0.5" value="${m.z}" data-tip="Blocks toward the camera (minus: toward the building)"></label>
      <label>Faces <select class="bw-mf" data-f="turn">${["the camera", "its right", "away", "its left"].map((n, k) => `<option value="${k}" ${m.turn === k ? "selected" : ""}>${n}</option>`).join("")}</select></label>
      <label class="check" style="margin:0" data-tip="It walks from the path to the building, again and again (a flight records it once)"><input type="checkbox" class="bw-mf" data-f="walk" ${m.walk ? "checked" : ""}> Walks to the building</label>
      <button type="button" class="ghost small bw-mdel" aria-label="Take ${esc(m.name)} out">✕</button></div>`).join("");
  return `${rows || `<div class="muted" style="font-size:12px">Nothing of yours in this land yet.</div>`}
    <div class="row" style="gap:8px;margin-top:6px;align-items:end"><label style="margin:0">Add from your library <select class="bw-madd" aria-label="Add a 3D thing from the library"><option value="">Choose a 3D model…</option>${lib.map((x) => `<option value="${esc(x.id)}">${esc(x.name)}</option>`).join("")}</select></label></div>
    ${lib.length ? "" : `<div class="muted" style="font-size:12px;margin-top:4px">No 3D models in the library yet: import one (Workshop → Basic art → Overview → Import a 3D model) or build a character (Basic characters, Blocky characters).</div>`}`;
}
/** Make the list work. box: the element that holds it; st: the recipe (its models change); changed(): called after any change (draw again); redraw(): the list again (an entry added or taken out). */
function bwModelsWire(box, st, changed) {
  const draw = () => { box.innerHTML = bwModelsHtml(st); bwModelsWire(box, st, changed); };
  $(".bw-madd", box)?.addEventListener("change", (e) => {
    const im = bwLibrary().find((x) => x.id === e.target.value); if (!im) return;
    if ((st.models ||= []).length >= BW_MODELS_MAX) { toast(`Up to ${BW_MODELS_MAX} 3D things in a land.`); e.target.value = ""; return; }
    st.models.push(bwNewModel(im, st.models)); draw(); changed(true);
  });
  $$(".bw-mdel", box).forEach((b) => b.onclick = () => { st.models.splice(+b.closest(".bw-model").dataset.i, 1); draw(); changed(true); });
  $$(".bw-mf", box).forEach((el) => el.onchange = () => {
    const m = st.models[+el.closest(".bw-model").dataset.i], f = el.dataset.f;
    st.models[+el.closest(".bw-model").dataset.i] = bwModelOf({ ...m, [f]: el.type === "checkbox" ? el.checked : el.value });
    if (el.type !== "checkbox" && el.tagName !== "SELECT") el.value = st.models[+el.closest(".bw-model").dataset.i][f];
    changed(false);
  });
}

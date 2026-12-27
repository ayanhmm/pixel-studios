// 3D worlds: your own 3D things in a land (2026-12-25, owner: "allow adding custom 3D images as well from the library"). Any 3D model of
// Library → Images (one you imported, a character from the 3D player, a prop, a blocky one) can stand in a world: the recipe's `models`.
// A model of the recipe: {image (its id in Catalog), name, x, z, up, scale, turn, tilt, roll, walk}: x blocks to the right of the building's middle, z blocks toward the camera
// (from the path's end), up = blocks above the ground (kept only when it is), scale 1 = as made, turn 0..4 quarter turns (1 = 90 degrees; parts of one too since 2026-12-27), tilt and roll = degrees tipped towards the front and leaned to the right (kept only when set), walk = it walks from the path to the building. At most 8. This file is the list on the
// builder's page and on the 3D viewer: wdModelsHtml draws it, wdModelsWire makes it work. (wdAddCharacter and wdPlaceModels, in world-3d.js, put them in the land.) Names start with wd.
const WD_MODELS_MAX = 8;
/** The 3D models the library has: the images that carry a model file (not hidden). */
const wdLibrary = () => (S.images || []).filter((x) => x.model && !x.hidden);
/** A model entry made safe: every number held to its range, the turn to 0..4 (a whole round is 0 again). */
function wdModelOf(m = {}) {
  const num = (v, lo, hi, d) => { const n = Number(v); return Number.isFinite(n) ? Math.max(lo, Math.min(hi, n)) : d; };
  const up = num(m.up, 0, 20, 0); const tilt = num(m.tilt, -90, 90, 0), roll = num(m.roll, -180, 180, 0), turn = Math.round((((num(m.turn, -4, 4, 0) % 4) + 4) % 4) * 1e4) / 1e4; return { ...(up ? { up } : {}), ...(tilt ? { tilt } : {}), ...(roll ? { roll } : {}), image: String(m.image || ""), name: String(m.name || "").slice(0, 80), x: num(m.x, -30, 30, 0), z: num(m.z, -12, 12, 0), scale: num(m.scale, 0.1, 8, 1), turn, walk: !!m.walk, ...(["paper", "card", "felt"].includes(m.made) ? { made: m.made } : {}) };   // (made: 2026-12-27, world-surface.js)
}
/** A model's turn as degrees, -179 to 180. */
const wdDegrees = (turn) => { const d = Math.round((Number(turn) || 0) * 90); return d > 180 ? d - 360 : d; };
/** A new entry for a library item, a little to the side of those already there so none stand inside another. */
function wdNewModel(im, have) { const i = have.length; return wdModelOf({ image: im.id, name: im.name, x: ((i % 2 ? 1 : -1) * Math.ceil(i / 2)) * 2.4, z: 0, scale: 1, turn: 0, walk: false }); }
/** The list: what is in the land (each with how big, where, which way, walks or stands, take out) and a menu to add one more. */
function wdModelsHtml(st) {
  const lib = wdLibrary(), rows = (st.models || []).map((m, i) => `<div class="wd-model" data-i="${i}">
      <b class="wd-mname" title="${esc(m.name)}">${esc(m.name || "A 3D thing")}${S.images?.some((x) => x.id === m.image) ? "" : ` <span class="muted">(gone from the library)</span>`}</b>
      <label>Size <input type="number" class="wd-mf" data-f="scale" min="0.1" max="8" step="0.1" value="${m.scale}"></label>
      <label>Right <input type="number" class="wd-mf" data-f="x" min="-30" max="30" step="0.5" value="${m.x}" data-tip="Blocks to the right of the building's middle (minus: left)"></label>
      <label>Forward <input type="number" class="wd-mf" data-f="z" min="-12" max="12" step="0.5" value="${m.z}" data-tip="Blocks toward the camera (minus: toward the building)"></label>
      <label>Up <input type="number" class="wd-mf" data-f="up" min="0" max="20" step="0.5" value="${m.up || 0}" data-tip="Blocks above the ground: words over a roof"></label>
      <label>Horizontal <input type="number" class="wd-mf" data-f="turn" min="-180" max="180" step="15" value="${wdDegrees(m.turn)}" data-tip="Turned round, in degrees: 0 faces the camera, 90 its right, 180 away, -90 its left"></label>
      <label>Vertical <input type="number" class="wd-mf" data-f="tilt" min="-90" max="90" step="5" value="${m.tilt || 0}" data-tip="Tipped towards the front, in degrees (minus: back): 90 lies flat"></label>
      <label>Lean <input type="number" class="wd-mf" data-f="roll" min="-180" max="180" step="5" value="${m.roll || 0}" data-tip="Leaned over to its side, in degrees"></label>
      <label class="check" style="margin:0" data-tip="It walks from the path to the building, again and again (a flight records it once)"><input type="checkbox" role="switch" class="wd-mf" data-f="walk" ${m.walk ? "checked" : ""}> Walks to the building</label>
      <button type="button" class="ghost small wd-mdel" aria-label="Take ${esc(m.name)} out">✕</button></div>`).join("");
  return `${rows || `<div class="muted" style="font-size:var(--size-small)">Nothing of yours in this land yet.</div>`}
    <div class="row" style="gap:8px;margin-top:6px;align-items:end"><label style="margin:0">Add from your library <select class="wd-madd" aria-label="Add a 3D thing from the library"><option value="">Choose a 3D model…</option>${optionList(lib)}</select></label></div>
    <div class="wd-words"></div>
    ${lib.length ? "" : `<div class="muted" style="font-size:var(--size-small);margin-top:4px">No 3D models in the library yet: import one (Workshop → Basic art → Overview → Import a 3D model) or build a character (Basic characters, Blocky characters).</div>`}`;
}
/** Make the list work. box: the element that holds it; st: the recipe (its models change); changed(): called after any change (draw again); redraw(): the list again (an entry added or taken out). */
function wdModelsWire(box, st, changed) {
  const draw = () => { box.innerHTML = wdModelsHtml(st); wdModelsWire(box, st, changed); };
  const full = () => (st.models ||= []).length >= WD_MODELS_MAX && (toast(`Up to ${WD_MODELS_MAX} 3D things in a land.`), true), add = (im) => { if (full()) return; st.models.push(wdNewModel(im, st.models)); draw(); changed(true); };
  $(".wd-madd", box)?.addEventListener("change", (e) => { const im = wdLibrary().find((x) => x.id === e.target.value); if (im) { add(im); e.target.value = ""; } });
  addOn("3d-words")?.writer($(".wd-words", box), add, { size: 1.5, full });   // (words made in a 3D font stand in the land like any other thing)
  $$(".wd-mdel", box).forEach((b) => b.onclick = () => { st.models.splice(+b.closest(".wd-model").dataset.i, 1); draw(); changed(true); });
  $$(".wd-mf", box).forEach((el) => el.onchange = () => {
    const m = st.models[+el.closest(".wd-model").dataset.i], f = el.dataset.f;
    st.models[+el.closest(".wd-model").dataset.i] = wdModelOf({ ...m, [f]: el.type === "checkbox" ? el.checked : f === "turn" ? Math.max(-180, Math.min(180, Number(el.value) || 0)) / 90 : el.value });
    const now = st.models[+el.closest(".wd-model").dataset.i][f]; if (el.type !== "checkbox") el.value = f === "turn" ? wdDegrees(now) : now ?? 0;
    changed(false);
  });
}

// 3D characters: the builder's Ornaments tab (2026-12-11). Any saved 3D prop can be put on the character: on the head, face,
// neck, chest, back, waist, a wrist, a hand or an ankle. The server's converter (tools/body_ornaments.py) hangs it on that bone, so
// it moves with the body in every video. Moving a slider moves it in the preview at once; adding one or changing where it is makes
// the body again (the converter measures that spot). Names start with c3o.

const C3O_POINTS = [["head", "Head"], ["face", "Face"], ["neck", "Neck"], ["chest", "Chest"], ["back", "Back"], ["waist", "Waist"], ["wrist", "Wrist"], ["hand", "Hand"], ["ankle", "Ankle"]];
const C3O_SIDED = ["wrist", "hand", "ankle"];
const C3O_SLIDERS = [["x", "Left / right", -30, 30, 0.5], ["y", "Down / up", -30, 30, 0.5], ["z", "Back / front", -30, 30, 0.5], ["size", "Size", 0.2, 4, 0.05],
  ["rx", "Tip forward / back", -180, 180, 5], ["ry", "Turn round", -180, 180, 5], ["rz", "Tip sideways", -180, 180, 5]];
const C3O_MOST = 12;

/** The saved 3D props: models with no skeleton (a character can't be worn). */
const c3oProps = () => (S.images || []).filter((x) => x.model && !x.character_spec && x.model_meta?.bones === 0);
const c3oSpot = (at, side) => (C3O_SIDED.includes(at) ? `${at}-${side === "l" ? "l" : "r"}` : at);
const c3oWhere = (o) => { const label = C3O_POINTS.find(([k]) => k === o.at)?.[1] || o.at; return C3O_SIDED.includes(o.at) ? `${o.side === "l" ? "Left" : "Right"} ${label.toLowerCase()}` : label; };

/** Where a prop starts at a spot: as it last sat there on any character; on the other side's spot, mirrored; else untouched. */
function c3oStart(places, prop, at, side) {
  const plain = { x: 0, y: 0, z: 0, rx: 0, ry: 0, rz: 0, size: 1 }, spots = places?.[prop]?.spots || {};
  if (spots[c3oSpot(at, side)]) return { ...plain, ...spots[c3oSpot(at, side)] };
  const other = C3O_SIDED.includes(at) && spots[c3oSpot(at, side === "l" ? "r" : "l")];
  return other ? { ...plain, ...other, x: -other.x || 0, ry: -other.ry || 0, rz: -other.rz || 0 } : plain;
}

/** A new ornament for a prop: where it last sat, or on the head. */
function c3oNew(places, image) {
  const [at, side = "r"] = String(places?.[image.id]?.last || "head").split("-");
  return { prop: image.id, name: String(image.name || "Prop").replace(/[<>"&`]/g, "").slice(0, 80), at, side, ...c3oStart(places, image.id, at, side) };
}

/** Moves the ornaments of the model on show to what the spec says now (the same sums as body_ornaments.py). */
function c3oApply(stage, spec) {
  const THREE = stage.info.THREE, rad = Math.PI / 180;
  stage.root.traverse((node) => {
    const base = node.userData?.psOrnament, o = base && spec.ornaments?.[base.i];
    if (!o) return;
    const back = new THREE.Quaternion().fromArray(base.back);
    node.position.fromArray(base.p).add(new THREE.Vector3(o.x || 0, o.y || 0, o.z || 0).multiplyScalar(base.h / 100).applyQuaternion(back));
    node.quaternion.copy(back).multiply(new THREE.Quaternion().setFromEuler(new THREE.Euler((o.rx || 0) * rad, (o.ry || 0) * rad, (o.rz || 0) * rad, "XYZ")))
      .multiply(new THREE.Quaternion().fromArray(base.turn));
    node.scale.setScalar(base.fit * (o.size ?? 1));
  });
}

/** The tab. state: {places, open (a Set of the ones unfolded), picking}. */
function c3oHtml(spec, state) {
  const list = spec.ornaments || [], props = c3oProps();
  const thumb = (x) => `<img src="/${esc(x.url)}" alt="">`;
  const picker = !state.picking ? "" : props.length
    ? `<div class="c3o-picker">${props.map((x) => `<button type="button" class="ghost c3o-prop" data-id="${esc(x.id)}">${thumb(x)}<span>${esc(x.name)}</span></button>`).join("")}</div>`
    : `<div class="muted" style="margin-top:8px">No 3D props yet. Make one in Catalog → Images → Add images → Make a 3D model.</div>`;
  const item = (o, i) => {
    const image = (S.images || []).find((x) => x.id === o.prop && x.model);
    const slider = ([k, label, lo, hi, step]) => { const v = o[k] ?? (k === "size" ? 1 : 0); return `<div class="c3-sl"><label>${label}</label><input type="range" data-o="${k}" aria-label="${label}" min="${lo}" max="${hi}" step="${step}" value="${v}"><output>${+(+v).toFixed(2)}</output></div>`; };
    return `<details class="c3o-item" data-i="${i}" ${state.open.has(o) ? "open" : ""}><summary>${image ? thumb(image) : ""}<b>${esc(o.name || "Prop")}</b><span class="muted">${esc(c3oWhere(o))}${image ? "" : " · its prop was deleted"}</span></summary>
      ${image ? "" : `<div class="muted" style="font-size:12px;margin:4px 0">The character is saved without it. Restore the prop from Recently deleted, or remove this.</div>`}
      <div class="c3-picks" style="margin:6px 0">
        <label class="c3-pick"><span>Where</span><select class="c3o-at">${C3O_POINTS.map(([k, l]) => `<option value="${k}" ${o.at === k ? "selected" : ""}>${l}</option>`).join("")}</select></label>
        ${C3O_SIDED.includes(o.at) ? `<label class="c3-pick"><span>Which side</span><select class="c3o-side"><option value="l" ${o.side === "l" ? "selected" : ""}>Left of the screen</option><option value="r" ${o.side !== "l" ? "selected" : ""}>Right of the screen</option></select></label>` : ""}
      </div>
      ${C3O_SLIDERS.map(slider).join("")}
      <div class="row" style="gap:6px;margin:6px 0"><button type="button" class="ghost small c3o-reset">Back to the usual place</button><button type="button" class="ghost small c3o-remove">Remove</button></div></details>`;
  };
  return `<div class="muted" style="font-size:12px;margin-bottom:8px">Put your saved 3D props on this character. They move with the body in every video. If you change a prop later, open the character and save it again.</div>
    <button type="button" class="small c3o-add" aria-expanded="${!!state.picking}">＋ Add ornament</button>${picker}
    <div class="c3o-list">${list.map(item).join("") || `<div class="muted" style="margin-top:10px">Nothing worn yet.</div>`}</div>`;
}

/** env: {spec, state, redraw(), rebuild() (make the body again), move() (show a slider's change at once)}. */
function c3oWire(root, env) {
  const { spec, state } = env;
  $(".c3o-add", root).onclick = () => {
    if ((spec.ornaments || []).length >= C3O_MOST) { toast(`A character wears at most ${C3O_MOST} ornaments.`); return; }
    state.picking = !state.picking; env.redraw();
  };
  $$(".c3o-prop", root).forEach((b) => b.onclick = () => {
    const image = c3oProps().find((x) => x.id === b.dataset.id);
    if (!image) return;
    const o = c3oNew(state.places, image);
    (spec.ornaments ||= []).push(o);
    state.picking = false; state.open.clear(); state.open.add(o);
    env.redraw(); env.rebuild();
  });
  $$(".c3o-item", root).forEach((box) => {
    const o = spec.ornaments[+box.dataset.i];
    box.ontoggle = () => state.open[box.open ? "add" : "delete"](o);
    const moved = (at, side) => { Object.assign(o, { at, side }, c3oStart(state.places, o.prop, at, side)); env.redraw(); env.rebuild(); };
    $(".c3o-at", box).onchange = (e) => moved(e.target.value, o.side || "r");
    $(".c3o-side", box) && ($(".c3o-side", box).onchange = (e) => moved(o.at, e.target.value));
    $$("input[data-o]", box).forEach((i) => i.oninput = () => { o[i.dataset.o] = +i.value; i.nextElementSibling.textContent = +(+i.value).toFixed(2); env.move(); });
    $(".c3o-reset", box).onclick = () => { Object.assign(o, c3oStart(null, o.prop, o.at, o.side)); env.redraw(); env.move(); };
    $(".c3o-remove", box).onclick = () => { spec.ornaments.splice(+box.dataset.i, 1); state.open.delete(o); env.redraw(); env.rebuild(); };
  });
}

// Pictures on a 3D thing (2026-12-26): what you see. poListHtml/poListWire are the list every maker shows (which picture, where, how big); poDesk is the list with the thing itself beside
// it, where a click says where the picture goes. The blocky characters use the same list with the places of their own body (blocky-decals.js). Names start with po.
//
// opts: {most, title, about, key (the field that says where: "side"), spots: [[id, label]], sliders: [[field, label, min, max, usual, tip, step]], checks: [[field, label, tip, usual]],
// add(source, name, image) → a new entry (source: a File or an address; image: the library's picture, when it is one), place(i) (offer "Click where it goes"), missed: [numbers with nothing under them]}

const PO_SLIDERS = (size = "How big, as a share of the thing seen from that side") => [["size", "Size", 2, 150, 25, size, 1], ["x", "Left ↔ right", -50, 50, 0, "Move it sideways", 0.5], ["y", "Up ↕ down", -50, 50, 0, "Move it up or down", 0.5], ["turn", "Turn", -180, 180, 0, "Turn it round", 5]];
/** The list for anything but a blocky body. more: what differs (most, about, add, place, missed). */
const poOpts = (more) => ({ most: PO_MOST, title: "Pictures on it", about: "Put a picture of your own on it: a logo, a sign, a pattern, a poster. It is pressed onto the surface and stays there in every video.", key: "side", spots: Object.entries(PO_SIDES), sliders: PO_SLIDERS(), checks: [["flip", "Flip", "Mirror the picture"]],
  add: async (source) => poClean({ ...(await poPicture(source)), side: "front" }), ...more });
function poListHtml(list, o) {
  const full = list.length >= o.most, mine = (S.images || []).filter((x) => x.url && !x.model && !x.hidden && !(x.tags || []).includes("background")).slice(0, 48), pic = (d) => d.src || (poImageUrl(d.image) && `/${poImageUrl(d.image)}`) || "";
  const slider = (d, i, [f, label, lo, hi, usual, tip, step = 1]) => `<label class="po-sl" data-tip="${esc(tip)}">${label} <input type="range" class="po-r" data-i="${i}" data-f="${f}" min="${lo}" max="${hi}" step="${step}" value="${d[f] ?? usual}"></label>`;
  const row = (d, i) => `<div class="po-item ${o.missed?.includes(i) ? "miss" : ""}" data-i="${i}"><img class="po-thumb" alt="" src="${esc(pic(d))}"><div class="po-body">
      <div class="row" style="gap:8px;flex-wrap:wrap"><select class="po-spot" data-i="${i}" aria-label="Where it is">${o.spots.map(([id, l]) => `<option value="${esc(id)}" ${d[o.key] === id ? "selected" : ""}>${esc(l)}</option>`).join("")}</select>
        ${o.place ? `<button type="button" class="ghost small po-place" data-i="${i}" aria-pressed="false" data-tip="Then click the spot on the picture beside this">Click where it goes</button>` : ""}<button type="button" class="ghost small po-del" data-i="${i}" aria-label="Remove this picture" data-tip="Take this picture off">✕</button></div>
      <div class="po-gone" ${o.missed?.includes(i) ? "" : "hidden"}>Nothing is there: move it, or pick another side.</div>
      <div class="po-sliders">${o.sliders.map((s) => slider(d, i, s)).join("")}</div>
      <div class="row" style="gap:12px;flex-wrap:wrap">${o.checks.map(([f, label, tip, usual = false]) => `<label class="check" style="margin:0" ${tip ? `data-tip="${esc(tip)}"` : ""}><input type="checkbox" class="po-c" data-i="${i}" data-f="${f}" ${d[f] ?? usual ? "checked" : ""}> ${label}</label>`).join("")}</div></div></div>`;
  return `<h4>${o.title}</h4><div class="muted" style="font-size:var(--size-small)">${o.about} Use only pictures you made or are allowed to use.</div>
    <div class="po-list">${list.map(row).join("") || `<div class="muted" style="margin:6px 0">No pictures yet.</div>`}</div>
    <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><button type="button" class="ghost small po-pick" ${full ? "disabled" : ""}>Add a picture from a file</button><input type="file" class="po-file" accept="image/*" hidden><span class="muted" style="font-size:var(--size-small)">${list.length} of ${o.most}</span></div>
    ${mine.length ? `<details class="po-lib"><summary>Or one of your pictures in Library → Images</summary><div class="po-grid">${mine.map((x) => `<button type="button" class="po-go" data-id="${esc(x.id)}" data-tip="${esc(x.name)}" ${full ? "disabled" : ""}><img alt="${esc(x.name)}" loading="lazy" src="/${esc(x.url)}"></button>`).join("")}</div></details>` : ""}`;
}
/** Make the list work. again(): draw it again (one added or taken off); changed(): the thing needs making again. */
function poListWire(r, list, o, again, changed) {
  const add = async (source, name, image) => {
    if (list.length >= o.most) { toast(`Up to ${o.most} pictures on one thing.`); return; }
    try { list.push({ ...(await o.add(source, name, image)), ...(name ? { name: String(name).replace(/[<>`"&]/g, "").slice(0, 60) } : {}) }); again(); changed(); } catch (e) { showError(String(e.message || e)); }
  };
  const on = (c, ev, f) => $$(c, r).forEach((el) => { el[ev] = (e) => f(el, e); });
  on(".po-pick", "onclick", () => $(".po-file", r).click());
  on(".po-file", "onchange", (el) => { const f = el.files[0]; el.value = ""; if (f) add(f, f.name.replace(/\.[^.]*$/, "")); });
  on(".po-go", "onclick", (b) => { const im = (S.images || []).find((x) => x.id === b.dataset.id); if (im) add(`/${im.url}`, im.name, im); });
  on(".po-del", "onclick", (b) => { list.splice(+b.dataset.i, 1); again(); changed(); });
  on(".po-spot", "onchange", (s) => { const d = list[+s.dataset.i]; d[o.key] = s.value; delete d.z; changed(); });   // (another side: whatever is met first there)
  on(".po-r", "oninput", (s) => { list[+s.dataset.i][s.dataset.f] = +s.value; changed(); });
  on(".po-c", "onchange", (c) => { list[+c.dataset.i][c.dataset.f] = c.checked; changed(); });
  on(".po-place", "onclick", (b) => o.place(+b.dataset.i, b));
}
/** Shows which pictures have nothing under them, without drawing the list again (a slider may be held). */
function poListMissed(r, missed) { $$(".po-item", r).forEach((el) => { const gone = missed.includes(+el.dataset.i); el.classList.toggle("miss", gone); $(".po-gone", el).hidden = !gone; }); }
/** Where a click on a stage (PS3D.stage) meets the model: {side, x, y, z}, or null. at: the pointer's event. */
function poPick(stage, at) {
  const { THREE } = stage.info, q = stage.canvas.getBoundingClientRect(), ray = new THREE.Raycaster(), meshes = poMeshes(stage.root); ray.setFromCamera(new THREE.Vector2((at.clientX - q.left) / q.width * 2 - 1, 1 - (at.clientY - q.top) / q.height * 2), stage.camera);
  const hit = ray.intersectObjects(meshes, false).find((h) => h.face); if (!hit) return null;
  const back = stage.root.matrixWorld.clone().invert(), normal = hit.face.normal.clone().transformDirection(hit.object.matrixWorld).transformDirection(back); if (ray.ray.direction.clone().transformDirection(back).dot(normal) > 0) normal.negate();   // (in the model's own space: the stage may be turned)
  const box = new THREE.Box3(), v = new THREE.Vector3(); for (const m of meshes) for (let i = 0; i < m.geometry.attributes.position.count; i++) box.expandByPoint(m.getVertexPosition(i, v).applyMatrix4(m.matrixWorld).applyMatrix4(back));
  return poPlace(THREE, box, hit.point.clone().applyMatrix4(back), normal);
}
/** Waits for one click on a view and says where it was. host: the view; stage(): what is in it now; got(place). → stop(). */
function poPlacing(host, stage, got) {
  let from = null; const down = (e) => { from = [e.clientX, e.clientY]; }, up = (e) => { if (!from || Math.hypot(e.clientX - from[0], e.clientY - from[1]) > 5) return; const p = stage() && poPick(stage(), e); if (p) { stop(); got(p); } else toast("Click on the thing itself."); };   // (a drag turns it, as always)
  const stop = () => { host.classList.remove("placing"); host.removeEventListener("pointerdown", down, true); host.removeEventListener("pointerup", up, true); };
  host.classList.add("placing"); host.addEventListener("pointerdown", down, true); host.addEventListener("pointerup", up, true); return stop;
}
/** The list with "Click where it goes" on a maker's own view: → the opts for poListHtml and poListWire. view: {host(), stage()}; again(), changed() as in poListWire. */
function poPlaceOn(list, view, again, changed) {
  let stop = null, on = -1;
  return (i, button) => { const was = on; stop?.(); stop = null; on = -1; $$(".po-place", button.closest(".po-list")).forEach((b) => b.setAttribute("aria-pressed", "false")); if (was === i) return; on = i; button.setAttribute("aria-pressed", "true"); stop = poPlacing(view.host(), view.stage, (p) => { stop = null; on = -1; Object.assign(list[i], p); again(); changed(); }); };
}
/** The thing beside its list, live. host: an element; model() → its .glb as an ArrayBuffer (asked again by fresh()); list: changed in place; onState(busy). → {fresh() (the thing itself changed), glb() (the file with the pictures on it), stop()}. */
function poDesk(host, { model, list, about, onState = () => {} }) {
  host.innerHTML = `<div class="po-desk"><div><div class="po-view"></div><div class="muted po-state" role="status"></div></div><div class="po-host"></div></div>`;
  const box = $(".po-view", host), part = $(".po-host", host), view = {}; let stage = null, live = true, bare = null, made = null, timer = 0;
  const say = (t) => { $(".po-state", host).textContent = t; };
  const show = oneAtATime(async () => {
    onState(true); say("Making it…");
    try {
      bare ||= await model(); if (!bare) { made = null; say(""); return; }
      const got = await poBake(bare, list); if (!live) return; made = got.glb; const next = await PS3D.stage(box, { buffer: made, still: true }); if (!live) return next.dispose();
      stage?.dispose(); stage = next; stage.set(view); stage.seek(0); PS3D.orbit(box, view, () => { stage?.set(view); stage?.seek(0); }); poListMissed(part, got.missed); say("Drag to turn it.");
    } catch (e) { made = null; say(String(e.message || e).slice(0, 200)); } finally { onState(false); }
  }, () => live);
  const changed = () => { clearTimeout(timer); timer = setTimeout(show, 180); }, draw = () => { const o = poOpts({ ...(about ? { about } : {}), place: poPlaceOn(list, { host: () => box, stage: () => stage }, draw, changed) }); part.innerHTML = poListHtml(list, o); poListWire(part, list, o, draw, changed); };
  draw(); show();
  return { fresh() { bare = null; changed(); }, glb: async () => { clearTimeout(timer); return list.length ? (await poBake(bare ||= await model(), list)).glb : poBare(bare ||= await model()); }, stop() { live = false; clearTimeout(timer); stage?.dispose(); stage = null; } };
}
/** ✎ Edit's "Pictures" tab for a saved 3D model (Library → Images). A blocky character has its own (painted into its skin). */
function poEditTabs(kind, x) {
  if (kind !== "images" || !x.model || !/\.glb$/i.test(x.model) || (x.tags || []).includes("blocky character")) return [];
  let desk = null;
  return [{ key: "pictures", icon: "photo", label: "Pictures", wide: true, close: () => desk?.stop(), open: async (host) => {
    const file = await fetch(`/user-data/${x.model}`).then((r) => { if (!r.ok) throw new Error("Its model file is gone."); return r.arrayBuffer(); }).catch((e) => { host.textContent = e.message; return null; }); if (!file) return;
    const list = poListOf(file); host.innerHTML = `<div class="po-in"></div><div class="row window-buttons"><button type="button" class="po-save">Save the pictures on it</button></div>`;
    desk = poDesk($(".po-in", host), { model: async () => file, list, onState: (busy) => { $(".po-save", host).disabled = busy; } });
    $(".po-save", host).onclick = async (e) => { e.target.disabled = true; const im = await poSaveOn(x, await desk.glb()).catch((err) => { showError(String(err.message || err)); return null; }); e.target.disabled = false; if (im) { toast(`The pictures are on “${x.name}”`); refresh?.(true); } };
  } }];
}
/** A saved model's file replaced by this one: the same thing, its poster drawn again; a built character keeps what it was built from. */
async function poSaveOn(x, glb) { return p3Import(new File([glb], `${x.name.replace(/[^\w -]+/g, "").trim() || "model"}.glb`, { type: "model/gltf-binary" }), x.name, { id: x.id, view: x.model_meta?.view }); }
/** Pictures on a saved model, without a window (Auto-pilot): pictures: [{image (a picture's id), side, x, y, size, turn, flip}]. → {image, missed}. */
async function poPutOn(id, pictures) {
  const x = (S.images || []).find((i) => i.id === id && i.model); if (!x) throw new Error("That 3D thing isn't in the library any more.");
  const list = []; for (const p of pictures.slice(0, PO_MOST)) list.push(poClean({ size: 25, ...p, ...(await poPicture(`/${poImageUrl(p.image)}`)) }));
  const got = await poBake(await fetch(`/user-data/${x.model}`).then((r) => r.arrayBuffer()), list), image = await poSaveOn(x, got.glb); if (!image) throw new Error("The model couldn't be saved."); return { image, missed: got.missed };
}

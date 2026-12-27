// A 3D thing's own file: writing it, how it was made (kept inside it), and opening the maker it was made in again.
// Writing a .glb file (2026-12-26: four makers each had their own copy of this). A .glb is a header, the model's JSON, then its numbers.
/** The file from its two parts: json (an object: its buffers entry is set here) and bin (a Uint8Array, padded here). → an ArrayBuffer. */
function p3GlbFile(json, bin) {
  const pad = (n) => (4 - (n % 4)) % 4, binLen = bin.length + pad(bin.length);
  const text = new TextEncoder().encode(JSON.stringify({ ...json, buffers: [{ ...(json.buffers?.[0] || {}), byteLength: binLen }] })), jsLen = text.length + pad(text.length);
  const out = new Uint8Array(28 + jsLen + binLen), dv = new DataView(out.buffer);
  dv.setUint32(0, 0x46546c67, true); dv.setUint32(4, 2, true); dv.setUint32(8, out.length, true);
  dv.setUint32(12, jsLen, true); dv.setUint32(16, 0x4e4f534a, true); out.fill(0x20, 20, 20 + jsLen); out.set(text, 20);
  dv.setUint32(20 + jsLen, binLen, true); dv.setUint32(24 + jsLen, 0x004e4942, true); out.set(bin, 28 + jsLen);
  return out.buffer;
}
/** The model with how it was made written in it (extras.made: {engine, recipe, values}, {engine, shapes} …), so ✎ Edit opens its maker again (p3EditModel, below). */
function p3KeepMade(glb, made) { const { json, bin } = poRead(glb); return p3GlbFile({ ...json, extras: { ...(json.extras || {}), made: JSON.parse(JSON.stringify(made)) } }, bin); }

// ---- What a maker was opened for (2026-12-27): something new, a saved thing, or one of its variants. The same few lines in every maker's window.
/** opts: {image, variant: {id | "new", name}} → {x, vr, from (the record its model is in), name, head(noun, fresh) (the window's title), board (what detailsBoard needs to know), save (the button's words), into (p3Import's options)}. */
function p3EditOf({ image = null, variant = null } = {}) {
  const vr = image ? variant : null, isNew = vr?.id === "new", from = vr && !isNew ? (image.variants || []).find((v) => v.id === vr.id) || image : image;
  return { x: image, vr, from, name: vr?.name || image?.name || "",
    head: (noun, fresh = "") => (!image ? fresh : vr ? `${isNew ? "Build" : "✎ Edit"} the variant “${esc(vr.name)}” of “${esc(image.name)}”` : `✎ Edit “${esc(image.name)}” <span class="muted" style="font-weight:400;font-size:var(--size-body)">${esc(noun)}</span>`),
    board: vr ? { name: vr.name, nameLabel: "Variant name", nameOff: true, note: `A variant keeps the tags and description of “${esc(image.name)}”.` } : image ? { name: image.name, tags: (image.tags || []).join(", "), about: image.description || "" } : {},
    save: isNew ? "Add the variant" : "Save changes",
    into: image ? { id: image.id, rename: !vr, view: from.model_meta?.view, ...(vr ? { variant: vr.id } : {}) } : {} };
}
/** The model's file it starts from; throws in plain words. */
async function p3ModelOf(E) { const r = await fetch(`/user-data/${E.from.model}`); if (!r.ok) throw new Error("Its model file is gone."); return r.arrayBuffer(); }
/** The tags a prop maker's things always have (2026-12-27): 3D, then what it is. engine: one with a tag of its own (3D words) gives that instead. */
const p3PropTags = (engine) => (engine?.tag ? ["3d", engine.tag] : ["3d", "3d prop", "prop"]);
/** Saves what a maker made where it belongs (new, over the saved thing, or as its variant), with its Details. root: its window; preview: its preview picture (p3vWire); always: tags its maker needs. → the picture, or null. */
async function p3SaveMade(root, preview, E, glb, name, { always = [], view } = {}) {
  const im = await p3Import(new File([glb], `${name.replace(/[^\w -]+/g, "").trim() || "model"}.glb`, { type: "model/gltf-binary" }), name, { ...(view ? { view } : {}), ...E.into }).catch(() => null);
  if (!im) return null;
  if (!E.vr && $(".dt-board", root)) await keepDetails("images", im, detailsOf(root), { edit: !!E.x, always });
  if (!E.vr) await preview?.save(im.id);
  if (E.x) toast(E.vr ? `The variant “${name}” of “${E.x.name}” is saved` : `“${name}” is saved`);
  return im;
}

// ---- ✎ Edit for a 3D thing (2026-12-27, owner: "we dont have any edit options with 3d prop cards, why?"). Props had none because nothing kept how they were made: only the
// finished model was saved. Now every maker writes it into the model's own file (p3KeepMade: extras.made), and this part reads it and opens the maker again, for the thing
// itself or for one of its variants. A maker says which models are its own with editsModel(json, opts, buffer) → a function that opens it, {why} (its own, but its maker would spoil it: why, in plain words), or nothing (3D characters, blocky characters, blocky
// props register theirs). A model from elsewhere, or one whose maker isn't here, opens "Pictures and text on it". Names start with p3e.

/** The Edit button's way in (the core's makerOf): x: the picture; v: null, {id, name} of a variant, or {id: "new", name}. */
async function p3EditModel(x, v = null) {
  const o = { image: x, variant: v }; let buffer;
  try { buffer = await p3ModelOf(p3EditOf(o)); } catch (e) { showError(String(e.message || e)); return; }
  let json = {}; try { json = poRead(buffer).json; } catch { /* a .gltf: only pictures from elsewhere */ }
  for (const a of Object.values(ADDONS)) { const open = a.editsModel?.(json, o, buffer); if (open) return open.why ? p3eDress(o, buffer, open.why) : open(); }
  const made = await p3eMade(json, x).catch(() => null);
  if (made?.shapes) return p3PropDraw({ ...o, engine: made.engine, made });
  if (made) return p3PropMaker({ ...o, engine: made.engine, made });
  return p3eDress(o, buffer);
}
/** How a prop of the prop makers was made: {engine, recipe, values} or {engine, shapes}. One saved before that was kept (up to 2026-12-27) says only which maker and, by its name, which prop: its settings start
 *  at the usual ones, and the window says so. null: not one of theirs, or its maker or recipe isn't here. */
async function p3eMade(json, x) {
  const e = json.extras || {}, had = (id) => (ADDONS["3d-player"].propEngines || []).find((g) => g.id === id);
  if (e.words) return had("words") ? { engine: "words", recipe: e.words.font, values: e.words.values } : null;
  const made = e.made, from = String(json.asset?.generator || ""), engine = had(made?.engine || (/^sculta/i.test(from) ? "sculta" : from === "Pixel Studios prop maker" ? "builtin" : "")); if (!engine) return null;
  if (made?.shapes) return engine.fromShapes ? made : null;
  const all = typeof engine.recipes === "function" ? await engine.recipes() : engine.recipes, names = [json.nodes?.[0]?.name, x.name].map((n) => String(n || "").toLowerCase());
  const r = all.find((y) => (made ? y.id === made.recipe : names.includes(y.name.toLowerCase()))); if (!r) return null;
  return made || { engine: engine.id, recipe: r.id, values: {}, guessed: true };
}
/** A model no maker here can open: pictures and words on it, for the thing itself or one variant. */
function p3eDress(o, buffer, why = "This model doesn't say which maker it came from (it was imported, or drawn before the studio kept that), so its shape can't be changed here. You can put pictures and text on it.") {
  const E = p3EditOf(o); let desk = null;
  modal(`<h2>${E.head("3D model")}</h2>
    <div class="muted" style="font-size:var(--size-note);margin-bottom:8px">${esc(why)}</div>
    <div class="po-in"></div><div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="p3e-save">${E.save}</button></div>`,
  () => true, { cls: "wide xwide", nodirty: true, onClose: () => desk?.stop() });
  const root = windowWith(".p3e-save"), save = $(".p3e-save", root);
  desk = poDesk($(".po-in", root), { model: async () => buffer, list: poListOf(buffer), onState: (busy) => { save.disabled = busy; } });
  save.onclick = async () => {
    save.disabled = true; const glb = await desk.glb().catch((e) => { showError(String(e.message || e)); return null; }), im = glb && await p3SaveMade(root, null, E, glb, E.name); save.disabled = false;
    if (im) { MODAL.dirty = false; $("#modal").close(); refresh?.(true); }
  };
}

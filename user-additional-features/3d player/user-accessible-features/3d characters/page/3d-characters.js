// 3D characters: the builder's page part (2026-12-03). One builder: a side menu (C3_TABS, 2026-12-26), a live preview (the 3D player's
// runtime) and the open tab's settings: Body, Skin and hair, Clothes, Pieces, Faces, Fine shape (every shape slider, by part of
// the body) and Ornaments (saved props worn on it: ornaments.js). Each change asks the server for a new body (tools/make-body.py, about a second) and shows it. Save bakes it into a
// .glb picture of Library → Images (the 3D player's import, which also keeps the slider spec so ✎ Edit can reopen it).
// Registers ADDONS["3d-characters"]. Names start with c3 so they never meet app.js's.

const C3 = { cat: null, catErr: "", tab: "basics", group: "head" };
const C3_DEFAULT = { name: "My character", sliders: { gender: 0.5, age: 25, height: 0.5, weight: 0.5, muscle: 0.5, proportions: 0.5, african: 0, asian: 0, caucasian: 1 }, colors: { skin: "#d9a78a", hair: "#ffffff" }, tints: {}, pieces: [] };
const C3_BASICS = [["gender", "Gender: female ↔ male", 0, 1, 0.01], ["age", "Age (years)", 1, 90, 1], ["height", "Height", 0, 1, 0.01], ["weight", "Weight", 0, 1, 0.01], ["muscle", "Muscle", 0, 1, 0.01], ["proportions", "Proportions", 0, 1, 0.01]];
const C3_PIECES = [["crown", "Crown", "#e8b923"], ["armband-l", "Armband (left arm)", "#e8b923"], ["armband-r", "Armband (right arm)", "#e8b923"], ["belt", "Belt", "#aa3322"]];
const C3_TAGS = ["3d", "3d character", "character", "person"];   // always given, and shown in Details (2026-12-27)
const C3_TABS = [["basics", "person", "Body"], ["looks", "palette", "Skin and hair"], ["clothes", "shirt", "Clothes"], ["extra", "crown", "Pieces"], ["faces", "face", "Faces"], ["details", "aspects", "Fine shape"], ["ornaments", "effects", "Ornaments"], ["pictures", "photo", "Pictures and text"]];
const C3_FACES = ["blink", "mouthOpen", "smile", "angry", "surprised", "worried"];

async function c3Catalog() {
  if (C3.cat || C3.catErr) return C3.cat;
  try { C3.cat = await (await fetch("/api/3d-characters/catalog")).json().then((d) => { if (d.error) throw new Error(d.error); return d; }); }
  catch (e) { C3.catErr = String(e.message || e); }
  return C3.cat;
}

/** The builder pop-up. opts: {image?: a saved 3D character to edit}. */
async function c3Builder(opts = {}) {
  const player = needAddOn("3d-player");
  if (!player) return;
  const cat = await c3Catalog();
  if (!cat) { showError(C3.catErr || "The builder isn't ready."); return; }
  const editing = opts.image || null, vr = editing ? opts.variant || null : null;   // vr: {id | "new", name}: a variant of it
  const kept = vr && vr.id !== "new" ? (editing.variants || []).find((v) => v.id === vr.id)?.character_spec : null;
  const spec = JSON.parse(JSON.stringify(kept || (vr && vr.id !== "new" ? opts.spec : null) || editing?.character_spec || opts.spec || C3_DEFAULT));   // (opts.spec: what the model's own file says it was built from)
  if (vr) spec.name = vr.name; else if (editing && opts.spec) spec.name = editing.name;
  spec.sliders ||= {}; spec.colors ||= {}; spec.pieces ||= []; spec.tints ||= {};
  const orn = { open: new Set(), picking: false, places: {} };   // the Ornaments tab, and where each prop last sat
  try { orn.places = (await (await fetch("/api/3d-characters/ornament-places")).json()).places || {}; } catch { /* each starts on the head */ }
  const was = vr && vr.id !== "new" ? (editing.variants || []).find((v) => v.id === vr.id)?.model : editing?.model;   // the pictures it has on it are in its model file (the 3D player's pictures-on/)
  const pics = was ? poListOf(await fetch(`/user-data/${was}`).then((r) => r.arrayBuffer()).catch(() => new ArrayBuffer(0))) : []; let missed = [];
  const picOpts = () => poOpts({ about: "Put a picture of your own on the clothes or the skin: a logo on the chest, a badge, a tattoo, a pattern. It bends with the body.", missed, place: poPlaceOn(pics, { host: () => $(".c3-view", $("#modal-body")), stage: () => stage }, () => env.pictures(), () => env.changed(true)) }), env = {};
  const view = {};   // how the preview is turned (drag) and how close (scroll)
  let body0 = null, stage = null, face = "", t0 = performance.now(), live = true, built = null;
  const groups = [...new Set(cat.details.map((d) => d.group))];
  const val = (k, d) => spec.sliders[k] ?? d;
  const sl = (k, label, lo, hi, step, d) => `<div class="c3-sl"><label>${esc(label)}</label><input type="range" data-k="${esc(k)}" min="${lo}" max="${hi}" step="${step}" value="${esc(val(k, d))}"><output>${(+val(k, d)).toFixed(step < 1 ? 2 : 0)}</output></div>`;
  const female = () => (spec.sliders.gender ?? 0.5) < 0.5;
  const worn = () => spec.clothes || [female() ? "female_casualsuit01" : "male_casualsuit01", "shoes01"].filter((id) => (cat.clothes || []).some((c) => c.id === id));
  const nice = (id) => id.replace(/^(toigo|elvs|wdg|mindfront)_/, "").replace(/_/g, " ").replace(/0(\d)/, " $1");
  const pick = (key, label, list, auto) => `<label class="c3-pick"><span>${label}</span><select class="c3-sel" data-key="${key}">${auto ? `<option value="">${auto}</option>` : ""}${optionList(list, spec[key])}</select></label>`;
  const looks = () => `<h4 style="margin:0 0 4px">Body and skin</h4><div class="c3-picks">
      ${pick("body", "Body", [["light", "Lighter (fewer points)"], ["muscle", "Muscular shape"]].filter(([v]) => (cat.bodies || []).includes(v)), "Detailed (full mesh)")}
      ${pick("skin", "Skin", [...(cat.skins || []).map((k) => [k, nice(k)]), ["plain", "One plain colour"]], "Matches age, gender and origin")}
      ${pick("eyes", "Eyes", (cat.eyes || []).map((k) => [k, k]), "Matches origin")}
      <label class="c3-pick" data-tip="Colours the skin picture: white keeps it as it is; a tan or brown darkens and warms it"><span>Skin tint</span><input type="color" class="c3-skintint" value="${esc(spec.tints?.skin || "#ffffff")}"></label>
      <label class="c3-pick"><span>Plain skin colour</span><input type="color" class="c3-col" data-c="skin" value="${esc(spec.colors.skin || "#d9a78a")}"></label></div>
    <h4 style="margin:12px 0 4px">Hair</h4><div class="c3-picks">
      ${pick("hair", "Hair", [...(cat.hair || []).map((k) => [k, nice(k)]), ["none", "No hair"]], "Usual for the gender")}
      ${pick("eyebrows", "Eyebrows", [...(cat.eyebrows || []).map((k) => [k, nice(k)]), ["none", "None"]], "Usual")}
      <label class="c3-pick" data-tip="White keeps the hair's own colour; a darker colour darkens it"><span>Hair tint</span><input type="color" class="c3-col" data-c="hair" value="${esc(spec.colors.hair || "#ffffff")}"></label></div>`;
  const clothes = () => `<h4 style="margin:0 0 4px">Clothes</h4><div class="muted" style="font-size:var(--size-small);margin-bottom:8px">The tint colours a piece (white: its own colour). With nothing covering the body, a plain shirt and shorts are put on.</div>
      ${(cat.clothes || []).map((c) => `<div class="row" style="gap:10px;margin:5px 0;align-items:center"><label class="check" style="margin:0;flex:1"><input type="checkbox" class="c3-cl" data-id="${esc(c.id)}" ${worn().includes(c.id) ? "checked" : ""}> ${esc(nice(c.id))} <span class="muted">(${esc(c.covers)})</span></label><input type="color" class="c3-tint" data-id="${esc(c.id)}" value="${esc(spec.tints?.[c.id] || "#ffffff")}" aria-label="Tint"></div>`).join("") || `<div class="muted">No clothes are downloaded: a plain shirt and shorts.</div>`}`;
  const body = () => ({
    basics: `${C3_BASICS.map(([k, l, lo, hi, st]) => sl(k, l, lo, hi, st, k === "age" ? 25 : 0.5)).join("")}
      <h4 style="margin:12px 0 4px">Where they come from <span class="muted" style="font-weight:400">(blended)</span></h4>
      ${[["african", "African"], ["asian", "Asian"], ["caucasian", "Caucasian"]].map(([k, l]) => sl(k, l, 0, 1, 0.01, k === "caucasian" ? 1 : 0)).join("")}`,
    looks: looks(), clothes: clothes(),
    extra: `<h4 style="margin:0 0 4px">Pieces</h4><div class="muted" style="font-size:var(--size-small)">Crowns, armbands and a belt, made from simple shapes on the skeleton: they move with the body.</div>
      ${C3_PIECES.map(([k, l, c]) => { const p = spec.pieces.find((x) => x.piece === k); return `<div class="row" style="gap:10px;margin:6px 0"><label class="row" style="gap:6px;flex:1"><input type="checkbox" class="c3-pc" data-p="${k}" ${p ? "checked" : ""}> ${esc(l)}</label><input type="color" class="c3-pcol" data-p="${k}" value="${esc(p?.color || c)}"></div>`; }).join("")}`,
    faces: `<h4 style="margin:0 0 8px">Try a face</h4><div class="row" style="gap:6px;flex-wrap:wrap">${C3_FACES.map((f) => `<button type="button" class="ghost small c3-face" data-f="${f}">${esc(f)}</button>`).join("")}<button type="button" class="ghost small c3-face" data-f="">Neutral</button></div>
      <div class="row" style="gap:8px;margin-top:8px;align-items:center"><span style="font-size:var(--size-small)">One shape</span><select class="c3-unit" style="width:auto"><option value="">Choose a face shape…</option></select></div>
      <div class="muted" style="font-size:var(--size-small);margin-top:6px">These faces are saved with the character: a scene's expression movements use them.</div>`,
    details: `<div class="row" style="gap:8px;align-items:center;margin-bottom:6px"><select class="c3-group" style="width:auto">${groups.map((g) => `<option value="${esc(g)}" ${g === C3.group ? "selected" : ""}>${esc(g)}</option>`).join("")}</select><button type="button" class="ghost small c3-reset">Reset this part</button></div>
      ${cat.details.filter((d) => d.group === C3.group).map((d) => sl(d.key, d.label, d.kind === "range" ? -1 : 0, 1, 0.01, 0)).join("")}`,
    ornaments: c3oHtml(spec, orn),
    pictures: poListHtml(pics, picOpts()),
  });
  const html = () => `<h2>${vr ? `${vr.id === "new" ? "🧍 Build" : "✎ Edit"} the variant “${esc(vr.name)}” of “${esc(editing.name)}”` : `${editing ? "✎ Edit" : "🧍 Build"} a 3D character`}</h2>
    <div class="muted" style="font-size:var(--size-small);margin-bottom:6px">Based on MakeHuman's body data (CC0).</div>
    <div class="mk-sided c3-sided">${tabBar(C3_TABS.map(([k, ic, l]) => [k, sideTab(ic, l)]), C3.tab, { attr: "c3tab", cls: "mk-side", label: "Parts of the builder", navAttrs: 'data-head="Character"' })}
      ${besidePreview(`<div class="c3-view" style="width:230px;height:380px"></div><div class="muted c3-note" style="font-size:var(--size-small);margin-top:6px;max-width:230px"></div>`, `<div class="c3-body">${body()[C3.tab]}</div>`)}</div>
    ${detailsBoard({ name: spec.name || "", nameCls: "c3-name", nameLabel: vr ? "Variant name" : "Name", nameMax: vr ? 40 : 80, nameOff: !!vr, ...(vr ? { note: "A variant keeps the tags and description of its character." } : { tags: (editing?.tags || []).join(", "), own: C3_TAGS, about: editing?.description || "", extra: player.previewField(editing, { shot: true }) }),
      buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button value="save" data-save class="c3-save">${vr?.id === "new" ? "Add the variant" : editing ? "Save changes" : "Save to library"}</button>` })}`;
  modal(html(), async () => {
    if (!built) { toast("Wait a moment: the body is still being made."); return false; }
    const name = ($(".c3-name", $("#modal-body")).value || "My character").trim().slice(0, 80), d = detailsOf($("#modal-body"));
    spec.name = name;
    $(".c3-save", $("#modal-body")).disabled = true;
    let file = built;
    if (spec.ornaments?.length) {   // a slider moved the preview only: the body is made again with each ornament where it is now
      const r = await ask().catch((e) => ({ error: String(e.message || e) }));
      if (r.error) { showError("The body couldn't be made: " + r.error); $(".c3-save", $("#modal-body"))?.removeAttribute("disabled"); return false; }
      file = r.file;
    }
    const bytes = await fetch(`/user-data/${file}`).then((r) => r.arrayBuffer());
    const im = await player.import(new File([pics.length ? (await poBake(bytes, pics)).glb : bytes], `${name}.glb`), name, { id: editing?.id, rename: !!editing && !vr, ...(vr ? { variant: vr.id } : {}) });
    if (!im) { $(".c3-save", $("#modal-body"))?.removeAttribute("disabled"); return false; }
    const made = vr ? (vr.id === "new" ? (im.variants || []).find((v) => v.name.toLowerCase() === name.toLowerCase())?.id : vr.id) : "";
    await call("POST", "3d-characters/spec", { id: im.id, spec, ...(made ? { variant: made } : {}) });
    if (!vr) { await keepDetails("images", im, d, { edit: !!editing, always: C3_TAGS }); await preview.save(im.id); }
    toast(vr ? `The variant “${name}” of “${editing.name}” is saved` : `“${name}” saved to the library's Images`);
    return true;
  }, { cls: "wide xwide", nodirty: true, onClose: () => { live = false; stage?.dispose(); refresh(true); } });

  const root = () => windowWith(".c3-view");
  wireTagEditors(root()); const preview = player.previewWire(root(), { x: editing, shot: () => player.previewShot(stage) });
  const fillUnits = () => { const sel = $(".c3-unit", root()), units = stage?.info.units || []; if (sel && units.length && sel.options.length !== units.length + 1) sel.innerHTML = `<option value="">Choose a face shape… (${units.length})</option>${units.map((u) => `<option value="${esc(u)}" ${u === face ? "selected" : ""}>${esc(u.slice(2).replace(/-([lr])$/, (m, s) => s === "l" ? " (screen left)" : " (screen right)").replace(/-/g, " "))}</option>`).join("")}`; };
  const note = (t) => { const n = $(".c3-note", root()); if (n) n.textContent = t; };
  const ask = async () => (await fetch("/api/3d-characters/build", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ spec }) })).json();
  const show = oneAtATime(async () => {   // a new body: asked for, then put on the preview (only the pictures changed: the same body)
    note("Making the body…");
    try {
      const same = env.same && body0; env.same = true; const r = same ? body0 : await ask();
      if (r.error) throw new Error(r.error);
      if (!same) { body0 = r; body0.bytesOf = await fetch(`/user-data/${r.file}`).then((x) => x.arrayBuffer()); }
      built = r.file;
      if (!live) return;
      const dressed = await poBake(body0.bytesOf, pics); missed = dressed.missed; poListMissed($(".c3-body", root()), missed); if (!live) return;
      const host = $(".c3-view", root());
      stage?.dispose();
      stage = await PS3D.stage(host, { buffer: dressed.glb, still: true, fill: true });
      stage.set({ expression: face, still: true, ...view });
      c3oApply(stage, spec);   // (a slider may have moved while the body was being made)
      stage.seek(0); fillUnits();
      PS3D.orbit(host, view, () => { stage?.set(view); stage?.seek(0); });
      note(`${stage.info.bones} bones · ${(r.bytes / 1e6).toFixed(1)} MB. It will be a picture in Library → Images.`);
    } catch (e) { note("The body couldn't be made: " + String(e.message || e).slice(0, 200)); }
  }, () => live);
  let timer = 0;
  const changed = (same = false) => { if (same !== true) env.same = false; clearTimeout(timer); timer = setTimeout(show, 350); }; env.changed = changed;
  env.pictures = () => { $(".c3-body", root()).innerHTML = body().pictures; wire(); };
  const wire = () => {
    const r = root();
    if ($(".po-list", r)) poListWire($(".c3-body", r), pics, picOpts(), env.pictures, () => changed(true));
    $$(".c3-body input[type=range][data-k]", r).forEach((i) => i.oninput = () => { spec.sliders[i.dataset.k] = +i.value; i.nextElementSibling.textContent = (+i.value).toFixed(+i.step < 1 ? 2 : 0); changed(); });
    $$("[data-c3tab]", r).forEach((b) => b.onclick = () => { C3.tab = b.dataset.c3tab; $(".c3-body", r).innerHTML = body()[C3.tab]; $$("[data-c3tab]", r).forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-selected", String(x === b)); }); wire(); });
    $$(".c3-col", r).forEach((i) => i.oninput = () => { spec.colors[i.dataset.c] = i.value; changed(); });
    $$(".c3-sel", r).forEach((i) => i.onchange = () => { if (i.value) spec[i.dataset.key] = i.value; else delete spec[i.dataset.key]; changed(); });
    $$(".c3-cl", r).forEach((i) => i.onchange = () => { const id = i.dataset.id, covers = (v) => (cat.clothes.find((c) => c.id === v) || {}).covers; let list = worn().filter((x) => x !== id);
      if (i.checked) { const k = covers(id); list = list.filter((x) => covers(x) !== k && !(k === "full" && ["top", "bottom"].includes(covers(x))) && !(["top", "bottom"].includes(k) && covers(x) === "full")); list.push(id); }
      spec.clothes = list; $$(".c3-cl", r).forEach((x) => { x.checked = list.includes(x.dataset.id); }); changed(); });
    $(".c3-skintint", r) && ($(".c3-skintint", r).oninput = (e) => { spec.tints.skin = e.target.value; changed(); });
    $$(".c3-tint", r).forEach((i) => i.oninput = () => { spec.tints[i.dataset.id] = i.value; changed(); });
    $$(".c3-pc", r).forEach((i) => i.onchange = () => { const k = i.dataset.p, col = $(`.c3-pcol[data-p="${k}"]`, r).value; spec.pieces = spec.pieces.filter((x) => x.piece !== k); if (i.checked) spec.pieces.push({ piece: k, color: col }); changed(); });
    $$(".c3-pcol", r).forEach((i) => i.oninput = () => { const p = spec.pieces.find((x) => x.piece === i.dataset.p); if (p) { p.color = i.value; changed(); } });
    $$(".c3-face", r).forEach((b) => b.onclick = () => { face = b.dataset.f; stage?.set({ expression: face }); stage?.seek(0); });
    fillUnits();
    $(".c3-unit", r) && ($(".c3-unit", r).onchange = (e) => { face = e.target.value; stage?.set({ expression: face }); stage?.seek(0); });
    $(".c3-group", r) && ($(".c3-group", r).onchange = (e) => { C3.group = e.target.value; $(".c3-body", r).innerHTML = body().details; wire(); });
    $(".c3-reset", r) && ($(".c3-reset", r).onclick = () => { cat.details.filter((d) => d.group === C3.group).forEach((d) => delete spec.sliders[d.key]); $(".c3-body", r).innerHTML = body().details; wire(); changed(); });
    $(".c3o-add", r) && c3oWire($(".c3-body", r), { spec, state: orn, rebuild: changed, move: () => { if (stage) { c3oApply(stage, spec); stage.seek(0); } },
      redraw: () => { $(".c3-body", r).innerHTML = body().ornaments; wire(); } });
  };
  wire();
  show();
}

function c3Page(main) {
  const mine = (S.images || []).filter((x) => x.character_spec);
  // (2026-12-19, owner) your characters as cards like the Catalog's: search, Sort, Contents
  const card = (m) => madeCard(m, { actions: cardButtons([["c3-edit", "✎ Edit"]]) });
  const list = workshopCards("3d-characters", mine, { card, fields: [["preview", "Picture"], ["actions", "Edit button"]],
    empty: "Nothing yet: 🧍 Build a 3D character.", placeholder: "Search your 3D characters…" });
  workshopPage(main, { title: "🧍 Pixel Studios 3D character maker", buttons: [{ cls: "c3-new", label: "🧍 Build a 3D character", run: () => c3Builder() }],
    credit: "Based on MakeHuman's body data (CC0).",
    about: "Build a character from sliders (body, face, clothes and pieces), and put your saved 3D props on it as ornaments; it becomes a 3D model in Library → Images, played by the 3D player. Its skeleton and face shapes come with it, so a built character plays even without this add-on.",
    list, items: mine, acts: { ".c3-edit": (m) => c3Builder({ image: m }) } });
}

ADDONS["3d-characters"] = { editsModel: (json, o) => { const p = json.extras?.pixelstudios, spec = p?.maker === "3d-characters" ? p.spec : null; if (!spec && !o.image.character_spec) return null;
  // an outfit made specially for it (a uniform modelled outside the maker) isn't something the maker can build again: it would come off on Save
  const special = (spec?.pieces || []).some((x) => !C3_PIECES.some(([k]) => k === x.piece));
  return special ? { why: "It wears an outfit that was made specially for it, outside the character maker. The maker can't build that outfit again and saving there would take it off, so here you can put pictures and text on it." } : () => c3Builder({ ...o, spec }); }, build: c3Builder, page: c3Page, sections: ["Build a 3D character"] };   // sections: the tabs its page shows (the 3D player's tab row names them before the page is opened)

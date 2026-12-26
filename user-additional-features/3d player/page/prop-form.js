// The 3D player's "🧱 Make a prop" form (2026-12-09): the one place a prop is made, whichever way it is built. The ways are the
// engines that the add-ons inside the 3D player register in ADDONS["3d-player"].propEngines (the Prop maker's own generator, the
// optional Sculta prop maker): {id, label, recipes (a list, or a function that gives one), build(recipe, values) → a .glb as an
// ArrayBuffer}. With two engines the form lets you choose; with one it doesn't; with none the button says ADDON_ASK. This file knows
// nothing of how an engine builds. A recipe's sliders are {key, label, type: number|choice|color, min, max, step, def | options}.
// An engine may also have: apart (it is only offered when it is asked for by its id), pick (what a recipe is called: "Font"), thumb(recipe) → a picture of it (the
// recipes are then shown as pictures to pick from), view (the side it is first seen from), keeps (the values that stay when another recipe is picked), naming(values) → a name, tag, tip.
// Names start with p3q.

async function p3PropMaker(opts = {}) {
  const engines = (ADDONS["3d-player"].propEngines || []).filter((e) => (opts.engine ? e.id === opts.engine : !e.apart));
  if (!engines.length) { toast(ADDON_ASK); return; }
  const lists = {};
  const recipesOf = async (e) => (lists[e.id] ||= typeof e.recipes === "function" ? await e.recipes() : e.recipes);
  try { await recipesOf(engines[0]); } catch (e) { showError("The props couldn't be loaded: " + String(e?.message || e).slice(0, 160)); return; }
  modal(`<h2>🧱 ${opts.engine ? esc(engines[0].label) : "Make a prop"}</h2>
    <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end">
      ${engines.length > 1 ? `<label>Made with<br><select class="p3q-engine">${engines.map((e) => `<option value="${esc(e.id)}">${esc(e.label)}</option>`).join("")}</select></label>` : ""}
      <label ${engines[0].thumb ? "hidden" : ""}>${esc(engines[0].pick || "Prop")}<br><select class="p3q-recipe"></select></label></div>
    ${engines[0].thumb ? `<div class="p3q-tiles" role="group" aria-label="${esc(engines[0].pick || "Prop")}"></div>` : ""}
    <div class="muted p3q-credit" style="font-size:var(--size-small);margin-top:4px"></div>
    <div class="muted p3q-what" style="font-size:var(--size-note);margin:6px 0"></div>
    <div class="row" style="gap:18px;flex-wrap:wrap;align-items:flex-start">
      <div style="flex:1;min-width:min(260px,100%)"><div class="p3q-controls"></div><details class="po-sec"><summary>Pictures and text on it</summary><div class="p3q-pics"></div></details></div>
      <div style="flex:1;min-width:min(260px,100%)"><div class="p3q-view" hidden></div><div class="muted p3q-state" style="font-size:var(--size-small);margin-top:6px"></div></div></div>
    ${detailsBoard({ name: "", nameCls: "p3q-name", tags: engines[0].tag || "prop", about: "", extra: p3vField(null, { shot: true }), buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="p3q-go" disabled data-tip="Keeps it in the library's Images as a 3D thing for your scenes">Save as a 3D thing</button>` })}`, () => true, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), q = (c) => root.querySelector(c);
  let engine = engines[0], recipe = null, values = {}, glb = null, busy = 0, timer = 0;
  const shown = p3PropPreview(root, q(".p3q-view"), engine.view);
  wireTagEditors(root); const preview = p3vWire(root, { shot: () => p3vShot(shown.stage()) });
  const pics = [], drawPics = p3PicsPart(q(".p3q-pics"), pics, { host: () => q(".p3q-view"), stage: shown.stage }, () => schedule());
  const named = suggestName(q(".p3q-name")), say = (t) => { q(".p3q-state").textContent = t; };
  async function pickEngine() {
    engine = engines.find((e) => e.id === (q(".p3q-engine")?.value || engines[0].id)) || engines[0];
    q(".p3q-credit").textContent = engine.credit || "";
    let list; try { list = await recipesOf(engine); } catch (e) { say("✗ " + (e?.message || e)); return; }
    q(".p3q-recipe").innerHTML = list.map((r, i) => `<option value="${i}">${esc(r.name)}</option>`).join("");
    tiles(list); pickRecipe();
  }
  /** The recipes as pictures, each drawn by the maker itself, one after the other. */
  async function tiles(list) {
    const box = q(".p3q-tiles"); if (!box || !engine.thumb) return;
    box.innerHTML = list.map((r) => `<button type="button" class="ghost p3q-tile" aria-pressed="false" data-tip="${esc(r.what || "")}"><img alt=""><span>${esc(r.name)}</span></button>`).join("");
    $$(".p3q-tile", box).forEach((b, i) => { b.onclick = () => { q(".p3q-recipe").value = i; pickRecipe(); }; });
    for (const [i, r] of list.entries()) { const src = await Promise.resolve(engine.thumb(r)).catch(() => ""); if (!root.isConnected) return; const im = $$(".p3q-tile img", box)[i]; if (src && im) im.src = src; }
  }
  function pickRecipe() {
    recipe = (lists[engine.id] || [])[Number(q(".p3q-recipe").value) || 0]; if (!recipe) return;
    q(".p3q-what").textContent = recipe.what || ""; values = heldValues(recipe.params, Object.fromEntries((engine.keeps || []).filter((k) => k in values).map((k) => [k, values[k]])));
    q(".p3q-controls").innerHTML = settingRows(recipe.params || [], values); const call = () => named(engine.naming?.(values) || recipe.name); wireSettingRows(q(".p3q-controls"), values, () => { call(); schedule(); });
    $$(".p3q-tile", root).forEach((b, i) => b.setAttribute("aria-pressed", String(i === Number(q(".p3q-recipe").value)))); call();
    schedule(0);
  }
  const schedule = (ms = 220) => { clearTimeout(timer); timer = setTimeout(build, ms); };
  async function build() {
    const my = ++busy;
    say("Making it…"); q(".p3q-go").disabled = true;
    try {
      const g = await engine.build(recipe, { ...values });
      if (my !== busy || !root.isConnected) return;
      const on = await poBake(g, pics); if (my !== busy || !root.isConnected) return;
      glb = on.glb; drawPics.missed(on.missed);
      if (!(await shown.show(glb, () => my === busy))) return;
      say(`✓ ${(g.byteLength / 1024).toFixed(0)} KB, drag to turn it (? shows the rest).`);
      q(".p3q-go").disabled = false;
    } catch (e) { if (my === busy) { glb = null; say("✗ " + (e?.message || e)); } }
  }
  q(".p3q-engine")?.addEventListener("change", pickEngine);
  q(".p3q-recipe").onchange = pickRecipe;
  q(".p3q-go").onclick = async (e) => {
    const name = q(".p3q-name").value.trim();
    if (!name) { toast("Give the prop a name first."); q(".p3q-name").focus(); return; }
    if (!glb) return;
    e.target.disabled = true;
    const im = await p3Import(new File([glb], name.replace(/[^\w -]+/g, "") + ".glb", { type: "model/gltf-binary" }), name);
    if (!im) { e.target.disabled = false; return; }
    await keepDetails("images", im, detailsOf(root)); await preview.save(im.id);
    shown.clear(); MODAL.dirty = false; $("#modal").close(); refresh?.(true);
  };
  await pickEngine();
}

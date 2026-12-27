// Blocky world: 🧱 Make blocky props (2026-12-25; wider the same day, owner: "a lot of things can be made, like the 3D prop maker"). Two ways in one
// window: Pick a prop (more than 60 recipes in five groups, each with its own sliders and choices, seen as you change them), Block by block (a grid
// you paint layer by layer: prop-editor.js). Whole sets of props (Village, Forest…) are Studio packs, not part of this window. A prop is saved as a 3D thing (tagged
// blocky prop) that the 3D player shows like any model. Names start with bw.

const BW_PROP_VIEW = { turn: 32, tilt: 12, spin: 0 };   // a prop is seen from a corner above, so its depth shows (its View angle changes that)

let BW_PNG = null;
async function bwAtlasPng() { return BW_PNG ||= await (await canvasPng(bwAtlas())).arrayBuffer(); }
/** A prop ({cells, boxes}) as a .glb, with the pictures on it and, for one of the recipes, how it was made ({recipe, values}: ✎ Edit opens it again; one built block by block is read back from its own faces, world-mesh.js). */
async function bwPropGlb(prop, name, pictures = [], made = null) { const glb = bwGlb(bwMeshProp(prop), await bwAtlasPng(), name); return (await poBake(made ? p3KeepMade(glb, made) : glb, pictures)).glb; }
/** Save a prop as a 3D thing in Library → Images (3D); the picture, or null. */
/** The tags a blocky prop always has (2026-12-27): 3D, blocky 3D, a blocky prop, a prop, and its group ("block by block" for one built that way). */
const bwPropTags = (group) => ["3d", "blocky 3d", "blocky prop", "prop", ...(group ? [group.toLowerCase()] : [])];
async function bwSaveProp(prop, name, extraTags = [], about = "", pictures = [], made = null) {
  const player = needAddOn("3d-player"); if (!player) return null;
  const glb = await bwPropGlb(prop, name, pictures, made);
  const im = await player.import(new File([glb], `${name.replace(/[^\w -]+/g, "").trim() || "prop"}.glb`, { type: "model/gltf-binary" }), name, { view: BW_PROP_VIEW });
  if (!im) return null;
  const tags = [...new Set([...bwPropTags(), ...(im.tags || []), ...extraTags])].slice(0, 12);
  await call("POST", `images/${im.id}`, { tags: tags.join(", "), ...(about ? { description: about } : {}) }).catch(() => showError(`“${name}” was added, but its “blocky prop” tag couldn't be set.`));
  return { ...im, tags };
}

/** opts: {image, variant (p3EditOf), made {recipe, values}, buffer (its model)}: a saved prop opened again, in the way it was made. */
async function bwPropsBuilder(opts = {}) {
  if (!needAddOn("3d-player")) return;
  let live = true, group = "All", recipe = bwPropById(opts.made?.recipe) || BW_PROPS[0], values = {}, timer = 0; const seen = { ...BW_CORNER };
  const E = p3EditOf(opts), kept = E.x && !bwPropById(opts.made?.recipe) ? bwReadProp(opts.buffer) : null;   // (kept: its blocks, when it wasn't made from a recipe)
  const root = () => windowWith(".bw-view"), q = (c) => $(c, root());
  const optionsOf = () => (group === "All" ? BW_GROUPS : [group]).map((g) => `<optgroup label="${esc(g)}">${BW_PROPS.filter((p) => p.group === g).map((p) => `<option value="${esc(p.id)}" ${p === recipe ? "selected" : ""}>${esc(p.name)}</option>`).join("")}</optgroup>`).join("");
  const preview = oneAtATime(async () => {
    q(".bw-state").textContent = "Making it…";
    try {
      const prop = bwMake(recipe, values), cv = await bwThumb(prop, 360, seen);
      if (live) { const c = q(".bw-view"); c.getContext("2d").clearRect(0, 0, 360, 360); c.getContext("2d").drawImage(cv, 0, 0); q(".bw-state").textContent = `${prop.cells.length + (prop.boxes || []).length} parts`; }
    } catch (e) { q(".bw-state").textContent = "✗ " + String(e.message || e).slice(0, 160); }
  }, () => live);
  const later = (ms = 200) => { clearTimeout(timer); timer = setTimeout(() => { preview(); desk?.fresh(); }, ms); };
  const ownTags = () => { if (!E.vr) detailsOwn(root(), bwPropTags(way === "blocks" ? "block by block" : recipe.group)); };
  const pickRecipe = (keepName, given = {}) => {
    ownTags();
    values = heldValues(recipe.params, given); q(".bw-what").textContent = recipe.what || ""; q(".bw-controls").innerHTML = settingRows(recipe.params || [], values, { number: false });
    if (!keepName) { q(".bw-name").value = recipe.name; q(".bw-name").dataset.auto = "1"; }
    wireSettingRows(q(".bw-controls"), values, () => later());
    later(0);
  };
  modal(`<h2>${E.head("a blocky prop", "🧱 Make blocky props")}</h2>
    ${tabBar([["recipe", "Pick a prop"], ["blocks", "Block by block"]], "recipe", { attr: "m", cls: "imp-tabs dc-tabs", label: "Ways to make a prop" })}
    <div class="bw-pane" data-p="recipe"><div class="row" style="gap:6px;flex-wrap:wrap;margin-bottom:8px">${["All", ...BW_GROUPS].map((g) => `<button type="button" class="bw-card bw-grp ${g === "All" ? "on" : ""}" data-g="${esc(g)}"><b>${esc(g)}</b></button>`).join("")}</div>
      <div class="row" style="gap:18px;flex-wrap:wrap;align-items:flex-start"><div style="flex:1;min-width:min(280px,100%)"><label>Prop<br><select class="bw-recipe" style="width:100%">${optionsOf()}</select></label><div class="muted bw-what" style="font-size:var(--size-note);margin:6px 0"></div><div class="bw-controls"></div>
        <div class="row" style="gap:8px;margin-top:8px"><button type="button" class="ghost small bw-random">🎲 Surprise me</button><button type="button" class="ghost small bw-reset">Start again</button></div></div>
        <div style="width:360px;max-width:100%"><canvas class="bw-view" width="360" height="360" style="width:100%;border-radius:12px;background:var(--panel2)"></canvas><div class="bw-angles">${p3AngleBar(seen)}</div><div class="muted bw-state" style="font-size:var(--size-small)"></div></div></div>
      </div>
    <div class="bw-pane" data-p="blocks" hidden></div>
    <details class="po-sec bw-pics"><summary>Pictures and text on it</summary><div class="bw-picdesk"></div></details>
    <div class="muted bw-note" role="status" style="font-size:var(--size-small);margin-top:8px"></div>
    ${detailsBoard({ name: "", nameCls: "bw-name", ...(E.vr ? E.board : { ...(E.x ? E.board : { tags: "", about: "" }), own: bwPropTags(recipe?.group), extra: p3vField(E.x) }), buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="bw-go" data-tip="Keeps it in the library's Images as a 3D thing for your scenes">${E.x ? E.save : "💾 Save as a 3D thing"}</button>` })}`,
  () => true, { cls: "wide xwide", nodirty: true, onClose: () => { live = false; desk?.stop(); refresh(true); } });
  wireTagEditors(root()); const cardPic = E.vr ? null : p3vWire(root(), { x: E.x });
  const note = (t) => { q(".bw-note").textContent = t; };
  const pics = E.x ? poListOf(opts.buffer) : []; let desk = null;   // (made in 3D only once this part is opened; the prop as it is now is asked for each time)
  const propNow = () => (way === "blocks" ? blocks?.prop(true) : bwMake(recipe, values));
  q(".bw-pics").ontoggle = (e) => { if (!e.target.open) { desk?.stop(); desk = null; return; } desk = poDesk(q(".bw-picdesk"), { list: pics, model: async () => { const p = propNow(); return p ? bwGlb(bwMeshProp(p), await bwAtlasPng(), "prop") : null; } }); };
  let way = "recipe", blocks = null;   // (the name, tags and Save button at the bottom are for whichever way is open)
  $$(".re-tab[data-m]", root()).forEach((b) => b.onclick = () => {
    $$(".re-tab[data-m]", root()).forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-selected", String(x === b)); }); $$(".bw-pane", root()).forEach((p) => { p.hidden = p.dataset.p !== b.dataset.m; }); way = b.dataset.m; ownTags(); desk?.fresh();
    if (q(".bw-name").dataset.auto === "1") q(".bw-name").value = way === "blocks" ? "My blocky prop" : recipe.name;
    if (b.dataset.m === "blocks" && !q('[data-p="blocks"]').dataset.ready) { q('[data-p="blocks"]').dataset.ready = "1"; blocks = bwBlockEditor(q('[data-p="blocks"]'), { note, start: kept, alive: () => live, changed: () => desk?.fresh() }); }
  });
  $$(".bw-grp", root()).forEach((b) => b.onclick = () => { group = b.dataset.g; $$(".bw-grp", root()).forEach((x) => x.classList.toggle("on", x === b)); q(".bw-recipe").innerHTML = optionsOf(); recipe = bwPropById(q(".bw-recipe").value) || recipe; pickRecipe(); });
  q(".bw-recipe").onchange = () => { recipe = bwPropById(q(".bw-recipe").value); pickRecipe(); };
  p3AngleWire(q(".bw-angles"), seen, () => { clearTimeout(looked); looked = setTimeout(preview, 60); }); let looked = 0;
  suggestName(q(".bw-name"));
  q(".bw-reset").onclick = () => pickRecipe(true);
  q(".bw-random").onclick = () => {
    for (const p of recipe.params || []) values[p.key] = p.type === "choice" ? p.options[Math.floor(Math.random() * p.options.length)] : Math.min(p.max, p.min + Math.round((Math.random() * (p.max - p.min)) / p.step) * p.step);
    q(".bw-controls").innerHTML = settingRows(recipe.params || [], values, { number: false }); $$("[data-k]", q(".bw-controls")).forEach((el) => el.oninput = el.onchange = () => { values[el.dataset.k] = el.type === "range" ? Number(el.value) : el.value; if (el.nextElementSibling?.tagName === "OUTPUT") el.nextElementSibling.textContent = el.value; later(); }); later(0);
  };
  q(".bw-go").onclick = async (e) => {
    const name = q(".bw-name").value.trim(); if (!name) { toast("Give the prop a name first."); return; }
    const prop = way === "blocks" ? blocks?.prop() : bwMake(recipe, values), d = detailsOf(root()); if (!prop) return;
    e.target.disabled = true; note("Saving it…"); const made = way === "blocks" ? null : { recipe: recipe.id, values };
    if (E.x) { const im = await p3SaveMade(root(), cardPic, E, await bwPropGlb(prop, name, pics, made), name, { always: bwPropTags() }); e.target.disabled = false; note(""); if (im) { MODAL.dirty = false; $("#modal").close(); } return; }
    const im = await bwSaveProp(prop, name, d.tags, d.about, pics, made);
    if (im) await cardPic.save(im.id);
    e.target.disabled = false; note(im ? `✓ “${name}” is in the library's Images (3D). Make another, or Close.` : "");
    if (im) toast(`“${name}” is in the library's Images (3D)`);
  };
  if (E.x) q(".bw-name").value = E.name; pickRecipe(!!E.x, opts.made?.values);
  if (kept) $('.re-tab[data-m="blocks"]', root()).click();   // built block by block: it opens there, as it was
}

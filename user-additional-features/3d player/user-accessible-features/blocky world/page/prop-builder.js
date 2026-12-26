// Blocky world: 🧱 Make blocky props (2026-12-25; wider the same day, owner: "a lot of things can be made, like the 3D prop maker"). Two ways in one
// window: Pick a prop (more than 60 recipes in five groups, each with its own sliders and choices, seen as you change them), Block by block (a grid
// you paint layer by layer: prop-editor.js). Whole sets of props (Village, Forest…) are Studio packs, not part of this window. A prop is saved as a 3D thing (tagged
// blocky prop) that the 3D player shows like any model. Names start with bw.

const BW_PROP_VIEW = { turn: 32, tilt: 12, spin: 0 };   // a prop is seen from a corner above, so its depth shows (its View angle changes that)

let BW_PNG = null;
async function bwAtlasPng() { return BW_PNG ||= await (await canvasPng(bwAtlas())).arrayBuffer(); }
/** Save a prop ({cells, boxes}) as a 3D thing in Library → Images (3D); the picture, or null. */
async function bwSaveProp(prop, name, extraTags = [], about = "") {
  const player = needAddOn("3d-player"); if (!player) return null;
  const png = await bwAtlasPng(), glb = bwGlb(bwMeshProp(prop), png, name);
  const im = await player.import(new File([glb], `${name.replace(/[^\w -]+/g, "").trim() || "prop"}.glb`, { type: "model/gltf-binary" }), name, { view: BW_PROP_VIEW });
  if (!im) return null;
  const tags = [...new Set([...(im.tags || []), "blocky prop", "prop", ...extraTags])].slice(0, 12);
  await call("POST", `images/${im.id}`, { tags: tags.join(", "), ...(about ? { description: about } : {}) }).catch(() => showError(`“${name}” was added, but its “blocky prop” tag couldn't be set.`));
  return { ...im, tags };
}

async function bwPropsBuilder() {
  if (!needAddOn("3d-player")) return;
  let live = true, group = "All", recipe = BW_PROPS[0], values = {}, angle = 36, timer = 0, busy = false, again = false;
  const root = () => $("#modal-body"), q = (c) => $(c, root());
  const optionsOf = () => (group === "All" ? BW_GROUPS : [group]).map((g) => `<optgroup label="${esc(g)}">${BW_PROPS.filter((p) => p.group === g).map((p) => `<option value="${esc(p.id)}" ${p === recipe ? "selected" : ""}>${esc(p.name)}</option>`).join("")}</optgroup>`).join("");
  const controls = () => (recipe.params || []).map((p) => p.type === "choice"
    ? `<label class="p3-row">${esc(p.label)}<select data-k="${esc(p.key)}">${p.options.map((o) => `<option${o === values[p.key] ? " selected" : ""}>${esc(o)}</option>`).join("")}</select></label>`
    : `<label class="p3-row">${esc(p.label)}<input type="range" data-k="${esc(p.key)}" min="${p.min}" max="${p.max}" step="${p.step}" value="${values[p.key]}"><output>${values[p.key]}</output></label>`).join("");
  const preview = async () => {
    if (busy) { again = true; return; }
    busy = true; again = false; q(".bw-state").textContent = "Making it…";
    try {
      const prop = bwMake(recipe, values), cv = await bwThumb(prop, 360, angle);
      if (live) { const c = q(".bw-view"); c.getContext("2d").clearRect(0, 0, 360, 360); c.getContext("2d").drawImage(cv, 0, 0); q(".bw-state").textContent = `${prop.cells.length + (prop.boxes || []).length} parts`; }
    } catch (e) { q(".bw-state").textContent = "✗ " + String(e.message || e).slice(0, 160); }
    finally { busy = false; if (again && live) preview(); }
  };
  const later = (ms = 200) => { clearTimeout(timer); timer = setTimeout(preview, ms); };
  const pickRecipe = (keepName) => {
    values = bwDefaults(recipe); q(".bw-what").textContent = recipe.what || ""; q(".bw-controls").innerHTML = controls();
    if (!keepName) { q(".bw-name").value = recipe.name; q(".bw-name").dataset.auto = "1"; }
    $$("[data-k]", q(".bw-controls")).forEach((el) => el.oninput = el.onchange = () => { values[el.dataset.k] = el.type === "range" ? Number(el.value) : el.value; if (el.nextElementSibling?.tagName === "OUTPUT") el.nextElementSibling.textContent = el.value; later(); });
    later(0);
  };
  modal(`<h2>🧱 Make blocky props</h2>
    ${tabBar([["recipe", "Pick a prop"], ["blocks", "Block by block"]], "recipe", { attr: "m", cls: "imp-tabs dc-tabs", label: "Ways to make a prop" })}
    <div class="bw-pane" data-p="recipe"><div class="row" style="gap:6px;flex-wrap:wrap;margin-bottom:8px">${["All", ...BW_GROUPS].map((g) => `<button type="button" class="bw-card bw-grp ${g === "All" ? "on" : ""}" data-g="${esc(g)}"><b>${esc(g)}</b></button>`).join("")}</div>
      <div class="row" style="gap:18px;flex-wrap:wrap;align-items:flex-start"><div style="flex:1;min-width:min(280px,100%)"><label>Prop<br><select class="bw-recipe" style="width:100%">${optionsOf()}</select></label><div class="muted bw-what" style="font-size:var(--size-note);margin:6px 0"></div><div class="bw-controls"></div>
        <div class="row" style="gap:8px;margin-top:8px"><button type="button" class="ghost small bw-random">🎲 Surprise me</button><button type="button" class="ghost small bw-reset">Start again</button></div></div>
        <div style="width:360px;max-width:100%"><canvas class="bw-view" width="360" height="360" style="width:100%;border-radius:12px;background:var(--panel2)"></canvas><label class="p3-row">Turn <input type="range" class="bw-turn" min="0" max="360" value="36"></label><div class="muted bw-state" style="font-size:var(--size-small)"></div></div></div>
      </div>
    <div class="bw-pane" data-p="blocks" hidden></div>
    <div class="muted bw-note" role="status" style="font-size:var(--size-small);margin-top:8px"></div>
    ${detailsBoard({ name: "", nameCls: "bw-name", tags: "", about: "", extra: p3vField(null), note: "“blocky prop” and its group are added to the tags by themselves.", buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="bw-go" data-tip="Keeps it in the library's Images as a 3D thing for your scenes">💾 Save as a 3D thing</button>` })}`,
  () => true, { cls: "wide xwide", nodirty: true, onClose: () => { live = false; refresh(true); } });
  wireTagEditors(root()); const cardPic = p3vWire(root());
  const note = (t) => { q(".bw-note").textContent = t; };
  let way = "recipe", blocks = null;   // (the name, tags and Save button at the bottom are for whichever way is open)
  $$(".re-tab[data-m]", root()).forEach((b) => b.onclick = () => {
    $$(".re-tab[data-m]", root()).forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-selected", String(x === b)); }); $$(".bw-pane", root()).forEach((p) => { p.hidden = p.dataset.p !== b.dataset.m; }); way = b.dataset.m;
    if (q(".bw-name").dataset.auto === "1") q(".bw-name").value = way === "blocks" ? "My blocky prop" : recipe.name;
    if (b.dataset.m === "blocks" && !q('[data-p="blocks"]').dataset.ready) { q('[data-p="blocks"]').dataset.ready = "1"; blocks = bwBlockEditor(q('[data-p="blocks"]'), { note, alive: () => live }); }
  });
  $$(".bw-grp", root()).forEach((b) => b.onclick = () => { group = b.dataset.g; $$(".bw-grp", root()).forEach((x) => x.classList.toggle("on", x === b)); q(".bw-recipe").innerHTML = optionsOf(); recipe = bwPropById(q(".bw-recipe").value) || recipe; pickRecipe(); });
  q(".bw-recipe").onchange = () => { recipe = bwPropById(q(".bw-recipe").value); pickRecipe(); };
  q(".bw-turn").oninput = (e) => { angle = +e.target.value; later(120); };
  q(".bw-name").oninput = () => { q(".bw-name").dataset.auto = "0"; };
  q(".bw-reset").onclick = () => pickRecipe(true);
  q(".bw-random").onclick = () => {
    for (const p of recipe.params || []) values[p.key] = p.type === "choice" ? p.options[Math.floor(Math.random() * p.options.length)] : Math.min(p.max, p.min + Math.round((Math.random() * (p.max - p.min)) / p.step) * p.step);
    q(".bw-controls").innerHTML = controls(); $$("[data-k]", q(".bw-controls")).forEach((el) => el.oninput = el.onchange = () => { values[el.dataset.k] = el.type === "range" ? Number(el.value) : el.value; if (el.nextElementSibling?.tagName === "OUTPUT") el.nextElementSibling.textContent = el.value; later(); }); later(0);
  };
  q(".bw-go").onclick = async (e) => {
    const name = q(".bw-name").value.trim(); if (!name) { toast("Give the prop a name first."); return; }
    const prop = way === "blocks" ? blocks?.prop() : bwMake(recipe, values), d = detailsOf(root()); if (!prop) return;
    e.target.disabled = true; note("Saving it…");
    const im = await bwSaveProp(prop, name, [way === "blocks" ? "block by block" : recipe.group.toLowerCase(), ...d.tags], d.about);
    if (im) await cardPic.save(im.id);
    e.target.disabled = false; note(im ? `✓ “${name}” is in the library's Images (3D). Make another, or Close.` : "");
    if (im) toast(`“${name}” is in the library's Images (3D)`);
  };
  pickRecipe();
}

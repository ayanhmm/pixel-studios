// Blocky characters: the builder and its Workshop page (2026-12-25). Pick a kind of body (a person, a four-legged animal, a stalker),
// a look (colours painted by the studio) or, for a person, a skin of your own; the live preview is the 3D player's. Save makes a .glb
// (blocky-glb.js) and adds it to Library → Images through the 3D player's import, tagged "blocky character"; what it was made from
// is kept inside the file, so ✎ Edit opens it again. Registers ADDONS["blocky-characters"]. Names start with bk.

const BK_FIELDS = {
  toy: TY_FIELDS,
  person: [["skin", "Skin"], ["hair", "Hair"], ["eyes", "Eyes"], ["shirt", "Shirt"], ["pants", "Trousers"], ["shoes", "Shoes"]],
  animal: [["body", "Body"], ["belly", "Belly"], ["head", "Head"], ["snout", "Snout"], ["legs", "Legs"], ["eyes", "Eyes"], ["accent", "Spots and hooves"]],
  stalker: [["body", "Body"], ["head", "Head"], ["legs", "Legs"], ["eyes", "Eyes and mouth"], ["accent", "Speckles"]],
};
// The builder's side menu (2026-12-26, owner). Your skin is for a person only.
const BK_TABS = [["type", "person", "Body"], ["look", "shirt", "Look"], ["colours", "palette", "Colours"], ["skin", "upload", "Your skin"], ["pictures", "photo", "Pictures and text"]];
const bkLooksOf = (type) => (type === "toy" ? TY_LOOKS : type === "person" ? BK_LOOKS : BK_CREATURE_LOOKS[type] || []);
const bkLook = (type, id) => bkLooksOf(type).find((l) => l.id === id) || bkLooksOf(type)[0];
const bkColors = (type, look) => Object.fromEntries(BK_FIELDS[type].map(([k]) => [k, look[k]]));

const bkStyleTag = (st) => (st.type === "toy" ? ["toy style"] : []);
/** The skin a builder state paints (before the pictures on the body), what the character is made from (kept in the .glb), and the .glb itself. */
const bkSkinOf = (st) => (st.mode === "upload" && st.upload && st.type === "person") ? st.upload : st.type === "person" ? bkPaint({ ...st.colors, hairStyle: st.hairStyle, slim: st.slim }) : bkPaintCreature(st.type, { ...st.colors, spots: st.spots, speckle: st.speckle });
const bkSpecOf = (st) => ({ name: st.name, ...(st.type === "toy" ? { toy: st.toy } : {}), type: st.type, look: st.look, colors: st.colors, hairStyle: st.hairStyle, slim: (st.type === "person" || st.type === "toy") && st.slim, spots: st.spots, speckle: st.speckle, mode: st.mode, outer: st.outer, eyeRow: st.eyeRow, mouthRow: st.mouthRow, ...(st.decals.length ? { decals: st.decals, ...(st.mode === "upload" && st.upload ? { baseSkin: st.upload.toDataURL("image/png") } : {}) } : {}) });
async function bkGlbOf(st) { const cur = bkSpecOf(st), skin = await bkApplyDecals(st.type === "toy" ? await tySkinOf(st) : bkSkinOf(st), cur), png = await (await canvasPng(skin)).arrayBuffer(); return st.type === "toy" ? tyBuild({ png, spec: cur }) : bkBuild({ skin, png, spec: cur }); }   // (pictures on the body, blocky-decals.js, are painted into the skin)

/** Make a blocky character without the window (Auto-pilot's and MCP's way, and any script's): input {name, type (person|animal|stalker|toy), look, colors {key: "#rrggbb"}, hairStyle, slim, spots, outer, a toy's face, hat, shirt, trousers, back,
 *  pictures: [{image (a picture's id in Library → Images), spot (bkSpots' id, e.g. "body.front"), size, x, y, stretch, flip, raised}]}; extra {tags}. → the saved picture (its model, tagged blocky character, 3d character). */
async function bkMake(input, extra = {}) {
  const player = ADDONS["3d-player"]; if (!player) throw new Error("the 3D player add-on isn't here");
  const type = BK_TYPES.some(([k]) => k === (input.type || "person")) ? input.type || "person" : null; if (!type) throw new Error(`type is one of ${BK_TYPES.map(([k]) => k).join(", ")}`);
  const look = bkLook(type, input.look), colors = { ...bkColors(type, look), ...(input.colors || {}) };
  for (const [k, v] of Object.entries(colors)) if (!BK_FIELDS[type].some(([f]) => f === k) || !/^#[0-9a-f]{6}$/i.test(v)) throw new Error(`colour “${k}” must be one of ${BK_FIELDS[type].map(([f]) => f).join(", ")} with a #rrggbb colour`);
  const st = { name: String(input.name || "My blocky character").slice(0, 80), type, look: look.id, colors, hairStyle: input.hairStyle || look.hairStyle || "short", slim: input.slim ?? !!look.slim, spots: input.spots ?? !!look.spots, speckle: look.speckle,
    mode: "paint", upload: null, outer: input.outer !== false, eyeRow: 4, mouthRow: 6, decals: [], ...(type === "toy" ? { toy: tyToy(input, look) } : {}) };
  if (type === "toy" && !TY_HAIR.some(([id]) => id === st.hairStyle)) throw new Error(`hairStyle is one of ${TY_HAIR.map(([id]) => id).join(", ")}`);
  for (const d of (input.pictures || []).slice(0, BK_DECAL_MAX)) {
    const im = d.words ? { name: "Text" } : (S.images || []).find((x) => x.id === d.image); if (!d.words && !im?.url) throw new Error(`picture ${d.image} isn't in Library → Images`);
    const spot = d.spot || bkSpotFirst(st); if (!bkSpotOk(st, spot)) throw new Error(`“${spot}” isn't a place on a ${type}: ${bkSpots(st).map((x) => x.id).join(", ")}`);
    st.decals.push({ spot, ...(d.words ? { words: poWordsClean(d.words), ...bkDecalWords(d.words) } : await bkDecalLoad(`/${im.url}`)), size: d.size ?? 70, x: d.x ?? 0, y: d.y ?? 0, stretch: !!d.stretch, flip: !!d.flip, raised: d.raised ?? (type === "person" && st.outer), name: im.name });
  }
  const glb = await bkGlbOf(st), im = await player.import(new File([glb], `${st.name}.glb`, { type: "model/gltf-binary" }), st.name);
  if (!im) throw new Error("it couldn't be saved");
  const tags = [...new Set([...(im.tags || []), "blocky character", "3d character", ...bkStyleTag(st), ...(st.decals.length ? ["custom character"] : []), ...(extra.tags || [])])].slice(0, 12);
  await call("POST", `images/${im.id}`, { tags: tags.join(", ") });
  im.tags = tags;
  return im;
}

async function bkBuilder(opts = {}) {
  const player = needAddOn("3d-player");
  if (!player) return;
  const E = p3EditOf(opts), editing = E.x;   // (the thing itself, or one of its variants)
  let was = null;
  if (E.from?.model) was = bkRead(await fetch(`/user-data/${E.from.model}`).then((r) => r.arrayBuffer()).catch(() => new ArrayBuffer(0)));
  const kept = was?.spec || {}, look0 = bkLook(kept.type || "person", kept.look);
  const st = { name: E.name || "My blocky character", type: kept.type || "person", look: look0.id, colors: kept.colors || bkColors(kept.type || "person", look0), hairStyle: kept.hairStyle || look0.hairStyle || "short",
    slim: kept.slim ?? !!look0.slim, spots: kept.spots ?? !!look0.spots, mode: kept.mode || "paint", upload: null, decals: Array.isArray(kept.decals) ? kept.decals.filter((d) => d && typeof d.src === "string" && typeof d.spot === "string").slice(0, BK_DECAL_MAX) : [], outer: kept.outer !== false, eyeRow: kept.eyeRow ?? 4, mouthRow: kept.mouthRow ?? 6, speckle: kept.speckle ?? look0.speckle };
  if (st.type === "toy") st.toy = tyKept(kept.toy, look0);
  if (kept.mode === "upload" && (kept.baseSkin || was?.png)) { const img = new Image(), url = kept.baseSkin || URL.createObjectURL(new Blob([was.png], { type: "image/png" })); img.src = url; await img.decode().catch(() => {}); if (!kept.baseSkin) URL.revokeObjectURL(url); try { st.upload = bkFromImage(img); } catch { st.mode = "paint"; } }
  const view = {};
  let skinFile = null, stage = null, built = null, live = true, timer = 0, tab = st.type === "toy" ? "look" : "type";
  const styles = { [st.type === "toy" ? "toy" : "pixel"]: null };   // (each style keeps what was chosen, so looking at the other one loses nothing)
  const root = () => windowWith(".bk-sided");
  const note = (t) => { const n = $(".bk-note", root()); if (n) n.textContent = t; };
  const make = () => bkGlbOf(st);
  const show = oneAtATime(async () => {
    note("Making the body…");
    try {
      built = await make();
      if (!live) return;
      const host = $(".bk-view", root());
      stage?.dispose(); stage = null;
      const ns = await PS3D.stage(host, { buffer: built.slice(0), still: true, fill: true });
      if (!live) { ns?.dispose(); return; }
      stage = ns;
      stage.set({ still: true, ...view }); stage.seek(0);
      PS3D.orbit(host, view, () => { stage?.set(view); stage?.seek(0); });
      note(`${stage.info.bones} bones · ${(built.byteLength / 1e3).toFixed(0)} KB. It will be a picture in Library → Images.`);
    } catch (e) { note("The body couldn't be made: " + String(e.message || e).slice(0, 200)); }
  }, () => live);
  const changed = () => { clearTimeout(timer); timer = setTimeout(show, 200); };
  const swatch = (l) => `<span class="bk-sw">${["skin", "body", "shirt"].concat(["pants", "legs"]).filter((k) => l[k]).slice(0, 3).map((k) => `<i style="background:${esc(l[k])}"></i>`).join("")}</span>`;
  const tabs = () => st.type === "toy" ? TY_TABS : BK_TABS.filter(([k]) => k !== "skin" || st.type === "person");
  const nav = () => tabBar(tabs().map(([k, ic, l]) => [k, sideTab(ic, l, k === "pictures" ? st.decals.length : 0)]), tab, { attr: "bktab", cls: "mk-side", label: "Parts of the builder", navAttrs: 'data-head="Character"' });
  const styleBar = () => tabBar([["pixel", "Pixel style"], ["toy", "Toy style"]], st.type === "toy" ? "toy" : "pixel", { attr: "bkstyle", cls: "bk-styles", label: "Style of character" });
  const toStyle = (k) => {
    const now = st.type === "toy" ? "toy" : "pixel"; if (k === now) return;
    const KEEP = ["type", "look", "colors", "hairStyle", "slim", "spots", "speckle", "mode", "upload", "toy", "decals"]; styles[now] = { ...Object.fromEntries(KEEP.map((x) => [x, st[x]])), tab };
    const type = k === "toy" ? "toy" : "person", l = bkLooksOf(type)[0];
    const { tab: at, ...was2 } = styles[k] || { type, look: l.id, colors: bkColors(type, l), hairStyle: l.hairStyle, slim: !!l.slim, spots: false, speckle: undefined, mode: "paint", upload: null, toy: l.toy && { ...l.toy }, decals: st.decals.map((d) => ({ ...d })), tab: k === "toy" ? "look" : "type" };
    Object.assign(st, was2); st.decals = st.decals.filter((d) => bkSpotOk(st, d.spot)); tab = at; $(".bk-stylebar", root()).innerHTML = styleBar(); redraw(); changed(); $(`[data-bkstyle="${k}"]`, root())?.focus();
  };
  const body = () => (st.type === "toy" && tyPanel(st, tab)) || ({
    type: `<h4>Kind of body</h4><div class="bk-cards">${BK_TYPES.filter(([k]) => k !== "toy").map(([k, n]) => `<button type="button" class="bk-card ${st.type === k ? "on" : ""}" aria-pressed="${st.type === k}" data-type="${k}"><b>${esc(n)}</b></button>`).join("")}</div>${st.type === "person" ? `<label class="check" style="margin-top:6px"><input type="checkbox" role="switch" class="bk-slim" ${st.slim ? "checked" : ""}> Slim arms</label>` : ""}`,
    look: `<h4>Look</h4><div class="bk-cards">${bkLooksOf(st.type).map((l) => `<button type="button" class="bk-card ${st.look === l.id && st.mode === "paint" ? "on" : ""}" aria-pressed="${st.look === l.id && st.mode === "paint"}" data-look="${esc(l.id)}">${swatch(l)}<b>${esc(l.name)}</b></button>`).join("")}</div>`,
    colours: `<h4>Colours</h4><div class="bk-cols">${BK_FIELDS[st.type].map(([k, n]) => `<label class="bk-col"><span>${esc(n)}</span><input type="color" data-c="${k}" value="${esc(st.colors[k] || "#888888")}"></label>`).join("")}</div>
    ${st.type === "person" ? `<div class="row" style="gap:14px;margin-top:6px;flex-wrap:wrap"><label style="margin:0">Hair <select class="bk-hair">${["short", "long", "none"].map((h) => `<option value="${h}" ${st.hairStyle === h ? "selected" : ""}>${h}</option>`).join("")}</select></label></div>` : ""}
    ${st.type === "animal" ? `<label class="check"><input type="checkbox" role="switch" class="bk-spots" ${st.spots ? "checked" : ""}> Spots</label>` : ""}`,
    skin: `<h4>Your own skin</h4><div class="muted" style="font-size:var(--size-small)">A 64×64 picture in the usual blocky-world layout (an older 64×32 one works too). A picture of another size opens a window to crop and resize it. Use only skins you made or are allowed to use: the studio keeps none of anyone else's.</div>
      <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><button type="button" class="ghost small bk-pick">⬆ Choose a skin picture</button><input type="file" class="bk-file" accept="image/png,image/jpeg,image/webp" hidden>${st.mode === "upload" && st.upload ? `<span class="badge ready">your skin is on</span>${skinFile ? `<button type="button" class="ghost small bk-fit" data-tip="Choose again which part of your picture is used, and its size">Crop or resize…</button>` : ""}<button type="button" class="ghost small bk-paint">Use a painted look instead</button>` : ""}</div>
      ${st.mode === "upload" && st.upload ? `<div class="row" style="gap:14px;margin-top:6px;flex-wrap:wrap"><label class="check" style="margin:0"><input type="checkbox" role="switch" class="bk-outer" ${st.outer ? "checked" : ""}> Outer layer (hat, jacket…)</label>
        <label style="margin:0" data-tip="Which row of the face the eyes are on (1 is the top row), so blinking covers them">Eyes row <input type="number" class="bk-eye" min="1" max="5" value="${st.eyeRow}" style="width:60px"></label>
        <label style="margin:0" data-tip="Which row the mouth is on, so talking opens it">Mouth row <input type="number" class="bk-mouth" min="2" max="6" value="${st.mouthRow}" style="width:60px"></label></div>` : ""}`,
    pictures: `<div class="bk-dpart">${bkDecalsHtml(st)}</div>`,
  })[tab];
  modal(`<h2>${E.head("a blocky character", "🧱 Build a blocky character")}</h2>
    <div class="muted" style="font-size:var(--size-small);margin-bottom:6px">Our own blocky designs, in the style of blocky-world and toy-figure videos. Not any game's models, skins or faces.</div>
    <div class="bk-stylebar">${styleBar()}</div>
    <div class="mk-sided bk-sided">${nav()}
    ${besidePreview(`<div class="bk-view" role="img" aria-label="Live 3D preview of the character" style="width:230px;height:380px"></div><div class="muted bk-note" role="status" aria-live="polite" style="font-size:var(--size-small);margin-top:6px;max-width:230px"></div>
        <div class="row" style="gap:6px;margin-top:6px;flex-wrap:wrap"><button type="button" class="ghost small bk-try" data-f="blink">👁 Blink</button><button type="button" class="ghost small bk-try" data-f="mouthOpen">👄 Mouth</button>${[["smile", "Smile"], ["angry", "Angry"], ["surprised", "Surprised"], ["worried", "Worried"]].map(([f, n]) => `<button type="button" class="ghost small bk-try" data-f="${f}">${n}</button>`).join("")}<button type="button" class="ghost small bk-try" data-f="">Normal</button></div>`, `<div class="bk-body">${body()}</div>`)}</div>
    ${detailsBoard({ name: st.name, nameCls: "bk-name", ...(E.vr ? E.board : { tags: (editing?.tags || ["character"]).join(", "), about: editing?.description || "", extra: player.previewField(editing, { shot: true }), note: "“blocky character” and “3d character” are always kept: this page finds your characters by them." }),
      buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button value="save" data-save class="bk-save">${editing ? E.save : "Save to library"}</button>` })}`,
  async () => {
    if (!built) { toast("Wait a moment: the body is still being made."); return false; }
    const name = ($(".bk-name", root()).value || "My blocky character").trim().slice(0, 80), d = detailsOf(root());
    st.name = name; $(".bk-save", root()).disabled = true;
    let im = null;
    try {
      const glb = await make();
      im = await player.import(new File([glb], `${name}.glb`, { type: "model/gltf-binary" }), name, E.into);
    } catch (e) { showError("It couldn't be saved: " + String(e.message || e).slice(0, 200)); }
    if (!im) { $(".bk-save", root())?.removeAttribute("disabled"); return false; }
    if (E.vr) { toast(`The variant “${name}” of “${editing.name}” is saved`); return true; }
    // (the page lists a blocky character by its tag: if it can't be set, keepDetails says so)
    const kept = await keepDetails("images", im, d, { edit: !!editing, always: ["blocky character", "3d character", "3d", ...bkStyleTag(st), ...(st.decals.length ? ["custom character"] : [])] });
    await preview.save(im.id);
    if (kept) toast(`“${name}” saved to the library's Images`);
    return true;
  }, { cls: "wide xwide", nodirty: true, onClose: () => { live = false; clearTimeout(timer); stage?.dispose(); stage = null; refresh(true); } });
  wireTagEditors(root()); const preview = E.vr ? null : player.previewWire(root(), { x: editing, shot: () => player.previewShot(stage) });
  const redraw = () => { const r = root(); $(".bk-sided > .mk-side", r).outerHTML = nav(); $(".bk-body", r).innerHTML = body(); wire(); };
  const wire = () => {
    const r = $(".bk-body", root()).closest("#modal-body");
    $$("[data-bktab]", r).forEach((b) => b.onclick = () => { tab = b.dataset.bktab; redraw(); $(`[data-bktab="${tab}"]`, root())?.focus(); });
    $$("[data-bkstyle]", r).forEach((b) => b.onclick = () => toStyle(b.dataset.bkstyle));
    if (st.type === "toy") tyPanelWire($(".bk-body", root()), st, redraw, changed);
    $$("[data-type]", r).forEach((b) => b.onclick = () => { st.type = b.dataset.type; st.decals = st.decals.filter((d) => bkSpotOk(st, d.spot)); const l = bkLooksOf(st.type)[0]; Object.assign(st, { look: l.id, colors: bkColors(st.type, l), hairStyle: l.hairStyle || "short", slim: !!l.slim, spots: !!l.spots, speckle: l.speckle, mode: "paint" }); redraw(); changed(); });
    $$("[data-look]", r).forEach((b) => b.onclick = () => { const l = bkLook(st.type, b.dataset.look); Object.assign(st, { look: l.id, colors: bkColors(st.type, l), hairStyle: l.hairStyle || st.hairStyle, slim: l.slim ?? st.slim, spots: !!l.spots, speckle: l.speckle, mode: "paint" }); redraw(); changed(); });
    $$("[data-c]", r).forEach((i) => i.oninput = () => { st.colors[i.dataset.c] = i.value; st.mode = "paint"; changed(); });
    const on = (sel, f) => { const e = $(sel, r); if (e) e.onchange = () => { f(e); changed(); }; };
    on(".bk-slim", (e) => { st.slim = e.checked; }); on(".bk-hair", (e) => { st.hairStyle = e.value; st.mode = "paint"; }); on(".bk-spots", (e) => { st.spots = e.checked; });
    on(".bk-outer", (e) => { st.outer = e.checked; }); on(".bk-eye", (e) => { st.eyeRow = Math.max(1, Math.min(5, Math.round(+e.value) || 4)); e.value = st.eyeRow; }); on(".bk-mouth", (e) => { st.mouthRow = Math.max(2, Math.min(6, Math.round(+e.value) || 6)); e.value = st.mouthRow; });
    $(".bk-paint", r) && ($(".bk-paint", r).onclick = () => { st.mode = "paint"; redraw(); changed(); });
    $(".bk-pick", r) && ($(".bk-pick", r).onclick = () => $(".bk-file", r).click());
    // a picture of another size isn't refused: the core's crop window opens over this one (dialogs/picture-fit.js); Cancel there changes nothing
    const fitSkin = async () => { const cv = await pictureFit(skinFile, BK_SKIN_FIT); if (cv) wearSkin(cv); }, wearSkin = (pic) => { st.upload = bkFromImage(pic); st.mode = "upload"; redraw(); changed(); };
    const said = (err) => showError(String(err.message || "That picture couldn't be read as a skin."));
    $(".bk-file", r) && ($(".bk-file", r).onchange = async (e) => {
      const f = e.target.files[0]; e.target.value = ""; if (!f) return;
      try { const img = await chosenPicture(f); skinFile = f; if (bkSkinFits(img)) wearSkin(img); else await fitSkin(); } catch (err) { said(err); }
    });
    $(".bk-fit", r) && ($(".bk-fit", r).onclick = () => fitSkin().catch(said));
    if (tab === "pictures") bkDecalsWire(r, st, redraw, changed);
    $$(".bk-try", r).forEach((b) => b.onclick = () => { if (!stage) return; stage.seek(0); stage.scene.traverse((o) => { if (o.morphTargetInfluences) { const i = o.morphTargetDictionary?.[b.dataset.f]; o.morphTargetInfluences.fill(0); if (i != null) o.morphTargetInfluences[i] = 1; } }); stage.renderer.render(stage.scene, stage.camera); });
  };
  wire(); show();
}

function bkPage(main) {
  const mine = (S.images || []).filter((x) => (x.tags || []).includes("blocky character"));
  const card = (m) => madeCard(m, { actions: cardButtons([["bk-edit", "✎ Edit"]]) });
  const list = workshopCards("blocky-characters", mine, { card, fields: [["preview", "Picture"], ["actions", "Edit button"]], empty: "Nothing yet: 🧱 Build a blocky character.", placeholder: "Search your blocky characters…" });
  workshopPage(main, { title: "🧱 Blocky character maker", buttons: [{ cls: "bk-new", label: "🧱 Build a blocky character", run: () => bkBuilder() }],
    credit: "Our own designs, in the style of blocky-world and toy-figure videos. Not any game's models, skins or faces.",
    about: "Two styles: pixel (a person, a four-legged animal or a stalker, from colours or a skin of your own) and toy (a smooth, rounded person with drawn faces, 3D hair, hats and clothes). Put your own pictures on the clothes and body. Each becomes a 3D model in Library → Images that the 3D player moves and makes talk and blink, like any 3D character.",
    list, items: mine, acts: { ".bk-edit": (m) => bkBuilder({ image: m }) } });
}

ADDONS["blocky-characters"] = { editsModel: (json, o) => (json.extras?.blocky ? () => bkBuilder(o) : null), build: bkBuilder, make: bkMake, spots: bkSpots, page: bkPage, sections: ["Build a blocky character"] };

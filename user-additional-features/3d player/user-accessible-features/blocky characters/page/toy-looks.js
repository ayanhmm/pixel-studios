// Toy-style characters: the ready looks, and the maker's own parts for them (2026-12-26, owner: "add ability to add roblox like characters … 2 top level tabs").
// The looks are our own: no brand's faces, clothes, colours or logos. Names start with ty.

const TY_FIELDS = [["skin", "Skin"], ["hair", "Hair"], ["shirt", "Shirt"], ["trim", "Second colour"], ["pants", "Trousers"], ["shoes", "Shoes"], ["hat", "Hat"], ["back", "On the back"]];
const TY_TABS = [["look", "person", "Look"], ["face", "face", "Face"], ["hair", "crown", "Hair and hat"], ["clothes", "shirt", "Clothes"], ["colours", "palette", "Colours"], ["pictures", "photo", "Pictures and text"]];
const TY_LISTS = { face: TY_FACES, hat: TY_HATS, shirt: TY_SHIRTS, trousers: TY_PANTS, back: TY_BACKS };
const TY_LOOKS = [
  ["skater", "Skater", "#e2b08a", "#6b3a1f", "#e4572e", "#fff1dc", "#33415c", "#f2f2f0", "#1f2a44", "#2a9d8f", "swept", ["smile", "none", "hoodie", "jeans", "none"]],
  ["student", "Student", "#8d5a3b", "#1c1512", "#2a6fbb", "#f6c344", "#3a3f4b", "#c0392b", "#f6c344", "#c0392b", "curly", ["grin", "none", "stripes", "plain", "backpack"]],
  ["popstar", "Pop star", "#f3c9a8", "#e35d9b", "#7b3ff2", "#ffd3ec", "#2b2140", "#ffffff", "#ffd23f", "#7b3ff2", "long", ["sweet", "headphones", "star", "sporty", "none"], true],
  ["boss", "Boss", "#c98d63", "#2b211c", "#2b2f3a", "#b3202c", "#2b2f3a", "#15161a", "#15161a", "#2b2f3a", "short", ["cool", "none", "suit", "plain", "none"]],
  ["hero", "Hero", "#d9a078", "#23202a", "#1f4fa8", "#f2b705", "#1a2f63", "#b3202c", "#b3202c", "#b3202c", "spiky", ["bold", "none", "star", "plain", "cape"]],
  ["builder", "Builder", "#e8b894", "#a5552a", "#3f6fa3", "#f2a33a", "#3f6fa3", "#5b3b22", "#f2c230", "#8a8f98", "short", ["cheeky", "cap", "dungarees", "plain", "none"]],
  ["explorer", "Explorer", "#6f4428", "#17110e", "#5f7a3a", "#e8dcb8", "#8a6a43", "#4a3322", "#5f7a3a", "#a4582a", "ponytail", ["smile", "headband", "jacket", "shorts", "backpack"], true],
  ["royal", "Royal", "#f1cdb0", "#d9a441", "#a3265c", "#f7d774", "#6d1a45", "#f7d774", "#f2c230", "#6d1a45", "bob", ["sweet", "crown", "long", "plain", "cape"], true],
  ["wizard", "Wizard", "#e6bd9a", "#d5d7de", "#4a3a9c", "#f7d774", "#332a6b", "#2a2140", "#4a3a9c", "#332a6b", "long", ["sleepy", "wizard", "long", "plain", "cape"]],
  ["winter", "Winter friend", "#f0c4a2", "#c65a2e", "#c0392b", "#f5efe2", "#3b5b52", "#6b4a2f", "#2f7f86", "#3b5b52", "buns", ["shocked", "beanie", "checked", "jeans", "none"], true],
].map(([id, name, skin, hair, shirt, trim, pants, shoes, hat, back, hairStyle, [face, hatIs, shirtIs, trousers, backIs], slim]) => ({ id, name, skin, hair, shirt, trim, pants, shoes, hat, back, hairStyle, slim: !!slim, toy: { face, hat: hatIs, shirt: shirtIs, trousers, back: backIs } }));

/** The toy parts of a character from what was asked, a look's own for the rest; a wrong word says which words there are. */
function tyToy(input, look) {
  const out = {};
  for (const [k, list] of Object.entries(TY_LISTS)) { const v = input[k] ?? look.toy[k]; if (!list.some(([id]) => id === v)) throw new Error(`${k} is one of ${list.map(([id]) => id).join(", ")}`); out[k] = v; }
  return out;
}
/** A saved character's toy parts, read back: only words there are, only pictures kept inside it. */
const tyKept = (toy, look) => ({ ...Object.fromEntries(Object.entries(TY_LISTS).map(([k, list]) => [k, list.some(([id]) => id === toy?.[k]) ? toy[k] : look.toy[k]])),
  ...(toy?.wear ? { wear: Object.fromEntries(["shirt", "pants"].filter((k) => /^data:image\/png;base64,/.test(toy.wear[k] || "")).map((k) => [k, toy.wear[k]])) } : {}) });
/** The painted skin of a toy character, with the clothes pictures it wears. */
async function tySkinOf(st) {
  const wear = {}; for (const k of ["shirt", "pants"]) if (st.toy.wear?.[k]) { const im = new Image(); im.src = st.toy.wear[k]; try { await im.decode(); wear[k] = im; } catch { /* a broken picture: painted clothes instead */ } }
  return tyPaint(st.colors, st.toy, wear);
}

// ---- the maker's parts: cards with a picture of each choice ---------------------------------------------------------------------
/** The picture of the character as it is, with some of it changed. */
function tyCardPic(st, change, view) {
  const colors = change.colors || st.colors, toy = { ...st.toy, wear: null, ...(change.toy || {}) }, spec = { slim: change.slim ?? st.slim, hairStyle: change.hairStyle ?? st.hairStyle, toy };
  return tyPicture(JSON.stringify([colors, spec]), spec, tyPaint(colors, toy), view);
}
const tyCards = (st, key, list, now, change, view) => `<div class="bk-cards bk-pics ${view === "all" ? "is-tall" : ""}">${list.map(([id, name]) => `<button type="button" class="bk-card ${now === id ? "on" : ""}" aria-pressed="${now === id}" data-ty="${key}" data-v="${esc(id)}"><img alt="" src="${tyCardPic(st, change(id), view)}"><b>${esc(name)}</b></button>`).join("")}</div>`;
/** One part of the maker for a toy character, or null when it is one every kind has (colours, pictures). */
function tyPanel(st, tab) {
  const toy = (k) => (id) => ({ toy: { ...st.toy, wear: null, [k]: id } });
  if (tab === "look") return `<h4>Look</h4>${tyCards(st, "look", TY_LOOKS.map((l) => [l.id, l.name]), st.look, (id) => { const l = TY_LOOKS.find((x) => x.id === id); return { colors: bkColors("toy", l), toy: l.toy, hairStyle: l.hairStyle, slim: l.slim }; }, "all")}
    <label class="check"><input type="checkbox" role="switch" class="bk-slim" ${st.slim ? "checked" : ""}> Slim body</label>`;
  if (tab === "face") return `<h4>Face</h4>${tyCards(st, "face", TY_FACES, st.toy.face, (id) => ({ toy: { ...st.toy, face: id, hat: "none" } }), "head")}<div class="muted" style="font-size:var(--size-small)">It blinks, talks and shows feelings on its own. For a face of your own, pick “No face” and put a picture on it under Pictures and text.</div>`;
  if (tab === "hair") return `<h4>Hair</h4>${tyCards(st, "hairStyle", TY_HAIR, st.hairStyle, (id) => ({ hairStyle: id, toy: { ...st.toy, hat: "none" } }), "head")}<h4>Hat</h4>${tyCards(st, "hat", TY_HATS, st.toy.hat, toy("hat"), "head")}`;
  if (tab !== "clothes") return null;
  const wear = st.toy.wear || {}, own = (k, name) => `<div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><b style="min-width:70px">${name}</b><button type="button" class="ghost small bk-wear" data-wear="${k}">⬆ Choose a picture</button><button type="button" class="ghost small bk-sheet" data-wear="${k}" data-tip="An empty clothing picture with every place marked, to draw on in any drawing app">⬇ Empty sheet</button>${wear[k] ? `<span class="badge ready">yours is on</span><button type="button" class="ghost small bk-unwear" data-wear="${k}">Take it off</button>` : ""}</div>`;
  return `<h4>Shirt</h4>${tyCards(st, "shirt", TY_SHIRTS, wear.shirt ? "" : st.toy.shirt, toy("shirt"), "all")}<h4>Trousers</h4>${tyCards(st, "trousers", TY_PANTS, wear.pants ? "" : st.toy.trousers, toy("trousers"), "all")}
    <h4>On the back</h4>${tyCards(st, "back", TY_BACKS, st.toy.back, toy("back"), "all")}
    <details class="mk-more bk-own" ${wear.shirt || wear.pants ? "open" : ""}><summary>Clothes of your own</summary><div class="muted" style="font-size:var(--size-small);margin-top:6px">A PNG in the usual 585×559 clothing layout; clear places show skin. A picture of another size opens a window to crop and resize it. Use only clothes you made or are allowed to use: the studio keeps none of anyone else's.</div>
      ${own("shirt", "Shirt")}${own("pants", "Trousers")}<input type="file" class="bk-wearfile" accept="image/png,image/jpeg,image/webp" hidden></details>`;
}
/** Wires a toy character's part. again(): draw it again; changed(): the body needs making again. */
function tyPanelWire(r, st, again, changed) {
  const both = () => { again(); changed(); };
  $$("[data-ty]", r).forEach((b) => b.onclick = () => {
    const k = b.dataset.ty, v = b.dataset.v;
    if (k === "look") { const l = TY_LOOKS.find((x) => x.id === v); Object.assign(st, { look: v, colors: bkColors("toy", l), hairStyle: l.hairStyle, slim: l.slim, toy: { ...l.toy } }); }
    else if (k === "hairStyle") st.hairStyle = v;
    else { st.toy = { ...st.toy, [k]: v }; const mine = { shirt: "shirt", trousers: "pants" }[k]; if (mine && st.toy.wear?.[mine]) { const { [mine]: gone, ...rest } = st.toy.wear; st.toy.wear = rest; } }
    both(); $(`[data-ty="${k}"][data-v="${v}"]`, r)?.focus();
  });
  const file = $(".bk-wearfile", r); let which = "";
  $$(".bk-wear", r).forEach((b) => b.onclick = () => { which = b.dataset.wear; file.click(); });
  if (file) file.onchange = async () => { const f = file.files[0]; file.value = ""; if (!f) return; try { const pic = await tyWearLoad(f); if (!pic) return; st.toy = { ...st.toy, wear: { ...st.toy.wear, [which]: pic } }; both(); } catch (e) { showError(String(e.message || "That picture couldn't be read.")); } };
  $$(".bk-unwear", r).forEach((b) => b.onclick = () => { st.toy = { ...st.toy, wear: { ...st.toy.wear, [b.dataset.wear]: "" } }; both(); });
  $$(".bk-sheet", r).forEach((b) => b.onclick = () => { const a = document.createElement("a"); a.href = tyWearSheet(b.dataset.wear).toDataURL("image/png"); a.download = `empty ${b.dataset.wear === "shirt" ? "shirt" : "trousers"}.png`; a.click(); });
}

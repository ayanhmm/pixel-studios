// 3D words: the registration (2026-12-26). The fonts are the "recipes" of a maker of the 3D player (propEngines), so the window, its preview, pictures and text on it, Details and saving are the
// Make a prop window's (3d player/page/prop-form.js). A saved one opens again in ✎ Edit → Words. Names start with w3.

let w3Catalog = null;
const W3_VIEW = { yaw: -25, lift: 8 };   // a little from the side, so the depth shows
/** The fonts, each with what can be chosen for it: [{id, name, what, params}]. */
async function w3Fonts() {
  if (w3Catalog) return w3Catalog;
  const r = await fetch("/addons/3d-words/catalog/word-fonts.json"); if (!r.ok) throw new Error("The 3D fonts couldn't be loaded.");
  const c = await r.json(); return (w3Catalog = c.fonts.map((f) => ({ id: f.id, name: f.name, what: f.what, params: [...c.params.map((p) => (p.key in f.values ? { ...p, def: f.values[p.key] } : p)), ...(typeof wdSurfaceParams === "function" ? wdSurfaceParams(S?.images || []) : [])] })));   // and the 3D player's Surface section
}
const w3Font = async (id) => { const f = (await w3Fonts()).find((x) => x.id === id); if (!f) throw new Error(`There is no 3D font “${id}”.`); return f; };
/** A small picture of a font, seen a little from the side. */
const w3Thumbs = new Map();
async function w3Thumb(font) {
  if (!w3Thumbs.has(font.id)) {
    const host = document.createElement("div"); host.style.cssText = "position:fixed;left:-2000px;top:0;width:240px;height:120px"; document.body.append(host);
    try { const stage = await PS3D.stage(host, { buffer: await w3Build(font.id, heldValues(font.params, { text: "Abc" })), still: true }); stage.set(W3_VIEW); stage.seek(0); w3Thumbs.set(font.id, stage.canvas.toDataURL("image/png")); stage.dispose(); } finally { host.remove(); }
  }
  return w3Thumbs.get(font.id);
}
const w3Name = (values) => String(values.text || "").replace(/\s+/g, " ").trim().slice(0, 60);
/** Words made and saved without the window (the 3D scene maker's Things tab). → the saved thing. */
async function w3Make(fontId, given, name = "") {
  const font = await w3Font(fontId), values = heldValues(font.params, given), glb = await w3Build(font.id, values), title = name || w3Name(values);
  const im = await ADDONS["3d-player"].import(new File([glb], "words.glb", { type: "model/gltf-binary" }), title); if (!im) throw new Error("The words couldn't be saved.");
  const tags = [...new Set(["3d words", ...(im.tags || [])])].slice(0, 12); await call("POST", `images/${im.id}`, { tags: tags.join(", ") }); im.tags = tags; return im;
}
/** The small form other makers show: the words, a font, a colour, how high; made, saved and handed to added(thing). opts: {size (the letter height it starts with), full() (no room for more)}. */
async function w3Writer(host, added, { size = 1, full = () => false } = {}) {
  if (!host) return; let fonts; try { fonts = await w3Fonts(); } catch { return; } const look = fonts[0].params.find((p) => p.key === "size");
  host.innerHTML = `<details class="w3-write"><summary>Write 3D words</summary><textarea class="w3-text" rows="1" maxlength="40" placeholder="The words" aria-label="The words" data-tip="Any language; Enter starts a new line, up to three"></textarea>
    <div class="w3-row"><select class="w3-pick" aria-label="Font">${optionList(fonts, "title")}</select><input type="color" class="w3-colour" aria-label="Colour"><label>Height <input type="number" class="w3-size" min="${look.min}" max="${look.max}" step="${look.step}" value="${size}" data-tip="A capital letter's height in blocks; a person is about 2 tall"></label><button type="button" class="ghost small w3-go">Put them in</button></div>
    <div class="muted w3-say">Solid letters that stand in the land. They are kept in your library too, where ✎ Edit changes the words.</div></details>`;
  const q = (c) => $(c, host), font = () => fonts.find((f) => f.id === q(".w3-pick").value), paint = () => { q(".w3-colour").value = font().params.find((p) => p.key === "colour").def; }; paint(); q(".w3-pick").onchange = paint;
  q(".w3-go").onclick = async (e) => { const text = q(".w3-text").value.trim(); if (!text) { toast("Write the words first."); q(".w3-text").focus(); return; } if (full()) return; e.target.disabled = true;
    const colour = q(".w3-colour").value; try { added(await w3Make(font().id, { text, colour, size: q(".w3-size").value, ...(["bubble", "neon"].includes(font().id) ? { side: colour } : {}) })); } catch (err) { showError(String(err.message || err)); } e.target.disabled = false; };
}
/** ✎ Edit's "Words" tab for words that were saved: the same settings, saved on the same thing. */
function w3EditTabs(kind, x) {
  if (kind !== "images" || !x.model || !(x.tags || []).includes("3d words")) return [];
  let shown = null;
  return [{ key: "words", icon: "text", label: "Words", wide: true, close: () => shown?.clear(), open: async (host) => {
    let file, made, fonts; try { file = await fetch(`/user-data/${x.model}`).then((r) => { if (!r.ok) throw new Error("Its model file is gone."); return r.arrayBuffer(); }); made = poRead(file).json.extras?.words; fonts = await w3Fonts(); if (!made) throw new Error("This one wasn't made in 3D words."); } catch (e) { host.textContent = String(e.message || e); return; }
    let font = fonts.find((f) => f.id === made.font) || fonts[0], values = heldValues(font.params, made.values), glb = null, turn = 0; const pictures = poListOf(file);
    host.innerHTML = `<div class="w3-edit"><div><div class="w3-view"></div><div class="muted w3-state" role="status"></div></div><div><label class="setting-row">Font<select class="w3-font">${optionList(fonts, font.id)}</select></label><div class="w3-set"></div></div></div><div class="row window-buttons"><button type="button" class="w3-save">Save the words</button></div>`;
    shown = p3PropPreview(host, $(".w3-view", host), W3_VIEW); const say = (t) => { $(".w3-state", host).textContent = t; }, save = $(".w3-save", host);
    const show = async () => { const my = ++turn; save.disabled = true; say("Making it…"); try { const next = (await poBake(await w3Build(font.id, values), pictures)).glb; if (my !== turn || !host.isConnected) return; glb = next; if (await shown.show(glb, () => my === turn)) { say("Drag to turn it."); save.disabled = false; } } catch (e) { if (my === turn) say(String(e.message || e)); } };
    let wait = 0; const rows = () => { $(".w3-set", host).innerHTML = settingRows(font.params, values); wireSettingRows($(".w3-set", host), values, () => { clearTimeout(wait); wait = setTimeout(show, 220); }); };
    $(".w3-font", host).onchange = (e) => { font = fonts.find((f) => f.id === e.target.value); values = heldValues(font.params, { text: values.text, size: values.size }); rows(); show(); };
    save.onclick = async () => { save.disabled = true; const im = await poSaveOn(x, glb).catch((e) => { showError(String(e.message || e)); return null; }); save.disabled = false; if (im) { toast(`“${x.name}” has the new words`); refresh?.(true); } };
    rows(); show();
  } }];
}
ADDONS["3d-words"] = { build: () => ADDONS["3d-player"].makeProp({ engine: "words" }), make: w3Make, writer: w3Writer, fonts: w3Fonts, editTabs: w3EditTabs };
ADDONS["3d-player"]?.propEngines.push({ id: "words", label: "3D words", pick: "Font", tag: "3d words", view: W3_VIEW, apart: true, recipes: w3Fonts, build: (font, values) => w3Build(font.id, heldValues(font.params, values)), thumb: w3Thumb, keeps: ["text", "size", "board"], naming: w3Name });

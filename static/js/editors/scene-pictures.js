// (2026-12-03) The whole scene's changes: every picture with a variant of that name changes at once (night falls).
function sceneVariantsAll(r, c) {
  const own = c.images || {}, ids = [own.place, ...(own.characters || []), ...(own.things || [])].filter(Boolean);
  const names = [...new Set(ids.flatMap((id) => variantsOf(picOf(r, id)?.image).map((v) => v.name)))];
  if (!names.length) return "";
  const sw = own.variants?.all?.switch || [], st = sceneParts(r, c)?.settings || {}, t = tplOf(c.template_effective), needs = t?.needs || { characters: 2 };
  const words = (c.voice?.words || []).map((w) => w.word || w.text || "").filter(Boolean), moments = sfxMoments(st, needs, words.length ? words : String(c.narration || "").split(/\s+/).filter(Boolean), variantMoments(r, c).filter(([k]) => !k.startsWith("variant:all.")), c.time_marks || {});
  const when = (w) => `<select class="spv-when" aria-label="When it changes">${moments.map(([g, xs]) => `<optgroup label="${esc(g)}">${optionList(xs, w)}</optgroup>`).join("")}</select>`;
  return `<div class="spv spv-all" data-key="all" style="margin:8px 0"><div class="row" style="gap:6px"><b style="font-size:var(--size-note)">🌗 The whole scene</b>${help("Everything in this scene that has a variant of that name changes to it at once (each place, character and thing; ones without it stay as they are): night falls, everyone in armour.")}</div>
    <div class="spv-sw">${sw.map((w, k) => `<div class="row spv-row" data-k="${k}" style="gap:6px;flex-wrap:wrap;margin:6px 0"><span class="muted" style="font-size:var(--size-small)">Everything changes to</span><select class="spv-to" aria-label="Changes to">${[...new Set([...names, w.to])].map((n) => `<option ${n === w.to ? "selected" : ""}>${esc(n)}</option>`).join("")}</select>${when(w.when)}<input type="number" class="spv-off" step="0.1" min="-5" max="30" value="${Number(w.offset) || 0}" style="width:70px" aria-label="Seconds after that moment"><span class="muted" style="font-size:var(--size-small)">s</span>${varStyleFields(w)}<button type="button" class="ghost small icon-only spv-del" aria-label="Remove this change">✕</button></div>`).join("")}</div>
    ${sw.length < 6 ? `<button type="button" class="ghost small spv-add" data-tip="At a moment, everything with a variant of that name changes to it">＋ Everything changes at a moment</button>` : ""}</div>`;
}
function variantPane(r, c, key, id) {
  const p = picOf(r, id), im = p?.image, list = variantsOf(im);
  if (!p) return `<div class="muted" style="font-size:var(--size-small)">Pick its picture first.</div>`;
  if (!im) return `<div class="muted" style="font-size:var(--size-small)">Its picture isn't one of your images (it was uploaded to its card), so it has no variants. Pick one of your images for its card to use variants.</div>`;
  const addB = `<button type="button" class="ghost small sp-var-edit" data-img="${esc(im.id)}" data-tip="Catalog → Images → “${esc(im.name)}” → Variants: add or change its versions (an outfit, on/off, day/night…)">🎭 Its variants…</button>`;
  if (!list.length) return `<div class="muted" style="font-size:var(--size-small);margin-bottom:6px">“${esc(im.name)}” has no variants yet: versions of it (an outfit, lamp on/off, day/night) to show instead, or to change to at a moment.</div>${addB}`;
  const sel = c.images?.variants?.[key] || {}, cardV = p.card?.variant ? variantOf(im, p.card.variant) : null, carried = sel.use ? "" : carriedVariant(r, c, id);
  const opt = (v, cur) => `<option value="${esc(v.id)}" ${v.id === cur ? "selected" : ""}>${esc(v.name)}${v.default ? " ★" : ""}</option>`;
  const st = sceneParts(r, c)?.settings || {}, t = tplOf(c.template_effective), needs = t?.needs || { characters: 2 };
  const words = (c.voice?.words || []).map((w) => w.word || w.text || "") .filter(Boolean);
  const moments = sfxMoments(st, needs, words.length ? words : String(c.narration || "").split(/\s+/).filter(Boolean), variantMoments(r, c).filter(([k]) => !k.startsWith(`variant:${key}.`)), c.time_marks || {});
  const when = (w) => `<select class="spv-when" aria-label="When it changes">${moments.map(([g, xs]) => `<optgroup label="${esc(g)}">${optionList(xs, w)}</optgroup>`).join("")}</select>`;
  return `<div class="spv" data-key="${esc(key)}" data-img="${esc(im.id)}" data-spic="${esc(id)}">
    <div class="spv-cards">${list.map((v) => `<button type="button" class="spv-card ${(sel.use || carried || cardV?.id || im.variant_id || "default") === v.id ? "on" : ""}" data-v="${esc(v.id)}" aria-pressed="${(sel.use || carried || cardV?.id || im.variant_id || "default") === v.id}" data-tip="Show “${esc(v.name)}” in this scene"><img src="${esc(v.url)}" alt="" loading="lazy"><span>${esc(v.name)}${v.default ? " ★" : ""}</span></button>`).join("")}</div>
    <div class="muted" style="font-size:var(--size-small);margin:4px 0 8px">${sel.use ? `This scene shows “${esc(variantOf(im, sel.use)?.name || "?")}”. <button type="button" class="ghost small spv-reset">↺ As its card</button>` : carried ? `“${esc(variantOf(im, carried)?.name || "?")}”, as the scene before ended it (it carries across the cut; pick another to change it here).` : `As its card: “${esc((cardV || variantOf(im, im.variant_id || "default")).name)}”${cardV ? " (the card's own)" : ""}.`}</div>
    <div class="spv-sw">${(sel.switch || []).map((w, k) => `<div class="row spv-row" data-k="${k}" style="gap:6px;flex-wrap:wrap;margin-bottom:6px"><span class="muted" style="font-size:var(--size-small)">Changes to</span><select class="spv-to" aria-label="Changes to">${list.map((v) => opt(v, w.to)).join("")}</select>${when(w.when)}<input type="number" class="spv-off" step="0.1" min="-5" max="30" value="${Number(w.offset) || 0}" style="width:70px" aria-label="Seconds after that moment" data-tip="Seconds after that moment (− before)"><span class="muted" style="font-size:var(--size-small)">s</span>${varStyleFields(w)}<button type="button" class="ghost small icon-only spv-del" aria-label="Remove this change">✕</button></div>`).join("")}</div>
    <div class="row" style="gap:6px">${(sel.switch || []).length < 6 ? `<button type="button" class="ghost small spv-add" data-tip="It changes to another variant at a moment of the scene: the lamp goes out, armour on, night falls">＋ Change at a moment</button>` : ""}${addB}</div></div>`;
}
// The tabs of a character's (c) or a thing's (t) picture: here, and in the template editor's Element-wise in one row with Motion and Moves.
const PIC_TABS = { c: [["pic", "🖼 Picture"], ["var", "🎭 Variant"], ["look", "◐ Look"], ["cuts", "⏯ Across cuts"]], t: [["pic", "🖼 Picture"], ["var", "🎭 Variant"], ["look", "◐ Look"]] };
/** Element-wise shows one of them (the tabs are its own): the part, and what goes with the picture only. */
const showPicTab = (box, k) => { $$(".sp-comp", box).forEach((p) => { p.hidden = p.dataset.spc !== k; }); $$(".sp-clear", box).forEach((b) => { b.hidden = k !== "pic"; }); };
const PIC_HELP = "Only this video's and its project's images are offered. For more here, add them first: this video's Components → Images (＋ From your images), or the project's page → Images.";
function scenePictures(r, c) {
  const t = tplOf(c.template_effective), own = c.images || {};
  const baseSlots = t && blockOf({ ...t.slots, ...(c.overrides || {}) }.things)?.motion === "spread" ? 5 : 3;   // Spread evenly starts with 5
  const thingSlots = Math.min(MAX_THINGS, Math.max(baseSlots, (own.things || []).length, SP_MORE[c.id] || 0));   // ＋ adds a slot (more than the block shows are spread out)
  const need = t ? (blockOf({ ...t.slots, ...(c.overrides || {}) }.layout)?.needs?.characters ?? 0) : 1;
  const img = (id) => { const p = picOf(r, id); return p && { name: p.name, url: (p.url || "").replace(/^\//, ""), rig: p.image?.rig, card: p.card }; };   // a card (or an older Catalog id)
  const mkey = (part, i) => part === "place" ? "place" : `${part}.${i}`;
  const pick = (part, kind, id, i = 0) => { const m = (own.morphs || {})[mkey(part, i)], badge = img(id) ? morphBadge(m) : "";
    return `<button type="button" class="sp-pick" data-pic="${part}" data-i="${i}" data-kind="${kind}" data-val="${esc(id || "")}" data-tip="Choose from your images">
      <span class="sp-thumb">${img(id)?.url ? `<img src="/${esc(img(id).url)}" alt="" style="${esc(morphThumbCss(m))}">` : img(id) ? storyIcon(img(id).card || { kind }) : "—"}</span><span class="sp-name">${img(id) ? `${img(id).rig ? "🦴 " : ""}${esc(img(id).name)}${badge ? `<span class="sp-badge">${esc(badge)}</span>` : ""}` : "None"}</span><span class="muted">▾</span></button>`; };
  const n = ["characters", "things"].flatMap((k) => [own[k]].flat()).filter(Boolean).length + ((own.thing_sizes || []).some((v) => v !== 100) ? 1 : 0);
  const SIZES = [50, 75, 100, 125, 150, 175, 200];
  const size = (i) => { const v = Number((own.thing_sizes || [])[i]) || 100; return `<select class="sp-size" data-i="${i}" aria-label="Size of thing ${i + 1}" data-tip="Its size in this scene only: 100% = as the template says">${[...new Set([...SIZES, v])].sort((a, b) => a - b).map((k) => `<option value="${k}" ${k === v ? "selected" : ""}>${k}%</option>`).join("")}</select>`; };
  // (2026-12-01) one character or thing at a time, picked in Showing, with its own tabs (like a template's Cast). Every
  // one's fields are drawn (the others hidden), so choosing a picture keeps the rest as they are.
  const nC = Math.min(MAX_CHARS, Math.max(need, (own.characters || []).length, SP_MOREC[c.id] || 0)), ly = own.layers || {};
  const members = [...Array.from({ length: nC }, (_, i) => [`c${i}`, `👤 Character ${i + 1}${i === 0 ? " (speaks)" : ""}${img((own.characters || [])[i]) ? `: ${img((own.characters || [])[i]).name}` : ""}`]),
    ...Array.from({ length: thingSlots }, (_, i) => [`t${i}`, `◆ Thing ${i + 1}${img((own.things || [])[i]) ? `: ${img((own.things || [])[i]).name}` : ""}`])];
  const ui = SP_UI[c.id] ||= { who: "c0", tab: {} };
  if (!members.some(([k]) => k === ui.who)) ui.who = members[0]?.[0] || "";
  const lookPane = (part, id, i) => img(id)?.url ? `<div class="sp-mpanel">${morphEditor(mkey(part, i), img(id), (own.morphs || {})[mkey(part, i)])}</div>` : `<div class="muted" style="font-size:var(--size-small)">Pick its picture first (the Picture tab).</div>`;
  const pane = (who, tabs, html) => { const on = ui.tab[who[0]] && tabs.some(([k]) => k === ui.tab[who[0]]) ? ui.tab[who[0]] : tabs[0][0];
    return `<div class="sp-member" data-who="${who}" ${ui.who === who ? "" : "hidden"}>${tabBar(tabs, on, { attr: "spt", cls: "imp-tabs tpe-itabs cast-tabs", label: "Its parts" })}
      ${Object.entries(html).map(([k, h]) => `<div class="sp-comp" data-spc="${k}" ${k === on ? "" : "hidden"}>${h}</div>`).join("")}</div>`; };
  const charPane = (i) => { const id = (own.characters || [])[i], carry = ly[`characters.${i}`]?.carry || "place";
    return pane(`c${i}`, PIC_TABS.c, {
      var: variantPane(r, c, `characters.${i}`, id),
      pic: `<div class="ss-grid"><label>Picture ${help(PIC_HELP)}</label><span class="sp-row">${pick("characters", "character", id, i)}</span>
        <label>Faces</label><select class="sp-faces" data-key="characters.${i}" style="width:auto" data-tip="Which way it looks in this scene (left or right whatever its place; as drawn)"><option value="" ${ly[`characters.${i}`]?.faces === undefined ? "selected" : ""}>As its cast says</option>${FACES.map(([k, l]) => `<option value="${k || "as drawn"}" ${ly[`characters.${i}`]?.faces === (k || "as drawn") ? "selected" : ""}>${l}</option>`).join("")}</select>
        <label>Talks</label><select class="sp-talks" data-key="characters.${i}" style="width:auto" data-tip="Its mouth moves with the words in this scene"><option value="" ${ly[`characters.${i}`]?.talks === undefined ? "selected" : ""}>As its cast says</option><option value="yes" ${ly[`characters.${i}`]?.talks === true ? "selected" : ""}>Yes</option><option value="no" ${ly[`characters.${i}`]?.talks === false ? "selected" : ""}>No</option></select>
        <label>Lip sync</label><select class="sp-lipsync" data-key="characters.${i}" style="width:auto" data-tip="Its mouth takes the shape of each sound (on by default: a drawing's own lip-sync mouths, or default shapes made from its open and closed mouth; a 3D face or jaw); off: it only opens and closes"><option value="" ${ly[`characters.${i}`]?.lipsync === undefined ? "selected" : ""}>As its cast says</option><option value="yes" ${ly[`characters.${i}`]?.lipsync === true ? "selected" : ""}>On</option><option value="no" ${ly[`characters.${i}`]?.lipsync === false ? "selected" : ""}>Off</option></select></div>
        <div class="muted" style="font-size:var(--size-small);margin-top:6px">Only a character set to Yes talks (or whose cast says Yes): a narrator's voice alone moves nobody's mouth.</div>`,
      look: lookPane("characters", id, i),
      cuts: `<div class="muted" style="font-size:var(--size-small);margin-bottom:8px">When the scene before has this same card, its looping moves (a fight stance, a sway) can go on from where they were at the cut, so it doesn't stand still for a second or snap back straight. It's then already there (no way in). Talking, actions and paths are this scene's own either way. ${help("Only its picture's own loops and the movements both scenes give it go on; a movement only this scene gives it starts at the cut. A character with no way in (Comes in: Already there) starts its loops at once even when nothing is carried on.")}</div>
        <div class="ss-grid"><label>Across the cut</label><select class="sp-carry" data-i="${i}">${optionList(CARRY, carry)}</select></div>` }); };
  const thingPane = (i) => { const id = (own.things || [])[i];
    return pane(`t${i}`, PIC_TABS.t, {
      var: variantPane(r, c, `things.${i}`, id),
      pic: `<div class="ss-grid"><label>Picture ${help(PIC_HELP)}</label><span class="sp-thing sp-row">${pick("things", "thing", id, i)}${id ? `<button type="button" class="ghost small icon-only sp-del" data-i="${i}" data-tip="Take this thing out of the scene" aria-label="Take thing ${i + 1} out">✕</button>` : ""}</span><label>Size</label>${size(i)}<label>Faces</label><select class="sp-faces" data-key="things.${i}" style="width:auto"><option value="" ${ly[`things.${i}`]?.faces === undefined ? "selected" : ""}>As its cast says</option>${FACES.map(([k, l]) => `<option value="${k || "as drawn"}" ${ly[`things.${i}`]?.faces === (k || "as drawn") ? "selected" : ""}>${l}</option>`).join("")}</select></div>`,
      look: lookPane("things", id, i) }); };
  return `<details class="pd-sec sp-box" id="cs-pics"><summary>Images ${help("Pick this scene's characters and things from this video's and its project's cards (Components → Images, or the project's page): their descriptions also go into its prompt. A card can be picked before it has its picture: Compile generates it first (✨ on the card). A rigged SVG character talks, blinks and moves. Its background (place) is in the BG tab.")}</summary>
    ${sceneVariantsAll(r, c)}
    <div class="ss-grid" style="margin-top:6px"><label>Showing</label><span class="row" style="gap:6px;flex-wrap:wrap">${members.length ? `<select class="sp-who" style="width:auto;max-width:280px" aria-label="Which character or thing">${optionList(members, ui.who)}</select>` : `<span class="muted">No characters or things yet</span>`}
      ${nC < MAX_CHARS ? `<button type="button" class="ghost small sp-morec" data-tip="Another character in this scene (up to ${MAX_CHARS}), even beyond what its template shows: more are spread evenly and drawn a little smaller. Place each in the Layers tab.">＋ Character</button>` : ""}
      ${thingSlots < MAX_THINGS ? `<button type="button" class="ghost small sp-more" data-tip="Another thing in this scene (up to ${MAX_THINGS}). More than its template shows are spread out over the free space, smaller, as best they fit; one that can't fit is left out. Place each in the Layers tab.">＋ Thing</button>` : ""}</span></div>
    <div class="sp-members" style="margin-top:8px">${Array.from({ length: nC }, (_, i) => charPane(i)).join("")}${Array.from({ length: thingSlots }, (_, i) => thingPane(i)).join("")}</div>
    ${need === 0 ? `<div class="muted sp-nochars" style="font-size:var(--size-small);margin-top:4px">Its template shows no characters.</div>` : ""}
    ${n ? `<button type="button" class="ghost small sp-clear" data-tip="Take out the picture of every character and thing in this scene" style="margin-top:10px">✕ Clear all the scene's pictures</button>` : ""}</details>`;
}
// Layers: every character and thing where it ends up, on a still of the scene (a moment before it ends), to drag
// into place; the list orders them front to back (⤒ ⤓ ↑ ↓) and (in a scene) hides them (👁); the one picked can be
// moved, sized, turned and made see-through. Used in two places: the template editor's 🎭 Staging → Layers (kept on the cast
// members) and a scene's own template (its pop-up → 🎭 Staging → Layers, kept as the scene's images.layers).
const LY_SEL = {};   // editor key → the picked layer
// opts: id (for the picked layer), parts() → {slots, settings, content, duration} drawn as it is now, read(key) → its
// values, put(key, field, value | null), nameOf(key), range(key, field) → [min, max], hide (scene only), changed().
function layerEditor(box, opts) {
  const stage = $(".ly-stage", box);
  if (!stage) return null;
  const isC = (key) => key.startsWith("characters.");
  let order = [], playing = false, waitingFor = false;
  const still = () => {
    const p = opts.parts();
    if (!p) return;
    const doc = sceneDoc(p.slots, p.settings, { ...p.content, chars: (p.content.chars || []).map(svgChar), things: (p.content.things || []).map(svgChar) }, { duration: p.duration, preview: true });
    order = doc.order;
    stage._stop?.(); stage.innerHTML = doc.html;
    addOn("3d-player")?.mount(stage);   // (2026-12-03) 3D characters come alive over their posters
    if (!playing) { const t = (doc.hold ?? Math.max(0, p.duration - 0.7)) * 1000; stage.getAnimations({ subtree: true }).forEach((a) => { a.pause(); a.currentTime = t; }); }
    if (!order.some((o) => o.key === LY_SEL[opts.id])) LY_SEL[opts.id] = order.at(-1)?.key;
    const [kind, k] = (LY_SEL[opts.id] || "").split(".");
    if (k != null && kind !== "overlays") $(`.${kind === "characters" ? "c" : "t"}${k}`, stage)?.classList.add("ly-on");
    if (TPL_LAYERS.includes(LY_SEL[opts.id])) $({ captions: ".cap", text: ".t", watermark: ".wm-mark" }[LY_SEL[opts.id]], stage)?.classList.add("ly-on");   // the big text or captions picked: outlined
    if (LY_SEL[opts.id]?.startsWith("overlays.")) $(`[data-ly-key="${LY_SEL[opts.id]}"]`, stage)?.classList.add("ly-on");
    const loading = [...Object.values(SVG_TEXT), ...Object.values(FIT)].filter((v) => v instanceof Promise);   // a picture still loading or being measured: drawn again once it's ready
    if (loading.length && !waitingFor) { waitingFor = true; Promise.all(loading).finally(() => { waitingFor = false; if (stage.isConnected) redraw(); }); }
  };
  const live3d = (key) => { const [kind, k] = key.split("."); return $(`.${kind === "characters" ? "c" : "t"}${k} img[data-ps3d]`, stage); };   // a 3D picture's place on the screen
  const list = () => {
    const front = [...order].reverse();
    $(".ly-list", box).innerHTML = front.length ? front.map((o, n) => { const l = opts.read(o.key);
      return `<div class="ly-row ${LY_SEL[opts.id] === o.key ? "on" : ""} ${l.hide ? "off" : ""}" data-key="${esc(o.key)}" tabindex="0" role="button" draggable="true" data-tip="Drag up or down to put it in front of or behind the others"><span class="ly-grip" aria-hidden="true">⠿</span><span class="grow">${esc(opts.nameOf(o.key))}${$(`.t${o.key.split(".")[1]}.lo`, stage) && o.key.startsWith("things.") ? ` <span class="muted" data-tip="Its block finds no room for it: drag it where it should go">(no room yet)</span>` : ""}</span>
        ${opts.hide ? `<button type="button" class="mini-btn ly-eye" aria-pressed="${!l.hide}" data-tip="${l.hide ? "Hidden: show it" : "Hide it"}" aria-label="Show or hide">${l.hide ? "◌" : "👁"}</button>` : ""}
        <button type="button" class="mini-btn ly-fwd" ${n ? "" : "disabled"} data-tip="Forward (in front of the next one)" aria-label="Forward">↑</button><button type="button" class="mini-btn ly-bwd" ${n < front.length - 1 ? "" : "disabled"} data-tip="Backward" aria-label="Backward">↓</button>${opts.del && /^(characters|things)\.\d+$/.test(o.key) ? `<button type="button" class="mini-btn ly-del" data-tip="Delete it from ${opts.hide ? "this scene" : "the template"}" aria-label="Delete ${esc(opts.nameOf(o.key))}">🗑</button>` : ""}</div>`; }).join("")
      : `<div class="empty">No characters, things or text to arrange yet.</div>`;
    const un = opts.undoNote?.();   // (2026-12-08) the last delete, until Save or another delete
    if (un) $(".ly-list", box).insertAdjacentHTML("afterbegin", `<div class="row ly-undo-row" style="gap:6px;align-items:center;padding:4px 2px 8px"><span class="muted grow" style="font-size:var(--size-small)">${esc(un)}</span><button type="button" class="ghost small ly-undo">↶ Undo the delete</button></div>`);
    // (the template editor: the watermark layer is the watermarks add-on's; without it, said here, and what was set is kept)
    if (opts.watermarkNote && !watermarks()) $(".ly-list", box).insertAdjacentHTML("beforeend", `<div class="muted ly-wm-off" style="font-size:var(--size-small);padding:6px 2px"><b>${TEXT_LAYER_NAME.watermark}</b>: ${installed("watermarks") ? "Loading…" : NO_WATERMARKS}</div>`);
  };
  // (2026-12-27, owner: the order and the place "are kind of blending into each other") the picked layer's place is a box of its own under the list, named
  const head = (key, more = "") => `<div class="ly-head"><b>Place: ${esc(opts.nameOf(key))}</b>${more}</div>`;
  const fields = () => {
    const key = LY_SEL[opts.id];
    if (!key) { $(".ly-fields", box).innerHTML = `<div class="ly-head"><b>Place</b></div><div class="muted ly-say">Pick one in the order to place it.</div>`; return; }
    if (key === "watermark") {
      const l = opts.read(key), row = (f, label, min, hint) => `<label>${label}</label><span class="row" style="gap:6px"><input type="range" data-ly="${f}" min="${min}" max="100" step="1" value="${l[f] ?? hint}" style="flex:1"><input type="number" data-lyn="${f}" min="${min}" max="100" step="1" value="${l[f] ?? ""}" placeholder="auto" style="width:64px"> %</span>`;
      $(".ly-fields", box).innerHTML = `${head(key, `${help("Shown with your first watermark. A video made with this template draws its own watermarks (project or video: Crop & watermark) here: “auto” is each watermark's own place and size. Once anything here is set, they are drawn into the scene as it is made, so they can sit behind a character; after changing a watermark, Compile makes those scenes again. Left untouched, they are stamped on top at Build, as before.")}`)}<div class="muted ly-say">Drag it on the screen, or set where its centre is.</div>
        <div class="ss-grid">${row("x", "Across", 0, 85)}${row("y", "Down", 0, 90)}${row("size", "Size", 1, 18)}${row("opacity", "Seen", 0, 80)}</div>
        <div class="row" style="gap:6px;margin-top:6px;flex-wrap:wrap"><button type="button" class="ghost small ly-centre" data-tip="Centre it across the frame">⇔ Centre</button><button type="button" class="ghost small ly-front" data-tip="In front of everything">⤒ To front</button><button type="button" class="ghost small ly-back" data-tip="Behind everything">⤓ To back</button><button type="button" class="ghost small ly-one" data-tip="Back to each watermark's own place">↺ As the watermark</button></div>`;
      return;
    }
    if (TEXT_LAYERS.includes(key)) {   // (2026-12-02) the big text or the captions: where its centre is, and its place in the order
      const l = opts.read(key), row = (f, label, hint) => `<label>${label}</label><span class="row" style="gap:6px"><input type="range" data-ly="${f}" min="0" max="100" step="1" value="${l[f] ?? hint}" style="flex:1"><input type="number" data-lyn="${f}" min="0" max="100" step="1" value="${l[f] ?? ""}" placeholder="auto" style="width:64px"> %</span>`;
      $(".ly-fields", box).innerHTML = `${head(key, `${help("“auto” is where its block puts it (Text → Title text or Captions). Without a place in the order it's in front of every picture; put behind a picture, it's drawn with the pictures, so it moves with the camera too.")}`)}<div class="muted ly-say">Drag it on the screen, or set where its centre is.</div>
        <div class="ss-grid">${row("x", "Across", 50)}${row("y", "Down", key === "text" ? 15 : 88)}</div>
        <div class="row" style="gap:6px;margin-top:6px;flex-wrap:wrap"><button type="button" class="ghost small ly-centre" data-tip="Centre it across the frame">⇔ Centre</button><button type="button" class="ghost small ly-front" data-tip="In front of everything">⤒ To front</button><button type="button" class="ghost small ly-back" data-tip="Behind every picture">⤓ To back</button><button type="button" class="ghost small ly-one" data-tip="Where its block puts it, in front of the pictures">↺ Auto</button></div>`;
      return;
    }
    const l = opts.read(key), ch = isC(key), over = key.startsWith("overlays."), three = !over && (!opts.hide || !!live3d(key));   // (2026-12-27, owner: "3d images should have 3 axes for turning") a template doesn't know its pictures: all three
    const row = (f, label, unit, hint) => { const [min, max] = opts.range(key, f); return `<label>${label}</label><span class="row" style="gap:6px"><input type="range" data-ly="${f}" min="${min}" max="${max}" step="1" value="${l[f] ?? hint}" style="flex:1"><input type="number" data-lyn="${f}" min="${min}" max="${max}" step="1" value="${l[f] ?? ""}" placeholder="auto" style="width:64px"> ${unit}</span>`; };
    $(".ly-fields", box).innerHTML = `${head(key)}<div class="muted ly-say">${over ? "Its place in the scene, the same as in Blocks → Smart overlays." : `“auto” is where ${opts.hide ? "its template" : "its blocks"} put${opts.hide ? "s" : ""} it.`}</div>
      <div class="ss-grid">${row("x", "Across", "%", 50)}${row("y", ch ? "Raised" : "Down", "%", ch ? 0 : 50)}${row("size", ch ? "Height" : "Width", "%", ch ? 55 : 20)}${three ? row("turn", "Horizontal", "°", 0) + row("tilt", "Vertical", "°", 0) : ""}${over ? "" : row("rotate", three ? "Lean" : "Turned", "°", 0) + row("opacity", "Seen", "%", 100)}</div>
      ${three && !opts.hide ? `<div class="muted" style="font-size:var(--size-small);margin-top:4px">Horizontal and Vertical turn a 3D picture; a flat one only leans.</div>` : ""}
      <div class="row" style="gap:6px;margin-top:6px;flex-wrap:wrap"><button type="button" class="ghost small ly-centre" data-tip="Centre it across the frame">⇔ Centre</button><button type="button" class="ghost small ly-front" data-tip="In front of everything">⤒ To front</button><button type="button" class="ghost small ly-back" data-tip="Behind everything">⤓ To back</button><button type="button" class="ghost small ly-one" data-tip="Its place, size, turn and see-through back to auto">↺ Auto</button></div>`;
    opts.after?.(key, $(".ly-fields", box));
  };
  let raf = 0;
  const redraw = (all = true) => { cancelAnimationFrame(raf); raf = requestAnimationFrame(() => { still(); list(); if (all) fields(); }); };
  const put = (key, f, v) => { opts.put(key, f, v == null || v === "" || Number.isNaN(v) ? null : v); opts.changed?.(); };
  const reorder = (keys) => keys.forEach((k, n) => put(k, "z", n + 1));   // back to front: 1, 2, 3…
  const clamp = (key, f, v) => { const [a, b] = key === "watermark" ? [f === "size" ? 1 : 0, f === "z" ? 99 : 100] : TEXT_LAYERS.includes(key) ? [0, 100] : opts.range(key, f); return Math.round(Math.min(b, Math.max(a, v))); };
  const placeOf = (key, hit) => { const par = hit?.offsetParent || stage, cs = hit ? getComputedStyle(hit) : null, l = opts.read(key);
    return [l.x ?? (cs ? parseFloat(cs.left) / par.clientWidth * 100 : 50), l.y ?? (cs ? (isC(key) ? parseFloat(cs.bottom) / par.clientHeight * 100 - 3 : parseFloat(cs.top) / par.clientHeight * 100) : 0)]; };
  // (2026-12-02) drag a row up or down the list: front at the top, as the list reads
  let dragKey = null;
  box.addEventListener("dragstart", (e) => { const row = e.target.closest?.(".ly-row"); if (!row) return; dragKey = row.dataset.key; row.classList.add("dragging"); e.dataTransfer.effectAllowed = "move"; try { e.dataTransfer.setData("text/plain", dragKey); } catch { /* fine */ } });
  box.addEventListener("dragover", (e) => {
    const row = e.target.closest?.(".ly-row"); if (!dragKey || !row) return;
    e.preventDefault();
    const below = e.clientY > row.getBoundingClientRect().top + row.offsetHeight / 2;
    $$(".ly-row", box).forEach((x) => x.classList.remove("drop-above", "drop-below"));
    if (row.dataset.key !== dragKey) row.classList.add(below ? "drop-below" : "drop-above");
  });
  box.addEventListener("dragend", () => { dragKey = null; $$(".ly-row", box).forEach((x) => x.classList.remove("dragging", "drop-above", "drop-below")); });
  box.addEventListener("drop", (e) => {
    const row = e.target.closest?.(".ly-row"); if (!dragKey || !row) return;
    e.preventDefault();
    const below = row.classList.contains("drop-below"), moving = dragKey;
    dragKey = null;
    if (row.dataset.key === moving) return redraw();
    const front = [...order].reverse().map((o) => o.key).filter((k) => k !== moving);
    front.splice(front.indexOf(row.dataset.key) + (below ? 1 : 0), 0, moving);
    reorder(front.reverse());   // back to front
    redraw();
  });
  box.addEventListener("click", (e) => {
    const row = e.target.closest(".ly-row"), key = row?.dataset.key;
    if (row && e.target.closest(".ly-eye")) { put(key, "hide", opts.read(key).hide ? null : true); return redraw(); }
    if (row && e.target.closest(".ly-del")) { if (LY_SEL[opts.id] === key) delete LY_SEL[opts.id]; return opts.del(key); }   // (2026-12-08) it confirms, deletes and draws the editor again
    if (e.target.closest(".ly-undo")) return opts.undo?.();
    if (row && e.target.closest(".ly-fwd, .ly-bwd")) { const ks = order.map((o) => o.key), at = ks.indexOf(key), to = at + (e.target.closest(".ly-fwd") ? 1 : -1); [ks[at], ks[to]] = [ks[to], ks[at]]; reorder(ks); return redraw(); }
    if (row) { LY_SEL[opts.id] = key; return redraw(); }
    const sel = LY_SEL[opts.id];
    if (sel && e.target.closest(".ly-centre")) { put(sel, "x", 50); return redraw(); }
    if (sel && e.target.closest(".ly-front, .ly-back")) { const ks = order.map((o) => o.key).filter((k) => k !== sel); if (e.target.closest(".ly-front")) ks.push(sel); else ks.unshift(sel); reorder(ks); return redraw(); }
    if (sel && e.target.closest(".ly-one")) { (TEXT_LAYERS.includes(sel) ? ["x", "y", "z"] : sel === "watermark" ? ["x", "y", "size", "opacity", "z", "hide"] : sel.startsWith("overlays.") ? ["x", "y", "size"] : ["x", "y", "size", "turn", "tilt", "rotate", "opacity"]).forEach((f) => put(sel, f, null)); return redraw(); }
    if (e.target.closest(".ly-play")) { playing = !playing; e.target.textContent = playing ? "⏸ Hold" : "▶ Play"; still(); if (playing) stage.getAnimations({ subtree: true }).forEach((a) => { a.currentTime = 0; a.play(); }); }
  });
  box.addEventListener("input", (e) => {
    const f = e.target.dataset.ly || e.target.dataset.lyn;
    if (!f) return;
    e.stopPropagation();
    put(LY_SEL[opts.id], f, e.target.value === "" ? null : clamp(LY_SEL[opts.id], f, Number(e.target.value)));
    const twin = $(e.target.dataset.ly ? `[data-lyn="${f}"]` : `[data-ly="${f}"]`, box); if (twin && e.target.value !== "") twin.value = e.target.value;
    const l = opts.read(LY_SEL[opts.id]);
    if ((f === "turn" || f === "tilt") && addOn("3d-player")?.turnLive?.(live3d(LY_SEL[opts.id]), l.turn, l.tilt)) return;   // turned as it stands there, not made again at every step
    redraw(false);
  });
  let drag = null;   // drag a picture to move it (it's picked as you press on it); arrow keys nudge the picked one
  stage.addEventListener("pointerdown", (e) => {
    // (2026-12-02) the big text or the captions: found by where you press (they let clicks through to the scene)
    // by the letters themselves (each line's box), not the whole block: the big text's block spans the frame's width
    // and could take a press meant for the captions under it (owner's clip 1: its big text moved instead)
    const onLetters = (el) => { const rg = document.createRange(); rg.selectNodeContents(el); return [...rg.getClientRects()].some((b) => b.width && e.clientX >= b.left - 4 && e.clientX <= b.right + 4 && e.clientY >= b.top - 4 && e.clientY <= b.bottom + 4); };
    const over = (el) => { const b = el.getBoundingClientRect(); return b.width && e.clientX >= b.left - 4 && e.clientX <= b.right + 4 && e.clientY >= b.top - 4 && e.clientY <= b.bottom + 4; };
    const tx = [...stage.querySelectorAll(".wm-mark")].find(over) || [...stage.querySelectorAll(".cap, .t")].find(onLetters);
    if (tx) {
      const key = tx.classList.contains("wm-mark") ? "watermark" : tx.classList.contains("cap") ? "captions" : "text", sr = stage.getBoundingClientRect(), r0 = tx.getBoundingClientRect(), l = opts.read(key);
      e.preventDefault(); stage.focus();
      LY_SEL[opts.id] = key; redraw();
      drag = { key, text: true, x0: l.x ?? (r0.left + r0.width / 2 - sr.left) / sr.width * 100, y0: l.y ?? (r0.top + r0.height / 2 - sr.top) / sr.height * 100, px: e.clientX, py: e.clientY, w: sr.width, h: sr.height };
      stage.setPointerCapture(e.pointerId);
      return;
    }
    const xo = e.target.closest("[data-ly-key]") || document.elementsFromPoint(e.clientX, e.clientY).map((x) => x.closest("[data-ly-key]")).find((x) => x && stage.contains(x));   // an add-on's layer (a smart overlay): its box
    const hit = xo || e.target.closest(".c, .th") || document.elementsFromPoint(e.clientX, e.clientY).map((x) => x.closest(".c, .th")).find((x) => x && stage.contains(x)), m = hit && /\b(c|t)(\d+)\b/.exec([...hit.classList].filter((k) => k !== "c" && k !== "th").join(" "));
    if (!m && !xo) return;
    const key = xo ? xo.dataset.lyKey : `${m[1] === "c" ? "characters" : "things"}.${m[2]}`, [x0, y0] = placeOf(key, hit), rect = stage.getBoundingClientRect();
    e.preventDefault(); stage.focus();
    LY_SEL[opts.id] = key; redraw();
    drag = { key, x0, y0, px: e.clientX, py: e.clientY, w: rect.width, h: rect.height };
    stage.setPointerCapture(e.pointerId);
  });
  stage.addEventListener("pointermove", (e) => {
    if (!drag) return;
    const dx = (e.clientX - drag.px) / drag.w * 100, dy = (e.clientY - drag.py) / drag.h * 100;
    put(drag.key, "x", clamp(drag.key, "x", drag.x0 + dx));
    put(drag.key, "y", clamp(drag.key, "y", isC(drag.key) && !drag.text ? drag.y0 - dy : drag.y0 + dy));
    redraw();
  });
  const end = () => { drag = null; };
  stage.addEventListener("pointerup", end); stage.addEventListener("pointercancel", end);
  stage.addEventListener("keydown", (e) => {
    const step = e.shiftKey ? 5 : 1, key = LY_SEL[opts.id], d = { ArrowLeft: [-step, 0], ArrowRight: [step, 0], ArrowUp: [0, -step], ArrowDown: [0, step] }[e.key];
    if (!d || !key) return;
    e.preventDefault();
    const [x0, y0] = placeOf(key, $(".ly-on", stage));
    put(key, "x", clamp(key, "x", x0 + d[0])); put(key, "y", clamp(key, "y", isC(key) ? y0 - d[1] : y0 + d[1]));
    redraw();
  });
  redraw();
  return { redraw };
}
// A scene's pictures' names, for the layer list.
const scenePicName = (r, c, key) => { if (TEXT_LAYERS.includes(key)) return TEXT_LAYER_NAME[key]; const [kind, k] = key.split("."), id = (c.images?.[kind] || [])[Number(k)], word = kind === "characters" ? "Character" : "Thing";
  return `${kind === "characters" ? "👤" : "◆"} ${id ? picOf(r, id)?.name || `${word} ${Number(k) + 1}` : `${word} ${Number(k) + 1}`}`; };
// Where a character or thing can be put (the server checks the same): one set for a template's cast and a scene's layers.
const LY_RANGE = { x: [-150, 250], rotate: [-180, 180], turn: [-180, 180], tilt: [-90, 90], opacity: [5, 100], z: [0, 99] };   // (2026-12-01: x and a thing's y wide enough to sit fully off screen)
const lyRange = (key, f) => { if (key.startsWith("overlays.")) return f === "size" ? [10, 100] : f === "z" ? LY_RANGE.z : [0, 100];
  const ch = key.startsWith("characters."); return f === "y" ? (ch ? [-30, 60] : [-150, 250]) : f === "size" ? (ch ? [5, 150] : [2, 150]) : LY_RANGE[f]; };
// Who makes this clip: an online site (copy its prompt and open the site), or this Mac (a local renderer, or the
// studio from a template, or a custom scene), where there's no site to paste into.
function clipMaker(c, site) {
  const m = c.maker_effective || "site";
  const s = m.startsWith("site:") ? siteOf(m.slice(5)) : m === "site" ? site : null;
  if (s && !s.local) return { site: s, here: false };
  return { site: s, here: true, by: s ? s.name : m === "custom" ? "a custom scene written by Claude" : "the studio, from its template" };
}
// (2026-12-08, owner) this scene waiting in the build queue or being made on this Mac (its Clip details offer Cancel build)
const sceneJob = (r, c) => c.rendering || BUILDS.jobs.some((j) => j.kind === "scene" && j.video === r.id && j.clip === c.id);
// before: buttons to show at the start of the row (the video page's document buttons), passed in rather than
// replaced into the markup from outside (review 2026-12-23).
function clipInspector(r, c, i, projSite, scriptOnly, before = "") {
  const mk = clipMaker(c, projSite), site = mk.here ? null : mk.site;
  // (2026-12-08, owner: "merge the clips editor's BG and Images tabs into the template editor's") a scene made here from a
  // template has them in its template pop-up (Backgrounds → This scene's; Staging → Element-wise → Picture); a scene
  // made at a site keeps them here (its pictures go into the prompt). Stored as before either way.
  const hosted = mk.here && !!tplOf(c.template_effective);
  return `<div class="re-sec">
    <div class="row between"><h3 class="re-h"><span class="c-name" data-tip="Double-click to rename">${esc(clipLabel(c, i))}</span></h3>
      <span class="row" style="gap:4px">${before}<button class="ghost small icon-only c-up" ${i ? "" : "disabled"} data-tip="Move earlier" aria-label="Move earlier">←</button><button class="ghost small icon-only c-down" ${i < r.clips.length - 1 ? "" : "disabled"} data-tip="Move later" aria-label="Move later">→</button>
        <span class="badge ${esc(c.status)}">${esc(c.status)}</span></span></div>
    <details class="pd-sec" id="cs-idea"><summary>${clippingView ? "Moment to cut" : "Idea"}<span class="ep-hint">${esc(c.prompt ? short(c.prompt, 40) : "empty")}</span></summary>
    <textarea class="c-prompt" rows="3" aria-label="${clippingView ? "Moment to cut" : "Idea"}">${esc(c.prompt)}</textarea>
    <textarea class="c-desc" rows="1" placeholder="Note for you (not sent to the site), e.g. hook shot" aria-label="Note for you">${esc(c.description || "")}</textarea>
    </details>
    <details class="pd-sec scene-more" id="cs-scene"><summary>Scene<span class="ep-hint">${esc(sceneSummary(c, hosted) || (hosted ? "narration, length" : "narration, camera, length"))}</span></summary>${sceneFields(c, r.setup || SS_DEFAULTS, [...(reelProject(r)?.templates || []), ...(r.templates || [])], hosted)}</details>
    ${hosted ? "" : sceneBg(r, c) + scenePictures(r, c)}
    ${scriptOnly || mk.here ? "" : `<details class="pd-sec" id="cs-prompt"><summary>Prompt that's copied</summary><div class="full-prompt">${esc(c.full_prompt)}</div></details>`}
    <div class="row" style="margin-top:10px;gap:6px">
      ${scriptOnly ? "" : c.status === "waiting" ? `<button class="ghost small c-cancel">Stop waiting</button>`
        : mk.here ? ""
        : `<button class="small c-go" ${site ? "" : "disabled"}>Copy prompt &amp; open ${esc(site?.name || "site")}</button>`}
    </div>
    ${mk.here && !scriptOnly ? `<div class="muted c-make-note c-detail" style="font-size:var(--size-small);margin-top:4px">🖥 Made on this Mac by ${esc(mk.by)}${c.rendered ? ` · last made ${esc(fmtDate(c.rendered.at))} in ${secs(c.rendered.ms / 1000)} s` : ""}. Pictures and words come from the scene and its template; its voice (🎙 Voice) plays with it here and is mixed in at Build.${c.template_effective ? "" : " <b>Pick a template</b> (Scene → Template) to make it."}</div>` : ""}
    ${sceneJob(r, c) ? `<div class="row c-detail c-building" style="gap:6px;margin-top:8px;flex-wrap:wrap"><span class="muted" style="font-size:var(--size-small)">⏳ ${c.rendering ? "Being made on this Mac" : "Waiting in the build queue"}</span><button type="button" class="ghost small c-cancel-build" data-tip="${c.rendering ? "Stop making it now: nothing is saved, its video stays as it was" : "Take it out of the build queue: it isn't made"}">✕ Cancel build</button></div>` : ""}
    ${scriptOnly || !(mk.here || c.file) ? "" : `<div class="row c-detail" style="gap:6px;margin-top:8px;flex-wrap:wrap">${mk.here ? `<button type="button" class="ghost small c-spec" data-tip="Everything needed to make this scene (frame, words, pictures, template and its settings), to give to an AI model or agent">📋 Copy scene instructions</button>` : ""}
      ${c.file ? `<span class="row" style="gap:4px">${exportSpeedSel("small")}<button type="button" class="ghost small c-export" data-tip="Export this clip, cropped and fitted, to user-data/work/exports/ (shown in Finder), at the speed beside it">⬇ Export this clip</button></span>` : ""}</div>`}
    ${site && limitOf(site) && !scriptOnly ? `<div class="muted c-detail ${atLimit(site) ? "err" : ""}" style="font-size:var(--size-small);margin-top:4px">${esc(site.name)}: ${esc(limitText(site))}</div>` : ""}
    ${c.original ? `<div class="row c-detail" style="gap:6px;margin-top:6px">${sourceLine(c).replace("margin-top:6px", "margin-top:0")}${help("Its video as downloaded: user-data/" + c.original)}</div>` : ""}
    ${c.error ? `<div class="err">${esc(c.error)}</div>` : ""}
    ${c.status === "waiting" && waitedMinutes(c) >= LONG_WAIT_MIN ? `<div class="alert warn" style="margin-top:8px;font-size:var(--size-small)">
      <b>Still waiting after ${waitedMinutes(c)} minutes.</b> If ${esc(site?.name || "the site")} asked you to sign in again, sign in there, generate and download the video,
      or add it with 📎. <b>Stop waiting</b> cancels.</div>` : ""}
  </div>
`;
}

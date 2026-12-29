// ---- ＋ → Draw a character / a scene / an object: one drawing board in three modes. Layers keep parts apart (for a
// character, the layers are its rig: whatever is on "Arm, left" moves as the left arm). Ready-made shapes for each
// mode, plus ellipse, box, pen and line; every shape can be moved, resized, flipped, recoloured, copied and mirrored.
// Saved as SVG code in your images (a character comes out rigged; a scene is a 9:16 place; an object a thing).
const SKIN0 = "#e3ad78", SKIN1 = "#c99567", INK0 = "#2b1d14", HAIR0 = "#1d1410";
const dcArm = (x, sleeve, len, hand = SKIN0) => `<rect x="${x}" y="156" width="17" height="98" rx="8.5" fill="${SKIN0}"/><rect x="${x - 1}" y="154" width="19" height="${len}" rx="9" fill="${sleeve}"/><circle cx="${x + 8.5}" cy="256" r="10" fill="${hand}"/>`;
const dcLeg = (x, trousers, shoe, shortsTo = 0) => `<rect x="${x}" y="248" width="20" height="132" rx="9" fill="${shortsTo ? SKIN0 : trousers}"/>${shortsTo ? `<rect x="${x - 2}" y="246" width="24" height="${shortsTo}" rx="8" fill="${trousers}"/>` : ""}<path d="M${x - 4} 380 Q${x - 4} 366 ${x + 10} 366 Q${x + 26} 366 ${x + 28} 380 Z" fill="${shoe}"/>`;
const dcPair = (fn) => [["arm-l", fn(46)], ["arm-r", fn(137)]];
const dcLegs = (fn) => [["leg-l", fn(79)], ["leg-r", fn(101)]];
const dcEars = (l, r, y = 97) => `<circle cx="${l}" cy="${y}" r="9" fill="${SKIN1}"/><circle cx="${r}" cy="${y}" r="9" fill="${SKIN1}"/>`;
const dcNeck = `<rect x="92" y="124" width="16" height="30" rx="6" fill="${SKIN1}"/>`;
// [category, [[name, [[layer, svg], …]], …], thumbnail viewBox]
// (2026-12-03, owner) The ready-made shapes are files in this folder's "user-readymade-shapes/": since 2026-12-16 a pack
// is a folder (pack.json, then one file per shape with its SVG and description; an old one-file <pack>.json still reads), read each time the desk opens (GET /api/drawing-desk/packs). DESK_PRE[mode] = the shape lists as the
// board uses them: [category, [[shape name, [[layer ("" = the one you're on), markup]], its own viewBox?]], viewBox].
const DESK_PRE = { character: [], scene: [], object: [] };
// (2026-12-03, owner) the ? beside Ready-made shapes: who to ask for more (no folders or files named, as for a missing add-on)
const DESK_MORE_SHAPES = "To get more ready-made shapes, contact the app administrator. ★ Your SVGs, at the bottom of this list, also lets you reuse your own pictures.";
async function deskPacks() {
  const d = await fetch("/api/drawing-desk/packs", { cache: "no-store" }).then((r) => r.ok ? r.json() : null).catch(() => null);
  if (!d) { toast("The ready-made shapes couldn't be read (user-readymade-shapes): the desk opens without them."); return; }
  if ((d.problems || []).length) toast(`Some ready-made shapes were left out: ${d.problems.slice(0, 2).join("; ")}${d.problems.length > 2 ? "…" : ""}`);
  const parse = (svg) => {
    const doc = new DOMParser().parseFromString(svg, "image/svg+xml"), root = doc.documentElement;
    if (root.nodeName !== "svg" || doc.querySelector("parsererror")) return null;
    const vb = root.getAttribute("viewBox") || "";   // (code review 2026-12-08 #32) only numbers go into the page's markup
    return { vb: /^-?[\d.]+([ ,]+-?[\d.]+){3}$/.test(vb.trim()) ? vb.trim() : "", parts: [...root.children].filter((g) => g.hasAttribute("data-desk-layer")).map((g) => [g.getAttribute("data-desk-layer"), g.innerHTML]) };
  };
  for (const mode of Object.keys(DESK_PRE)) {
    DESK_PRE[mode] = [...(d.packs || [])].filter((pk) => (pk.for || []).includes(mode)).sort((a, b) => (a.order - b.order) || a.name.localeCompare(b.name))
      .flatMap((pk) => pk.categories.map((c) => [c.name, c.shapes.map((s) => { const x = parse(s.svg); return x && x.parts.length ? [s.name, x.parts, s.own_view ? x.vb : undefined] : null; }).filter(Boolean), c.viewBox]))
      .filter(([, list]) => list.length);
  }
}
const DC_MODES = {
  character: { title: "Draw a character", w: 200, h: 400, layer: "head", tags: "character, rigged",
    layers: [["hair-back", "Hair (behind)", "", "Hair"], ["leg-l", "Leg, left", "leg-l"], ["leg-r", "Leg, right", "leg-r"], ["body", "Body", ""], ["arm-l", "Arm, left", "arm-l"], ["held-l", "Held item, left hand (moves with the left arm)", "held-l"], ["arm-r", "Arm, right", "arm-r"], ["held", "Held item, right hand (moves with the right arm)", "held"],
      ["head", "Head and hair", "head"], ["face", "Face details (brows, nose, glasses)", "head"], ["eyes", "Eyes (blink)", "eyes"], ["mouth-closed", "Mouth, closed", "mouth-closed"], ["mouth-open", "Mouth, open (while talking)", "mouth-open"]],
    note: "Draw each part on its own layer: arms hang down from the shoulder, legs from the hip, the head sits on the neck. The open mouth is hidden except while talking (pick its layer to see it).",
    guide: `<circle cx="100" cy="92" r="46" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="62" y="148" width="76" height="108" rx="24" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="46" y="156" width="17" height="100" rx="8" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="137" y="156" width="17" height="100" rx="8" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="79" y="248" width="20" height="132" rx="9" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="101" y="248" width="20" height="132" rx="9" fill="none" stroke="#88a" stroke-dasharray="3 3"/><path d="M0 380 H200" stroke="#88a"/>` },
  scene: { title: "Draw a scene (a place)", w: 540, h: 960, layer: "middle", tags: "place, background",
    layers: [["sky", "Sky (and walls)", ""], ["far", "Far away", ""], ["middle", "Middle", ""], ["ground", "Ground and water", ""], ["front", "In front", ""]],
    note: "A 9:16 place to stand characters in front of: sky at the back, things further away on the layers below it, the ground, then anything in front. It's used as a scene's place picture (background).",
    guide: `<g fill="none" stroke="#88a" stroke-dasharray="6 6"><path d="M180 0 V960 M360 0 V960 M0 320 H540 M0 640 H540"/><rect x="0" y="0" width="540" height="960"/></g>` },
  object: { title: "Draw an object (a thing)", w: 200, h: 200, layer: "main", tags: "thing",
    layers: [["back", "Behind", ""], ["main", "Main", ""], ["details", "Details", ""], ["front", "In front", ""]],
    note: "A thing for scenes (a prop at the bottom corners, or anything in Pictures in this scene). Keep it centred with a little room around it.",
    guide: `<g fill="none" stroke="#88a" stroke-dasharray="4 4"><rect x="10" y="10" width="180" height="180"/><path d="M100 0 V200 M0 100 H200"/></g>` },
};
const DC_MIRROR = { "leg-l": "leg-r", "leg-r": "leg-l", "arm-l": "arm-r", "arm-r": "arm-l" };
const DC_FACE = new Set(["eyes", "brows", "mouth"]);   // movable parts drawn in the head (on top of it)
const dcIcon = (d) => `<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="1.800" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${d}</svg>`;
const DC_TOOLS = [["select", '<path d="M6 3.500l12.500 9-5.700 1L10 19.500z"/>', "Select and drag (Delete removes, arrows nudge)", "Select"], ["fill", '<path d="M11 3.500l8 8-7 7a1.500 1.500 0 0 1-2.100 0l-5.400-5.400a1.500 1.500 0 0 1 0-2.100z"/><path d="M4.500 12h14M20.500 16s1.500 2 1.500 3a1.500 1.500 0 0 1-3 0c0-1 1.500-3 1.500-3z"/>', "Fill: click a shape on the layer you're on to give it the fill colour (Shift-click: its line colour). Works inside ready-made shapes too, one piece at a time", "Fill"],
  ["ellipse", '<circle cx="12" cy="12" r="8"/>', "Ellipse", "Circle"], ["rect", '<path d="M4 6h16v12H4z"/>', "Rectangle", "Box"], ["round", '<rect x="4" y="6" width="16" height="12" rx="4.500"/>', "Rounded box", "Rounded"],
  ["pen", '<path d="M4 20l1-4.500L16 4.500a2 2 0 0 1 3 0l.5.5a2 2 0 0 1 0 3L8.500 19z"/><path d="M14 6.500l3.500 3.500"/>', "Draw freehand", "Pen"], ["line", '<path d="M5 19L19 5"/>', "Line", "Line"]];
const DC_IC_FLIP = '<path d="M12 3v18" stroke-dasharray="2 3"/><path d="M9 7L3 17h6zM15 7l6 10h-6z"/>', DC_IC_MIRROR = '<path d="M4 8h15M15.500 4.500L19 8l-3.500 3.500M20 16H5M8.500 12.500L5 16l3.500 3.500"/>', DC_IC_FRONT = '<path d="M5 4h14M12 20V8.500M7 13l5-5 5 5"/>';
// The desk opens with its ready-made shapes read fresh from its folder (2026-12-03)
async function drawBoard(mode = "character", opts = {}) { await deskPacks(); return drawBoardNow(mode, opts); }
function drawBoardNow(mode = "character", opts = {}) {
  const b = dcState(mode);
  b.edit = opts.edit || null;   // a picture of yours being changed (Edit → Drawing desk, 2026-12-01): saved back into it
  b.variant = opts.variant || null;   // (2026-12-03) a variant of it: {image, id ("" = a new one), name, of}
  MV.id = "";   // its Movements start empty (a picture being changed: its own)
  if (b.edit) { MV.id = "draft-" + mode; MV.st = structuredClone(b.edit.moves || {}); }
  b.gone = new AbortController();   // the desk's own listeners on the shared pop-up body end when it closes
  // (2026-12-01) a scene's moving elements (a rigged picture added to it: e1, e2…), each one's own movements, the scene
  // timeline that combines them, and the scene's other moves; built (Skeleton → Build a scene) or drawn
  b.build = !!opts.build; b.els = {}; b.elMoves = {}; b.timeline = []; b.ownCustom = [];
  b.newEl = () => { let n = 1; while (b.els[`e${n}`]) n++; return `e${n}`; };
  modal(dcBoardHtml(b), (fd) => dcSave(b, fd), { cls: "wide xwide", onClose: () => { b.gone.abort(); $(".tp-stage", $("#modal-body"))?._stop?.(); } });
  b.root = $("#modal-body"); b.svg = $(".dc-svg", b.root); b.L = (k) => $(`g[data-layer="${k}"]`, b.svg);
  wireTagEditors(b.root);
  dcCore(b);
  dcWirePresets(b);
  dcWireTools(b);
  dcWireSelection(b);
  dcWireLayers(b);
  dcMouths(b);
  dcExport(b);
  dcWireTabs(b);
  b.sceneMoves = () => dcSceneMoves(b);
  b.drawPresets(); b.showMouth(); b.counts(); b.objPv();
  if (b.edit) b.loadForEdit(b.edit);
  if (b.build) {   // Build a scene: a sky and the ground to start with; items are added from the shapes and dragged into place
    const ci = (n) => b.PRE.findIndex(([c]) => c === n);
    b.putPreset(ci("Skies"), 0, true); b.putPreset(ci("Ground and water"), 0, true);
    const cat = ci("Sun, moon, clouds"); if (cat >= 0) { b.st.cat = cat; $(".dc-cats", b.root).value = String(cat); b.drawPresets(); }
    b.select(null); b.st.undo = []; b.st.redo = []; b.histBtns(); MODAL.dirty = false;
    $(".sb-sky", b.root)?.addEventListener("change", (e) => b.putPreset(ci("Skies"), Number(e.target.value), true));
    $(".sb-ground", b.root)?.addEventListener("change", (e) => b.putPreset(ci("Ground and water"), Number(e.target.value), true));
  }
}
// Which desk a picture of yours opens on: a character (rigged, or tagged character), a place, or else an object.
// The drawing desk's state: its kind (character, scene, object), size, layers (a movable part adds one), ready-made
// shapes, and what's chosen (tool, layer, colours, selection, undo and redo). The parts below add the board's
// elements (root, svg, L) and their own functions to it.
function dcState(mode) {
  // (2026-12-03) the shapes come from the packs in user-readymade-shapes/ (the animals pack is for characters and objects)
  const M = DC_MODES[mode], W = M.w, H = M.h, LAYERS = M.layers.map((x) => [...x]), PRE = DESK_PRE[mode] || [];   // (2026-12-03) from the packs, read as the desk opened
  const KIND_TAG = { character: "character", scene: "place", object: "thing" }[mode];
  const layerBtn = ([k, l, part]) => `<option value="${esc(k)}" ${k === st.layer ? "selected" : ""}>${esc(l)}${part ? " 🦴" : ""}</option>`;   // (2026-12-01) the layer picker is a dropdown
  const st = { tool: "select", layer: M.layer, fill: mode === "scene" ? "#5d8f3a" : "#e3ad78", stroke: "#2b1d14", sw: 0, sel: null, undo: [], redo: [], cat: 0 };
  const thumb = (parts, vb) => `<svg viewBox="${vb}" xmlns="http://www.w3.org/2000/svg">${(parts.length > 3 ? parts.slice(0, 1) : parts).map(([, svgs]) => svgs.replaceAll("{ID}", "t" + Math.random().toString(36).slice(2, 7))).join("")}</svg>`;
  const ASPECT_LAYER = {};   // a movable part's layer → its aspect (Catalog → Templates → Movable aspects)
  const keepPivot = {};   // a picture being changed: each part's own pivot, kept while the part isn't moved or resized
  return { mode, M, W, H, LAYERS, PRE, KIND_TAG, st, layerBtn, thumb, ASPECT_LAYER, keepPivot };
}
// The drawing desk's window: Drawing desk, Movements and Preview tabs, and at the bottom what it is called (Details; 2026-12-26, owner: a section, not a tab)
const DESK_HELP = "Draw a picture out of shapes: pick ready-made ones or draw your own, and put each on a layer. On a character the layers are its parts (head, arms, legs, eyes, mouth), so once saved it talks, blinks, waves and walks in your scenes. Movements sets how its parts move, Preview plays it in a scene, and Details at the bottom holds its name, tags and description.";
function dcBoardHtml(b) {
  const { mode, M, W, H, LAYERS, PRE, KIND_TAG, st, layerBtn } = b;
  const ci = (n) => PRE.findIndex(([c]) => c === n), opts = (n) => (PRE[ci(n)]?.[1] || []).map(([nm], i) => `<option value="${i}">${esc(nm)}</option>`).join("");
  return `<h2>${b.variant ? (b.variant.id ? `Change the variant “${esc(b.variant.name)}” of “${esc(b.variant.of)}”` : `A new variant of “${esc(b.variant.of)}”`) : b.edit ? `Change “${esc(b.edit.name)}”` : b.build ? "Build a scene" : esc(M.title)} ${help(DESK_HELP, { label: "What the drawing desk is", link: ["/help-drawing-desk", "Read the full how-to"] })}</h2>
    ${tabBar([["desk", b.build ? "Scene" : "Drawing desk"], ["moves", "Movements"], ["see", "Preview"]], "desk", { attr: "dct", cls: "imp-tabs dc-tabs", label: "Making it" })}
    <div class="dc-pane" data-dcp="desk"><div class="dc-wrap">
      <div class="dc-rail" role="group" aria-label="Tools">${DC_TOOLS.filter(([k]) => !b.build || k === "select" || k === "fill").map(([k, ic, tip, l]) => `<button type="button" class="dc-tool" data-tool="${k}" aria-pressed="${k === st.tool}" data-tip="${esc(tip)}">${dcIcon(ic)}<span>${l}</span></button>`).join("")}</div>
      <div class="dc-left"><div class="dc-tools">
        <label class="dc-col" data-tip="Fill colour (of new shapes, and of the selected one)"><input type="color" class="dc-fill" value="${st.fill}">Fill</label>
        <label class="dc-col" data-tip="Line colour"><input type="color" class="dc-stroke" value="${st.stroke}">Line</label>
        <label class="dc-col" data-tip="Line width (0 = no line)">Width<input type="number" class="dc-sw" min="0" max="20" step="0.5" value="${st.sw}"></label>
        <span class="dc-sep"></span><span class="dc-selbtns" role="group" aria-label="The picked shape">${[["smaller", '<path d="M5 12h14"/>', "Smaller"], ["bigger", '<path d="M12 5v14M5 12h14"/>', "Bigger"], ["flip", DC_IC_FLIP, "Flip left ↔ right"], ["dup", LINE.duplicate, "Duplicate"],
          ...(mode === "character" ? [["mirror", DC_IC_MIRROR, "Copy to the other side (left ↔ right arm or leg)"]] : []),
          ["back", LINE.down, "Send backward one step in its layer"], ["fwd", LINE.up, "Bring forward one step in its layer"], ["front", DC_IC_FRONT, "Bring to front in its layer"], ["del", LINE.trash, "Remove"]].map(([k, ic, tip]) => `<button type="button" class="dc-b dc-${k}" data-tip="${tip}" aria-label="${tip}" disabled>${dcIcon(ic)}</button>`).join("")}</span>
        <span class="dc-hist"><button type="button" class="dc-b dc-undo" data-tip="Undo (⌘Z)" aria-label="Undo" disabled>${dcIcon(LINE.undo)}</button><button type="button" class="dc-b dc-redo" data-tip="Redo (⌘⇧Z)" aria-label="Redo" disabled>${dcIcon(LINE.redo)}</button></span></div>
      <div class="dc-board"><svg class="dc-svg mode-${mode}" tabindex="0" viewBox="0 0 ${W} ${H}" xmlns="http://www.w3.org/2000/svg">
        <g class="dc-guide" pointer-events="none" opacity=".6">${M.guide}</g>${LAYERS.map(([k]) => `<g data-layer="${k}"></g>`).join("")}</svg></div>
      <div class="dc-view"><label class="check"><input type="checkbox" role="switch" class="dc-guide-on" checked> Show the guide</label>
        <label class="check"><input type="checkbox" role="switch" class="dc-solo"> Edit selected layer ${help("Only the shapes on the layer you draw on can be picked, moved or changed; the other layers can't be touched. Pick another layer in Layer you draw on to work there.")}</label>
        <label class="dc-othl">Other layers <select class="dc-others" aria-label="Other layers"><option value="show">Show</option><option value="dim">Dim</option><option value="hide">Hide</option></select></label><span class="grow"></span>
        ${mode === "character" ? `<button type="button" class="ghost small dc-start" data-tip="Start from a built character (its shapes go on the right layers), to change it">Start from a built character</button>` : ""}
        <button type="button" class="ghost small dc-clear">Clear all</button></div></div>
    <div class="dc-right">
      ${b.build ? `<section class="dc-sec"><h3>Sky and ground</h3><div class="ss-grid"><label>Sky</label><select class="sb-sky">${opts("Skies")}</select><label>Ground</label><select class="sb-ground">${opts("Ground and water")}</select></div></section>` : ""}
      <section class="dc-sec dc-shapes"><h3>${b.build ? "Add items" : "Ready-made shapes"} ${help(DESK_MORE_SHAPES)}</h3>
        <select class="dc-cats" aria-label="Which ready-made shapes">${PRE.map(([c], i) => `<option value="${i}" ${i === 0 ? "selected" : ""}>${esc(c)}</option>`).join("")}<option value="mine">★ Your SVGs (your own SVG images, to reuse)</option></select>
        <input type="search" class="dc-mine-q" placeholder="Search your SVGs…" hidden style="margin-top:6px">
        <div class="dc-presets"></div>
        <div class="muted dc-tipline">${b.build ? "Press one to add it, then drag it into place. − and ＋ resize the one picked. ★ Your own pictures bring their movements with them." : "Press one to add it, then move, resize or recolour it."}</div></section>
      <section class="dc-sec"><h3>Layer you draw on ${help(M.note)}</h3><select class="dc-layers" aria-label="Layer you draw on">${LAYERS.map(layerBtn).join("")}</select>
        <div class="muted dc-layer-n"></div>
        <div class="row" style="gap:6px;margin-top:8px"><button type="button" class="ghost small dc-addpart" data-tip="Add a part that moves (a tail, wings, ears…) as a layer of its own">＋ A movable part</button>${help(`A movable part is a layer that moves in scenes as a named part. Only parts listed in Catalog → Templates → Movable aspects with the tag “${KIND_TAG}” can be added here; add new kinds of part there first. Movements (the next tab) then move them.`)}</div>
        <details class="dc-order"><summary>Reorder layers</summary><div class="muted" style="font-size:var(--size-small);margin:4px 0 6px">Drag a layer up to bring it to the front, down to send it back.${mode === "character" ? " The saved character keeps this order. Held items stay in their arm and face parts (eyes, mouths, brows) in the head, so they move with them: their order counts among themselves." : ""}</div><div class="dc-order-list"></div></details></section>
      ${mode === "character" ? `<section class="dc-sec"><details class="dc-mouths"><summary>Mouth shapes (for lip sync)</summary>
        <div class="muted" style="font-size:var(--size-small);margin:4px 0 6px">The nine mouth shapes (A to H, and X at rest) show while the character talks with Lip sync on. Make them from the character's mouth, or add ready-made ones from Ready-made shapes → Mouth shapes.</div>
        <label>Make them from</label><select class="dc-mouth-src" aria-label="Which mouth to make the shapes from"></select>
        <button type="button" class="dc-mouth-make" style="margin-top:6px;width:100%">Make all mouth shapes from this mouth</button>
        <div class="dc-mouth-row" hidden></div></details></section>` : ""}</div></div></div>
    <div class="dc-pane" data-dcp="moves" hidden></div>
    <div class="dc-pane dc-see" data-dcp="see" hidden><div class="muted dc-parts-sum" style="font-size:var(--size-small);margin-bottom:8px"></div>${mode === "object" ? `<div class="dc-objpv"></div>` : previewBox("tp-mid")}</div>
    ${detailsBoard({ name: b.edit?.name || "", namePlaceholder: mode === "character" ? "e.g. Robo the robot" : mode === "scene" ? "e.g. Village by the river" : "e.g. Red gift box", tags: b.edit ? (b.edit.tags || []).join(", ") : "", own: b.edit ? [] : ["2d", "drawn", ...M.tags.split(", ")], about: b.edit?.description || "",
      buttons: `<button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save" data-tip="Keeps it with your pictures in the library">${b.edit ? "Save changes" : "Save to library"}</button>` })}`;
}
// A scene's Movements tab (2026-12-01): 🧩 Elements, each moving element's own movements (as on its picture: on or off,
// speed, amount, more added), and 🎬 Scene timeline, which combines them: each entry one element's movement from a time
// (or after another ends), for some seconds or till the end, overlapping as they like; ▶ plays the scene with them.
function sceneMovesPane(b) {
  const { root, svg } = b, pane = $('[data-dcp="moves"]', root);
  const on = [...new Set($$("[data-el]", svg).map((x) => x.dataset.el))].filter((e) => b.els[e]);
  const ui = b.smUi ||= { tab: "els", el: "" };
  if (!on.includes(ui.el)) ui.el = on[0] || "";
  $(".tp-stage", pane)?._stop?.();
  if (!on.length) { pane.innerHTML = `<div class="muted" style="padding:12px">No moving elements yet. In ${b.build ? "Add items" : "Ready-made shapes"} pick ★ Your SVGs and add a rigged picture (🦴: birds, a city with window lights…): it comes in as an element with its movements, and they show here.</div>`; return; }
  const nameOf = (e) => `${b.els[e].name} (${e})`, partsOf = (e) => b.els[e]?.parts || [];
  const mvs = (e) => (S.movements || []).filter((m) => !m.action && moveType(m) === "rigged-2d").sort((p, q) => (moveFits(q, partsOf(e)) - moveFits(p, partsOf(e))) || p.name.localeCompare(q.name));
  const row = (t, i) => `<div class="sm-row" data-i="${i}"><b class="sm-n">${i + 1}</b>
      <select class="sm-e" aria-label="Element">${on.map((e) => `<option value="${esc(e)}" ${t.element === e ? "selected" : ""}>${esc(nameOf(e))}</option>`).join("")}</select>
      <select class="sm-m" aria-label="Movement"><option value="">Pick a movement…</option>${mvs(t.element).map((m) => `<option value="${esc(m.id)}" ${t.movement === m.id ? "selected" : ""}>${moveFits(m, partsOf(t.element)) ? "" : "✕ "}${esc(m.name)}</option>`).join("")}</select>
      <select class="sm-after" aria-label="Starts"><option value="">starts at</option>${b.timeline.slice(0, i).map((_, k) => `<option value="${k}" ${t.after === k ? "selected" : ""}>starts after #${k + 1} ends</option>`).join("")}</select>
      <span class="sm-at" ${t.after != null ? "hidden" : ""}><input type="number" class="sm-from" min="0" max="600" step="0.1" value="${t.from ?? 0}" aria-label="Starts at (seconds)"> s</span>
      <span>for <input type="number" class="sm-for" min="0.1" max="600" step="0.1" value="${t.to != null ? +(t.to - (t.from || 0)).toFixed(2) : ""}" placeholder="till the end" aria-label="For (seconds)"> s</span>
      <button type="button" class="ghost small icon-only sm-del" aria-label="Take it off" data-tip="Take it off">✕</button></div>`;
  pane.innerHTML = `${tabBar([["els", "🧩 Elements"], ["tl", "🎬 Scene timeline"]], ui.tab, { attr: "smt", cls: "imp-tabs", label: "Scene movements" })}
    <div class="sm-p" data-smp="els" ${ui.tab === "els" ? "" : "hidden"}><div class="ss-grid" style="margin:8px 0"><label>Showing</label><select class="sm-el" aria-label="Which element">${on.map((e) => `<option value="${esc(e)}" ${e === ui.el ? "selected" : ""}>${esc(nameOf(e))}</option>`).join("")}</select></div>
      <div class="muted" style="font-size:var(--size-small);margin-bottom:6px">This element's own movements, always on in the scene (as on its picture): turn one off, change its speed or amount, or add more. Combine them over time in 🎬 Scene timeline.</div><div class="sm-elpane"></div></div>
    <div class="sm-p" data-smp="tl" ${ui.tab === "tl" ? "" : "hidden"}><div class="muted" style="font-size:var(--size-small);margin:8px 0">Combine the elements' movements over time: each starts at a time or after another ends, and runs for some seconds or till the end. They can overlap (birds flap while the lights flicker) or follow each other. ✕ in a list: that movement doesn't fit the element's parts.</div>
      <div class="sm-rows">${b.timeline.map(row).join("") || `<div class="muted" style="font-size:var(--size-small)">Nothing on the timeline yet.</div>`}</div>
      <div class="row" style="gap:6px;margin-top:8px"><button type="button" class="ghost small sm-add">＋ A movement on the timeline</button> ${fromCatalog("movements")}</div>
      <div class="sm-pvw" style="margin-top:10px;max-width:260px">${previewBox("tp-mid")}</div><div class="muted" style="font-size:var(--size-small)">▶ plays the scene with its elements' movements and the timeline (8 s).</div></div>`;
  wireTabBar(pane, "smt", (k) => { ui.tab = k; if (k !== "tl") $(".sm-pvw .tp-stage", pane)?._stop?.(); }, { panes: [".sm-p", "data-smp"] });
  const showEl = () => {   // the element's own movements, in the same panel a picture's are changed in
    const e = ui.el, box = $(".sm-elpane", pane);
    MV.st = b.elMoves[e] ||= { moves: {}, custom: [] }; MV.sel = "c0"; MV.mode = MV.st.custom.length ? "" : "add";   // none yet: the list to add from
    const x = { id: `draft-scene-${e}`, name: b.els[e].name, rig: partsOf(e), tags: imageOf(b.els[e].src)?.tags || [], moves: MV.st };
    box.innerHTML = movesPanel(x, true);
    wireMovesPanel(box, x, { embedded: true, noActs: true, parts: () => partsOf(e), pic: () => ({ svg: b.els[e].svg || "" }) });
  };
  showEl();
  $(".sm-el", pane).addEventListener("change", (e) => { ui.el = e.target.value; showEl(); });
  const rows = $(".sm-rows", pane), redraw = () => { ui.tab = "tl"; sceneMovesPane(b); }, dirty = () => { MODAL.dirty = true; };
  rows.addEventListener("change", (ev) => {
    const r = ev.target.closest(".sm-row"); if (!r) return;
    const i = Number(r.dataset.i), t = b.timeline[i];
    if (ev.target.matches(".sm-e")) { t.element = ev.target.value; const mm = movementOf(t.movement); if (t.movement && (!mm || !moveFits(mm, partsOf(t.element)))) t.movement = ""; dirty(); return redraw(); }
    if (ev.target.matches(".sm-m")) t.movement = ev.target.value;
    if (ev.target.matches(".sm-after")) { if (ev.target.value === "") delete t.after; else t.after = Number(ev.target.value); dirty(); return redraw(); }
    const from = Math.max(0, Number($(".sm-from", r).value) || 0), len = $(".sm-for", r).value === "" ? null : Math.max(0.1, Number($(".sm-for", r).value) || 0.1);
    t.from = t.after != null ? 0 : from; if (len == null) delete t.to; else t.to = +(t.from + len).toFixed(2);
    dirty();
  });
  rows.addEventListener("click", (ev) => {
    const d = ev.target.closest(".sm-del"); if (!d) return;
    const i = Number(d.closest(".sm-row").dataset.i);
    b.timeline.splice(i, 1);
    b.timeline.forEach((t) => { if (t.after === i) delete t.after; else if (t.after > i) t.after -= 1; });
    dirty(); redraw();
  });
  $(".sm-add", pane).addEventListener("click", () => {
    if (b.timeline.length >= 40) return toast("At most 40 movements on the timeline.");
    b.timeline.push({ element: ui.el || on[0], movement: "", from: 0, to: 3 }); dirty(); redraw();
  });
  wirePreviewBox($(".sm-pvw .tp-pv", pane), () => {   // the scene as it will move in a video
    const name = $("[name=name]", root).value || "Scene", u = "/draft-scene.svg";
    SVG_TEXT[u] = b.exportSvg(name); URL_MOVES[u] = b.sceneMoves();
    return [{ ...(tplOf("place-reveal")?.slots || soloSlots(blockOf("slow-zoom-in") || {})) }, {}, { place: u, chars: [], text: "", narration: "" }, 8];
  });
}
// A scene's movements as saved (2026-12-01): its other moves, each element's own (tagged with it) and its timeline (an
// "after" kept pointing at the same entry when one before it was taken out with its element)
function dcSceneMoves(b) {
  const on = new Set($$("[data-el]", b.svg).map((x) => x.dataset.el).filter((e) => b.els[e]));
  const kept = b.timeline.map((t, i) => [t, i]).filter(([t]) => on.has(t.element) && t.movement), map = new Map(kept.map(([, i], k) => [i, k]));
  const tl = kept.map(([t]) => { const x = { element: t.element, movement: t.movement, from: Math.max(0, Number(t.from) || 0) };
    if (t.to != null && t.to > x.from) x.to = t.to;
    if (t.after != null && map.has(t.after) && map.get(t.after) < kept.findIndex(([y]) => y === t)) x.after = map.get(t.after);
    return x; });
  return { custom: [...b.ownCustom, ...[...on].flatMap((e) => (b.elMoves[e]?.custom || []).map((c) => ({ ...c, element: e }))), ...tl] };
}
// Add to my images: the drawing as SVG code (rigged when it has moving parts), its description and movements
async function dcSave(b, fd) {
  const { mode, root, exportSvg } = b;
  const name = String(fd.get("name") || "").trim();
  if (!name) { toast("Give it a name first (Details, at the bottom)."); $(".dt-name", root).focus(); return false; }
  if (!$$("[data-shape]", root).length) { toast("Draw something first."); return false; }
  if (b.variant) {   // (2026-12-03) a variant: a new one, or its drawing changed (and its name)
    const v = b.variant, body = { svg: exportSvg(name), ...(v.id && name !== v.name ? { name } : {}) };
    const d = await call("POST", v.id ? `images/${v.image}/variants/${v.id}` : `images/${v.image}/variants`, v.id ? body : { ...body, name }).catch(() => null);
    if (!d) return false;
    MV.id = ""; await refresh(true);
    toast((v.id ? `The variant “${name}” changed` : `“${v.of}” has a new variant: “${name}”`) + (d.warning ? `. ⚠ ${d.warning}` : ""));
    return;
  }
  if (b.edit) {   // a picture of yours: its drawing replaced (the one before is kept: Edit → Drawing desk → Undo), then its details and movements
    const id = b.edit.id, d0 = await call("POST", `images/${id}/svg`, { svg: exportSvg(name) }).catch(() => null);
    if (!d0) return false;
    const desc = String(fd.get("description") || "").trim(), mv = mode === "scene" ? b.sceneMoves() : MV.id === "draft-" + mode ? MV.st : null;
    // (code review 2026-12-02 #34) the drawing is saved; when its details or movements aren't, say so (the pop-up stays to try again)
    const kept = await call("POST", `images/${id}`, { name, tags: String(fd.get("tags") || ""), description: desc, ...(d0.rig && mv ? { moves: { ...(Object.keys(mv.moves || {}).length ? { moves: mv.moves } : {}), ...((mv.custom || []).length ? { custom: mv.custom } : {}) } } : {}) }).then(() => true).catch(() => false);
    if (!kept) { toast("The drawing is saved, but its name, details or movements weren't. Press Save changes again."); return false; }
    MV.id = ""; await refresh(true);
    toast(`“${name}” changed${d0.rig ? `: rigged (${rigSummary(d0.rig)})` : ""}. The drawing before is kept (Edit → Drawing desk → Undo).`);
    return;
  }
  const d = await call("POST", "images/code", { name, tags: String(fd.get("tags") || ""), svg: exportSvg(name) }).catch(() => null);
  if (!d) return false;
  const desc = String(fd.get("description") || "").trim(), mv = mode === "scene" ? b.sceneMoves() : MV.id === "draft-" + mode ? MV.st : null, tidyMv = mv ? { ...(Object.keys(mv.moves || {}).length ? { moves: mv.moves } : {}), ...((mv.custom || []).length ? { custom: mv.custom } : {}) } : {};
  const kept = !(desc || (d.rig && Object.keys(tidyMv).length)) || await call("POST", `images/${d.id}`, { ...(desc ? { description: desc } : {}), ...(d.rig && Object.keys(tidyMv).length ? { moves: tidyMv } : {}) }).then(() => true).catch(() => false);
  MV.id = "";
  if (!kept) return toast(`“${d.name}” is added, but its description or movements weren't saved: add them in Library → Images (✎ Edit).`);
  toast(d.rig ? `“${d.name}” added: rigged (${rigSummary(d.rig)})${Object.keys(tidyMv).length ? ", with its movements" : ""}` : `“${d.name}” added to SVG and code images`);
}

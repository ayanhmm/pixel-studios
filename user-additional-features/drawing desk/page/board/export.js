function dcExport(b) {
  const { mode, M, W, H, LAYERS, ASPECT_LAYER, root, L, keepPivot } = b;
  // the drawing as SVG code. A character: layers become its rig parts (ps-…), each turning where it joins the body.
  const inner = (k) => [...L(k).children].map((x) => { const c = x.cloneNode(true); c.classList.remove("dc-on"); c.removeAttribute("class"); [c, ...c.querySelectorAll("[data-shape]")].forEach((y) => { delete y.dataset.shape; delete y.dataset.ops; delete y.dataset.mainfill; delete y.dataset.mainstroke; });
    [c, ...c.querySelectorAll("[data-el]")].filter((y) => y.dataset?.el).forEach((y) => {   // a scene's moving element: its parts in a group of its own (ps-e1)
      const e = y.dataset.el; if ([...y.children].some((z) => z.id === `ps-${e}`)) return;
      const w = document.createElementNS("http://www.w3.org/2000/svg", "g"); w.id = `ps-${e}`; while (y.firstChild) w.appendChild(y.firstChild); y.appendChild(w); });
    // (2026-12-02 #28) written as XML: outerHTML writes a non-breaking space as &nbsp;, which an SVG file can't hold
    return new XMLSerializer().serializeToString(c).replace(/^(<[\w:-]+) xmlns="http:\/\/www\.w3\.org\/2000\/svg"/, "$1"); }).join("");
  // the drawing desk is measured even while another tab is open (a hidden board has no sizes)
  const exportSvg = (name) => {
    const desk = $('[data-dcp="desk"]', root);
    if (!desk?.hidden) return exportSvgNow(name);
    desk.hidden = false; desk.style.cssText = "position:absolute;left:-9999px;visibility:hidden";
    try { return exportSvgNow(name); } finally { desk.hidden = true; desk.style.cssText = ""; }
  };
  const exportSvgNow = (name) => {
    const head = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${W} ${H}" width="${W}" height="${H}"><title>${esc(name || M.title)}</title>`;
    const box = (k) => { try { const b = L(k).getBBox(); return b.width || b.height ? b : null; } catch { return null; } };
    // a picture being changed: a part keeps its own pivot while it's where it was (moved or resized: worked out again)
    const keepPv = (k) => { const kp = keepPivot[k], bb = kp && box(k); return bb && Math.abs(bb.x - kp.box[0]) + Math.abs(bb.y - kp.box[1]) + Math.abs(bb.width - kp.box[2]) + Math.abs(bb.height - kp.box[3]) < 0.5 ? kp.pv : null; };
    const PIV = { top: (b) => [b.x + b.width / 2, b.y], bottom: (b) => [b.x + b.width / 2, b.y + b.height], centre: (b) => [b.x + b.width / 2, b.y + b.height / 2], left: (b) => [b.x, b.y + b.height / 2], right: (b) => [b.x + b.width, b.y + b.height / 2] };
    const aspG = (k) => { const a = ASPECT_LAYER[k], b = box(k); if (!a || !b) return inner(k); const pv = keepPv(k) || (PIV[a.pivot] || PIV.centre)(b), firstPos = !a.positions || k === `${a.id}-${a.positions[0].id}`;
      return `<g id="ps-${k}" data-pivot="${pv[0].toFixed(1)} ${pv[1].toFixed(1)}"${firstPos ? "" : ' style="opacity:0"'}>${inner(k)}</g>`; };
    if (mode !== "character") return head + LAYERS.map(([k]) => aspG(k)).join("") + "</svg>";
    const grp = (id, k, pivot) => { const b = box(k); if (!b) return ""; const pv = keepPv(k) || pivot(b); return `<g id="ps-${id}" data-pivot="${pv[0].toFixed(1)} ${pv[1].toFixed(1)}">${inner(k)}</g>`; };
    const limb = (b) => [b.x + b.width / 2, b.y + Math.min(8, b.height * 0.08)];
    const hb = box("head") || box("face") || box("eyes");
    const faceK = Object.keys(ASPECT_LAYER).filter((k) => DC_FACE.has(ASPECT_LAYER[k].id));   // its expressions (eyebrows, eyes, mouths): in the head
    const hpv = hb ? keepPv("head") || [hb.x + hb.width / 2, hb.y + hb.height] : null;
    // (2026-12-01) saved in the desk's layer order (Reorder layers): held items inside their arm and the face's parts
    // inside the head (they move with them), in their own order there. The default order saves as it always did.
    const order = LAYERS.map(([k]) => k), inHead = (k) => ["face", "eyes", "mouth-closed", "mouth-open"].includes(k) || faceK.includes(k);
    const nestIn = (k) => k === "held-l" ? "arm-l" : k === "held" ? "arm-r" : inHead(k) ? "head" : k;
    const headPart = (k) => k === "head" ? inner("head") : k === "face" ? inner("face") : k === "eyes" ? (L("eyes").childElementCount ? `<g id="ps-eyes">${inner("eyes")}</g>` : "")
      : k === "mouth-closed" ? (L("mouth-closed").childElementCount ? `<g id="ps-mouth-closed">${inner("mouth-closed")}</g>` : "")
      : k === "mouth-open" ? (L("mouth-open").childElementCount ? `<g id="ps-mouth-open" style="opacity:0">${inner("mouth-open")}</g>` : "") : aspG(k);
    const headG = hb ? `<g id="ps-head" data-pivot="${hpv[0].toFixed(1)} ${hpv[1].toFixed(1)}">${order.filter((k) => nestIn(k) === "head").map(headPart).join("")}</g>` : "";
    // the right arm, with what it holds inside it (ps-held turns with the arm, and can move on its own)
    const heldG = (h) => { const hb2 = box(h); if (!hb2) return ""; const pv = keepPv(h) || [hb2.x + hb2.width / 2, hb2.y + hb2.height / 2]; return `<g id="ps-${h}" data-pivot="${pv[0].toFixed(1)} ${pv[1].toFixed(1)}">${inner(h)}</g>`; };
    const armWith = (a, h) => { const b2 = box(a); if (!b2) return heldG(h); const pv = keepPv(a) || limb(b2); return `<g id="ps-${a}" data-pivot="${pv[0].toFixed(1)} ${pv[1].toFixed(1)}">${inner(a)}${heldG(h)}</g>`; };
    const unit = (k) => k === "leg-l" || k === "leg-r" ? grp(k, k, limb) : k === "arm-l" ? armWith("arm-l", "held-l") : k === "arm-r" ? armWith("arm-r", "held") : k === "head" ? headG : ASPECT_LAYER[k] ? aspG(k) : inner(k);
    return `${head}${order.filter((k) => nestIn(k) === k).map(unit).join("")}</svg>`;
  };
  b.exportSvg = exportSvg;
}
function dcWireTabs(b) {
  const { mode, M, ASPECT_LAYER, root, svg, L, exportSvg } = b;
  // the tabs: Drawing desk, Movements (what the parts drawn so far can do), Details
  const partsNow = () => {
    const out = [];
    if (mode === "character") { if (["head", "face", "eyes"].some((k) => L(k)?.childElementCount)) out.push("head"); ["eyes", "mouth-closed", "mouth-open", "arm-l", "arm-r", "leg-l", "leg-r"].forEach((k) => { if (L(k)?.childElementCount) out.push(k); }); }
    Object.keys(ASPECT_LAYER).forEach((k) => { if (L(k)?.childElementCount) out.push(k); });
    return out;
  };
  const showTab = wireTabBar(root, "dct", (k) => {
    if (k === "moves" && mode === "scene") sceneMovesPane(b);
    else if (k === "moves") {
      const pane = $('[data-dcp="moves"]', root), name = $("[name=name]", root).value || M.title, parts = partsNow();
      if (!parts.length) { pane.innerHTML = `<div class="muted" style="padding:12px">Draw on a moving layer first (🦴 in the Drawing desk's layers: head, eyes, mouth, arms, legs, or a movable part you add), then choose what it does here.</div>`; return; }
      const x = { id: "draft-" + mode, name, rig: parts, tags: String(root.querySelector('[name="tags"]')?.value || "").split(",").map((t) => t.trim()).filter(Boolean), moves: MV.id === "draft-" + mode ? MV.st : {} };
      pane.innerHTML = movesPanel(x, true);
      wireMovesPanel(pane, x, { embedded: true, parts: () => parts, pic: () => ({ svg: exportSvg(name) }) });
    }
    if (k === "details") { const ps = partsNow(); $(".dc-parts-sum", root).textContent = ps.length ? `It moves: ${ps.join(", ")}.` : mode === "scene" ? "" : "No moving parts drawn yet."; pv?.refresh(); objPv(); }
    if (k !== "moves") $('[data-dcp="moves"] .tp-stage', root)?._stop?.();
  }, { panes: [".dc-pane", "data-dcp"] });
  // preview: a character waving and talking; a scene as a place being revealed; an object on its own
  const dataUrl = () => "data:image/svg+xml;charset=utf-8," + encodeURIComponent(exportSvg($("[name=name]", root).value));
  const pv = mode === "object" ? null : wirePreviewBox($(".tp-pv", root), () => mode === "character"
    ? [{ ...soloSlots(blockOf("wave-hello")), layout: "one-centre" }, {}, { place: SAMPLE.place, chars: [{ svg: exportSvg($("[name=name]", root).value), url: "" }], text: $("[name=name]", root).value || "Hello!", narration: "Hello! I was drawn from scratch, and I can talk, blink and wave." }, 5]
    : [{ ...(tplOf("place-reveal")?.slots || soloSlots(blockOf("slow-zoom-in") || {})) }, {}, { place: dataUrl(), chars: [], text: $("[name=name]", root).value || "", narration: "" }, 5]);
  const objPv = () => { const b = $(".dc-objpv", root); if (b) b.innerHTML = $$("[data-shape]", svg).length ? `<img alt="" src="${dataUrl()}">` : `<span class="muted">Your object shows here.</span>`; };
  Object.assign(b, { showTab, pv, objPv });
}
// ＋: what to make (2026-12-01): build from a skeleton (a simple or a jointed character), draw from scratch (a character,
// a scene or an object), or paste SVG code. The first two open their own choices in the same pop-up (← Back).
const NSV = {
  skeleton: ["🦴", "Build from skeleton", "Pick skin, hair, clothes and what it holds on a ready body. It comes out rigged: it talks, blinks, waves and walks in scenes.", [
    ["simple", "🧍", "Build a simple character", "Quick: arms and legs move as one piece each (they swing from the shoulder and hip)."],
    ["jointed", "🤺", "Build a jointed character (elbows & knees)", "Arms bend at the elbow and legs at the knee, for walks with real steps, sword strikes and fights (keys movements, ⚡ Actions)."],
    ["scenebuild", "🏞", "Build a scene", "A sky and the ground, then items you add and drag into place: clouds, the sun, hills, houses, trees, or your own pictures. Rigged ones (birds, a city with window lights) bring their movements, set up per element and on a scene timeline."]]],
  scratch: ["✏️", "Draw from scratch", "On the drawing desk: ready-made pieces and your own shapes, each on its own layer.", [
    ["draw", "🧑‍🎨", "Draw a character", "Faces, hair, eyes, mouths, bodies, arms, legs and a held item, each on its own layer. The layers become the rig, so it moves too."],
    ["scene", "🏞", "Draw a scene", "A 9:16 place: skies, sun and moon, mountains, houses, trees, ground and water, in layers from the back to the front."],
    ["object", "🎁", "Draw an object", "A thing for scenes: shapes (star, heart, arrow, speech bubble) and things (ball, book, gift, cup, apple, flower, key…)."]]],
  movement: ["🎞", "Make an SVG movement", "How a drawn character moves: a walk, a wave, a sword cut. From a skeleton with sliders, from ready poses, or from a movement file.", [
    ["mv-skeleton", "🦴", "Build from skeleton", "Pick the parts that move and set their start, middle and end positions with sliders, the length, and whether it loops."],
    ["mv-poses", "🧍", "From poses", "Put two or more ready poses (or your own) in order: the movement goes from one pose to the next, evenly spread over its length."],
    ["mv-import", "⬆", "Import a movement file", "A movement saved as a .json file: its name, what it's for, and its steps. Checked by the studio before it's saved."]]],
  code: ["&lt;/&gt;", "Paste SVG code","A drawing from a design app, an AI agent, or written by hand: a place, a thing, a logo, or your own rigged character.", null],
};

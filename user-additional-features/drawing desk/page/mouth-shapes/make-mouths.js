// Mouth shapes on the drawing board (2026-12-16, owner): "Make all mouth shapes from this mouth" builds the nine lip-sync
// layers (ps-mouth-a … ps-mouth-h and ps-mouth-x) from the character's own mouth, and a small row shows them to check and
// click. The drawing itself is in mouth-geometry.js (DC_MOUTH); this part only measures the board, puts the layers in and
// keeps the row. Nothing leaves the page: no model, no network.
const DC_MOUTH_SRC = { closed: "mouth-closed", open: "mouth-open" };   // the character's own mouth layers
const DC_MOUTH_SHAPE = "path,ellipse,circle,rect,polygon,polyline,line";
function dcMouths(b) {
  const { mode, LAYERS, root, svg, L, st, setOps, pushUndo, select, showMouth, refresh } = b;
  const box = $(".dc-mouths", root);
  if (mode !== "character" || !box) return;
  const letterKeys = DC_MOUTH.LETTERS.map((k) => `mouth-${k}`), isLetter = (k) => letterKeys.includes(k);
  const has = (k) => !!L(k)?.childElementCount;
  // the board's units: a layer's box as drawn, with its shapes' moves and resizes (a line's width isn't part of it)
  const measure = (role, k) => {
    const g = L(k), unit = svg.getScreenCTM().a, bb = g.getBBox();
    const paints = [...g.querySelectorAll(DC_MOUTH_SHAPE)].map((e) => { const cs = getComputedStyle(e), sc = (e.getScreenCTM()?.a || unit) / unit, r = e.getBBox();
      return { fill: cs.fill, stroke: cs.stroke, strokeWidth: (parseFloat(cs.strokeWidth) || 0) * sc, area: r.width * r.height * sc * sc }; });
    return { role, box: { x: bb.x, y: bb.y, w: bb.width, h: bb.height }, paints };
  };
  // the mouth to work from: the one layer the user picked, or the character's own closed and open mouths
  const sources = (pick) => pick ? [measure(pick === DC_MOUTH_SRC.closed ? "closed" : pick === DC_MOUTH_SRC.open ? "open" : "other", pick)]
    : Object.entries(DC_MOUTH_SRC).filter(([, k]) => has(k)).map(([role, k]) => measure(role, k));
  const srcSel = $(".dc-mouth-src", box), row = $(".dc-mouth-row", box);
  const fillSources = () => {
    const keep = srcSel.value;
    srcSel.innerHTML = `<option value="">The character's mouth (closed and open)</option>` + LAYERS.filter(([k]) => has(k) && !isLetter(k)).map(([k, l]) => `<option value="${esc(k)}">${esc(l)}</option>`).join("");
    srcSel.value = [...srcSel.options].some((o) => o.value === keep) ? keep : "";
  };
  // the nine as they are on the board now: a small picture each, to check and click
  let frame = DC_MOUTH.frame(DC_MOUTH.DEFAULT);
  const drawRow = () => {
    const got = letterKeys.filter(has);
    row.hidden = !got.length;
    if (!got.length) { row.innerHTML = ""; return; }
    const bb = got.map((k) => { try { return L(k).getBBox(); } catch { return null; } }).filter((x) => x && (x.width || x.height));
    if (bb.length) { const x0 = Math.min(...bb.map((x) => x.x)), x1 = Math.max(...bb.map((x) => x.x + x.width)), y0 = Math.min(...bb.map((x) => x.y)), y1 = Math.max(...bb.map((x) => x.y + x.height));
      frame = DC_MOUTH.frame({ cx: (x0 + x1) / 2, cy: (y0 + y1) / 2, w: Math.max(8, x1 - x0) / 1.05 }); }
    row.innerHTML = DC_MOUTH.LETTERS.map((k) => `<button type="button" class="dc-mpv" data-k="mouth-${k}" aria-label="${esc(DC_MOUTH.NAMES[k][0])}: edit it" data-tip="${esc(DC_MOUTH.NAMES[k][0])} (${esc(DC_MOUTH.NAMES[k][1])}): click to edit it"
      ${has(`mouth-${k}`) ? "" : "disabled"}><svg viewBox="${frame}" xmlns="http://www.w3.org/2000/svg">${has(`mouth-${k}`) ? L(`mouth-${k}`).innerHTML : ""}</svg><span>${k.toUpperCase()}</span></button>`).join("");
  };
  const add = (layer, markup) => { const g = document.createElementNS("http://www.w3.org/2000/svg", "g"); g.innerHTML = markup; g.dataset.shape = "1"; setOps(g, []); L(layer).appendChild(g); return g; };
  // no mouth drawn: start from a ready-made one (a smile and an open mouth), as one undo step with what follows
  const starter = () => {
    const take = (cat, name) => (b.PRE.find(([c]) => c === cat)?.[1] || []).find(([n]) => n === name)?.[1]?.[0];
    const closed = take("Mouths (closed)", "Smile"), open = take("Mouths (open, talking)", "Open");
    if (!closed || !open) return false;
    [closed, open].forEach(([layer, markup]) => { if (b.ensureLayer(layer) || LAYERS.some(([k]) => k === layer)) add(layer, markup); });
    return true;
  };
  const make = () => {
    const pick = srcSel.value;
    let src = sources(pick);
    const pos = (S.aspects || []).find((x) => x.id === "mouth")?.positions || [];
    if (!DC_MOUTH.LETTERS.every((k) => pos.some((x) => x.id === k))) return toast("This studio's Mouth part doesn't have the lip-sync positions (Catalog → Templates → Movable aspects), so the shapes can't be made.");
    const made = letterKeys.filter(has);
    if (made.length && !confirm(`This drawing already has ${made.length === 9 ? "the nine mouth shapes" : `${made.length} of the nine mouth shapes`}. Make them again from this mouth and replace them? (Your original mouth stays; ↶ undoes it.)`)) return;
    let started = false;
    if (!src.length) {
      if (pick || !confirm("This drawing has no mouth yet. Start from a ready-made mouth (a smile and an open mouth) and make the nine from it?")) return pick ? toast("That layer has nothing drawn on it.") : undefined;
      started = true;
    }
    pushUndo();
    letterKeys.forEach((k) => { b.ensureLayer(k); L(k).innerHTML = ""; });
    if (started) { if (!starter()) { b.undo(); return toast("The ready-made mouths couldn't be found (Ready-made shapes → Mouths)."); } src = sources(""); }
    const desc = DC_MOUTH.describe(src);
    if (!desc) { b.undo(); return toast("Couldn't find the mouth's size: draw it on the layer first."); }
    const rest = src.some((s) => s.role === "closed") && has(DC_MOUTH_SRC.closed);
    DC_MOUTH.shapes(desc).forEach((s) => {
      if (s.layer === "mouth-x" && rest) [...L(DC_MOUTH_SRC.closed).children].forEach((n) => { const c = n.cloneNode(true); c.classList.remove("dc-on"); L("mouth-x").appendChild(c); });   // at rest: the mouth as it is
      else add(s.layer, s.svg);
    });
    st.tool = "select"; $$(".dc-tool", root).forEach((x) => x.setAttribute("aria-pressed", String(x.dataset.tool === "select")));
    b.setLayer("mouth-x"); select(null); showMouth(); refresh(); fillSources(); drawRow();
    box.open = true;
    toast(`The nine mouth shapes are made from ${started ? "a ready-made mouth" : "this mouth"} (layers Mouth, lip sync A to X). Click one in the row to change it; ↶ takes them back.`);
  };
  $(".dc-mouth-make", box).addEventListener("click", make);
  srcSel.addEventListener("pointerdown", fillSources);
  srcSel.addEventListener("focus", fillSources);
  box.addEventListener("toggle", () => { if (box.open) { fillSources(); drawRow(); } });
  row.addEventListener("click", (e) => {   // a shape in the row: its layer, its drawing picked, to change by hand
    const k = e.target.closest("[data-k]")?.dataset.k; if (!k || !has(k)) return;
    st.tool = "select"; $$(".dc-tool", root).forEach((x) => x.setAttribute("aria-pressed", String(x.dataset.tool === "select")));
    b.setLayer(k); showMouth(); select(L(k).firstElementChild); drawRow();
  });
  // undo, redo and edits change what the row shows
  root.addEventListener("click", () => { if (box.open) setTimeout(drawRow, 0); }, { signal: b.gone.signal });
  root.addEventListener("keyup", () => { if (box.open) drawRow(); }, { signal: b.gone.signal });
  fillSources(); drawRow();
}

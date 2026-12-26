// The tools: drawing and moving shapes on the board, the keys, colours and line width, and the selected shape's buttons
function dcWireTools(b) {
  const { LAYERS, st, root, svg, L, ops, setOps, centre, pushUndo, histBtns, select, pt, style, refresh, undo, redo } = b;
  let drag = null;
  svg.addEventListener("pointerdown", (e) => {
    svg.focus({ preventScroll: true });   // so ⌘Z, ⌘⇧Z, Delete and the arrow keys reach the board
    // (2026-12-01) fill, like Paint's: the one piece clicked takes the fill colour (Shift: the line colour), only on the
    // layer you're on
    if (st.tool === "fill") {
      const lay = L(st.layer), piece = e.target;
      if (!piece || piece === svg || !piece.closest("[data-shape]")) return;
      if (!lay.contains(piece)) { toast(`That's on another layer: pick it in Layer you draw on to fill it`); return; }
      const line = e.shiftKey || piece.getAttribute("fill") === "none";   // a line has no inside: its colour is its line
      pushUndo();
      if (line) piece.setAttribute("stroke", st.stroke); else piece.setAttribute("fill", st.fill);
      refresh(); e.preventDefault(); return;
    }
    const p = pt(e), target = e.target.closest("[data-shape]");
    const top = target && target.parentNode.closest?.("[data-shape]") ? target.parentNode.closest("[data-shape]") : target;   // a ready-made shape moves as one
    if (st.tool === "select") {
      if (!top) return select(null);
      select(top); pushUndo();
      const o = ops(top); if (o[0]?.[0] !== "t") o.unshift(["t", 0, 0]);
      drag = { mode: "move", el: top, x: p.x, y: p.y, o, tx: o[0][1], ty: o[0][2] };
    } else {
      pushUndo();
      const el = document.createElementNS("http://www.w3.org/2000/svg", st.tool === "ellipse" ? "ellipse" : st.tool === "pen" || st.tool === "line" ? "path" : "rect");
      style(el, !["pen", "line"].includes(st.tool));
      if (st.tool === "round") el.setAttribute("rx", "8");
      L(st.layer).appendChild(el);
      drag = { mode: st.tool, el, x: p.x, y: p.y, pts: [p] };
    }
    try { svg.setPointerCapture(e.pointerId); } catch { /* a synthetic pointer */ }
    e.preventDefault();
  });
  svg.addEventListener("pointermove", (e) => {
    if (!drag) return;
    const p = pt(e), { el } = drag, x0 = Math.min(drag.x, p.x), y0 = Math.min(drag.y, p.y), w = Math.abs(p.x - drag.x), h = Math.abs(p.y - drag.y);
    if (drag.mode === "move") { drag.o[0] = ["t", Math.round((drag.tx + p.x - drag.x) * 10) / 10, Math.round((drag.ty + p.y - drag.y) * 10) / 10]; setOps(el, drag.o); }
    else if (drag.mode === "ellipse") { el.setAttribute("cx", (drag.x + p.x) / 2); el.setAttribute("cy", (drag.y + p.y) / 2); el.setAttribute("rx", w / 2); el.setAttribute("ry", h / 2); }
    else if (drag.mode === "rect" || drag.mode === "round") { el.setAttribute("x", x0); el.setAttribute("y", y0); el.setAttribute("width", w); el.setAttribute("height", h); if (drag.mode === "round") el.setAttribute("rx", Math.min(w, h) / 2.5); }
    else if (drag.mode === "line") el.setAttribute("d", `M${drag.x} ${drag.y} L${p.x} ${p.y}`);
    else if (drag.mode === "pen") {   // smoothed through the midpoints of the points drawn
      drag.pts.push(p);
      const ps = drag.pts; let d = `M${ps[0].x} ${ps[0].y}`;
      for (let i = 1; i < ps.length - 1; i++) d += ` Q${ps[i].x} ${ps[i].y} ${((ps[i].x + ps[i + 1].x) / 2).toFixed(1)} ${((ps[i].y + ps[i + 1].y) / 2).toFixed(1)}`;
      el.setAttribute("d", d + (ps.length > 1 ? ` L${ps.at(-1).x} ${ps.at(-1).y}` : ""));
    }
  });
  svg.addEventListener("pointerup", () => {
    if (!drag) return;
    const { el, mode: dm } = drag; drag = null;
    if (dm !== "move") {
      const b = el.getBBox();
      if (b.width < 1.5 && b.height < 1.5) { el.remove(); st.undo.pop(); histBtns(); }   // a click, not a shape
      else { setOps(el, []); select(null); }   // not kept selected: a colour picked next is for the next shape
    }
    refresh();
  });
  root.addEventListener("keydown", (e) => {
    if (e.target.matches("input, textarea")) return;
    if ((e.metaKey || e.ctrlKey) && (e.key === "y" || (e.key.toLowerCase() === "z" && e.shiftKey))) { e.preventDefault(); redo(); return; }
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "z") { e.preventDefault(); undo(); return; }
    if (!st.sel) return;
    if (e.key === "Delete" || e.key === "Backspace") { e.preventDefault(); pushUndo(); st.sel.remove(); select(null); refresh(); }
    const nudge = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[e.key];
    if (nudge) { e.preventDefault(); pushUndo(); const o = ops(st.sel); if (o[0]?.[0] !== "t") o.unshift(["t", 0, 0]); const k = e.shiftKey ? 5 : 1; o[0] = ["t", o[0][1] + nudge[0] * k, o[0][2] + nudge[1] * k]; setOps(st.sel, o); refresh(); }
  }, { signal: b.gone.signal });
  $$(".dc-tool", root).forEach((b) => b.onclick = () => {   // a drawing tool lets go of the selection, so new colours are for new shapes
    st.tool = b.dataset.tool; $$(".dc-tool", root).forEach((x) => x.setAttribute("aria-pressed", String(x === b)));
    svg.style.cursor = st.tool === "select" ? "default" : st.tool === "fill" ? "cell" : "crosshair";
    if (st.tool !== "select") select(null);
  });
}
// The selected shape: its colours and line width, bigger, smaller, flipped, duplicated, mirrored, to the front or
// removed; the guide, and clearing the board
function dcWireSelection(b) {
  const { LAYERS, st, root, svg, L, ops, setOps, centre, pushUndo, select, refresh, undo, redo } = b;
  const recolour = (el, attr, value) => {   // a drawn shape, or the main colour of a ready-made one (the colour most of it uses)
    if (el.tagName !== "g") { if (el.getAttribute(attr) && el.getAttribute(attr) !== "none") el.setAttribute(attr, value); return; }
    const all = [...el.querySelectorAll(`[${attr}]`)].filter((x) => !/^(none|url)/.test(x.getAttribute(attr)));
    if (!all.length) return;
    const tally = {}; all.forEach((x) => { const c = x.getAttribute(attr); tally[c] = (tally[c] || 0) + 1; });
    const main = el.dataset[`main${attr}`] || Object.entries(tally).sort((a, b) => b[1] - a[1])[0][0];
    all.filter((x) => x.getAttribute(attr) === main).forEach((x) => x.setAttribute(attr, value));
    el.dataset[`main${attr}`] = value;
  };
  $(".dc-fill", root).oninput = (e) => { st.fill = e.target.value; if (st.sel) { recolour(st.sel, "fill", st.fill); refresh(); } };
  $(".dc-stroke", root).oninput = (e) => { st.stroke = e.target.value; if (st.sel) { recolour(st.sel, "stroke", st.stroke); refresh(); } };
  $(".dc-sw", root).oninput = (e) => { st.sw = Number(e.target.value) || 0; if (st.sel && st.sel.tagName !== "g") { if (st.sw > 0) { st.sel.setAttribute("stroke", st.stroke); st.sel.setAttribute("stroke-width", String(st.sw)); } else if (st.sel.getAttribute("fill") !== "none") st.sel.removeAttribute("stroke"); refresh(); } };
  const around = (k) => { if (!st.sel) return; pushUndo(); const [cx, cy] = centre(st.sel); const o = ops(st.sel); o.unshift(k === "f" ? ["f", cx] : ["s", k, cx, cy]); setOps(st.sel, o); refresh(); };
  $(".dc-bigger", root).onclick = () => around(1.12);
  $(".dc-smaller", root).onclick = () => around(1 / 1.12);
  $(".dc-flip", root).onclick = () => around("f");
  $(".dc-undo", root).onclick = undo;
  $(".dc-redo", root).onclick = redo;
  $(".dc-del", root).onclick = () => { if (!st.sel) return; pushUndo(); st.sel.remove(); select(null); refresh(); };
  $(".dc-front", root).onclick = () => { if (!st.sel) return; pushUndo(); st.sel.parentNode.appendChild(st.sel); refresh(); };
  $(".dc-fwd", root).onclick = () => { const n = st.sel?.nextElementSibling; if (!n) return toast("Already in front in its layer"); pushUndo(); n.after(st.sel); refresh(); };   // one step (2026-12-01)
  $(".dc-back", root).onclick = () => { const p = st.sel?.previousElementSibling; if (!p) return toast("Already at the back of its layer"); pushUndo(); p.before(st.sel); refresh(); };
  $(".dc-dup", root).onclick = () => { if (!st.sel) return; pushUndo(); const c = st.sel.cloneNode(true); const o = ops(c); o.unshift(["t", 6, 6]); setOps(c, o);
    const eln = c.matches("[data-el]") ? c : c.querySelector("[data-el]");   // a moving element: a new one, with its own name and movements
    if (eln && b.els[eln.dataset.el]) { const e0 = eln.dataset.el, e = b.newEl();
      c.querySelectorAll("[id]").forEach((x) => { if (x.id === `ps-${e0}`) x.id = `ps-${e}`; else if (x.id.startsWith(`ps-${e0}-`)) x.id = `ps-${e}-${x.id.slice(e0.length + 4)}`; });
      eln.dataset.el = e; b.els[e] = { ...b.els[e0] }; b.elMoves[e] = structuredClone(b.elMoves[e0] || { moves: {}, custom: [] }); }
    st.sel.after(c); select(c); refresh(); };
  $(".dc-mirror", root)?.addEventListener("click", () => {   // a copy flipped across the middle, on the other side's layer (left arm ↔ right arm)
    if (!st.sel) return; pushUndo();
    const c = st.sel.cloneNode(true), from = st.sel.parentNode.dataset.layer, o = ops(c);
    c.classList.remove("dc-on"); o.unshift(["m"]); setOps(c, o);
    L(DC_MIRROR[from] || from).appendChild(c); select(c); refresh();
  });
  $(".dc-guide-on", root).onchange = (e) => { $(".dc-guide", svg).style.display = e.target.checked ? "" : "none"; };
  $(".dc-clear", root).onclick = () => { if (!$$("[data-shape]", svg).length || !confirm("Clear the whole drawing?")) return; pushUndo(); LAYERS.forEach(([k]) => { L(k).innerHTML = ""; }); select(null); refresh(); };
}
// The layers: the one drawn on, ＋ A movable part, and starting from a built character (its shapes on the rig's layers)
function dcWireLayers(b) {
  const { mode, LAYERS, KIND_TAG, ASPECT_LAYER, st, root, svg, L, setOps, pushUndo, counts, setLayer, showMouth, select, refresh } = b;
  $(".dc-layers", root).addEventListener("change", (e) => b.setLayer(e.target.value));
  // Only this layer: the others dimmed and out of reach
  b.soloNow = () => { const on = !!$(".dc-solo", root)?.checked, oth = $(".dc-others", root)?.value || "show";
    svg.classList.toggle("dc-solo-on", on); svg.classList.toggle("dc-oth-dim", oth === "dim"); svg.classList.toggle("dc-oth-hide", oth === "hide");
    LAYERS.forEach(([k]) => L(k)?.classList.toggle("dc-cur", k === st.layer)); };
  $(".dc-others", root).addEventListener("change", () => b.soloNow());
  $(".dc-solo", root).addEventListener("change", () => { if (st.sel && $(".dc-solo", root).checked && st.sel.closest("g[data-layer]")?.dataset.layer !== st.layer) select(null); b.soloNow(); });
  // Reorder layers: drag a name; the top of the list is the front. A character's body keeps the rig's order (its added
  // movable parts can move among themselves).
  const movable = () => true;   // (2026-12-01) every layer, a character's too (owner: a fixed body order gets in the way of drawing animals)
  b.drawOrder = () => { const box = $(".dc-order-list", root); if (!box || box.dataset.dragging) return;
    box.innerHTML = [...LAYERS].reverse().map(([k, l]) => `<div class="dc-ord ${movable(k) ? "" : "fixed"}" data-k="${esc(k)}" ${movable(k) ? 'draggable="true"' : ""}><span class="dc-grip">${movable(k) ? "⠿" : "·"}</span>${esc(l)}<span class="muted" style="margin-left:auto;font-size:var(--size-tiny)">${L(k)?.childElementCount || 0}</span></div>`).join("")
      + `<div class="muted" style="font-size:var(--size-tiny);margin-top:2px">↑ front · back ↓</div>`; };
  const orderBox = $(".dc-order-list", root);
  let dragK = "";
  orderBox.addEventListener("dragstart", (e) => { const r = e.target.closest(".dc-ord[draggable]"); if (!r) return; dragK = r.dataset.k; r.classList.add("dragging"); e.dataTransfer.effectAllowed = "move"; e.dataTransfer.setData("text/plain", dragK); });
  orderBox.addEventListener("dragover", (e) => { const r = e.target.closest(".dc-ord"); if (!dragK || !r || !movable(r.dataset.k)) return; e.preventDefault(); $$(".dc-ord", orderBox).forEach((x) => x.classList.toggle("over", x === r)); });
  orderBox.addEventListener("dragend", () => { dragK = ""; $$(".dc-ord", orderBox).forEach((x) => x.classList.remove("over", "dragging")); });
  orderBox.addEventListener("drop", (e) => {
    const r = e.target.closest(".dc-ord"); e.preventDefault();
    if (!dragK || !r || r.dataset.k === dragK || !movable(r.dataset.k)) return;
    b.moveLayer(dragK, r.dataset.k); dragK = "";
  });
  // the layer k put where `to` is in the list (above it when moved up, below when moved down), on the board too
  b.moveLayer = (k, to) => {
    const i = LAYERS.findIndex(([x]) => x === k), j = LAYERS.findIndex(([x]) => x === to);
    if (i < 0 || j < 0 || i === j) return;
    const [ly] = LAYERS.splice(i, 1); LAYERS.splice(j, 0, ly);
    const g = L(k), nb = L(LAYERS[j + 1]?.[0]);
    if (nb) svg.insertBefore(g, nb); else svg.appendChild(g);
    MODAL.dirty = true; counts(); refresh();
  };
  // ＋ A movable part: from Catalog → Templates → Movable aspects, only ones for this kind of drawing; a part with positions gets a layer each
  $(".dc-addpart", root).onclick = () => {
    const have = new Set(LAYERS.map(([k]) => k)), list = (S.aspects || []).filter((a) => moveType(a) === "rigged-2d" && (a.tags || []).includes(KIND_TAG) && !(a.positions ? a.positions.map((p) => `${a.id}-${p.id}`) : [a.id]).every((k) => have.has(k)));
    const box = document.createElement("div");
    box.className = "dc-partpick";
    box.innerHTML = (list.length > 3 ? `<input type="search" class="dc-part-q" placeholder="Search ${list.length} parts…" aria-label="Search parts">` : "") + (list.length ? list.map((a) => `<button type="button" class="mv-card" data-asp="${esc(a.id)}" data-text="${esc([a.id, a.name, a.description, ...(a.tags || [])].join(" ").toLowerCase())}"><b>${esc(a.name)}</b><span class="muted">${esc(a.description || "")}</span><code class="muted" style="font-size:var(--size-tiny)">ps-${esc(a.id)}${a.positions ? `-{${a.positions.map((p) => esc(p.id)).join(",")}}` : ""}</code></button>`).join("")
      : `<div class="muted" style="font-size:var(--size-small)">Every movable part for a ${esc(KIND_TAG)} is already here. Add new kinds in Catalog → Templates → Movable aspects.</div>`);
    $(".dc-partpick", root)?.remove();
    $(".dc-addpart", root).parentElement.after(box);
    $(".dc-part-q", box)?.addEventListener("input", (e) => filterShown(e.target.value, $$("[data-asp]", box)));
    setTimeout(() => $(".dc-part-q", box)?.focus(), 0);
    box.addEventListener("click", (e) => {
      const b = e.target.closest("[data-asp]"); if (!b) return;
      const a = (S.aspects || []).find((x) => x.id === b.dataset.asp), first = addAspect(a);
      if (first) setLayer(first);
      box.remove(); counts(); showMouth(); toast(`“${a.name}” added as a layer: draw it there`);
    });
  };
  // a movable part's layers (one per position); a face's (eyes, eyebrows, mouth) go in the head, on top; the eyes' rest
  // is the Eyes layer itself. Returns its first layer.
  function addAspect(a) {
    if (!a) return null;
    const face = mode === "character" && DC_FACE.has(a.id), behind = mode === "character" && !face ? $('g[data-layer="body"]', svg) : null, have = new Set(LAYERS.map(([k]) => k));
    const add = (a.positions ? a.positions.map((p) => [`${a.id}-${p.id}`, `${a.name}, ${p.name.toLowerCase()}`, `${a.id}-${p.id}`]) : [[a.id, a.name, a.id]]).filter((ly, n) => !(n === 0 && a.positions && have.has(a.id)));
    add.forEach((ly) => {
      if (have.has(ly[0])) return;
      ASPECT_LAYER[ly[0]] = a;
      const at = behind ? LAYERS.findIndex(([k]) => k === "body") : LAYERS.length;
      LAYERS.splice(at, 0, ly);
      const g = document.createElementNS("http://www.w3.org/2000/svg", "g"); g.dataset.layer = ly[0];
      if (behind) svg.insertBefore(g, behind); else svg.appendChild(g);
      counts();
    });
    return add[0]?.[0] || null;
  }
  // the layer for k, added (as its movable part) when it isn't there yet: an expression set fills a face's positions
  b.ensureLayer = (k) => { if (LAYERS.some(([x]) => x === k)) return true; const a = (S.aspects || []).find((x) => k === x.id || (x.positions || []).some((p) => k === `${x.id}-${p.id}`)); if (!a) return false; addAspect(a); counts(); return LAYERS.some(([x]) => x === k); };
  $(".dc-start", root)?.addEventListener("click", () => {   // a built character's shapes, sorted onto the layers
    if ($$("[data-shape]", svg).length && !confirm("Replace the drawing with a built character?")) return;
    pushUndo();
    const doc = new DOMParser().parseFromString(characterSvg({}), "image/svg+xml");
    LAYERS.forEach(([k]) => { L(k).innerHTML = ""; });
    const put = (k, el) => { const c = document.importNode(el, true); c.removeAttribute("id"); c.dataset.shape = "1"; if (c.getAttribute("style")) c.removeAttribute("style"); setOps(c, []); L(k).appendChild(c); };
    let legsSeen = false;
    [...doc.documentElement.children].forEach((el) => {
      const id = el.id || "";
      if (el.nodeName === "title") return;
      if (id.startsWith("ps-leg-") || id.startsWith("ps-arm-")) { legsSeen = true; [...el.children].forEach((x) => put(id.slice(3), x)); return; }
      if (id === "ps-head") {
        [...el.children].forEach((x) => { const xid = x.id || "";
          if (xid === "ps-eyes") [...x.children].forEach((y) => put("eyes", y));
          else if (xid === "ps-mouth-open") [...x.children].forEach((y) => put("mouth-open", y));
          else if (xid === "ps-mouth-closed") put("mouth-closed", x);
          else if (/^ps-(eyes|brows|mouth)-[a-z0-9]+$/.test(xid) && b.ensureLayer(xid.slice(3))) [...x.children].forEach((y) => put(xid.slice(3), y));   // its expressions
          else put(x.matches("path[stroke]") && !x.getAttribute("fill")?.startsWith("#") ? "face" : "head", x); });
        return;
      }
      put(legsSeen ? "body" : "hair-back", el);
    });
    select(null); showMouth(); refresh();
  });
}

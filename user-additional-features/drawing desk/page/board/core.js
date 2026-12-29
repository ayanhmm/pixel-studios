// What the other parts share: a shape's moves, selection, history (undo and redo), layer counts, the mouth layers
function dcCore(b) {
  const { mode, W, LAYERS, st, root, svg, L } = b;
  // every shape keeps its moves as a list (outermost first, in page units): [t,x,y] move, [s,f,cx,cy] resize, [f,cx] flip, [m] mirror
  const ops = (el) => { try { return JSON.parse(el.dataset.ops || "[]"); } catch { return []; } };
  const setOps = (el, o) => { el.dataset.ops = JSON.stringify(o); el.setAttribute("transform", o.map((x) => x[0] === "t" ? `translate(${x[1]} ${x[2]})` : x[0] === "s" ? `translate(${x[2]} ${x[3]}) scale(${x[1]}) translate(${-x[2]} ${-x[3]})` : x[0] === "f" ? `translate(${2 * x[1]} 0) scale(-1 1)` : `translate(${W} 0) scale(-1 1)`).join(" ")); };
  const centre = (el) => { const r = el.getBoundingClientRect(), p = svg.createSVGPoint(), inv = svg.getScreenCTM().inverse(); p.x = r.left + r.width / 2; p.y = r.top + r.height / 2; const q = p.matrixTransform(inv); return [Math.round(q.x * 10) / 10, Math.round(q.y * 10) / 10]; };
  const snapshot = () => Object.fromEntries(LAYERS.map(([k]) => [k, L(k).innerHTML]));
  const histBtns = () => { $(".dc-undo", root).disabled = !st.undo.length; $(".dc-redo", root).disabled = !st.redo.length; };
  const pushUndo = () => { st.undo.push(snapshot()); if (st.undo.length > 80) st.undo.shift(); st.redo = []; MODAL.dirty = true; histBtns(); };
  const counts = () => { const sel = $(".dc-layers", root); if (!sel) return;
    sel.innerHTML = LAYERS.map(([k, l, part]) => `<option value="${esc(k)}" ${k === st.layer ? "selected" : ""}>${esc(l)}${part ? " 🦴" : ""} (${L(k).childElementCount})</option>`).join("");
    const cur = LAYERS.find(([k]) => k === st.layer);
    $(".dc-layer-n", root).textContent = cur?.[2] ? `🦴 Moves as the ${cur[2]}` : "";
    b.drawOrder?.(); b.soloNow?.(); };
  // the layer drawn on (and, with Only this layer, the only one that can be picked)
  const setLayer = (k) => { st.layer = k; if (st.sel && st.sel.closest("g[data-layer]")?.dataset.layer !== k && $(".dc-solo", root)?.checked) select(null); counts(); showMouth(); };
  // a part with positions (the mouth, eyes, eyebrows…): the picked position's layer shown, its rest faint, the others
  // hidden; other parts at rest
  const showMouth = () => {
    if (mode !== "character") return;
    (S.aspects || []).filter((a) => a.positions?.length > 1).forEach((a) => {
      const lays = a.positions.map((p, n) => (n === 0 && LAYERS.some(([k]) => k === a.id) ? a.id : `${a.id}-${p.id}`)).filter((k) => LAYERS.some(([x]) => x === k)), rest = lays[0], on = lays.includes(st.layer);
      lays.forEach((k) => { L(k).style.opacity = k === st.layer ? "1" : k === rest ? (on ? ".25" : "1") : "0"; });
    });
  };
  const select = (el) => {
    $$("[data-shape].dc-on", svg).forEach((x) => x.classList.remove("dc-on"));
    st.sel = el; el?.classList.add("dc-on");
    $$(".dc-selbtns button", root).forEach((b) => { b.disabled = !el; });
  };
  const pt = (e) => { const p = svg.createSVGPoint(); p.x = e.clientX; p.y = e.clientY; const q = p.matrixTransform(svg.getScreenCTM().inverse()); return { x: Math.round(q.x * 10) / 10, y: Math.round(q.y * 10) / 10 }; };
  const style = (el, closed = true) => { el.setAttribute("fill", closed ? st.fill : "none"); if (st.sw > 0 || !closed) { el.setAttribute("stroke", st.stroke); el.setAttribute("stroke-width", String(st.sw > 0 ? st.sw : 3)); el.setAttribute("stroke-linecap", "round"); el.setAttribute("stroke-linejoin", "round"); } el.dataset.shape = "1"; };
  const refresh = () => { counts(); b.pv?.refresh(); b.objPv(); };
  const restore = (snap) => { LAYERS.forEach(([k]) => { L(k).innerHTML = snap[k] ?? ""; }); select(null); refresh(); histBtns(); };
  const undo = () => { const snap = st.undo.pop(); if (!snap) return; st.redo.push(snapshot()); restore(snap); };   // ↶ and ↷ step through every change
  const redo = () => { const snap = st.redo.pop(); if (!snap) return; st.undo.push(snapshot()); restore(snap); };
  Object.assign(b, { ops, setOps, centre, snapshot, histBtns, pushUndo, counts, setLayer, showMouth, select, pt, style, refresh, restore, undo, redo });
}
function dcWirePresets(b) {
  const { mode, W, H, LAYERS, PRE, KIND_TAG, st, root, svg, L, thumb, setOps, pushUndo, showMouth, select, refresh } = b;
  // ready-made shapes: each goes onto its own layer(s); the layer you're on switches to the first one
  // your own SVG images (Library → Images): reuse what's already made. A rigged one's parts (ps-head, ps-arm-l…) go onto
  // the layers of the same name while drawing a character; anything else comes in as one shape on the layer you're on.
  const mineList = () => { const q = $(".dc-mine-q", root)?.value || "";
    return (S.images || []).filter((x) => !x.hidden && x.kind === "svg" && /\.svg(\?|$)/i.test(x.url || "") && wordsMatch(q, mediaText(x)))
      .sort((a, b) => ((b.tags || []).includes(KIND_TAG) - (a.tags || []).includes(KIND_TAG)) || (b.created || "").localeCompare(a.created || "")); };
  const drawMine = () => {
    const xs = mineList();
    $(".dc-presets", root).innerHTML = xs.length ? xs.slice(0, 60).map((x) => `<button type="button" class="dc-pre" data-mine="${esc(x.id)}" data-tip="${esc(x.name)}${x.rig ? ` (rigged: ${esc(rigSummary(x.rig))})` : ""}"><img src="${esc(deskUrl(x.url))}" alt="" loading="lazy"><span>${x.rig ? "🦴 " : ""}${esc(x.name)}</span></button>`).join("")
      : `<div class="muted f-none" style="font-size:var(--size-small);grid-column:1/-1">${$(".dc-mine-q", root).value ? NOTHING : "No SVG images yet: what you make here is added to them."}</div>`;
  };
  const addMine = async (im) => {
    const text = await fetch(deskUrl(im.url)).then((r) => r.ok ? r.text() : "").catch(() => "");
    const doc = new DOMParser().parseFromString(text, "image/svg+xml"), src = doc.documentElement;
    if (!src || src.nodeName !== "svg") return toast("Couldn't read that SVG.");
    src.querySelectorAll("script, foreignObject").forEach((x) => x.remove());
    src.querySelectorAll("*").forEach((x) => [...x.attributes].forEach((a) => { if (/^on/i.test(a.name) || (/href$/i.test(a.name) && !a.value.startsWith("#"))) x.removeAttribute(a.name); }));
    const pre = "r" + Math.random().toString(36).slice(2, 7);   // its ids made its own (two copies never mix; a part's ps- id no longer counts inside a layer)
    src.querySelectorAll("[id]").forEach((x) => { x.id = pre + x.id; });
    src.querySelectorAll("*").forEach((x) => [...x.attributes].forEach((a) => {   // links to its own ids follow them (colours like #a3242a stay)
      if (a.value.includes("url(#")) x.setAttribute(a.name, a.value.replace(/url\(#/g, `url(#${pre}`));
      if (/(^|:)href$/i.test(a.name) && a.value.startsWith("#")) x.setAttribute(a.name, `#${pre}${a.value.slice(1)}`); }));
    const vb = (src.getAttribute("viewBox") || `0 0 ${parseFloat(src.getAttribute("width")) || W} ${parseFloat(src.getAttribute("height")) || H}`).split(/[\s,]+/).map(Number);
    const f = Math.min(W * 0.8 / vb[2], H * 0.8 / vb[3]), place = `translate(${((W - vb[2] * f) / 2).toFixed(1)} ${((H - vb[3] * f) / 2).toFixed(1)}) scale(${f.toFixed(4)}) translate(${-vb[0]} ${-vb[1]})`;
    const defs = [...src.querySelectorAll("defs")].map((x) => { x.remove(); return x.outerHTML; }).join("");
    const group = (layer, nodes) => { const g = document.createElementNS("http://www.w3.org/2000/svg", "g"), inner = document.createElementNS("http://www.w3.org/2000/svg", "g");
      inner.setAttribute("transform", place); nodes.forEach((n) => inner.appendChild(document.importNode(n, true)));
      if (defs) inner.insertAdjacentHTML("afterbegin", defs);
      g.appendChild(inner); g.dataset.shape = "1"; setOps(g, []); L(layer).appendChild(g); return g; };
    pushUndo();
    let last = null;
    // a scene: a rigged picture comes in as a moving element (its parts e1-wing-l…), with its movements (2026-12-01)
    const asEl = mode === "scene" && (im.rig || []).length > 0;
    if (asEl) {
      const e = b.newEl();
      src.querySelectorAll("[id]").forEach((x) => { const id0 = x.id.slice(pre.length); if (id0.startsWith("ps-")) x.id = `ps-${e}-${id0.slice(3)}`; });
      last = group(st.layer, [...src.childNodes].filter((n) => n.nodeType === 1 && !["title", "desc", "metadata"].includes(n.nodeName)));
      Object.assign(last.dataset, { el: e, src: im.id, name: im.name });
      b.els[e] = { name: im.name, src: im.id, parts: [...im.rig], svg: text };
      b.elMoves[e] = { moves: {}, custom: structuredClone((im.moves?.custom || []).filter((c) => !c.element && c.from == null)) };
      toast(`“${im.name}” added as a moving element (${e}): its movements are in the Movements tab. Drag it into place.`);
    }
    const layerIds = LAYERS.map(([k]) => k), parts = !asEl && mode === "character" ? [...src.querySelectorAll("[id]")].filter((x) => layerIds.includes(x.id.slice(pre.length + 3)) && x.id.startsWith(pre + "ps-")) : [];
    if (asEl) { /* placed above */ } else if (parts.length) {   // a rigged drawing: each part onto its own layer, deepest first (eyes and mouth out of the head)
      parts.reverse().forEach((x) => { const k = x.id.slice(pre.length + 3); x.remove(); last = group(k, [...x.childNodes]) || last; });
      const rest = [...src.childNodes].filter((n) => n.nodeType === 1 && !["title", "desc", "metadata"].includes(n.nodeName));
      if (rest.length) group(layerIds.includes("body") ? "body" : st.layer, rest);
      toast(`“${im.name}”: its parts went onto their layers (${parts.length})`);
    } else {
      last = group(st.layer, [...src.childNodes].filter((n) => n.nodeType === 1 && !["title", "desc", "metadata"].includes(n.nodeName)));
      toast(`Added “${im.name}” to the layer ${LAYERS.find(([k]) => k === st.layer)?.[1] || st.layer}: move and resize it like any shape`);
    }
    $$(".dc-tool", root).forEach((x) => x.setAttribute("aria-pressed", String(x.dataset.tool === "select"))); st.tool = "select"; svg.style.cursor = "default";
    showMouth(); select(last); refresh();
  };
  // A picture of yours opened to change it (2026-12-01): its drawing put back onto the layers as drawn: each moving part
  // on its own layer, in place (not scaled when it's the desk's size), with every outer group's transform; parts inside
  // a part that has no layer (a forearm, a shin, what a forearm's hand holds) stay inside it, so its joints keep
  // working; each part's own pivot is kept while it isn't moved; what's before the first part goes behind (hair at the
  // back), the rest is the body.
  b.loadForEdit = async (im) => {
    const text = await fetch(deskUrl(im.url), { cache: "reload" }).then((r) => r.ok ? r.text() : "").catch(() => "");
    const doc = new DOMParser().parseFromString(text, "image/svg+xml"), src = doc.documentElement;
    if (!src || src.nodeName !== "svg" || doc.querySelector("parsererror")) { toast("Couldn't read its drawing."); return false; }
    src.querySelectorAll("script, foreignObject").forEach((x) => x.remove());
    src.querySelectorAll("*").forEach((x) => [...x.attributes].forEach((a) => { if (/^on/i.test(a.name) || (/href$/i.test(a.name) && !/^(#|data:image\/)/.test(a.value))) x.removeAttribute(a.name); }));
    const vb = (src.getAttribute("viewBox") || `0 0 ${parseFloat(src.getAttribute("width")) || W} ${parseFloat(src.getAttribute("height")) || H}`).split(/[\s,]+/).map(Number);
    const same = vb[0] === 0 && vb[1] === 0 && vb[2] === W && vb[3] === H, f = same ? 1 : Math.min(W / vb[2], H / vb[3]);
    const place = same ? "" : `translate(${((W - vb[2] * f) / 2).toFixed(1)} ${((H - vb[3] * f) / 2).toFixed(1)}) scale(${f.toFixed(4)}) translate(${-vb[0]} ${-vb[1]})`;
    let defs = [...src.querySelectorAll("defs")].map((x) => { x.remove(); return x.outerHTML; }).join("");
    LAYERS.forEach(([k]) => { L(k).innerHTML = ""; });
    if (mode === "scene") {   // (2026-12-01) its moving elements, its elements' movements and its timeline
      const cu = im.moves?.custom || [], at = LAYERS.some(([k]) => k === "middle") ? "middle" : st.layer;
      b.els = {}; b.elMoves = {}; b.timeline = cu.filter((c) => c.element && c.from != null).map((c) => ({ ...c })); b.ownCustom = cu.filter((c) => !c.element);
      for (const x of [...src.querySelectorAll("[data-el]")]) {
        const e = x.dataset.el, s0 = imageOf(x.dataset.src);
        if (!/^e\d{1,3}$/.test(e)) { delete x.dataset.el; continue; }   // (2026-12-02 #32) only ids like e12: anything else stays plain drawing
        x.remove();
        const g = document.createElementNS("http://www.w3.org/2000/svg", "g"), inn = document.createElementNS("http://www.w3.org/2000/svg", "g");
        if (place) inn.setAttribute("transform", place);
        inn.appendChild(document.importNode(x, true)); g.appendChild(inn); g.dataset.shape = "1"; setOps(g, []); L(at).appendChild(g);
        const parts = s0?.rig || [...x.querySelectorAll(`[id^="ps-${e}-"]`)].map((y) => y.id.slice(e.length + 4));
        b.els[e] = { name: x.dataset.name || s0?.name || e, src: x.dataset.src || "", parts, svg: s0 ? await fetch(deskUrl(s0.url)).then((r) => r.ok ? r.text() : "").catch(() => "") : "" };
        b.elMoves[e] = { moves: {}, custom: cu.filter((c) => c.element === e && c.from == null).map(({ element, ...c }) => c) };
      }
    }
    const layerOf = (id) => { const k = String(id || "").replace(/^ps-/, ""); return String(id || "").startsWith("ps-") && ensureLayer(k) ? k : null; };
    const inLayerless = (x) => { for (let p = x.parentElement; p && p !== src; p = p.parentElement) if (p.id?.startsWith("ps-") && !layerOf(p.id)) return true; return false; };
    const parts = mode === "character" || [...src.querySelectorAll('[id^="ps-"]')].some((x) => layerOf(x.id)) ? [...src.querySelectorAll('[id^="ps-"]')].filter((x) => layerOf(x.id) && !inLayerless(x)) : [];
    const tops = [...src.children].filter((n) => !["title", "desc", "metadata"].includes(n.nodeName)), back = new Set();
    let seen = false;
    tops.forEach((n) => { if (parts.some((p) => n === p || n.contains(p))) seen = true; else if (!seen) back.add(n); });
    const chain = (x) => { const t = []; for (let p = x.parentElement; p && p !== src; p = p.parentElement) if (p.getAttribute("transform")) t.unshift(p.getAttribute("transform")); return t; };
    const put = (k, nodes, tr = []) => {
      nodes = nodes.filter((n) => n.nodeType === 1 || (n.nodeType === 3 && n.textContent.trim()));
      if (!nodes.length) return;
      const g = document.createElementNS("http://www.w3.org/2000/svg", "g"), inner = document.createElementNS("http://www.w3.org/2000/svg", "g"), t = [place, ...tr].filter(Boolean).join(" ");
      if (t) inner.setAttribute("transform", t);
      nodes.forEach((n) => inner.appendChild(document.importNode(n, true)));
      if (defs) { inner.insertAdjacentHTML("afterbegin", defs); defs = ""; }   // its gradients and clips, once
      g.appendChild(inner); g.dataset.shape = "1"; setOps(g, []); L(k).appendChild(g);
    };
    const pivots = {};
    [...parts].reverse().forEach((x) => {   // deepest first: the eyes come out of the head before the head is taken
      const k = layerOf(x.id), tr = chain(x), pv = x.getAttribute("data-pivot");
      if (pv && !place && !tr.length) pivots[k] = pv.trim().split(/[\s,]+/).map(Number);
      const own = x.getAttribute("transform");
      x.remove();
      if (x.nodeName !== "g") { const c = x.cloneNode(true); c.removeAttribute("id"); c.removeAttribute("data-pivot"); c.style.removeProperty("opacity"); put(k, [c], tr); }   // a part that's one shape (a mouth drawn as a path)
      else put(k, [...x.childNodes], own ? [...tr, own] : tr);
    });
    const rest = tops.filter((n) => n.isConnected && !parts.includes(n));
    const has = (k) => LAYERS.some(([x]) => x === k), backL = mode === "character" ? "hair-back" : has("back") ? "back" : st.layer, mainL = mode === "character" ? "body" : has("main") ? "main" : st.layer;
    put(backL, rest.filter((n) => back.has(n)));
    put(mainL, rest.filter((n) => !back.has(n)));
    if (mode === "scene") $$("[data-el]", svg).forEach((x) => { const sh = x.closest("[data-shape]"); sh?.parentNode.appendChild(sh); });   // its moving elements in front of the rest (2026-12-01)
    Object.entries(pivots).forEach(([k, pv]) => { try { const bb = L(k).getBBox(); if (pv.length === 2 && pv.every(Number.isFinite)) b.keepPivot[k] = { pv, box: [bb.x, bb.y, bb.width, bb.height] }; } catch { /* hidden */ } });
    st.undo = []; st.redo = []; MODAL.dirty = false;
    $$(".dc-tool", root).forEach((x) => x.setAttribute("aria-pressed", String(x.dataset.tool === "select"))); st.tool = "select"; svg.style.cursor = "default";
    b.counts?.(); showMouth(); select(null); refresh();
    toast(`“${im.name}” is on the desk${parts.length ? `: ${parts.length} moving parts on their layers` : ""}. ${b.variant ? (b.variant.id ? "Save changes changes this variant." : "Change what's different (an outfit, a colour), then Save changes: it's kept as a variant. Leave a moving part out only when this look doesn't show it.") : "Save changes keeps the drawing before (Undo is in its Edit)."}`);
    return true;
  };
  const drawPresets = () => {
    $(".dc-mine-q", root).hidden = st.cat !== "mine";
    if (st.cat === "mine") return drawMine();
    const [, list, vb] = PRE[st.cat];
    $(".dc-presets", root).innerHTML = list.map(([name, parts, ownVb], i) => `<button type="button" class="dc-pre" data-pre="${i}" data-tip="${esc(name)}">${thumb(parts, ownVb || vb)}<span>${esc(name)}</span></button>`).join("");
  };
  $(".dc-cats", root).addEventListener("change", (e) => { st.cat = e.target.value === "mine" ? "mine" : Number(e.target.value); drawPresets(); });
  $(".dc-mine-q", root).addEventListener("input", drawMine);
  const ensureLayer = (k) => b.ensureLayer?.(k);   // (b is the board here; inside the click it's the button)
  const setLayer = (k) => b.setLayer(k);
  $(".dc-presets", root).addEventListener("click", (e) => {
    const mine = e.target.closest("[data-mine]");
    if (mine) { const im = imageOf(mine.dataset.mine); if (im) addMine(im); return; }
    const b = e.target.closest("[data-pre]"); if (!b) return;
    addPreset(st.cat, Number(b.dataset.pre));
  });
  // a ready-made shape onto its layer(s); clear: that layer emptied first (Build a scene's sky and ground)
  function addPreset(ci, ii, clear = false) {
    const shape = PRE[ci]?.[1]?.[ii];   // a pack taken away (no Skies…): nothing to add
    if (!shape) return;
    pushUndo();
    const [, parts] = shape;
    let last = null;
    if (clear) parts.forEach(([layer0]) => { const k = layer0 || st.layer; if (LAYERS.some(([x]) => x === k)) L(k).innerHTML = ""; });
    for (const [layer0, markup] of parts) {
      const layer = layer0 || st.layer;   // "": the layer you're on (the animal parts)
      if (!ensureLayer(layer) && !LAYERS.some(([k]) => k === layer)) continue;   // an expression set adds the face's position layers it needs
      const g = document.createElementNS("http://www.w3.org/2000/svg", "g");
      g.innerHTML = markup.replaceAll("{ID}", "g" + Math.random().toString(36).slice(2, 8));
      g.dataset.shape = "1"; setOps(g, []);
      L(layer).appendChild(g); last = g;
    }
    const layer = parts[0][0] || st.layer;
    setLayer(layer);
    $$(".dc-tool", root).forEach((x) => x.setAttribute("aria-pressed", String(x.dataset.tool === "select"))); st.tool = "select"; svg.style.cursor = "default";
    showMouth(); select(last); refresh();
  }
  b.putPreset = addPreset;
  b.drawPresets = drawPresets;
}

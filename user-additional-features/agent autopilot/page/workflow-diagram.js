// Auto-pilot → Workflows → Diagram (2026-12-19): the workflow drawn as nodes and links on the left, the picked node's
// settings on the right (workflow-panel.js). Drag a node to move it, drag its ● handle onto another node to link them,
// drag on the empty canvas to pick several. ⌘C / ⌘V copy and paste the picked nodes (also into another workflow: the
// copy is kept in this browser), ⌘D duplicates, Delete removes, ⌘A picks all, Esc picks none.
  const NW = 176, NH = 58, CLIP = "ps.wfClip";
  const wfKind = (n) => n.kind === "start" ? "Start" : n.kind === "condition" ? "Condition" : "Step";
  const OP_TEXT = { is: "is", is_not: "is not", contains: "contains", more_than: ">", less_than: "<", is_empty: "is empty", not_empty: "is not empty" };

  function wfDiagramFrame() {
    const ro = wfRO();
    $("#wf-body").innerHTML = `<div class="wf-split"><div class="wf-left">
        <div class="wf-tools row">${ro ? "" : `<button type="button" class="small" id="wf-add-step" data-tip="Add a step: an Auto-pilot chat with its own tools, models and guides">＋ Step</button>
          <button type="button" class="ghost small" id="wf-add-cond" data-tip="Add a condition: reads one earlier output and goes the yes or the no way">＋ Condition</button>`}
          <span class="grow"></span>
          ${ro ? "" : `<button type="button" class="ghost small" id="wf-tidy" data-tip="Tidy: line the nodes up in the order they run">Tidy</button>`}
          <button type="button" class="ghost small icon-only" id="wf-zout" aria-label="Zoom out" data-tip="Zoom out">−</button>
          <button type="button" class="ghost small" id="wf-fit" data-tip="Fit the whole diagram">Fit</button>
          <button type="button" class="ghost small icon-only" id="wf-zin" aria-label="Zoom in" data-tip="Zoom in">＋</button></div>
        <div class="wf-canvas" id="wf-canvas" tabindex="0" aria-label="Workflow diagram: ⌘C and ⌘V copy and paste the picked nodes, Delete removes them"><svg id="wf-svg" xmlns="http://www.w3.org/2000/svg"></svg></div>
        <div class="muted wf-hint">Drag a node's ● onto another to link them. ⌘C / ⌘V copy and paste nodes, ⌘D duplicates, Delete removes.</div></div>
      <aside class="wf-panel card" id="wf-panel" aria-label="Settings"></aside></div>`;
    $("#wf-add-step") && ($("#wf-add-step").onclick = () => wfAdd("step"));
    $("#wf-add-cond") && ($("#wf-add-cond").onclick = () => wfAdd("condition"));
    $("#wf-tidy") && ($("#wf-tidy").onclick = () => wfChange((w) => wfTidy(w)));
    $("#wf-zin").onclick = () => { WF.zoom = Math.min(2, WF.zoom + 0.15); wfDiagramDraw(); };
    $("#wf-zout").onclick = () => { WF.zoom = Math.max(0.35, WF.zoom - 0.15); wfDiagramDraw(); };
    $("#wf-fit").onclick = () => wfFit();
    wfWireCanvas();
    wfDiagramDraw(); wfPanelDraw();
  }

  const wfBounds = (w) => {
    const ns = w.nodes || [];
    return { w: Math.max(900, ...ns.map((n) => n.x + NW + 160)), h: Math.max(420, ...ns.map((n) => n.y + NH + 120)) };
  };
  function wfFit() {
    const c = $("#wf-canvas"); if (!c || !WF.cur) return;
    const b = wfBounds(WF.cur);
    WF.zoom = Math.max(0.35, Math.min(1.2, (c.clientWidth - 8) / b.w || 1));
    wfDiagramDraw();
  }

  // a link's path: forward links go right, send-back links loop under the nodes
  function wfPath(a, b, back) {
    const x1 = a.x + NW, y1 = a.y + NH / 2, x2 = b.x, y2 = b.y + NH / 2;
    if (back) { const low = Math.max(a.y, b.y) + NH + 50; return `M${x1},${y1} C${x1 + 60},${y1} ${x1 + 60},${low} ${(x1 + x2) / 2},${low} S${x2 - 60},${y2} ${x2},${y2}`; }
    const dx = Math.max(40, Math.abs(x2 - x1) / 2);
    return `M${x1},${y1} C${x1 + dx},${y1} ${x2 - dx},${y2} ${x2},${y2}`;
  }
  function wfSub(n) {
    if (n.kind === "start") { const k = (WF.cur.inputs || []).length; return k ? `${k} input${k === 1 ? "" : "s"}` : "no inputs"; }
    if (n.kind === "condition") return n.field ? `${n.field} ${OP_TEXT[n.op] || n.op}${/empty/.test(n.op) ? "" : " " + (n.value || "…")}` : "not set up";
    const g = (n.groups || []).length, o = (n.output || []).length;
    return `${n.pause_before ? "⏸ " : ""}${g} tool group${g === 1 ? "" : "s"} · ${o} output${o === 1 ? "" : "s"}`;
  }
  const wfCut = (s, k) => s.length > k ? s.slice(0, k - 1) + "…" : s;

  function wfDiagramDraw() {
    const svg = $("#wf-svg"); if (!svg || !WF.cur) return;
    const w = WF.cur, by = Object.fromEntries((w.nodes || []).map((n) => [n.id, n])), b = wfBounds(w);
    svg.setAttribute("viewBox", `0 0 ${b.w} ${b.h}`); svg.setAttribute("width", Math.round(b.w * WF.zoom)); svg.setAttribute("height", Math.round(b.h * WF.zoom));
    const links = (w.links || []).map((l, i) => {
      const a = by[l.from], t = by[l.to]; if (!a || !t) return "";
      const d = wfPath(a, t, l.back), mx = (a.x + NW + t.x) / 2, my = l.back ? Math.max(a.y, t.y) + NH + 50 : (a.y + t.y) / 2 + NH / 2;
      const label = [l.when, l.back ? `back ≤${l.max || 0}×` : ""].filter(Boolean).join(" · ");
      return `<g class="wf-link${l.back ? " back" : ""}${l.when ? " " + l.when : ""}${WF.link === i ? " on" : ""}" data-link="${i}">
        <path class="hit" d="${d}"/><path class="line" d="${d}" marker-end="url(#wf-arrow)"/>
        ${label ? `<text x="${mx}" y="${my - 6}" text-anchor="middle" class="wf-ltext">${esc(label)}</text>` : ""}</g>`;
    }).join("");
    const nodes = (w.nodes || []).map((n) => {
      const al = wfAlertsOf(n.id), must = al.some((a) => a.level === "must");
      const st = WF.nodeState?.[n.id] || "";
      return `<g class="wf-node ${n.kind}${WF.sel.has(n.id) ? " on" : ""}${st ? " st-" + st : ""}" data-node="${esc(n.id)}" transform="translate(${n.x},${n.y})" tabindex="0" role="button" aria-label="${esc(wfKind(n))} ${esc(n.name || n.id)}">
        <title>${esc(al.map((a) => (a.level === "must" ? "⚠ " : "") + a.text).join("\n") || wfKind(n))}</title>
        <rect width="${NW}" height="${NH}" rx="${n.kind === "condition" ? 18 : 8}"/>
        <text x="12" y="23" class="wf-ntitle">${esc(wfCut(n.name || (n.kind === "start" ? "Start" : "Untitled " + wfKind(n).toLowerCase()), 22))}</text>
        <text x="12" y="43" class="wf-nsub">${esc(wfCut(wfSub(n), 28))}</text>
        ${al.length ? `<circle class="wf-dot ${must ? "must" : "should"}" cx="${NW - 10}" cy="10" r="5"/>` : ""}
        ${n.kind === "start" ? "" : `<circle class="wf-in" cx="0" cy="${NH / 2}" r="4"/>`}
        ${wfRO() ? "" : `<circle class="wf-handle" data-handle="${esc(n.id)}" cx="${NW}" cy="${NH / 2}" r="7"><title>Drag onto another node to link them</title></circle>`}</g>`;
    }).join("");
    svg.innerHTML = `<defs><marker id="wf-arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M0,0 L10,5 L0,10 z"/></marker></defs>
      <g class="wf-links">${links}</g><g class="wf-nodes">${nodes}</g><path id="wf-temp" class="wf-temp" d=""/><rect id="wf-marq" class="wf-marq" width="0" height="0"/>`;
  }

  // ---------------------------------------------------------------- pointer: move, link, pick
  function wfPoint(e) {
    const r = $("#wf-svg").getBoundingClientRect();
    return { x: (e.clientX - r.left) / WF.zoom, y: (e.clientY - r.top) / WF.zoom };
  }
  function wfWireCanvas() {
    const c = $("#wf-canvas");
    c.addEventListener("pointerdown", (e) => {
      if (e.button !== 0 || !WF.cur) return;
      e.preventDefault();   // no text picked while dragging
      const p = wfPoint(e), handle = e.target.closest("[data-handle]"), g = e.target.closest("[data-node]"), lk = e.target.closest("[data-link]");
      c.focus({ preventScroll: true }); WF.showAlerts = false;
      if (handle && !wfRO()) return wfDragLink(e, handle.dataset.handle);
      if (g) {
        const id = g.dataset.node;
        if (e.shiftKey || e.metaKey || e.ctrlKey) { WF.sel.has(id) ? WF.sel.delete(id) : WF.sel.add(id); WF.link = -1; wfDiagramDraw(); wfPanelDraw(); return; }
        if (!WF.sel.has(id)) { WF.sel = new Set([id]); WF.link = -1; wfDiagramDraw(); wfPanelDraw(); }
        if (!wfRO()) wfDragNodes(e, p);
        return;
      }
      if (lk) { WF.link = Number(lk.dataset.link); WF.sel.clear(); wfDiagramDraw(); wfPanelDraw(); return; }
      wfMarquee(e, p);
    });
    c.addEventListener("keydown", (e) => { const g = e.target.closest?.("[data-node]"); if (g && e.key === "Enter") { WF.sel = new Set([g.dataset.node]); WF.link = -1; wfDiagramDraw(); wfPanelDraw(); } });
  }
  function wfTrack(e, move, up) {
    const id = e.pointerId, el = $("#wf-canvas");
    try { el.setPointerCapture(id); } catch {}
    const mv = (ev) => move(ev), fin = (ev) => { el.removeEventListener("pointermove", mv); el.removeEventListener("pointerup", fin); el.removeEventListener("pointercancel", fin); up(ev); };
    el.addEventListener("pointermove", mv); el.addEventListener("pointerup", fin); el.addEventListener("pointercancel", fin);
  }
  function wfDragNodes(e, p0) {
    const moving = (WF.cur.nodes || []).filter((n) => WF.sel.has(n.id)), at = moving.map((n) => [n.x, n.y]);
    let moved = false;
    wfTrack(e, (ev) => {
      const p = wfPoint(ev), dx = p.x - p0.x, dy = p.y - p0.y;
      if (!moved && Math.hypot(dx, dy) < 4) return;
      moved = true;
      moving.forEach((n, i) => { n.x = Math.max(0, Math.round((at[i][0] + dx) / 4) * 4); n.y = Math.max(0, Math.round((at[i][1] + dy) / 4) * 4); });
      wfDiagramDraw();
    }, () => { if (moved) wfChange(() => {}, { panel: false }); });
  }
  function wfDragLink(e, from) {
    const a = wfNode(from), temp = $("#wf-temp");
    wfTrack(e, (ev) => { const p = wfPoint(ev); temp.setAttribute("d", `M${a.x + NW},${a.y + NH / 2} L${p.x},${p.y}`); }, (ev) => {
      temp.setAttribute("d", "");
      const hit = document.elementFromPoint(ev.clientX, ev.clientY)?.closest?.("[data-node]"), to = hit?.dataset.node;
      if (!to || to === from) return;
      if (wfNode(to)?.kind === "start") { toast("Nothing links into Start: it's where a run begins."); return; }
      wfLink(from, to);
    });
  }
  // links from → to; a condition's first link is its yes way, its second its no way; a link that closes a loop is a
  // send-back link, taken at most twice until set otherwise
  function wfLink(from, to) {
    const w = WF.cur;
    if ((w.links || []).some((l) => l.from === from && l.to === to)) { toast("They're linked already."); return; }
    const l = { from, to };
    if (wfNode(from).kind === "condition") {
      const used = (w.links || []).filter((x) => x.from === from).map((x) => x.when);
      if (used.includes("yes") && used.includes("no")) { toast("This condition has its yes and no ways: change one of those links instead."); return; }
      l.when = used.includes("yes") ? "no" : "yes";
    }
    if (wfReaches(w, to, from)) {
      if (wfNode(from).kind !== "condition") { toast("A link back to an earlier node has to start at a condition (such as “approved is no”), so the run knows when to send back. Add a condition first."); return; }
      l.back = true; l.max = 2;
    }
    wfChange((x) => { x.links = [...(x.links || []), l]; });
    WF.link = WF.cur.links.length - 1; WF.sel.clear(); wfDiagramDraw(); wfPanelDraw();
    if (l.back) toast("That link goes back to an earlier node, so it's a send-back link: taken at most 2 times (change it on the right).");
  }
  // can a run get from a to b along forward (not send-back) links?
  function wfReaches(w, a, b) {
    const next = {}; (w.links || []).forEach((l) => { if (!l.back) (next[l.from] = next[l.from] || []).push(l.to); });
    const seen = new Set([a]), todo = [a];
    while (todo.length) { const n = todo.pop(); if (n === b) return true; for (const t of next[n] || []) if (!seen.has(t)) { seen.add(t); todo.push(t); } }
    return false;
  }
  function wfMarquee(e, p0) {
    const add = e.shiftKey, before = new Set(WF.sel);
    if (!add) { WF.sel.clear(); WF.link = -1; }
    let dragged = false;
    wfTrack(e, (ev) => {
      const p = wfPoint(ev), x = Math.min(p.x, p0.x), y = Math.min(p.y, p0.y), wd = Math.abs(p.x - p0.x), ht = Math.abs(p.y - p0.y);
      if (wd + ht < 6) return;
      dragged = true;
      WF.sel = new Set(add ? before : []);
      (WF.cur.nodes || []).forEach((n) => { if (n.x < x + wd && n.x + NW > x && n.y < y + ht && n.y + NH > y) WF.sel.add(n.id); });
      wfDiagramDraw();
      const mm = $("#wf-marq"); mm.setAttribute("x", x); mm.setAttribute("y", y); mm.setAttribute("width", wd); mm.setAttribute("height", ht);
    }, () => { wfDiagramDraw(); wfPanelDraw(); if (!dragged && !add) WF.showAlerts = false; });
  }

  // ---------------------------------------------------------------- add, delete, copy, paste, tidy
  function wfAdd(kind) {
    const w = WF.cur, last = (w.nodes || []).filter((n) => WF.sel.has(n.id)).pop() || (w.nodes || []).slice(-1)[0];
    const id = wfNewId();
    const n = kind === "step" ? { id, kind, name: "New step", x: (last ? last.x + 230 : 60), y: last ? last.y : 160, instruction: "", groups: ["reading", "guides"], models: [], guides: [], inputs: [], output: [], pause_before: false }
      : { id, kind, name: "Check", x: (last ? last.x + 230 : 60), y: last ? last.y : 160, from: "", field: "", op: "is", value: "" };
    wfChange((x) => {
      x.nodes = [...(x.nodes || []), n];
      if (last && !(x.links || []).some((l) => l.from === last.id) && last.kind !== "condition") x.links = [...(x.links || []), { from: last.id, to: id }];
    });
    WF.sel = new Set([id]); WF.link = -1; wfDiagramDraw(); wfPanelDraw();
  }
  function wfDeleteSel() {
    if (WF.link >= 0) { const i = WF.link; WF.link = -1; wfChange((w) => { w.links = w.links.filter((_, k) => k !== i); }); return; }
    const ids = [...WF.sel].filter((id) => wfNode(id)?.kind !== "start");
    if (!ids.length) { if (WF.sel.size) toast("Start stays: every workflow has one."); return; }
    const gone = new Set(ids);
    WF.sel.clear();
    wfChange((w) => {
      w.nodes = w.nodes.filter((n) => !gone.has(n.id));
      w.links = (w.links || []).filter((l) => !gone.has(l.from) && !gone.has(l.to));
      w.nodes.forEach((n) => { if (n.inputs) n.inputs = n.inputs.filter((i) => !gone.has(i.from)); });   // a condition reading a gone node is left for its alert
    });
    toast(`Deleted ${ids.length} node${ids.length === 1 ? "" : "s"}: ⌘Z isn't here yet, so copy before you delete if unsure.`);
  }
  function wfCopySel() {
    const ns = (WF.cur.nodes || []).filter((n) => WF.sel.has(n.id) && n.kind !== "start");
    if (!ns.length) { toast(WF.sel.size ? "Start can't be copied." : "Pick nodes first (click, Shift-click or drag around them)."); return null; }
    const ids = new Set(ns.map((n) => n.id));
    const start = (WF.cur.nodes || []).find((n) => n.kind === "start")?.id || "";
    const c = { wf: WF.cur.id, start, nodes: JSON.parse(JSON.stringify(ns)), links: (WF.cur.links || []).filter((l) => ids.has(l.from) && ids.has(l.to)).map((l) => ({ ...l })) };
    try { localStorage.setItem(CLIP, JSON.stringify(c)); } catch {}
    toast(`Copied ${ns.length} node${ns.length === 1 ? "" : "s"}: ⌘V pastes them here or in another workflow.`);
    return c;
  }
  function wfPaste(c) {
    if (!c) { try { c = JSON.parse(localStorage.getItem(CLIP) || "null"); } catch { c = null; } }
    if (!c?.nodes?.length) { toast("Nothing copied yet: pick nodes and press ⌘C."); return; }
    if ((WF.cur.nodes || []).length + c.nodes.length > 60) { toast("A workflow has at most 60 nodes."); return; }
    const map = {}, taken = new Set();
    c.nodes.forEach((n) => { map[n.id] = wfNewId(WF.cur, taken); taken.add(map[n.id]); });
    // an input from a node that wasn't copied: kept in the same workflow; in another one only Start's (its run inputs) is
    // kept, as this workflow's Start, since a node there with the same id is some other node
    const here = !c.wf || c.wf === WF.cur.id, myStart = (WF.cur.nodes || []).find((n) => n.kind === "start")?.id || "";
    const keep = (id) => map[id] || (here ? (wfNode(id) ? id : "") : id && id === c.start ? myStart : "");
    // steps read each other's output by name, so a copy whose name is taken gets the next free number ("Write 2")
    const names = new Set((WF.cur.nodes || []).map((n) => (n.name || "").toLowerCase()));
    const free = (name) => { if (!names.has(name.toLowerCase())) { names.add(name.toLowerCase()); return name; } const b = name.replace(/ \d+$/, ""); let i = 2; while (names.has(`${b} ${i}`.toLowerCase())) i++; names.add(`${b} ${i}`.toLowerCase()); return `${b} ${i}`; };
    const ns = c.nodes.map((n) => {
      const m = { ...JSON.parse(JSON.stringify(n)), id: map[n.id], name: free(n.name || ""), x: n.x + 40, y: n.y + 40 };
      if (m.inputs) m.inputs = m.inputs.map((i) => ({ ...i, from: keep(i.from) })).filter((i) => i.from);
      if (m.kind === "condition") m.from = keep(m.from);
      return m;
    });
    wfChange((w) => { w.nodes = [...(w.nodes || []), ...ns]; w.links = [...(w.links || []), ...c.links.map((l) => ({ ...l, from: map[l.from], to: map[l.to] }))]; });
    WF.sel = new Set(ns.map((n) => n.id)); WF.link = -1; wfDiagramDraw(); wfPanelDraw();
    try { localStorage.setItem(CLIP, JSON.stringify({ wf: WF.cur.id, start: myStart, nodes: ns, links: c.links.map((l) => ({ ...l, from: map[l.from], to: map[l.to] })) })); } catch {}   // the next ⌘V lands a step further on
  }
  // Tidy: each node's column is its longest forward path from Start, its row its place in that column
  function wfTidy(w) {
    const col = {}, next = {};
    (w.links || []).forEach((l) => { if (!l.back) (next[l.from] = next[l.from] || []).push(l.to); });
    const start = (w.nodes || []).find((n) => n.kind === "start");
    const walk = (id, d, seen) => { if (seen.has(id) || (col[id] ?? -1) >= d) return; col[id] = d; seen.add(id); (next[id] || []).forEach((t) => walk(t, d + 1, seen)); seen.delete(id); };
    if (start) walk(start.id, 0, new Set());
    let spare = Math.max(0, ...Object.values(col)) + 1;
    const rows = {};
    (w.nodes || []).forEach((n) => { const c = col[n.id] ?? spare; const r = rows[c] = (rows[c] || 0) + 1; n.x = 60 + c * 230; n.y = 60 + (r - 1) * 110; });
  }

  // the diagram's keys, while the Diagram tab is open and nothing is being typed
  document.addEventListener("keydown", (e) => {
    if (!wfOn() || WF.tab !== "diagram" || !WF.cur || !$("#wf-svg") || e.defaultPrevented) return;
    if (e.target.closest?.("input, textarea, select, [contenteditable], dialog") || document.querySelector("dialog[open]")) return;
    const mod = e.metaKey || e.ctrlKey, k = e.key.toLowerCase();
    if (k === "escape") { WF.sel.clear(); WF.link = -1; wfDiagramDraw(); wfPanelDraw(); return; }
    if (mod && k === "a") { e.preventDefault(); WF.sel = new Set(WF.cur.nodes.map((n) => n.id)); WF.link = -1; wfDiagramDraw(); wfPanelDraw(); return; }
    if (mod && k === "c") { if (WF.sel.size) { e.preventDefault(); wfCopySel(); } return; }
    if (wfRO()) { if ((mod && (k === "v" || k === "d")) || k === "delete" || k === "backspace") { e.preventDefault(); wfChange(() => {}); } return; }
    if (mod && k === "v") { e.preventDefault(); wfPaste(); return; }
    if (mod && k === "d") { e.preventDefault(); const c = wfCopySel(); if (c) wfPaste(c); return; }
    if ((k === "delete" || k === "backspace") && (WF.sel.size || WF.link >= 0)) { e.preventDefault(); wfDeleteSel(); }
  });

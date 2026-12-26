// Auto-pilot → Workflows → Diagram (2026-12-19): the workflow drawn as nodes and links over the whole width, the
// picked node's settings under it (workflow-panel.js; 2026-12-26, owner). The ＋ after the last node (or after the node picked) adds a step, a
// condition or what's on the clipboard (2026-12-20, owner: "the plus node button always adds a node at the end of the
// diagram rather than just after the step - also when pressing plus, also give option paste from clipboard"): when the
// picked node already leads on, the ＋ sits on its link and the new node goes in between. Drag a node to move it,
// drag its ● handle onto another node to link them,
// drag on the empty canvas to pick several. ⌘C / ⌘V copy and paste the picked nodes (also into another workflow: the
// copy is kept in this browser), ⌘D duplicates, Delete removes, ⌘A picks all, Esc picks none.
  const NW = 176, NH = 58, CLIP = "ps.wfClip";
  const wfKind = (n) => n.kind === "start" ? "Start" : n.kind === "condition" ? "Condition" : "Step";
  const OP_TEXT = { is: "is", is_not: "is not", contains: "contains", more_than: ">", less_than: "<", is_empty: "is empty", not_empty: "is not empty" };

  // (2026-12-26, owner: "I'm unable to select and do anything basically on the nodes") A workflow that can't be changed (a starter, or Workflows
  // are off) says so on the board, with the way out as a button; trying to change something there points at it, never nothing at all.
  const wfLockedHtml = () => `<div class="wf-locked" id="wf-locked" role="status">${lineIcon("lock", 18)}<span>${WF.cur?.built_in && WF.on
    ? `<b>This starter is for looking only.</b> Make your own copy to move, link, add and change its nodes.` : `<b>Workflows are off.</b> You can look, but not change or run anything.`}</span>
    <button type="button" class="small" id="wf-unlock">${WF.on ? "Make my own copy" : "Open the setting"}</button></div>`;
  function wfLockedSay() {
    const box = $("#wf-locked"); if (!box) return toast("This workflow can't be changed here.");
    box.classList.remove("ask"); void box.offsetWidth; box.classList.add("ask");
    if (box.getBoundingClientRect().top < 0) box.scrollIntoView({ block: "center" });
  }

  function wfDiagramFrame() {
    const ro = wfRO();
    $("#wf-body").innerHTML = `<div class="wf-stack"><div class="wf-left">${ro ? wfLockedHtml() : ""}
        <div class="wf-tools row"><span class="grow"></span>
          <button type="button" class="ghost small" id="wf-ncopy" data-tip="Copy the picked nodes (⌘C): paste them here or in another workflow">Copy</button>
          ${ro ? "" : `<button type="button" class="ghost small" id="wf-dup" data-tip="Duplicate the picked nodes (⌘D): a copy of each lands below the diagram">Duplicate</button>
          <button type="button" class="ghost small" id="wf-paste" data-tip="Paste the nodes copied last (⌘V)">Paste</button>
          <button type="button" class="ghost small" id="wf-tidy" data-tip="Tidy: line the nodes up in the order they run">Tidy</button>`}
          <button type="button" class="ghost small icon-only" id="wf-zout" aria-label="Zoom out" data-tip="Zoom out">−</button>
          <button type="button" class="ghost small" id="wf-fit" data-tip="Fit the diagram. A long one stops shrinking while you can still read it: scroll or drag for the rest.">Fit</button>
          <button type="button" class="ghost small icon-only" id="wf-zin" aria-label="Zoom in" data-tip="Zoom in">＋</button></div>
        <div class="wf-canvas${ro ? " locked" : ""}" id="wf-canvas" tabindex="0" aria-label="Workflow diagram: ⌘C and ⌘V copy and paste the picked nodes, Delete removes them"><svg id="wf-svg" xmlns="http://www.w3.org/2000/svg"></svg></div>
        <div class="muted wf-hint">${ro ? "Click a node to see its settings below. ⌘C copies the picked nodes: paste them into a workflow of your own." : "＋ adds a step or a condition. Drag a node's ● onto another to link them. ⌘C / ⌘V copy and paste nodes, ⌘D duplicates, Delete removes."}</div></div>
      <aside class="wf-panel card nofold" id="wf-panel" aria-label="Settings"></aside></div>`;
    $("#wf-unlock") && ($("#wf-unlock").onclick = () => WF.on ? wfCopy(WF.cur) : siteSettings({ group: "autopilot", sub: "Workflows" }));
    $("#wf-panel").addEventListener("pointerdown", (e) => { if (wfRO() && e.target.closest("input, textarea, select, button")?.disabled) wfLockedSay(); });   // a setting that can't be changed here
    $("#wf-ncopy").onclick = () => wfCopySel();   // (2026-12-25) its own id: it shared the header's ⧉ Copy one, so neither button worked
    $("#wf-dup") && ($("#wf-dup").onclick = () => { const c = wfCopySel(); if (c) wfPaste(c); });
    $("#wf-paste") && ($("#wf-paste").onclick = () => wfPaste());
    $("#wf-tidy") && ($("#wf-tidy").onclick = () => { wfChange((w) => wfTidy(w)); wfFit(1); });
    $("#wf-zin").onclick = () => { WF.zoom = Math.min(2, WF.zoom + 0.15); wfDiagramDraw(); };
    $("#wf-zout").onclick = () => { WF.zoom = Math.max(0.35, WF.zoom - 0.15); wfDiagramDraw(); };
    $("#wf-fit").onclick = () => wfFit();
    wfWireCanvas();
    // (2026-12-20) a workflow opens fitted (the zoom no longer carries over from the last one opened), at most at full size
    if (WF.fitFor !== WF.cur?.id) { WF.fitFor = WF.cur?.id; WF.zoom = 1; wfDiagramDraw(); wfFit(1); }
    wfDiagramDraw(); wfPanelDraw();
  }

  // the ＋: after the one node picked, else after the last node a run reaches (the right-most node with no link onward).
  // Right of it when nothing follows it yet; on its link onward when something does (2026-12-20, owner: "the plus node button
  // always adds a node at the end of the diagram rather than just after the step"): a node added there goes in between.
  function wfPlusAt(w) {
    const ns = w.nodes || []; if (!ns.length) return null;
    const one = WF.sel.size === 1 ? wfNode([...WF.sel][0]) : null;
    const ends = ns.filter((n) => !wfOnward(w, n).length);
    const a = one || (ends.length ? ends : ns).reduce((m, n) => (n.x > m.x || (n.x === m.x && n.y > m.y) ? n : m));
    const on = wfOnward(w, a);
    if (on.length && (a.kind !== "condition" || on.length >= 2)) {   // between it and what follows (a full condition: under it, as before)
      if (a.kind === "condition") return { a, x: a.x + NW / 2, y: a.y + NH + 30, stub: "M0,-30 V-15" };
      return { a, x: a.x + NW + 27, y: a.y + NH / 2, stub: "M-27,0 H-15", between: true };
    }
    return { a, x: a.x + NW + 46, y: a.y + NH / 2, stub: "M-46,0 H-15" };
  }
  const wfOnward = (w, n) => (w.links || []).filter((l) => l.from === n.id && !l.back);
  // the ＋'s little menu: a step, a condition, or the nodes copied last (when there are some)
  function wfPlusMenu(after) {
    $("#wf-plus-menu")?.remove();
    const a = wfNode(after), c = $("#wf-canvas"), at = WF.cur && wfPlusAt(WF.cur); if (!a || !c || !at) return;
    let clip = null; try { clip = JSON.parse(localStorage.getItem(CLIP) || "null"); } catch {}
    const m = document.createElement("div");
    m.id = "wf-plus-menu"; m.className = "wf-plus-menu"; m.setAttribute("role", "menu"); m.setAttribute("aria-label", "Add");
    // (2026-12-20, owner: "when pressing plus, also give option 'paste from clipboard'") Paste from clipboard is always there:
    // nodes copied here (⌘C), nodes copied as text from another studio, or plain text, which becomes a step with that instruction
    const nx = at.between ? wfNode(wfOnward(WF.cur, a)[0]?.to) : null;
    m.innerHTML = `<div class="wfp-k">${nx ? `Add between ${esc(a.name || a.id)} and ${esc(nx.name || nx.id)}` : `Add after ${esc(a.name || a.id)}`}</div>
      <button type="button" role="menuitem" data-add-kind="step"><span class="wfp-kind k-step" aria-hidden="true">●</span><span><b>Step</b><span class="muted">An Auto-pilot chat with its own tools, models and guides</span></span></button>
      <button type="button" role="menuitem" data-add-kind="condition"><span class="wfp-kind k-condition" aria-hidden="true">◆</span><span><b>Condition</b><span class="muted">Reads one earlier output and goes the yes or the no way</span></span></button>
      <button type="button" role="menuitem" data-add-kind="paste"><span class="wfp-kind k-many" aria-hidden="true">⧉</span><span><b>Paste from clipboard</b><span class="muted">${clip?.nodes?.length ? `The ${clip.nodes.length} node${clip.nodes.length === 1 ? "" : "s"} copied last, or text you copied (a step with it as its instruction)` : "Nodes or text you copied (text becomes a step with it as its instruction)"}</span></span></button>`;
    m.style.left = Math.round((at.x - 20) * WF.zoom) + "px"; m.style.top = Math.round((at.y + 20) * WF.zoom) + "px";
    c.append(m);
    const items = () => [...m.querySelectorAll("[data-add-kind]")];
    // (2026-12-20) closing it first threw: removing the focused button fired focusout, whose m.remove() ran inside the first
    // remove ("node is no longer a child"), so nothing was added. Now the menu closes through one guarded function.
    const close = () => { if (m.isConnected) m.remove(); };
    m.addEventListener("pointerdown", (e) => e.stopPropagation());   // not a drag on the canvas
    m.onclick = (e) => {
      const b = e.target.closest("[data-add-kind]"); if (!b) return;
      const kind = b.dataset.addKind;
      m.dataset.done = "1"; close(); c.focus({ preventScroll: true });
      if (kind === "paste") wfPasteFromClipboard(after); else wfAdd(kind, after);
    };
    m.onkeydown = (e) => {
      const i = items().indexOf(document.activeElement);
      if (e.key === "Escape") { e.preventDefault(); e.stopPropagation(); close(); c.focus({ preventScroll: true }); }
      else if (e.key === "ArrowDown" || e.key === "ArrowUp") { e.preventDefault(); const l = items(); l[(i + (e.key === "ArrowDown" ? 1 : l.length - 1)) % l.length]?.focus(); }
    };
    m.addEventListener("focusout", (e) => { if (!m.dataset.done && !m.contains(e.relatedTarget)) setTimeout(close); });   // Tab out of it: it closes
    items()[0].focus({ preventScroll: true });
  }
  // Paste from clipboard: the computer's clipboard first (nodes copied as text, or plain text for a new step), else the nodes
  // copied here last; a browser that won't let the page read the clipboard falls back to those
  async function wfPasteFromClipboard(after) {
    let text = "";
    // (2026-12-22, a look on the owner's Mac) Chrome holds readText while it asks whether the page may read the clipboard, so
    // the press did nothing until that was answered: after a moment it pastes the nodes copied here instead
    try { text = await Promise.race([navigator.clipboard.readText(), new Promise((r) => setTimeout(() => r(""), 1200))]); } catch { text = ""; }
    let c = null;
    try { const j = JSON.parse(text); if (j && Array.isArray(j.nodes) && j.nodes.length && j.nodes.every((n) => n && n.id && n.kind)) c = { wf: j.wf || "", start: j.start || "", nodes: j.nodes.filter((n) => n.kind !== "start"), links: Array.isArray(j.links) ? j.links : [] }; } catch {}
    if (!c && text.trim() && !/^\s*[{[]/.test(text)) { wfAdd("step", after, { instruction: text.trim().slice(0, 4000) }); toast("Added a step with the copied text as its instruction."); return; }
    if (!c) { try { c = JSON.parse(localStorage.getItem(CLIP) || "null"); } catch { c = null; } }
    wfPaste(c, after);
  }
  document.addEventListener("pointerdown", (e) => { const m = $("#wf-plus-menu"); if (m && !m.contains(e.target)) m.remove(); }, true);

  const wfBounds = (w) => {
    const ns = w.nodes || [];
    return { w: Math.max(900, ...ns.map((n) => n.x + NW + 160)), h: Math.max(420, ...ns.map((n) => n.y + NH + 120)) };
  };
  // (2026-12-20) Fit fits the nodes themselves (not the empty room kept around them) in both directions, and stops at a size
  // that can still be read (0.55): a larger workflow then scrolls
  function wfFit(most = 1.2) {
    const c = $("#wf-canvas"), ns = WF.cur?.nodes || []; if (!c || !ns.length || !c.clientWidth) return;
    const w = Math.max(...ns.map((n) => n.x + NW)) + 60, h = Math.max(...ns.map((n) => n.y + NH)) + 110;
    WF.zoom = Math.max(0.55, Math.min(most, (c.clientWidth - 8) / w, (c.clientHeight - 8) / h));
    wfDiagramDraw();
    c.scrollLeft = 0; c.scrollTop = 0;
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
    const picked = (WF.cur.nodes || []).some((n) => WF.sel.has(n.id) && n.kind !== "start");   // Copy and Duplicate need a node picked (not Start)
    ["#wf-ncopy", "#wf-dup"].forEach((q) => { const b = $(q); if (b) b.disabled = !picked; });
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
    const plus = wfRO() ? null : wfPlusAt(w);
    svg.innerHTML = `<defs><marker id="wf-arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M0,0 L10,5 L0,10 z"/></marker></defs>
      <g class="wf-links">${links}</g><g class="wf-nodes">${nodes}</g>${plus ? `<g class="wf-plus" data-plus="${esc(plus.a.id)}" transform="translate(${plus.x},${plus.y})" tabindex="0" role="button" aria-label="Add a step or a condition after ${esc(plus.a.name || plus.a.id)}">
        <title>Add a step or a condition after ${esc(plus.a.name || plus.a.id)}</title><path class="wf-plus-stub" d="${plus.stub}"/><circle r="15"/><path class="wf-plus-x" d="M-6,0 H6 M0,-6 V6"/></g>` : ""}<path id="wf-temp" class="wf-temp" d=""/><rect id="wf-marq" class="wf-marq" width="0" height="0"/>`;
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
      const plus = e.target.closest("[data-plus]");
      if (plus) { if (!wfRO()) wfPlusMenu(plus.dataset.plus); return; }
      if (handle && !wfRO()) return wfDragLink(e, handle.dataset.handle);
      if (g) {
        const id = g.dataset.node;
        if (e.shiftKey || e.metaKey || e.ctrlKey) { WF.sel.has(id) ? WF.sel.delete(id) : WF.sel.add(id); WF.link = -1; wfDiagramDraw(); wfPanelDraw(); return; }
        if (!WF.sel.has(id)) { WF.sel = new Set([id]); WF.link = -1; wfDiagramDraw(); wfPanelDraw(); }
        if (!wfRO()) wfDragNodes(e, p);
        else { let said = false; wfTrack(e, (ev) => { const q = wfPoint(ev); if (!said && Math.hypot(q.x - p.x, q.y - p.y) > 6) { said = true; wfLockedSay(); } }, () => {}); }
        return;
      }
      if (lk) { WF.link = Number(lk.dataset.link); WF.sel.clear(); wfDiagramDraw(); wfPanelDraw(); return; }
      wfMarquee(e, p);
    });
    c.addEventListener("keydown", (e) => {
      const plus = e.target.closest?.("[data-plus]");
      if (plus && (e.key === "Enter" || e.key === " ")) { e.preventDefault(); if (!wfRO()) wfPlusMenu(plus.dataset.plus); return; }
      const g = e.target.closest?.("[data-node]"); if (g && e.key === "Enter") { WF.sel = new Set([g.dataset.node]); WF.link = -1; wfDiagramDraw(); wfPanelDraw(); } });
  }
  function wfTrack(e, move, up) {
    const id = e.pointerId, el = $("#wf-canvas");
    try { el.setPointerCapture(id); } catch {}
    WF.dragging = true;   // a save answered meanwhile doesn't swap the nodes being dragged (2026-12-25)
    const mv = (ev) => move(ev), fin = (ev) => { el.removeEventListener("pointermove", mv); el.removeEventListener("pointerup", fin); el.removeEventListener("pointercancel", fin); WF.dragging = false; up(ev); };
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
  // a new step or condition after `after` (the ＋'s node), else after the last node picked, else after the last node; it goes
  // right of that node. When that node already leads on (2026-12-20, owner) the new node goes in between: it takes over the
  // node's links onward and everything after it moves one column right. A condition with both ways used still gets it under
  // it, not linked. A new step's name is free ("New step 2"), since steps read each other's output by name.
  function wfAdd(kind, after, extra = {}) {
    if ((WF.cur.nodes || []).length >= 60) { toast("A workflow has at most 60 nodes."); return; }
    const w = WF.cur, last = (after && wfNode(after)) || (w.nodes || []).filter((n) => WF.sel.has(n.id)).pop() || (w.nodes || []).slice(-1)[0];
    const ways0 = last ? wfOnward(w, last) : [];
    const between = !!last && last.kind !== "condition" && ways0.length > 0;
    const full = !!last && last.kind === "condition" && ways0.length >= 2;
    const id = wfNewId(), x = last ? (full ? last.x : last.x + 230) : 60;
    let y = last ? (full ? last.y + 110 : last.y) : 160;
    const shift = between ? wfDownstream(w, ways0.map((l) => l.to), last.id) : new Set();
    if (!between) while ((w.nodes || []).some((o) => Math.abs(o.x - x) < NW && Math.abs(o.y - y) < NH + 20)) y += 110;
    const name = wfFreeName(kind === "step" ? "New step" : "Check");
    const n = kind === "step" ? { id, kind, name, x, y, instruction: "", groups: ["reading", "guides"], models: [], guides: [], inputs: [], output: [], pause_before: false, ...extra }
      : { id, kind, name, x, y, from: "", field: "", op: "is", value: "" };
    wfChange((wx) => {
      if (between) {
        (wx.nodes || []).forEach((o) => { if (shift.has(o.id)) o.x += 230; });
        wx.links = (wx.links || []).map((l) => l.from === last.id && !l.back ? { ...l, from: id } : l);
        wx.links.push({ from: last.id, to: id });
      }
      wx.nodes = [...(wx.nodes || []), n];
      const ways = last ? (wx.links || []).filter((l) => l.from === last.id) : [];
      if (between) { /* linked above */ }
      else if (last && last.kind !== "condition" && !ways.length) wx.links = [...(wx.links || []), { from: last.id, to: id }];
      else if (last?.kind === "condition" && ways.length < 2) { const used = ways.map((l) => l.when || "yes"); wx.links = [...(wx.links || []), { from: last.id, to: id, when: used.includes("yes") ? "no" : "yes" }]; }   // a condition's missing way
    });
    WF.sel = new Set([id]); WF.link = -1; wfDiagramDraw(); wfPanelDraw();
    if (full) toast(`${last.name || last.id} has its yes and no ways already, so the new ${kind} isn't linked yet: drag a node's ● handle onto it to link them.`);
  }
  // the nodes a run reaches from `from` (forward links), that sit right of `left`'s column: they move over for an inserted node
  function wfDownstream(w, from, left) {
    const lx = wfNode(left)?.x ?? -1, next = {}, seen = new Set(), todo = [...from];
    (w.links || []).forEach((l) => { if (!l.back) (next[l.from] = next[l.from] || []).push(l.to); });
    while (todo.length) { const t = todo.pop(); if (seen.has(t) || t === left) continue; seen.add(t); (next[t] || []).forEach((u) => todo.push(u)); }
    return new Set([...seen].filter((id) => (wfNode(id)?.x ?? -1) > lx));
  }
  function wfFreeName(name, taken = new Set()) {
    const names = new Set([...(WF.cur.nodes || []).map((n) => (n.name || "").toLowerCase()), ...taken]);
    if (!names.has(name.toLowerCase())) return name;
    const b = name.replace(/ \d+$/, ""); let i = 2; while (names.has(`${b} ${i}`.toLowerCase())) i++;
    return `${b} ${i}`;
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
    try { navigator.clipboard?.writeText(JSON.stringify(c, null, 2)).catch(() => {}); } catch {}   // (2026-12-20) on the computer's clipboard too: Paste from clipboard reads it here or in another studio
    toast(`Copied ${ns.length} node${ns.length === 1 ? "" : "s"}: ⌘V pastes them here or in another workflow.`);
    return c;
  }
  function wfPaste(c, after) {
    if (!c) { try { c = JSON.parse(localStorage.getItem(CLIP) || "null"); } catch { c = null; } }
    if (!c?.nodes?.length) { toast("Nothing copied yet: pick nodes and press ⌘C."); return; }
    if ((WF.cur.nodes || []).length + c.nodes.length > 60) { toast("A workflow has at most 60 nodes."); return; }
    // (2026-12-20) only links between copied nodes come along: one from a Start left out of the paste would point nowhere
    const got = new Set(c.nodes.map((n) => n.id)); c = { ...c, links: (c.links || []).filter((l) => got.has(l.from) && got.has(l.to)) };
    const map = {}, taken = new Set();
    c.nodes.forEach((n) => { map[n.id] = wfNewId(WF.cur, taken); taken.add(map[n.id]); });
    // an input from a node that wasn't copied: kept in the same workflow; in another one only Start's (its run inputs) is
    // kept, as this workflow's Start, since a node there with the same id is some other node
    const here = !c.wf || c.wf === WF.cur.id, myStart = (WF.cur.nodes || []).find((n) => n.kind === "start")?.id || "";
    const keep = (id) => map[id] || (here ? (wfNode(id) ? id : "") : id && id === c.start ? myStart : "");
    // steps read each other's output by name, so a copy whose name is taken gets the next free number ("Write 2")
    const named = new Set(), free = (name) => { const f = wfFreeName(name || "New step", named); named.add(f.toLowerCase()); return f; };
    // (2026-12-20) where the copies go: after `after` (the ＋'s node), else right below everything, so they never land on a node
    const a0 = after && wfNode(after), minX = Math.min(...c.nodes.map((n) => n.x || 0)), minY = Math.min(...c.nodes.map((n) => n.y || 0));
    const bottom = Math.max(0, ...(WF.cur.nodes || []).map((n) => n.y + NH));
    const ox = a0 ? a0.x + 230 - minX : Math.min(60, ...(WF.cur.nodes || []).map((n) => n.x)) - minX, oy = a0 ? a0.y - minY : bottom + 60 - minY;
    const ins = c.nodes.filter((n) => !c.links.some((l) => l.to === n.id && !l.back)), outs = c.nodes.filter((n) => !c.links.some((l) => l.from === n.id && !l.back));
    const chain = a0 && a0.kind !== "condition" && ins.length === 1 && outs.length === 1;   // one way in, one way out: it goes in between
    const onward = chain ? wfOnward(WF.cur, a0) : [], width = Math.max(...c.nodes.map((n) => n.x || 0)) - minX + 230;
    const shift = chain && onward.length ? wfDownstream(WF.cur, onward.map((l) => l.to), a0.id) : new Set();
    const ns = c.nodes.map((n) => {
      const m = { ...JSON.parse(JSON.stringify(n)), id: map[n.id], name: free(n.name || ""), x: Math.max(0, (n.x || 0) + ox), y: Math.max(0, (n.y || 0) + oy) };
      if (m.inputs) m.inputs = m.inputs.map((i) => ({ ...i, from: keep(i.from) })).filter((i) => i.from);
      if (m.kind === "condition") m.from = keep(m.from);
      return m;
    });
    wfChange((w) => {
      if (chain) {
        (w.nodes || []).forEach((o) => { if (shift.has(o.id)) o.x += width; });
        w.links = (w.links || []).map((l) => l.from === a0.id && !l.back ? { ...l, from: map[outs[0].id] } : l);
        w.links.push({ from: a0.id, to: map[ins[0].id] });
      } else if (a0 && a0.kind !== "condition" && !wfOnward(w, a0).length && ins.length) w.links = [...(w.links || []), { from: a0.id, to: map[ins[0].id] }];
      w.nodes = [...(w.nodes || []), ...ns]; w.links = [...(w.links || []), ...c.links.map((l) => ({ ...l, from: map[l.from], to: map[l.to] }))];
    });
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
    // (2026-12-20) a node that Start doesn't reach goes in a row under the diagram, from the left: one more column on the
    // right put it past the edge of the window on a long workflow
    const rows = {}, loose = [];
    (w.nodes || []).forEach((n) => { const c = col[n.id]; if (c == null) { loose.push(n); return; } const r = rows[c] = (rows[c] || 0) + 1; n.x = 60 + c * 230; n.y = 60 + (r - 1) * 110; });
    const under = 60 + Math.max(0, ...Object.values(rows)) * 110 + 30;
    loose.forEach((n, i) => { n.x = 60 + i * 230; n.y = under; });
  }

  // the diagram's keys, while the Diagram tab is open and nothing is being typed
  document.addEventListener("keydown", (e) => {
    if (!wfOn() || WF.tab !== "diagram" || !WF.cur || !$("#wf-svg") || e.defaultPrevented) return;
    if (e.target.closest?.("input, textarea, select, [contenteditable], dialog, .wf-plus-menu") || document.querySelector("dialog[open]")) return;   // (typing in the ＋ menu isn't a diagram key)
    const mod = e.metaKey || e.ctrlKey, k = e.key.toLowerCase();
    if (k === "escape") { WF.sel.clear(); WF.link = -1; wfDiagramDraw(); wfPanelDraw(); return; }
    if (mod && k === "a") { e.preventDefault(); WF.sel = new Set(WF.cur.nodes.map((n) => n.id)); WF.link = -1; wfDiagramDraw(); wfPanelDraw(); return; }
    if (mod && k === "c") { if (WF.sel.size) { e.preventDefault(); wfCopySel(); } return; }
    if (wfRO()) { if ((mod && (k === "v" || k === "d")) || k === "delete" || k === "backspace") { e.preventDefault(); wfChange(() => {}); } return; }
    if (mod && k === "v") { e.preventDefault(); wfPaste(); return; }
    if (mod && k === "d") { e.preventDefault(); const c = wfCopySel(); if (c) wfPaste(c); return; }
    if ((k === "delete" || k === "backspace") && (WF.sel.size || WF.link >= 0)) { e.preventDefault(); wfDeleteSel(); }
  });

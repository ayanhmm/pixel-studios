// Auto-pilot → Workflows: one workflow's editor (2026-12-19): its header (name, alerts, Details, Copy, Run), the
// Diagram and Chats tabs (like the video editor's), and saving: every change is saved half a second after it's made.
  async function wfLoad(id) {
    WF.loadingId = id;
    try { const r = await wfApi("GET", "/" + encodeURIComponent(id)); if (WF.loadingId === id) wfTake(r); }
    catch (e) { if (WF.loadingId === id) WF.cur = { id, error: e.message }; }
    if (WF.loadingId === id) WF.loadingId = "";
  }
  function wfTake(r) { WF.cur = r.workflow; WF.alerts = r.alerts || []; WF.runs = r.runs || []; WF.on = !!r.on; WF.ver = WF.savedVer = 0; }
  // read-only: Workflows are off, or it comes with the studio (Copy makes one to change)
  const wfRO = () => !WF.on || !!WF.cur?.built_in;
  const wfNode = (id) => (WF.cur?.nodes || []).find((n) => n.id === id);
  const wfAlertsOf = (id) => WF.alerts.filter((a) => a.node === id);

  function wfEditor(id, tab) {
    if (!WF.cur || WF.cur.id !== id) {
      if (WF.loadingId === id) return;
      WF.sel.clear(); WF.link = -1;
      if (WF.runFor !== id) { WF.run = ""; WF.runData = null; WF.combined = null; WF.nodeState = null; }
      $("#main").innerHTML = `${apSections("workflows")}<div class="card"><h2>Workflow</h2><div class="empty">Loading…</div></div>`; wireSections();
      wfLoad(id).then(() => { const p = wfParts(); if (wfOn() && p[2] === id) wfEditor(id, p[3] === "chats" ? "chats" : "diagram"); });
      return;
    }
    const w = WF.cur;
    if (w.error) { $("#main").innerHTML = `${apSections("workflows")}<div class="card"><h2>Workflow</h2><div class="err">${esc(w.error)}</div><a href="${esc(wfUrl())}" class="btn-link" id="wf-back">← Workflows</a></div>`; wireSections(); $("#wf-back").onclick = (e) => { e.preventDefault(); WF.cur = null; wfGo(""); }; return; }
    WF.tab = tab;
    // (2026-12-24, owner) a run has its own address: /autopilot/workflows/<id>/chats/<run id>
    const urlRun = tab === "chats" ? wfParts()[4] || "" : "";
    if (urlRun && urlRun !== WF.run) { WF.run = urlRun; WF.runData = null; WF.combined = null; WF.chatTab = "combined"; }
    const must = WF.alerts.filter((a) => a.level === "must").length, should = WF.alerts.length - must;
    $("#main").innerHTML = `${apSections("workflows")}<div class="wf-ed" data-shows="${esc(wfShows(id, tab, WF.run))}">
      <div class="wf-head"><a href="${esc(wfUrl())}" class="ghost small btn-link" id="wf-back" data-tip="All workflows">← Workflows</a>
        <h2 class="wf-title">${esc(w.name)}</h2>${w.built_in ? `<span class="badge">starter</span>` : ""}
        ${help("Diagram: add a step or a condition with the ＋ after the last node (or after the node you picked), drag a node's ● handle onto another node to link them, click a node or link to set it up on the right. A step is an Auto-pilot chat with only its tool groups, models and guides; it takes inputs from any earlier step and hands over the output fields you list (checked before the next step starts). A condition reads one earlier output and goes the yes or the no way. A send-back link goes to an earlier step, at most the times you set. ⏸ Pause before: the run waits for your OK. Copy and paste nodes with ⌘C and ⌘V (also into another workflow), ⌘D duplicates, Delete removes. Chats: every run, its steps' chats and one combined chat of them all.")}
        <span class="grow"></span><span class="muted wf-saved" id="wf-saved" aria-live="polite"></span>
        <button type="button" class="ghost small ${must ? "wf-al-must" : should ? "wf-al-should" : ""}" id="wf-alerts" data-tip="What this workflow's alerts say: red ones must be fixed before it can run">${must ? `⚠ ${must} to fix` : should ? `${should} alert${should === 1 ? "" : "s"}` : "✓ No alerts"}</button>
        ${wfRO() ? "" : `<button type="button" class="ghost small" id="wf-details" data-tip="Name, description and tags">Details</button>`}
        <button type="button" class="ghost small" id="wf-copy" ${WF.on ? "" : "disabled"} data-tip="Copy: a new workflow of your own with the same steps">⧉ Copy</button>
        ${w.built_in || !WF.on ? "" : `<button type="button" class="ghost small icon-only" id="wf-del" aria-label="Delete this workflow" data-tip="Delete (its runs stay in the history)">🗑</button>`}
        <button type="button" class="small" id="wf-run" ${WF.on && !must ? "" : "disabled"} data-tip="${wfRunTip()}">▶ Run</button></div>
      ${w.built_in ? `<div class="wf-note muted">This workflow comes with the studio, so it can't be changed: press ⧉ Copy to make one of your own from it.</div>` : !WF.on ? `<div class="wf-note muted">Workflows are off (Site Settings → Auto-pilot → Workflows): you can look, not change or run.</div>` : ""}
      ${w.description ? `<div class="muted wf-head-desc">${esc(w.description)}</div>` : ""}
      ${tabBar([["diagram", "Diagram"], ["chats", `Chats${WF.runs.length ? ` <span class="muted">${WF.runs.length}</span>` : ""}`]], tab, { attr: "wftab", cls: "re-btabs wf-tabs", label: "Workflow" })}
      <div id="wf-body"></div></div>`;
    wireSections();
    $("#wf-back").onclick = async (e) => { e.preventDefault(); if (!(await wfFlush())) return; WF.cur = null; wfGo(""); };
    $$("[data-wftab]").forEach((b) => b.onclick = () => wfGo(`${w.id}/${b.dataset.wftab}${b.dataset.wftab === "chats" && WF.run ? "/" + WF.run : ""}`, true));
    $("#wf-alerts").onclick = () => { if (WF.tab !== "diagram") { wfGo(`${w.id}/diagram`, true); } WF.sel.clear(); WF.link = -1; WF.showAlerts = true; wfDiagramDraw(); wfPanelDraw(); };
    $("#wf-details") && ($("#wf-details").onclick = () => wfDetails());
    $("#wf-copy").onclick = async () => { if (await wfFlush()) wfCopy(WF.cur || w); };
    $("#wf-del") && ($("#wf-del").onclick = () => wfDelete(w));
    $("#wf-run").onclick = async () => { if (await wfFlush()) wfRunDialog(w.id); };
    wfSavedNote();
    if (tab === "chats") wfChatsDraw(); else wfDiagramFrame();
  }
  // (2026-12-25) the panel was drawn again half a second after each change, so a button pressed just then did nothing. Now a
  // press is waited for, and nothing is drawn again when the saved copy says the same.
  document.addEventListener("pointerdown", () => { WF.down = true; }, true);
  ["pointerup", "pointercancel"].forEach((ev) => document.addEventListener(ev, () => setTimeout(() => { WF.down = false; }), true));
  addEventListener("blur", () => { WF.down = false; });
  const wfSame = (a, b) => {
    const plain = (v) => Array.isArray(v) ? v.map(plain) : v && typeof v === "object" ? Object.fromEntries(Object.keys(v).sort().filter((k) => v[k] !== undefined).map((k) => [k, plain(v[k])])) : v;
    const of = (w) => JSON.stringify(plain([w.name, w.description, w.tags, w.inputs, w.nodes, w.links]));
    return of(a) === of(b);
  };
  function wfSavedNote(text) {
    const el = $("#wf-saved"); if (!el) return;
    el.textContent = text != null ? text : WF.saving || WF.ver !== WF.savedVer ? "Saving…" : WF.cur?.updated && !WF.cur.built_in ? `Saved ${wfWhen(WF.cur.updated)}` : "";
  }
  function wfDetails() {
    const w = WF.cur;
    modal(`<h2>Workflow details</h2><label>Name</label><input name="name" maxlength="80" required value="${esc(w.name)}">
      <label>Description</label><textarea name="description" rows="3" maxlength="2000">${esc(w.description || "")}</textarea>
      <label>Tags</label><input name="tags" value="${esc((w.tags || []).join(", "))}" placeholder="comma between">
      <div class="row" style="margin-top:14px;justify-content:flex-end;gap:6px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="ok">Save</button></div>`, (fd) => {
      wfChange(() => { w.name = String(fd.get("name")).trim(); w.description = String(fd.get("description")).trim(); w.tags = tagsOf(fd.get("tags")); }, { now: true });
      setTimeout(() => wfEditor(w.id, WF.tab), 0);
    });
  }

  // ---------------------------------------------------------------- changes and saving
  // fn changes WF.cur in place; the diagram (and the panel, unless it's being typed in) are drawn again and the workflow is
  // saved half a second later. The server's cleaned copy replaces this one only if nothing changed meanwhile.
  function wfChange(fn, { now = false, panel = true } = {}) {
    if (wfRO()) { toast(WF.cur?.built_in ? "This one comes with the studio: Copy it to change it." : "Workflows are off: turn them on in Site Settings → Auto-pilot → Workflows."); return; }
    fn(WF.cur);
    WF.ver = (WF.ver || 0) + 1; WF.dirty = WF.cur;   // saved even if the page moves on before the timer
    wfDiagramDraw(); if (panel) wfPanelDraw(); wfSavedNote();
    clearTimeout(WF.saveTimer); WF.saveTimer = setTimeout(wfSave, now ? 0 : 500);
  }
  async function wfSave() {
    if (WF.saving) { clearTimeout(WF.saveTimer); WF.saveTimer = setTimeout(wfSave, 300); return; }
    const w = WF.dirty || WF.cur, ver = WF.ver; if (!w || ver === WF.savedVer) return;
    WF.saving = true; wfSavedNote();
    try {
      const r = await wfApi("POST", "/" + encodeURIComponent(w.id), { name: w.name, description: w.description, tags: w.tags, inputs: w.inputs, nodes: w.nodes, links: w.links });
      while (WF.down) await new Promise((r2) => setTimeout(r2, 30));   // a button being pressed is let go first
      if (WF.dirty === w && WF.ver === ver) WF.dirty = null;
      if (WF.cur !== w) return;   // another workflow is open now: its own counts stay as they are
      const was = JSON.stringify(WF.alerts); WF.savedVer = ver; WF.alerts = r.alerts || []; WF.runs = r.runs || WF.runs; WF.list = null;
      // the server's cleaned copy takes over only when nothing changed meanwhile and nothing is being typed (the panel's
      // fields write into the nodes they were drawn for), and only when it differs: then the panel stays as it is
      const al = JSON.stringify(r.alerts || []), same = al === was && wfSame(w, r.workflow);
      if (!same && WF.ver === ver && !wfPanelTyping() && !WF.dragging) { const keepSel = [...WF.sel]; WF.cur = r.workflow; WF.sel = new Set(keepSel.filter((id) => wfNode(id))); if (WF.link >= (WF.cur.links || []).length) WF.link = -1; }
      else w.updated = r.workflow.updated;
      wfAlertsButton(); if (!WF.dragging) wfDiagramDraw(); if (!same && !wfPanelTyping()) wfPanelDraw();
      wfSavedNote();
    } catch (e) { if (WF.cur === w) wfSavedNote(`Not saved: ${e.message}`); }   // (said beside the header: a half-typed field name shouldn't pop up a message per key; the next change, Run, Copy or ← tries again)
    finally { WF.saving = false; }
  }
  // a change not saved yet is saved now (before a run starts, a copy is made, or the page moves on); false: it couldn't be
  async function wfFlush() {
    if (WF.ver !== WF.savedVer || WF.saving) { clearTimeout(WF.saveTimer); while (WF.saving) await new Promise((r) => setTimeout(r, 50)); await wfSave(); }
    if (WF.cur && !wfRO() && WF.ver !== WF.savedVer) { toast($("#wf-saved")?.textContent || "Your last change isn't saved yet."); return false; }
    return true;
  }
  function wfAlertsButton() {
    const b = $("#wf-alerts"); if (!b) return;
    const must = WF.alerts.filter((a) => a.level === "must").length, should = WF.alerts.length - must;
    b.className = `ghost small ${must ? "wf-al-must" : should ? "wf-al-should" : ""}`;
    b.textContent = must ? `⚠ ${must} to fix` : should ? `${should} alert${should === 1 ? "" : "s"}` : "✓ No alerts";
    $$("#wf-run, #wf-run2").forEach((run) => { run.disabled = !WF.on || !!must; run.dataset.tip = wfRunTip(); });
  }
  // (2026-12-20) the editor's two Run buttons (header, Chats tab) and a card's: off while a red alert stands
  const wfMust = () => (WF.alerts || []).filter((a) => a.level === "must").length;
  const wfRunTip = (must = wfMust()) => !WF.on ? "Turn Workflows on first (Site Settings → Auto-pilot → Workflows)" : must ? "Fix the red alerts first" : "Start a run";
  const wfPanelTyping = () => { const p = $("#wf-panel"), a = document.activeElement; return !!(p && a && p.contains(a) && a.matches("input, textarea, select")); };

  // a new node's id: n and a number not used yet
  function wfNewId(w = WF.cur, taken = new Set()) {
    const have = new Set([...(w.nodes || []).map((n) => n.id), ...taken]);
    let i = (w.nodes || []).length + 1; while (have.has("n" + i)) i++;
    return "n" + i;
  }

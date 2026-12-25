// Auto-pilot → Workflows (2026-12-19, owner): saved chains of Auto-pilot steps. This file: the shared state, addresses,
// the cards page (search, Filters, Sort, Contents, Create), the New workflow and Run pop-ups. The editor is
// workflow-editor.js (Diagram and Chats tabs), its diagram workflow-diagram.js, its right panel workflow-panel.js and
// the runs workflow-chats.js. Routes: /api/autopilot/workflows… (server/web/WorkflowRoutes.java).
  const WF = { list: null, on: false, listAt: 0, cur: null, alerts: [], runs: [], sel: new Set(), link: -1, run: "", runData: null, combined: null, chatTab: "combined",
    saveTimer: 0, saving: false, pending: null, pollTimer: 0, zoom: 1, loadingId: "" };
  const wfApi = (method, path, body) => api(method, "/workflows" + path, body);
  // the Workflows section: /autopilot/workflows[/<id>[/diagram|/chats]]; a link clicked in the page may arrive as one
  // encoded part (workflows%2F<id>), so the address is read from its parts
  const wfOn = () => view.page === "autopilot" && String(view.reelId || "").split("/")[0] === "workflows";
  const wfParts = () => location.pathname.split("/").slice(1).flatMap((x) => decodeURIComponent(x).split("/")).filter(Boolean);
  const wfUrl = (rest = "") => "/autopilot/workflows" + (rest ? "/" + rest.split("/").map(encodeURIComponent).join("/") : "");
  function wfGo(rest = "", replace = false) {
    const to = wfUrl(rest);
    if (location.pathname !== to) history[replace ? "replaceState" : "pushState"](null, "", to);
    view = parseHash(); window.scrollTo(0, 0); render();
  }
  const WF_TYPES = [["text", "Text"], ["number", "Number"], ["boolean", "Yes / no"], ["list", "List"], ["id", "Id (of a video, project, picture…)"]];
  const wfWhen = (iso) => iso ? new Date(iso).toLocaleString([], { dateStyle: "medium", timeStyle: "short" }) : "";
  const RUN_STATES = { running: "Running", waiting: "Waits for you", done: "Done", stopped: "Stopped", failed: "Stopped at a gate" };
  const runBadge = (r) => r ? `<span class="badge wf-st-${esc(r.state)}" data-tip="${esc(r.status || "")}">${esc(RUN_STATES[r.state] || r.state)}</span>` : "";
  if (typeof cardFields === "function") cardFields("workflows", [["desc", "Description"], ["steps", "Steps"], ["tags", "Tags"], ["alerts", "Alerts"], ["run", "Last run"], ["created", "Created time", true]]);

  async function wfLoadList() {
    const r = await wfApi("GET", "");
    WF.list = r.workflows || []; WF.on = !!r.on; WF.listAt = Date.now();
  }
  function wfPage() {
    if (!AP.st) { $("#main").innerHTML = `${apSections("workflows")}<div class="card"><h2>Workflows</h2><div class="empty">Loading…</div></div>`; wireSections(); loadState(); return; }
    const parts = wfParts();
    if (parts.length > 2 && /%2F/i.test(location.pathname)) history.replaceState(null, "", wfUrl(parts.slice(2).join("/")));   // a link's one-part address, made plain
    const id = parts[2] || "", tab = parts[3] === "chats" ? "chats" : "diagram";
    if (!id) { WF.cur = null; return wfCards(); }
    if (wfStays(id, tab, parts[4] || "")) return;
    return wfEditor(id, tab);
  }

  // (2026-12-25) the studio draws the page again whenever anything in it changes (a picture that's done, a chat at work): an
  // editor already showing this workflow, tab and run stays as it is. Drawing it from nothing closed the ＋ menu, let go of
  // a node being dragged, left the keys (⌘C, Delete) dead and moved the chat back to its top.
  function wfStays(id, tab, run) {
    const ed = $("#main .wf-ed");
    if (!ed || WF.cur?.id !== id || WF.cur.error || ed.dataset.shows !== wfShows(id, tab, run || (tab === "chats" ? WF.run : ""))) return false;
    if (tab === "diagram" && WF.picks !== wfPicks() && !$("#wf-panel")?.contains(document.activeElement)) wfPanelDraw();
    return true;
  }
  // what the panel's Tools tab lists: it's drawn again only when one of these changed
  const wfPicks = () => JSON.stringify([(AP.st?.groups || []).map((g) => [g.id, g.installed]), (AP.st?.models || []).map((m) => [m.pm, m.label, m.ready]), (S.guides || []).map((g) => [g.id, g.title])]);
  const wfShows = (id, tab, run) => [id, tab, tab === "chats" ? run : "", WF.on].join("|");

  // ---------------------------------------------------------------- the cards page
  function wfCards() {
    if (!WF.list || Date.now() - WF.listAt > 4000) {
      if (!WF.list) { $("#main").innerHTML = `${apSections("workflows")}<div class="card"><h2>Workflows</h2><div class="empty">Loading…</div></div>`; wireSections(); }
      wfLoadList().then(() => { if (wfOn() && !wfParts()[2]) wfCardsDraw(); }, (e) => toast(e.message));
      if (!WF.list) return;
    }
    wfCardsDraw();
  }
  const WF_SHOW = [["", "All workflows"], ["mine", "Yours"], ["starter", "Come with the studio"], ["alerts", "With alerts"]];
  function wfCardsDraw() {
    const all = WF.list || [], tag = prefs.wfTag || "", show = prefs.wfShow || "", st = (RUN_STATES[prefs.wfStatus] || prefs.wfStatus === "never") ? prefs.wfStatus : "";
    const tags = [...new Set(all.flatMap((w) => w.tags || []))].sort();
    const list = sortList("wf", all.filter((w) => (!tag || (w.tags || []).includes(tag)) && (show !== "mine" || !w.built_in) && (show !== "starter" || w.built_in)
      && (show !== "alerts" || w.alerts.must || w.alerts.should) && (!st || (st === "never" ? !w.last_run : w.last_run?.state === st)) && matches("wf", [w.name, w.description, ...(w.tags || []), ...(w.steps || [])].join(" "))));
    const card = (w) => `<div class="wf-card" data-wf="${esc(w.id)}" tabindex="0" role="link" aria-label="Open ${esc(w.name)}">
        <div class="wf-card-top"><a class="wf-name" href="${esc(wfUrl(w.id))}">${esc(w.name)}</a>${w.built_in ? `<span class="badge" data-tip="Comes with the studio: Copy it to change it">starter</span>` : ""}
          <span class="ct-wrap" data-ct="alerts">${w.alerts.must ? `<span class="badge failed" data-tip="${w.alerts.must} must be fixed before it can run">⚠ ${w.alerts.must}</span>` : ""}${w.alerts.should ? `<span class="badge waiting" data-tip="${w.alerts.should} worth a look">${w.alerts.should}</span>` : ""}</span></div>
        ${w.description ? `<div class="muted wf-desc" data-ct="desc">${esc(w.description)}</div>` : ""}
        <div class="wf-steps" data-ct="steps">${(w.steps || []).length ? (w.steps || []).map(esc).join(" → ") : `<span class="muted">No steps yet</span>`}</div>
        ${(w.tags || []).length ? `<div class="wf-tags" data-ct="tags">${w.tags.map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("")}</div>` : ""}
        <div class="muted wf-last" data-ct="run">${w.last_run ? `Last run ${runBadge(w.last_run)} ${esc(wfWhen(w.last_run.started))}` : "Not run yet"}</div>${ctWhen(w)}
        <div class="wf-acts"><button type="button" class="small" data-wf-run ${WF.on && !w.alerts.must ? "" : "disabled"} data-tip="${!WF.on ? "Turn Workflows on first (Site Settings → Auto-pilot → Workflows)" : w.alerts.must ? "Fix the red alerts first: open it to see them" : "Start a run: each step is an Auto-pilot chat of its own"}">▶ Run</button>
          <button type="button" class="ghost small" data-wf-edit data-tip="${w.built_in ? "Open it (to change it, Copy it first)" : "Open the editor"}">✎ ${w.built_in ? "Open" : "Edit"}</button>
          <button type="button" class="ghost small icon-only" data-wf-copy ${WF.on ? "" : "disabled"} aria-label="Copy ${esc(w.name)}" data-tip="Copy: a new workflow of your own with the same steps">⧉</button>
          ${w.built_in ? "" : `<button type="button" class="ghost small icon-only" data-wf-del aria-label="Delete ${esc(w.name)}" data-tip="Delete (its runs stay in the history)">🗑</button>`}</div></div>`;
    $("#main").innerHTML = `${apSections("workflows")}<div class="card nofold" id="wf-lib">
      <div class="row between"><h3>Workflows ${help("A workflow chains Auto-pilot steps: each step is a chat of its own with only the tools, models and guides you give it, and it hands a checked output (the fields you list) to the steps after it. Steps can branch on a condition, run side by side, send work back to an earlier step a set number of times, and wait for your OK. Make one with ＋, or copy “Make a video”. Each card has its own address; Run starts it, and its runs are under the editor's Chats tab. Alerts say what to fix: a red one stops a run.")}</h3>
        <span class="row" style="gap:8px"><span class="muted" style="font-size:12px" data-tip="${all.length} workflow${all.length === 1 ? "" : "s"}">${resultsCount(list.length)}</span>
          <button type="button" class="small" id="wf-new" ${WF.on ? "" : "disabled"} data-tip="New workflow: a name, a description and tags; then the editor">＋ New workflow</button></span></div>
      ${WF.on ? "" : `<div class="card wf-off"><b>Workflows are off.</b> <span class="muted">Turn them on to make, change and run workflows. Until then you can look at them here.</span>
        <div style="margin-top:8px"><button type="button" class="small" id="wf-turn-on">Turn on Workflows</button> <button type="button" class="ghost small" id="wf-settings">Site Settings → Workflows</button></div></div>`}
      <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><span class="grow"></span>${searchBox("wf", "Search workflows, steps, tags…")}
        <select id="wf-show" aria-label="Show">${WF_SHOW.map(([k, l]) => `<option value="${k}" ${k === show ? "selected" : ""}>${l}</option>`).join("")}</select>
        <select id="wf-status" aria-label="Status" data-tip="Status: how its last run ended"><option value="">Any status</option>${Object.entries(RUN_STATES).map(([k, l]) => `<option value="${k}" ${k === st ? "selected" : ""}>Last run: ${esc(l)}</option>`).join("")}<option value="never" ${st === "never" ? "selected" : ""}>Not run yet</option></select>
        <select id="wf-tag" aria-label="Tag"><option value="">All tags</option>${tags.map((t) => `<option ${t === tag ? "selected" : ""}>${esc(t)}</option>`).join("")}</select>${sortSelect("wf", all)}</div>
      <div class="wf-grid" data-ct-page="workflows">${list.map(card).join("") || emptyBox(all.length ? NOTHING : "No workflows yet: press ＋ New workflow, or copy “Make a video”.")}</div></div>`;
    wireSections();
    $("#wf-new").onclick = () => wfNew();
    $("#wf-turn-on") && ($("#wf-turn-on").onclick = () => wfSetOn(true));
    $("#wf-settings") && ($("#wf-settings").onclick = () => siteSettings({ group: "autopilot", sub: "Workflows" }));
    $("#wf-show").onchange = (e) => { prefs.wfShow = e.target.value; savePrefs(); wfCardsDraw(); };
    $("#wf-tag").onchange = (e) => { prefs.wfTag = e.target.value; savePrefs(); wfCardsDraw(); };
    $("#wf-status").onchange = (e) => { prefs.wfStatus = e.target.value; savePrefs(); wfCardsDraw(); };   // (2026-12-19, owner) a Status filter
    $$("[data-wf]").forEach((c) => {
      const w = all.find((x) => x.id === c.dataset.wf); if (!w) return;
      const open = (e) => { e.preventDefault(); e.stopPropagation(); wfGo(w.id); };
      c.onclick = (e) => { if (!e.target.closest("button")) open(e); };
      c.onkeydown = (e) => { if (e.key === "Enter" && e.target === c) open(e); };
      $("[data-wf-run]", c).onclick = () => wfRunDialog(w.id);
      $("[data-wf-edit]", c).onclick = (e) => open(e);
      $("[data-wf-copy]", c).onclick = () => wfCopy(w);
      $("[data-wf-del]", c) && ($("[data-wf-del]", c).onclick = () => wfDelete(w));
    });
  }

  // ---------------------------------------------------------------- on and off, new, copy, delete
  async function wfSetOn(on) {
    try {
      await api("POST", "/settings", { workflows: !!on });
      await loadState(false); WF.list = null; WF.on = !!on;
      toast(on ? "Workflows are on" : "Workflows are off (the ones you made stay)");
      if (wfOn()) wfPage();
      if (typeof ssPanelsRedraw === "function") ssPanelsRedraw();
    } catch (e) { toast(e.message); }
  }
  const tagsOf = (t) => String(t || "").split(",").map((x) => x.trim().toLowerCase()).filter(Boolean).slice(0, 20);
  function wfNew() {
    modal(`<h2>New workflow</h2><label>Name</label><input name="name" maxlength="80" required placeholder="Weekly explainer">
      <label>Description</label><textarea name="description" rows="3" maxlength="2000" placeholder="What it makes, and when to use it"></textarea>
      <label>Tags</label><input name="tags" placeholder="explainer, weekly (comma between)">
      <div class="row" style="margin-top:14px;justify-content:flex-end;gap:6px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="ok">Create</button></div>`, async (fd) => {
      try {
        const r = await wfApi("POST", "", { name: fd.get("name"), description: fd.get("description"), tags: tagsOf(fd.get("tags")) });
        WF.list = null; wfGo(r.workflow.id);
      } catch (e) { toast(e.message); return false; }
    });
  }
  async function wfCopy(w) {
    try { const r = await wfApi("POST", "", { from: w.id }); WF.list = null; toast(`Copied: “${r.workflow.name}”`); wfGo(r.workflow.id); }
    catch (e) { toast(e.message); }
  }
  async function wfDelete(w) {
    if (!confirm(`Delete the workflow “${w.name}”? Its runs stay in the history; the add-on keeps the file in its deleted folder.`)) return;
    try { await wfApi("DELETE", "/" + encodeURIComponent(w.id)); WF.list = null; toast("Deleted."); if (wfParts()[2]) wfGo(""); else wfCards(); }
    catch (e) { toast(e.message); }
  }

  // ---------------------------------------------------------------- Run: the run's inputs, then the run's Chats tab
  const inputField = (f) => {
    const n = `in_${esc(f.name)}`, lab = `<label>${esc(f.name)}${f.required ? " *" : ""}${f.description ? ` <span class="muted" style="font-weight:400">${esc(f.description)}</span>` : ""}</label>`;
    if (f.type === "boolean") return `<label class="check"><input type="checkbox" name="${n}"> ${esc(f.name)}${f.description ? ` <span class="muted">${esc(f.description)}</span>` : ""}</label>`;
    if (f.type === "text") return lab + `<textarea name="${n}" rows="3" ${f.required ? "required" : ""}></textarea>`;
    if (f.type === "list") return lab + `<textarea name="${n}" rows="3" placeholder="One per line" ${f.required ? "required" : ""}></textarea>`;
    return lab + `<input name="${n}" ${f.type === "number" ? `type="number" step="any"` : ""} ${f.required ? "required" : ""}>`;
  };
  async function wfRunDialog(id) {
    let w, alerts;
    try { const r = await wfApi("GET", "/" + encodeURIComponent(id)); w = r.workflow; alerts = r.alerts || []; } catch (e) { toast(e.message); return; }
    const must = alerts.filter((a) => a.level === "must");
    if (must.length) { toast(`Fix its ${must.length} red alert${must.length === 1 ? "" : "s"} first: ${must[0].text}`); WF.cur = null; wfGo(id); return; }
    const ins = w.inputs || [];
    modal(`<h2>Run “${esc(w.name)}”</h2><div class="muted" style="font-size:12px">Each step runs as an Auto-pilot chat of its own, with only its tools.${(w.nodes || []).some((n) => n.pause_before) ? " Steps marked ⏸ wait for your OK before they start." : ""}</div>
      ${ins.length ? ins.map(inputField).join("") : `<div class="muted" style="margin-top:8px">This workflow takes no inputs.</div>`}
      <div class="row" style="margin-top:14px;justify-content:flex-end;gap:6px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="ok">▶ Run</button></div>`, async (fd) => {
      const inputs = {};
      for (const f of ins) {
        const v = fd.get("in_" + f.name);
        if (f.type === "boolean") inputs[f.name] = v === "on";
        else if (v == null || String(v).trim() === "") continue;
        else if (f.type === "number") inputs[f.name] = Number(v);
        else if (f.type === "list") inputs[f.name] = String(v).split("\n").map((x) => x.trim()).filter(Boolean);
        else inputs[f.name] = String(v).trim();
      }
      try {
        const r = await wfApi("POST", `/${encodeURIComponent(id)}/run`, { inputs });
        WF.list = null; WF.run = r.run.id; WF.runData = null; WF.combined = null; WF.chatTab = "combined";
        if (WF.cur?.id === id) WF.runs = [r.run, ...(WF.runs || []).filter((x) => x.id !== r.run.id)];   // the editor's Chats list shows it at once
        toast("Started."); askNotices(); wfGo(`${id}/chats/${r.run.id}`);
      } catch (e) { toast(e.message); return false; }
    });
  }

  // ---------------------------------------------------------------- Site Settings → Auto-pilot → Workflows, and ⌘⇧U
  // (2026-12-19) off by default (a big feature is opt-in): the switch, and how many steps of one run may work at once
  function wfSettingsHtml() {
    const s = AP.st.settings;
    return `<label class="ap-switch"><input type="checkbox" id="wf-set-on" ${s.workflows ? "checked" : ""}> Workflows ${help("Chains of Auto-pilot steps you make on the Auto-pilot page's Workflows section: each step a chat with its own tools, models and guides, handing a checked output to the next. Off: the section shows the workflows but can't change or run them, and Auto-pilot's workflow tools say they're off. ⌘⇧U turns it on or off.")}</label>
      <div class="ap-kv" style="margin-top:10px"><span>Steps at once ${help("How many steps of one run may work at the same time when the diagram runs them side by side (1–4). More is faster but uses more of your models' limits.")}</span><input type="number" id="wf-set-par" min="1" max="4" value="${s.workflow_steps_at_once || 2}" style="width:70px" ${s.workflows ? "" : "disabled"}></div>
      <button type="button" class="ghost small" id="wf-set-open" style="margin-top:10px">Open Workflows</button>`;
  }
  function wfSettingsWire(box) {
    $("#wf-set-on", box).onchange = async (e) => { await wfSetOn(e.target.checked); const p = $("#wf-set-par", box); if (p) p.disabled = !AP.st?.settings?.workflows; };
    $("#wf-set-par", box).onchange = async (e) => {
      const v = Math.round(+e.target.value);
      if (!(v >= 1 && v <= 4)) { toast("Steps at once is 1 to 4."); e.target.value = AP.st.settings.workflow_steps_at_once || 2; return; }
      try { await api("POST", "/settings", { workflow_steps_at_once: v }); await loadState(false); toast(`Up to ${v} step${v === 1 ? "" : "s"} of a run at once`); } catch (err) { toast(err.message); }
    };
    $("#wf-set-open", box).onclick = () => { if ($("#modal").open) $("#modal").close(); go("autopilot"); wfGo(""); };
  }
  if (typeof SITE_SETTINGS !== "undefined" && !SITE_SETTINGS.some((x) => x.id === "ap-workflows"))
    SITE_SETTINGS.push({ id: "ap-workflows", group: "autopilot", sub: "Workflows", key: "⌘⇧U", when: () => agentsOn(),
      panel: { load: () => (AP.st?.settings ? Promise.resolve() : loadState(false)), render: () => (AP.st?.settings ? wfSettingsHtml() : `<div class="muted">Not loaded yet.</div>`), wire: (box) => { if (AP.st?.settings) { wfSettingsWire(box); a11y(box); } } } });
  // the core's ⌘⇧U shortcut calls this (settings/menu.js)
  ADDONS["agent-autopilot"].toggleWorkflows = async () => {
    if (!AP.st?.settings) await loadState(false);
    await wfSetOn(!AP.st.settings.workflows);
  };

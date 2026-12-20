// Auto-pilot → Workflows → Chats (2026-12-19): the workflow's runs, newest first; for the picked run its steps (with OK
// for a step that waits for you, Stop, Run again), one combined chat of every step and each step's own chat with what
// it did. A step's chat opens in Agent Chat to answer it or carry it on. The page asks again every few seconds while
// the run goes on.
  const NODE_STATES = { pending: "Not yet", working: "Working", approval: "Waits for your OK", done: "Done", failed: "Stopped at a gate", stopped: "Stopped", skipped: "Skipped" };
  const RUN_LIVE = (s) => s === "running" || s === "waiting";

  async function wfRunLoad(id) {
    const [r, c] = await Promise.all([wfApi("GET", "/runs/" + encodeURIComponent(id)), wfApi("GET", `/runs/${encodeURIComponent(id)}/combined`)]);
    if (WF.run !== id) return;
    WF.runData = r; WF.combined = c; WF.runFor = WF.cur?.id;
    const row = WF.runs.find((x) => x.id === id); if (row) Object.assign(row, c.run);
    WF.nodeState = Object.fromEntries(Object.entries(r.run.nodes || {}).map(([k, v]) => [k, v.state]));
  }
  function wfPoll() {
    clearTimeout(WF.pollTimer);
    const live = RUN_LIVE(WF.runData?.run?.state);
    if (!live) return;
    WF.pollTimer = setTimeout(async () => {
      if (!wfOn() || WF.tab !== "chats" || !WF.run || document.hidden) { if (wfOn() && WF.tab === "chats") wfPoll(); return; }
      const keep = $("#wf-log")?.scrollTop, atEnd = wfLogAtEnd();
      try { await wfRunLoad(WF.run); } catch { /* the next try */ }
      if (wfOn() && WF.tab === "chats") { wfRunDraw(); const l = $("#wf-log"); if (l) l.scrollTop = atEnd ? l.scrollHeight : keep; }
      wfPoll();
    }, WF.runData?.run?.state === "waiting" ? 6000 : 2500);
  }
  const wfLogAtEnd = () => { const l = $("#wf-log"); return !l || l.scrollHeight - l.scrollTop - l.clientHeight < 40; };

  function wfChatsDraw() {
    const runs = WF.runs || [];
    if (!WF.run && runs.length) WF.run = runs[0].id;
    $("#wf-body").innerHTML = `<div class="wf-runs-split"><nav class="wf-runs card nofold" aria-label="Runs">
        <div class="side-title">Runs ${help("Every run of this workflow, newest first. A run keeps a copy of the workflow as it was when it started, so changing the diagram doesn't change a run that's going on.")}</div>
        ${runs.length ? runs.map((r) => `<button type="button" class="wf-runrow${r.id === WF.run ? " on" : ""}" data-run="${esc(r.id)}">${runBadge(r)}<span class="muted">${esc(wfWhen(r.started))}</span></button>`).join("") : `<div class="muted">No runs yet.</div>`}
        <button type="button" class="small" id="wf-run2" style="margin-top:8px" ${WF.on && !wfMust() ? "" : "disabled"} data-tip="${wfRunTip()}">▶ Run</button></nav>
      <section class="wf-run card nofold" id="wf-run-box">${runs.length ? `<div class="empty">Loading…</div>` : emptyBox("No runs yet: press ▶ Run. Each step's chat, and one combined chat of them all, show here.")}</section></div>`;
    $$("[data-run]").forEach((b) => b.onclick = () => { WF.run = b.dataset.run; WF.runData = null; WF.combined = null; WF.chatTab = "combined"; wfChatsDraw(); });
    $("#wf-run2").onclick = async () => { if (await wfFlush()) wfRunDialog(WF.cur.id); };
    if (!WF.run) return;
    const id = WF.run;
    if (WF.runData?.run?.id === id) { wfRunDraw(); wfPoll(); return; }
    wfRunLoad(id).then(() => { if (wfOn() && WF.tab === "chats" && WF.run === id) { wfRunDraw(); const l = $("#wf-log"); if (l) l.scrollTop = l.scrollHeight; wfPoll(); } },
      (e) => { const b = $("#wf-run-box"); if (b) b.innerHTML = `<div class="err">${esc(e.message)}</div>`; });
  }

  function wfRunDraw() {
    const box = $("#wf-run-box"), d = WF.runData; if (!box || !d) return;
    const r = d.run, snap = r.snapshot || {}, states = r.nodes || {}, log = WF.combined?.log || [];
    const steps = (snap.nodes || []).filter((n) => n.kind !== "start");
    $$("[data-run]").forEach((b) => { const row = WF.runs.find((x) => x.id === b.dataset.run); if (row) b.firstElementChild.outerHTML = runBadge(row); });
    const chip = (n) => {
      const s = states[n.id] || {}, st = s.state || "pending", chats = s.chats || [];
      return `<div class="wf-chip st-${esc(st)}"><span class="wf-chip-name">${esc(n.name || n.id)}</span><span class="muted">${esc(NODE_STATES[st] || st)}${(s.tries || 0) > 1 ? ` · try ${s.tries}` : ""}</span>
        ${st === "approval" ? `<button type="button" class="small" data-ok="${esc(n.id)}" data-tip="Start this step now">OK, start it</button>` : ""}
        ${chats.length && n.kind === "step" ? `<button type="button" class="ghost small" data-tab="${esc(n.id)}">Chat</button>` : ""}</div>`;
    };
    const tabs = [["combined", "Combined"], ...steps.filter((n) => (states[n.id]?.chats || []).length).map((n) => [n.id, esc(n.name || n.id)])];
    if (!tabs.some(([k]) => k === WF.chatTab)) WF.chatTab = "combined";
    const shown = WF.chatTab === "combined" ? log : log.filter((l) => l.node === WF.chatTab);
    const cur = states[WF.chatTab] || {}, cid = cur.chat || (cur.chats || []).slice(-1)[0], ci = cid && d.chats?.[cid];
    box.innerHTML = `<div class="row between" style="flex-wrap:wrap;gap:6px"><div><b>${esc(r.name)}</b> ${runBadge(r)} <span class="muted" style="font-size:12px">started ${esc(wfWhen(r.started))}${r.ended ? ` · ended ${esc(wfWhen(r.ended))}` : ""}</span></div>
        <span class="row" style="gap:6px">${RUN_LIVE(r.state) ? `<button type="button" class="ghost small danger" id="wf-stop" data-tip="Stop the run: steps at work stop after their current call">■ Stop</button>` : ""}
          <button type="button" class="ghost small" id="wf-again" ${WF.on ? "" : "disabled"}>▶ Run again</button></span></div>
      ${r.status && r.status !== r.gate ? `<div class="muted wf-status">${esc(r.status)}</div>` : ""}${r.gate ? `<div class="wf-alert must">⚠ ${esc(r.gate)}</div>` : ""}
      ${Object.keys(r.inputs || {}).length ? `<details class="wf-inputs"><summary class="muted">Run inputs</summary><pre class="ap-detail">${esc(JSON.stringify(r.inputs, null, 2))}</pre></details>` : ""}
      <div class="wf-chips">${steps.map(chip).join("")}</div>
      ${tabBar(tabs, WF.chatTab, { attr: "wfct", cls: "sub-nav wf-chat-tabs", label: "Chats of this run" })}
      ${WF.chatTab !== "combined" && cid ? `<div class="row between wf-chat-head"><span class="muted" style="font-size:12px">${esc(ci?.title || "")}${ci?.waiting ? " · waits for your answer" : ""}${ci?.running ? " · working" : ""}</span>
          <button type="button" class="ghost small" id="wf-open" data-tip="Open this chat in Agent Chat: answer it, allow a tool or carry it on">Open chat ↗</button></div>
        ${states[WF.chatTab]?.output ? `<details class="wf-inputs"><summary class="muted">Its output</summary><pre class="ap-detail">${esc(JSON.stringify(states[WF.chatTab].output, null, 2))}</pre></details>` : ""}` : ""}
      <div class="wf-log" id="wf-log" aria-live="polite">${shown.length ? shown.map((l) => wfLogEntry(l, WF.chatTab === "combined")).join("") : `<div class="muted">Nothing yet.</div>`}</div>`;
    $$("[data-wfct]", box).forEach((b) => b.onclick = () => { WF.chatTab = b.dataset.wfct; wfRunDraw(); const l = $("#wf-log"); if (l) l.scrollTop = l.scrollHeight; });
    $$("[data-tab]", box).forEach((b) => b.onclick = () => { WF.chatTab = b.dataset.tab; wfRunDraw(); });
    $$("[data-ok]", box).forEach((b) => b.onclick = () => wfRunAct("approve", { node: b.dataset.ok }));
    $("#wf-stop") && ($("#wf-stop").onclick = () => { if (confirm("Stop this run? Steps at work stop after their current call; what they made stays.")) wfRunAct("stop"); });
    $("#wf-again").onclick = async () => { if (await wfFlush()) wfRunDialog(r.workflow); };   // (2026-12-20) an unsaved edit is saved first, as ▶ Run does
    $("#wf-open") && ($("#wf-open").onclick = () => { history.pushState(null, "", addr("autopilot", cid)); view = parseHash(); apPage(); });
  }
  // one entry: in the combined chat each says which step it's from
  function wfLogEntry(l, combined) {
    const who = combined && l.wf_step ? `<span class="wf-who">${esc(l.wf_step)}</span>` : "", at = `<span class="wf-at muted">${esc(l.at ? new Date(l.at).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" }) : "")}</span>`;
    if (l.kind === "run") return `<div class="ap-note wf-runnote">${at}${who}${esc(l.text)}</div>`;
    if (l.kind === "user") return `<div class="ap-msg me">${who}${fmtText(l.text)}</div>`;
    if (l.kind === "assistant") return `<div class="ap-msg ai">${who}${fmtText(l.text)}</div>`;
    if (l.kind === "step") return `<details class="ap-step ${l.ok === false ? "bad" : ""}"><summary><span class="ap-tick">${l.ok === false ? "✕" : "✓"}</span> ${who}${esc(l.text)}</summary>${l.detail ? `<pre class="ap-detail">${esc(l.detail)}</pre>` : ""}</details>`;
    if (l.kind === "error") return `<div class="ap-note err">${who}${esc(l.text)}</div>`;
    if (l.kind === "approval") return `<div class="ap-note">${who}❓ ${esc(l.text)} <span class="muted">(answer it with Open chat)</span></div>`;
    return `<div class="ap-note">${who}${esc(l.text)}</div>`;
  }
  async function wfRunAct(what, body) {
    try {
      const r = await wfApi("POST", `/runs/${encodeURIComponent(WF.run)}/${what}`, body || {});
      if (r.run) WF.runData = r;
      await wfRunLoad(WF.run); wfRunDraw(); wfPoll();
      toast(what === "stop" ? "Stopped." : "Started that step.");
    } catch (e) { toast(e.message); }
  }

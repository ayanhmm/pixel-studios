// Auto-pilot: the pinned chat; loads last: it starts the timers and puts the page into the studio.
  // ---------------------------------------------------------------- the pinned chat (2026-12-09, owner: "allow pinning the agent chat to the
  // screen so we can chat and do other things together ... collapsible as well"). A small chat panel at the bottom right of every page of
  // the studio except Auto-pilot's own, with the chat you were in; ▾ folds it to its title bar, the eye hides it (2026-12-21; ⌘J or Site Settings shows it again). Open or folded is kept.
  const ALONE = !!new URLSearchParams(location.search).get("alone") && location.pathname.startsWith("/autopilot");   // (on its own the page is Auto-pilot: no pinned chat; AP.runner is set by any visit to the page, so it can't tell)
  const DOCK = { open: !!prefs.apDock?.open, ctx: prefs.apDock?.ctx !== false, sig: "" };
  const saveDock = () => { prefs.apDock = { open: DOCK.open, ctx: DOCK.ctx }; savePrefs(); };
  const dockShown = () => agentsOn() && !onPage() && !ALONE && !prefs.apDockHidden;   // (2026-12-17) Site Settings and ⌘J hide the chat box
  function dockWhere() {   // what's on screen: the video and scene or Final video, so "fix this" means this
    try {
      if (typeof RE === "undefined" || !RE.reel || view.page === "autopilot") return "";
      const reel = reelOf(RE.reel) || null, clip = reel && (reel.clips || []).findIndex((c) => c.id === RE.sel);
      return `(The owner is looking at video ${RE.reel}${reel ? ` “${reel.title}”` : ""}${clip >= 0 ? `, scene ${clip + 1} (${RE.sel})` : RE.sel === "final" ? ", its Final video" : ""}.)`;
    } catch { return ""; }
  }
  function drawDock() {
    let d = $("#ap-dock");
    if (!d) { d = document.createElement("div"); d.id = "ap-dock"; d.setAttribute("role", "complementary"); d.setAttribute("aria-label", "Auto-pilot chat"); document.body.append(d); }
    const show = dockShown();   // (2026-12-17) includes the Site Settings / ⌘J choice
    d.hidden = !show;
    if (!show) return;
    const c = AP.chat, working = c && (c.state === "working" || c.queued), waiting = c && c.state === "waiting";
    const sig = [DOCK.open, AP.cid].join("|");
    if (!DOCK.open) {   // collapsed: the whole box becomes a small bar at the bottom right, as a website's chat does
      d.className = "ap-dock closed";
      d.innerHTML = `<button type="button" class="ap-dock-launch" id="apd-open" data-tip="Open the Auto-pilot chat" aria-label="Open the Auto-pilot chat"><span class="apd-ic">${working ? `<span class="ap-spin"></span>` : "🤖"}</span><span class="apd-ltitle">${esc(c?.title || "Auto-pilot")}</span>${waiting ? `<span class="apd-wait" data-tip="Waiting for your answer">●</span>` : ""}<span class="apd-up">▴</span></button>`;
      d.dataset.sig = ""; $("#apd-open").onclick = () => { DOCK.open = true; saveDock(); if (AP.cid) pollChat(); drawDock(); };
      return;
    }
    d.className = "ap-dock";
    const status = c ? `<span class="ap-status ${esc(c.state)}">${working ? `<span class="ap-spin"></span>` : ""}${esc(c.status || c.state)}</span>` : "";
    if (d.dataset.sig !== sig) {   // the frame is drawn again only when something about it changed: what's typed stays
      d.dataset.sig = sig;
      const chats = (AP.st?.chats || []);
      d.innerHTML = `<div class="apd-bar"><span class="apd-ic">🤖</span><b class="apd-title">Auto-pilot</b><span class="apd-status"></span><span class="grow"></span>
          <button type="button" class="apd-btn" id="apd-new" data-tip="New chat" aria-label="New chat">＋</button>
          <button type="button" class="apd-btn" id="apd-full" data-tip="Open the full Auto-pilot page" aria-label="Open the Auto-pilot page">⤢</button>
          <button type="button" class="apd-btn" id="apd-min" data-tip="Collapse to the bottom of the screen" aria-label="Collapse the chat">▾</button>
          <button type="button" class="apd-btn apd-eye" id="apd-hide" data-tip="Hide the chat box (⌘J or Site Settings → Auto-pilot shows it again)" aria-label="Hide the chat box"><svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/></svg></button></div>
        <div class="apd-body">
          <select id="apd-chat" aria-label="Chat">${chats.slice(0, 40).map((x) => `<option value="${esc(x.id)}" ${x.id === AP.cid ? "selected" : ""}>${esc(x.title || "New chat")}</option>`).join("")}<option value="" ${AP.cid ? "" : "selected"}>＋ New chat</option></select>
          <div class="ap-log apd-log" id="apd-log"></div>
          <label class="apd-ctx" data-tip="Adds what you're looking at (the video and scene) to each message, so “fix this” knows where"><input type="checkbox" id="apd-ctx" ${DOCK.ctx ? "checked" : ""}><span>Tell it what I'm looking at</span></label>
          <div class="apd-input-row"><textarea id="apd-input" rows="2" placeholder="Message Auto-pilot…" aria-label="Message"></textarea>
            <div class="apd-btns"><button type="button" class="apd-btn stop" id="apd-stop" data-tip="Stop now" aria-label="Stop" hidden>■</button><button type="button" class="apd-btn" id="apd-cont" data-tip="Go on from where it stopped" aria-label="Continue" hidden>↻</button><button type="button" class="apd-btn send" id="apd-send" data-tip="Send (Enter)" aria-label="Send">➤</button></div></div></div>`;
      $("#apd-min").onclick = () => { DOCK.open = false; saveDock(); drawDock(); };
      // (2026-12-21, owner: "add another symbol button which looks like an eye, which is for hiding the chat box") the same as ⌘J
      $("#apd-hide").onclick = () => { if (typeof setApDock === "function") setApDock(false); else { prefs.apDockHidden = true; savePrefs(); } drawDock(); };
      $("#apd-full").onclick = () => { go("autopilot", AP.cid || ""); };
      $("#apd-new").onclick = () => newChat();
      $("#apd-chat").onchange = (e) => { if (e.target.value) openChat(e.target.value); else newChat(); };
      $("#apd-ctx").onchange = (e) => { DOCK.ctx = e.target.checked; saveDock(); };
      // (review 2026-12-15 #8) the button stays Stopping… until the studio answers (AP.stopAsked), and comes back if it fails
      $("#apd-stop").onclick = () => { const b = $("#apd-stop"); if (b.disabled) return; const cid = AP.cid; AP.stopAsked = cid; b.disabled = true; b.dataset.tip = "Stopping…";
        apAct("stop").then((ok) => { if (!ok && AP.stopAsked === cid) { AP.stopAsked = ""; drawDock(); } }); };
      $("#apd-cont").onclick = () => { $("#apd-cont").disabled = true; apAct("continue").then(() => { $("#apd-cont") && ($("#apd-cont").disabled = false); }); };
      const inp = $("#apd-input"); inp.value = AP.draft || "";
      inp.oninput = () => { AP.draft = inp.value; setDraft(inp.value); };
      inp.onkeydown = (e) => { if (e.key === "Enter" && !e.shiftKey && !e.isComposing) { e.preventDefault(); dockSend(); } };
      $("#apd-send").onclick = dockSend;
      $("#apd-log").dataset.fresh = "1";
    }
    $(".apd-status", d).innerHTML = status;
    $(".apd-title", d).textContent = c?.title || "Auto-pilot";
    if (!working && AP.stopAsked === AP.cid) AP.stopAsked = "";
    const stopping = !!(working && (c?.stopping || AP.stopAsked === AP.cid));
    $("#apd-stop") && ($("#apd-stop").hidden = !working, $("#apd-stop").disabled = stopping, $("#apd-stop").dataset.tip = stopping ? "Stopping…" : "Stop now");
    $("#apd-cont") && ($("#apd-cont").hidden = !(c && !working && ["stopped", "failed"].includes(c.state)));
    $("#apd-send") && ($("#apd-send").disabled = !!working);
    const lg = $("#apd-log"); if (!lg) return;
    const atEnd = lg.dataset.fresh === "1" || lg.scrollHeight - lg.scrollTop - lg.clientHeight < 40;
    lg.dataset.fresh = "";
    const prevTop = lg.scrollTop;   // (2026-12-21) stays where you were reading when new lines come (apLogPut, chat-list.js)
    apLogPut(lg, c ? AP.log.map(entry).join("") : `<div class="ap-hello muted">Say what you'd like made or fixed. Try “fix the open reviews on this video”.</div>`, atEnd);
    if (atEnd) lg.scrollTop = lg.scrollHeight; else lg.scrollTop = prevTop;
    $$("[data-copy]", lg).forEach((b) => b.onclick = () => { const l = AP.log.find((x) => x.n === +b.dataset.copy); if (l) copyToast(l.text, "Copied."); });
    wireUndo(lg);
    $$("details.ap-step", lg).forEach((x) => x.addEventListener("toggle", () => { const n = +x.dataset.n; x.open ? AP.openSteps.add(n) : AP.openSteps.delete(n); }));
    $$(".ap-ask.open", lg).forEach((card) => {
      const id = card.dataset.ap;
      $$("[data-k]", card).forEach((f) => f.addEventListener(f.type === "checkbox" ? "change" : "input", () => { (AP.edits[id] ||= {})[f.dataset.k] = f.type === "checkbox" ? f.checked : f.value; }));
      $("[data-reason]", card)?.addEventListener("input", (e) => { AP.reasons[id] = e.target.value; });
      $$("[data-how]", card).forEach((b) => { if (b.classList.contains("ap-hold")) holdButton(b, () => answer(id, b.dataset.how, card)); else b.onclick = () => answer(id, b.dataset.how, card); });
    });
  }
  async function dockSend() {
    const inp = $("#apd-input"); let text = inp.value.trim(); if (!text) return;
    text = await expandSlash(text); if (!text) return;
    const where = DOCK.ctx ? dockWhere() : ""; if (where) text += "\n\n" + where;
    askNotices(); $("#apd-send").disabled = true;
    try {
      if (!AP.cid) {
        const c = await api("POST", "/chats", { text });
        AP.draft = ""; setDraft(""); AP.cid = c.id; prefs.apChat = c.id; savePrefs(); AP.log = []; AP.since = 0; AP.chat = null;
        await loadState(false); DOCK.sig = ""; $("#ap-dock").dataset.sig = ""; drawDock(); pollChat();
      } else { await api("POST", `/chats/${encodeURIComponent(AP.cid)}/message`, { text, since: AP.since }); AP.draft = ""; setDraft(""); inp.value = ""; pollChat(); }
    } catch (e) { toast(e.message); $("#apd-send") && ($("#apd-send").disabled = false); }
  }
  // the pinned chat follows the studio's pages: shown off Auto-pilot's own page, hidden on it
  setInterval(() => { try { dockTick(); } catch (e) { console.error("pinned chat:", e); } }, 1000);
  const dockTick = () => { const d = $("#ap-dock"), want = dockShown(); if (!d || d.hidden === want) { if (want && !AP.st) loadState(false).then(drawDock); drawDock(); if (dockShown() && AP.cid && !AP.timer) pollChat(); } };

  // In the background on any page of this tab: the chat list's dots and waiting builds stay current.
  setInterval(() => { if (onPage() && !wfOn() && !mcpOn() && !typing() && !(AP.chat && AP.chat.state === "working")) loadState(); }, 15000);
  if (new URLSearchParams(location.search).get("alone") && location.pathname.startsWith("/autopilot")) AP.runner = true;

  // On its own (/addon/agent-autopilot?alone=1) the add-on's page is Auto-pilot; inside the studio its page stays AI Scripts.
  const scriptsPage = ADDONS["agent-autopilot"]?.page;
  Object.assign(ADDONS["agent-autopilot"] ||= {}, { page: (main) => view.page === "addon" ? apPage() : scriptsPage?.(main), autopilot: () => apPage(), agentsPage: () => agentsPage(), providers: () => providers(), autopilotState: () => AP, apParts: { entry, holdButton, apLogPut }, wfParts: { wfAsks, wfSayTargets, wfLogEntry, wf: () => WF } });   // (apParts: for the page checks, src/test/frontend/selftest.js)
  // Its place in the studio: the Auto-pilot page with its left-menu entry, and Connections → AI agents → Providers
  const offOr = (fn) => () => agentsOn() ? fn() : null;
  // (2026-12-18, owner) the Auto-pilot page's "?" pop-up links to its AI agents and to its settings (they are no longer buttons on the page)
  if (typeof PAGE_LINKS !== "undefined") PAGE_LINKS.push((pg) => (pg === "autopilot" && agentsOn() ? [{ label: "AI agents →", href: "/connections/agents/providers" }, { label: "Auto-pilot settings →", run: () => siteSettings({ group: "autopilot" }) }] : []));
  addOnPage("autopilot", { label: "Auto-pilot", icon: AP_ICON, render: () => agentsOn() ? apPage() : noAgentPage(`${appIcon(AP_ICON, 26)} Auto-pilot`) });
  addOnConnGroup(["agents", "AI agents", "ai-agents", [["ai-agents", "providers", "Providers", "llm", "", "ai-agents",
    { render: () => { if (agentsOn()) return agentsPage(); $("#main").innerHTML = noAgent("AI agents"); pageTabs(); }, list: () => offOr(providers)() || [] }]]]);

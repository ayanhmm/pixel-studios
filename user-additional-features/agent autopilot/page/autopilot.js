// Auto-pilot (2026-12-08, Ayan): chat with an AI model you connect (Connections → AI agents) and it makes things in the
// studio with the tools you allow. The page part of the agent autopilot add-on; the server part is server/Autopilot.java
// (routes under /api/autopilot). Everything sits inside this function so nothing clashes with the studio's own names;
// what the studio calls is put on ADDONS["agent-autopilot"] (autopilot, agentsPage, providers). The page, its left-menu
// entry and Connections → AI agents are added from here (addOnPage, addOnConnGroup: 2026-12-09), so none of it is in app.js.
(() => {
  const ICON = "/addons/agent-autopilot/page/icons/autopilot.svg";   // (the add-on's own picture)
  const AP = { st: null, loading: null, cid: prefs.apChat || "", chat: null, log: [], since: 0, side: ["chat", "usage"].includes(prefs.apSide) ? prefs.apSide : "chat", set: prefs.apSet || "jobs", timer: 0, listTimer: 0,
    runner: false, jobBusy: "", lastState: {}, draft: "", openSteps: new Set(), permOpen: new Set(), rulesOpen: new Set(), edits: {}, reasons: {} };
  const api = (method, path, body) => fetch("/api/autopilot" + path, { method, headers: body ? { "Content-Type": "application/json" } : {}, body: body ? JSON.stringify(body) : undefined })
    .then(async (r) => { const d = await r.json().catch(() => ({})); if (!r.ok) throw new Error(d.error || d.message || `failed (${r.status})`); return d; });
  // the Auto-pilot page: /autopilot[/<chat>], or /addon/agent-autopilot (how it opens on its own: start.sh)
  const onPage = () => view.page === "autopilot" || (view.page === "addon" && view.reelId === "agent-autopilot");
  const urlChat = () => view.page === "autopilot" ? view.reelId : "";
  const money = (v) => `${AP.st?.settings?.currency || "$"}${(+v || 0).toFixed(v && v < 0.01 ? 4 : 2)}`;
  const num = (n) => (+n || 0).toLocaleString();
  const MODES = [["allowed", "Allowed"], ["ask", "Ask me"], ["never", "Never"]];
  const SIDE = [["chat", "This chat"], ["usage", "Usage"]];
  // (2026-12-09, Ayan) what every chat shares is in ⚙ Settings (a pop-up from the page's header), not the side panel
  const SETS = [["jobs", "Jobs"], ["perm", "Permissions"], ["rules", "Rules & prompts"], ["limits", "Caps"]];

  // (one load at a time: a second call waits for the one under way instead of returning at once)
  function loadState(redraw = true) {
    AP.loading ||= api("GET", "").then((st) => { AP.st = st; }, (e) => { AP.st = AP.st || { error: e.message }; }).finally(() => { AP.loading = null; });
    return AP.loading.then(() => { if (redraw && onPage() && !typing()) page(); });
  }

  // ---------------------------------------------------------------- the chat on screen
  // (2026-12-09) what's typed and not sent yet is kept per chat (in this browser), so switching chats loses nothing
  const draftKey = () => AP.cid || "new";
  function setDraft(v) {
    const d = { ...drafts() };
    if (v && v.trim()) d[draftKey()] = v.slice(0, 20000); else delete d[draftKey()];
    prefs.apDrafts = d;
    clearTimeout(AP.draftTimer); AP.draftTimer = setTimeout(savePrefs, 400);
  }
  async function openChat(cid) {
    AP.cid = cid; prefs.apChat = cid; savePrefs();
    AP.draft = drafts()[cid] || ""; const inp = $("#ap-input"); if (inp) inp.value = AP.draft;
    if (view.page === "autopilot" && location.pathname !== addr("autopilot", cid)) { history.replaceState(null, "", addr("autopilot", cid)); view = parseHash(); }   // each chat has its own address: /autopilot/<chat> (and the page's view follows it, 2026-12-09: else the 15-second refresh went back to the chat the page was opened on)
    AP.chat = null; AP.log = []; AP.since = 0; AP.openSteps.clear();
    if (cid) await pollChat();
    draw();
  }
  async function pollChat() {
    clearTimeout(AP.timer);
    if (!AP.cid || !onPage() && !AP.runner && !dockShown()) return;
    try {
      const want = AP.cid, c = await api("GET", `/chats/${encodeURIComponent(want)}?since=${AP.since}`);
      if (want !== AP.cid) return;   // another chat was opened meanwhile
      if (c.log_n < AP.since) { AP.log = []; AP.since = 0; return pollChat(); }   // (a chat started over)
      const fresh = c.log.filter((l) => l.n > AP.since);   // (2026-12-09) two polls at once (opening a chat while one runs) used to add the same entries twice
      AP.log.push(...fresh); AP.since = Math.max(AP.since, c.log_n);
      const was = AP.lastState[c.id];
      AP.chat = c; AP.lastState[c.id] = c.state;
      if (was && was !== c.state && c.state === "waiting") notify(`“${c.title}” needs your answer`);
      if (was === "working" && ["done", "failed", "stopped"].includes(c.state)) { notify(`“${c.title}”: ${c.status || c.state}`); loadState(false); }
      if (fresh.length || was !== c.state) { drawChat(); drawDock(); }
    } catch (e) { if (/No such chat/i.test(e.message)) { AP.cid = ""; AP.chat = null; draw(); return; } }
    const busy = AP.chat && (AP.chat.state === "working" || AP.chat.queued || AP.chat.running);
    clearTimeout(AP.timer);   // (one timer, however many polls ran)
    AP.timer = setTimeout(pollChat, busy ? 1000 : 5000);
  }
  // Desktop notice when a chat waits for you or ends while this tab is in the background (only if you allowed notices).
  function notify(text) {
    if (!document.hidden || !("Notification" in window) || Notification.permission !== "granted") return;
    try { new Notification("Auto-pilot", { body: text, icon: ICON }); } catch { /* not allowed here */ }
  }
  function askNotices() { if ("Notification" in window && Notification.permission === "default") Notification.requestPermission().catch(() => {}); }

  // ---------------------------------------------------------------- the page
  function page() {
    AP.runner = true; startRunner();
    if (!AP.st) { $("#main").innerHTML = `<div class="card"><h2>${appIcon(ICON, 26)} Auto-pilot</h2><div class="empty">Loading…</div></div>`; loadState(); return; }
    if (urlChat() && urlChat() !== AP.cid) { openChat(urlChat()); return; }
    draw();
    if (AP.cid && !AP.chat) openChat(AP.cid);
  }
  // (2026-12-09, Ayan: "allow renaming the chats") a chat's name typed in place: double-click or F2 on it in the list,
  // or the pencil next to its title. Enter or leaving the box saves, Esc puts it back. Nothing is redrawn while it's open.
  function renameInline(el, cid, title) {
    const inp = Object.assign(document.createElement("input"), { value: title, maxLength: 80, className: "ap-rename-in" });
    inp.setAttribute("aria-label", "Chat name");
    AP.renaming = true;
    el.replaceWith(inp); inp.focus(); inp.select();
    let done = false;
    const finish = async (save) => {
      if (done) return;
      done = true;
      const t = inp.value.trim();
      if (save && t && t !== title) {
        try { await api("POST", `/chats/${encodeURIComponent(cid)}/rename`, { title: t }); if (AP.chat?.id === cid) AP.chat.title = t; toast("Renamed."); }
        catch (e) { toast(e.message); }
      }
      AP.renaming = false;
      await loadState(false); draw();
    };
    inp.onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); finish(true); } else if (e.key === "Escape") { e.preventDefault(); finish(false); } };
    inp.onblur = () => finish(true);
  }
  function draw() {
    if (!onPage() || AP.renaming) return;
    const st = AP.st;
    if (st.error) { $("#main").innerHTML = `<div class="card"><h2>Auto-pilot</h2><div class="err">${esc(st.error)}</div></div>`; return; }
    const ready = (st.models || []).some((m) => m.ready);
    $("#main").innerHTML = `<div class="ap-page">
      <div class="card ap-head"><div class="row between"><div class="row" style="gap:8px">${appIcon(ICON, 26)}<h2>Auto-pilot</h2>
        ${help("Tell an AI model what you want and it makes it in the studio: it reads your projects and guides, writes video documents, makes videos and builds them, with the tools you allow (⚙ Settings → Permissions). Connect models under Connections → AI agents; Settings → Jobs says which model does what, and when one runs out it switches to the next and says so here. Your keys stay on this Mac; chats are kept in the add-on's user-data.")}</div>
        <span class="row" style="gap:8px">${st.settings.paused ? `<button type="button" class="badge waiting ap-paused" data-tip="Paused (Settings → Permissions): no tool runs until you turn it back on">paused</button>` : ""}
          <span class="muted" style="font-size:12px" data-tip="Tokens and money used today, all chats, and today's caps (Usage)">${num(st.today.tokens)}${st.settings.caps?.day_tokens ? ` of ${num(st.settings.caps.day_tokens)}` : ""} tokens today${st.today.cost || st.settings.caps?.day_money ? ` · ${money(st.today.cost)}${st.settings.caps?.day_money ? ` of ${money(st.settings.caps.day_money)}` : ""}` : ""}</span>
          <button type="button" class="small" id="ap-pin" data-tip="Pin this chat to the corner of every other page, so you can chat while you work there (▾ folds it, ✕ closes it)">📌 Pin to screen</button>
          <button type="button" class="ghost small" id="ap-settings" data-tip="Shared by every chat: which models do each job, permissions, rules and saved prompts, caps">⚙ Settings</button>
          <a class="ghost small btn-link" href="/connections/agents/providers" data-tip="Add or change the AI models Auto-pilot can use">AI agents</a></span></div></div>
      ${ready ? "" : `<div class="card ap-empty"><b>Connect a model first.</b> <span class="muted">Open Connections → AI agents, add a provider (free ones: Groq, Google AI Studio (Gemini), OpenRouter… or a model on this Mac like Ollama), paste its key and press Test.</span>
        <div style="margin-top:8px"><a href="/connections/agents/providers" class="btn-link">Open AI agents</a></div></div>`}
      <div class="ap-grid">
        <div class="ap-list card"><div class="row between"><b>Chats</b><button type="button" class="icon-only" id="ap-new" data-tip="New chat" aria-label="New chat">＋</button></div>
          <input type="search" id="ap-q" class="ap-q" placeholder="Search chats" aria-label="Search chats (names and what was said)" value="${esc(AP.q || "")}">
          <div class="ap-chats">${chatList(st)}</div></div>
        <div class="ap-main card" id="ap-main"></div>
        <div class="ap-side card" id="ap-side"></div>
      </div></div>`;
    $("#ap-settings").onclick = () => openSettings();
    $("#ap-pin").onclick = () => { DOCK.open = true; saveDock(); toast("Pinned: the chat is at the bottom right of every other page"); go("home"); };
    $("#ap-settings").onclick = () => openSettings();
    $(".ap-paused") && ($(".ap-paused").onclick = () => openSettings("perm"));
    $("#ap-q").oninput = (e) => { clearTimeout(AP.qTimer); AP.qTimer = setTimeout(() => search(e.target.value), 250); };
    wireRows(st);
    drawChat(); drawSide();
  }
  // ---- the chat list (2026-12-09): pinned first, then by day; a search looks in names and everything said or done
  const dayOf = (iso) => { const d = new Date(iso), t = new Date(); t.setHours(0, 0, 0, 0); const n = Math.floor((t - new Date(d.getFullYear(), d.getMonth(), d.getDate())) / 864e5); return n <= 0 ? "Today" : n === 1 ? "Yesterday" : n < 7 ? "Last 7 days" : n < 30 ? "Last 30 days" : "Older"; };
  const drafts = () => prefs.apDrafts || {};
  function chatRow(c) {
    return `<button type="button" class="ap-chat-row ${c.id === AP.cid ? "on" : ""}" data-chat="${esc(c.id)}" data-tip="${esc(c.status || c.state)} · double-click or F2 to rename · Delete key or right-click to delete">
      <span class="ap-dot ${esc(c.waiting ? "waiting" : c.state)}"></span><span class="ap-chat-name"><span class="ap-chat-t">${c.pinned ? `<span aria-label="pinned">📌</span> ` : ""}${esc(c.title || "New chat")}</span>${c.hit ? `<span class="ap-hit">${esc(c.hit)}</span>` : ""}</span>${drafts()[c.id] && c.id !== AP.cid ? `<span class="ap-draft" data-tip="A message you haven't sent yet">draft</span>` : ""}</button>`;
  }
  function chatList(st) {
    if (AP.q) return AP.found ? AP.found.map(chatRow).join("") || `<div class="muted" style="font-size:12px">No chat has “${esc(AP.q)}”.</div>` : `<div class="muted" style="font-size:12px">Searching…</div>`;
    const chats = st.chats || [];
    if (!chats.length) return `<div class="muted" style="font-size:12px">No chats yet.</div>`;
    const groups = new Map([["Pinned", []]]);
    for (const c of chats) { const g = c.pinned ? "Pinned" : dayOf(c.updated); if (!groups.has(g)) groups.set(g, []); groups.get(g).push(c); }
    return [...groups].filter(([, l]) => l.length).map(([g, l]) => `<div class="ap-group">${esc(g)}</div>${l.map(chatRow).join("")}`).join("");
  }
  async function search(q) {
    AP.q = q.trim(); AP.found = null;
    const box = $(".ap-chats");
    if (box) { box.innerHTML = chatList(AP.st); wireRows(AP.st); }
    if (!AP.q) return;
    try { const r = await api("GET", `/chats?q=${encodeURIComponent(AP.q)}`); if (q.trim() !== AP.q) return; AP.found = r.chats; } catch (e) { AP.found = []; toast(e.message); }
    if ($(".ap-chats")) { $(".ap-chats").innerHTML = chatList(AP.st); wireRows(AP.st); }
  }
  function wireRows(st) {
    $$("[data-chat]").forEach((b) => {
      const chat = [...(st.chats || []), ...(AP.found || [])].find((x) => x.id === b.dataset.chat);
      b.onclick = (e) => { if (e.detail === 2) renameInline(b, b.dataset.chat, chat?.title || ""); else if (b.dataset.chat !== AP.cid || !AP.chat) openChat(b.dataset.chat); };
      b.onkeydown = (e) => { if (e.key === "F2") { e.preventDefault(); renameInline(b, b.dataset.chat, chat?.title || ""); } else if ((e.key === "Delete" || e.key === "Backspace") && chat) { e.preventDefault(); deleteChat(chat); } };
      b.oncontextmenu = (e) => { if (!chat) return; e.preventDefault(); deleteChat(chat); };
    });
  }
  // (2026-12-09, Ayan: "I don't see any option to delete chats") from This chat, This chat → Delete chat,
  // or Delete / right-click on a chat in the list. A pinned chat must be unpinned first.
  async function deleteChat(c) {
    if (c.pinned) { toast("Unpin it first (📌 Unpin in This chat), then delete it."); return; }
    if (!confirm(`Delete the chat “${c.title || "New chat"}”? What it made stays in the studio.`)) return;
    try {
      await api("DELETE", `/chats/${encodeURIComponent(c.id)}`);
      const d = { ...drafts() }; delete d[c.id]; prefs.apDrafts = d;
      if (c.id === AP.cid) { AP.cid = ""; AP.chat = null; AP.log = []; prefs.apChat = ""; if (view.page === "autopilot") { history.replaceState(null, "", "/autopilot"); view = parseHash(); } }
      savePrefs();
      if (AP.found) AP.found = AP.found.filter((x) => x.id !== c.id);
      await loadState(false); draw(); toast("Deleted.");
    } catch (e) { toast(e.message); }
  }

  const fmtText = (t) => esc(t).replace(/```[a-z]*\n?([\s\S]*?)```/g, (_, code) => `<pre class="ap-code">${code}</pre>`)
    .replace(/\*\*([^*\n]+)\*\*/g, "<b>$1</b>").replace(/`([^`\n]+)`/g, "<code>$1</code>").replace(/\n/g, "<br>");
  function entry(l) {
    const c = AP.chat;
    const copy = `<button type="button" class="ghost icon-btn small ap-copy" data-copy="${l.n}" aria-label="Copy this message" data-tip="Copy">⧉</button>`;
    if (l.kind === "user") return `<div class="ap-msg me">${fmtText(l.text)}${copy}</div>`;
    if (l.kind === "assistant") return `<div class="ap-msg ai">${fmtText(l.text)}${l.model ? `<div class="ap-by">${esc(l.model)}</div>` : ""}${copy}</div>`;
    if (l.kind === "step") return `<details class="ap-step ${l.ok === false ? "bad" : ""}" data-n="${l.n}" ${AP.openSteps.has(l.n) ? "open" : ""}><summary><span class="ap-tick">${l.ok === false ? "✕" : "✓"}</span> ${esc(l.text)}</summary>${l.detail ? `<pre class="ap-detail">${esc(l.detail)}</pre>` : ""}</details>`;
    if (l.kind === "approval") {
      const a = (c?.approvals || []).find((x) => x.id === l.approval) || {};
      const open = a.state === "open", del = a.group === "deleting";
      const q = a.kind === "tool" ? `<div class="ap-ask-q">Allow ${esc((a.tool || "").replace(/_/g, " "))}?</div><div class="muted" style="font-size:12px">${esc(open ? l.text : a.text || l.text)}</div>` : `<div class="ap-ask-q">${esc(l.text)}</div>${a.cost ? `<div class="muted" style="font-size:12px">${esc(a.cost)}</div>` : ""}`;
      const hasArgs = a.args && Object.keys(a.args).length;
      return `<div class="ap-ask ${open ? "open" : ""}" data-ap="${esc(a.id || "")}">${q}
        ${open && hasArgs ? argFields(a) : hasArgs ? `<details class="ap-args"><summary>Details${a.edited ? " (changed by you)" : ""}</summary><pre class="ap-detail">${esc(JSON.stringify(a.args, null, 2))}</pre></details>` : ""}
        ${open && a.kind === "tool" ? `<input class="ap-reason" data-reason placeholder="Why not? (optional, with Deny: Auto-pilot is told)" aria-label="Why not" value="${esc(AP.reasons[a.id] || "")}">` : ""}
        ${open ? `<div class="row" style="gap:6px;margin-top:8px">${del ? `<button type="button" class="danger small ap-hold" data-how="once" data-tip="Hold to confirm">Hold to allow once</button>`
          : `<button type="button" class="small" data-how="once">Allow once</button><button type="button" class="ghost small" data-how="chat" data-tip="Allow this here until the chat ends">For this chat</button>`}
          <button type="button" class="ghost small" data-how="deny">Deny</button></div>`
          : `<div class="muted" style="font-size:12px;margin-top:4px">${esc({ once: "Allowed once", chat: "Allowed for this chat", deny: "Denied" }[a.state] || a.state || "")}${a.edited ? " · with your changes" : ""}${a.reason ? ` · ${esc(a.reason)}` : ""}</div>`}</div>`;
    }
    if (l.kind === "error") return `<div class="ap-note err">${esc(l.text)}</div>`;
    if (l.kind === "switch") return `<div class="ap-note switch">⇄ ${esc(l.text)}</div>`;
    if (l.kind === "picture" && String(l.url || "").startsWith("/user-data/")) return `<figure class="ap-note ap-pic"><a href="${esc(l.url)}" target="_blank" rel="noopener"><img src="${esc(l.url)}" alt="${esc(l.text)}" style="max-width:100%;border-radius:8px"></a><figcaption class="muted" style="font-size:12px">${esc(l.text)}</figcaption></figure>`;
    if (l.kind === "page_job") return `<div class="ap-note job ${l.ok === false ? "err" : ""}">${esc(l.text)}</div>`;
    return `<div class="ap-note">${esc(l.text)}</div>`;
  }
  // (2026-12-09) What the tool will run with, as fields to change before allowing: text, numbers, yes/no; anything
  // else as JSON. Changes are kept while the card waits (the chat is drawn again as it polls).
  function argFields(a) {
    const ed = AP.edits[a.id] || {};
    const field = (k, v) => {
      const cur = k in ed ? ed[k] : v, id = `apf-${a.id}-${k}`;
      if (typeof v === "boolean") return `<label class="ap-f ap-f-check"><input type="checkbox" data-k="${esc(k)}" data-t="bool" ${cur ? "checked" : ""}> ${esc(k.replace(/_/g, " "))}</label>`;
      const lab = `<label class="ap-f-l" for="${esc(id)}">${esc(k.replace(/_/g, " "))}</label>`;
      if (typeof v === "number") return `<div class="ap-f">${lab}<input type="number" id="${esc(id)}" data-k="${esc(k)}" data-t="num" value="${esc(String(cur))}"></div>`;
      if (typeof v === "string") return `<div class="ap-f">${lab}${v.length > 60 || v.includes("\n") ? `<textarea id="${esc(id)}" rows="${Math.min(8, 2 + Math.floor(v.length / 80))}" data-k="${esc(k)}" data-t="str">${esc(cur)}</textarea>` : `<input id="${esc(id)}" data-k="${esc(k)}" data-t="str" value="${esc(cur)}">`}</div>`;
      return `<div class="ap-f">${lab}<textarea id="${esc(id)}" rows="4" class="mono" data-k="${esc(k)}" data-t="json">${esc(typeof cur === "string" ? cur : JSON.stringify(cur, null, 2))}</textarea></div>`;
    };
    return `<details class="ap-args" ${Object.keys(ed).length || AP.openSteps.has(a.id) ? "open" : ""} data-args="${esc(a.id)}"><summary>What it will run with ${help("Change any value before you allow it; the tool runs with your values and Auto-pilot is told what you changed.")}</summary>
      <div class="ap-fields">${Object.entries(a.args).map(([k, v]) => field(k, v)).join("")}</div></details>`;
  }
  // The values as the owner left them, or null when nothing changed (or a JSON field isn't JSON: then it says so).
  function editedArgs(card, a) {
    if (!a?.args || !$(".ap-fields", card)) return null;
    const out = { ...a.args };
    let changed = false;
    for (const f of $$("[data-k]", card)) {
      const k = f.dataset.k, t = f.dataset.t;
      let v = t === "bool" ? f.checked : t === "num" ? +f.value : f.value;
      if (t === "json") { try { v = JSON.parse(f.value); } catch { throw new Error(`“${k.replace(/_/g, " ")}” isn't valid JSON.`); } }
      if (JSON.stringify(v) !== JSON.stringify(a.args[k])) { out[k] = v; changed = true; }
    }
    return changed ? out : null;
  }
  function drawChat() {
    const box = $("#ap-main");
    if (!box || AP.renaming) return;
    const c = AP.chat, keepText = $("#ap-input")?.value ?? AP.draft;
    const scrolled = $("#ap-log"), atEnd = !scrolled || scrolled.scrollHeight - scrolled.scrollTop - scrolled.clientHeight < 40;
    const working = c && (c.state === "working" || c.queued);
    box.innerHTML = `<div class="ap-top row between">${c ? `<span class="row ap-title-row">${c.pinned ? `<span aria-label="pinned" data-tip="Pinned: kept at the top">📌</span>` : ""}<b class="ap-title" data-tip="Double-click to rename">${esc(c.title)}</b></span>
        <span class="row" style="gap:6px">${c.model ? `<span class="badge" data-tip="The model that answered last">${esc(c.model)}</span>` : ""}
          <span class="ap-status ${esc(c.state)}">${working ? `<span class="ap-spin"></span>` : ""}${esc(c.status || c.state)}</span></span>` : `<b>New chat</b><span class="muted" style="font-size:12px">Say what you'd like made.</span>`}</div>
      <div class="ap-log" id="ap-log">${c ? AP.log.map(entry).join("") : `<div class="ap-hello muted">For example: “Write a 30-second video about why cats purr for Funny Animals, then build it.” It asks before anything you set to Ask me (building and deleting at first).</div>`}</div>
      <button type="button" class="small ap-down" id="ap-down" hidden>↓ Newest</button>
      <div class="ap-slash" id="ap-slash" hidden></div>
      <div class="ap-input-row"><textarea id="ap-input" rows="2" placeholder="Message Auto-pilot (Enter sends, Shift+Enter for a new line, / for a saved prompt)" aria-label="Message">${esc(keepText)}</textarea>
        <div class="ap-btns">${working ? `<button type="button" class="ghost" id="ap-stop" data-tip="Stop after the step under way">Stop</button>` : ""}
          ${c && ["stopped", "failed"].includes(c.state) ? `<button type="button" class="ghost" id="ap-cont" data-tip="Go on from where it stopped">Continue</button>` : ""}
          <button type="button" id="ap-send" ${working ? "disabled" : ""}>Send</button></div></div>`;
    const lg = $("#ap-log");
    if (atEnd) { lg.scrollTop = lg.scrollHeight; AP.newBelow = false; } else { if (scrolled) lg.scrollTop = scrolled.scrollTop; if (AP.log.length > (AP.seenLen || 0)) AP.newBelow = true; }
    AP.seenLen = AP.log.length;
    const down = $("#ap-down"), showDown = () => { const far = lg.scrollHeight - lg.scrollTop - lg.clientHeight > 80; down.hidden = !far; if (!far) AP.newBelow = false; down.textContent = AP.newBelow ? "↓ New messages" : "↓ Newest"; };
    lg.onscroll = showDown; showDown();
    down.onclick = () => { lg.scrollTo({ top: lg.scrollHeight, behavior: "smooth" }); AP.newBelow = false; };
    $$("[data-copy]", box).forEach((b) => b.onclick = () => { const l = AP.log.find((x) => x.n === +b.dataset.copy); if (l) copyToast(l.text, "Copied."); });
    const input = $("#ap-input");
    input.oninput = () => { AP.draft = input.value; setDraft(input.value); };
    input.onkeydown = (e) => { if (e.key === "Enter" && !e.shiftKey && !e.isComposing) { e.preventDefault(); send(); } };
    $("#ap-send").onclick = send;
    const titleEl = $(".ap-title", box);
    // (2026-12-09, Ayan) the title renames on a double-click; Rename, Pin, Export and Delete are in the side panel's This chat
    if (titleEl && c) titleEl.ondblclick = () => renameInline($(".ap-title-row", box), c.id, c.title);
    $("#ap-stop") && ($("#ap-stop").onclick = () => act("stop"));
    $("#ap-cont") && ($("#ap-cont").onclick = () => act("continue"));
    $$("details.ap-step", box).forEach((d) => d.addEventListener("toggle", () => { const n = +d.dataset.n; d.open ? AP.openSteps.add(n) : AP.openSteps.delete(n); }));
    $$(".ap-ask.open", box).forEach((card) => {
      const id = card.dataset.ap;
      $$("[data-k]", card).forEach((f) => f.addEventListener(f.type === "checkbox" ? "change" : "input", () => { (AP.edits[id] ||= {})[f.dataset.k] = f.type === "checkbox" ? f.checked : f.value; }));
      $("[data-reason]", card)?.addEventListener("input", (e) => { AP.reasons[id] = e.target.value; });
      $("[data-args]", card)?.addEventListener("toggle", (e) => e.target.open ? AP.openSteps.add(id) : AP.openSteps.delete(id));
      $$("[data-how]", card).forEach((b) => {
        if (b.classList.contains("ap-hold")) holdButton(b, () => answer(id, b.dataset.how, card));
        else b.onclick = () => answer(id, b.dataset.how, card);
      });
    });
    input.addEventListener("input", slashHints);
    slashHints();
    a11y(box);
    if (c) drawSide();
  }
  // A button that only acts once held down for a moment (deleting).
  function holdButton(b, run) {
    let t = 0;
    const stop = () => { clearTimeout(t); b.classList.remove("holding"); };
    b.onpointerdown = (e) => { e.preventDefault(); b.classList.add("holding"); t = setTimeout(() => { stop(); run(); }, 1200); };
    b.onpointerup = b.onpointerleave = b.onpointercancel = stop;
    b.onkeydown = (e) => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); if (!t || !b.classList.contains("holding")) { b.classList.add("holding"); t = setTimeout(() => { stop(); run(); }, 1200); } } };
    b.onkeyup = stop;
  }
  // ---- saved prompts (2026-12-09): /name in the chat box; {field} in a prompt's text is filled from field=value
  // (or "quoted words") after the name, or the words after it when there's one field; what's missing is asked for.
  const promptFields = (t) => [...new Set([...t.matchAll(/\{([a-z0-9_ -]{1,30})\}/gi)].map((m) => m[1]))];
  function slashHints() {
    const box = $("#ap-slash"), v = $("#ap-input")?.value || "";
    if (!box) return;
    const m = /^\/([a-z0-9-]*)$/i.exec(v.trim()), list = m ? (AP.st?.settings?.prompts || []).filter((p) => p.name.startsWith(m[1].toLowerCase())) : [];
    box.hidden = !list.length;
    box.innerHTML = list.map((p) => `<button type="button" class="ghost small" data-slash="${esc(p.name)}" data-tip="${esc(p.text)}">/${esc(p.name)}${promptFields(p.text).length ? ` <span class="muted">${esc(promptFields(p.text).map((f) => f + "=…").join(" "))}</span>` : ""}</button>`).join("");
    $$("[data-slash]", box).forEach((b) => b.onclick = () => { const i = $("#ap-input"); i.value = AP.draft = `/${b.dataset.slash} `; i.focus(); slashHints(); });
  }
  function expandSlash(text) {   // → Promise of the text to send, or null (nothing sent)
    const m = /^\/([a-z0-9-]+)(?:\s+([\s\S]*))?$/i.exec(text);
    if (!m) return Promise.resolve(text);
    const p = (AP.st?.settings?.prompts || []).find((x) => x.name === m[1].toLowerCase());
    if (!p) { toast(`No saved prompt called /${m[1]} (Rules & prompts).`); return Promise.resolve(null); }
    const fields = promptFields(p.text), rest = (m[2] || "").trim(), vals = {};
    for (const [, k, q, w] of rest.matchAll(/([a-z0-9_-]+)=(?:"([^"]*)"|(\S+))/gi)) { const f = fields.find((x) => x.toLowerCase() === k.toLowerCase()); if (f) vals[f] = q ?? w; }
    if (fields.length === 1 && !Object.keys(vals).length && rest) vals[fields[0]] = rest;
    const fill = (v) => fields.reduce((t, f) => t.split(`{${f}}`).join(v[f]), p.text);
    const missing = fields.filter((f) => !vals[f]);
    if (!missing.length) return Promise.resolve(fill(vals));
    return new Promise((done) => {
      let sent = false;
      modal(`<h2>/${esc(p.name)}</h2><div class="muted" style="font-size:12px;margin-bottom:8px">${esc(p.text)}</div>
        ${fields.map((f, i) => `<label for="sp-${i}">${esc(f)}</label><input id="sp-${i}" name="f${i}" value="${esc(vals[f] || "")}" required ${i === fields.indexOf(missing[0]) ? "autofocus" : ""}>`).join("")}
        <div class="row" style="margin-top:14px;justify-content:flex-end;gap:6px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="ok">Send</button></div>`,
        (fd) => { fields.forEach((f, i) => { vals[f] = String(fd.get(`f${i}`) || "").trim(); }); sent = true; done(fill(vals)); }, { nodirty: true, onClose: () => { if (!sent) done(null); } });
    });
  }
  async function send() {
    const input = $("#ap-input");
    const text = await expandSlash(input.value.trim());
    if (!text) return;
    if (text !== input.value.trim()) { input.value = text; AP.draft = text; }
    askNotices();
    $("#ap-send").disabled = true;
    try {
      if (!AP.cid) {
        const c = await api("POST", "/chats", { text });
        AP.draft = ""; setDraft(""); AP.cid = c.id; prefs.apChat = c.id; savePrefs();
        AP.log = []; AP.since = 0; AP.chat = null;
        await loadState(false); draw(); pollChat();
      } else {
        await api("POST", `/chats/${encodeURIComponent(AP.cid)}/message`, { text, since: AP.since });
        AP.draft = ""; setDraft(""); input.value = ""; pollChat();
      }
    } catch (e) { toast(e.message); $("#ap-send") && ($("#ap-send").disabled = false); }
  }
  async function act(what) { try { await api("POST", `/chats/${encodeURIComponent(AP.cid)}/${what}`, {}); pollChat(); } catch (e) { toast(e.message); } }
  async function answer(id, how, card) {
    try {
      const a = (AP.chat?.approvals || []).find((x) => x.id === id), body = { approval: id, how, since: AP.since };
      if (how === "deny") body.reason = $("[data-reason]", card)?.value.trim() || "";
      else { const args = card && editedArgs(card, a); if (args) body.args = args; }
      await api("POST", `/chats/${encodeURIComponent(AP.cid)}/answer`, body);
      delete AP.edits[id]; delete AP.reasons[id];
      pollChat();
    } catch (e) { toast(e.message); }
  }

  // ---------------------------------------------------------------- the side panel
  function drawSide() {
    const box = $("#ap-side");
    if (!box || box.contains(document.activeElement) && document.activeElement.matches("input, select, textarea")) return;
    box.innerHTML = tabBar(SIDE.map(([k, l]) => [k, l]), AP.side, { attr: "apside", label: "Auto-pilot settings", cls: "ap-tabs" }) + `<div class="ap-pane">${{ chat: sideChat, usage: sideUsage }[AP.side]()}</div>`;
    $$("[data-apside]", box).forEach((b) => b.onclick = () => { AP.side = prefs.apSide = b.dataset.apside; savePrefs(); drawSide(); if (AP.side === "usage") loadUsage(); });
    ({ chat: wireChat, usage: wireUsage })[AP.side](box);
    a11y(box);
  }
  // ⚙ Settings: a pop-up with the settings every chat shares. Each change is saved as it's made.
  function openSettings(tab = AP.set) {
    AP.set = prefs.apSet = SETS.some(([k]) => k === tab) ? tab : "jobs"; savePrefs();
    modal(`<div class="row" style="gap:8px">${appIcon(ICON, 22)}<h2 style="margin:0">Auto-pilot settings</h2>${help("Shared by every chat. Each change is saved as you make it: Done only closes this.")}</div>
      ${tabBar(SETS, AP.set, { attr: "apset", label: "Auto-pilot settings", cls: "ap-tabs" })}
      <div class="ap-pane ap-set-pane" id="ap-set-pane"></div>
      <div class="row" style="margin-top:14px;justify-content:flex-end"><button value="ok">Done</button></div>`, () => true, { cls: "wide", nodirty: true });
    const root = $("#modal-body");
    $$("[data-apset]", root).forEach((b) => b.onclick = () => {
      AP.set = prefs.apSet = b.dataset.apset; savePrefs();
      $$("[data-apset]", root).forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-selected", String(x === b)); });
      drawSettings(true);
    });
    drawSettings(true);
  }
  function drawSettings(force = false) {
    const box = $("#ap-set-pane");
    if (!box || !$("#modal").open || !AP.st?.settings) return;
    if (!force && box.contains(document.activeElement) && document.activeElement.matches("textarea, input[type=text], input:not([type])")) return;   // (not while typing)
    box.innerHTML = { jobs: sideJobs, perm: sidePerm, rules: sideRules, limits: sideLimits }[AP.set]();
    ({ jobs: wireJobs, perm: wirePerm, rules: wireRules, limits: wireLimits })[AP.set](box);
    a11y(box);
  }
  const redrawPanels = () => { drawSide(); drawSettings(); };

  function sideChat() {
    const c = AP.chat;
    if (!c) return `<div class="muted" style="font-size:12px">Start a chat, or pick one on the left. Here you'll see what it made, what it used, and Revert.</div>`;
    const made = c.made || [];
    const link = (m) => m.kind === "video" && reelOf(m.id) ? `<a href="${addr(m.project || reelOf(m.id).project_id, m.id)}">${esc(m.name || m.id)}</a>` : m.kind === "project" && projectOf(m.id) ? `<a href="${addr(m.id)}">${esc(m.name || m.id)}</a>` : esc(m.name || m.id);
    return `<div class="ap-kv"><span>Model</span><b>${esc(c.model || "none yet")}</b></div>
      <div class="ap-kv"><span>Used</span><b>${num(c.usage?.tokens_in + c.usage?.tokens_out)}${AP.st.settings.caps?.chat_tokens ? ` of ${num(AP.st.settings.caps.chat_tokens)}` : ""} tokens${c.usage?.cost || AP.st.settings.caps?.chat_money ? ` · ${money(c.usage?.cost)}${AP.st.settings.caps?.chat_money ? ` of ${money(AP.st.settings.caps.chat_money)}` : ""}` : ""}</b></div>
      <div class="ap-kv"><span>Drafts</span><b>${(c.drafts || []).length}</b></div>
      ${(c.allow || []).length ? `<div class="ap-kv"><span>Allowed here</span><b>${esc(c.allow.join(", "))}</b></div>` : ""}
      ${(c.page_jobs || []).length ? `<div class="side-title">Builds</div>${c.page_jobs.map((j) => `<div class="ap-kv"><span>${esc(j.title)}</span><b class="${j.state === "failed" ? "err" : ""}">${esc(j.state)}</b></div>`).join("")}` : ""}
      <div class="side-title">Made or changed</div>
      ${made.length ? `<ul class="ap-made">${made.map((m) => `<li>${esc(m.action || "made")} ${esc(m.kind)} ${link(m)}</li>`).join("")}</ul>` : `<div class="muted" style="font-size:12px">Nothing yet.</div>`}
      <div class="row" style="gap:6px;margin-top:12px;flex-wrap:wrap">
        ${made.length ? `<button type="button" class="ghost small" id="ap-revert" data-tip="Made videos and projects go to Recently deleted; changed videos get their earlier version back">Revert</button>` : ""}
        <button type="button" class="ghost small" id="ap-rename">Rename</button>
        <button type="button" class="ghost small" id="ap-pin-side" aria-pressed="${c.pinned ? "true" : "false"}" data-tip="${c.pinned ? "Take it off the top of the list" : "Keep it at the top of the list; a pinned chat can't be deleted"}">📌 ${c.pinned ? "Unpin" : "Pin"}</button>
        <button type="button" class="ghost small" id="ap-export" data-tip="Download this chat as a Markdown file: what was said, each step, the questions and answers, what it made">Export</button>
        <button type="button" class="ghost small danger" id="ap-del" ${c.pinned ? "disabled" : ""} data-tip="${c.pinned ? "Unpin it first (📌 Unpin, here)" : "The chat goes to the add-on's deleted chats folder; what it made stays"}">Delete chat</button></div>`;
  }
  function wireChat(box) {
    const c = AP.chat;
    if (!c) return;
    $("#ap-revert", box) && ($("#ap-revert", box).onclick = async () => {
      if (!confirm(`Revert what “${c.title}” did? Videos and projects it made go to Recently deleted, and videos it changed get their earlier version back.`)) return;
      try { const r = await api("POST", `/chats/${encodeURIComponent(c.id)}/revert`, {}); toast((r.report || []).join("; ") || "Nothing to revert."); refresh(true); pollChat(); } catch (e) { toast(e.message); }
    });
    $("#ap-rename", box).onclick = () => modal(`<h2>Rename chat</h2><label>Name</label><input name="title" value="${esc(c.title)}" maxlength="80" required>
      <div class="row" style="margin-top:14px;justify-content:flex-end;gap:6px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="ok">Save</button></div>`, async (fd) => {
      try { await api("POST", `/chats/${encodeURIComponent(c.id)}/rename`, { title: fd.get("title") }); await loadState(false); AP.chat.title = fd.get("title"); draw(); } catch (e) { toast(e.message); return false; }
    });
    $("#ap-export", box).onclick = () => exportChat(c);
    $("#ap-pin-side", box).onclick = async () => { try { await api("POST", `/chats/${encodeURIComponent(c.id)}/pin`, { pinned: !c.pinned }); c.pinned = !c.pinned; toast(c.pinned ? "Pinned." : "Unpinned."); await loadState(false); draw(); } catch (err) { toast(err.message); } };
    $("#ap-del", box).onclick = () => deleteChat(c);
  }

  // (2026-12-09) The chat as Markdown, from what this page has of it (the whole log once a chat is open).
  function exportChat(c) {
    const md = [`# ${c.title}`, "", `Auto-pilot chat ${c.id}, exported ${new Date().toLocaleString()}${c.model ? ` · last model: ${c.model}` : ""}`, ""];
    for (const l of AP.log) {
      const t = (l.text || "").trim();
      if (l.kind !== "step" && md[md.length - 1]?.startsWith("- ")) md.push("");   // (a blank line ends a list of steps)
      if (l.kind === "user") md.push(`**You:** ${t}`, "");
      else if (l.kind === "assistant") md.push(`**Auto-pilot**${l.model ? ` (${l.model})` : ""}: ${t}`, "");
      else if (l.kind === "step") md.push(`- ${l.ok === false ? "✕" : "✓"} ${t}`);
      else if (l.kind === "approval") md.push("", `> Asked: ${t}`);
      else if (l.kind === "answer") md.push(`> ${t}`, "");
      else md.push(`_${t}_`, "");
    }
    if ((c.made || []).length) md.push("", "## Made or changed", ...c.made.map((m) => `- ${m.action || "made"} ${m.kind} “${m.name || m.id}” (${m.id})`));
    const a = document.createElement("a");
    a.href = URL.createObjectURL(new Blob([md.join("\n") + "\n"], { type: "text/markdown" }));
    a.download = `${(c.title || "chat").replace(/[^\w\- ]+/g, "").trim().replace(/\s+/g, "-").slice(0, 60) || "chat"}.md`;
    a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 5000);
  }

  // Jobs: an ordered list of models per job; the first that can answer does; on a limit it moves down the list.
  const modelLabel = (pm) => (AP.st.models || []).find((m) => m.pm === pm)?.label || pm;
  function sideJobs() {
    const st = AP.st, models = st.models || [];
    if (!models.length) return `<div class="muted" style="font-size:12px">No models yet: add a provider under <a href="/connections/agents/providers" onclick="document.getElementById('modal').close()">AI agents</a>.</div>`;
    return `<div class="muted" style="font-size:12px;margin-bottom:6px">Which models do each job, in order. When one is out of requests or tokens, the next takes over (the chat says so). Empty: uses Talking and planning's list, else models on this Mac, then free, then paid. ${help("Talking and planning: the chat itself and its tools. Writing video documents: writes the JSON the importer takes. Reading and checking: answers questions about the guides. Looking at pictures: needs a model that can see. Summarising: shortens long chats. A model without tool use can't talk and plan; one without pictures can't look.")}</div>
      ${st.jobs.map((j) => { const list = st.settings.jobs[j.id] || []; return `<details class="ap-job" data-job="${esc(j.id)}"><summary><b>${esc(j.name)}</b> <span class="muted">${list.length ? esc(modelLabel(list[0])) + (list.length > 1 ? ` +${list.length - 1}` : "") : "default order"}</span></summary>
        <ol class="ap-order">${list.map((pm, i) => { const m = models.find((x) => x.pm === pm); return `<li><span class="grow">${esc(modelLabel(pm))}${m?.paid ? ` <span class="badge waiting">paid</span>` : ""}${m && !m.ready ? ` <span class="badge error" data-tip="No key yet">no key</span>` : ""}${!m ? ` <span class="badge error">gone</span>` : ""}</span>
          <button type="button" class="ghost icon-btn small" data-mv="-1" data-i="${i}" aria-label="Move up" ${i ? "" : "disabled"}>↑</button><button type="button" class="ghost icon-btn small" data-mv="1" data-i="${i}" aria-label="Move down" ${i < list.length - 1 ? "" : "disabled"}>↓</button><button type="button" class="ghost icon-btn small" data-rm="${i}" aria-label="Take off the list">×</button></li>`; }).join("")}</ol>
        <select class="ap-add" aria-label="Add a model to ${esc(j.name)}"><option value="">＋ Add a model…</option>${models.filter((m) => !list.includes(m.pm)).map((m) => `<option value="${esc(m.pm)}">${esc(m.label)}${m.paid ? " (paid)" : m.local ? " (this Mac)" : ""}</option>`).join("")}</select></details>`; }).join("")}
      <label class="row" style="gap:8px;margin-top:10px;align-items:flex-start"><input type="checkbox" id="ap-auto-rank" style="width:auto;margin-top:3px" ${st.settings.auto_rank ? "checked" : ""}>
        <span>Order by recent success ${help("Instead of always asking the models in the order above, ask first the ones that worked most often for this job lately (their last 20 answers; a model with fewer than 3 counts as middling, so new ones get a turn). Limits and rests don't count against a model. Off: your order is used as it is.")}</span></label>
      <label class="row ap-hidden-page" style="gap:8px;margin-top:10px;align-items:flex-start"><input type="checkbox" id="ap-hidden-page" style="width:auto;margin-top:3px" ${st.settings.hidden_page === false ? "" : "checked"}>
        <span>Open a hidden page by itself ${help("Building a video and saving a 3D character are done by a studio page. When one waits and no Auto-pilot tab is open, the studio opens Google Chrome by itself, hidden, does it, and closes it two minutes after the last one. Off: they wait for an open Auto-pilot tab.")}
        <span class="muted" style="font-size:12px;display:block">${st.hidden_page?.open ? "Open now (it closes two minutes after its last job)." : st.hidden_page?.chrome === false ? "Google Chrome isn't installed, so jobs wait for an open tab." : esc(st.hidden_page?.problem || "")}</span></span></label>`;
  }
  function wireJobs(box) {
    const hp = $("#ap-hidden-page", box);
    if (hp) hp.onchange = () => saveSettings({ hidden_page: hp.checked });
    const ar = $("#ap-auto-rank", box); if (ar) ar.onchange = () => saveSettings({ auto_rank: ar.checked });
    const save = async (job, list) => {
      const jobs = { ...AP.st.settings.jobs, [job]: list };
      try { AP.st = await api("POST", "/settings", { jobs }); KEEP_JOB.add(job); redrawPanels(); } catch (e) { toast(e.message); }
    };
    $$(".ap-job", box).forEach((d) => {
      const job = d.dataset.job, list = [...(AP.st.settings.jobs[job] || [])];
      if (KEEP_JOB.has(job)) d.open = true;
      d.addEventListener("toggle", () => d.open ? KEEP_JOB.add(job) : KEEP_JOB.delete(job));
      $$("[data-mv]", d).forEach((b) => b.onclick = () => { const i = +b.dataset.i, j = i + +b.dataset.mv; [list[i], list[j]] = [list[j], list[i]]; save(job, list); });
      $$("[data-rm]", d).forEach((b) => b.onclick = () => { list.splice(+b.dataset.rm, 1); save(job, list); });
      $(".ap-add", d).onchange = (e) => { if (e.target.value) { list.push(e.target.value); save(job, list); } };
    });
  }
  const KEEP_JOB = new Set();

  // Permissions: each group of tools Allowed / Ask me / Never, a tool on its own if you like; Pause; paid models.
  function sidePerm() {
    const st = AP.st, perm = st.settings.permissions || {};
    const seg = (key, val, withGroup = false) => `<select class="ap-mode" data-perm="${esc(key)}" aria-label="${esc(key)}">${withGroup ? `<option value="" ${val ? "" : "selected"}>As its group</option>` : ""}${MODES.map(([v, l]) => `<option value="${v}" ${val === v ? "selected" : ""}>${l}</option>`).join("")}</select>`;
    return `<label class="ap-switch"><input type="checkbox" id="ap-pause" ${st.settings.paused ? "checked" : ""}> Pause Auto-pilot ${help("While paused no tool runs in any chat: models can still talk, but every tool answers that Auto-pilot is paused.")}</label>
      <div class="ap-kv" style="margin-top:8px"><span>Paid models ${help("A model costs money when its provider's plan is paid or it has a price. Ask me: a card asks before the first paid answer (once, or for the whole chat). Never: only free and local models are used.")}</span>
        <select id="ap-paid">${MODES.map(([v, l]) => `<option value="${v}" ${st.settings.paid === v ? "selected" : ""}>${l}</option>`).join("")}</select></div>
      <div class="side-title">What it may do ${help("Each group: Allowed (it just does it), Ask me (a card asks you first) or Never (Auto-pilot isn't even offered it). Open a group to set one of its tools on its own; “As its group” means that tool follows the group's setting, and changes when the group does.")}</div>
      ${st.groups.filter((g) => g.installed !== false).map((g) => { const tools = st.tools.filter((t) => t.group === g.id); return `<details class="ap-perm" data-group="${esc(g.id)}" ${AP.permOpen.has(g.id) ? "open" : ""}><summary><span class="grow">${esc(g.name)} ${g.what ? help(g.what) : ""}</span>${seg(g.id, perm[g.id] || g.default)}</summary>
        ${tools.map((t) => `<div class="ap-tool"><span class="grow">${esc(t.name.replace(/_/g, " "))} ${help(t.description)}</span>${seg("tool:" + t.name, perm["tool:" + t.name] || "", true)}</div>`).join("")}</details>`; }).join("")}
      ${st.groups.some((g) => g.installed === false) ? `<div class="side-title">Not available ${help("These groups of tools aren't installed in this studio (each is a folder of the agent autopilot add-on), so Auto-pilot can't do them. " + ADDON_ASK)}</div>` : ""}
      ${st.groups.filter((g) => g.installed === false).map((g) => `<div class="ap-perm ap-notyet"><span class="grow">${esc(g.name)} ${g.what ? help(g.what) : ""}</span><span class="muted" style="font-size:12px">${esc(ADDON_ASK)}</span></div>`).join("")}
      <div class="ap-kv" style="margin-top:10px"><span>Steps per message ${help("At most this many model calls for one message; then it stops and you can press Continue.")}</span><input type="number" id="ap-steps" min="1" max="200" value="${st.settings.max_steps}" style="width:70px"></div>
      <div class="ap-kv"><span>Switches per call ${help("How many models one call may try before it gives up.")}</span><input type="number" id="ap-switches" min="1" max="200" value="${st.settings.max_switches}" style="width:70px"></div>`;
  }
  async function saveSettings(body) {
    try { AP.st = await api("POST", "/settings", body); redrawPanels(); toast("Saved."); }
    catch (e) { toast(e.message); await loadState(false); redrawPanels(); }
  }
  function wirePerm(box) {
    $$(".ap-perm summary .help-i", box).forEach((b) => b.addEventListener("click", (e) => e.preventDefault()));   // (a ? in a group's line explains; it doesn't fold the group)
    $$(".ap-perm[data-group]", box).forEach((d) => d.addEventListener("toggle", () => d.open ? AP.permOpen.add(d.dataset.group) : AP.permOpen.delete(d.dataset.group)));
    $$("select.ap-mode", box).forEach((s) => {
      s.onclick = (e) => e.stopPropagation();   // (it sits in a summary: choosing doesn't fold the group)
      s.onchange = () => { const perm = { ...AP.st.settings.permissions }; if (s.value) perm[s.dataset.perm] = s.value; else delete perm[s.dataset.perm]; saveSettings({ permissions: perm }); };
    });
    $("#ap-pause", box).onchange = (e) => saveSettings({ paused: e.target.checked });
    $("#ap-paid", box).onchange = (e) => saveSettings({ paid: e.target.value });
    $("#ap-steps", box).onchange = (e) => saveSettings({ max_steps: +e.target.value });
    $("#ap-switches", box).onchange = (e) => saveSettings({ max_switches: +e.target.value });
  }

  // Rules & prompts (2026-12-09): rules every chat follows (the add-on's user-data/autopilot/rules.md), and saved
  // prompts the chat box runs as /name.
  function sideRules() {
    const st = AP.st, prompts = st.settings.prompts || [];
    return `<details class="ap-perm" data-rules="rules" ${AP.rulesOpen.has("rules") ? "open" : ""}><summary><span class="grow">Rules for every chat</span><span class="muted" style="font-size:12px">${st.rules ? "set" : "none"}</span></summary>
        <div class="muted" style="font-size:12px;margin:6px 0">${help("Told to every model in every chat, and to the one writing video documents: length, voices, views, what never to do. Your studio's own instructions (Instructions) are told too; these are for Auto-pilot only. Kept in the add-on's user-data as rules.md.")} For example: “Videos are 30 seconds. Front views. Never delete anything.”</div>
        <textarea id="ap-rules" rows="8" maxlength="20000" aria-label="Rules for every chat">${esc(st.rules || "")}</textarea>
        <div class="row" style="justify-content:flex-end;margin-top:6px"><button type="button" class="small" id="ap-rules-save">Save rules</button></div></details>
      <details class="ap-perm" data-rules="prompts" ${AP.rulesOpen.has("prompts") ? "open" : ""}><summary><span class="grow">Saved prompts</span><span class="muted" style="font-size:12px">${prompts.length}</span></summary>
        <div class="muted" style="font-size:12px;margin:6px 0">Type <code>/name</code> in the chat box. Put <code>{topic}</code> in a prompt for a fill-in: <code>/short topic=cats</code>, or it asks.</div>
        ${prompts.map((p, i) => `<div class="ap-tool"><span class="grow" data-tip="${esc(p.text)}"><b>/${esc(p.name)}</b> <span class="muted">${esc(p.text.slice(0, 50))}${p.text.length > 50 ? "…" : ""}</span></span>
          <button type="button" class="ghost icon-btn small" data-pedit="${i}" aria-label="Change /${esc(p.name)}">✎</button><button type="button" class="ghost icon-btn small" data-pdel="${i}" aria-label="Delete /${esc(p.name)}">×</button></div>`).join("") || `<div class="muted" style="font-size:12px">None yet.</div>`}
        <button type="button" class="ghost small" id="ap-pnew" style="margin-top:6px">＋ New prompt</button></details>`;
  }
  function wireRules(box) {
    $$("[data-rules]", box).forEach((d) => d.addEventListener("toggle", () => d.open ? AP.rulesOpen.add(d.dataset.rules) : AP.rulesOpen.delete(d.dataset.rules)));
    $("#ap-rules-save", box).onclick = async () => { const t = $("#ap-rules", box).value; await saveSettings({ rules: t }); };
    const prompts = () => [...(AP.st.settings.prompts || [])];
    const edit = (i) => {
      const p = i >= 0 ? prompts()[i] : { name: "", text: "" };
      modal(`<h2>${i >= 0 ? "Change" : "New"} saved prompt</h2>
        <label for="ap-pn">Name (you type /name)</label><input id="ap-pn" name="name" value="${esc(p.name)}" maxlength="30" pattern="[a-z0-9][a-z0-9\-]{0,29}" required placeholder="short">
        <label for="ap-pt">Text ${help("{word} in braces is a fill-in: asked for when you use it, or given as word=value after the name.")}</label><textarea id="ap-pt" name="text" rows="6" maxlength="4000" required placeholder="Write a 30-second video about {topic} for {project}, then build it.">${esc(p.text)}</textarea>
        <div class="row" style="margin-top:14px;justify-content:flex-end;gap:6px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="ok">Save</button></div>`, async (fd) => {
        const list = prompts(), item = { name: String(fd.get("name")).trim().toLowerCase(), text: String(fd.get("text")).trim() };
        if (i >= 0) list[i] = item; else list.push(item);
        try { AP.st = await api("POST", "/settings", { prompts: list }); toast("Saved."); } catch (e) { toast(e.message); return false; }
      }, { onClose: () => openSettings("rules") });
    };
    $("#ap-pnew", box).onclick = () => edit(-1);
    $$("[data-pedit]", box).forEach((b) => b.onclick = () => edit(+b.dataset.pedit));
    $$("[data-pdel]", box).forEach((b) => b.onclick = () => { const list = prompts(), p = list[+b.dataset.pdel]; if (!confirm(`Delete the saved prompt /${p.name}?`)) return; list.splice(+b.dataset.pdel, 1); saveSettings({ prompts: list }); });
  }

  // Usage: today per model ("3 of 6 today"), resting models, when one runs out at today's pace; caps.
  let USAGE = null;
  async function loadUsage() { try { USAGE = await api("GET", "/usage"); } catch { USAGE = { outlook: [] }; } if (AP.side === "usage" && onPage()) drawSide(); }
  function sideUsage() {
    const st = AP.st, caps = st.settings.caps || {};
    if (!USAGE) { loadUsage(); return `<div class="muted">Loading…</div>`; }
    const rows = (USAGE.outlook || []).filter((o) => o.requests || o.resting_until || o.rpd);
    return `<div class="ap-kv"><span>Today</span><b>${num(st.today.tokens)} tokens · ${money(st.today.cost)}</b></div>
      <div class="side-title">Models today</div>
      ${rows.length ? rows.map((o) => `<div class="ap-use"><div class="row between"><span>${esc(o.label)}</span><span class="muted">${o.rpd ? `${num(o.requests)} of ${num(o.rpd)} today` : `${num(o.requests)} today`}</span></div>
        ${o.rpd ? `<span class="st-meter" style="width:100%"><i style="width:${Math.min(100, o.requests / o.rpd * 100)}%"></i></span>` : ""}
        <div class="muted" style="font-size:11px">${num(o.tokens_in + o.tokens_out)} tokens${o.cost ? ` · ${money(o.cost)}` : ""}${o.resting_until ? ` · <span class="warn-ink">resting until ${esc(o.resting_until)} (${esc(o.resting_why)})</span>` : ""}${o.runs_out_at ? ` · runs out about ${esc(o.runs_out_at)} at this pace` : ""}</div></div>`).join("")
        : `<div class="muted" style="font-size:12px">Nothing used yet today.</div>`}
      <div class="row" style="margin-top:10px"><button type="button" class="ghost small" id="ap-to-caps" data-tip="Caps on tokens and money, per chat and per day">⚙ Caps…</button></div>`;
  }
  function sideLimits() {
    const st = AP.st, caps = st.settings.caps || {};
    return `<div class="side-title">Caps ${help("0 = no cap. A token cap stops the chat and says which one. A money cap leaves paid models out: free models and ones on this Mac go on, and the chat stops only when none of them can answer.")}</div>
      <div class="ap-caps"><label>Tokens per chat<input type="number" min="0" data-cap="chat_tokens" value="${caps.chat_tokens || 0}"></label>
        <label>Tokens per day<input type="number" min="0" data-cap="day_tokens" value="${caps.day_tokens || 0}"></label>
        <label>Money per chat<input type="number" min="0" step="0.01" data-cap="chat_money" value="${caps.chat_money || 0}"></label>
        <label>Money per day<input type="number" min="0" step="0.01" data-cap="day_money" value="${caps.day_money || 0}"></label>
        <label>Currency sign<input maxlength="4" id="ap-cur" value="${esc(st.settings.currency || "$")}"></label></div>`;
  }
  function wireUsage(box) { $("#ap-to-caps", box) && ($("#ap-to-caps", box).onclick = () => openSettings("limits")); }
  function wireLimits(box) {
    $$("[data-cap]", box).forEach((i) => i.onchange = () => { const caps = {}; $$("[data-cap]", box).forEach((x) => { caps[x.dataset.cap] = +x.value || 0; }); saveSettings({ caps }); });
    $("#ap-cur", box) && ($("#ap-cur", box).onchange = (e) => saveSettings({ currency: e.target.value }));
  }

  // ---------------------------------------------------------------- builds the model asked for (run by an open page)
  // build_video can't run on the server alone: scenes are made by the page (voices, generated cards), as ▶ Make all does.
  // While this tab has shown Auto-pilot, it takes waiting builds one at a time and reports back to the chat.
  function startRunner() {
    if (startRunner.on) return;
    startRunner.on = true;
    const tick = async () => {
      try {
        if (!AP.jobBusy && window.pixelStudios?.makeAllScenes && document.body.dataset.makeAll !== "running") {
          window.pixelStudios.autopilotRunner = true;   // (2026-12-09) the studio sees a page takes jobs, so it needn't open a hidden one
          const { jobs = [] } = await api("GET", "/jobs?runner=1");
          const j = jobs[0];
          if (j) await runJob(j);
        }
      } catch { /* the studio is busy or stopped: try again later */ }
      setTimeout(tick, 5000);
    };
    setTimeout(tick, 1500);
  }
  async function makePropJob(j) {
    const player = ADDONS["3d-player"], s = j.spec || {};
    if (!player) throw new Error("The 3D player add-on isn't installed. Contact the app administrator to get it.");
    const engine = (player.propEngines || []).find((e) => e.id === (s.engine || "builtin"));
    if (!engine) throw new Error("That prop maker add-on isn't installed. Contact the app administrator to get it.");
    const base = { x: 0, y: 0.5, z: 0, w: 0.4, h: 0.4, d: 0.4, rx: 0, ry: 0, rz: 0, color: "#b8862f", finish: "matte", hole: false, part: "", pivot: "" };
    const recipe = s.shapes ? engine.fromShapes(s.shapes.map((x) => ({ ...base, ...x })), j.title) : (await engine.recipes()).find((r) => r.id === s.recipe);
    if (!recipe) throw new Error("No such recipe.");
    const glb = await engine.build(recipe, s.values || {});
    const im = await player.import(new File([glb], `${j.title.replace(/[^\w -]+/g, "") || "prop"}.glb`), j.title);
    if (!im) throw new Error("The model couldn't be read.");
    const have = im.tags || [];
    await call("POST", `images/${im.id}`, { description: j.description, source: "Auto-pilot", ...(j.aliases ? { aliases: j.aliases } : {}), tags: [...new Set([...(j.tags || []), ...have])].slice(0, 12) });
    if (s.save_recipe) await engine.save({ ...recipe, name: j.title });
    return { made: [im.id], failed: [], image: im.id };
  }
  async function makeMovementJob(j) {
    const player = ADDONS["3d-player"], s = j.spec || {};
    if (!player?.retargetClip) throw new Error("The movement maker add-on isn't installed. Contact the app administrator to get it.");
    const m = ((await call("GET", "state")).images || []).find((x) => x.id === s.model);
    if (!m?.model) throw new Error("That 3D character isn't there any more.");
    let buf, once = s.once, from;
    if (s.file) {
      const r = await fetch("/user-data/" + s.file.split("/").map(encodeURIComponent).join("/"));
      if (!r.ok) throw new Error("The clip file couldn't be read.");
      buf = await r.arrayBuffer(); from = "imported from a clip file";
    } else {
      const kind = P3B_TYPES[s.kind], values = {};
      for (const p of kind.params) values[p.key] = p.def;
      if (kind.length) values.length = kind.length.def;
      buf = await player.makeClip(s.kind, { ...values, ...(s.values || {}) }); once = kind.once; from = `made with the movement maker (${kind.label}, BoneDry)`;
    }
    const host = document.createElement("div");
    host.style.cssText = "position:fixed;left:-9999px;top:0;width:320px;height:320px";
    document.body.append(host);
    let stage = null;
    try {
      stage = await PS3D.stage(host, { buffer: `/user-data/${m.model}`, view: m.model_meta?.view });
      const res = await player.retargetClip(buf, stage, { once });
      const d = await call("POST", "movements", { name: j.title, description: `3D: ${from}, fitted on a 3D character. Edit its steps like any movement.`, tags: ["3d", "made"], type: "3d", steps: res.steps, when: "always", ...(res.loops ? {} : { once: true }) });
      const id = d?.id || d?.movement?.id || "";
      return { made: [id], failed: [], movement: id };
    } finally { stage?.dispose(); host.remove(); }
  }
  async function runJob(j) {
    const path = `/chats/${encodeURIComponent(j.chat)}/jobs/${encodeURIComponent(j.id)}`;
    try { await api("POST", path, { state: "taken" }); } catch { return; }   // another page took it
    AP.jobBusy = j.id;
    toast(`Auto-pilot: making “${j.title}”…`);
    let report = null, ok = false;
    if (j.kind === "character3d") {   // (2026-12-09) a 3D character the model built: saved as the builder saves one (the poster needs WebGL)
      try {
        const player = ADDONS["3d-player"];
        if (!player) throw new Error("The 3D player add-on isn't installed. Contact the app administrator to get it.");
        const r = await (await fetch("/api/3d-characters/build", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ spec: j.spec }) })).json();
        if (r.error) throw new Error(r.error);
        const bytes = await fetch(`/user-data/${r.file}`).then((x) => x.arrayBuffer());
        const im = await player.import(new File([bytes], `${j.title}.glb`), j.title, j.image ? { id: j.image, rename: true } : {});
        if (!im) throw new Error("The model couldn't be read.");
        await call("POST", "3d-characters/spec", { id: im.id, spec: { ...j.spec, name: j.title } });
        // (2026-12-09) the description, tags and aliases the model gave, kept with what the import set; the source is Auto-pilot
        if (j.description || (j.tags || []).length) {
          const have = (await call("GET", `images/${im.id}`).catch(() => null))?.tags || im.tags || [];
          await call("POST", `images/${im.id}`, { description: j.description, source: "Auto-pilot", ...(j.aliases ? { aliases: j.aliases } : {}), tags: [...new Set([...(j.tags || []), ...have])].slice(0, 12) });
        }
        report = { made: [im.id], failed: [], image: im.id }; ok = true;
      } catch (e) { report = { made: [], failed: [String(e.message || e)] }; }
      try { await api("POST", path, { state: ok ? "done" : "failed", report }); } catch { /* reported next time */ }
      AP.jobBusy = "";
      if (onPage() && AP.cid === j.chat) pollChat();
      return;
    }
    if (j.kind === "prop3d" || j.kind === "movement3d") {   // (2026-12-10) a 3D prop or movement: made with the 3D player's own engines
      try { report = await (j.kind === "prop3d" ? makePropJob(j) : makeMovementJob(j)); ok = true; }
      catch (e) { report = { made: [], failed: [String(e.message || e)] }; }
      try { await api("POST", path, { state: ok ? "done" : "failed", report }); } catch { /* reported next time */ }
      AP.jobBusy = "";
      if (onPage() && AP.cid === j.chat) pollChat();
      return;
    }
    try { report = await window.pixelStudios.makeAllScenes(j.video, { build: true }); ok = !!report && !(report.failed || []).length; }
    catch (e) { report = { failed: [String(e.message || e)] }; }
    if (!report) report = { failed: ["Another make-all was running in this tab"] };
    try { await api("POST", path, { state: ok ? "done" : "failed", report }); } catch { /* reported next time the chat is read */ }
    AP.jobBusy = "";
    if (onPage() && AP.cid === j.chat) pollChat();
  }

  // ================================================================ Connections → AI agents
  const PLAN_BADGE = { free: "ready", paid: "waiting", local: "ready" };
  const provIcon = (p, size = 44) => { const letter = ([...(p.name || "?")][0] || "?").toUpperCase(); let h = 7; for (const ch of p.name || "") h = (h * 31 + ch.charCodeAt(0)) >>> 0;
    return `<span class="avatar letter" style="width:${size}px;height:${size}px;background:hsl(${h % 360} 55% 48%);font-size:${Math.round(size * 0.46)}px">${esc(letter)}</span>`; };
  function providers() { return AP.st?.providers || []; }
  function agentsPage() {
    if (!AP.st) { $("#main").innerHTML = `<div class="card"><h2>AI agents</h2><div class="empty">Loading…</div></div>`; pageTabs(); loadState(false).then(() => { if (CONN_PAGE[view.page]?.kind === "llm") agentsPage(); }); return; }
    const st = AP.st, mine = st.providers || [], used = new Set(mine.map((p) => p.preset).filter(Boolean));
    const usage = Object.fromEntries((USAGE?.outlook || []).map((o) => [o.pm, o]));
    const card = (p) => { const n = (p.models || []).filter((m) => !m.disabled).length, req = (p.models || []).reduce((t, m) => t + (usage[p.id + "/" + m.id]?.requests || 0), 0);
      return `<button type="button" class="site-tile ap-prov" data-prov="${esc(p.id)}" data-tip="${esc(p.url)}">${provIcon(p)}<span class="st-name">${esc(p.name)}</span>
        <span class="badge ${PLAN_BADGE[p.plan] || ""}">${esc(p.plan)}</span>
        <span class="st-used ${p.plan === "local" || p.has_key ? "" : "err"}">${p.plan === "local" ? "on this Mac" : p.has_key ? "key saved" : "no key yet"} · ${n} model${n === 1 ? "" : "s"}</span>
        <span class="st-used ${p.last_test ? (p.last_test.ok ? "" : "err") : "muted"}">${p.last_test ? (p.last_test.ok ? `✓ answered in ${p.last_test.ms} ms` : "✕ test failed") : "not tested yet"}${req ? ` · ${req} today` : ""}</span></button>`; };
    $("#main").innerHTML = `<div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>AI agents</h2>${help("The AI models Auto-pilot talks to. Add a provider, paste its key (it stays on this Mac, in the add-on's user-data, and is never shown again), pick its models and press Test. Then, on the Auto-pilot page, Jobs says which model does what. Free providers have daily limits; when one runs out Auto-pilot switches to the next.")}</div>
        <span class="row" style="gap:8px"><a class="ghost small btn-link" href="/autopilot">Open Auto-pilot</a></span></div>
      <div class="muted">Providers for Auto-pilot: free ones (with daily limits), paid ones (you pay the provider), and models running on this Mac.</div></div>
      <div class="side-title">Your providers</div>
      ${mine.length ? `<div class="site-grid">${mine.map(card).join("")}</div>` : `<div class="muted" style="font-size:12px;margin:6px 0 14px">None yet: add one below.</div>`}
      <div class="side-title row" style="gap:6px">Add a provider <span style="text-transform:none;letter-spacing:0">(from the add-on's settings.txt)</span></div>
      <div class="site-grid">${(st.presets || []).filter((x) => !used.has(x.id)).map((x) => `<button type="button" class="site-tile ap-preset" data-preset="${esc(x.id)}">${provIcon(x)}<span class="st-name">${esc(x.name)}</span><span class="badge ${PLAN_BADGE[x.plan] || ""}">${esc(x.plan)}</span><span class="st-used muted">＋ Add</span></button>`).join("")}
        <button type="button" class="site-tile ap-preset" data-preset=""><span class="avatar letter" style="width:44px;height:44px;background:#888;font-size:22px">＋</span><span class="st-name">Other</span><span class="st-used muted">any OpenAI-style address</span></button></div>`;
    pageTabs();
    $$("[data-prov]").forEach((b) => b.onclick = () => provModal(mine.find((p) => p.id === b.dataset.prov)));
    $$("[data-preset]").forEach((b) => b.onclick = () => { const x = (st.presets || []).find((y) => y.id === b.dataset.preset); provModal(x ? { name: x.name, style: x.style, url: x.url, plan: x.plan, keys_at: x.keys_at, preset: x.id, models: [] } : { name: "", style: "openai", url: "https://", plan: "free + paid", models: [] }); });
    if (!USAGE) loadUsage().then(() => { if (CONN_PAGE[view.page]?.kind === "llm" && !$("#modal").open) agentsPage(); });
  }
  // A provider's pop-up: Details (name, address, key), Models (fetch the list, what each can do, limits, prices), Test.
  function provModal(p, tab = "details") {
    const isNew = !p.id, models = (p.models || []).map((m) => ({ ...m }));
    const local = /^https?:\/\/(127\.0\.0\.1|localhost|\[::1\]|[^/]*\.localhost)(:|\/|$)/i.test(p.url || "");
    const modelRow = (m, i) => `<tr data-mi="${i}"><td><input data-k="id" value="${esc(m.id)}" aria-label="Model id"></td><td><input data-k="label" value="${esc(m.label || "")}" placeholder="(its id)" aria-label="Shown as"></td>
      <td><input type="checkbox" data-k="tools" ${m.tools !== false ? "checked" : ""} aria-label="Uses tools"></td><td><input type="checkbox" data-k="vision" ${m.vision ? "checked" : ""} aria-label="Sees pictures"></td>
      <td><input type="number" min="0" data-k="context" value="${m.context || ""}" placeholder="?" aria-label="Context tokens"></td><td><input type="number" min="0" data-k="rpd" value="${m.rpd || ""}" placeholder="?" aria-label="Requests per day"></td>
      <td><input type="number" min="0" step="0.01" data-k="price_in" value="${m.price_in || ""}" placeholder="0" aria-label="Price in"></td><td><input type="number" min="0" step="0.01" data-k="price_out" value="${m.price_out || ""}" placeholder="0" aria-label="Price out"></td>
      <td><input type="checkbox" data-k="paid" ${m.paid ? "checked" : ""} aria-label="Paid"></td><td><input type="checkbox" data-k="disabled" ${m.disabled ? "checked" : ""} aria-label="Off"></td><td><button type="button" class="ghost icon-btn small" data-mdel="${i}" aria-label="Remove model">×</button></td></tr>`;
    const t = p.last_test;
    modal(`<h2>${isNew ? "Add a provider" : esc(p.name)}</h2>
      ${tabBar([["details", "Details"], ["models", `Models <span class="muted">${models.length}</span>`], ["test", "Test"]], tab, { attr: "pvtab", label: "Provider" })}
      <div class="pv-pane" data-pane="details">
        <label>Name</label><input name="name" value="${esc(p.name)}" maxlength="60" required>
        <div class="row" style="gap:10px"><div class="grow"><label>API style ${help("openai: most providers and local servers (Groq, OpenRouter, Mistral, Cerebras, OpenAI, FreeLLMAPI, Ollama, LM Studio). anthropic: Claude. gemini: Google Gemini.")}</label>
          <select name="style">${["openai", "anthropic", "gemini"].map((s) => `<option ${p.style === s ? "selected" : ""}>${s}</option>`).join("")}</select></div>
          <div class="grow"><label>Plan ${help("free: costs nothing (with limits). paid: you pay per use. free + paid: some models are free; mark the paid ones under Models. Addresses on this Mac are always local and never paid.")}</label>
          <select name="plan">${["free", "free + paid", "paid"].map((s) => `<option ${p.plan === s ? "selected" : ""}>${s}</option>`).join("")}</select></div></div>
        <label>Address</label><input name="url" value="${esc(p.url)}" required placeholder="https://…/v1">
        ${local ? `<div class="muted" style="font-size:12px;margin-top:8px">On this Mac: most local servers need no key. Paste one only if yours asks for it (FreeLLMAPI: its unified API key, copied from the FreeLLMAPI app).</div>` : ""}<label>Key${local ? " (optional)" : ""} ${help("Pasted here, kept on this Mac only (in the add-on's user-data, readable by you alone), sent only to this provider. It is never shown again, nor sent to the page, the chats or the logs.")}</label>
        <div class="row" style="gap:6px"><input name="key" type="password" autocomplete="off" spellcheck="false" placeholder="${p.has_key ? "paste another key to add it" : "paste your key"}"></div>
        ${p.has_key ? `<div class="muted" style="font-size:12px;margin-top:4px">${p.key_count || 1} key${(p.key_count || 1) === 1 ? "" : "s"} saved ${help("Several keys can share the load: each is used until it hits its limit, then the next takes over at once. Paste another key and press Save to add it. Keys are never shown again.")}</div>
          <div class="row" style="gap:4px;flex-wrap:wrap;margin-top:4px">${Array.from({ length: p.key_count || 1 }, (_, i) => `<button type="button" class="ghost small pv-rmkey" data-n="${i + 1}" data-tip="Remove key ${i + 1}" aria-label="Remove key ${i + 1}">🗑 ${i + 1}</button>`).join("")}</div>` : ""}
        ${p.keys_at && !local ? `<div class="muted" style="font-size:12px;margin-top:4px">Get a key: ${outLink(p.keys_at)}</div>` : ""}
        <label class="ap-switch" style="margin-top:10px"><input type="checkbox" name="disabled" ${p.disabled ? "checked" : ""}> Turned off (Auto-pilot doesn't use it)</label></div>
      <div class="pv-pane" data-pane="models" hidden>
        <div class="row" style="gap:6px;margin:8px 0"><button type="button" class="ghost small" id="pv-fetch" data-tip="Ask the provider which models it has (needs the key saved first), then tick the ones to add or Add all">Fetch the list</button><span class="muted" style="font-size:12px" id="pv-fetch-out"></span></div>
        <div id="pv-found"></div>
        <div class="pv-models"><table><thead><tr><th>Model id ${help("The name the provider knows the model by. It's sent with every request, so it must match exactly.")}</th><th>Shown as ${help("Your own short name for it in Jobs and in chats. Empty: its id.")}</th><th>Tools ${help("It can call tools. Talking and planning needs this: the chat makes things in the studio through tools. Untick it for a model that can't, or its answers fail.")}</th><th>Sees ${help("It can look at pictures. Only these do Looking at pictures (checking drawings and frames).")}</th><th>Context ${help("How many tokens it can read at once (its context window). A long chat is summarised to fit. Empty: not known.")}</th><th>Per day ${help("Requests per day the provider allows you. Auto-pilot counts them and moves to the next model before it runs out. Empty: not known (it learns from the provider's limit answers).")}</th><th>In ${help("Price per million tokens sent to it, in your currency sign (Settings → Caps). Any price makes it a paid model.")}</th><th>Out ${help("Price per million tokens it writes back. Any price makes it a paid model.")}</th><th>Paid ${help("It costs money. Paid models follow Settings → Permissions → Paid models (Ask me or Never). Models on this Mac are never paid.")}</th><th>Off ${help("Kept in the list but not used by Auto-pilot.")}</th><th></th></tr></thead>
          <tbody id="pv-rows">${models.map(modelRow).join("")}</tbody></table></div>
        <div class="row" style="gap:6px;margin-top:6px"><input id="pv-newid" placeholder="Add a model by its id" style="max-width:280px"><button type="button" class="ghost small" id="pv-add">＋ Add</button></div></div>
      <div class="pv-pane" data-pane="test" hidden>
        <div class="muted" style="font-size:12px;margin:8px 0">Asks one model to reply “OK” (a few tokens). Save first if you changed anything.</div>
        <div class="row" style="gap:6px"><select id="pv-tmodel">${models.filter((m) => !m.disabled).map((m) => `<option value="${esc(m.id)}">${esc(m.label || m.id)}</option>`).join("")}</select><button type="button" class="small" id="pv-test" ${isNew ? "disabled data-tip=\"Save it first\"" : ""}>▶ Test</button></div>
        <div id="pv-tout" style="margin-top:8px">${testBox(t)}</div></div>
      <div class="row" style="margin-top:14px;gap:6px">${isNew ? "" : `<button type="button" class="ghost small danger" id="pv-remove">Remove provider</button>`}<span class="grow"></span>
        <button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="ok">${isNew ? "Add" : "Save"}</button></div>`, async (fd) => {
      readRows();
      const body = { id: p.id || "", preset: p.preset || "", keys_at: p.keys_at || "", name: fd.get("name"), style: fd.get("style"), url: fd.get("url"), plan: fd.get("plan"), disabled: fd.get("disabled") === "on", models, last_test: p.last_test };
      const key = (fd.get("key") || "").trim();
      if (key) { body.key = key; if (p.has_key) body.add_key = true; }   // (2026-12-09) a key pasted for a provider that has one is added (several share the load)
      try { await api("POST", "/providers", body); await loadState(false); agentsPage(); toast(isNew ? "Added. Pick its models, then Test." : "Saved."); }
      catch (e) { toast(e.message); return false; }
    }, { cls: "wide" });
    const root = $("#modal-body");
    $$("[data-pvtab]", root).forEach((b) => b.onclick = () => { readRows(); $$("[data-pvtab]", root).forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-selected", String(x === b)); }); $$(".pv-pane", root).forEach((x) => { x.hidden = x.dataset.pane !== b.dataset.pvtab; }); if (b.dataset.pvtab === "test") fillTestModels(); });
    function readRows() { $$("#pv-rows tr", root).forEach((tr) => { const m = models[+tr.dataset.mi]; if (!m) return; $$("[data-k]", tr).forEach((i) => { m[i.dataset.k] = i.type === "checkbox" ? i.checked : i.type === "number" ? (+i.value || 0) : i.value.trim(); }); }); }
    function redrawRows() { $("#pv-rows", root).innerHTML = models.map(modelRow).join(""); wireRows(); $("[data-pvtab=models]", root).innerHTML = `Models <span class="muted">${models.length}</span>`; }
    function wireRows() { $$("[data-mdel]", root).forEach((b) => b.onclick = () => { readRows(); models.splice(+b.dataset.mdel, 1); redrawRows(); }); }
    function fillTestModels() { $("#pv-tmodel", root).innerHTML = models.filter((m) => !m.disabled && m.id).map((m) => `<option value="${esc(m.id)}">${esc(m.label || m.id)}</option>`).join(""); }
    const addModel = (id) => { id = id.trim(); if (id && !models.some((m) => m.id === id)) models.push({ id, ...guessModel(id) }); };
    wireRows();
    $("#pv-add", root).onclick = () => { readRows(); addModel($("#pv-newid", root).value); $("#pv-newid", root).value = ""; redrawRows(); };
    $("#pv-fetch", root).onclick = async () => {
      if (isNew) { $("#pv-fetch-out", root).textContent = "Save it (with its key) first."; return; }
      $("#pv-fetch-out", root).textContent = "Asking…";
      try { const r = await api("POST", `/providers/${encodeURIComponent(p.id)}/models`, {}); readRows(); found = (r.models || []).filter((id) => !models.some((m) => m.id === id)); $("#pv-fetch-out", root).textContent = `${(r.models || []).length} found, ${found.length} not in your list yet.`; drawFound(); }
      catch (e) { $("#pv-fetch-out", root).textContent = e.message; }
    };
    // (2026-12-09, Ayan) what Fetch found: tick the ones to add, or Add all (all shown, when filtered); Save keeps them
    let found = [];
    function drawFound() {
      const box = $("#pv-found", root);
      if (!found.length) { box.innerHTML = ""; return; }
      box.innerHTML = `<div class="pv-found"><div class="row" style="gap:6px;flex-wrap:wrap"><input type="search" id="pv-ffilter" placeholder="Filter, e.g. gemini" aria-label="Filter the models found" style="max-width:220px">
          <button type="button" class="small" id="pv-addall">Add all</button><button type="button" class="ghost small" id="pv-addtick">Add ticked</button><button type="button" class="ghost small" id="pv-fclose">Close</button></div>
        <div class="pv-flist">${found.map((id) => `<label class="pv-fi"><input type="checkbox" value="${esc(id)}"> ${esc(id)}</label>`).join("")}</div></div>`;
      const shown = () => $$(".pv-fi", box).filter((l) => !l.hidden);
      const label = () => { const f = $("#pv-ffilter", box).value.trim(); $("#pv-addall", box).textContent = f ? `Add all ${shown().length} shown` : `Add all ${found.length}`; };
      const add = (ids) => { readRows(); ids.forEach(addModel); found = found.filter((id) => !ids.includes(id)); redrawRows(); drawFound();
        $("#pv-fetch-out", root).textContent = `${ids.length} added${found.length ? `, ${found.length} left` : ""}. Save to keep them; untick Tools or tick Sees as each model can.`; };
      $("#pv-ffilter", box).oninput = (e) => { const f = e.target.value.trim().toLowerCase(); $$(".pv-fi", box).forEach((l) => { l.hidden = !!f && !l.textContent.toLowerCase().includes(f); }); label(); };
      $("#pv-addall", box).onclick = () => add(shown().map((l) => $("input", l).value));
      $("#pv-addtick", box).onclick = () => { const ids = $$(".pv-fi input:checked", box).map((i) => i.value); if (!ids.length) { toast("Tick some first, or Add all."); return; } add(ids); };
      $("#pv-fclose", box).onclick = () => { found = []; drawFound(); };
      label();
    }
    $("#pv-test", root).onclick = async () => {
      $("#pv-tout", root).innerHTML = `<span class="muted">Asking…</span>`;
      try { const r = await api("POST", `/providers/${encodeURIComponent(p.id)}/test`, { model: $("#pv-tmodel", root).value }); p.last_test = r.test || r; $("#pv-tout", root).innerHTML = testBox(p.last_test); loadState(false); }
      catch (e) { $("#pv-tout", root).innerHTML = `<div class="err">${esc(e.message)}</div>`; }
    };
    $$(".pv-rmkey", root).forEach((b) => b.onclick = async () => {
      if (!confirm(`Remove key ${b.dataset.n} of ${p.name}? Auto-pilot can't use it until you paste it again.`)) return;
      try { const r = await api("POST", `/providers/${encodeURIComponent(p.id)}/key`, { remove: +b.dataset.n }); p.has_key = r.has_key; p.key_count = r.key_count; await loadState(false); toast("Key removed."); provModal({ ...p, models }, "details"); } catch (e) { toast(e.message); }
    });
    $("#pv-remove", root) && ($("#pv-remove", root).onclick = async () => {
      if (!confirm(`Remove ${p.name} and its saved key? Jobs that list its models skip them.`)) return;
      try { await api("DELETE", `/providers/${encodeURIComponent(p.id)}`); $("#modal").close(); await loadState(false); agentsPage(); } catch (e) { toast(e.message); }
    });
    if (tab !== "details") $(`[data-pvtab=${tab}]`, root)?.click();
  }
  const testBox = (t) => t ? `<div class="row" style="gap:8px;flex-wrap:wrap"><span class="badge ${t.ok ? "ready" : "error"}">${t.ok ? "works" : "problem"}</span><span class="muted" style="font-size:12px">${esc(fmtWhen(t.at))} · ${esc(t.model || "")} · ${t.ms} ms${t.tokens ? ` · ${t.tokens} tokens` : ""}</span></div>
    ${t.error ? `<div class="err" style="font-size:12px;margin-top:4px">${esc(t.error)}</div>` : ""}${t.preview ? `<pre class="api-test-pre">${esc(t.preview)}</pre>` : ""}` : `<span class="muted" style="font-size:12px">Not tested yet.</span>`;

  // ---------------------------------------------------------------- the pinned chat (2026-12-09, Ayan: "allow pinning the agent chat to the
  // screen so we can chat and do other things together ... collapsible as well"). A small chat panel at the bottom right of every page of
  // the studio except Auto-pilot's own, with the chat you were in; ▾ folds it to its title bar, ✕ to a button. Open or folded is kept.
  const ALONE = !!new URLSearchParams(location.search).get("alone") && location.pathname.startsWith("/autopilot");   // (on its own the page is Auto-pilot: no pinned chat; AP.runner is set by any visit to the page, so it can't tell)
  const DOCK = { open: !!prefs.apDock?.open, ctx: prefs.apDock?.ctx !== false, sig: "" };
  const saveDock = () => { prefs.apDock = { open: DOCK.open, ctx: DOCK.ctx }; savePrefs(); };
  const dockShown = () => agentsOn() && !onPage() && !ALONE;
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
    const show = agentsOn() && !onPage() && !ALONE;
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
          <button type="button" class="apd-btn" id="apd-full" data-tip="Open the full Auto-pilot page" aria-label="Open the Auto-pilot page">⤢</button>
          <button type="button" class="apd-btn" id="apd-min" data-tip="Collapse to the bottom of the screen" aria-label="Collapse the chat">▾</button></div>
        <div class="apd-body">
          <select id="apd-chat" aria-label="Chat">${chats.slice(0, 40).map((x) => `<option value="${esc(x.id)}" ${x.id === AP.cid ? "selected" : ""}>${esc(x.title || "New chat")}</option>`).join("")}<option value="" ${AP.cid ? "" : "selected"}>＋ New chat</option></select>
          <div class="ap-log apd-log" id="apd-log"></div>
          <label class="apd-ctx" data-tip="Adds what you're looking at (the video and scene) to each message, so “fix this” knows where"><input type="checkbox" id="apd-ctx" ${DOCK.ctx ? "checked" : ""}><span>Tell it what I'm looking at</span></label>
          <div class="apd-input-row"><textarea id="apd-input" rows="2" placeholder="Message Auto-pilot…" aria-label="Message"></textarea>
            <div class="apd-btns"><button type="button" class="apd-btn stop" id="apd-stop" data-tip="Stop after the step under way" aria-label="Stop" hidden>■</button><button type="button" class="apd-btn send" id="apd-send" data-tip="Send (Enter)" aria-label="Send">➤</button></div></div></div>`;
      $("#apd-min").onclick = () => { DOCK.open = false; saveDock(); drawDock(); };
      $("#apd-full").onclick = () => { go("autopilot", AP.cid || ""); };
      $("#apd-chat").onchange = (e) => { openChat(e.target.value); };
      $("#apd-ctx").onchange = (e) => { DOCK.ctx = e.target.checked; saveDock(); };
      $("#apd-stop").onclick = () => act("stop");
      const inp = $("#apd-input"); inp.value = AP.draft || "";
      inp.oninput = () => { AP.draft = inp.value; setDraft(inp.value); };
      inp.onkeydown = (e) => { if (e.key === "Enter" && !e.shiftKey && !e.isComposing) { e.preventDefault(); dockSend(); } };
      $("#apd-send").onclick = dockSend;
      $("#apd-log").dataset.fresh = "1";
    }
    $(".apd-status", d).innerHTML = status;
    $(".apd-title", d).textContent = c?.title || "Auto-pilot";
    $("#apd-stop") && ($("#apd-stop").hidden = !working);
    $("#apd-send") && ($("#apd-send").disabled = !!working);
    const lg = $("#apd-log"); if (!lg) return;
    const atEnd = lg.dataset.fresh === "1" || lg.scrollHeight - lg.scrollTop - lg.clientHeight < 40;
    lg.dataset.fresh = "";
    lg.innerHTML = c ? AP.log.map(entry).join("") : `<div class="ap-hello muted">Say what you'd like made or fixed. Try “fix the open reviews on this video”.</div>`;
    if (atEnd) lg.scrollTop = lg.scrollHeight;
    $$("[data-copy]", lg).forEach((b) => b.onclick = () => { const l = AP.log.find((x) => x.n === +b.dataset.copy); if (l) copyToast(l.text, "Copied."); });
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
  const dockTick = () => { const d = $("#ap-dock"), want = agentsOn() && !onPage() && !ALONE; if (!d || d.hidden === want) { if (want && !AP.st) loadState(false).then(drawDock); drawDock(); if (dockShown() && AP.cid && !AP.timer) pollChat(); } };

  // In the background on any page of this tab: the chat list's dots and waiting builds stay current.
  setInterval(() => { if (onPage() && !typing() && !(AP.chat && AP.chat.state === "working")) loadState(); }, 15000);
  if (new URLSearchParams(location.search).get("alone") && location.pathname.startsWith("/autopilot")) AP.runner = true;

  // On its own (/addon/agent-autopilot?alone=1) the add-on's page is Auto-pilot; inside the studio its page stays AI Scripts.
  const scriptsPage = ADDONS["agent-autopilot"]?.page;
  Object.assign(ADDONS["agent-autopilot"] ||= {}, { page: (main) => view.page === "addon" ? page() : scriptsPage?.(main), autopilot: () => page(), agentsPage: () => agentsPage(), providers: () => providers(), autopilotState: () => AP, apParts: { entry, holdButton } });   // (apParts: for the page checks, static/selftest.js)
  // Its place in the studio: the Auto-pilot page with its left-menu entry, and Connections → AI agents → Providers
  const offOr = (fn) => () => agentsOn() ? fn() : null;
  addOnPage("autopilot", { label: "Auto-pilot", icon: ICON, render: () => agentsOn() ? page() : noAgentPage(`${appIcon(ICON, 26)} Auto-pilot`) });
  addOnConnGroup(["agents", "AI agents", "ai-agents", [["ai-agents", "providers", "Providers", "llm", "", "ai-agents",
    { render: () => { if (agentsOn()) return agentsPage(); $("#main").innerHTML = noAgent("AI agents"); pageTabs(); }, list: () => offOr(providers)() || [] }]]]);
})();

// (2026-12-09, found adding Google AI Studio: all 50 models came in as "can't see pictures", and its speech, image and music
// models as chat models) A model's likely abilities from its id, so nobody has to tick boxes; still changeable by hand.
function guessModel(id) {
  const s = id.toLowerCase();
  if (/(tts|image|imagen|veo|lyria|transcribe|whisper|embed|aqa|robotics|computer-use|deep-research|banana|guard|moderation|rerank)/.test(s)) return { tools: false, vision: false, disabled: true };
  const vision = /(gemini|gemma-?3|gemma-?4|vision|[-_]vl\b|vl-|omni|gpt-4o|gpt-4\.1|gpt-5|claude|pixtral|llava|llama-?4|llama-3\.2-(11|90)b|qwen.*vl)/.test(s);
  return { tools: true, vision };
}

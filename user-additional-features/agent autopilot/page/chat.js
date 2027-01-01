// Auto-pilot (2026-12-08, owner): chat with an AI model you connect (Connections → AI agents) and it makes things in the
// studio with the tools you allow. The page part of the agent autopilot add-on; the server part is server/web/AutopilotRoutes.java
// (routes under /api/autopilot). Split into the files addon.json lists, which share the page's one scope (see README.md here);
// what the studio calls is put on ADDONS["agent-autopilot"] (autopilot, agentsPage, providers). The page and its
// left-menu entry are added from here (addOnPage: 2026-12-09); Connections → AI agents → Providers is the studio's tab, which asks agentsPage.
  const AP_ICON = "/addons/agent-autopilot/page/icons/autopilot.svg";   // (the add-on's own picture)
  const AP = { st: null, loading: null, cid: prefs.apChat || "", chat: null, log: [], since: 0, side: ["chats", "chat", "usage"].includes(prefs.apSide) ? prefs.apSide : "chat", set: prefs.apSet || "jobs", timer: 0, listTimer: 0,
    runner: false, jobBusy: "", lastState: {}, draft: "", openSteps: new Set(), permOpen: new Set(), rulesOpen: new Set(), edits: {}, reasons: {} };
  const api = (method, path, body) => fetch("/api/autopilot" + path, { method, headers: body ? { "Content-Type": "application/json" } : {}, body: body ? JSON.stringify(body) : undefined })
    .then(async (r) => { const d = await r.json().catch(() => ({})); if (!r.ok) throw new Error(d.error || d.message || `failed (${r.status})`); return d; });
  // the Auto-pilot page: /autopilot[/<chat>], or /addon/agent-autopilot (how it opens on its own: start.sh)
  const onPage = () => view.page === "autopilot" || (view.page === "addon" && view.reelId === "agent-autopilot");
  // (2026-12-19, owner: "each chat can have a unique url based on its uid") a chat's address: /autopilot/<chat id>; on its own
  // (/addon/agent-autopilot?alone=1, start.sh) it is ?chat=<chat id> on that address, so a chat opened there can be shared or kept too
  const apAddon = () => view.page === "addon" && view.reelId === "agent-autopilot";
  const urlChat = () => view.page === "autopilot" ? (/^(workflows|mcp)/.test(String(view.reelId || "")) ? "" : view.reelId) : apAddon() ? new URLSearchParams(location.search).get("chat") || "" : "";   // (2026-12-19) /autopilot/workflows… is the Workflows section
  function chatAddr(cid) {
    if (view.page === "autopilot") return addr("autopilot", cid) + location.search;
    const q = new URLSearchParams(location.search);
    if (cid) q.set("chat", cid); else q.delete("chat");
    return location.pathname + (q.toString() ? "?" + q.toString() : "");
  }
  // the address follows the chat on screen (and the page's view with it, 2026-12-09: else the 15-second refresh went back to
  // the chat the page was opened on)
  function showChatAddr(cid) {
    if (!onPage()) return;
    const to = chatAddr(cid);
    if (location.pathname + location.search !== to) { history.replaceState(null, "", to); view = parseHash(); }
  }
  const chatLink = (cid) => location.origin + (view.page === "autopilot" || !apAddon() ? addr("autopilot", cid) : chatAddr(cid));
  const money = (v) => `${AP.st?.settings?.currency || "$"}${(+v || 0).toFixed(v && v < 0.01 ? 4 : 2)}`;
  const apNum = (n) => (+n || 0).toLocaleString();
  const MODES = [["allowed", "Allowed"], ["ask", "Ask me"], ["never", "Never"]];
  // (2026-12-17, owner: "move the chat list to the right menu as a tab only") the chat list is the side panel's Chats tab
  const SIDE = [["chats", "Chats"], ["chat", "This chat"], ["usage", "Usage"]];
  // (2026-12-09, owner) what every chat shares is in ⚙ Settings (a pop-up from the page's header), not the side panel
  const SETS = [["general", "General", "Pause it, and how far it goes on its own."], ["jobs", "Jobs", "Which models do each kind of work."], ["perm", "Permissions", "What it does by itself, what it asks about first, and what it never does."],
    ["mcp", "MCP server", "Let other AI assistants on this computer use the studio."], ["rules", "Rules & prompts", "What every chat is told, and prompts you keep."], ["limits", "Caps", "The most a chat or a day may use."]];

  // (one load at a time: a second call waits for the one under way instead of returning at once)
  function loadState(redraw = true) {
    AP.loading ||= api("GET", "").then((st) => { AP.st = st; }, (e) => { AP.st = AP.st || { error: e.message }; }).finally(() => { AP.loading = null; });
    return AP.loading.then(() => { if (redraw && onPage() && !typing()) apPage(); });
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
    AP.draft = drafts()[draftKey()] || ""; const inp = $("#ap-input"); if (inp) inp.value = AP.draft;
    const dinp = $("#apd-input"); if (dinp) dinp.value = AP.draft;
    showChatAddr(cid);   // each chat has its own address (chatAddr)
    AP.chat = null; AP.log = []; AP.since = 0; AP.openSteps.clear();
    if (cid) await pollChat(); else { clearTimeout(AP.timer); AP.timer = 0; }
    apDraw(); drawDock();   // (2026-12-12) the pinned chat too: it wasn't redrawn, so a chat picked there (or a new one) didn't show
  }
  // (2026-12-12) an empty chat to
  // write in, on the page (＋ by Chats, which had no action) and in the pinned chat (＋, or ＋ New chat in its list);
  // the chat is made when the first message is sent
  function newChat() {
    if (AP.cid || AP.chat) openChat("");
    else { apDraw(); drawDock(); }
    setTimeout(() => (onPage() ? $("#ap-input") : $("#apd-input"))?.focus(), 0);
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
    } catch (e) { if (/No such chat/i.test(e.message)) { AP.cid = ""; AP.chat = null; apDraw(); return; } }
    const busy = AP.chat && (AP.chat.state === "working" || AP.chat.queued || AP.chat.running);
    clearTimeout(AP.timer);   // (one timer, however many polls ran)
    AP.timer = setTimeout(pollChat, busy ? 1000 : 5000);
  }
  // Desktop notice when a chat waits for you or ends while this tab is in the background (only if you allowed notices).
  function notify(text) {
    if (!document.hidden || !("Notification" in window) || Notification.permission !== "granted") return;
    try { new Notification("Auto-pilot", { body: text, icon: AP_ICON }); } catch { /* not allowed here */ }
  }
  function askNotices() { if ("Notification" in window && Notification.permission === "default") Notification.requestPermission().catch(() => {}); }

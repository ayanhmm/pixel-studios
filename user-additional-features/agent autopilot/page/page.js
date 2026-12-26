// Auto-pilot: the Auto-pilot page's frame and header.
  // ---------------------------------------------------------------- the page
  // (2026-12-19, owner) the page's two sections: Agent Chat (the chats) and Workflows (workflows-page.js). (2026-12-20, owner: "in
  // auto pilot page, the headings should also change based on the tab/section selected - agent chat/ agent workflows") the
  // second is called Agent Workflows, and data-sections lets the top bar name the section picked
  const apSections = (on) => tabBar([["chat", "Agent Chat"], ["workflows", "Agent Workflows"], ["mcp", "MCP server"]], on, { attr: "apsec", cls: "sub-nav ap-sections", label: "Auto-pilot sections", navAttrs: "data-sections" });
  function wireSections() {
    $$("[data-apsec]").forEach((b) => b.onclick = () => { if (b.dataset.apsec === "workflows") wfGo(""); else if (b.dataset.apsec === "mcp") mcpGo(); else { if (wfOn() || mcpOn()) { history.pushState(null, "", addr("autopilot", AP.cid)); view = parseHash(); } apPage(); } });
  }
  function apPage() {
    AP.runner = true; startRunner();
    if (wfOn()) { wfPage(); return; }
    if (mcpOn()) { mcpPage(); return; }
    if (!AP.st) { $("#main").innerHTML = `<div class="card"><h2>${appIcon(AP_ICON, 26)} Auto-pilot</h2><div class="empty">Loading…</div></div>`; loadState(); return; }
    if (urlChat() && urlChat() !== AP.cid) { openChat(urlChat()); return; }
    apDraw();
    if (AP.cid && !AP.chat) openChat(AP.cid);
  }
  // (2026-12-09, owner: "allow renaming the chats") a chat's name typed in place: double-click or F2 on it in the list,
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
      await loadState(false); apDraw();
    };
    inp.onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); finish(true); } else if (e.key === "Escape") { e.preventDefault(); finish(false); } };
    inp.onblur = () => finish(true);
  }
  function apDraw() {
    if (!onPage() || AP.renaming) return;
    const st = AP.st;
    if (st.error) { $("#main").innerHTML = `<div class="card"><h2>Auto-pilot</h2><div class="err">${esc(st.error)}</div></div>`; return; }
    const ready = (st.models || []).some((m) => m.ready);
    // (2026-12-12) the studio redraws the page every 2 s while anything changes: the chat
    // itself (its Stop button, the box being typed in) is kept as it is and put back, so a press on it is never lost
    const keepMain = $("#ap-main"), active = document.activeElement, hadFocus = !!(keepMain && active && keepMain.contains(active));
    const sel = hadFocus && "selectionStart" in active ? [active.selectionStart, active.selectionEnd] : null;
    $("#main").innerHTML = `${apSections("chat")}<div class="ap-page">
      <div class="ap-head tb-moved" aria-hidden="false"><div class="row" style="gap:8px">${appIcon(AP_ICON, 26)}<h2>Auto-pilot</h2>
        ${help("Tell an AI model what you want and it makes it in the studio: it reads your projects and guides, writes video documents, makes videos and builds them, with the tools you allow (Site Settings → Auto-pilot → Permissions). Connect models under Connections → AI agents; Site Settings → Auto-pilot → Jobs says which model does what, and when one runs out it switches to the next and says so here. Your keys stay on this Mac; chats are kept in the add-on's user-data.")}</div>
        </div></div>
      ${ready ? "" : `<div class="card ap-empty"><b>Connect a model first.</b> <span class="muted">Open Connections → AI agents, add a provider (free ones: Groq, Google AI Studio (Gemini), OpenRouter… or a model on this Mac like Ollama), paste its key and press Test.</span>
        <div style="margin-top:8px"><a href="/connections/agents/providers" class="btn-link">Open AI agents</a></div></div>`}
      <div class="ap-grid">
        <div class="ap-main card" id="ap-main"></div>
        <div class="ap-sidecol"><div class="ap-actions">${st.settings.paused ? `<button type="button" class="badge waiting ap-paused" data-tip="Paused (Site Settings → Auto-pilot → Permissions): no tool runs until you turn it back on">paused</button>` : ""}
          <span class="muted" style="font-size:var(--size-small)" data-tip="Tokens and money used today, all chats, and today's caps (Usage)">${apNum(st.today.tokens)}${st.settings.caps?.day_tokens ? ` of ${apNum(st.settings.caps.day_tokens)}` : ""} tokens today${st.today.cost || st.settings.caps?.day_money ? ` · ${money(st.today.cost)}${st.settings.caps?.day_money ? ` of ${money(st.settings.caps.day_money)}` : ""}` : ""}</span>
          <button type="button" class="small" id="ap-new-chat" data-tip="Start a new chat (all chats are in the Chats tab on the right)">＋ New chat</button>
          <button type="button" class="small" id="ap-pin" data-tip="Pin this chat to the corner of every other page, so you can chat while you work there (▾ folds it, ✕ closes it)">📌 Pin to screen</button></div>
          <div class="ap-side card" id="ap-side"></div></div>
      </div></div>`;
    wireSections();
    $("#ap-new-chat").onclick = () => newChat();
    $("#ap-pin").onclick = () => { DOCK.open = true; saveDock(); toast("Pinned: the chat is at the bottom right of every other page"); go("home"); };
    $(".ap-paused") && ($(".ap-paused").onclick = () => apOpenSettings("perm"));
    if (keepMain) $("#ap-main").replaceWith(keepMain);
    if (hadFocus && document.activeElement !== active) { active.focus(); if (sel) try { active.setSelectionRange(sel[0], sel[1]); } catch { /* not a text box */ } }   // (2026-12-12) taken out and put back: the box being typed in keeps the cursor
    drawChat(); drawSide();
  }

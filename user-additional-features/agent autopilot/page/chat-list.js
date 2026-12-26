// Auto-pilot: the chat list, and how a chat's messages are drawn.
  // ---- the chat list (2026-12-09): pinned first, then by day; a search looks in names and everything said or done
  const dayOf = (iso) => { const d = new Date(iso), t = new Date(); t.setHours(0, 0, 0, 0); const n = Math.floor((t - new Date(d.getFullYear(), d.getMonth(), d.getDate())) / 864e5); return n <= 0 ? "Today" : n === 1 ? "Yesterday" : n < 7 ? "Last 7 days" : n < 30 ? "Last 30 days" : "Older"; };
  const drafts = () => prefs.apDrafts || {};
  function chatRow(c) {
    return `<button type="button" class="ap-chat-row ${c.id === AP.cid ? "on" : ""}" data-chat="${esc(c.id)}" data-tip="${esc(c.status || c.state)} · double-click or F2 to rename · Delete key or right-click to delete">
      <span class="ap-dot ${esc(c.waiting ? "waiting" : c.state)}"></span><span class="ap-chat-name"><span class="ap-chat-t">${c.pinned ? `<span aria-label="pinned">📌</span> ` : ""}${esc(c.title || "New chat")}</span>${c.hit ? `<span class="ap-hit">${esc(c.hit)}</span>` : ""}</span>${drafts()[c.id] && c.id !== AP.cid ? `<span class="ap-draft" data-tip="A message you haven't sent yet">draft</span>` : ""}</button>`;
  }
  // (2026-12-17) undo one message's work (from the chat or the pinned chat)
  function wireUndo(root) {
    $$("[data-undo]", root).forEach((b) => b.onclick = async () => {
      const c = AP.chat; if (!c) return;
      if (!confirm("Undo everything Auto-pilot did for this message? Videos it changed go back to how they were before it (later edits to them are lost), and videos, projects and pictures it made go to Recently deleted.")) return;
      b.disabled = true;
      try { const r = await api("POST", `/chats/${encodeURIComponent(c.id)}/undo`, { turn: +b.dataset.undo }); toast((r.report || []).join("; ") || "Nothing to undo."); await pollChat(); }
      catch (e) { b.disabled = false; toast(e.message); }
    });
  }
  function chatList(st) {
    if (AP.q) return AP.found ? AP.found.map(chatRow).join("") || `<div class="muted" style="font-size:var(--size-small)">No chat has “${esc(AP.q)}”.</div>` : `<div class="muted" style="font-size:var(--size-small)">Searching…</div>`;
    const chats = st.chats || [];
    if (!chats.length) return `<div class="muted" style="font-size:var(--size-small)">No chats yet.</div>`;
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
  // (2026-12-09, owner: "I don't see any option to delete chats") from This chat, This chat → Delete chat,
  // or Delete / right-click on a chat in the list. A pinned chat must be unpinned first.
  async function deleteChat(c) {
    if (c.pinned) { toast("Unpin it first (📌 Unpin in This chat), then delete it."); return; }
    if (!confirm(`Delete the chat “${c.title || "New chat"}”? What it made stays in the studio.`)) return;
    try {
      await api("DELETE", `/chats/${encodeURIComponent(c.id)}`);
      const d = { ...drafts() }; delete d[c.id]; prefs.apDrafts = d;
      if (c.id === AP.cid) { AP.cid = ""; AP.chat = null; AP.log = []; prefs.apChat = ""; showChatAddr(""); }
      savePrefs();
      if (AP.found) AP.found = AP.found.filter((x) => x.id !== c.id);
      await loadState(false); apDraw(); toast("Deleted.");
    } catch (e) { toast(e.message); }
  }

  const fmtText = (t) => esc(t).replace(/```[a-z]*\n?([\s\S]*?)```/g, (_, code) => `<pre class="ap-code">${code}</pre>`)
    .replace(/\*\*([^*\n]+)\*\*/g, "<b>$1</b>").replace(/`([^`\n]+)`/g, "<code>$1</code>").replace(/\n/g, "<br>");
  function entry(l) {
    const c = AP.chat;
    const copy = `<button type="button" class="ghost icon-btn small ap-copy" data-copy="${l.n}" aria-label="Copy this message" data-tip="Copy">⧉</button>`;
    // (2026-12-17) ↶ Undo under a message puts back everything Auto-pilot did for it
    const undo = l.kind === "user" && l.turn && c && c.state !== "working" && !c.running && !c.queued && (c.undoable || []).includes(l.turn)
      ? `<div class="ap-undo-row"><button type="button" class="ghost small ap-undo" data-undo="${l.turn}" data-tip="Put back everything Auto-pilot did for this message: changed videos go back to how they were before it, and what it made goes to Recently deleted">↶ Undo</button></div>` : "";
    if (l.kind === "user") return `<div class="ap-msg me">${fmtText(l.text)}${copy}</div>${undo}`;
    if (l.kind === "assistant") return `<div class="ap-msg ai">${fmtText(l.text)}${l.model ? `<div class="ap-by">${esc(l.model)}</div>` : ""}${copy}</div>`;
    if (l.kind === "step") return `<details class="ap-step ${l.ok === false ? "bad" : ""}" data-n="${l.n}" ${AP.openSteps.has(l.n) ? "open" : ""}><summary><span class="ap-tick">${l.ok === false ? "✕" : "✓"}</span> ${esc(l.text)}</summary>${l.detail ? `<pre class="ap-detail">${esc(l.detail)}</pre>` : ""}</details>`;
    if (l.kind === "approval") {
      const a = (c?.approvals || []).find((x) => x.id === l.approval) || {};
      const open = a.state === "open", del = a.group === "deleting";
      const q = a.kind === "tool" ? `<div class="ap-ask-q">Allow ${esc((a.tool || "").replace(/_/g, " "))}?</div><div class="muted" style="font-size:var(--size-small)">${esc(open ? l.text : a.text || l.text)}</div>` : `<div class="ap-ask-q">${esc(l.text)}</div>${a.cost ? `<div class="muted" style="font-size:var(--size-small)">${esc(a.cost)}</div>` : ""}`;
      const hasArgs = a.args && Object.keys(a.args).length;
      return `<div class="ap-ask ${open ? "open" : ""}" data-ap="${esc(a.id || "")}">${q}
        ${open && hasArgs ? argFields(a) : hasArgs ? `<details class="ap-args"><summary>Details${a.edited ? " (changed by you)" : ""}</summary><pre class="ap-detail">${esc(JSON.stringify(a.args, null, 2))}</pre></details>` : ""}
        ${open && a.kind === "tool" ? `<input class="ap-reason" data-reason placeholder="Why not? (optional, with Deny: Auto-pilot is told)" aria-label="Why not" value="${esc(AP.reasons[a.id] || "")}">` : ""}
        ${open ? `<div class="row" style="gap:6px;margin-top:8px">${del ? `<button type="button" class="danger small ap-hold" data-how="once" data-tip="Hold to confirm">Hold to allow once</button>`
          : `<button type="button" class="small" data-how="once">Allow once</button><button type="button" class="ghost small" data-how="chat" data-tip="Allow this here until the chat ends">For this chat</button>`}
          <button type="button" class="ghost small" data-how="deny">Deny</button></div>`
          : `<div class="muted" style="font-size:var(--size-small);margin-top:4px">${esc({ once: "Allowed once", chat: "Allowed for this chat", deny: "Denied" }[a.state] || a.state || "")}${a.edited ? " · with your changes" : ""}${a.reason ? ` · ${esc(a.reason)}` : ""}</div>`}</div>`;
    }
    if (l.kind === "error") return `<div class="ap-note err">${esc(l.text)}</div>`;
    if (l.kind === "switch") return `<div class="ap-note switch">⇄ ${esc(l.text)}</div>`;
    if (l.kind === "picture" && String(l.url || "").startsWith("/user-data/")) return `<figure class="ap-note ap-pic"><a href="${esc(l.url)}" target="_blank" rel="noopener"><img src="${esc(l.url)}" alt="${esc(l.text)}" style="max-width:100%;border-radius:var(--round-box)"></a><figcaption class="muted" style="font-size:var(--size-small)">${esc(l.text)}</figcaption></figure>`;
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
  // (2026-12-21, owner: "whenever a new step or tool used text is appearing on the chat box, the scroll bar automatically is
  // moving towards the top. It should not. It should stay where it was.") A chat's log is no longer rewritten whole on every
  // poll: when the new log only adds lines (the usual case), they are appended, so what you are reading, its open steps and
  // its pictures stay put. Only a changed line (an answered OK, a step's result) rewrites it, and then the place is kept,
  // also while its pictures load (they had no height yet, so the place was cut short and the log jumped up).
  function apLogPut(lg, html, atEnd) {
    const was = lg._apHtml;
    if (typeof was === "string" && was && html.startsWith(was)) { if (html.length > was.length) lg.insertAdjacentHTML("beforeend", html.slice(was.length)); }
    else {
      const top = lg.scrollTop;
      lg.innerHTML = html;
      if (!atEnd) {
        lg.scrollTop = top;
        const keep = () => { if (lg._apHtml === html && lg.scrollHeight - lg.clientHeight >= top) lg.scrollTop = top; };
        $$("img", lg).forEach((i) => { if (!i.complete) i.addEventListener("load", keep, { once: true }); });
      }
    }
    lg._apHtml = html;
  }
  function drawChat() {
    const box = $("#ap-main");
    if (!box || AP.renaming) return;
    const c = AP.chat, keepText = $("#ap-input")?.value ?? AP.draft;
    const scrolled = $("#ap-log"), atEnd = !scrolled || scrolled.scrollHeight - scrolled.scrollTop - scrolled.clientHeight < 40, prevTop = scrolled ? scrolled.scrollTop : 0;
    const working = c && (c.state === "working" || c.queued), stopping = working && !!c.stopping;
    const top = c ? `<span class="row ap-title-row">${c.pinned ? `<span aria-label="pinned" data-tip="Pinned: kept at the top">📌</span>` : ""}<b class="ap-title" data-tip="Double-click to rename">${esc(c.title)}</b></span>
        <span class="row" style="gap:6px">${c.model ? `<span class="badge" data-tip="The model that answered last">${esc(c.model)}</span>` : ""}
          <span class="ap-status ${esc(c.state)}">${working ? `<span class="ap-spin"></span>` : ""}${esc(c.status || c.state)}</span></span>` : `<b>New chat</b><span class="muted" style="font-size:var(--size-small)">Say what you'd like made.</span>`;
    const logHtml = c ? AP.log.map(entry).join("") : `<div class="ap-hello muted">For example: “Write a 30-second video about why cats purr for Funny Animals, then build it.” It asks before anything you set to Ask me (building and deleting at first).</div>`;
    // (2026-12-12) the input row and its buttons are drawn once per chat and only changed
    // when what they show changes: redrawing them every second while a chat works swallowed clicks on Stop
    const sig = [working ? 1 : 0, stopping ? 1 : 0, c && ["stopped", "failed"].includes(c.state) ? 1 : 0].join("");
    const cid = c?.id || "";
    if (box.dataset.cid !== cid || !$("#ap-log", box) || !$("#ap-input", box)) {
      box.dataset.cid = cid; box.dataset.sig = "";
      box.innerHTML = `<div class="ap-top row between"></div><div class="ap-log" id="ap-log"></div>
      <button type="button" class="small ap-down" id="ap-down" hidden>↓ Newest</button>
      <div class="ap-slash" id="ap-slash" hidden></div>
      <div class="ap-input-row"><textarea id="ap-input" rows="2" placeholder="Message Auto-pilot (Enter sends, Shift+Enter for a new line, / for a saved prompt)" aria-label="Message"></textarea>
        <div class="ap-btns"></div></div>`;
      $("#ap-input", box).value = keepText;
      const input = $("#ap-input", box);
      input.oninput = () => { AP.draft = input.value; setDraft(input.value); slashHints(); };
      input.onkeydown = (e) => { if (e.key === "Enter" && !e.shiftKey && !e.isComposing) { e.preventDefault(); send(); } };
      slashHints();
    }
    $(".ap-top", box).innerHTML = top;
    apLogPut($("#ap-log", box), logHtml, atEnd);
    if (box.dataset.sig !== sig) {
      box.dataset.sig = sig;
      const btns = $(".ap-btns", box);
      btns.innerHTML = `${working ? `<button type="button" class="ghost" id="ap-stop" data-tip="Stop now: a model's answer or a wait ends at once; a tool already running finishes first" ${stopping ? "disabled" : ""}>${stopping ? "Stopping…" : "Stop"}</button>` : ""}
          ${c && ["stopped", "failed"].includes(c.state) ? `<button type="button" class="ghost" id="ap-cont" data-tip="Go on from where it stopped">Continue</button>` : ""}
          <button type="button" id="ap-send" ${working ? "disabled" : ""}>Send</button>`;
      $("#ap-send", btns).onclick = send;
      const stopBtn = $("#ap-stop", btns);
      // on pointerdown too, so a redraw between press and release can't lose it; shown as Stopping… at once
      if (stopBtn) stopBtn.onclick = stopBtn.onpointerdown = (e) => { if (e.type === "pointerdown" && e.button !== 0) return; if (stopBtn.disabled) return; stopBtn.disabled = true; stopBtn.textContent = "Stopping…"; apAct("stop").then((ok) => { if (!ok) { stopBtn.disabled = false; stopBtn.textContent = "Stop"; } }); };
      $("#ap-cont", btns) && ($("#ap-cont", btns).onclick = () => apAct("continue"));
      a11y(btns);
    }
    const lg = $("#ap-log");
    if (atEnd) { lg.scrollTop = lg.scrollHeight; AP.newBelow = false; } else { if (scrolled) lg.scrollTop = prevTop; if (AP.log.length > (AP.seenLen || 0)) AP.newBelow = true; }
    AP.seenLen = AP.log.length;
    const down = $("#ap-down"), showDown = () => { const far = lg.scrollHeight - lg.scrollTop - lg.clientHeight > 80; down.hidden = !far; if (!far) AP.newBelow = false; down.textContent = AP.newBelow ? "↓ New messages" : "↓ Newest"; };
    lg.onscroll = showDown; showDown();
    down.onclick = () => { lg.scrollTo({ top: lg.scrollHeight, behavior: "smooth" }); AP.newBelow = false; };
    wireLog(box);
    const titleEl = $(".ap-title", box);
    // (2026-12-09, owner) the title renames on a double-click; Rename, Pin, Export and Delete are in the side panel's This chat
    if (titleEl && c) titleEl.ondblclick = () => renameInline($(".ap-title-row", box), c.id, c.title);
    a11y($("#ap-log", box)); a11y($(".ap-top", box));
    if (c) drawSide();
  }
  /** What can be pressed in a chat's lines: copy, undo, a step's details, and a question's boxes and buttons (the Auto-pilot page and the pinned box). */
  function wireLog(box) {
    $$("[data-copy]", box).forEach((b) => b.onclick = () => { const l = AP.log.find((x) => x.n === +b.dataset.copy); if (l) copyToast(l.text, "Copied."); });
    wireUndo(box);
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

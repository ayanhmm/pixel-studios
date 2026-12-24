// Auto-pilot: the side panel, and the settings panels in Site Settings → Auto-pilot.
  // ---------------------------------------------------------------- the side panel
  function drawSide() {
    const box = $("#ap-side");
    if (!box || box.contains(document.activeElement) && document.activeElement.matches("input, select, textarea")) return;
    box.innerHTML = tabBar(SIDE.map(([k, l]) => [k, l]), AP.side, { attr: "apside", label: "Auto-pilot settings", cls: "ap-tabs" }) + `<div class="ap-pane">${{ chats: sideChats, chat: sideChat, usage: sideUsage }[AP.side]()}</div>`;
    $$("[data-apside]", box).forEach((b) => b.onclick = () => { AP.side = prefs.apSide = b.dataset.apside; savePrefs(); drawSide(); if (AP.side === "usage") loadUsage(); });
    ({ chats: wireChats, chat: wireChat, usage: wireUsage })[AP.side](box);
    a11y(box);
  }
  // (2026-12-18, owner) The settings every chat shares are no longer a pop-up of their own: they are the sub-sections of Site Settings → Auto-pilot
  // (Jobs, Permissions, Rules & prompts, Caps; the chat box switch is core's). Each change is saved as it's made.
  const SET_PANEL = { general: [sideGeneral, wireGeneral], jobs: [sideJobs, wireJobs], perm: [sidePerm, wirePerm], rules: [sideRules, wireRules], limits: [sideLimits, wireLimits] };
  // (2026-12-24, owner) MCP server, beside Permissions: drawn by its own folder inside this add-on (user-accessible-functionalities/
  // mcp server, ADDONS["autopilot-mcp-server"].settingsPanel). Without that folder the section stays and says it isn't installed.
  const MCP_MISSING = { load: () => Promise.resolve(), wire: () => {},
    render: () => missingAddOnHtml("Auto-pilot: MCP server") + `<div class="muted" style="font-size:12px">It would let AI assistants on this computer (Claude Code, Claude Desktop) use the studio with Auto-pilot's tools.</div>` };
  const mcpPanel = () => ADDONS["autopilot-mcp-server"]?.settingsPanel || MCP_MISSING;
  if (typeof SITE_SETTINGS !== "undefined") SETS.forEach(([k, label]) => {
    if (SITE_SETTINGS.some((x) => x.id === "ap-" + k)) return;
    SITE_SETTINGS.push({ id: "ap-" + k, group: "autopilot", sub: label, when: () => agentsOn(),
      panel: k === "mcp" ? { load: () => mcpPanel().load(), render: () => mcpPanel().render(), wire: (box) => { mcpPanel().wire(box); a11y(box); } }
        : { load: () => (AP.st?.settings ? Promise.resolve() : loadState(false)), render: () => (AP.st?.settings ? SET_PANEL[k][0]() : `<div class="muted">Not loaded yet.</div>`), wire: (box) => { if (AP.st?.settings) { SET_PANEL[k][1](box); a11y(box); } } } });
  });
  function apOpenSettings(tab = "jobs") { siteSettings({ group: "autopilot", sub: (SETS.find(([k]) => k === tab) || SETS[0])[1] }); }
  const redrawPanels = () => { drawSide(); if (typeof ssPanelsRedraw === "function") ssPanelsRedraw(); };

  // (2026-12-17) the chat list: ＋ New chat, a search in names and everything said or done, then the chats
  function sideChats() {
    return `<div class="row between"><b>Chats</b><button type="button" class="icon-only" id="ap-new" data-tip="New chat" aria-label="New chat">＋</button></div>
      <input type="search" id="ap-q" class="ap-q" placeholder="Search chats" aria-label="Search chats (names and what was said)" value="${esc(AP.q || "")}">
      <div class="ap-chats">${chatList(AP.st)}</div>`;
  }
  function wireChats(box) {
    $("#ap-new", box).onclick = () => newChat();
    $("#ap-q", box).oninput = (e) => { clearTimeout(AP.qTimer); AP.qTimer = setTimeout(() => search(e.target.value), 250); };
    wireRows(AP.st);
  }
  function sideChat() {
    const c = AP.chat;
    if (!c) return `<div class="muted" style="font-size:12px">Start a chat, or pick one under Chats. Here you'll see what it made, what it used, and Revert.</div>`;
    const made = c.made || [];
    const link = (m) => m.kind === "video" && reelOf(m.id) ? `<a href="${addr(m.project || reelOf(m.id).project_id, m.id)}">${esc(m.name || m.id)}</a>` : m.kind === "project" && projectOf(m.id) ? `<a href="${addr(m.id)}">${esc(m.name || m.id)}</a>` : esc(m.name || m.id);
    return `<div class="ap-kv"><span>Model</span><b>${esc(c.model || "none yet")}</b></div>
      <div class="ap-kv"><span>Used</span><b>${apNum(c.usage?.tokens_in + c.usage?.tokens_out)}${AP.st.settings.caps?.chat_tokens ? ` of ${apNum(AP.st.settings.caps.chat_tokens)}` : ""} tokens${c.usage?.cost || AP.st.settings.caps?.chat_money ? ` · ${money(c.usage?.cost)}${AP.st.settings.caps?.chat_money ? ` of ${money(AP.st.settings.caps.chat_money)}` : ""}` : ""}</b></div>
      <div class="ap-kv"><span>Drafts</span><b>${(c.drafts || []).length}</b></div>
      ${(c.allow || []).length ? `<div class="ap-kv"><span>Allowed here</span><b>${esc(c.allow.join(", "))}</b></div>` : ""}
      ${(c.page_jobs || []).length ? `<div class="side-title">Builds</div>${c.page_jobs.map((j) => `<div class="ap-kv"><span>${esc(j.title)}</span><b class="${j.state === "failed" ? "err" : ""}">${esc(j.state)}</b></div>`).join("")}` : ""}
      <div class="side-title">Made or changed</div>
      ${made.length ? `<ul class="ap-made">${made.map((m) => `<li>${esc(m.action || "made")} ${esc(m.kind)} ${link(m)}</li>`).join("")}</ul>` : `<div class="muted" style="font-size:12px">Nothing yet.</div>`}
      <div class="row" style="gap:6px;margin-top:12px;flex-wrap:wrap">
        ${made.length ? `<button type="button" class="ghost small" id="ap-revert" data-tip="Made videos and projects go to Recently deleted; changed videos get their earlier version back">Revert</button>` : ""}
        <button type="button" class="ghost small" id="ap-rename">Rename</button>
        <button type="button" class="ghost small" id="ap-pin-side" aria-pressed="${c.pinned ? "true" : "false"}" data-tip="${c.pinned ? "Take it off the top of the list" : "Keep it at the top of the list; a pinned chat can't be deleted"}">📌 ${c.pinned ? "Unpin" : "Pin"}</button>
        <button type="button" class="ghost small" id="ap-link" data-tip="Copy this chat's own address (it opens this chat)">🔗 Copy link</button>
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
      try { await api("POST", `/chats/${encodeURIComponent(c.id)}/rename`, { title: fd.get("title") }); await loadState(false); AP.chat.title = fd.get("title"); apDraw(); } catch (e) { toast(e.message); return false; }
    });
    $("#ap-export", box).onclick = () => exportChat(c);
    $("#ap-link", box).onclick = () => navigator.clipboard.writeText(chatLink(c.id)).then(() => toast("Link copied: it opens this chat."), () => prompt("This chat's address:", chatLink(c.id)));
    $("#ap-pin-side", box).onclick = async () => { try { await api("POST", `/chats/${encodeURIComponent(c.id)}/pin`, { pinned: !c.pinned }); c.pinned = !c.pinned; toast(c.pinned ? "Pinned." : "Unpinned."); await loadState(false); apDraw(); } catch (err) { toast(err.message); } };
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
        <ol class="ap-order">${list.map((pm, i) => { const m = models.find((x) => x.pm === pm); return `<li draggable="true" data-li="${i}"><span class="ap-grip" aria-hidden="true" data-tip="Drag to change the order">⠿</span><span class="grow">${esc(modelLabel(pm))}${m?.paid ? ` <span class="badge waiting">paid</span>` : ""}${m && !m.ready ? ` <span class="badge error" data-tip="No key yet">no key</span>` : ""}${!m ? ` <span class="badge error">gone</span>` : ""}</span>
          <button type="button" class="ghost icon-btn small" data-mv="-1" data-i="${i}" aria-label="Move up" ${i ? "" : "disabled"}>↑</button><button type="button" class="ghost icon-btn small" data-mv="1" data-i="${i}" aria-label="Move down" ${i < list.length - 1 ? "" : "disabled"}>↓</button><button type="button" class="ghost icon-btn small" data-rm="${i}" aria-label="Take off the list">×</button></li>`; }).join("")}</ol>
        <select class="ap-add" aria-label="Add a model to ${esc(j.name)}"><option value="">＋ Add a model…</option>${models.filter((m) => !list.includes(m.pm)).map((m) => `<option value="${esc(m.pm)}">${esc(m.label)}${m.paid ? " (paid)" : m.local ? " (this Mac)" : ""}</option>`).join("")}</select></details>`; }).join("")}
      <label class="row" style="gap:8px;margin-top:10px;align-items:flex-start"><input type="checkbox" id="ap-auto-rank" data-onoff style="width:auto;margin-top:3px" ${st.settings.auto_rank ? "checked" : ""}>
        <span>Order by recent success ${help("Instead of always asking the models in the order above, ask first the ones that worked most often for this job lately (their last 20 answers; a model with fewer than 3 counts as middling, so new ones get a turn). Limits and rests don't count against a model. Off: your order is used as it is.")}</span></label>
      <label class="row ap-hidden-page" style="gap:8px;margin-top:10px;align-items:flex-start"><input type="checkbox" id="ap-hidden-page" data-onoff style="width:auto;margin-top:3px" ${st.settings.hidden_page === false ? "" : "checked"}>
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
      // (2026-12-17, owner) drag a model up or down the list (↑ and ↓ stay, for the keyboard)
      let from = -1;
      $$(".ap-order li", d).forEach((li) => {
        li.addEventListener("dragstart", (e) => { from = +li.dataset.li; li.classList.add("dragging"); e.dataTransfer.effectAllowed = "move"; try { e.dataTransfer.setData("text/plain", String(from)); } catch { /* */ } });
        li.addEventListener("dragend", () => { from = -1; $$(".ap-order li", d).forEach((x) => x.classList.remove("dragging", "drop-before", "drop-after")); });
        li.addEventListener("dragover", (e) => {
          if (from < 0) return;
          e.preventDefault();
          const r = li.getBoundingClientRect(), after = e.clientY > r.top + r.height / 2;
          $$(".ap-order li", d).forEach((x) => x.classList.remove("drop-before", "drop-after"));
          li.classList.add(after ? "drop-after" : "drop-before");
        });
        li.addEventListener("drop", (e) => {
          e.preventDefault();
          const r = li.getBoundingClientRect(), to = +li.dataset.li + (e.clientY > r.top + r.height / 2 ? 1 : 0);
          if (from < 0) return;
          const moved = apMove(list, from, to);
          from = -1;
          if (moved) save(job, moved);
        });
      });
      $(".ap-add", d).onchange = (e) => { if (e.target.value) { list.push(e.target.value); save(job, list); } };
    });
  }
  const KEEP_JOB = new Set();
  // The list with item `from` moved so it lands before item `to` (to = length: last); null when nothing moves.
  function apMove(list, from, to) {
    if (from < 0 || from >= list.length || to < 0 || to > list.length || to === from || to === from + 1) return null;
    const out = [...list], [x] = out.splice(from, 1);
    out.splice(to > from ? to - 1 : to, 0, x);
    return out;
  }

  // Permissions: each group of tools Allowed / Ask me / Never, a tool on its own if you like; Pause; paid models.
  // (2026-12-18, owner) General: what is not a permission (pause, limits of one message, reviews, accuracy scores)
  function sideGeneral() {
    const st = AP.st;
    return `<label class="ap-switch"><input type="checkbox" id="ap-pause" ${st.settings.paused ? "checked" : ""}> Pause Auto-pilot ${help("While paused no tool runs in any chat: models can still talk, but every tool answers that Auto-pilot is paused.")}</label>
      <div class="ap-kv" style="margin-top:10px"><span>Steps per message ${help("At most this many model calls for one message; then it stops and you can press Continue.")}</span><input type="number" id="ap-steps" min="1" max="200" value="${st.settings.max_steps}" style="width:70px"></div>
      <div class="ap-kv"><span>Switches per call ${help("How many models one call may try before it gives up.")}</span><input type="number" id="ap-switches" min="1" max="200" value="${st.settings.max_switches}" style="width:70px"></div>
      <div class="ap-kv"><span>Reviews after a Compile ${help("After it compiles a video, Auto-pilot watches it: the studio's checks (loudness, voice over music, dead air, black or still picture, words cut off or too small, captions over faces) and pictures of each scene against its script. It fixes what it finds and compiles again, this many times for one message. 0: it doesn't, unless you ask.")}</span><input type="number" id="ap-review" min="0" max="3" value="${st.settings.review_rounds ?? 0}" style="width:70px"></div>
      ${(() => { const ca = st.settings.catalog_accuracy || {}; return `<label class="ap-switch" style="margin-top:10px"><input type="checkbox" id="ap-acc-on" ${ca.on ? "checked" : ""}> Use accuracy scores when picking Catalog items ${help("When Auto-pilot searches the Catalog, each item's accuracy (0 to 100, from its scores in ✎ Edit → Accuracy score) says what to do with it: use it as it is, look at it first, or make a new one. Off: it sees the accuracy but decides itself.")}</label>
      <div class="ap-acc" ${ca.on ? "" : "hidden"}><div class="ap-kv"><span>Use as it is from ${help("Items with at least this accuracy are used as they are.")}</span><input type="number" id="ap-acc-use" min="0" max="100" value="${ca.use_at ?? 80}" style="width:70px"></div>
        <div class="ap-kv"><span>Look at it first from ${help("Items with at least this accuracy (and items with no score) are looked at before they are used. Below it, Auto-pilot doesn't get them and makes a new one when nothing else fits.")}</span><input type="number" id="ap-acc-review" min="0" max="100" value="${ca.review_at ?? 50}" style="width:70px"></div>
        <div class="ap-kv"><span>Formula ${help("How an item's accuracy is worked out. Empty: the average of its scores. Also: min, max, latest, user (your own scores), scorers (everyone else's), by(\"Scorer name\"), either(user, avg), numbers, + - * / and brackets.")}</span><input type="text" id="ap-acc-formula" value="${esc(ca.formula || "")}" placeholder="avg" style="width:160px"></div></div>`; })()}`;
  }
  function sidePerm() {
    const st = AP.st, perm = st.settings.permissions || {};
    const seg = (key, val, withGroup = false) => `<select class="ap-mode" data-perm="${esc(key)}" aria-label="${esc(key)}">${withGroup ? `<option value="" ${val ? "" : "selected"}>As its group</option>` : ""}${MODES.map(([v, l]) => `<option value="${v}" ${val === v ? "selected" : ""}>${l}</option>`).join("")}</select>`;
    return `<div class="ap-kv" style="margin-top:8px"><span>Paid models ${help("A model costs money when its provider's plan is paid or it has a price. Ask me: a card asks before the first paid answer (once, or for the whole chat). Never: only free and local models are used.")}</span>
        <select id="ap-paid">${MODES.map(([v, l]) => `<option value="${v}" ${st.settings.paid === v ? "selected" : ""}>${l}</option>`).join("")}</select></div>
      <div class="side-title">What it may do ${help("Each group: Allowed (it just does it), Ask me (a card asks you first) or Never (Auto-pilot isn't even offered it). Open a group to set one of its tools on its own; “As its group” means that tool follows the group's setting, and changes when the group does.")}</div>
      ${st.groups.filter((g) => g.installed !== false).map((g) => { const tools = st.tools.filter((t) => t.group === g.id); return `<details class="ap-perm" data-group="${esc(g.id)}" ${AP.permOpen.has(g.id) ? "open" : ""}><summary><span class="grow">${esc(g.name)} ${g.what ? help(g.what) : ""}</span>${seg(g.id, perm[g.id] || g.default)}</summary>
        ${tools.map((t) => `<div class="ap-tool"><span class="grow">${esc(t.name.replace(/_/g, " "))} ${help(t.description)}</span>${seg("tool:" + t.name, perm["tool:" + t.name] || "", true)}</div>`).join("")}</details>`; }).join("")}
      ${st.groups.some((g) => g.installed === false) ? `<div class="side-title">Not available ${help("These groups of tools aren't installed in this studio (each is a folder of the agent autopilot add-on, and some work through another add-on, named beside them), so Auto-pilot can't do them. " + ADDON_ASK)}</div>` : ""}
      ${st.groups.filter((g) => g.installed === false).map((g) => `<div class="ap-perm ap-notyet"><span class="grow">${esc(g.name)} ${g.what ? help(g.what) : ""}</span><span class="muted" style="font-size:12px">${g.needs ? esc("Needs " + g.needs + ". ") : ""}${esc(ADDON_ASK)}</span></div>`).join("")}`;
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
    $("#ap-paid", box).onchange = (e) => saveSettings({ paid: e.target.value });
  }
  function wireGeneral(box) {
    $("#ap-pause", box).onchange = (e) => saveSettings({ paused: e.target.checked });
    $("#ap-steps", box).onchange = (e) => saveSettings({ max_steps: +e.target.value });
    $("#ap-switches", box).onchange = (e) => saveSettings({ max_switches: +e.target.value });
    $("#ap-review", box).onchange = (e) => saveSettings({ review_rounds: +e.target.value });
    // (2026-12-17, owner) accuracy scores when Auto-pilot picks Catalog items: off by default
    const acc = (part) => saveSettings({ catalog_accuracy: part });
    $("#ap-acc-on", box).onchange = (e) => acc({ on: e.target.checked });
    $("#ap-acc-use", box).onchange = (e) => acc({ use_at: +e.target.value });
    $("#ap-acc-review", box).onchange = (e) => acc({ review_at: +e.target.value });
    $("#ap-acc-formula", box).onchange = (e) => acc({ formula: e.target.value.trim() });
  }

  // Rules & prompts (2026-12-09): rules every chat follows (the add-on's user-data/autopilot/rules.md), and saved
  // prompts the chat box runs as /name.
  // (2026-12-17, owner) The owner's guides the writing model always gets (Settings → Rules & prompts), at most 5.
  let AP_GUIDES = null;
  async function loadApGuides() { try { AP_GUIDES = (await fetch("/api/guides").then((r) => r.json())).guides || []; } catch { AP_GUIDES = []; } if (typeof ssPanelsRedraw === "function") ssPanelsRedraw(); }
  function writerGuidesBox() {
    const picked = AP.st.settings.writer_guides || [];
    if (!AP_GUIDES) { loadApGuides(); return `<div class="muted" style="font-size:12px">Loading your guides…</div>`; }
    if (!AP_GUIDES.length) return `<div class="muted" style="font-size:12px">You have no guides yet. Write one in Instructions → Guides, then pick it here.</div>`;
    // (2026-12-21, owner) a search box over the list, and the list shows 10 at a time with a thin scroll bar (core ui/long-lists.js)
    const n = AP_GUIDES.length;
    return `<input type="search" class="list-q" placeholder="Search ${n} guide${n === 1 ? "" : "s"}…" aria-label="Search your guides">`
      + `<div class="cap-list ap-wg-list">` + AP_GUIDES.map((g) => `<label class="ap-tool" style="gap:6px"><input type="checkbox" data-wguide="${esc(g.id)}" ${picked.includes(g.id) ? "checked" : ""}><span class="grow">${esc(g.title || g.id)}${g.group ? ` <span class="muted">${esc(g.group)}</span>` : ""}</span></label>`).join("")
      + picked.filter((id) => !AP_GUIDES.some((g) => g.id === id)).map((id) => `<label class="ap-tool" style="gap:6px"><input type="checkbox" data-wguide="${esc(id)}" checked><span class="grow muted">${esc(id)} (deleted)</span></label>`).join("") + `</div>`;
  }
  function sideRules() {
    const st = AP.st, prompts = st.settings.prompts || [], wg = st.settings.writer_guides || [];
    return `<details class="ap-perm" data-rules="writer" ${AP.rulesOpen.has("writer") ? "open" : ""}><summary><span class="grow">Always give the writer these guides</span><span class="muted" style="font-size:12px">${wg.length ? `${wg.length} of 5` : "none"}</span></summary>
        <div class="muted" style="font-size:12px;margin:6px 0">${help("The model that writes whole video documents gets these with its first request, so it never has to ask for them. Guides a chat read are given too. At most 5 guides in all, each cut at about 30,000 characters.")} Pick up to 5 of your guides.</div>
        ${writerGuidesBox()}</details>`
      + `<details class="ap-perm" data-rules="rules" ${AP.rulesOpen.has("rules") ? "open" : ""}><summary><span class="grow">Rules for every chat</span><span class="muted" style="font-size:12px">${st.rules ? "set" : "none"}</span></summary>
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
    $$("[data-wguide]", box).forEach((x) => x.onchange = () => {
      const ids = $$("[data-wguide]", box).filter((y) => y.checked).map((y) => y.dataset.wguide);
      if (ids.length > 5) { x.checked = false; toast("At most 5 guides."); return; }
      saveSettings({ writer_guides: ids });
    });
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
      }, { onClose: () => apOpenSettings("rules") });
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
    return `<div class="ap-kv"><span>Today</span><b>${apNum(st.today.tokens)} tokens · ${money(st.today.cost)}</b></div>
      <div class="side-title">Models today</div>
      ${rows.length ? rows.map((o) => `<div class="ap-use"><div class="row between"><span>${esc(o.label)}</span><span class="muted">${o.rpd ? `${apNum(o.requests)} of ${apNum(o.rpd)} today` : `${apNum(o.requests)} today`}</span></div>
        ${o.rpd ? `<span class="st-meter" style="width:100%"><i style="width:${Math.min(100, o.requests / o.rpd * 100)}%"></i></span>` : ""}
        <div class="muted" style="font-size:11px">${apNum(o.tokens_in + o.tokens_out)} tokens${o.cost ? ` · ${money(o.cost)}` : ""}${o.resting_until ? ` · <span class="warn-ink">resting until ${esc(o.resting_until)} (${esc(o.resting_why)})</span>` : ""}${o.runs_out_at ? ` · runs out about ${esc(o.runs_out_at)} at this pace` : ""}</div></div>`).join("")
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
  function wireUsage(box) { $("#ap-to-caps", box) && ($("#ap-to-caps", box).onclick = () => apOpenSettings("limits")); }
  function wireLimits(box) {
    $$("[data-cap]", box).forEach((i) => i.onchange = () => { const caps = {}; $$("[data-cap]", box).forEach((x) => { caps[x.dataset.cap] = +x.value || 0; }); saveSettings({ caps }); });
    $("#ap-cur", box) && ($("#ap-cur", box).onchange = (e) => saveSettings({ currency: e.target.value }));
  }

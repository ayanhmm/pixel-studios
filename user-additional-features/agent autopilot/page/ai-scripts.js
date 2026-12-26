// Concepts → AI Scripts (the agent autopilot add-on's screen): scripts AI agents handed in, for you to review.
// The studio's page calls it through ADDONS["agent-autopilot"] (at the end); its pop-ups, cards and pickers are the studio's.
// Files in user-data/work/agent-scripts/. Read when the page is first opened, after what you do to a script, and when you
// press Refresh: never by itself (2026-12-03, owner). Your changes stay in the form (inboxDraft) until Save changes or Create.
const inbox = { busy: false, list: null, folder: "" };
const inboxDraft = {};
const INBOX_FIELDS = ["project", "title", "script", "prompts", "caption", "youtube_title", "youtube_description", "youtube_tags"];
async function loadInbox() {
  if (inbox.busy) return;
  inbox.busy = true;
  try {
    const d = await fetch("/api/agent-scripts").then((r) => r.json());
    inbox.list = d.scripts || [];
    inbox.folder = d.folder || "";
  } catch { inbox.list = inbox.list || []; }
  inbox.busy = false;
  for (const k of Object.keys(inboxDraft)) if (!inbox.list.some((x) => x.name === k)) delete inboxDraft[k];
  if (view.page === "inbox" && !typing()) aiScriptsPage();
}
function inboxValue(x, k) {
  const d = inboxDraft[x.name];
  if (d && k in d) return d[k];
  if (k === "prompts") return (x.prompts || []).map((p) => typeof p === "string" ? { visual: p } : { ...p });   // each scene as an object
  if (k === "images") return (x.images || []).map((y) => ({ ...y }));
  if (SS_KEYS.includes(k)) return x[k] ?? null;
  return x[k] || "";
}
let inboxOpenIdea = "";   // "<file>#<n>": a clip idea just added, shown open
// Titles already used in this project: its videos, and scripts waiting in the inbox for it (so an agent doesn't repeat them).
function existingTitles(pid) {
  const seen = new Set();
  return [...S.reels.filter((r) => r.project_id === pid).map((r) => r.title), ...(inbox.list || []).filter((x) => x.ok !== false && (!x.project || x.project === pid)).map((x) => x.title)]
    .map((t) => String(t || "").trim()).filter((t) => t && !seen.has(t.toLowerCase()) && seen.add(t.toLowerCase()));
}
function handoffText() {
  const pid = prefs.inboxProject || S.projects[0]?.id || "";
  const n = prefs.inboxCount || 5;
  const p = projectOf(pid);
  return `Read ${AGENT_DOCS}/main.md in "${S.config?.app_dir || "the Pixel Studios folder"}" and the files it points to for writing scripts (${AGENT_DOCS}/scripts.md), and my instructions in user-data/work/user-instructions.md (follow every one there). `
    + `Then write ${n} video script${n === 1 ? "" : "s"} for my "${p ? p.name : "…"}" project${p ? ` (id ${p.id}: ${p.topic || ""})` : ""} into the script inbox. `
    + `Give each a title, a short voiceover script, 3 to 6 clip ideas, an Instagram caption and YouTube text. `
    + `Only write to the inbox: don't create videos, change anything else or upload.`
    + (existingTitles(pid).length ? ` These videos already exist or are waiting in the inbox, so don't repeat them or make near-copies of them: `
      + existingTitles(pid).slice(0, 80).map((t) => `"${t}"`).join("; ") + "." : "");
}

const INBOX_SORTS = { newest: ["Newest first", (a, b) => (b.modified || "").localeCompare(a.modified || "")], oldest: ["Oldest first", (a, b) => (a.modified || "").localeCompare(b.modified || "")],
  title: ["Title A–Z", (a, b) => String(a.title || a.name).localeCompare(String(b.title || b.name))] };
const INBOX_FILTERS = { all: ["All", () => true], ideas: ["With scenes", (x) => x.ok && (x.prompts || []).length > 0], notes: ["With agent's notes", (x) => !!x.notes],
  noproject: ["No project", (x) => x.ok && !projectOf(inboxValue(x, "project"))], broken: ["Can't be read", (x) => !x.ok] };
function aiScriptsPage() {
  if (inbox.list === null) loadInbox();
  const list = inbox.list;
  const ctl = list ? cardControls("inbox", INBOX_SORTS, INBOX_FILTERS, list, (x) => [x.title, x.name, x.script, x.by, x.notes, ...(x.prompts || []).map((p) => typeof p === "string" ? p : [p.visual, p.narration, p.on_screen_text].join(" "))].join(" ")) : null;
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between"><div class="row" style="gap:6px"><h2>📥 AI Scripts</h2>${help("AI agents (Claude Code and others) write video scripts here. Open one, change what you like, pick a project, then make it a video. Nothing is created until you press a Create button. Files live in user-data/work/agent-scripts/.")}</div>
        <span class="row" style="gap:8px"><span class="muted">${list ? `${list.length} to review` : "Loading…"}</span>
          <button type="button" class="ghost small" id="ib-refresh" data-tip="Look for scripts your agent has handed in">⟳ Refresh</button>
          <button type="button" class="icon-only" id="ib-ask" data-tip="Ask an AI agent for scripts" aria-label="Ask an AI agent for scripts">＋</button></span></div>
    </div>
    ${list === null ? `<div class="empty">Loading…</div>` : list.length ? ctl.html + (ctl.list.length ? inboxGroups(ctl.list, ctl.searching) : emptyBox())
      : `<div class="empty">No AI scripts waiting. Press <b>＋</b> to ask an agent for some.</div>`}`;
  pageTabs();
  ctl?.wire(aiScriptsPage);
  $("#ib-ask").onclick = askAgentDialog;
  $("#ib-refresh").onclick = async (e) => {
    e.currentTarget.disabled = true;
    const d = await call("POST", "agent-scripts/refresh").catch(() => null);   // (a POST: the left menu's count follows)
    if (!d) { e.currentTarget.disabled = false; return; }
    inbox.list = d.scripts || [];
    inbox.folder = d.folder || "";
    toast(inbox.list.length ? `${inbox.list.length} to review` : "No scripts waiting");
    if (view.page === "inbox") aiScriptsPage();
  };
  $$("[data-script-card]").forEach((card) => card.onclick = () => openInboxScript(card.dataset.scriptCard));
  foldCards();
  lazyMedia();
}
// ＋ (Script inbox): the message to hand an AI agent, for the project and number you pick.
function askAgentDialog() {
  modal(`<h2>Ask an AI agent for scripts</h2>
    <div class="row" style="margin-top:6px">
      <label style="margin:0">Project</label>${projectSelect("ib-project", prefs.inboxProject || S.projects[0]?.id, "Choose a project…")}
      <label style="margin:0 0 0 12px">How many</label><input id="ib-count" type="number" min="1" max="20" value="${esc(prefs.inboxCount || 5)}" style="width:70px">
    </div>
    <textarea id="ib-handoff" rows="6" readonly style="margin-top:8px">${esc(handoffText())}</textarea>
    <div class="muted" style="font-size:var(--size-small);margin-top:6px">Paste it to your agent. When it's done, press ⟳ Refresh on AI Scripts to see its scripts.</div>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button><button value="save">Copy message</button></div>`,
  () => copyToast(handoffText(), "Copied: paste it to your agent"));
  $("#modal-body").dataset.nodirty = "";
  $("#ib-project").onchange = (e) => { prefs.inboxProject = e.target.value; savePrefs(); $("#ib-handoff").value = handoffText(); };
  $("#ib-count").onchange = (e) => { prefs.inboxCount = Math.max(1, Math.min(20, Number(e.target.value) || 5)); savePrefs(); $("#ib-handoff").value = handoffText(); };
}
// What a scene in AI Scripts still lacks for its template (counted from the names it gives).
function inboxNeeds(sc, x) {
  const tid = sc.template || inboxValue(x, "template") || projectOf(inboxValue(x, "project"))?.template || "";
  const t = tplOf(tid);
  if (!t) return "";
  const l = blockOf({ ...t.slots, ...(sc.overrides || {}) }.layout), n = l?.needs?.characters ?? t.needs.characters;
  const chars = (sc.characters || []).length, places = (sc.places || []).length, out = [];
  if (chars < n) out.push(`needs ${n} character${n === 1 ? "" : "s"}, names ${chars}`);
  else if (chars > n) out.push(n ? `shows only ${n} character${n === 1 ? "" : "s"}` : "shows no characters");
  if (t.needs.place === "required" && !places) out.push("needs a place");
  if (t.needs.text === "required" && !(sc.on_screen_text || "").trim()) out.push("needs on-screen text");
  return out.length ? `<div class="tp-check">⚠ ${esc(t.name)}: ${out.map(esc).join("; ")}</div>` : `<div class="tp-ok">✓ Has what “${esc(t.name)}” needs.</div>`;
}
// One script, opened from its card as a pop-up: read and change it, then make it a video or set it aside.
function openInboxScript(name) {
  const x = (inbox.list || []).find((y) => y.name === name);
  if (!x) return;
  const m = $("#modal");
  modal(`${inboxCard(x)}<div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}, { cls: "wide" });
  const card = $("#modal-body [data-script]");
  const again = () => { const top = $("#modal-body").scrollTop; openInboxScript(name); $("#modal-body").scrollTop = top; };
  $$("[data-f]", card).forEach((f) => f.oninput = f.onchange = () => { (inboxDraft[x.name] ||= {})[f.dataset.f] = f.value; });
  const body = () => {
    const b = {};
    INBOX_FIELDS.forEach((k) => { b[k] = inboxValue(x, k); });
    b.prompts = b.prompts.map((sc) => ({ ...sc, visual: (sc.visual || "").trim() })).filter((sc) => sc.visual || (sc.narration || "").trim());
    SS_KEYS.forEach((k) => { b[k] = inboxValue(x, k); });
    b.images = inboxValue(x, "images").filter((it) => (it.name || "").trim());
    return b;
  };
  const ideas = () => ((inboxDraft[x.name] ||= {}).prompts ||= inboxValue(x, "prompts"));
  const items = () => ((inboxDraft[x.name] ||= {}).images ||= inboxValue(x, "images"));
  $$("[data-pi]", card).forEach((f) => f.addEventListener("input", () => {
    const sc = ideas()[Number(f.dataset.pi)], k = f.dataset.pk;
    sc[k] = ["characters", "places", "things"].includes(k) ? f.value.split(",").map((v) => v.trim()).filter(Boolean) : k === "length" ? (f.value === "" ? null : Number(f.value)) : f.value;
    if (k === "visual" || k === "narration") {
      const sum = f.closest("details").querySelector(".clip-sum"), t = sc.visual || sc.narration || "";
      if (sum) sum.textContent = " · " + t.slice(0, 60) + (t.length > 60 ? "…" : "");
    }
  }));
  $$("[data-pi][data-pk=maker], [data-pi][data-pk=template]", card).forEach((f) => f.addEventListener("change", () => { ideas()[Number(f.dataset.pi)][f.dataset.pk] = f.value || null; if (f.dataset.pk === "template") again(); }));
  ideas().forEach((sc, n) => $$(`[data-pov-${n}]`, card).forEach((f) => f.addEventListener("change", () => {
    sc.overrides = Object.fromEntries($$(`[data-pov-${n}]`, card).filter((x) => x.value).map((x) => [x.getAttribute(`data-pov-${n}`), x.value]));
  })));
  $$(".ib-rmclip", card).forEach((b) => b.onclick = () => { ideas().splice(Number(b.dataset.rm), 1); again(); });
  $(".ib-addclip", card)?.addEventListener("click", () => {
    ideas().push({ visual: "" });
    inboxOpenIdea = x.name + "#" + (ideas().length - 1);
    again();
    $(`#modal-body textarea[data-pi="${ideas().length - 1}"]`)?.focus();
  });
  $$("[data-si]", card).forEach((f) => f.addEventListener(f.tagName === "SELECT" ? "change" : "input", () => { items()[Number(f.dataset.si)][f.dataset.sk] = f.value; }));
  $$(".ib-rmitem", card).forEach((b) => b.onclick = () => { items().splice(Number(b.dataset.rm), 1); again(); });
  $(".ib-additem", card)?.addEventListener("click", () => { items().push({ kind: "character", name: "", notes: "" }); again(); });
  const st = $(".ib-style", card);
  ["input", "change"].forEach((ev) => st?.addEventListener(ev, () => Object.assign((inboxDraft[x.name] ||= {}), readStyle(st))));
  $(".ib-save", card)?.addEventListener("click", async () => {
    const r = await call("POST", `agent-scripts/${encodeURIComponent(x.name)}`, body()).catch(() => null);
    if (r) { delete inboxDraft[x.name]; toast("Changes kept in the script file"); m.close(); loadInbox(); }
  });
  $$(".ib-create", card).forEach((btn) => btn.addEventListener("click", async () => {
    const b = body();
    if (!b.project) return toast("Pick a project first.");
    btn.disabled = true;
    const r = await call("POST", `agent-scripts/${encodeURIComponent(x.name)}/create`, { ...b, project_id: b.project, stage: btn.dataset.stage }).catch(() => null);
    btn.disabled = false;
    if (!r) return;
    delete inboxDraft[x.name];
    inbox.list = (inbox.list || []).filter((y) => y.name !== x.name);   // it left the inbox
    m.close();
    toast(btn.dataset.stage === "making" ? "Video created: start making its clips" : "Saved as a script-only video");
    go(r.project_id, r.id);
  }));
  $(".ib-discard", card).onclick = async () => {
    if (!confirm(`Set "${x.title || x.name}" aside? It moves to agent-scripts/discarded/ (not deleted).`)) return;
    await call("DELETE", `agent-scripts/${encodeURIComponent(x.name)}`).catch(() => null);
    delete inboxDraft[x.name];
    m.close();
    loadInbox();
  };
}

// The scripts grouped by the project they're for (in the left menu's order), each group a dropdown; scripts without a
// project (or naming one that isn't here) come last.
function inboxGroups(list, open = false) {
  const pidOf = (x) => { const v = x.ok ? inboxValue(x, "project") : ""; return projectOf(v) ? v : ""; };
  const groups = [...S.projects.map((p) => [p, list.filter((x) => pidOf(x) === p.id)]), [null, list.filter((x) => !pidOf(x))]].filter(([, xs]) => xs.length);
  return groups.map(([p, xs]) => `<details class="ib-group" id="ibg-${esc(p ? p.id : "none")}" ${open ? "open" : ""}><summary>${p ? avatar(p, 20) : "📄"} ${esc(p ? p.name : "No project chosen")}<span class="ep-hint">${xs.length} script${xs.length === 1 ? "" : "s"}</span></summary>
    <div class="card-grid script-grid">${xs.map(scriptCard).join("")}</div></details>`).join("");
}
// A script in the inbox as a small card; click it to open it.
function scriptCard(x) {
  const n = x.ok ? inboxValue(x, "prompts").length : 0, edited = !!inboxDraft[x.name];
  return `<button type="button" class="scard ${x.ok ? "" : "bad"}" data-script-card="${esc(x.name)}">
    <span class="scard-title">${esc(x.ok ? inboxValue(x, "title") || "Untitled script" : x.name)}</span>
    <span class="scard-text">${esc(x.ok ? short(inboxValue(x, "script"), 150) : x.error)}</span>
    <span class="scard-sub">${x.ok ? `${n} scene${n === 1 ? "" : "s"}${inboxValue(x, "prompts").some((sc) => sc.narration) ? " · 🎙 narration" : ""}` : "can't be read"}${x.notes ? " · 🗒 notes" : ""}${edited ? " · ✎ changed" : ""}</span>
    <span class="scard-sub muted">${x.by ? `by ${esc(x.by)} · ` : ""}${esc(fmtDate(x.modified))}</span></button>`;
}
function inboxCard(x) {
  const head = `<div class="row between"><h3>${esc(x.title || (x.ok ? "Untitled script" : x.name))}</h3>
    <span class="muted" style="font-size:var(--size-small)">${x.by ? `by ${esc(x.by)} · ` : ""}${esc(fmtDate(x.modified))}</span></div>`;
  if (!x.ok) return `<div class="card" data-script="${esc(x.name)}">${head}
    <div class="err">${esc(x.error)}</div><div class="muted" style="font-size:var(--size-small);margin-top:4px">File: <code>${esc(x.name)}</code>. Ask the agent to fix it, or set it aside.</div>
    <div class="row" style="margin-top:8px"><span class="grow"></span><button type="button" class="danger small ib-discard">Set aside</button></div></div>`;
  const v = (k) => esc(inboxValue(x, k));
  const pid = inboxValue(x, "project");
  return `<div class="card" data-script="${esc(x.name)}">${head}
    ${x.notes ? `<div class="agent-notes"><b>Agent's notes:</b> ${linkify(x.notes)}</div>` : ""}
    ${x.project_unknown ? `<div class="err">The agent named a project that isn't here (“${esc(x.project_unknown)}”). Pick one below.</div>` : ""}
    <div class="row" style="margin-top:6px"><label style="margin:0">Project</label>
      ${projectSelect("", pid, "Choose a project…", 'data-f="project"')}</div>
    <label>Title</label><input data-f="title" value="${v("title")}">
    <label>Script: voiceover, on-screen text, notes</label><textarea data-f="script" rows="6">${v("script")}</textarea>
    <label>Scenes <span class="muted" style="font-weight:400">(each becomes one clip)</span></label>
    <div class="clip-ideas">${inboxValue(x, "prompts").map((sc, n) => `<details class="clip-idea" ${inboxOpenIdea === x.name + "#" + n ? "open" : ""}>
        <summary>Scene ${n + 1}<span class="muted clip-sum"> · ${esc((sc.visual || sc.narration || "").slice(0, 60))}${(sc.visual || sc.narration || "").length > 60 ? "…" : ""}</span></summary>
        <label>What's shown</label><textarea data-pi="${n}" data-pk="visual" rows="2" placeholder="One visible action: subject + action + setting">${esc(sc.visual || "")}</textarea>
        <div class="ss-grid">
          <label>Narration</label><textarea data-pi="${n}" data-pk="narration" rows="2" placeholder="The words spoken in this scene">${esc(sc.narration || "")}</textarea>
          <label>Characters</label><input data-pi="${n}" data-pk="characters" value="${esc((sc.characters || []).join(", "))}" placeholder="names, comma-separated">
          <label>Places</label><input data-pi="${n}" data-pk="places" value="${esc((sc.places || []).join(", "))}" placeholder="names, comma-separated">
          <label>Things</label><input data-pi="${n}" data-pk="things" value="${esc((sc.things || []).join(", "))}" placeholder="names, comma-separated">
          <label>On-screen text</label><input data-pi="${n}" data-pk="on_screen_text" maxlength="300" value="${esc(sc.on_screen_text || "")}">
          <label>Camera</label><input data-pi="${n}" data-pk="camera" maxlength="80" value="${esc(sc.camera || "")}" placeholder="e.g. slow push-in">
          <label>Length</label><input data-pi="${n}" data-pk="length" type="number" min="0.5" max="600" step="0.5" value="${sc.length ?? ""}" placeholder="auto" style="width:90px">
          <label>Made</label>${makerPick(`data-pi="${n}" data-pk="maker"`, sc.maker, "Same as the video")}
          <label>Template</label>${tplSelect(`data-pi="${n}" data-pk="template"`, sc.template, "Same as the video", projectOf(pid)?.templates || [])}
        </div>
        ${inboxNeeds(sc, x)}
        <details class="clip-prompt"><summary>Change a part of the template for this scene${Object.keys(sc.overrides || {}).length ? ` (${Object.keys(sc.overrides).map(kindName).join(", ")})` : ""}</summary>
          ${overrideFields(`data-pov-${n}`, sc.overrides || {}, sc.template || inboxValue(x, "template") || projectOf(pid)?.template || "")}</details>
        <button type="button" class="ghost small ib-rmclip" data-rm="${n}" style="margin-top:6px">Remove this scene</button></details>`).join("")
      || `<div class="muted" style="font-size:var(--size-small)">No scenes yet.</div>`}</div>
    <button type="button" class="ghost small ib-addclip" style="margin-top:6px">＋ Add scene</button>
    <details class="d-box"><summary style="cursor:pointer;font-size:var(--size-small);margin-top:8px">Characters, places &amp; things (${inboxValue(x, "images").length})</summary>
      <div class="muted" style="font-size:var(--size-small);margin:4px 0">They become the video's images (characters, places and things), with these descriptions; scenes name them. Names the project already has are used from there.</div>
      ${inboxValue(x, "images").map((it, n) => `<div class="row ib-item" style="gap:6px;margin-top:4px"><select data-si="${n}" data-sk="kind" style="width:auto">${["character", "place", "thing"].map((k) => `<option ${k === it.kind ? "selected" : ""}>${k}</option>`).join("")}</select>
        <input data-si="${n}" data-sk="name" maxlength="60" value="${esc(it.name || "")}" placeholder="Name" style="width:160px"><input data-si="${n}" data-sk="notes" maxlength="1000" value="${esc(it.notes || "")}" placeholder="What it looks like" style="flex:1">
        <button type="button" class="mini-btn ib-rmitem" data-rm="${n}" aria-label="Remove">${ICON.cross}</button></div>`).join("")}
      <button type="button" class="ghost small ib-additem" style="margin-top:6px">＋ Add one</button></details>
    <details class="d-box"><summary style="cursor:pointer;font-size:var(--size-small);margin-top:8px">Voice &amp; style${SS_KEYS.some((k) => inboxValue(x, k) != null) ? " (set by the script)" : ""}</summary>
      <div class="ib-style">${styleFields(Object.fromEntries(SS_KEYS.map((k) => [k, inboxValue(x, k)])), projectSS(projectOf(pid)), pid ? "the project" : "the project you pick")}</div></details>
    <details class="d-box"><summary style="cursor:pointer;font-size:var(--size-small);margin-top:8px">Instagram and YouTube text</summary>
      ${!pubThere() ? noPublish() : (pubThere("instagram") ? `<label>Instagram caption</label><textarea data-f="caption" rows="3">${v("caption")}</textarea>` : noPublish("instagram"))
        + (pubThere("youtube") ? `<label>YouTube title (max 100 characters)</label><input data-f="youtube_title" maxlength="100" value="${v("youtube_title")}">
      <label>YouTube description</label><textarea data-f="youtube_description" rows="3">${v("youtube_description")}</textarea>
      <label>YouTube tags, comma-separated</label><input data-f="youtube_tags" value="${v("youtube_tags")}">` : noPublish("youtube"))}
      <div class="muted" style="font-size:var(--size-small);margin-top:4px">Used for every account the project posts to. Empty fields use the project's templates.</div>
    </details>
    <div class="row" style="margin-top:10px">
      <button type="button" class="ib-create" data-stage="making">Create &amp; start making clips</button>
      <button type="button" class="ghost ib-create" data-stage="script">Save as script for later</button>
      <button type="button" class="ghost ib-save" data-save>Save changes</button>
      <span class="grow"></span>
      <button type="button" class="danger small ib-discard">Set aside</button>
    </div>
    <div class="muted" style="font-size:var(--size-tiny);margin-top:6px">File: <code>${esc(x.name)}</code></div>
  </div>`;
}

ADDONS["agent-autopilot"] = {
  page: () => aiScriptsPage(),
  waiting: () => (inbox.list || []).length,   // the AI Scripts tab's count, once the list has been read
  reset: () => { inboxOpenIdea = ""; },       // a new page: no scene left open
};

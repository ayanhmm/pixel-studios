// ------------------------------------------------------------ Concepts → User's instructions
// The owner's own rules for AI agents (Claude or others) connected to the studio: how they should write scripts, set up
// projects and make videos. Cards, grouped by topic, each turned on or off; agents read the ones that are on from
// user-data/work/user-instructions.md (kept up to date by the studio).
// ---- User's instructions: two libraries of cards in folders, one set of code (2026-12-01). Global Instructions (rules,
// each on or off; folders are "topics") and Creation style (styles kept like skills; folders are "headers", and a project
// picks one per header). The page, the samples pop-up, the folder-name pop-up and the card pop-up are shared; LIBS says
// what differs.
const UI_GROUPS = ["Language & voice", "Tools & models", "Pictures & media", "Scripts & style", "Projects & videos", "Posting & safety", "Other"];
const UI_GROUP_ICON = { "Language & voice": "🗣", "Tools & models": "🧰", "Pictures & media": "🖼", "Scripts & style": "✍️", "Projects & videos": "🎬", "Posting & safety": "🛡", Other: "📌" };
const UI_COLOR = { "Language & voice": "#6aa8ff", "Tools & models": "#4fbf7a", "Pictures & media": "#e0a33a", "Scripts & style": "#d6609a", "Projects & videos": "#9b7ae0", "Posting & safety": "#e5604f", Other: "#8a93a3" };
const uiTopics = () => S.instruction_topics || UI_GROUPS;   // the built-in topics, then your own
const UI_OPEN = new Set();   // topics opened this visit (each starts closed)
const ST_ICON = { "Visual style": "🎨", "Character design": "🧑‍🎨", "Colour & light": "💡", "Places & backgrounds": "🏞", "Camera & framing": "🎥", "Animation & motion": "🌀",
  "Narration & tone": "🗣", "Story & script": "📖", "Music & sound": "🎵", "Pacing & editing": "✂️", "Text & captions": "🔤", "Thumbnails & covers": "🖼" };
const ST_BUILTIN = Object.keys(ST_ICON);
const ST_OPEN = new Set();
const stHeaders = () => S.style_headers || ST_BUILTIN;
// Guides (2026-12-01): how-to knowledge for every project, read by agents when a task needs it (not always-on rules,
// not a style a project picks one of)
const GD_GROUPS = ["Characters & rigs", "Animals & things", "Places & scenes", "Movement & timing", "Other"];
const GD_ICON = { "Characters & rigs": "🦴", "Animals & things": "🐦", "Places & scenes": "🏞", "Movement & timing": "🌀", Other: "📁" };
const GD_OPEN = new Set();
const gdTopics = () => S.guide_topics || GD_GROUPS;
const stUsers = (x) => (S.projects || []).filter((p) => Object.values(p.styles || {}).includes(x.id));
const BY_DATE = { newest: ["Newest first", (a, b) => (b.created || "").localeCompare(a.created || "")], changed: ["Recently changed", (a, b) => (b.updated || "").localeCompare(a.updated || "")] };
const LIBS = {
  instructions: {
    api: "instructions", key: "group", folder: "topic", Folder: "Topic", noun: "instruction", Noun: "Instruction", title: "🧭 Global Instructions", tab: "",
    groups: uiTopics, builtin: UI_GROUPS, open: UI_OPEN, icon: (g) => UI_GROUP_ICON[g] || "📁",
    items: () => (S.instructions || []).filter((x) => !x.project), textMax: 0, rows: 6, searchKey: "instructions",
    sorts: { group: ["By topic", () => 0], ...BY_DATE }, filters: { all: ["All", () => true], on: ["On", (x) => x.enabled], off: ["Off", (x) => !x.enabled] }, filterLabel: "Status",
    builtinAdd: false, showEmptyBuiltin: false,   // a built-in topic: no ＋ on it, and hidden while empty
    help: "Your own instructions for AI agents (Claude and others) connected to the studio: how you like scripts written, projects set up and videos made. Turn a card on to make agents follow it, off to set it aside. Agents read the ones that are on from user-data/work/user-instructions.md, before the agents guide's defaults (agents/main.md) (never above its safety rules).",
    intro: (all) => `User's custom agent instructions: extra rules of your own, so an agent makes scripts and projects the way you like them. ${all.length ? "" : "Press Create to write the first one, or pick from samples."}`,
    count: (all) => `${all.filter((x) => x.enabled).length} of ${all.length} on`, guide: () => guideLink("help-agents", "How agents use them"),
    empty: `<div class="empty">No instructions yet. Press <b>Create</b> to write one, for example “Write narration in Hinglish”.</div>`,
    folderHelp: "Topics group your instructions, like folders, for example “Mythology videos” or “Thumbnails”.",
    hint: (xs) => xs.length ? `${xs.filter((x) => x.enabled).length} of ${xs.length} on` : "empty",
    card: (x) => ({ border: UI_COLOR[x.group] || "var(--accent)", on: !!x.enabled, sub: `${x.enabled ? "✅ on" : "⏸ off"} · ${x.by && x.by !== "you" ? `suggested by ${esc(x.by)} · ` : ""}${esc(fmtDate(x.updated || x.created))}` }),
    dupBody: (x) => ({ title: x.title + " (copy)", text: x.text, group: x.group, enabled: false }),
    delText: (x) => `Delete “${x.title}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`,
    sample: (x) => ({ title: x.title, text: x.text, group: x.group, enabled: true, by: "sample" }), samplesTitle: "Sample instructions",
    samplesNote: "Instructions that have worked well for others. Tick the ones you want: they're added as your own cards (on), to change as you like. Ones you already have are marked.",
    removeFolder: (g, n) => !n || confirm(`Remove the topic “${g}”? Its ${n} instruction${n === 1 ? "" : "s"} move to Other; nothing is deleted.`),
    dialogNote: "Say it the way you'd tell a person: what to do, or what never to do. One rule per card is easiest to turn on and off.",
    titlePh: "e.g. Hinglish narration by default", textLabel: "Instruction", textPh: "e.g. Write narration in Hinglish unless the project says otherwise: Hindi words in Devanagari, English words in English letters.",
  },
  guides: {
    api: "guides", key: "group", folder: "topic", Folder: "Topic", noun: "guide", Noun: "Guide", title: "📘 Guides", tab: "guides",
    groups: gdTopics, builtin: GD_GROUPS, open: GD_OPEN, icon: (g) => GD_ICON[g] || "📁",
    items: () => S.guides || [], textMax: 0, rows: 14, searchKey: "guides", when: true, noSamples: true,
    sorts: { group: ["By topic", () => 0], ...BY_DATE, title: ["Title A–Z", (a, b) => (a.title || "").localeCompare(b.title || "")] }, filters: { all: ["All", () => true] },
    builtinAdd: true, showEmptyBuiltin: false,
    help: "How-to knowledge for every project: how to draw and rig a jointed character, an animal's moving parts, a kind of scene… Not rules that always apply (Global Instructions) and not a taste a project picks one of (Creation style): every project's agents see the list, with when to read each, and read a guide's full text when a task needs it (user-data/work/guides.md). Agents also improve a guide themselves when they find it wrong, out of date or missing something that would have helped, and say what they changed in their reply; each card shows when it last changed.",
    intro: (all) => `Guides every project's agents can use: each says when to read it, and agents open the full text only when a task needs it. Agents keep them up to date too: when one turns out wrong or missing something, they improve it and say what they changed. ${all.length ? "" : "Press Create to write the first one."}`,
    count: (all) => `${all.length} guide${all.length === 1 ? "" : "s"}`, guide: () => "",
    empty: `<div class="empty">No guides yet. Press <b>Create</b> to write one, for example “How to draw a jointed character”.</div>`,
    folderHelp: "Topics group your guides, like folders, for example “Characters & rigs” or “Animals & things”.",
    hint: (xs) => xs.length ? `${xs.length} guide${xs.length === 1 ? "" : "s"}` : "empty",
    card: (x) => ({ sub: `${x.when ? `📖 read it when ${esc(short(x.when.replace(/^read it when\s*/i, ""), 90))} · ` : ""}${x.by && x.by !== "you" ? `from ${esc(x.by)} · ` : ""}${esc(fmtDate(x.updated || x.created))}` }),
    dupBody: (x) => ({ title: x.title + " (copy)", text: x.text, group: x.group, when: x.when || "" }),
    delText: (x) => `Delete the guide “${x.title}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`,
    sample: (x) => x, samplesTitle: "", samplesNote: "",
    removeFolder: (g, n) => !n || confirm(`Remove the topic “${g}”? Its ${n} guide${n === 1 ? "" : "s"} move to Other; nothing is deleted.`),
    dialogNote: "Write it like a how-to: everything needed to do the thing right, step by step. Say in “Read it when” which tasks need it, so agents open it only then.",
    titlePh: "e.g. Jointed characters: elbows and knees", textLabel: "The guide", textPh: "e.g. 1. What it is… 2. Where the joints are… 3. How to check it…",
  },
  styles: {
    api: "styles", key: "header", folder: "header", Folder: "Header", noun: "style", Noun: "Style", title: "🎨 Creation style", tab: "styles",
    groups: stHeaders, builtin: ST_BUILTIN, open: ST_OPEN, icon: (h) => ST_ICON[h] || "📁",
    items: () => S.styles || [], textMax: 0, rows: 10, searchKey: "styles",
    sorts: { header: ["By header", () => 0], ...BY_DATE, title: ["Title A–Z", (a, b) => (a.title || "").localeCompare(b.title || "")] },
    filters: { all: ["All", () => true], used: ["Picked by a project", (x) => stUsers(x).length > 0], unused: ["Not picked", (x) => !stUsers(x).length] },
    builtinAdd: true, showEmptyBuiltin: true,
    help: "Your styles, kept like skills: under each header (visual style, character design, colour, camera, narration…) write the ways you like things made. Each project then picks one style per header (its page → Prompts → Creation style), and AI agents keep to those picks when they write its scripts and make its videos. Agents read the picks in user-data/work/project-instructions/<project id>.md, and the whole library in user-data/work/creation-styles.md.",
    intro: (all) => `How you like videos made, written once and picked per project: for example a “Flat cel anime” visual style, “Grown-up proportions” for characters, a “Warm storyteller” narration.${all.length ? "" : " Press Create to write the first one, or pick from samples."}`,
    count: (all) => `${all.length} style${all.length === 1 ? "" : "s"} under ${stHeaders().length} headers`, guide: () => "",
    empty: "",
    folderHelp: "A header is a kind of style (a folder), for example “Lettering”, “Transitions” or “Mascot”. A project picks one style under each.",
    hint: (xs) => xs.length ? `${xs.length} style${xs.length === 1 ? "" : "s"}` : "empty",
    card: (x) => { const us = stUsers(x); return { sub: `${us.length ? `✅ picked by ${esc(us.map((p) => p.name).join(", "))}` : "not picked by a project"} · ${x.by && x.by !== "you" ? `from ${esc(x.by)} · ` : ""}${esc(fmtDate(x.updated || x.created))}` }; },
    dupBody: (x) => ({ title: x.title + " (copy)", text: x.text, header: x.header }),
    delText: (x) => { const us = stUsers(x); return `Delete “${x.title}”?${us.length ? ` ${us.map((p) => p.name).join(", ")} picked it: ${us.length === 1 ? "that project has" : "they have"} no ${x.header} style after this.` : ""} It moves to Recently deleted (⚙ ▾), where you can restore it.`; },
    sample: (x) => ({ title: x.title, text: x.text, header: x.header, by: "sample" }), samplesTitle: "Sample styles",
    samplesNote: "Tick the ones you want: they're added as your own styles, to change as you like. Ones you already have are marked.",
    removeFolder: () => true,   // (the studio refuses while it has styles)
    dialogNote: "Write it like a skill: what it looks or sounds like, what to do and what never to do, specific enough that an agent (or a person) makes it the same way every time.",
    titlePh: "e.g. Flat cel anime", textLabel: "How it's done", textPh: "e.g. Clean cel-shaded anime look: solid flat colours, one hard shadow tone, crisp dark outlines, no gradients on characters…",
  },
};
// User's instructions has two tabs: Global Instructions (rules, each on or off) and Creation style (a library of styles,
// like skills, that a project picks from, one per header).
const uiSubNav = () => "";   // (2026-12-17) Global Instructions / Creation style / Guides are chosen from the rail's Instructions menu (js/ui/rail-flyout.js), not a row on the page
function renderInstructions() { if (!agentsOn()) return noAgentPage("User's instructions"); renderCardLibrary(LIBS[view.reelId === "styles" ? "styles" : view.reelId === "guides" ? "guides" : "instructions"]); }
function renderCardLibrary(L) {
  const all = L.items(), ctl = cardControls(L.searchKey, L.sorts, L.filters, all, (x) => `${x.title} ${x.text} ${x[L.key]} ${x.by || ""}`, "", { filterLabel: L.filterLabel });
  const card = (x) => libCardHtml(L, x);
  const searching = ctl.searching || (prefs[L.searchKey + "filter"] && prefs[L.searchKey + "filter"] !== "all");
  const byFolder = !prefs[L.searchKey + "sort"] || prefs[L.searchKey + "sort"] === Object.keys(L.sorts)[0];
  const groups = L.groups().map((g) => [g, ctl.list.filter((x) => (x[L.key] || "Other") === g)]).filter(([g, xs]) => xs.length || (!searching && (L.showEmptyBuiltin || !L.builtin.includes(g))));
  $("#main").innerHTML = `${uiSubNav(L.tab)}
    <div class="card" data-ct-page="${L.api}">
      <div class="row between"><div class="row" style="gap:6px"><h2>${L.title}</h2>${help(L.help)}</div>
        <span class="row" style="gap:8px"><span class="muted">${L.count(all)}</span>${L.guide()}
          <button type="button" class="ghost icon-btn lib-folder" data-tip="New ${L.folder} (a folder for ${L.noun}s)" aria-label="New ${L.folder}">${ICON.folderPlus}</button>
          <button type="button" class="icon-only lib-new" data-tip="New ${L.noun}${L.noSamples ? "" : ", written by you or picked from samples"}" aria-label="New ${L.noun}">＋</button></span></div>
      <div class="muted" style="font-size:13px;margin-top:4px">${L.intro(all)}</div>
    </div>
    ${all.length || L.showEmptyBuiltin ? (all.length ? ctl.html : "") + (ctl.list.length || !all.length ? (byFolder
      ? groups.map(([g, xs]) => `<details class="ib-group lib-folder-box" data-folder="${esc(g)}" ${L.open.has(g) || (ctl.searching && xs.length) ? "open" : ""}><summary>${L.icon(g)} ${esc(g)}<span class="ep-hint">${L.hint(xs)}</span>
          ${!L.builtinAdd && L.builtin.includes(g) ? "" : `<span class="folder-acts"><button type="button" class="mini-btn" data-folder-add data-tip="New ${L.noun} in this ${L.folder}" aria-label="New ${L.noun} here">＋</button>${L.builtin.includes(g) ? "" : `<button type="button" class="mini-btn" data-folder-rename data-tip="Rename ${L.folder}" aria-label="Rename ${L.folder}">${ICON.pen}</button><button type="button" class="mini-btn" data-folder-remove data-tip="Remove ${L.folder}${L.api === "styles" ? " (only when it's empty)" : ` (its ${L.noun}s move to Other)`}" aria-label="Remove ${L.folder}">${ICON.cross}</button>`}</span>`}</summary>
          <div class="card-grid script-grid">${xs.map(card).join("") || `<div class="empty" style="grid-column:1/-1">No ${L.noun}s here yet: press ＋ on this ${L.folder}${L.api === "instructions" ? ", or pick it when you write one" : ""}.</div>`}</div></details>`).join("")
      : `<div class="card-grid script-grid">${ctl.list.map(card).join("")}</div>`) : emptyBox())
      : L.empty}`;
  if (all.length) ctl.wire(() => renderCardLibrary(L));
  pageTabs();
  $(".lib-new").onclick = () => libCardDialog(L, null);   // (2026-12-18) one Create button: its pop-up has "Write your own" and "From samples" tabs (Guides have no samples)
  $(".lib-folder").onclick = () => libFolderDialog(L);
  $$(".lib-folder-box").forEach((d) => d.addEventListener("toggle", () => { if (d.open) L.open.add(d.dataset.folder); else L.open.delete(d.dataset.folder); }));
  $$("[data-folder-add], [data-folder-rename], [data-folder-remove]").forEach((b) => b.onclick = (e) => {
    e.preventDefault(); e.stopPropagation();   // don't open or close the folder
    const g = b.closest(".lib-folder-box").dataset.folder;
    if (b.hasAttribute("data-folder-add")) libCardDialog(L, null, g);
    else if (b.hasAttribute("data-folder-rename")) libFolderDialog(L, g);
    else if (L.removeFolder(g, all.filter((x) => x[L.key] === g).length)) act(`Removed the ${L.folder} “${g}”`, () => call("POST", `${L.api}/${L.api === "styles" ? "headers" : "topics"}/remove`, { name: g })).catch(() => {});
  });
  $$(".lib-card").forEach((el) => wireLibCard(L, el, all.find((y) => y.id === el.dataset.lc), addr("instructions", L.tab)));
}
function libCardHtml(L, x, opts = {}) {
  const c = L.card(x), sub = opts.project ? `${x.enabled ? "✅ on" : "⏸ off"} · ${esc(x[L.key] || "Other")}${x.by && x.by !== "you" ? ` · suggested by ${esc(x.by)}` : ""}` : c.sub;
  return `<div class="scard icard lib-card ${L.api === "instructions" ? "ui-card" : "st-card"} ${c.on === false ? "off" : ""}" data-lc="${esc(x.id)}" tabindex="0" role="button" ${c.border ? `style="border-top:4px solid ${c.border}"` : ""}>
      <span class="icard-head"><span class="scard-title" style="padding:0">${esc(x.title)}</span>
        <span class="row" style="gap:4px;flex:none">${"on" in c ? `<button type="button" class="ui-switch" role="switch" aria-checked="${!!c.on}" data-tip="${c.on ? `On: agents follow it${opts.project ? " for this project" : ""}. Click to turn it off` : "Off: agents ignore it. Click to turn it on"}" aria-label="${c.on ? "Turn off" : "Turn on"}"><i></i></button>` : ""}
          ${opts.project ? "" : kebab([["edit", "✎ Edit"], ["dup", "⧉ Duplicate"], ["del", "🗑 Delete", "danger"]])}</span></span>
      <span class="scard-text" data-ct="text">${esc(short(x.text, 260))}</span>
      <span class="scard-sub" data-ct="sub">${sub}</span>${opts.project ? "" : ctWhen(x)}</div>`;
}
// One card's clicks: open it (click, Enter), turn it on or off, ⋮ edit / duplicate / delete.
function wireLibCard(L, el, x, back) {
  el.onclick = (e) => { if (!e.target.closest(".kebab, .ui-switch")) libCardDialog(L, x); };
  el.onkeydown = (e) => { if (e.target === el && e.key === "Enter") libCardDialog(L, x); };
  $(".ui-switch", el)?.addEventListener("click", (e) => { e.stopPropagation();
    editStep(`Turned ${x.enabled ? "off" : "on"} “${short(x.title, 40)}”`, `${L.api}/${x.id}`, { enabled: !x.enabled }, { enabled: !!x.enabled }, back, false).catch(() => {}); });
  el.addEventListener("kebab", (e) => {
    if (e.detail === "edit") libCardDialog(L, x);
    if (e.detail === "dup") { let made = null; act(`Copied “${short(x.title, 40)}”`, async () => (made = await call("POST", L.api, L.dupBody(x))), () => call("DELETE", `${L.api}/${made.id}`)).catch(() => {}); }
    if (e.detail === "del" && confirm(L.delText(x))) call("DELETE", `${L.api}/${x.id}`).then(() => toast("Deleted")).catch(() => {});
  });
}
// (2026-12-18) The Create pop-up's tabs, like Library → Images' Add pop-up: write your own, or pick from samples. Only for a
// new card of the library (not an edit, not a project's own instruction, not Guides, which have no samples).
const libNewNav = (L, on) => L.noSamples ? "" : tabBar([["new", `Write your own ${esc(L.noun)}`], ["samples", "From samples"]], on, { attr: "libtab", cls: "imp-tabs add-tabs", label: `Ways to add ${L.noun}s` });
function wireLibNewNav(L, on, folder = "") {
  $$("[data-libtab]", $("#modal-body")).forEach((b) => b.onclick = () => {
    if (b.dataset.libtab === on) return;
    if (modalDirty() && !confirm("Leave what you've written? It isn't saved.")) return;   // switching tabs throws away what's typed
    MODAL.dirty = false;
    b.dataset.libtab === "samples" ? libSamplesDialog(L, folder) : libCardDialog(L, null, folder);
  });
}
// From samples (agents/sample-user-instructions.md, agents/sample-creation-styles.md): the ones ticked become your own cards.
async function libSamplesDialog(L, folder = "") {
  const d = await call("GET", `${L.api}/samples`).catch(() => null);
  if (!d) { toast("The samples couldn't be loaded. Try again in a moment."); return; }
  const groups = [...new Set(d.samples.map((x) => x[L.key]))];
  modal(`${libNewNav(L, "samples")}<h2>${L.samplesTitle}</h2><div class="muted" style="font-size:13px;margin-bottom:10px">${L.samplesNote}</div>
    <div class="smp-list">${groups.map((g) => `<div class="smp-group"><div class="smp-gh">${L.icon(g)} ${esc(g)}</div>${d.samples.map((x, i) => x[L.key] !== g ? "" : `<label class="smp-item ${x.have ? "have" : ""}"><input type="checkbox" value="${i}" ${x.have ? "disabled" : ""}><span><b>${esc(x.title)}</b>${x.have ? ` <span class="badge ready">you have it</span>` : ""}<span class="muted">${esc(x.text)}</span></span></label>`).join("")}</div>`).join("")}</div>
    <div class="row between" style="margin-top:12px"><span class="muted smp-n" style="font-size:12px"></span><span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Add the ticked ones</button></span></div>`,
  async () => {
    const picks = $$("#modal-body .smp-item input:checked").map((x) => d.samples[Number(x.value)]);
    for (const x of picks) await call("POST", L.api, L.sample(x)).catch(() => {});
    if (picks.length) { picks.forEach((x) => L.open.add(x[L.key])); toast(`Added ${picks.length} ${L.noun}${picks.length === 1 ? "" : "s"}`); }
    return true;
  }, { cls: "wide", nodirty: true });
  const root = $("#modal-body");
  wireLibNewNav(L, "samples", folder);
  const count = () => { $(".smp-n", root).textContent = `${$$(".smp-item input:checked", root).length} ticked`; };
  $(".smp-list", root).addEventListener("change", count); count();   // on the list, so it goes with this pop-up
}
// A folder of your own: new, or renamed (its cards follow).
function libFolderDialog(L, old = "") {
  const path = `${L.api}/${L.api === "styles" ? "headers" : "topics"}`;
  nameDialog({ title: old ? `Rename ${L.folder}` : `New ${L.folder}`, note: L.folderHelp, old, max: 40, ok: old ? "Rename" : `Make ${L.folder}`,
    save: (name) => (old ? act(`Renamed the ${L.folder} “${old}” to “${name}”`, () => call("POST", `${path}/rename`, { from: old, to: name }), () => call("POST", `${path}/rename`, { from: name, to: old }))
      : act(`Made the ${L.folder} “${name}”`, () => call("POST", path, { name }), () => call("POST", `${path}/remove`, { name }))).then((d) => { L.open.add(name); return d; }) });
}
// A card: new or changed, in a folder (＋ New … in the menu makes a folder first). project: a project's own instruction.
function libCardDialog(L, x, folder = "", project = "") {
  project = x?.project || project;
  const groups = L.groups(), cur = x?.[L.key] || folder || (L.api === "instructions" ? "Other" : groups[0]), on = L.api === "instructions";
  const tabs = !x && !project;   // a new card of the library: the Create pop-up's tabs
  modal(`${tabs ? libNewNav(L, "new") : ""}<h2>${x ? `Edit ${L.noun}` : `New ${L.noun}`}${project ? ` <span class="muted" style="font-size:14px;font-weight:500">for ${esc(projectOf(project)?.name || "this project")}</span>` : ""}</h2>
    <div class="muted" style="font-size:12px">${L.dialogNote}</div>
    <label>Title</label><input name="title" required maxlength="100" value="${esc(x?.title || "")}" placeholder="${esc(L.titlePh)}">
    ${L.when ? `<label>Read it when <span class="muted" style="font-weight:400">(which tasks need it: agents see this line and open the guide only then)</span></label><input name="when" maxlength="300" value="${esc(x?.when || "")}" placeholder="e.g. drawing or moving a character whose arms bend (fights, walks with real steps)">` : ""}
    <label>${L.textLabel}</label><textarea name="text" rows="${L.rows}" required ${L.textMax ? `maxlength="${L.textMax}"` : ""} placeholder="${esc(L.textPh)}">${esc(x?.text || "")}</textarea>
    <div class="row" style="gap:10px;align-items:flex-end;flex-wrap:wrap">
      <div><label>${L.Folder}</label>${folderSelect(groups, cur, L.folder)}</div>
      ${on ? `<label class="check" style="margin:0 0 6px"><input type="checkbox" name="enabled" ${!x || x.enabled ? "checked" : ""}> On (agents follow it)</label>` : ""}</div>
    ${!on && x && stUsers(x).length ? `<div class="muted" style="font-size:12px">Picked by ${esc(stUsers(x).map((p) => p.name).join(", "))}: a change here changes what agents do for ${stUsers(x).length === 1 ? "it" : "them"}.</div>` : ""}
    <div class="row" style="margin-top:16px;justify-content:space-between"><span>${x ? `<button type="button" class="danger lib-del">Delete</button>` : ""}</span>
      <span class="row"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${x ? "Save" : "Add"}</button></span></div>`,
  async (fd) => {
    const g = await folderPicked(fd, groups, `${L.api}/${L.api === "styles" ? "headers" : "topics"}`, L.folder);
    if (g == null) return false;
    const body = { title: String(fd.get("title") || "").trim(), text: String(fd.get("text") || "").trim(), [L.key]: g, ...(on ? { enabled: fd.get("enabled") === "on" } : {}), ...(project ? { project } : {}), ...(L.when ? { when: String(fd.get("when") || "").trim() } : {}) };
    const was = { title: x?.title, text: x?.text, [L.key]: x?.[L.key], ...(on ? { enabled: !!x?.enabled } : {}), ...(L.when ? { when: x?.when || "" } : {}) };
    const d = x ? await editStep(`Edited “${short(body.title, 40)}”`, `${L.api}/${x.id}`, body, was, location.pathname, false).catch(() => null)
      : await (() => { let made = null; return act(`Added the ${L.noun} “${short(body.title, 40)}”`, async () => (made = await call("POST", L.api, body)), () => call("DELETE", `${L.api}/${made.id}`)); })().catch(() => null);
    if (!d) return false;
    L.open.add(g);
  });
  wireFolderSelect($("#modal-body"));
  if (tabs) wireLibNewNav(L, "new", folder);
  $("#modal-body .lib-del")?.addEventListener("click", () => { if (confirm(L.delText(x))) call("DELETE", `${L.api}/${x.id}`).then(() => { $("#modal").close(); toast("Deleted"); }).catch(() => {}); });
}
// A folder menu with "＋ New …" (a box to name it appears), and reading it back (making the folder first when it's new).
const folderSelect = (groups, cur, word) => `<select name="group">${groups.map((g) => `<option ${g === cur ? "selected" : ""}>${esc(g)}</option>`).join("")}<option value="__new">＋ New ${word}…</option></select>
  <input name="group_new" maxlength="40" placeholder="Name of the new ${word}" hidden style="margin-top:4px">`;
function wireFolderSelect(root) {
  const sel = $("[name=group]", root), box = $("[name=group_new]", root);
  sel.onchange = () => { box.hidden = sel.value !== "__new"; box.required = !box.hidden; if (!box.hidden) box.focus(); };
}
async function folderPicked(fd, groups, path, word) {
  let g = String(fd.get("group"));
  if (g !== "__new") return g;
  g = String(fd.get("group_new") || "").trim();
  if (!g) { toast(`Name the new ${word}.`); return null; }
  if (!groups.includes(g) && !(await call("POST", path, { name: g }).catch(() => null))) return null;
  return g;
}
// The old names, still called from other screens.
const instructionDialog = (x, topic = "", project = "") => libCardDialog(LIBS.instructions, x, topic, project), styleDialog = (x, header = "") => libCardDialog(LIBS.styles, x, header);
// A name for something (a folder, a topic, a header): one pop-up for all of them. save(name) returns a promise; a falsy result keeps it open.
function nameDialog({ title, note = "", old = "", max = 40, ok = "Save", label = "Name", validate = null, save }) {
  modal(`<h2>${esc(title)}</h2>${note ? `<div class="muted">${note}</div>` : ""}
    <label>${esc(label)}</label><input name="name" required maxlength="${max}" value="${esc(old)}" autofocus>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${esc(ok)}</button></div>`,
  async (fd) => {
    const name = String(fd.get("name") || "").trim();
    if (!name || name === old) return;
    const bad = validate?.(name);
    if (bad) { toast(bad); return false; }
    const d = await save(name).catch(() => null);
    if (!d) return false;
  });
}

// ------------------------------------------------------------ Concepts → User's instructions
// The owner's own rules for AI agents (Claude or others) connected to the studio: how they should write scripts, set up
// projects and make videos. Cards, grouped by topic, each turned on or off; agents read the ones that are on from
// user-data/work/user-instructions.md (kept up to date by the studio).
// ---- User's instructions: two libraries of cards in folders, one set of code (2026-12-01). Global Instructions (rules,
// each on or off; folders are "topics") and Creation style (styles kept like skills; folders are "headers", and a project
// picks one per header). The page, the samples pop-up, the folder-name pop-up and the card pop-up are shared; LIBS says
// what differs.
const UI_GROUPS = ["Language & voice", "Tools & models", "Pictures & media", "Scripts & style", "Projects & videos", "Posting & safety", "Other"];
// each folder's line icon and colour (js/ui/side-folders.js): a folder of your own gets the plain folder
const UI_LOOK = { "Language & voice": ["mic", "#6aa8ff"], "Tools & models": ["chip", "#4fbf7a"], "Pictures & media": ["photo", "#e0a33a"], "Scripts & style": ["script", "#d6609a"], "Projects & videos": ["clip", "#9b7ae0"], "Posting & safety": ["shield", "#e5604f"] };
const uiTopics = () => S.instruction_topics || UI_GROUPS;   // the built-in topics, then your own
const ST_LOOK = { "Visual style": ["palette", "#d6609a"], "Character design": ["person", "#e0a33a"], "Colour & light": ["sun", "#e0a33a"], "Places & backgrounds": ["land", "#4fbf7a"], "Camera & framing": ["clip", "#6aa8ff"], "Animation & motion": ["movement", "#9b7ae0"],
  "Narration & tone": ["mic", "#6aa8ff"], "Story & script": ["script", "#d6609a"], "Music & sound": ["music", "#4fbf7a"], "Pacing & editing": ["scissors", "#e5604f"], "Text & captions": ["captions", "#9b7ae0"], "Thumbnails & covers": ["thumbnail", "#e5604f"] };
const ST_BUILTIN = Object.keys(ST_LOOK);
const stHeaders = () => S.style_headers || ST_BUILTIN;
// Guides (2026-12-01): how-to knowledge for every project, read by agents when a task needs it (not always-on rules,
// not a style a project picks one of)
const GD_GROUPS = ["Characters & rigs", "Animals & things", "Places & scenes", "Movement & timing", "Other"];
const GD_LOOK = { "Characters & rigs": ["person", "#e0a33a"], "Animals & things": ["cube", "#4fbf7a"], "Places & scenes": ["land", "#6aa8ff"], "Movement & timing": ["movement", "#9b7ae0"] };
const gdTopics = () => S.guide_topics || GD_GROUPS;
const stUsers = (x) => (S.projects || []).filter((p) => Object.values(p.styles || {}).includes(x.id));
const BY_DATE = { newest: ["Newest first", (a, b) => (b.created || "").localeCompare(a.created || "")], changed: ["Recently changed", (a, b) => (b.updated || "").localeCompare(a.updated || "")] };
const lookOf = (looks, g) => looks[g] || ["folder", "#8a93a3"];
/** The picture of a Creation style header (a project's Prompts tab shows it too). */
const stylePic = (h) => folderPic(...lookOf(ST_LOOK, h), 16);
const LIBS = {
  instructions: {
    api: "instructions", key: "group", folder: "topic", Folder: "Topic", noun: "instruction", Noun: "Instruction", title: "Global Instructions", pic: "compass", tab: "",
    groups: uiTopics, builtin: UI_GROUPS, look: (g) => lookOf(UI_LOOK, g),
    items: () => (S.instructions || []).filter((x) => !x.project), textMax: 0, rows: 6, searchKey: "instructions",
    sorts: { group: ["By topic", () => 0], ...BY_DATE }, filters: { all: ["All", () => true], on: ["On", (x) => x.enabled], off: ["Off", (x) => !x.enabled] }, filterLabel: "Status",
    builtinAdd: false, showEmptyBuiltin: false,   // a built-in topic: no ＋ on it, and hidden while empty
    help: "Your own instructions for AI agents (Claude and others) connected to the studio: how you like scripts written, projects set up and videos made. Turn a card on to make agents follow it, off to set it aside. Agents read the ones that are on from user-data/work/user-instructions.md, before the agents guide's defaults (agents/main.md) (never above its safety rules).",
    lead: "Rules every AI agent follows when it writes scripts or makes videos for you. Switch one off to set it aside.",
    count: (all) => `${all.filter((x) => x.enabled).length} of ${all.length} on`, guide: () => guideLink("help-agents", "How agents use them"),
    empty: ["No instructions yet", "Write the first one, for example “Write narration in Hinglish”, or add a Studio pack that has some (Workshop → Studio packs).", "Write an instruction"],
    folderHelp: "Topics group your instructions, like folders, for example “Mythology videos” or “Thumbnails”.",
    hint: (xs) => xs.length ? `${xs.filter((x) => x.enabled).length} of ${xs.length} on` : "empty",
    card: (x) => ({ on: !!x.enabled, sub: `${x.enabled ? "On" : "Off"} · ${x.by && x.by !== "you" ? `suggested by ${esc(x.by)} · ` : ""}${esc(fmtDate(x.updated || x.created))}` }),
    dupBody: (x) => ({ title: x.title + " (copy)", text: x.text, group: x.group, enabled: false }),
    delText: (x) => `Delete “${x.title}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`,
    sample: (x) => ({ title: x.title, text: x.text, group: x.group, enabled: true, by: "sample" }), samplesTitle: "Sample instructions",
    samplesNote: "Instructions that have worked well for others. Tick the ones you want: they're added as your own cards (on), to change as you like. Ones you already have are marked.",
    removeFolder: (g, n) => !n || confirm(`Remove the topic “${g}”? Its ${n} instruction${n === 1 ? "" : "s"} move to Other; nothing is deleted.`),
    dialogNote: "Say it the way you'd tell a person: what to do, or what never to do. One rule per card is easiest to turn on and off.",
    titlePh: "e.g. Hinglish narration by default", textLabel: "Instruction", textPh: "e.g. Write narration in Hinglish unless the project says otherwise: Hindi words in Devanagari, English words in English letters.",
  },
  guides: {
    api: "guides", key: "group", folder: "topic", Folder: "Topic", noun: "guide", Noun: "Guide", title: "Guides", pic: "script", tab: "guides",
    groups: gdTopics, builtin: GD_GROUPS, look: (g) => lookOf(GD_LOOK, g),
    items: () => S.guides || [], textMax: 0, rows: 14, searchKey: "guides", when: true, noSamples: true,
    sorts: { group: ["By topic", () => 0], ...BY_DATE, title: ["Title A–Z", (a, b) => (a.title || "").localeCompare(b.title || "")] }, filters: { all: ["All", () => true] },
    builtinAdd: true, showEmptyBuiltin: false,
    help: "How-to knowledge for every project: how to draw and rig a jointed character, an animal's moving parts, a kind of scene… Not rules that always apply (Global Instructions) and not a taste a project picks one of (Creation style): every project's agents see the list, with when to read each, and read a guide's full text when a task needs it (user-data/work/guides.md). Agents also improve a guide themselves when they find it wrong, out of date or missing something that would have helped, and say what they changed in their reply; each card shows when it last changed.",
    lead: "How-to knowledge. An agent opens a guide only when a task needs it, and improves it when it finds something missing.",
    count: (all) => `${all.length} guide${all.length === 1 ? "" : "s"}`, guide: () => "",
    empty: ["No guides yet", "Write the first one, for example “How to draw a jointed character”.", "Write a guide"],
    folderHelp: "Topics group your guides, like folders, for example “Characters & rigs” or “Animals & things”.",
    hint: (xs) => xs.length ? `${xs.length} guide${xs.length === 1 ? "" : "s"}` : "empty",
    card: (x) => ({ sub: `${x.when ? `Read it when ${esc(short(x.when.replace(/^read it when\s*/i, ""), 90))} · ` : ""}${x.by && x.by !== "you" ? `from ${esc(x.by)} · ` : ""}${esc(fmtDate(x.updated || x.created))}` }),
    dupBody: (x) => ({ title: x.title + " (copy)", text: x.text, group: x.group, when: x.when || "" }),
    delText: (x) => `Delete the guide “${x.title}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`,
    sample: (x) => x, samplesTitle: "", samplesNote: "",
    removeFolder: (g, n) => !n || confirm(`Remove the topic “${g}”? Its ${n} guide${n === 1 ? "" : "s"} move to Other; nothing is deleted.`),
    dialogNote: "Write it like a how-to: everything needed to do the thing right, step by step. Say in “Read it when” which tasks need it, so agents open it only then.",
    titlePh: "e.g. Jointed characters: elbows and knees", textLabel: "The guide", textPh: "e.g. 1. What it is… 2. Where the joints are… 3. How to check it…",
  },
  styles: {
    api: "styles", key: "header", folder: "header", Folder: "Header", noun: "style", Noun: "Style", title: "Creation style", pic: "effects", tab: "styles",
    groups: stHeaders, builtin: ST_BUILTIN, look: (h) => lookOf(ST_LOOK, h),
    items: () => S.styles || [], textMax: 0, rows: 10, searchKey: "styles",
    sorts: { header: ["By header", () => 0], ...BY_DATE, title: ["Title A–Z", (a, b) => (a.title || "").localeCompare(b.title || "")] },
    filters: { all: ["All", () => true], used: ["Picked by a project", (x) => stUsers(x).length > 0], unused: ["Not picked", (x) => !stUsers(x).length] },
    builtinAdd: true, showEmptyBuiltin: true,
    help: "Your styles, kept like skills: under each header (visual style, character design, colour, camera, narration…) write the ways you like things made. Each project then picks one style per header (its page → Prompts → Creation style), and AI agents keep to those picks when they write its scripts and make its videos. Agents read the picks in user-data/work/project-instructions/<project id>.md, and the whole library in user-data/work/creation-styles.md.",
    lead: "How you like videos made, written once. Each project picks one style under each header.",
    count: (all) => `${all.length} style${all.length === 1 ? "" : "s"} under ${stHeaders().length} headers`, guide: () => "",
    empty: ["No styles yet", "Write the first one, such as a “Flat cel anime” look or a “Warm storyteller” narration, or add a Studio pack that has some (Workshop → Studio packs).", "Write a style"],
    folderHelp: "A header is a kind of style (a folder), for example “Lettering”, “Transitions” or “Mascot”. A project picks one style under each.",
    hint: (xs) => xs.length ? `${xs.length} style${xs.length === 1 ? "" : "s"}` : "empty",
    card: (x) => { const us = stUsers(x); return { sub: `${us.length ? `Picked by ${esc(us.map((p) => p.name).join(", "))}` : "Not picked by a project"} · ${x.by && x.by !== "you" ? `from ${esc(x.by)} · ` : ""}${esc(fmtDate(x.updated || x.created))}` }; },
    dupBody: (x) => ({ title: x.title + " (copy)", text: x.text, header: x.header }),
    delText: (x) => { const us = stUsers(x); return `Delete “${x.title}”?${us.length ? ` ${us.map((p) => p.name).join(", ")} picked it: ${us.length === 1 ? "that project has" : "they have"} no ${x.header} style after this.` : ""} It moves to Recently deleted (⚙ ▾), where you can restore it.`; },
    sample: (x) => ({ title: x.title, text: x.text, header: x.header, by: "sample" }), samplesTitle: "Sample styles",
    samplesNote: "Tick the ones you want: they're added as your own styles, to change as you like. Ones you already have are marked.",
    removeFolder: () => true,   // (the studio refuses while it has styles)
    dialogNote: "Write it like a skill: what it looks or sounds like, what to do and what never to do, specific enough that an agent (or a person) makes it the same way every time.",
    titlePh: "e.g. Flat cel anime", textLabel: "How it's done", textPh: "e.g. Clean cel-shaded anime look: solid flat colours, one hard shadow tone, crisp dark outlines, no gradients on characters…",
  },
};
// (2026-12-17) Global Instructions, Creation style and Guides are chosen from the rail's Prompts menu (js/ui/rail-flyout.js), not a row on the page.
function renderInstructions() { if (!agentsOn()) return noAgentPage("User's instructions"); renderCardLibrary(LIBS[view.reelId === "styles" ? "styles" : view.reelId === "guides" ? "guides" : "instructions"]); }
function renderCardLibrary(L) {
  const all = L.items(), ctl = cardControls(L.searchKey, L.sorts, L.filters, all, (x) => `${x.title} ${x.text} ${x[L.key]} ${x.by || ""}`, "", { filterLabel: L.filterLabel });
  const redraw = () => renderCardLibrary(L), order = L.groups(), groupOf = (x) => x[L.key] || "Other", yours = (g) => !L.builtin.includes(g);
  const byFolder = !prefs[L.searchKey + "sort"] || prefs[L.searchKey + "sort"] === Object.keys(L.sorts)[0];
  const list = byFolder ? [...ctl.list].sort((a, b) => order.indexOf(groupOf(a)) - order.indexOf(groupOf(b))) : ctl.list;
  const act1 = (what, tip, face) => `<button type="button" class="mini-btn" data-folder-${what} data-tip="${tip}" aria-label="${tip}">${face}</button>`;
  const folders = order.filter((g) => L.showEmptyBuiltin || yours(g) || all.some((x) => groupOf(x) === g)).map((g) => ({ id: g, name: g, pic: folderPic(...L.look(g)), hint: L.hint(all.filter((x) => groupOf(x) === g)),
    acts: act1("add", `New ${L.noun} in this ${L.folder}`, "＋") + (yours(g) ? act1("rename", `Rename ${L.folder}`, ICON.pen) + act1("remove", `Remove ${L.folder}${L.api === "styles" ? " (only when it's empty)" : ` (its ${L.noun}s move to Other)`}`, ICON.cross) : ""),
    empty: all.some((x) => groupOf(x) === g) ? "" : sfEmpty({ icon: L.look(g)[0], title: `No ${L.noun}s here yet`, text: `Press ＋ above to write one in “${esc(g)}”.` }) }));
  const shelf = sideFolders({ key: L.searchKey, page: L.api, label: `${L.Folder}s`, all: { name: `All ${L.noun}s`, icon: L.pic, hint: L.count(all), lead: L.lead, acts: L.guide() }, folders, items: list, folderOf: groupOf, card: (x) => libCardHtml(L, x),
    none: all.length ? emptyBox() : sfEmpty({ icon: L.pic, title: L.empty[0], text: L.empty[1], button: ["lib-first", L.empty[2]] }) });
  $("#main").innerHTML = `<div class="card">${pageHead(L.title, help(L.help), `<span class="row" style="gap:8px"><button type="button" class="ghost icon-btn lib-folder" data-tip="New ${L.folder} (a folder for ${L.noun}s)" aria-label="New ${L.folder}">${ICON.folderPlus}</button>
          <button type="button" class="icon-only lib-new" data-tip="New ${L.noun}" aria-label="New ${L.noun}">＋</button></span>`)}</div>
    ${all.length ? ctl.html : ""}${shelf.html}`;
  if (all.length) ctl.wire(redraw);
  shelf.wire(redraw);
  pageTabs();
  $$(".lib-new, .lib-first").forEach((b) => b.onclick = () => libCardDialog(L, null, shelf.folder));   // the pop-up is the card to write, in the folder you are in
  $(".lib-folder").onclick = () => libFolderDialog(L);
  $$("[data-folder-add], [data-folder-rename], [data-folder-remove]").forEach((b) => b.onclick = () => {
    const g = shelf.folder;
    if (b.hasAttribute("data-folder-add")) libCardDialog(L, null, g);
    else if (b.hasAttribute("data-folder-rename")) libFolderDialog(L, g);
    else if (L.removeFolder(g, all.filter((x) => x[L.key] === g).length)) act(`Removed the ${L.folder} “${g}”`, () => call("POST", `${L.api}/${L.api === "styles" ? "headers" : "topics"}/remove`, { name: g })).catch(() => {});
  });
  $$(".lib-card").forEach((el) => wireLibCard(L, el, all.find((y) => y.id === el.dataset.lc), addr("instructions", L.tab)));
}
function libCardHtml(L, x, opts = {}) {
  const c = L.card(x), sub = opts.project ? `${x.enabled ? "On" : "Off"} · ${esc(x[L.key] || "Other")}${x.by && x.by !== "you" ? ` · suggested by ${esc(x.by)}` : ""}` : c.sub;
  return `<div class="scard icard lib-card ${L.api === "instructions" ? "ui-card" : "st-card"} ${c.on === false ? "off" : ""}" data-lc="${esc(x.id)}" tabindex="0" role="button">
      <span class="icard-head">${folderPic(...L.look(x[L.key] || "Other"))}<span class="scard-title" style="padding:0">${esc(x.title)}</span>
        <span class="row" style="gap:4px;flex:none">${"on" in c ? `<button type="button" class="ui-switch" role="switch" aria-checked="${!!c.on}" data-tip="${c.on ? `On: agents follow it${opts.project ? " for this project" : ""}. Click to turn it off` : "Off: agents ignore it. Click to turn it on"}" aria-label="${c.on ? "Turn off" : "Turn on"}"></button>` : ""}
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
// (2026-12-25, owner) The Create pop-up has no "From samples" tab any more: the samples are Studio packs now (Workshop → Studio packs: Making videos › Working with agents,
// Starter creation styles…). The pop-up is just the card to write.
const libNewNav = () => "";
const wireLibNewNav = () => {};
// A folder of your own: new, or renamed (its cards follow).
function libFolderDialog(L, old = "") {
  const path = `${L.api}/${L.api === "styles" ? "headers" : "topics"}`;
  nameDialog({ title: old ? `Rename ${L.folder}` : `New ${L.folder}`, note: L.folderHelp, old, max: 40, ok: old ? "Rename" : `Make ${L.folder}`,
    save: (name) => (old ? act(`Renamed the ${L.folder} “${old}” to “${name}”`, () => call("POST", `${path}/rename`, { from: old, to: name }), () => call("POST", `${path}/rename`, { from: name, to: old }))
      : act(`Made the ${L.folder} “${name}”`, () => call("POST", path, { name }), () => call("POST", `${path}/remove`, { name }))).then((d) => { if (d) { sfPick(L.searchKey, name); render(); } return d; }) });
}
// A card: new or changed, in a folder (＋ New … in the menu makes a folder first). project: a project's own instruction.
function libCardDialog(L, x, folder = "", project = "") {
  project = x?.project || project;
  const groups = L.groups(), cur = x?.[L.key] || folder || (L.api === "instructions" ? "Other" : groups[0]), on = L.api === "instructions";
  const tabs = !x && !project;   // a new card of the library: the Create pop-up's tabs
  modal(`${tabs ? libNewNav(L, "new") : ""}<h2>${x ? `Edit ${L.noun}` : `New ${L.noun}`}${project ? ` <span class="muted" style="font-size:var(--size-body);font-weight:500">for ${esc(projectOf(project)?.name || "this project")}</span>` : ""}</h2>
    <div class="muted" style="font-size:var(--size-small)">${L.dialogNote}</div>
    <label>Title</label><input name="title" required maxlength="100" value="${esc(x?.title || "")}" placeholder="${esc(L.titlePh)}">
    ${L.when ? `<label>Read it when <span class="muted" style="font-weight:400">(which tasks need it: agents see this line and open the guide only then)</span></label><input name="when" maxlength="300" value="${esc(x?.when || "")}" placeholder="e.g. drawing or moving a character whose arms bend (fights, walks with real steps)">` : ""}
    <label>${L.textLabel}</label><textarea name="text" rows="${L.rows}" required ${L.textMax ? `maxlength="${L.textMax}"` : ""} placeholder="${esc(L.textPh)}">${esc(x?.text || "")}</textarea>
    <div class="row" style="gap:10px;align-items:flex-end;flex-wrap:wrap">
      <div><label>${L.Folder}</label>${folderSelect(groups, cur, L.folder)}</div>
      ${on ? `<label class="check" style="margin:0 0 6px"><input type="checkbox" role="switch" name="enabled" ${!x || x.enabled ? "checked" : ""}> On (agents follow it)</label>` : ""}</div>
    ${!on && x && stUsers(x).length ? `<div class="muted" style="font-size:var(--size-small)">Picked by ${esc(stUsers(x).map((p) => p.name).join(", "))}: a change here changes what agents do for ${stUsers(x).length === 1 ? "it" : "them"}.</div>` : ""}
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
    if (sfPicked(L.searchKey) && !project) { sfPick(L.searchKey, g); render(); }   // looking at one folder: go to the one it was put in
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
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${esc(ok)}</button></div>`,
  async (fd) => {
    const name = String(fd.get("name") || "").trim();
    if (!name || name === old) return;
    const bad = validate?.(name);
    if (bad) { toast(bad); return false; }
    const d = await save(name).catch(() => null);
    if (!d) return false;
  });
}

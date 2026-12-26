// ------------------------------------------------------------ Idea Board
const IDEA_COLORS = ["", "#d6609a", "#e5604f", "#e0a33a", "#4fbf7a", "#6aa8ff", "#9b7ae0"];
const ideaDraft = { title: "", text: "", html: "", color: "", project: "", tags: "", files: [] };   // the "new idea" box survives re-renders
const IDEA_FILTERS = {
  all: ["All", () => true], pinned: ["Pinned", (i) => i.pinned], pictures: ["With pictures", (i) => (i.images || []).length > 0],
  videos: ["Made into videos", (i) => (i.videos || []).length > 0], open: ["Not used yet", (i) => !(i.videos || []).length],
};
const IDEA_SORTS = {
  changed: ["Recently changed", (a, b) => (b.updated || "").localeCompare(a.updated || "")],
  newest: ["Newest first", (a, b) => (b.created || "").localeCompare(a.created || "")],
  oldest: ["Oldest first", (a, b) => (a.created || "").localeCompare(b.created || "")],
  title: ["Title A–Z", (a, b) => (a.title || a.text || "").localeCompare(b.title || b.text || "")],
};
const linkify = (t) => esc(t).replace(/https?:\/\/[^\s<]+/g, (u) => `<a href="${u}" target="_blank" rel="noopener">${u}</a>`);
const imgUrl = (f) => "/user-data/" + f.split("/").map(encodeURIComponent).join("/");

function colorPicker(name, current) {
  return `<span class="swatches">${IDEA_COLORS.map((c) => `<label title="${c || "no colour"}"><input type="radio" name="${name}" value="${c}" ${c === (current || "") ? "checked" : ""}>
    <span class="swatch" style="background:${c || "transparent"}">${c ? "" : "∅"}</span></label>`).join("")}</span>`;
}

// A project picker: a button and a menu with the projects outside folders first, then one group per folder (closed
// until you open it), like the left menu. A hidden <select> holds the value, so code reads .value and hears "change".
function projectSelect(id, current, blank = "No project", attrs = "") {
  const cur = projectOf(current);
  const item = (p) => `<button type="button" class="pp-item ${p.id === current ? "on" : ""}" data-v="${esc(p.id)}">${avatar(p, 16)} ${esc(p.name)}</button>`;
  const folders = projectFolders().map((f) => {
    const inside = S.projects.filter((p) => folderOf(p) === f);
    return inside.length ? `<details class="size-grp"><summary>📁 ${esc(folderLabel(f))}<span class="size-n">${inside.length}</span></summary>${inside.map(item).join("")}</details>` : "";
  }).join("");
  return `<span class="pp-wrap"><select ${id ? `id="${id}"` : ""} ${attrs} hidden><option value="">${esc(blank)}</option>${S.projects.map((p) => `<option value="${esc(p.id)}" ${p.id === current ? "selected" : ""}>${esc(p.name)}</option>`).join("")}</select>
    <button type="button" class="ghost size-btn pp-btn" aria-haspopup="true" aria-expanded="false">${cur ? avatar(cur, 16) : ""}<span class="pp-cur">${esc(cur ? cur.name : blank)}</span><span class="size-caret">▾</span></button>
    <div class="size-menu pp-menu" hidden>${S.projects.length > 10 ? `<input type="search" class="pp-q" placeholder="Search ${S.projects.length} projects…" aria-label="Search projects">` : ""}<button type="button" class="pp-item ${current ? "" : "on"}" data-v="">${esc(blank)}</button>
      ${S.projects.filter((p) => !folderOf(p)).map(item).join("")}${folders}</div></span>`;
}
document.addEventListener("click", (e) => {
  const btn = e.target.closest(".pp-btn"), inMenu = e.target.closest(".pp-menu");
  $$(".pp-menu").forEach((m) => { if (m !== btn?.nextElementSibling && m !== inMenu) { m.hidden = true; m.previousElementSibling?.setAttribute("aria-expanded", "false"); } });
  if (btn) { const m = btn.nextElementSibling; m.hidden = !m.hidden; btn.setAttribute("aria-expanded", String(!m.hidden)); return; }
  const it = e.target.closest(".pp-item");
  if (!it) return;
  const w = it.closest(".pp-wrap"), sel = $("select", w), p = projectOf(it.dataset.v);
  sel.value = it.dataset.v;
  const b = $(".pp-btn", w);
  b.innerHTML = `${p ? avatar(p, 16) : ""}<span class="pp-cur">${esc(p ? p.name : sel.options[0].textContent)}</span><span class="size-caret">▾</span>`;
  $$(".pp-item", w).forEach((x) => x.classList.toggle("on", x === it));
  it.closest(".pp-menu").hidden = true; b.setAttribute("aria-expanded", "false");
  sel.dispatchEvent(new Event("change", { bubbles: true }));
});

async function uploadIdeaPictures(id, files) {
  let idea = null;
  for (const f of files) {
    toast(`Adding ${f.name}…`);
    idea = await upload(`ideas/${id}/images`, f).catch(() => idea);
  }
  return idea;
}

function renderIdeas() {
  const ideas = S.ideas || [];
  const q = (SEARCH.ideas || "").trim().toLowerCase();
  if (q && ideaHits?.q !== q && !loading.has("find" + q)) {   // the full notes are searched on the server, then shown again
    loading.add("find" + q);
    fetch("/api/ideas?q=" + encodeURIComponent(q)).then((r) => r.json()).then((d) => { ideaHits = { q, ids: d.ids || [] }; })
      .catch(() => {}).finally(() => { loading.delete("find" + q); if ((SEARCH.ideas || "").trim().toLowerCase() === q && view.page === "ideas" && !typing()) renderIdeas(); });
  }
  const textOf = (i) => `${i.title} ${i.text} ${(i.tags || []).join(" ")} ${(i.images || []).map((x) => x.caption).join(" ")}` + (ideaHits?.q === q && ideaHits.ids.includes(i.id) ? " " + q : "");
  const ctl = cardControls("ideas", IDEA_SORTS, IDEA_FILTERS, ideas, textOf);
  const shown = ctl.list.sort((a, b) => (b.pinned ? 1 : 0) - (a.pinned ? 1 : 0));   // pinned first, then the sort
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between"><div class="row" style="gap:6px"><h2>💡 Idea Board</h2>${help("Keep anything for later: a title, notes, links and pictures. Pin the important ones (they stay first), and turn one into a video when you're ready. Ideas are grouped by the project they're for; click one to open it.")}</div>
        <span class="row" style="gap:8px"><span class="muted">${ideas.length} idea${ideas.length === 1 ? "" : "s"}</span>
          <button type="button" class="icon-only" id="ni-open" data-tip="New idea" aria-label="New idea">＋</button></span></div>
    </div>
    <template id="ni-tpl">
      <div class="new-idea" id="new-idea">
        ${richEditor("ni-text", ideaDraft.html || plainToHtml(ideaDraft.text), "Write the idea… (you can paste or drop pictures here too)")}
        <div class="row" id="ni-pics">${ideaDraft.files.map((f, i) => `<span class="draft-pic"><img src="${f.url}" alt=""><button type="button" class="ghost small" data-unpick="${i}" title="Remove">✕</button></span>`).join("")}</div>
        <div class="row" style="margin-top:8px"><label class="small" style="margin:0;cursor:pointer;color:var(--accent)">＋ Add pictures…<input type="file" id="ni-file" accept="image/*,.heic,.heif" multiple hidden></label></div>
        ${ideaDetails(ideaDraft.title, ideaDraft.tags, colorPicker("ni-color", ideaDraft.color), projectSelect("ni-project", ideaDraft.project, "For any project"),
          `<button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" id="ni-save" data-save>Save idea</button>`)}
      </div>
    </template>
    ${ideas.length ? ctl.html + (shown.length ? `<div data-ct-page="ideas">${ideaGroups(shown, ctl.searching)}</div>` : `<div class="empty">No ideas match.</div>`) : `<div class="empty">No ideas yet. Press <b>＋</b> to write the first one.</div>`}`;
  ctl.wire(renderIdeas);
  pageTabs();
  $("#ni-open").onclick = newIdeaDialog;   // (2026-12-26, owner) Concepts → Idea board writes its idea in a pop-up, as before; the Workshop → Ideas keeper has its own tab for it
  if (newIdeaDialog.open) {   // pictures were added: draw the pop-up again
    if (typeof workshopSections === "function") workshopSections();   // on the Workshop's Ideas keeper the window is in the page just drawn over: back into it first
    newIdeaDialog();
  }
  foldCards();
  lazyMedia();
  wireIdeaList(ideas);
}
/** An idea's Details section, at the bottom of its window (2026-12-26, owner): title, tags, colour and project. */
const ideaDetails = (title, tags, colour, project, buttons, more = "") => detailsBoard({ name: title, nameLabel: "Title", nameCls: "id-title", nameMax: 200, namePlaceholder: "Title (optional)", tags,
  extra: `<div class="dt-f"><label>Colour</label>${colour}</div><div class="dt-f"><label>For project</label>${project}</div>${more}`, buttons });
// ＋ New idea: the box in a pop-up. What you write is kept (ideaDraft) if you close it before saving.
function newIdeaDialog() {
  const m = $("#modal");
  modal(`<h2>✏️ New idea</h2>${$("#ni-tpl").innerHTML}`, () => {}, { cls: "wide", onClose: () => { newIdeaDialog.open = false; } });
  newIdeaDialog.open = true;
  const box = $("#modal-body #new-idea");
  wireTagEditors(box);
  $(".id-title", box).oninput = (e) => ideaDraft.title = e.target.value;
  $('.dt-board input[type=hidden][name="tags"]', box).addEventListener("input", (e) => ideaDraft.tags = e.target.value);
  wireRich("ni-text", (html, text) => { ideaDraft.html = html; ideaDraft.text = text; });
  $$('input[name="ni-color"]').forEach((r) => r.onchange = () => ideaDraft.color = r.value);
  $("#ni-project").onchange = (e) => ideaDraft.project = e.target.value;
  const addFiles = (files) => {
    const pics = [...files].filter((f) => f.type.startsWith("image/") || /\.(heic|heif)$/i.test(f.name));
    if (!pics.length) return;
    pics.forEach((f) => ideaDraft.files.push({ file: f, url: /\.(heic|heif)$/i.test(f.name) ? "" : URL.createObjectURL(f) }));
    renderIdeas();
  };
  onFiles($("#ni-file"), addFiles);
  box.addEventListener("paste", (e) => { if (e.clipboardData?.files?.length) { e.preventDefault(); addFiles(e.clipboardData.files); } });
  box.addEventListener("dragover", (e) => { e.preventDefault(); box.classList.add("drop"); });
  box.addEventListener("dragleave", () => box.classList.remove("drop"));
  box.addEventListener("drop", (e) => { e.preventDefault(); box.classList.remove("drop"); addFiles(e.dataTransfer.files); });
  $$("#modal-body [data-unpick]").forEach((b) => b.onclick = () => { const [gone] = ideaDraft.files.splice(Number(b.dataset.unpick), 1); if (gone?.url) URL.revokeObjectURL(gone.url); renderIdeas(); });   // (code review 2026-12-08 #46) previews let go
  $("#ni-save").onclick = async (e) => {
    const files = ideaDraft.files.map((x) => x.file);
    if (!ideaDraft.title.trim() && !ideaDraft.text.trim() && !files.length) return toast("Write something or add a picture first.");
    e.target.disabled = true;
    const idea = await call("POST", "ideas", { title: ideaDraft.title, text: ideaDraft.text, html: ideaDraft.html, color: ideaDraft.color, tags: detailsOf(box).tags,
      project_id: ideaDraft.project, expect_pictures: files.length > 0 }).catch(() => null);
    if (!idea) { e.target.disabled = false; return; }
    ideaDraft.files.forEach((x) => { if (x.url) URL.revokeObjectURL(x.url); });
    Object.assign(ideaDraft, { title: "", text: "", html: "", color: "", project: "", tags: "", files: [] });
    m.close();
    if (files.length) await uploadIdeaPictures(idea.id, files);
    toast("Idea saved");
    renderIdeas();
  };
}
function wireIdeaList(ideas) {
  $$("[data-idea]").forEach((card) => {
    const idea = ideas.find((i) => i.id === card.dataset.idea);
    const open = async () => {   // (code review 2026-12-08 #46) never from the list's short copy: its notes are cut, and saving would write them over the full ones
      const full = ideaFull(idea.id, false) || await fetchFull("ideas", idea.id, IDEAS_FULL);
      if (full) return editIdea(full);
      errorBox(`The idea couldn't be opened: ${FULL_FAILED.get("ideas" + idea.id)?.why || "its notes didn't load"}. Try again in a moment.`);
    };
    card.onclick = (e) => { if (!e.target.closest("button, a, .kebab, [data-view]")) open(); };
    card.onkeydown = (e) => { if (e.target === card && (e.key === "Enter" || e.key === " ")) { e.preventDefault(); open(); } };
    $(".i-pin", card).onclick = () => editStep(`${idea.pinned ? "Unpinned" : "Pinned"} the idea “${short(idea.title || idea.text)}”`, `ideas/${idea.id}`,
      { pinned: !idea.pinned }, { pinned: !!idea.pinned }).catch(() => {});
    card.addEventListener("kebab", (e) => {
      if (e.detail === "edit") open();
      if (e.detail === "video") ideaToVideo(idea);
      if (e.detail === "del" && confirm(`Delete this idea${idea.images?.length ? ` and its ${idea.images.length} picture(s)` : ""}? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) call("DELETE", `ideas/${idea.id}`);
    });
    $$("[data-view]", card).forEach((img) => img.onclick = () => viewPictures(idea, Number(img.dataset.view)));
  });
}

// Ideas grouped by the project they're for (in the left menu's order), each group a folder; ideas for any project last.
function ideaGroups(list, open = false) {
  const pidOf = (i) => projectOf(i.project_id) ? i.project_id : "";
  const groups = [...S.projects.map((p) => [p, list.filter((i) => pidOf(i) === p.id)]), [null, list.filter((i) => !pidOf(i))]].filter(([, xs]) => xs.length);
  return groups.map(([p, xs]) => `<details class="ib-group" id="idg-${esc(p ? p.id : "none")}" ${open ? "open" : ""}><summary>${p ? avatar(p, 20) : "💡"} ${esc(p ? p.name : "For any project")}<span class="ep-hint">${xs.length} idea${xs.length === 1 ? "" : "s"}${xs.some((i) => i.pinned) ? ` · ${xs.filter((i) => i.pinned).length} pinned` : ""}</span></summary>
    <div class="card-grid script-grid">${xs.map(ideaCard).join("")}</div></details>`).join("");
}
// An idea as a small card, like a script in AI Scripts: click it to open it; ☆ pins it; ⋮ for the rest.
function ideaCard(i) {
  const pics = i.images || [];
  const vids = (i.videos || []).map((id) => reelOf(id)).filter(Boolean);
  return `<div class="scard icard" data-idea="${esc(i.id)}" tabindex="0" role="button" style="${i.color ? `border-top:4px solid ${esc(i.color)}` : ""}">
    <span class="icard-head"><span class="scard-title" style="padding:0">${esc(i.title) || `<span class="muted">Untitled</span>`}</span>
      <span class="row" style="gap:2px;flex:none"><button type="button" class="mini-btn i-pin ${i.pinned ? "pinned" : ""}" data-tip="${i.pinned ? "Unpin" : "Pin it: pinned ideas stay first"}" aria-label="${i.pinned ? "Unpin" : "Pin"}">${i.pinned ? "★" : "☆"}</button>
        ${kebab([["edit", "✎ Open"], ["video", "🎬 Make a video"], ["del", "🗑 Delete", "danger"]])}</span></span>
    ${pics.length ? `<span class="icard-pics" data-ct="pics">${pics.slice(0, 3).map((x, n) => `<img src="${imgUrl(x.file)}" alt="${esc(x.caption)}" data-view="${n}" loading="lazy">`).join("")}${pics.length > 3 ? `<span class="more" data-view="3">+${pics.length - 3}</span>` : ""}</span>` : ""}
    <span class="scard-text" data-ct="text">${esc(short(i.text || "", 180))}</span>
    ${(i.tags || []).length ? `<span class="scard-sub" data-ct="tags">${i.tags.map((t) => "#" + esc(t)).join("  ")}</span>` : ""}
    <span class="scard-sub" data-ct="sub">${vids.length ? `🎬 ${vids.length} video${vids.length === 1 ? "" : "s"} · ` : ""}${pics.length ? `🖼 ${pics.length} · ` : ""}${esc(fmtDate(i.updated || i.created))}</span>${ctWhen(i)}</div>`;
}

function editIdea(idea) {
  const render = (i) => `
    <h2>Edit idea</h2>
    <label>Notes</label>${richEditor("ei-text", i.html || plainToHtml(i.text), "Notes…")}
    <label>Pictures</label>
    <div class="ei-pics">${(i.images || []).map((x) => `<div class="ei-pic"><img src="${imgUrl(x.file)}" alt="">
      <input data-cap="${esc(x.id)}" value="${esc(x.caption)}" placeholder="Caption">
      <button type="button" class="danger small" data-rm="${esc(x.id)}">Remove</button></div>`).join("") || `<div class="muted" style="font-size:12px">No pictures.</div>`}</div>
    <label class="small" style="cursor:pointer;color:var(--accent)">＋ Add pictures…<input type="file" id="ei-file" accept="image/*,.heic,.heif" multiple hidden></label>
    ${ideaDetails(i.title, (i.tags || []).join(", "), colorPicker("color", i.color), projectSelect("ei-project", i.project_id, "Any project"), `<button value="cancel" class="ghost" formnovalidate>Close</button><button value="save">Save</button>`,
      `<div class="dt-f"><label>On the board</label><label class="check" style="margin:0"><input type="checkbox" name="pinned" ${i.pinned ? "checked" : ""}> Pinned (stays first)</label></div>`)}`;
  const note = { html: idea.html || "", text: idea.text || "" };
  const wire = () => {
    wireTagEditors($("#modal-body"));
    wireRich("ei-text", (html, text) => { note.html = html; note.text = text; });
    // (code review 2026-12-02 #34) the caption before this edit is the box's own last value (the idea drawn here is
    // from before the first edit, so a second undo went back past it)
    $$("[data-cap]").forEach((c) => { c.dataset.was = c.value; c.onchange = () => { const was = c.dataset.was; c.dataset.was = c.value;
      editStep(`Changed a picture caption of “${short(idea.title)}”`, `ideas/${idea.id}/images/${c.dataset.cap}`, { caption: c.value }, { caption: was }, "/ideas").catch(() => { c.dataset.was = was; }); }; });
    $$("[data-rm]").forEach((b) => b.onclick = async () => {
      if (!confirm("Remove this picture? It moves to Recently deleted (⚙ ▾), where you can bring it back into this idea.")) return;
      const i = await call("DELETE", `ideas/${idea.id}/images/${b.dataset.rm}`).catch(() => null);
      if (i) { idea = i; refill(); }
    });
    onFiles($("#ei-file"), async (files) => {
      const i = await uploadIdeaPictures(idea.id, files);
      if (i) { idea = i; refill(); }
    });
  };
  const refill = () => {   // keep what was typed, show the new pictures
    const fd = new FormData($("#modal-body"));
    const kept = { ...idea, title: fd.get("name"), tags: detailsOf($("#modal-body")).tags, text: note.text, html: note.html || plainToHtml(note.text), color: fd.get("color") ?? idea.color, pinned: fd.get("pinned") === "on", project_id: $("#ei-project").value };
    $("#modal-body").innerHTML = render(kept);
    wire();
  };
  modal(render(idea), async (fd) => {
    const now = { title: fd.get("name"), tags: detailsOf($("#modal-body")).tags, text: note.text, html: note.html, color: fd.get("color") || "", pinned: fd.get("pinned") === "on", project_id: $("#ei-project").value };
    const was = { title: idea.title || "", tags: idea.tags || [], text: idea.text || "", html: idea.html || "", color: idea.color || "", pinned: !!idea.pinned, project_id: idea.project_id || "" };
    const saved = await editStep(`Edited the idea “${short(now.title || now.text)}”`, `ideas/${idea.id}`, now, was, "/ideas", false).catch(() => null);
    if (!saved) return false;
    toast("Idea saved");
  });
  wire();
}

function viewPictures(idea, start) {
  const pics = idea.images || [];
  let n = Math.min(start, pics.length - 1);
  const show = () => {
    const x = pics[n];
    $("#modal-body").innerHTML = `
      <div class="row between"><h3>${esc(idea.title || "Idea")} <span class="muted" style="font-weight:400">${n + 1} / ${pics.length}</span></h3>
        <button value="cancel" class="ghost small">Close</button></div>
      <img src="${imgUrl(x.file)}" alt="" class="viewer">
      ${x.caption ? `<div class="muted" style="margin-top:6px">${esc(x.caption)}</div>` : ""}
      ${pics.length > 1 ? `<div class="row" style="justify-content:center;margin-top:8px"><button type="button" class="ghost small" id="pv-prev">← Previous</button><button type="button" class="ghost small" id="pv-next">Next →</button></div>` : ""}`;
    $("#pv-prev")?.addEventListener("click", () => { n = (n - 1 + pics.length) % pics.length; show(); });
    $("#pv-next")?.addEventListener("click", () => { n = (n + 1) % pics.length; show(); });
  };
  modal("", () => {}, { cls: "wide" });
  show();
}

function ideaToVideo(idea) {
  modal(`
    <h2>Make a video from this idea</h2>
    <div class="muted">Creates a <b>script-only</b> video: its title is the idea's title and its script is the idea's notes. Nothing is generated until you press <b>Start making clips</b> on it.</div>
    <label>Project</label>${projectSelect("tv-project", idea.project_id || S.projects[0]?.id, "Choose a project…")}
    <label>Clip ideas, one per line (optional; you can add them later)</label>
    <textarea id="tv-prompts" rows="4"></textarea>
    <div class="row" style="margin-top:16px;justify-content:flex-end">
      <button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Create video</button></div>`, async () => {
    const pid = $("#tv-project").value;
    if (!pid) { toast("Choose a project."); return false; }
    const prompts = $("#tv-prompts").value.split("\n").map((x) => x.trim()).filter(Boolean);
    const r = await call("POST", `ideas/${idea.id}/to-video`, { project_id: pid, prompts }).catch(() => null);
    if (!r) return false;
    toast("Video created from the idea");
    go(r.project_id, r.id);
  });
}


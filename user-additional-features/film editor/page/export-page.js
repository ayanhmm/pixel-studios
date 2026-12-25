// ---- exporting
// what's being made is said beside the editor's name (the buttons are symbols); "" when it ends
function feBusySay(btn, now) { FE.busyNow = now; btn.disabled = !!now; btn.classList.toggle("fe-working", !!now); feSaveState(); }
async function feExport() {
  if (FE.busy) return;
  await feSave();
  if (FE.dirty) return;
  fePause();
  FE.busy = "export";
  const btn = $(".fe-export", FE.root);
  const key = feProgKey(), poll = setInterval(async () => { const p = await fetch(`/api/film-editor/progress/${key}`).then((r) => r.json()).catch(() => null);
    if (p?.now && FE.root && FE.busy) feBusySay(btn, `⏳ Exporting: ${p.now} ${Math.round(p.percent || 0)}%`); }, 600);
  feBusySay(btn, "⏳ Exporting…");
  try {
    const d = await feSend("POST", `${fePath()}/export`, FE.ctx.project ? { reveal: true } : {});
    if (FE.ctx.reel) { FE.post = d.post; FE.compiled = d.reel?.final_compiled || FE.compiled; toast("Exported: the Final video is now this edit (the compiled one is kept)"); refresh(true); }
    else toast(`Exported ${feTime(d.duration)}: shown in Finder`);
    if (d.warning) errorBox(`⚠ ${d.warning}`);   // (code review 2026-12-08 #49) pieces whose file is gone, left out
  } catch { /* the error was shown */ }
  finally { clearInterval(poll); FE.busy = ""; feBusySay(btn, ""); if (FE.root) feInsp(); }
}
// (2026-12-08) 💾 Save: the edit made into a video of its own, kept as a version (the Final video doesn't change)
function feSaveVersion() {
  if (FE.busy) return;
  modal(`<h2>💾 Save this edit as a video</h2><div class="muted" style="font-size:13px">It's kept as a version of its own: the video's timeline → 🎞 Post production video. The Final video (the one that's posted) doesn't change.</div>
    <label>Name<input name="name" maxlength="80" autofocus placeholder="Version ${(FE.saves || []).length + 1}"></label>
    <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button type="button" class="ghost" value="cancel" formnovalidate>Cancel</button><button>💾 Save</button></div>`,
  (f) => { feSaveVersionRun(String(f.get("name") || "").trim()); }, { nodirty: true });   // the pop-up closes at once: its progress is in the top bar
  $("#modal-body input[name=name]")?.focus();
}
async function feSaveVersionRun(name) {
  await feSave();
  if (FE.dirty || FE.busy) return;
  fePause();
  FE.busy = "save";
  const btn = $(".fe-savev", FE.root);
  feBusySay(btn, "⏳ Saving a version…");
  const poll = setInterval(async () => { const p = await fetch(`/api/film-editor/progress/${feProgKey()}`).then((r) => r.json()).catch(() => null);
    if (p?.now && FE.root && FE.busy) feBusySay(btn, `⏳ Saving a version: ${p.now} ${Math.round(p.percent || 0)}%`); }, 600);
  try {
    const d = await feSend("POST", `${fePath()}/save`, { name });
    FE.saves = d.reel?.post_saves || FE.saves;
    toast(`Saved “${d.save.name}”: the video's timeline → 🎞 Post production video`);
    if (d.warning) errorBox(`⚠ ${d.warning}`);
    refresh(true);
  } catch { /* the error was shown */ }
  finally { clearInterval(poll); FE.busy = ""; feBusySay(btn, ""); }
}
async function feUse(edited) {
  try { const d = await feSend("POST", `${fePath()}/use`, { edited }); FE.post = d.reel?.post || FE.post; FE.compiled = d.reel?.final_compiled || null; toast(edited ? "The Final video is the edited one" : "The Final video is the compiled one again"); refresh(true); feInsp(); } catch { /* shown */ }
}
async function feReset() {
  if (!confirm("Forget these edits and lay the video out again as Compile joins it? (Your last export stays until you export again.)")) return;
  try { await feSend("DELETE", fePath()); } catch { return; }
  FE.dirty = false; clearTimeout(FE.saveT);
  filmEditor(FE.ctx, FE.inline ? FE.root.parentElement : null);   // (2026-12-25) in the page it stays in its box (it used to open over the whole window)
}

function feOpenPage(id) { history.pushState(null, "", `/addon/film-editor?project=${encodeURIComponent(id)}`); view = parseHash(); render(); }

const feNewProject = () => modal(`<h2>＋ New film editor project</h2><label>Name<input name="name" maxlength="120" placeholder="My film"></label>
      <label>Shape<select name="ratio"><option value="vertical">Vertical 9:16 (Reels, Shorts)</option><option value="landscape">Landscape 16:9</option><option value="square">Square 1:1</option><option value="portrait">Portrait 4:5</option></select></label>
      <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button type="button" class="ghost" value="cancel" formnovalidate>Cancel</button><button>Make it</button></div>`,
    async (f) => { const d = await feSend("POST", "film-editor/projects", { name: String(f.get("name") || "").trim() || "My film", ratio: f.get("ratio") }); feOpenPage(d.id); }, { nodirty: true });
// (2026-12-25, owner: "in film editor also, these two tabs should appear") The studio's tab row (WORKSHOP, js/ui/workshop-menu.js)
// calls these: the desk opens the project it had last, else the one changed last, else asks for a new one.
const FE_DESK = { last: "" };
const feOnDesk = () => view.page === "addon" && view.reelId === "film-editor" && !!new URLSearchParams(location.search).get("project");
async function feLeaveDesk() { if (FE.root) await feClose(); return !FE.root; }   // false: its last changes couldn't be saved, and you chose to stay
async function feOpenDesk() {
  const all = (await feGet("film-editor/projects")).projects, last = FE_DESK.last || prefs.filmDesk;
  const p = all.find((x) => x.id === last) || [...all].sort((a, b) => String(b.changed || "").localeCompare(String(a.changed || "")))[0];
  p ? feOpenPage(p.id) : feNewProject();
}

// ---- its own page (/addon/film-editor): projects of any files, and the studio's videos
async function filmEditorPage(main) {
  const alone = document.documentElement.classList.contains("alone");
  // (2026-12-24, owner) a project opens as a page of its own (?project=<id>), the editor a section of it like under a video's Final video
  const pid = new URLSearchParams(location.search).get("project");
  if (pid) {
    // (2026-12-25, owner) the Editing desk tab; Overview (the projects) is the other one, so there is no ← of its own in the studio
    FE_DESK.last = prefs.filmDesk = pid; savePrefs();
    main.innerHTML = `<div class="row fe-page-head" style="gap:8px;align-items:center">${alone ? `<button type="button" class="ghost small icon-only fe-page-back" data-tip="Back to the film editor's projects" aria-label="Back to the projects">←</button>` : ""}<b class="fe-page-name"></b></div>
      <div class="fe-page-host"></div>`;
    if (alone) $(".fe-page-back", main).onclick = async () => { if (!(await feLeaveDesk())) return; history.pushState(null, "", "/addon/film-editor"); view = parseHash(); render(); };
    Promise.resolve(filmEditorInline($(".fe-page-host", main), { project: pid })).then(() => { const n = $(".fe-page-name", main); if (n && FE.doc) n.textContent = FE.doc.name || ""; });
    return;
  }
  main.innerHTML = `<div class="card"><div class="row between"><h2 style="margin:0">🎞 Film editor</h2></div><div class="muted" style="font-size:12px;margin-top:4px">Videos are cut and saved with FFmpeg.</div>
    <div class="muted" style="margin-top:6px">Edit videos on a timeline: bring in videos, sounds and pictures from your Mac, trim, split and move them, fade them, change their speed and volume, then export an mp4. Everything runs on this Mac (ffmpeg).${alone ? " What you make is kept in this folder's user-data/." : " A studio video's post production opens from its Final video → 🎞 Post production."}</div></div>
    <div class="card"><div class="fep-list muted">Loading…</div></div>`;
  let d;
  try { d = await feGet("film-editor/projects"); } catch { return; }
  // (2026-12-19, owner) the projects as cards like the Catalog's: search, Sort, Contents (the list is drawn again on its own, from
  // what was fetched, so a search or a sort doesn't fetch again)
  const shape = (p) => p.w > p.h ? "Landscape" : p.w < p.h ? "Vertical" : "Square";
  const card = (p) => `<div class="ws-card fep-card" data-id="${esc(p.id)}"><b class="ws-name" data-tip="${esc(p.name)}">🎞 ${esc(p.name)}</b>
      <div class="muted ws-sub" data-ct="details">${esc(shape(p))} ${p.w}×${p.h} · ${p.items} piece${p.items === 1 ? "" : "s"}</div>
      <div class="muted ws-sub" data-ct="changed">${p.changed ? `Changed ${esc(fmtDate(p.changed))}` : ""}</div>
      <div class="row ws-acts" style="gap:4px" data-ct="actions"><button type="button" class="ghost small fep-open" data-id="${esc(p.id)}">🎞 Open</button><button type="button" class="ghost small icon-only fep-del" data-id="${esc(p.id)}" data-tip="Move it to Recently deleted" aria-label="Delete">🗑</button></div>${ctWhen(p)}</div>`;
  const draw = () => {
    const box = $(".fep-list", main);
    if (!box) return;
    box.classList.remove("muted");
    const list = workshopCards("film-editor", d.projects, { card, fields: [["details", "Shape and pieces"], ["changed", "Last changed"], ["actions", "Buttons (open, delete)"]],
      textOf: (p) => p.name, empty: "No projects yet: ＋ New project.", placeholder: "Search your projects…" });
    box.innerHTML = list.html;
    list.wire(draw);
    // (2026-12-25, owner) New project is a ＋ symbol at the end of the search / Filters / Sort / Contents line, as on the other pages (not a tab)
    const bar = crSearchRow(box) || box.firstElementChild;
    if (bar && !$(".fep-new", bar)) { bar.insertAdjacentHTML("beforeend", `<button type="button" class="ghost icon-btn fep-new" data-tip="New project" aria-label="New project">${ICON.plus}</button>`); $(".fep-new", bar).onclick = feNewProject; }
    $$(".fep-open", box).forEach((b) => b.onclick = () => feOpenPage(b.dataset.id));
    $$(".fep-del", box).forEach((b) => b.onclick = async () => { if (!confirm("Move this project (its edit and the files brought into it) to Recently deleted?")) return; await feSend("DELETE", `film-editor/projects/${b.dataset.id}`).catch(() => {}); filmEditorPage(main); });
  };
  draw();
}

// What the studio's page calls (2026-12-08)
ADDONS["film-editor"] = { open: filmEditor, inline: filmEditorInline, page: filmEditorPage, desk: feOpenDesk, onDesk: feOnDesk, leave: feLeaveDesk };

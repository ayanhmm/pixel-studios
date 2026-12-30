// ------------------------------------------------------------ modals
// Every pop-up has × at the top right. Closing one with changes not saved (×, Esc, Cancel) asks first:
// Save, Don't save, or Keep editing. "Changes" = anything typed or picked in it, or a part of it marked .dirty.
const MODAL = { dirty: false, tidy: [], nextBack: null };   // nextBack: the next pop-up gets a ← Back (openWithBack)   // tidy: the open pop-up's tidy-ups (its classes off, its onClose)
const modalDirty = () => MODAL.dirty || !!$("#modal-body .dirty");
// The button that saves this pop-up: one marked data-save (in the changed part first), else its Save / main button.
function modalSaveButton() {
  const b = $("#modal-body");
  return $(".dirty [data-save]:not(:disabled)", b) || $("[data-save]:not(:disabled)", b) || $("button[value=save]:not(:disabled), button[value=making]:not(:disabled)", b)
    || $$("button[value]:not([value=cancel]):not(:disabled)", b).at(-1) || null;
}
// Ask what to do with changes that aren't saved: resolves "save", "discard" or "cancel".
function askSave(canSave, what = "This pop-up") {
  return new Promise((res) => {
    const d = $("#ask-save");
    $(".as-what", d).textContent = what;
    $(".as-save", d).hidden = !canSave;
    // answered by its buttons (or Esc = keep editing); not by the "close" event, which some browsers send late
    const done = (v) => { d.onclick = d.oncancel = null; if (d.open) d.close(); res(v); };
    d.onclick = (e) => { const b = e.target.closest("button[value]"); if (b) { e.preventDefault(); done(b.value); } };
    d.oncancel = (e) => { e.preventDefault(); done("cancel"); };
    if (!d.open) d.showModal();
    $(canSave ? ".as-save" : ".as-discard", d).focus();
  });
}
async function closeModal() {
  const m = $("#modal");
  if (!m.open) return;
  if (modalDirty()) {
    const btn = modalSaveButton(), a = await askSave(!!btn);
    if (a === "cancel") return "kept";   // Keep editing
    if (a === "save") return btn.type === "submit" ? $("#modal-body").requestSubmit(btn) : btn.click();
  }
  MODAL.dirty = false;
  stopModalMedia();   // (review 2026-12-23) here as well as on the event: see modal(), the event is not always delivered
  m.close();
}
// Esc, as the browser tells a dialog. (2026-12-27, owner) Only the window's own: a file chooser closed with Cancel sends "cancel" too,
// from its <input type=file>, and that one travels up: the window took it for Esc and closed, with nothing chosen and nothing saved.
windowShell((m) => {
  m.addEventListener("cancel", (e) => { if (e.target !== m) return; e.preventDefault(); closeModal(); });
  $(".modal-x", m).addEventListener("click", closeModal);
});
// (2026-12-02) Every pop-up gets a fresh frame (#modal-body): listeners a pop-up added to it went on living in the
// pop-ups after it, so a pop-up opened twice ran each click twice (the voice studio's record and play cancelled
// themselves out). The frame's own listener (a change marks the pop-up as changed) is added to each new frame.
function wireModalFrame(body) {
  ["input", "change"].forEach((ev) => body.addEventListener(ev, (e) => {
    if (!e.target.closest("[data-nodirty], [type=search], [readonly], .we-tabs, .list-bar")) MODAL.dirty = true;
  }));
  // (code review 2026-12-08 #42) Enter in a text or number box presses the pop-up's Save (the browser pressed its first
  // button, often Cancel); with no Save there, Enter does nothing. A box that uses Enter itself (tags…) stops it first.
  body.addEventListener("keydown", (e) => {
    if (e.key !== "Enter" || e.defaultPrevented || e.isComposing || e.shiftKey || e.metaKey || e.ctrlKey || e.altKey) return;
    if (!e.target.matches?.("input:not([type]), input[type=text], input[type=number]")) return;
    e.preventDefault();
    const btn = modalSaveButton();
    if (!btn) return;
    if (btn.type === "submit" && btn.form === body) body.requestSubmit(btn); else btn.click();
  });
}
wireModalFrame($("#modal-body"));
windowShell((m) => m.addEventListener("close", () => { if (!$("#modal").open) MODAL.dirty = false; }));
// (2026-12-17, owner) Closing a pop-up stops what it plays: its own <audio> and <video> (a <dialog> that closes stays in the
// page, so they went on playing) and a sound started from one of its buttons (playToggle).
function stopModalMedia() {
  $$("#modal-body audio, #modal-body video").forEach((m) => { try { m.pause(); } catch { /* */ } });
  if (LISTEN.inModal) listenStop();
}
windowShell((m) => m.addEventListener("close", () => { if (!$("#modal").open) stopModalMedia(); }));
// opts: cls = classes for the pop-up while it's open ("wide", "wide xwide", "wide src-pop"…), taken off when it closes;
// nodirty = its choices aren't changes to save; onClose = run when it closes; popup = always a pop-up, also on a Workshop page, and above a window that is open.
function modal(html, onSubmit, { cls = "", nodirty = false, onClose = null, popup = false } = {}) {
  windowOver(popup);   // from outside the open window: a frame of its own above it (dialogs/window-over.js)
  const m = $("#modal");
  if (!m.open) { MODAL.dirty = false; MODAL.tidy.splice(0).forEach((f) => f(true)); }   // a new pop-up: the one before is tidied first (its classes off); drawn again while open: keep what's changed
  // (review 2026-12-23) Stop the pop-up before this one here, not only on its "close" event. That event is delivered a
  // moment later, and the handler below leaves the media alone when the dialog is open again by then — so a pop-up
  // closed just before this one was drawn went on playing. Checked: close one with sound on its own and it stops; close
  // it and open another straight away and it did not. The body is about to be thrown away, so whatever is in it is the
  // old pop-up's.
  stopModalMedia();
  { const old = $("#modal-body"), body = old.cloneNode(false); old.replaceWith(body); wireModalFrame(body); }   // a fresh frame: no listeners from earlier pop-ups
  $("#modal-body").removeAttribute("data-nodirty");   // a pop-up whose choices aren't changes to save sets it
  $("#modal-body").innerHTML = html;
  detailsApart($("#modal-body"));   // a maker's Details section stands apart from its tools (dialogs/details-board.js)
  if (nodirty) $("#modal-body").dataset.nodirty = "";
  const cs = cls.split(/\s+/).filter(Boolean);
  if (cs.length) m.classList.add(...cs);
  // (2026-12-02) its tidy-up runs when it really closes: a "close" event that arrives after another pop-up already
  // opened (one closed just before this one was drawn) is the earlier pop-up's, not this one's
  if (cs.length || onClose) {
    const done = (force) => { if (!force && m.open) return; m.removeEventListener("close", onEv); MODAL.tidy = MODAL.tidy.filter((f) => f !== done); m.classList.remove(...cs); onClose?.(); };
    const onEv = () => done(false);
    m.addEventListener("close", onEv); MODAL.tidy.push(done);
  }
  $("#modal-body").onsubmit = async (e) => {
    if (e.submitter?.value === "cancel") { if (modalDirty()) { e.preventDefault(); closeModal(); } return; }
    e.preventDefault();
    $("#modal-body").dataset.submitter = e.submitter?.value || "";
    if (await onSubmit(new FormData($("#modal-body"))) !== false) m.close();
  };
  // already open: its contents are replaced (a pop-up drawn again). (2026-12-18, owner) on a Workshop page it opens in the page's
  // own section instead of as a pop-up (ui/workshop-sections.js)
  if (!m.open && !(typeof workshopInline === "function" && workshopInline(m, popup))) m.showModal();
  libButtons($("#modal-body"));
  const nb = MODAL.nextBack; MODAL.nextBack = null;
  if (nb && Date.now() - nb.at < 15000) {   // (the time limit: a maker that failed to open leaves nothing behind for a later pop-up)
    $("#modal-body").insertAdjacentHTML("afterbegin", `<button type="button" class="ghost small modal-back" style="margin-bottom:8px">← Back</button>`);
    $("#modal-body .modal-back").onclick = () => {
      if (modalDirty() && !window.confirm("Go back? What you changed here isn't saved.")) return;
      MODAL.dirty = false; $("#modal").close(); setTimeout(nb.back, 0);
    };
  }
}
windowShell((m) => m.addEventListener("close", () => { if (refresh.pending) { refresh.pending = false; render(); } }));

function editProject(p, siteId = "") {
  const st = p || Object.assign({ name: "", topic: "", site: siteId || S.sites[0]?.id, format: "vertical", prompt_prefix: "", prompt_suffix: "vertical 9:16 framing",
    color: "#6aa8ff", crop: {} }, ...PLATFORMS().map((pl) => platformPage(pl)?.projectDefaults || {}));
  // each platform's own section: {hint, html, collect(body, fd), wire(), saved(project) → true when it did something}
  const forms = Object.fromEntries(PLATFORMS().map((pl) => [pl, platformPage(pl)?.projectForm(st, p)]));
  const cr = st.crop || {};
  const kind0 = p || siteId ? (siteKind(siteOf(st.site)) === "render" ? "video" : siteKind(siteOf(st.site))) : "";   // a renderer is the video task's   // a new project chooses its task first, then its site
  modal(`
    <h2>${p ? "Edit project" : "New project"}</h2>
    ${p ? "" : importNav("ep-import", "A whole project from JSON: its settings, its images and all its videos with their scenes (made by an AI agent, or written by hand)")}
    <div class="ep-step"><div class="row" style="gap:6px"><b>${p ? "Task and site" : "1. What will it do?"}</b>${help("One site and one shape per project, so every video in it looks the same. Point at a task or a site to read about it.")}</div>
      <select id="ep-task" required hidden>
        <option value="" ${kind0 ? "" : "selected"}></option><option value="video" ${kind0 === "video" ? "selected" : ""}>Video generation</option><option value="clipping" ${kind0 === "clipping" ? "selected" : ""}>Video clipping</option></select>
      <div class="ep-tasks">${[["video", "🎬", "Video generation", "AI sites make video from your words: write an idea per clip, the studio copies the prompt and picks up each download."],
        ["clipping", "✂", "Video clipping", "Cut shorts out of long videos: a clipping site finds the moments, reframes and captions them."]].map(([k, ic, t, d]) =>
        `<button type="button" class="ep-task-b ${kind0 === k ? "on" : ""}" data-task="${k}" data-tip="${esc(d)}"><span class="ep-task-ic">${ic}</span>${t}</button>`).join("")}</div>
      <div id="ep-site-row" ${kind0 ? "" : "hidden"}><label>Site</label><select name="site" required id="ep-site" hidden></select><div class="ep-sites" id="ep-sites"></div></div>
    </div>
    <div id="ep-rest" ${kind0 ? "" : "hidden"}>
    ${p ? `<details class="ep-sec"><summary>Basics<span class="ep-hint">name, folder, description, picture</span></summary><div class="ep-body">` : `<div class="ep-basics"><b>2. Basics</b>`}
    <label>Name</label><input name="name" required value="${esc(st.name)}">
    <label>Topic</label><input name="topic" value="${esc(st.topic)}">
    <label>Folder <span class="muted" style="font-weight:400">(groups projects in the left menu)</span></label>
    <select name="folder" id="ep-folder"><option value="">None: keep it at the top of the menu</option>
      ${[...new Set([...projectFolders(), ...(st.folder ? [st.folder] : [])])].map((f) => `<option value="${esc(f)}" ${f === (st.folder || "") ? "selected" : ""}>📁 ${esc(folderLabel(f))}</option>`).join("")}
      <option value="__new">+ New folder…</option></select>
    <input name="folder_new" id="ep-folder-new" maxlength="60" placeholder="Name of the new folder" hidden>
    <label>Description (for you: what this project is about, its audience, ideas for it)</label>
    <textarea name="description" rows="3" placeholder="e.g. 30-second wildlife facts with a calm voiceover, posted twice a week">${esc(st.description || "")}</textarea>
    <label>Picture (shown in the left column instead of the dot)</label>
    <div class="row" style="gap:12px"><span id="pic-preview">${avatar(st.name ? st : { ...st, name: "?" }, 56)}</span>
      <label class="small" style="margin:0;cursor:pointer;color:var(--accent)">Choose a picture…<input type="file" id="pic-file" accept="image/*,.heic,.heif" hidden></label>
      ${st.picture ? `<button type="button" class="ghost small" id="pic-remove">Remove picture</button>` : ""}
      <span class="muted" style="font-size:var(--size-small)" id="pic-note"></span></div>
    ${p ? `</div></details>` : `</div><div class="muted" style="font-size:var(--size-small);margin-top:10px">Shape, prompt words, crop, watermarks and publishing can be set after it's made, in <b>Edit project</b>. It starts vertical (9:16).</div>`}
    <div class="ep-more" ${p ? "" : "hidden"}>
    <details class="ep-sec"><summary>Shape, colour &amp; prompt words<span class="ep-hint" id="ep-site-sum">${kind0 ? esc((kind0 === "clipping" ? "Clipping" : "Generation") + " · " + (siteOf(st.site)?.name || "")) : ""}</span></summary><div class="ep-body">
    <label>Shape</label>
    <select name="format">${Object.entries(FORMATS).map(([k, v]) => `<option value="${k}" ${k === (st.format || "vertical") ? "selected" : ""}>${v} ${k === "vertical" ? "(Reels, Shorts)" : "(normal YouTube videos)"}</option>`).join("")}</select>
    ${p ? `<div class="muted" style="font-size:var(--size-small)">Changes here are for new videos: the videos already made keep the settings they have (change one on its own page).</div>` : ""}
    <label>Colour</label><input type="color" name="color" value="${esc(st.color)}" style="height:34px;width:90px;padding:2px">
    <div class="ep-gen">
      <label>Style words before every prompt</label><textarea name="prompt_prefix" rows="2">${esc(st.prompt_prefix)}</textarea>
      <label>Style words after every prompt</label><textarea name="prompt_suffix" rows="2">${esc(st.prompt_suffix)}</textarea>
    </div>
    <div class="ep-clip">
      <div class="muted" style="font-size:var(--size-small);margin-top:8px">A clipping project cuts shorts out of long videos. Only clip videos you made or may reuse
        (public domain, Creative Commons that allows changes, or with the owner's permission), and credit them.</div>
      <label>Where the long videos come from (a channel, playlist or collection link)</label>
      <input name="source_url" type="url" value="${esc(st.source_url || "")}" placeholder="https://…">
      <label>Credit line <span class="muted" style="font-weight:400">(use {credit} in the caption and description templates)</span></label>
      <input name="credit" value="${esc(st.credit || "")}" placeholder="e.g. Footage: NASA (public domain)">
      <label>Target length of each short, seconds</label>
      <input name="clip_length" type="number" min="5" max="180" step="1" value="${esc(st.clip_length || 30)}">
    </div>
    </div></details>
    <details class="ep-sec" id="ep-crop-sec"><summary>Branding<span class="ep-hint" id="ep-crop-sum">${esc(cropsSummary(cr, st.crops))}</span></summary><div class="ep-body">
    ${cropVersions(cr, st.crops || [], st.format || "vertical", p?.id || "")}
    ${brandPanel(st.brand)}
    </div></details>
    <details class="ep-sec"><summary>Publish to<span class="ep-hint">${PLATFORMS().some((pl) => (st.accounts?.[pl] || []).length) ? "" : "no accounts"}</span></summary><div class="ep-body">
    ${!pubThere() ? noPublish() : publishing()?.accountPicks(st) || ""}
    </div></details>
    ${PLATFORMS().map((pl) => `<details class="ep-sec"><summary>${platformIcon(pl, 16)} ${PLAT[pl].name}<span class="ep-hint">${forms[pl]?.hint || ""}</span></summary><div class="ep-body">
    ${forms[pl]?.html || (pubThere(pl) ? "" : noPublish())}
    </div></details>`).join("")}
    </div>
    </div>
    <div class="row" style="margin-top:16px;justify-content:space-between">
      <span>${p ? `<button type="button" class="danger" id="project-del">Delete project</button>` : ""}</span>
      <span class="row"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save" id="ep-save" ${kind0 ? "" : "hidden"}>Save</button></span>
    </div>`, async (fd) => {
    const body = Object.fromEntries([...fd].filter(([k, v]) => !k.startsWith("crop_") && !(v instanceof File)));
    if (body.clip_length !== undefined) body.clip_length = Number(body.clip_length) || 0;
    if (body.folder === "__new") body.folder = String(body.folder_new || "").trim();
    delete body.folder_new;
    Object.assign(body, collectCrops($("#modal-body .crop-versions")));
    Object.assign(body, brandField($("#modal-body .brand-panel").value?.()));
    Object.values(forms).forEach((f) => f?.collect?.(body, fd));
    publishing()?.collectAccounts(body, fd, st);   // (without publishing, the project's accounts stay as they are)
    if (p) body.id = p.id;
    let pid = p?.id;
    const was = p && Object.fromEntries(Object.keys(body).map((k) => [k, p[k] ?? (k === "folder" ? "" : k === "crops" ? [] : null)]));   // (code review 2026-12-08 #46) a field it never had goes back to none (null) on ↶
    const saved = await act(p ? `Edited the project “${p.name}”` : `Made the project “${body.name}”`,
      async () => { const d = await call("POST", "projects", pid ? { ...body, id: pid } : body); pid = d.id; return d; },
      () => p ? call("POST", "projects", was) : call("DELETE", `projects/${pid}`), p ? "/" + p.id : "").catch(() => null);
    if (!saved) return false;
    if (pic.file) await upload(`projects/${saved.id}/picture`, pic.file).catch(() => {});
    let done = false;
    for (const f of Object.values(forms)) done = !!(await f?.saved?.(saved)) || done;
    if (!done && pic.remove) await call("DELETE", `projects/${saved.id}/picture`).catch(() => {});
    if (p && saved.videos_kept) toast(`Saved. New videos get these settings; the ${saved.videos_kept} existing video${saved.videos_kept === 1 ? "" : "s"} kept what ${saved.videos_kept === 1 ? "it" : "they"} had (change one on its own page).`);
    go(saved.id);
  });
  const pic = { file: null, remove: false };
  Object.values(forms).forEach((f) => f?.wire?.());
  const showKind = () => {   // clipping projects ask for a source and a credit instead of style words
    const task = $("#ep-task").value;
    $$(".ep-gen").forEach((x) => x.hidden = task !== "video");
    $$(".ep-clip").forEach((x) => x.hidden = task !== "clipping");
    $("#ep-site-sum").textContent = task ? `${task === "clipping" ? "Clipping" : "Generation"} · ${siteOf($("#ep-site").value)?.name || ""}` : "";
    $$("#ep-sites .ep-site-b").forEach((b) => b.classList.toggle("on", b.dataset.site === $("#ep-site").value));
  };
  const fillSites = () => {   // only the sites for the chosen task
    const task = $("#ep-task").value, was = $("#ep-site").value || st.site;
    $("#ep-site-row").hidden = !task;
    const list = task === "video" ? [...sitesOfKind("video"), ...sitesOfKind("render")] : task ? sitesOfKind(task) : [];   // generators and renderers
    $("#ep-site").innerHTML = optionList(list, was);
    const tile = (x) => `<button type="button" class="ep-site-b" data-site="${esc(x.id)}" data-tip="${esc([x.plan, x.note, limitOf(x) ? "Limit: " + limitText(x) : ""].filter(Boolean).join(" · "))}">${siteIcon(x, 28)}<span>${esc(x.name)}</span></button>`;
    const online = list.filter((x) => !x.local && siteKind(x) !== "render"), rend = list.filter((x) => !x.local && siteKind(x) === "render"), here = list.filter((x) => x.local);
    $("#ep-sites").innerHTML = online.map(tile).join("")
      + (task === "video" && rend.length ? `<div class="ep-sites-sub">Renderer websites ${help("Sites that turn a described scene (a template, a JSON timeline, HTML) into a video: Connections → Video based → Renderers.")}</div>${rend.map(tile).join("")}` : "")
      + (task === "video" ? `<div class="ep-sites-sub">On this Mac ${help("Renderers you added in Connections → Video based → Renderers (locally hosted). A project on one has its videos made by the studio on your Mac instead of on a site.")}</div>
        ${here.length ? here.map(tile).join("") : `<span class="muted ep-sites-none">None yet: add one in Connections → Video based → Renderers.</span>`}` : here.map(tile).join(""));
    $("#ep-rest").hidden = $("#ep-save").hidden = !task;
    showKind();
  };
  $("#ep-task").onchange = fillSites;
  $$(".ep-task-b").forEach((b) => b.onclick = () => {
    $("#ep-task").value = b.dataset.task;
    $$(".ep-task-b").forEach((x) => x.classList.toggle("on", x === b));
    fillSites();
    $("#ep-site").dispatchEvent(new Event("change"));
  });
  $("#ep-sites").addEventListener("click", (e) => {
    const b = e.target.closest(".ep-site-b");
    if (!b) return;
    $("#ep-site").value = b.dataset.site;
    $("#ep-site").dispatchEvent(new Event("change"));
  });
  $("#ep-site").onchange = showKind;
  fillSites();
  $("#ep-folder").onchange = () => {
    const isNew = $("#ep-folder").value === "__new";
    $("#ep-folder-new").hidden = !isNew;
    $("#ep-folder-new").required = isNew;
    if (isNew) $("#ep-folder-new").focus();
  };
  const cropArea = $("#modal-body .crop-versions");
  wireBrandPanel($("#modal-body .brand-panel"), $(".crop-ed[data-main]", cropArea), st.brand, null);
  wireCropVersions(cropArea, (x) => $("#ep-crop-sum").textContent = cropsSummary(x.crop, x.crops));
  $("#ep-site").addEventListener("change", () => {   // the watermark areas of the chosen site; a new project's crop starts by cutting them away
    fillMarks(cropArea, $("#ep-site").value);
    if (!p) $(".crop-ed[data-main] .crop-site", cropArea)?.click();
  });
  fillMarks(cropArea, $("#ep-site").value);
  const fmtNow = () => $("#modal-body [name=format]")?.value || "vertical";   // the pop-up may have been replaced by then
  $("#modal-body [name=format]").addEventListener("change", () => cropArea.setSource(fmtNow()));   // the frame and the main crop follow the shape
  $("#ep-crop-sec").addEventListener("toggle", (e) => { if (e.target.open) cropArea.setSource(fmtNow()); });   // laid out only once opened
  // a required field in a closed section: open it so the browser can point at it
  $$("#modal-body input, #modal-body select, #modal-body textarea").forEach((x) => x.addEventListener("invalid", () => { const d = x.closest("details"); if (d) d.open = true; }));
  onFiles($("#pic-file"), ([f]) => {
    if (!f) return;
    pic.file = f; pic.remove = false;
    const url = URL.createObjectURL(f);
    $("#pic-preview").innerHTML = /\.(heic|heif)$/i.test(f.name) ? avatar({ ...st, name: st.name || "?" }, 56) : `<img class="avatar" src="${url}" alt="" style="width:56px;height:56px">`;
    $("#pic-note").textContent = f.name + " (saved when you press Save)";
  });
  $("#pic-remove")?.addEventListener("click", () => {
    pic.file = null; pic.remove = true;
    $("#pic-preview").innerHTML = avatar({ ...st, picture: "" }, 56);
    $("#pic-note").textContent = "Removed when you press Save";
  });
  $("#project-del")?.addEventListener("click", async () => {
    if (!confirm(`Delete project "${p.name}"? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) return;
    await call("DELETE", `projects/${p.id}`).then(() => { $("#modal").close(); go(""); }).catch(() => {});
  });
}

function openSettings() {
  const c = S.config;
  modal(`
    <h2>Storage</h2>
    <div class="muted">Where Pixel Studios keeps your work, and where it picks up downloaded videos.</div>
    <label>Your data folder (everything you make is kept only here)</label>
    <div class="row"><code class="grow" style="font-size:var(--size-small)">${esc(c.user_data)}</code><button type="button" class="ghost small" id="open-ud">Open</button></div>
    <label>Where to download your videos</label>
    <div class="row"><code class="grow" style="font-size:var(--size-small)">${esc(c.inbox)}</code><button type="button" class="ghost small" id="copy-inbox">Copy path</button></div>
    <div class="muted" style="font-size:var(--size-small)">Set your browser to save downloads here (or to ask each time, and pick this folder). The studio files each video into <code>downloads/&lt;site&gt;/&lt;video&gt;/</code>.</div>
    <label>Other folders to pick up downloads from (optional, one per line)</label>
    <textarea name="watch_folders" rows="2" placeholder="e.g. ~/Downloads">${esc((c.watch_folders || []).join("\n"))}</textarea>
    <label class="check"><input type="checkbox" name="accept_unknown_source" ${c.accept_unknown_source ? "checked" : ""}>
      Take videos whose source my Mac didn't record (given to the oldest waiting clip)</label>
    <div class="muted" style="font-size:var(--size-small);margin-top:14px">${pubThere() ? "Instagram and YouTube are connected in <b>Dashboards</b>." : NO_PUBLISH}</div>
    ${pubThere() ? PLATFORMS().filter((pl) => !pubThere(pl)).map((pl) => noPublish(pl)).join("") : ""}
    <div class="row window-buttons">
      <button value="cancel" class="ghost" formnovalidate>Close</button><button value="save">Save</button>
    </div>`, async (fd) => {
    const b = Object.fromEntries(fd);
    b.watch_folders = String(b.watch_folders || "").split("\n").map((x) => x.trim()).filter(Boolean);
    b.accept_unknown_source = fd.get("accept_unknown_source") === "on";
    await call("POST", "settings", b);
    toast("Saved");
  });
  $("#open-ud").onclick = () => call("POST", "reveal-data");
  $("#copy-inbox").onclick = () => copyToast(c.inbox, "Path copied");
}

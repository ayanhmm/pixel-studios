// (2026-12-25, owner) each tab of a project has its own address: /<project>/videos, /description, /default-settings, /branding, /components, /prompts
const PJ_SLUGS = { videos: "videos", about: "description", defaults: "default-settings", crop: "branding", images: "components", instructions: "prompts" };
function renderProject(p) {
  const reels = reelsOf(p.id);
  PJ_TAB = Object.keys(PJ_SLUGS).find((k) => PJ_SLUGS[k] === view.reelId) || "videos";
  if (PJ_TAB === "images" && isClipping(p)) PJ_TAB = "videos";
  const site = siteOf(p.site);
  const fmt = p.format === "landscape" ? "landscape" : "vertical";
  // (2026-12-18, owner) the project's tabs are the page's first row, pinned under the top bar like the Connections pages' (one
  // menu, not a heading card above a row of tabs); its name goes up into the top bar, and its picture, topic, Export and
  // Edit project are in the Description tab. ＋ New video stays (it becomes the page's Create button, beside the search).
  $("#main").innerHTML = `
    ${tabBar([["videos", `Videos <span class="muted">${reels.length}</span>`], ["about", "Description"], ["defaults", "Default settings"], ["crop", "Branding"], ...(isClipping(p) ? [] : [["images", "Components"]]),
      ["instructions", `Prompts <span class="muted">${(S.instructions || []).filter((x) => x.project === p.id).length}</span>`]], PJ_TAB, { attr: "pj-tab", cls: "pj-tabs sub-nav", label: "The project" })}
    <div class="proj-head pj-title"><div class="row" style="gap:8px"><h2>${esc(p.name)}</h2>
      <button class="icon-only" id="new-video" data-tip="New video" aria-label="New video">＋</button></div></div>
    <div class="card nofold pj-pane" id="proj-about" data-pj="about" ${PJ_TAB === "about" ? "" : "hidden"}>
      <div class="row between pj-about-head">
        <div class="row" style="gap:14px"><span id="proj-avatar" style="cursor:pointer" title="Change the project's picture">${avatar(p, 52)}</span>
          <div><b class="pj-name">${esc(p.name)}</b><div class="muted">${esc(p.topic)}</div></div></div>
        <div class="row"><button class="ghost small" id="export-project" data-tip="Export as one file: this project with its videos, pictures, voices and settings, to back up or move to another Mac (bring it back with ⚙ ▾ → Export &amp; import → Import). Sign-ins never go in.">⬇ Export as one file</button>
          <button class="ghost small" id="edit-project">Edit project</button></div>
      </div>
      <div class="project-desc ${p.description ? "" : "muted"}">${p.description ? linkify(p.description) : "No description yet. Add one with <b>Edit project</b>."}</div>
      <dl class="pj-facts">
        <dt>Made by</dt><dd>${site?.local ? `On this Mac, by <a href="/sites">${esc(site.name)}</a>` : site ? `<a href="${safeHref(site.url)}" target="_blank" rel="noopener">${esc(site.name)} ↗</a>${site.plan || site.note ? `<div class="muted pj-note">${esc(site.plan || "")}${site.plan && site.note ? ": " : ""}${esc(site.note || "")}</div>` : ""}` : `<span class="err">Site “${esc(p.site)}” is missing</span>`}</dd>
        <dt>Shape</dt><dd>${esc(FORMATS[fmt])} <span class="muted">${fmt === "vertical" ? "· Instagram Reels, and YouTube Shorts (up to 3 min) or videos" : "· normal YouTube videos"}</span></dd>
        <dt>Publishes to</dt><dd>${publishesTo(p)}</dd>
        ${isClipping(p) ? `<dt>Long videos from</dt><dd>${p.source_url ? `<a href="${safeHref(p.source_url)}" target="_blank" rel="noopener">${esc(p.source_url)} ↗</a>` : `<span class="muted">not set (Edit project)</span>`}</dd>
        <dt>Credit · length</dt><dd>${esc(p.credit || "no credit line")} · about ${esc(p.clip_length || 30)} s</dd>`
          : `<dt>Every prompt</dt><dd><span class="pj-prompt"><b>${esc(p.prompt_prefix)}</b>, <i>your idea</i>, <b>${esc(p.prompt_suffix)}</b></span></dd>`}
      </dl>
    </div>
    <div class="card nofold pj-pane" id="proj-ui" data-pj="instructions" ${PJ_TAB === "instructions" ? "" : "hidden"}>${projectInstructions(p)}</div>
    <div class="card nofold pj-pane" id="proj-crop" data-pj="crop" ${PJ_TAB === "crop" ? "" : "hidden"}>
      <div class="row between"><h3>Branding</h3><span class="muted crop-sum" style="font-size:var(--size-small)">${esc(cropsSummary(p.crop, p.crops))}</span></div>
      <details class="pd-sec" id="pj-br-look" open><summary>Crops &amp; trims<span class="ep-hint">${esc(cropsSummary(p.crop, p.crops))} · ${esc(timesText(projectTimes(p)))}</span></summary>
        ${cropVersions(p.crop, p.crops || [], fmt, p.id)}
        <section class="lk-card pj-cuts"><h4>✂ Trims: parts cut out of every new clip</h4>
          <div class="row" style="gap:6px"><span class="muted" style="font-size:var(--size-small)">Parts of each clip with a mark on the whole picture, cut out when its video arrives: an intro, an end card, a flash in the middle. They start as ${esc(siteOf(p.site)?.name || "the site")}'s timed marks in Connections (↺ goes back to them).</span>
            <button type="button" class="ghost small icon-only pd-trim-site" data-tip="Back to ${esc(siteOf(p.site)?.name || "the site")}'s timed marks from Connections" aria-label="Use the site's marks">↺</button></div>
          ${timesEditor(projectTimes(p), "pd-times")}</section>
        <div class="row" style="margin-top:12px"><button type="button" id="crop-save" data-save disabled>Save crops &amp; trims</button>
          <span class="muted" style="font-size:var(--size-small)">Clips are kept as downloaded and cropped when a video is built, so a saved change applies at the next <b>Build</b>.</span></div></details>
      <details class="pd-sec" id="pj-br-wm"><summary>Watermarks<span class="ep-hint">${esc(brandSummary(p.brand))}</span></summary>
        <div class="lk-cards">
          <section class="lk-card lk-wm"><h4>💧 Watermarks</h4>${brandPanel(p.brand)}</section>
          ${installed("watermarks") ? `<section class="lk-card lk-mk" id="pj-wmmaker"><h4>✏️ Watermark maker</h4><div class="lk-maker-host"></div></section>` : ""}</div>
        <div class="row" style="margin-top:12px"><button type="button" id="crop-save2" data-save disabled>Save watermarks</button>
          <span class="muted" style="font-size:var(--size-small)">Applies at the next <b>Build</b>.</span></div></details>
      <details class="pd-sec" id="pj-br-thumbs"><summary>Thumbnails</summary>${thumbsBox(p)}</details>
    </div>
    ${defaultsCard(p).replace('<div class="card" id="proj-defaults">', `<div class="card nofold pj-pane" id="proj-defaults" data-pj="defaults" ${PJ_TAB === "defaults" ? "" : "hidden"}>`)}
    ${isClipping(p) ? "" : `<div class="card nofold pj-pane" id="proj-media" data-pj="images" ${PJ_TAB === "images" ? "" : "hidden"}><details class="pd-sec" id="pj-imgs"><summary>Images</summary><div id="proj-story"><div class="row between"><h3>Images: characters, places &amp; things for every video</h3><span class="muted" style="font-size:var(--size-small)">${(p.images || []).length || "none yet"}</span></div>
      <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="ghost small pj-from-img" data-tip="Add one of your images (Catalog → Images) to this project: every video's scenes can then use it">＋ From your images</button>
        <span class="muted" style="font-size:var(--size-small)">Every video in this project can use these, next to its own (its Components → Images).</span></div>
      ${cardsPanel("images", p.images || [], { project: true })}</div></details>
      <details class="pd-sec" id="pj-vids"><summary>Videos</summary>${cardsPanel("videos", Cards_videos(p), { project: true, id: "proj-vcards" })}</details>
      <details class="pd-sec" id="pj-auds"><summary>Audio</summary>${projectAudios(p)}</details>
      ${compElements(p, "projects")}</div>`}
    <div class="card nofold pj-pane" data-pj="videos" ${PJ_TAB === "videos" ? "" : "hidden"}>
      <div class="row between"><h3>Videos in this project</h3><span class="muted" style="font-size:var(--size-small)">${reels.length}</span></div>
      ${reels.length ? (() => {
        const c = cardControls("proj" + p.id, PROJ_SORTS, FILTERS, reels, (r) => r.title + " " + (r.script || "").slice(0, 400), "", { filterLabel: "Status" });
        const key = "proj" + p.id, pg = pageOf(key, c.list), bar = pageBar(key, pg, c.list.length);
        projCtl = c;
        return c.html + `<div class="tp-layout"><div class="tp-list" data-pg-anchor="${esc(key)}">${pg.items.length ? `${bar}<div class="card-grid vcard-grid" data-ct-page="generations">${pg.items.map((r) => videoCard(r)).join("")}</div>${bar}` : emptyBox()}</div>${videoPlayer()}</div>`;
      })() : `<div class="empty">No videos yet: press <b>Create</b> at the top to make one.</div>`}
    </div>`;
  wireTabBar($(".pj-tabs"), "pj-tab", (k) => {   // shown at once: nothing is drawn again, so changes not saved stay
    PJ_TAB = k;
    const to = `/${encodeURIComponent(p.id)}/${PJ_SLUGS[k]}`;
    if (location.pathname !== to) { history.pushState(null, "", to); view = parseHash(); }
    $$(`.pj-pane[data-pj="${PJ_TAB}"] .crop-ed`).forEach((ed) => ed.refit?.());   // a crop box drawn while hidden is sized now
  }, { panes: [".pj-pane", "data-pj"], panesIn: document });
  wireProjectInstructions(p);
  wireProjectAudios(p);
  wireCompElements(p, "projects");
  projCtl?.wire(() => { delete PG["proj" + p.id]; render(); }); projCtl = null;   // a new filter, search or order starts at page 1
  wirePageBars($("#main"), () => render());
  wireVideoPlayer($("#main"));
  wireDefaults(p);
  wireThumbsBox(p);   // (2026-12-21) Branding → Thumbnails
  wireCards("images", $("#proj-story"), `projects/${p.id}/images`, p.images || [], `the project “${p.name}”`);
  wireCards("videos", $("#proj-vcards"), `projects/${p.id}/videos`, Cards_videos(p), `the project “${p.name}”`);
  $(".pj-from-img")?.addEventListener("click", () => addFromImages(`projects/${p.id}/images`, `the project “${p.name}”`));
  const mkHost = $("#pj-wmmaker .lk-maker-host");   // (2026-12-25, owner) the same watermark maker as the Clips editor's
  if (mkHost && typeof renderMarkPage === "function") renderMarkPage("new", mkHost);
  const cropBox = $("#proj-crop .crop-versions"), projPanel = $("#proj-crop .brand-panel"), saves = ["#crop-save", "#crop-save2"].map((x) => $(x));
  const projLook = () => ({ ...collectCrops(cropBox), times: readTimes($(".pd-times", $("#proj-crop"))), ...brandField(projPanel.value?.()) });
  const cropStart = JSON.stringify({ ...collectCrops(cropBox), times: projectTimes(p), ...brandField(p.brand) });
  const changed = () => { const off = JSON.stringify(projLook()) === cropStart; saves.forEach((b) => { b.disabled = off; }); };
  wireBrandPanel(projPanel, $(".crop-ed[data-main]", cropBox), p.brand, null, changed);
  wireCropVersions(cropBox, (x) => { changed(); $("#proj-crop .crop-sum").textContent = cropsSummary(x.crop, x.crops); });
  wireTimes($(".pd-times", $("#proj-crop")), changed);   // (2026-12-25, owner) the cuts moved here from Default settings
  $(".pd-trim-site", $("#proj-crop")).onclick = () => { const box = $(".pd-times", $("#proj-crop")); $$(".t-row", box).forEach((x) => x.remove()); (siteOf(p.site)?.times || []).forEach((t) => $(".t-add", box).insertAdjacentHTML("beforebegin", timeRow(t))); changed(); };
  const saveLook = async () => {
    saves.forEach((b) => { b.disabled = true; });   // saved: a redraw may come now
    const saved = await editStep(`Changed the crops, trims & watermark of “${p.name}”`, "projects", { id: p.id, ...projLook() },
      { id: p.id, crop: p.crop || {}, crops: p.crops || [], times: projectTimes(p), ...brandField(p.brand) }, pagePath(), false).catch(() => null);
    if (saved) toast(reelsOf(p.id).some((r) => r.final_file) ? "Saved. Rebuild a video to use it there." : "Saved. Videos use it when they're built.");
  };
  saves.forEach((b) => { b.onclick = saveLook; });
  $("#edit-project").onclick = $("#proj-avatar").onclick = () => editProject(p);
  $("#export-project").onclick = (e) => exportOneFile({ projects: [p.id] }, p.name, e.currentTarget);
  publishing()?.wireProject();
  $("#new-video").onclick = () => newVideoDialog(p);
}
const PROJ_SORTS = Object.fromEntries(Object.entries(SORTS).filter(([k]) => k !== "project"));
let projCtl = null;
// ＋ New video (the project page's Create button): a pop-up with its title, script and clip ideas.
function newVideoDialog(p) {
  const site = siteOf(p.site);
  modal(`<h2>New video in “${esc(p.name)}”</h2>
    ${importNav("nv-import", "A whole video from JSON: its setup, images, music and every scene (made by an AI agent, exported from another video, or written by hand)", `data-pid="${esc(p.id)}" `)}
    <label>Title / idea</label><input name="title" required placeholder="e.g. Snow leopard hunting at dawn">
    <label>Script (optional): voiceover, on-screen text, notes</label>
    <textarea name="script" rows="4" placeholder="Hook: Did you know snow leopards can't roar?&#10;…"></textarea>
    ${isClipping(p) ? `
    <label>Long video to clip (link)</label><input name="source_url" type="url" placeholder="${esc(p.source_url || "https://…")}">
    <label>Credit line</label><input name="credit" value="${esc(p.credit || "")}">
    <label>Moments to cut, one per line (each becomes one clip on ${esc(site?.name || "the site")})</label>
    <textarea name="prompts" rows="4" placeholder="about 12:30–13:05: the booster lands&#10;timestamp: find it — the crowd cheering"></textarea>`
    : `<label>Clip ideas, one per line (each becomes one ${esc(site?.name || "site")} generation)</label>
    <textarea name="prompts" rows="4" placeholder="snow leopard stalking across a ridge&#10;close-up of its eyes&#10;leap towards camera"></textarea>`}
    <div class="row window-buttons">
      <button value="cancel" class="ghost" formnovalidate>Cancel</button>
      <button value="script" class="ghost" data-tip="Keeps the title, script and clip ideas without starting any videos">Save script for later</button>
      <button value="making">Create &amp; start making clips</button></div>`, async (fd) => {
    const stage = $("#modal-body").dataset.submitter === "script" ? "script" : "making";
    const prompts = String(fd.get("prompts") || "").split("\n").map((x) => x.trim()).filter(Boolean);
    const extra = isClipping(p) ? { source_url: String(fd.get("source_url") || "").trim(), credit: String(fd.get("credit") || "").trim() } : {};
    const body = { project_id: p.id, title: String(fd.get("title") || ""), script: String(fd.get("script") || ""), prompts, stage, ...extra };
    let rid = "";
    const r = await act(`Made the video “${short(body.title)}”`, async () => { const d = await call("POST", "reels", body); rid = d.id; return d; },
      async () => {   // only while nothing was downloaded for it: deleting a video deletes its downloads
        const full = await fetch(`/api/reels/${encodeURIComponent(rid)}`).then((x) => x.json());
        if ((full.clips || []).some((c) => c.original)) throw new Error("it already has downloaded clips; delete it on its page if you mean to");
        await call("DELETE", `reels/${rid}`);
      }, "/" + p.id).catch(() => null);
    if (!r) return false;
    if (stage === "script") toast("Script saved");
    $("#modal").close();
    go(p.id, r.id);
  });
}

// A copy to keep or share without posting: saved in user-data/work/exports/ under a readable name and shown in Finder.
// Its speed (2026-12-01): the ⬇'s speed menu beside it (1× = as built); a faster copy is named "… (1.5x).mp4".
// (2026-12-01) A speed picker: a button showing the speed; pressed, a few presets and a slider for any speed 0.25–3×.
// "export": how fast an exported copy plays (every export picker on the page follows the last one picked); "preview":
// how fast the clip editor's player plays (its voice follows), kept on this Mac.
const SPEED_PRESETS = [0.5, 0.75, 1, 1.25, 1.5, 2, 3];
let exportSpeed = 1, previewSpeed = Number(store.get("ps-preview-speed")) || 1;
const fmtSpeed = (v) => `${+Number(v).toFixed(2)}×`;
const SPEED_TIP = { export: "How fast the exported copy plays (its sound too, at the same pitch): click for presets and a slider. The video itself stays as built.", preview: "How fast the player plays here (its voice too): click for presets and a slider. Only the preview: the video isn't changed." };
function speedPick(kind, cls = "") {
  const v = kind === "export" ? exportSpeed : previewSpeed;
  return `<span class="spd ${cls}" data-spd="${kind}"><button type="button" class="ghost small spd-btn" aria-haspopup="true" aria-expanded="false" data-tip="${esc(SPEED_TIP[kind])}" aria-label="${kind === "export" ? "Export speed" : "Preview speed"}">${kind === "preview" ? "▶ " : ""}${fmtSpeed(v)} ▾</button>
    <input type="hidden" class="${kind === "export" ? "ex-speed" : "pv-speed"}" value="${v}">
    <div class="spd-pop" hidden><div class="row" style="gap:4px;flex-wrap:wrap">${SPEED_PRESETS.map((p) => `<button type="button" class="tog small spd-pre" data-v="${p}" aria-pressed="${Math.abs(p - v) < 1e-9}">${fmtSpeed(p)}</button>`).join("")}</div>
      <div class="row" style="gap:8px;margin-top:8px;align-items:center"><span class="muted" style="font-size:var(--size-tiny)">0.25×</span><input type="range" class="spd-r" min="0.25" max="3" step="0.05" value="${v}" aria-label="Any speed"><span class="muted" style="font-size:var(--size-tiny)">3×</span><b class="spd-v">${fmtSpeed(v)}</b></div></div></span>`;
}
const exportSpeedSel = (cls = "") => speedPick("export", cls);
// every picker of a kind shows the speed picked; the preview's goes onto the editor's videos (their voices follow)
function setSpeed(kind, v) {
  v = Math.max(0.25, Math.min(3, Math.round(Number(v) * 100) / 100));
  if (kind === "export") exportSpeed = v; else { previewSpeed = v; store.set("ps-preview-speed", String(v)); $$(".reel-ed video").forEach((x) => { x.playbackRate = v; }); }
  $$(`.spd[data-spd="${kind}"]`).forEach((p) => {
    $(".spd-btn", p).textContent = `${kind === "preview" ? "▶ " : ""}${fmtSpeed(v)} ▾`; $("input[type=hidden]", p).value = v;
    const r = $(".spd-r", p); if (r && document.activeElement !== r) r.value = v; $(".spd-v", p).textContent = fmtSpeed(v);
    $$(".spd-pre", p).forEach((b) => b.setAttribute("aria-pressed", String(Math.abs(Number(b.dataset.v) - v) < 1e-9)));
  });
}
document.addEventListener("click", (e) => {
  const btn = e.target.closest?.(".spd-btn"), pre = e.target.closest?.(".spd-pre"), inPop = e.target.closest?.(".spd-pop");
  if (pre) { setSpeed(pre.closest(".spd").dataset.spd, Number(pre.dataset.v)); return; }
  if (btn) { const pop = btn.parentElement.querySelector(".spd-pop"), open = pop.hidden; $$(".spd-pop").forEach((x) => { x.hidden = true; }); $$(".spd-btn").forEach((x) => x.setAttribute("aria-expanded", "false")); pop.hidden = !open; btn.setAttribute("aria-expanded", String(open));
    if (open) {   // placed on the window beside its button (a panel around it may clip it), below or, with no room, above
      const b = btn.getBoundingClientRect(), w = pop.offsetWidth, h = pop.offsetHeight;
      pop.style.left = `${Math.max(8, Math.min(innerWidth - w - 8, b.right - w))}px`;
      pop.style.top = `${b.bottom + 4 + h > innerHeight - 8 ? Math.max(8, b.top - 4 - h) : b.bottom + 4}px`;
    }
    return; }
  if (!inPop) $$(".spd-pop").forEach((x) => { x.hidden = true; });
});
document.addEventListener("input", (e) => { const r = e.target.closest?.(".spd-r"); if (r) setSpeed(r.closest(".spd").dataset.spd, Number(r.value)); });
document.addEventListener("keydown", (e) => { if (e.key === "Escape") $$(".spd-pop").forEach((x) => { x.hidden = true; }); });
document.addEventListener("scroll", () => $$(".spd-pop").forEach((x) => { x.hidden = true; }), true);   // (it's placed on the window)
document.addEventListener("play", (e) => { if (e.target.matches?.(".reel-ed video") && e.target.playbackRate !== previewSpeed) e.target.playbackRate = previewSpeed; }, true);   // a player drawn again keeps the preview speed
async function exportCopy(r, what, btn) {
  const label = btn?.textContent, sel = btn?.parentElement?.querySelector(".ex-speed"), speed = Number(sel?.value || 1);
  if (btn) { btn.disabled = true; btn.textContent = speed === 1 ? "Exporting…" : `Exporting at ${speed}×…`; }
  const d = await call("POST", `reels/${r.id}/export`, { what, speed }).catch(() => null);
  if (btn?.isConnected) { btn.disabled = false; btn.textContent = label; }
  if (!d) return;
  if (!d.warning) return toast(`Saved a copy: ${d.name} (in user-data/work/exports/)`);
  modal(`<h2>⚠ Saved without a watermark</h2><div class="err">${esc(d.warning)}</div>
    <div class="muted" style="font-size:var(--size-note);margin-top:8px">The copy is ${esc(d.name)} (in user-data/work/exports/).</div>
    <div class="row window-buttons"><button value="cancel" formnovalidate>OK</button></div>`, () => {}, { nodirty: true });
}


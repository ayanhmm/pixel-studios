// ---- Captions: send the finished video to a caption site, and post the captioned version it gives back.
// (2026-12-25, owner) a choice drawn as cards, as the voices are, not a drop-down: the select stays (hidden) and keeps the value, so what
// reads or listens to it is unchanged; a card sets it and sends its change. The text before " · " is the card's name, the rest its small line.
function selectAsCards(sel) {
  if (!sel || sel.dataset.cards) return;
  sel.dataset.cards = "1"; sel.hidden = true;
  const box = document.createElement("div");
  box.className = "opt-cards"; box.setAttribute("role", "radiogroup");
  const draw = () => { box.innerHTML = [...sel.options].map((o, i) => { const [t, ...rest] = o.textContent.split(" · ");
    return `<button type="button" role="radio" class="opt-card ${i === sel.selectedIndex ? "on" : ""}" aria-checked="${i === sel.selectedIndex}" data-i="${i}" ${sel.disabled ? "disabled" : ""}><b>${esc(t.trim())}</b>${rest.length ? `<span class="muted">${esc(rest.join(" · "))}</span>` : ""}</button>`; }).join(""); };
  draw();
  box.addEventListener("click", (e) => { const b = e.target.closest(".opt-card"); if (!b || b.disabled) return; sel.selectedIndex = Number(b.dataset.i); draw(); sel.dispatchEvent(new Event("input", { bubbles: true })); sel.dispatchEvent(new Event("change", { bubbles: true })); });
  (sel.closest("label") || sel).after(box);
}
function captionSection(r) {
  const proj = reelProject(r), projOff = proj?.caption_site === "none", own = r.captions || "";
  const choice = `<div class="row" style="gap:8px;margin-top:4px"><label class="b-range">Captions <select id="cap-mode">
      <option value="" ${own ? "" : "selected"}>Same as the project (${projOff ? "no captions" : "caption it on a site"})</option>
      <option value="none" ${own === "none" ? "selected" : ""}>No captions</option>
      <option value="site" ${own === "site" ? "selected" : ""}>Caption it on a site</option></select></label>
      ${help("No captions: the plain video is posted, even if a captioned version was made. The project's default is in its page → Default settings → Captions.")}</div>`;
  if (r.captions_off) return `<details class="join-ed" id="cap-ed"><summary>Captions<span class="ep-hint">no captions</span></summary><div class="snd-body">${choice}
    <div class="muted" style="font-size:var(--size-small)">The plain video is posted.</div></div></details>`;
  if (!r.final) return `<details class="join-ed" id="cap-ed"><summary>Captions<span class="ep-hint">build first</span></summary><div class="snd-body">${choice}
    <div class="muted" style="font-size:var(--size-small)">Build the video first: the caption site needs the finished video.</div></div></details>`;
  const c = r.captioned || {}, sites = pageSites("captions"), site = siteOf(c.site);
  const status = c.status === "ready" ? (c.stale ? "out of date: the Final video changed" : c.use ? "captioned version is posted" : "captioned version not used")
    : c.status === "waiting" ? `waiting for it from ${esc(site?.name || "the site")}` : "none";
  return `<details class="join-ed" id="cap-ed"><summary>Captions<span class="ep-hint">${status}</span></summary>
    <div class="snd-body">${choice}
      ${c.status === "ready" ? `<div class="row" style="align-items:flex-start;gap:12px">${videoBox(`/user-data/${c.file}?m=${c.made}`, r.final_format === "landscape" ? "width:240px;aspect-ratio:16/9" : "width:130px;aspect-ratio:9/16", true)}
        <div style="display:grid;gap:6px"><div class="muted" style="font-size:var(--size-small)">From ${esc(site?.name || "a caption site")} · ${secs(c.duration)} s</div>
          ${c.stale ? `<div class="err">The Final video changed after this was made (rebuilt, or switched between the compiled and the edited one), so it's not posted. Caption the new one, or switch back to the one it was made from.</div>` : ""}
          <label class="check" style="margin:0"><input type="checkbox" role="switch" id="cap-use" ${c.use ? "checked" : ""} ${c.stale ? "disabled" : ""}> Post the captioned version (instead of the plain one)</label>
          <span><button type="button" class="ghost small" id="cap-del">Remove it</button></span></div></div>` : ""}
      ${sites.length ? `<div class="row" style="gap:8px"><select id="cap-site">${byPlace(sites, (x) => `<option value="${esc(x.id)}" ${x.id === (c.site || reelProject(r)?.caption_site) ? "selected" : ""}>${esc(x.name)} · ${esc(x.plan || "")}</option>`)}</select>
        <button type="button" class="small" id="cap-go" data-tip="Saves a copy of the finished video (shown in Finder), opens the site, and waits for the captioned video in your downloads">Export &amp; open the site</button>
        ${help("Export & open saves a copy of the finished video (shown in Finder) and opens the site. Upload the copy there, add captions, and download the result: it's picked up by itself. The captioned version is then the one posted.")}</div>${c.status === "waiting" ? `<span class="badge waiting">waiting for it</span>` : ""}`
        : `<div class="muted" style="font-size:var(--size-small)">Add caption sites in <a href="/cap-sites">Connections → Captions</a>.</div>`}
      <label class="small" style="margin:0;cursor:pointer;color:var(--accent)">or add the captioned file yourself…<input type="file" id="cap-file" accept="video/*" hidden></label>
    </div></details>`;
}
function wireCaptions(r) {
  if (!$("#cap-ed")) return;
  selectAsCards($("#cap-mode")); selectAsCards($("#cap-site"));
  $("#cap-mode")?.addEventListener("change", (e) => editStep(`Set the captions of “${short(r.title)}” to ${e.target.value === "none" ? "none" : e.target.value === "site" ? "a caption site" : "the project's choice"}`,
    `reels/${r.id}`, { captions: e.target.value || null }, { captions: r.captions || null }, pagePath(), false).catch(() => {}));
  $("#cap-go")?.addEventListener("click", async (e) => {
    const site = siteOf($("#cap-site").value);
    e.target.disabled = true;
    const tab = tabNow("pixelstudios-" + site.id);   // (code review 2026-12-08 #46) opened at the click: one opened after the export is a blocked pop-up
    const exp = await call("POST", `reels/${r.id}/export`, { what: "final" }).catch(() => null);
    e.target.disabled = false;
    if (!exp) { tab.close(); return; }
    openSite(site, tab);
    await call("POST", `reels/${r.id}/captions`, { site: site.id }).catch(() => {});
    toast(`Saved ${exp.name} (shown in Finder). Upload it to ${site.name}; the captioned download is picked up by itself.`);
  });
  $("#cap-use")?.addEventListener("change", (e) => editStep(`${e.target.checked ? "Posting" : "Not posting"} the captioned version of “${short(r.title)}”`, `reels/${r.id}/captions`,
    { use: e.target.checked }, { use: !e.target.checked }, pagePath(), false).catch(() => {}));
  $("#cap-del")?.addEventListener("click", () => confirm("Remove the captioned version? Its file is deleted.") && call("DELETE", `reels/${r.id}/captions`).catch(() => {}));
  onFiles($("#cap-file"), ([f]) => f && upload(`reels/${r.id}/captions/upload`, f).then(() => toast("Captioned version added")).catch(() => {}));
}

// YouTube thumbnail: a frame of the finished video, a picture of yours, or the project's template with the title written on it.
// Preparing one needs no add-on; what YouTube does with it is the publishing add-on's (its thumb texts).
const TH_WAY = {};   // video id → where its thumbnail comes from, shown (not saved)
// (2026-12-24, owner) the thumbnail is made one way at a time: tabs for a frame of the video, the cover maker (drawn right here), your images, an image site, an upload
function thumbWays(p) {
  return [["frame", "🎞", "A frame of the video"], ["cover", "🎨", "Cover maker"], ["images", "🖼", "Your images"], ["site", "🌐", "An image site"], ["upload", "⬆", "Upload a picture"], ...(p?.yt_thumb?.image ? [["tpl", "📐", "Project template"]] : [])];
}
function thumbSection(r, p) {
  const t = r.thumb, tpl = p?.yt_thumb?.image, yt = platformPage("youtube"), cm = installed("cover-maker"), ways = cm ? [] : thumbWays(p).filter(([k]) => k !== "cover"), way = ways.some(([k]) => k === TH_WAY[r.id]) ? TH_WAY[r.id] : "frame";
  const pane = (k, html) => `<div class="th-pane" data-thpane="${k}" ${k === way ? "" : "hidden"}>${html}</div>`;
  return `<details class="thumb-ed" id="thumb-ed"><summary>Thumbnail<span class="ep-hint">${t ? { frame: "a frame of the video", upload: "your picture", project: "the project's template" }[t.kind] || "set" : tpl && p.yt_thumb.auto !== false ? `the project's template${yt ? " (made at upload)" : ""}` : "YouTube picks one"}</span></summary>
    <div class="row" style="align-items:flex-start;gap:14px;margin-top:8px">
      ${t ? `<img class="thumb-pre" src="/user-data/${esc(t.file)}?m=${esc(t.made || "")}" alt="The thumbnail">` : `<div class="thumb-pre empty">No thumbnail chosen</div>`}
      <div class="grow" style="display:grid;gap:6px;align-content:start">
        <b style="font-size:var(--size-note)">The thumbnail</b>
        <div class="row" style="gap:8px;flex-wrap:wrap">${t ? `<button type="button" class="ghost small" id="th-keep" data-tip="Save this thumbnail in Catalog → Images, to use again later">Keep in Images</button><button type="button" class="ghost small" id="th-del">Remove</button>` : `<span class="muted" style="font-size:var(--size-small)">${cm ? "Make one below, with the cover maker." : "Make one below, one way at a time."}</span>`}${help(yt ? yt.thumbHelp : "Load the video above to see the frame while you slide.")}</div>
        ${pubThere("youtube") ? "" : noPublish()}
        ${!t && reelProject(r)?.thumb_mode === "pool" && r.thumb_pick ? `<div class="muted" style="font-size:var(--size-small)">From the project: <b>${esc(imageOf(r.thumb_pick)?.name || "a picture")}</b> (given in turn) is used at upload, unless you choose another here.</div>` : ""}
      </div></div>
    ${cm ? `<h3 class="re-h th-cm-h" style="margin:14px 0 4px">🎨 Cover maker</h3><div id="th-covers" class="th-covers"></div><div class="th-cover-host" data-cover-host></div>${tpl ? `<div class="row" style="gap:8px;margin-top:8px"><button type="button" class="ghost small" id="th-tpl" data-tip="The project's thumbnail template with this video's title written over it">📐 Use the project's template</button></div>` : ""}` : `<div class="sub-tabs th-ways" role="tablist" aria-label="Where the thumbnail comes from">${ways.map(([k, ic, l]) => `<button type="button" role="tab" class="tog small sub-tab" data-thway="${k}" aria-pressed="${k === way}" aria-selected="${k === way}">${ic} ${esc(l)}</button>`).join("")}</div>
    ${pane("frame", `<div class="row" style="gap:8px"><input type="range" id="th-t" min="0" max="${Number(r.final_duration) || 0}" step="${tstep()}" value="${t?.at ?? 0}" style="flex:1">
        <span class="muted" id="th-tv" style="font-size:var(--size-small)">${secs(t?.at ?? 0)} s</span><button type="button" class="small" id="th-frame">Use this frame</button></div>
      <div class="muted" style="font-size:var(--size-small);margin-top:4px">Slide to a moment of the finished video (load it above to see it), then use that frame.</div>`)}
    ${pane("images", `<div class="muted" style="font-size:var(--size-small);margin-bottom:6px">A picture from your images (Catalog → Images) becomes the thumbnail.</div>
      <button type="button" class="small" id="th-pick" ${(S.images || []).length ? "" : "disabled data-tip=\"No images in Catalog → Images yet\""}>🖼 Choose from your images…</button>`)}
    ${pane("site", `<div class="muted" style="font-size:var(--size-small);margin-bottom:6px">Make a picture on an image site, save it on your Mac, then upload it here (Upload a picture).</div>
      <a href="/images" class="ghost-btn small">Open the image sites ↗</a>`)}
    ${pane("upload", `<label class="add-drop" style="cursor:pointer">⬆ Choose a picture from your Mac (PNG, JPG, WebP or HEIC)…<input type="file" id="th-file" accept="image/png,image/jpeg,image/webp,image/heic" hidden></label>`)}
    ${tpl ? pane("tpl", `<div class="muted" style="font-size:var(--size-small);margin-bottom:6px">The project's thumbnail template with this video's title written over it.</div><button type="button" class="small" id="th-tpl">Use the project's template</button>`) : ""}`}
  </details>`;
}
// (code review 2026-12-08 #8) setting a video's thumbnail as a step: undo brings back the one it replaced (kept in Recently
// deleted), or removes it when there was none. Shared with the cover maker add-on (2026-12-09).
const thumbStep = (r, label, run) => { let was = null; return act(label, async () => { const d = await run(); was = d?.thumb_was || null; return d; },
  async () => { if (was) await call("POST", "bin/restore", { ids: [was] }).then((d) => { if (d.failed?.length) throw new Error(d.failed[0].error); }); else await call("DELETE", `reels/${r.id}/thumbnail`); }, pagePath()).catch(() => {}); };
function wireThumb(r) {
  const box = $("#thumb-ed");
  if (!box || !$(".thumb-pre", box)) return;   // not built yet: nothing to wire
  const v = () => $(".final video");
  if ($("#th-t")) $("#th-t").oninput = (e) => { $("#th-tv").textContent = secs(e.target.value) + " s"; if (v()) v().currentTime = Number(e.target.value); };
  const step = (label, run) => thumbStep(r, label, run);
  if ($("#th-frame")) $("#th-frame").onclick = () => step(`Set the thumbnail of “${short(r.title)}” to a frame`, () => call("POST", `reels/${r.id}/thumbnail`, { frame: Number($("#th-t").value) }));
  $("#th-tpl")?.addEventListener("click", () => step(`Made the thumbnail of “${short(r.title)}” from the project's template`, () => call("POST", `reels/${r.id}/thumbnail`, { project: true })));
  onFiles($("#th-file"), ([f]) => f && step(`Uploaded a thumbnail for “${short(r.title)}”`, () => upload(`reels/${r.id}/thumbnail/upload`, f)));
  $("#th-del")?.addEventListener("click", () => confirm("Remove this video's thumbnail? Its picture is deleted (make or upload another any time).") && call("DELETE", `reels/${r.id}/thumbnail`).catch(() => {}));
  $("#th-pick")?.addEventListener("click", async () => {
    const id = pickParts(await pickImage({ title: "A thumbnail from your images", kind: "thumbnail" })).id;
    if (id) step(`Set the thumbnail of “${short(r.title)}” from your images`, () => call("POST", `reels/${r.id}/thumbnail`, { image: id }));
  });
  // the ways: a tab shows its pane; the cover maker is drawn in its pane (not a pop-up) when its tab is shown
  const mountCover = () => { const h = $("[data-cover-host]", box); if (h && !h.dataset.on) { h.dataset.on = "1"; addOn("cover-maker")?.open?.(r, 0, h); } };
  const way = (k) => { TH_WAY[r.id] = k; $$("[data-thway]", box).forEach((b) => { const on = b.dataset.thway === k; b.setAttribute("aria-pressed", String(on)); b.setAttribute("aria-selected", String(on)); }); $$(".th-pane", box).forEach((x) => { x.hidden = x.dataset.thpane !== k; }); if (k === "cover") mountCover(); };
  $$("[data-thway]", box).forEach((b) => b.onclick = () => way(b.dataset.thway));
  addOn("cover-maker")?.strip?.(r, $("#th-covers"));   // (2026-12-09) this video's covers, to see and pick (the add-on draws them)
  mountCover();   // with the cover maker installed it is the section itself (no tabs)
  $("#th-keep")?.addEventListener("click", () => call("POST", `reels/${r.id}/thumbnail/keep`).then(() => toast("Kept in Catalog → Images")).catch(() => {}));
}

// Panels you opened (they have an id) stay open when the page is redrawn after a change.
const KEEP_OPEN = new Set();
function keepOpen() {
  $$("#main details[id]").forEach((d) => {
    if (KEEP_OPEN.has(d.id)) d.open = true;
    d.addEventListener("toggle", () => { if (d.open) KEEP_OPEN.add(d.id); else KEEP_OPEN.delete(d.id); });
  });
}

// ---- "?" buttons: the explanations live here instead of on the page. Hover shows it; click keeps it open as a small pop-up.
// A link to a How to use page: "? Instructions".
// (2026-12-17) no "? Instructions" button on the page any more: the "?" in the top bar carries the link (guideFor, below), at the foot of its pop-up
const guideLink = () => "";
// the How to use page that belongs to the page being looked at
function guideFor() {
  const p = view.page;
  if (!p || p === "help" || p.startsWith("help-")) return "";
  if (p === "ideas") return "help-ideas";
  if (p === "inbox") return "help-inbox";
  if (p === "instructions") return "help-agents";
  if (p === "templates" || p === "template") return "help-templates";
  if (typeof CATALOG_TABS !== "undefined" && CATALOG_TABS.some(([k]) => k === p)) return /local/.test(p) ? "help-local" : "help-catalog";
  return "help";
}
// (2026-12-18, owner) more links under "Go to instructions" in a page's "?" pop-up: the pages that belong with this one (Connections ↔ Library,
// AI agents ↔ Auto-pilot). PAGE_LINKS holds functions: (page) => [{ label, href } or { label, run }]. An add-on pushes its own.
const PAGE_LINKS = [
  (pg) => {
    const c = typeof CONN_PAGE !== "undefined" ? CONN_PAGE[pg] : null;
    if (!c) return [];
    const lib = { video: ["videos", "Video library"], audio: ["audios", "Audio library"], image: ["images", "Image library"] }[c.group];
    if (lib) return [{ label: lib[1] + " →", href: "/library/" + lib[0] }];
    if (c.group === "agents" && agentsOn() && typeof ADDON_PAGES !== "undefined" && ADDON_PAGES.autopilot) return [{ label: "Auto-pilot →", href: addr("autopilot") }];
    return [];
  },
  (pg) => {
    if (pg !== "templates" && pg !== "template") return [];
    const t = typeof catTab === "function" ? catTab() : "";
    const g = { audios: "audio", images: "image", videos: "video" }[t];
    const conn = g && Object.keys(CONN_PAGE).find((k) => CONN_PAGE[k].group === g);
    return conn ? [{ label: g[0].toUpperCase() + g.slice(1) + " connections →", href: "/connections/" + CONN_ADDR[conn] }] : [];
  },  (pg) => (pg === "semantic-index" ? [{ label: "Semantic index settings →", run: () => siteSettings({ group: "semantic" }) }] : []),
];
const pageLinks = () => PAGE_LINKS.flatMap((f) => { try { return f(view.page) || []; } catch { return []; } });

// ---- Timed marks: parts of a video with a logo on the whole picture (an intro, an end card, a flash), as
// {from, to, end} in seconds; end = counted back from the end (from 2 to 0 = the last 2 s). Several are allowed.
function timesEditor(list, cls) {
  return `<div class="times-ed ${cls}">${(list || []).map(timeRow).join("")}
    <button type="button" class="ghost small t-add" data-tip="Add a part with a mark">+ Add a time</button></div>`;
}
const timeRow = (t) => `<div class="t-row"><input type="number" class="t-from" min="0" step="${tstep()}" value="${secs(t.from)}"> to <input type="number" class="t-to" min="0" step="${tstep()}" value="${secs(t.to)}"> s
  <select class="t-end"><option value="">from the start</option><option value="1" ${t.end ? "selected" : ""}>before the end</option></select>
  <button type="button" class="mini-btn t-del" aria-label="Remove this time" data-tip="Remove">${ICON.cross}</button></div>`;
function wireTimes(box, onChange) {
  if (!box) return;
  box.addEventListener("click", (e) => {
    if (e.target.closest(".t-add")) { e.target.closest(".t-add").insertAdjacentHTML("beforebegin", timeRow({ from: 0, to: 1, end: false })); onChange(); }
    if (e.target.closest(".t-del")) { e.target.closest(".t-row").remove(); onChange(); }
  });
  box.addEventListener("input", onChange);
  box.addEventListener("change", onChange);
}
const readTimes = (box) => $$(".t-row", box).map((r) => ({ from: Number($(".t-from", r).value) || 0, to: Number($(".t-to", r).value) || 0, end: !!$(".t-end", r).value }));
const timesText = (list) => (list || []).length ? list.map((t) => t.end ? (Number(t.to) ? `${secs(t.from)}–${secs(t.to)} s before the end` : `last ${secs(t.from)} s`) : `${secs(t.from)}–${secs(t.to)} s`).join(", ") : "none";
const projectTimes = (p) => p.times || (p.trim ? [...(p.trim.start ? [{ from: 0, to: p.trim.start, end: false }] : []), ...(p.trim.end ? [{ from: p.trim.end, to: 0, end: true }] : [])] : siteOf(p.site)?.times || []);


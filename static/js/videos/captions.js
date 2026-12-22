// ---- Captions: send the finished video to a caption site, and post the captioned version it gives back.
function captionSection(r) {
  const proj = reelProject(r), projOff = proj?.caption_site === "none", own = r.captions || "";
  const choice = `<div class="row" style="gap:8px;margin-top:4px"><label class="b-range">Captions <select id="cap-mode">
      <option value="" ${own ? "" : "selected"}>Same as the project (${projOff ? "no captions" : "caption it on a site"})</option>
      <option value="none" ${own === "none" ? "selected" : ""}>No captions</option>
      <option value="site" ${own === "site" ? "selected" : ""}>Caption it on a site</option></select></label>
      ${help("No captions: the plain video is posted, even if a captioned version was made. The project's default is in its page → Default settings → Captions.")}</div>`;
  if (r.captions_off) return `<details class="join-ed" id="cap-ed"><summary>Captions<span class="ep-hint">no captions</span></summary><div class="snd-body">${choice}
    <div class="muted" style="font-size:12px">The plain video is posted.</div></div></details>`;
  if (!r.final) return `<details class="join-ed" id="cap-ed"><summary>Captions<span class="ep-hint">build first</span></summary><div class="snd-body">${choice}
    <div class="muted" style="font-size:12px">Build the video first: the caption site needs the finished video.</div></div></details>`;
  const c = r.captioned || {}, sites = pageSites("captions"), site = siteOf(c.site);
  const status = c.status === "ready" ? (c.stale ? "out of date: the Final video changed" : c.use ? "captioned version is posted" : "captioned version not used")
    : c.status === "waiting" ? `waiting for it from ${esc(site?.name || "the site")}` : "none";
  return `<details class="join-ed" id="cap-ed"><summary>Captions<span class="ep-hint">${status}</span></summary>
    <div class="snd-body">${choice}
      ${c.status === "ready" ? `<div class="row" style="align-items:flex-start;gap:12px">${videoBox(`/user-data/${c.file}?m=${c.made}`, r.final_format === "landscape" ? "width:240px;aspect-ratio:16/9" : "width:130px;aspect-ratio:9/16", true)}
        <div style="display:grid;gap:6px"><div class="muted" style="font-size:12px">From ${esc(site?.name || "a caption site")} · ${secs(c.duration)} s</div>
          ${c.stale ? `<div class="err">The Final video changed after this was made (rebuilt, or switched between the compiled and the edited one), so it's not posted. Caption the new one, or switch back to the one it was made from.</div>` : ""}
          <label class="check" style="margin:0"><input type="checkbox" id="cap-use" ${c.use ? "checked" : ""} ${c.stale ? "disabled" : ""}> Post the captioned version (instead of the plain one)</label>
          <span><button type="button" class="ghost small" id="cap-del">Remove it</button></span></div></div>` : ""}
      ${sites.length ? `<div class="row" style="gap:8px"><select id="cap-site">${byPlace(sites, (x) => `<option value="${esc(x.id)}" ${x.id === (c.site || reelProject(r)?.caption_site) ? "selected" : ""}>${esc(x.name)} · ${esc(x.plan || "")}</option>`)}</select>
        <button type="button" class="small" id="cap-go" data-tip="Saves a copy of the finished video (shown in Finder), opens the site, and waits for the captioned video in your downloads">Export &amp; open the site</button>
        ${help("Export & open saves a copy of the finished video (shown in Finder) and opens the site. Upload the copy there, add captions, and download the result: it's picked up by itself. The captioned version is then the one posted.")}</div>${c.status === "waiting" ? `<span class="badge waiting">waiting for it</span>` : ""}`
        : `<div class="muted" style="font-size:12px">Add caption sites in <a href="/cap-sites">Connections → Captions</a>.</div>`}
      <label class="small" style="margin:0;cursor:pointer;color:var(--accent)">or add the captioned file yourself…<input type="file" id="cap-file" accept="video/*" hidden></label>
    </div></details>`;
}
function wireCaptions(r) {
  if (!$("#cap-ed")) return;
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
function thumbSection(r, p) {
  const t = r.thumb, tpl = p?.yt_thumb?.image, yt = platformPage("youtube");
  return `<details class="thumb-ed" id="thumb-ed"><summary>YouTube thumbnail<span class="ep-hint">${t ? { frame: "a frame of the video", upload: "your picture", project: "the project's template" }[t.kind] || "set" : tpl && p.yt_thumb.auto !== false ? `the project's template${yt ? " (made at upload)" : ""}` : "YouTube picks one"}</span></summary>
    <div class="row" style="align-items:flex-start;gap:14px;margin-top:8px">
      ${t ? `<img class="thumb-pre" src="/user-data/${esc(t.file)}?m=${esc(t.made || "")}" alt="The thumbnail">` : `<div class="thumb-pre empty">No thumbnail chosen</div>`}
      <div class="grow" style="display:grid;gap:8px">
        <div><b style="font-size:13px">A frame of the video</b>
          <div class="row" style="gap:8px"><input type="range" id="th-t" min="0" max="${Number(r.final_duration) || 0}" step="${tstep()}" value="${t?.at ?? 0}" style="flex:1">
            <span class="muted" id="th-tv" style="font-size:12px">${secs(t?.at ?? 0)} s</span><button type="button" class="small" id="th-frame">Use this frame</button></div>
</div>
        <div class="row" style="gap:8px"><button type="button" class="ghost small" id="th-cover" data-tip="Cover maker (an add-on): a thumbnail from this video's own frames, characters and title, laid out by a cover template">🎨 Cover maker…</button></div>
        ${installed("cover-maker") ? `<div id="th-covers" class="th-covers"></div>` : ""}
        ${(S.images || []).length ? `<div class="row" style="gap:8px"><button type="button" class="ghost small" id="th-pick" data-tip="Choose a picture from your images (Catalog → Images)">🖼 From your images…</button></div>` : ""}
        <div class="row" style="gap:8px"><a href="/images" class="small">Make one on an image site ↗</a>
          ${t ? `<button type="button" class="ghost small" id="th-keep" data-tip="Save this thumbnail in Catalog → Images, to use again later">Keep in Images</button>` : ""}</div>
        <div class="row" style="gap:8px"><label class="small" style="margin:0;cursor:pointer;color:var(--accent)">Upload a picture…<input type="file" id="th-file" accept="image/png,image/jpeg,image/webp,image/heic" hidden></label>
          ${tpl ? `<button type="button" class="ghost small" id="th-tpl" data-tip="The project's template with this video's title written over it">Use the project's template</button>` : yt ? `<span class="muted" style="font-size:12px">A project-wide template: Edit project → YouTube.</span>` : ""}
          ${t ? `<button type="button" class="ghost small" id="th-del">Remove</button>` : ""}${help(yt ? yt.thumbHelp : "Load the video above to see the frame while you slide.")}</div>
        ${pubThere("youtube") ? "" : noPublish()}
        ${!t && reelProject(r)?.thumb_mode === "pool" && r.thumb_pick ? `<div class="muted" style="font-size:12px">From the project: <b>${esc(imageOf(r.thumb_pick)?.name || "a picture")}</b> (given in turn) is used at upload, unless you choose another here.</div>` : ""}
      </div></div></details>`;
}
// (code review 2026-12-08 #8) setting a video's thumbnail as a step: undo brings back the one it replaced (kept in Recently
// deleted), or removes it when there was none. Shared with the cover maker add-on (2026-12-09).
const thumbStep = (r, label, run) => { let was = null; return act(label, async () => { const d = await run(); was = d?.thumb_was || null; return d; },
  async () => { if (was) await call("POST", "bin/restore", { ids: [was] }).then((d) => { if (d.failed?.length) throw new Error(d.failed[0].error); }); else await call("DELETE", `reels/${r.id}/thumbnail`); }, pagePath()).catch(() => {}); };
function wireThumb(r) {
  const box = $("#thumb-ed");
  if (!box || !$("#th-t")) return;   // not built yet: nothing to wire
  const v = () => $(".final video");
  $("#th-t").oninput = (e) => { $("#th-tv").textContent = secs(e.target.value) + " s"; if (v()) v().currentTime = Number(e.target.value); };
  const step = (label, run) => thumbStep(r, label, run);
  $("#th-frame").onclick = () => step(`Set the YouTube thumbnail of “${short(r.title)}” to a frame`, () => call("POST", `reels/${r.id}/thumbnail`, { frame: Number($("#th-t").value) }));
  $("#th-tpl")?.addEventListener("click", () => step(`Made the YouTube thumbnail of “${short(r.title)}” from the project's template`, () => call("POST", `reels/${r.id}/thumbnail`, { project: true })));
  onFiles($("#th-file"), ([f]) => f && step(`Uploaded a YouTube thumbnail for “${short(r.title)}”`, () => upload(`reels/${r.id}/thumbnail/upload`, f)));
  $("#th-del")?.addEventListener("click", () => confirm("Remove this video's YouTube thumbnail? Its picture is deleted (make or upload another any time).") && call("DELETE", `reels/${r.id}/thumbnail`).catch(() => {}));
  $("#th-pick")?.addEventListener("click", async () => {
    const id = pickParts(await pickImage({ title: "A thumbnail from your images", kind: "thumbnail" })).id;
    if (id) step(`Set the YouTube thumbnail of “${short(r.title)}” from your images`, () => call("POST", `reels/${r.id}/thumbnail`, { image: id }));
  });
  addOn("cover-maker")?.strip?.(r, $("#th-covers"));   // (2026-12-09) this video's covers, to see and pick (the add-on draws them)
  $("#th-cover")?.addEventListener("click", () => needAddOn("cover-maker")?.open(r));   // (2026-12-09) not installed: who to ask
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
const help = (text) => `<button type="button" class="help-i" data-help="${esc(text)}" aria-label="How this works">?</button>`;
const helpMore = (text) => `<button type="button" class="help-i help-plus" data-help="${esc(text)}" aria-label="Adding more">+</button>`;
const HELP_POP = document.createElement("div");
HELP_POP.id = "help-pop"; HELP_POP.hidden = true;
document.body.append(HELP_POP);
// (2026-12-19, owner) hovering a "?" shows what it says too: after a moment the same pop-up opens, and it folds when the pointer
// leaves the "?" (unless it moved onto one of the pop-up's links). A click keeps it open until you click elsewhere.
function openHelp(b, hover) {
  HELP_POP.dataset.hover = hover ? "1" : ""; HELP_POP.dataset.page = helpPage();
  HELP_POP.textContent = b.dataset.help; HELP_POP.dataset.for = b.dataset.help;
  const g = b.closest(".tb-title") ? guideFor() : "";
  if (g) { const a = document.createElement("a"); a.className = "help-go"; a.href = "/" + g; a.textContent = "Go to instructions →"; a.onclick = () => { HELP_POP.hidden = true; }; HELP_POP.append(a); }
  if (b.closest(".tb-title")) pageLinks().forEach((l, i) => {
    const a = document.createElement("a"); a.className = "help-go" + (g || i ? " help-go-more" : ""); a.textContent = l.label;
    if (l.href) a.href = l.href; else { a.href = "#"; a.onclick = (ev) => { ev.preventDefault(); l.run(); }; }
    a.addEventListener("click", () => { HELP_POP.hidden = true; }); HELP_POP.append(a);
  });
  HELP_POP.hidden = false; HELP_POP.dataset.at = Date.now(); onTop(HELP_POP); hideTip();
  const rr = b.getBoundingClientRect(), w = Math.min(340, innerWidth - 20);
  HELP_POP.style.width = w + "px";
  HELP_POP.style.left = Math.max(10, Math.min(innerWidth - w - 10, rr.left - w / 2)) + "px";
  const below = rr.bottom + 8 + HELP_POP.offsetHeight < innerHeight;
  HELP_POP.style.top = (below ? rr.bottom + 8 : rr.top - HELP_POP.offsetHeight - 8) + "px";
}
document.addEventListener("click", (e) => {
  const b = e.target.closest(".help-i");
  if (!b) { if (!e.target.closest("#help-pop")) HELP_POP.hidden = true; return; }
  e.preventDefault(); e.stopPropagation(); clearTimeout(HELP_POP.t);
  if (!HELP_POP.hidden && HELP_POP.dataset.for === b.dataset.help) {
    if (HELP_POP.dataset.hover) { HELP_POP.dataset.hover = ""; return; }   // opened by hovering: the click keeps it open
    HELP_POP.hidden = true; return;
  }
  openHelp(b, false);
}, true);
document.addEventListener("mouseover", (e) => {
  const b = e.target.closest?.(".help-i");
  if (!b || DRAG || !b.dataset.help || prefs.hoverTipsOff) return;   // Hover labels off (Site Settings or ⌘⇧L): "?" opens on click only
  if (!HELP_POP.hidden && HELP_POP.dataset.for === b.dataset.help) { clearTimeout(HELP_POP.t); return; }
  if (!HELP_POP.hidden && !HELP_POP.dataset.hover) return;   // another "?" was clicked open: leave it
  clearTimeout(HELP_POP.t);
  HELP_POP.t = setTimeout(() => { if (b.isConnected && b.matches(":hover")) openHelp(b, true); }, 300);
});
document.addEventListener("mouseout", (e) => {
  const b = e.target.closest?.(".help-i, #help-pop");
  if (!b || (e.relatedTarget && (b.contains(e.relatedTarget) || e.relatedTarget.closest?.("#help-pop, .help-i")))) return;
  clearTimeout(HELP_POP.t);
  if (HELP_POP.dataset.hover) HELP_POP.t = setTimeout(() => { if (HELP_POP.dataset.hover && !HELP_POP.matches(":hover")) HELP_POP.hidden = true; }, 250);
});
// (2026-12-20) the pop-up doesn't outlive its "?": a redraw that took the hovered "?" away sends no mouseout, so its text stayed
// up (even on the next page); a new page folds any pop-up, and a hovered one folds once nothing holds the pointer
const helpPage = () => view.page + "/" + (view.reelId || "");
AFTER_RENDER.add(() => {
  if (HELP_POP.hidden) return;
  if (HELP_POP.dataset.page !== helpPage()) { HELP_POP.hidden = true; return; }
  if (HELP_POP.dataset.hover && !document.querySelector(".help-i:hover") && !HELP_POP.matches(":hover")) HELP_POP.hidden = true;
});
// (2026-12-18) only the page itself scrolling folds the pop-up: a scroll somewhere inside it (a list loading pictures, a box scrolling itself)
// folded it the moment it opened, so the "?" seemed dead on busy pages
addEventListener("scroll", (e) => { const t = e.target; if (Date.now() - (Number(HELP_POP.dataset.at) || 0) < 600) return; if (t === document || t === document.documentElement || t === document.body || (t.id === "main") || t.matches?.("main, .content, #content")) HELP_POP.hidden = true; }, true);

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


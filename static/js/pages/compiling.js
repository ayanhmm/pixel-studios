// ---- Compiling (left menu, under All generations): the build queue as a page. The video building now (its progress
// bar and what it's doing), then each waiting one with its place in line; each with Cancel and a link to its editor.
// Kept current while it's open (buildsPoll redraws it).
function renderCompiling() {
  $("#main").innerHTML = `<div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>Compiling</h2>${help("Videos you pressed Compile on, and scenes made on this Mac (a scene's ▶, or Compile making its scenes): one at a time, while you keep working. Videos go in the order asked; a scene goes ahead of the waiting videos (never stopping the one building). Cancel takes a waiting one out of line, or stops the one building; either way its finished video stays as it was. Below them, the pictures waiting to be got, in a line for each connection (a video's Get missing pictures puts them there).")}</div></div>
    <div class="sub-tabs" role="tablist" style="margin-top:10px"><button type="button" class="tog small sub-tab" data-cqtab="ongoing" aria-pressed="${COMPILING_TAB === "ongoing"}">Ongoing</button><button type="button" class="tog small sub-tab" data-cqtab="failed" aria-pressed="${COMPILING_TAB === "failed"}">Failed</button></div>
    <div class="cq-list">${compilingPart()}</div></div>`;
  videosTabs();   // (2026-12-24) drawn here too: the Ongoing / Failed tabs and the poll redraw only this page, which took the All videos / Compiling tabs with it
  if (!renderCompiling.busy) { renderCompiling.busy = true; buildsPoll().finally(() => { renderCompiling.busy = false; }); }   // fresh as it opens
}
/** The list drawn again only when something in it changed, and the button that had the keyboard keeps it (the queue is asked every 1.5 s). */
function queueRedraw(box, html) {
  if (box.was === html) return;
  const at = box.contains(document.activeElement) ? document.activeElement : null, sel = at?.dataset.focusKey ? `[data-focus-key="${CSS.escape(at.dataset.focusKey)}"]`   // (2026-12-29) a line's Pause, a failed picture's Try again
    : at?.dataset.cq && `.${at.classList.contains("cq-resume") ? "cq-resume" : "cq-cancel"}[data-cq="${CSS.escape(at.dataset.cq)}"]`;
  const menu = box.querySelector("details.q-menu[open]")?.dataset.job;   // (2026-12-29) a picture's open menu stays open
  box.innerHTML = html; box.was = html;
  if (menu) { const d = box.querySelector(`details.q-menu[data-job="${CSS.escape(menu)}"]`); if (d) d.open = true; }
  if (sel) box.querySelector(sel)?.focus();
}
function compilingList() {
  if (!BUILDS.jobs.length) return `<div class="empty">Nothing is compiling. Press <b>🎬 Compile</b> in a video's editor: it shows up here while it waits and builds.</div>`;
  return BUILDS.jobs.map((j) => {
    const r = reelOf(j.video), p = projectOf(r?.project), stalled = j.state === "stalled", on = j.state === "building" || j.state === "preparing", prep = j.state === "preparing";
    const scene = j.kind === "scene", key = scene ? `${j.video}--${j.clip}` : j.video;   // (2026-12-03) one scene made on this Mac waits its turn here too
    const stopping = BUILDS.stopping?.has(key);
    return `<div class="cq-job ${on ? "on" : ""}${scene ? " cq-scene" : ""}">${avatar(p, 32)}
      <div class="grow"><a class="cq-title" data-tip="${esc(r?.title || j.title || j.video)}" href="/${esc(r?.project || "")}/${esc(j.video)}">${esc(r?.title || j.title || j.video)}</a>
        <div class="row cq-about"><span class="badge ${stalled ? "error" : on ? "ready" : "waiting"}">${stalled ? "stalled" : prep ? "making scenes" : on && scene ? "making the scene" : on ? "building" : j.position === 2 && BUILDS.jobs[0]?.state === "building" ? "next" : `${ordinal(j.position)} in line`}</span>${scene ? `<span class="cq-what">Scene ${esc(j.scene || "")}</span>` : ""}<span class="cq-what">${esc(p?.name || "")}</span></div>
        ${stalled ? `<div class="err" style="font-size:var(--size-small);margin-top:4px">${esc(j.now || "")}</div>` : on ? `<div class="cp-bar running"><i style="width:${Math.max(2, Math.min(100, j.percent || 0))}%"></i></div><div class="muted" style="font-size:var(--size-small);margin-top:4px">${Math.round(j.percent || 0)}% · ${esc(j.now || "")}</div>`
          : `<div class="muted" style="font-size:var(--size-small);margin-top:4px">Asked ${esc(fmtWhen(j.requested))}</div>`}</div>
      <span class="row" style="gap:6px">${stalled ? `<button type="button" class="small cq-resume" data-cq="${esc(j.video)}" data-tip="Go on from where it stopped, in this page (the voices and scenes already made are kept)">Resume here</button>` : ""}
        ${`<button type="button" class="ghost small cq-cancel" data-cq="${esc(key)}" data-tip="${scene && on ? "Stop making this scene now: nothing is saved, its video stays as it was" : scene ? "Take this scene out of the build queue: it isn't made" : prep || stalled ? "Stop getting it ready (after the voice or scene being made now): what's made is kept, the video stays as it was" : on ? "Stop building: its video stays as it was" : "Take it out of the build queue"}" ${stopping ? "disabled" : ""}>${stopping ? "Cancelling…" : "Cancel"}</button>`}</span></div>`;
  }).join("");
}
document.addEventListener("click", async (e) => {   // Cancel (and Resume, for a stalled one) on the Compiling page
  const rs = e.target.closest(".cq-resume");
  if (rs) { const r = reelOf(rs.dataset.cq); if (r) { go(r.project, r.id); setTimeout(() => compileVideo(r, true), 300); } return; }
  const b = e.target.closest(".cq-cancel");
  if (!b) return;
  b.disabled = true; b.textContent = "Cancelling…";
  (BUILDS.stopping ||= new Set()).add(b.dataset.cq);   // the list is drawn again while it stops: it still says so
  await call("DELETE", `builds/${b.dataset.cq}`).catch(() => null);
  BUILDS.stopping.delete(b.dataset.cq);
  buildsPoll();
});
function renderAll() {
  const c = cardControls("all", SORTS, FILTERS, S.reels, titleAndProject, projectPick("all"), { keep: inProject("all"), placeholder: "Search titles…", filterLabel: "Status" }), pg = pageOf("all", c.list), bar = pageBar("all", pg, c.list.length);
  $("#main").innerHTML = `
    <div class="card"><div class="row" style="gap:6px"><h2>All generations</h2>${help("Every video from every project, as cards in pages of 20. Click a card to play it in the player on the right; ✎ edits the video and 📁 opens its project. Uploading, captions and stats live in Dashboards.")}</div></div>
    <div class="card">${c.html}
    <div class="tp-layout"><div class="tp-list" data-pg-anchor="all">${pg.items.length ? `${bar}<div class="card-grid vcard-grid" data-ct-page="generations">${pg.items.map((r) => videoCard(r, true)).join("")}</div>${bar}` : `<div class="empty">Nothing here.</div>`}</div>
      ${videoPlayer()}</div></div>`;
  c.wire(() => { delete PG.all; render(); });   // a new filter, search or order starts at page 1
  wirePageBars($("#main"), () => render());
  wireVideoPlayer($("#main"));
}

// (2026-12-02 #29) a tab opened during the click, pointed at its address when the studio answers: a tab opened after
// a round-trip is a pop-up Safari blocks. go(url) fills it (or opens one if it was blocked); close() when there's none.
function tabNow(name = "_blank") {
  let w = null;
  try { w = window.open("about:blank", name); if (w) w.opener = null; } catch { w = null; }
  return {
    go: (url) => { if (!/^https?:\/\//i.test(String(url || ""))) { w?.close(); return; } if (w && !w.closed) w.location.href = url; else window.open(url, name, "noopener"); },
    close: () => { try { w?.close(); } catch { /* gone */ } },
  };
}

// Marked as posted (or not) by hand: on one account (pl, acc), or for the video itself (posted another way).
function markPosted(r, pl, acc, posted) {
  const who = pl ? accLabel(pl, acc) : "";
  if (!posted) {
    if (!confirm(pl ? `Mark it as not posted on ${who}? Only if it isn't there (or was deleted): it can then be uploaded again.` : "Take away the mark that it was posted?")) return;
    const d = pl ? call("POST", `reels/${r.id}/publish/${pl}/${acc}/mark`, { posted: false }) : call("POST", `reels/${r.id}`, { posted: null });
    d.then(() => toast("Marked as not posted")).catch(() => {});
    return;
  }
  modal(`<h2>Mark as posted${pl ? ` on ${esc(who)}` : ""}</h2><div class="muted" style="font-size:var(--size-note)">${pl ? `For a post you made on ${esc(PLAT[pl].name)} yourself: the studio won't offer to upload it there again.` : "For a post made another way (another app, account or site): lists and filters count it as posted."}</div>
    ${pl ? "" : `<label>Where <span class="muted" style="font-weight:400">optional</span></label><input name="where" maxlength="60" placeholder="e.g. TikTok, a friend's channel">`}
    <label>Link to the post <span class="muted" style="font-weight:400">optional</span></label><input name="url" type="url" maxlength="500" placeholder="https://…">
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Mark as posted</button></div>`,
  async (fd) => {
    const url = String(fd.get("url") || "").trim(), where = String(fd.get("where") || "").trim();
    const d = await (pl ? call("POST", `reels/${r.id}/publish/${pl}/${acc}/mark`, { posted: true, url }) : call("POST", `reels/${r.id}`, { posted: { where, url } })).catch(() => null);
    if (!d) return false;
    toast("Marked as posted");
  });
}

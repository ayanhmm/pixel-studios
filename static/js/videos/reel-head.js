// ------------------------------------------------------------ Reel
function sourceLine(c) {
  const host = (u) => { try { return new URL(u.replace(/^blob:/, "")).hostname; } catch { return ""; } };
  if (c.source_manual) return `<div class="muted" style="font-size:var(--size-small);margin-top:6px">Source: added by hand</div>`;
  if (c.source_site) return `<div style="font-size:var(--size-small);margin-top:6px;color:var(--ok)">✓ Downloaded from ${esc(siteOf(c.source_site)?.name || c.source_site)} (${esc(host(c.source_page || c.source_url))})</div>`;
  return `<div class="err">Source unknown: your Mac didn't record where this came from. Check it's the right video.</div>`;
}

let clippingView = false;   // the video on screen belongs to a clipping project
// A clip's video as it was downloaded, with what the crop cuts off greyed out. "✎ Crop this clip" lets you drag the box
// for this clip alone (it then wins over the project's crop); the site's watermark areas are marked on it.
// before: buttons to show at the start of the row (the video page's monitor icons). (review 2026-12-23) It used to
// reach in and replace this exact markup from outside, so a change here made those buttons vanish with no error.
function clipView(c, project, fmt, before = "") {
  const crop = cropOf(project, clipReel, c), w = c.width || (fmt === "landscape" ? 16 : 9), h = c.height || (fmt === "landscape" ? 9 : 16);
  const width = w > h ? 240 : w === h ? 190 : 150;
  const src = shapeOfRatio(w / h);
  return `<div class="crop-ed clip-ed" data-ratio="${SHAPES[fmt][1]}" data-src="${src}">
    <div class="crop-stage" style="aspect-ratio:${w}/${h};width:${width}px">
      <div class="crop-under">${videoBox(`/${c.file}?d=${c.duration}`, "width:100%;height:100%", true)}</div>
      <div class="crop-keep">${["n", "s", "e", "w", "ne", "nw", "se", "sw"].map((x) => `<i class="h h-${x}" data-h="${x}"></i>`).join("")}</div>
      <div class="wm-layer">${wmAreas(project?.site, src)}</div>
    </div>
    <div hidden>${EDGES.map((k) => `<input type="number" data-edge="${k}" value="${Number(crop[k] || 0)}">`).join("")}<input type="checkbox" role="switch" class="crop-lock">
      <button type="button" class="crop-reset"></button><button type="button" class="crop-corner"></button></div>
    <div class="clip-crop-bar">
      <span class="muted" style="font-size:var(--size-tiny)">${c.crop ? "Its own crop" : clipReel?.crop ? "The video's crop" : "Project's crop"}${c.brand !== undefined ? ` · ${brandActive(c.brand) ? "its own watermarks" : "no watermark"}` : ""}</span>
      <span class="row" style="gap:4px">${before}<button type="button" class="ghost small icon-only c-cropedit" data-tip="Crop and watermark for this clip (it then uses its own)" aria-label="Crop and watermark">✂</button>
        ${c.crop || (c.brand !== undefined && installed("watermarks")) ? `<button type="button" class="ghost small icon-only c-cropreset" data-tip="Reset: use the video's (or project's) crop and watermark again" aria-label="Reset">↺</button>` : ""}
        <button type="button" class="small c-cropsave" hidden>Save</button><button type="button" class="ghost small c-cropcancel" hidden>Cancel</button>
</span>
    </div>
    <div class="clip-brand" hidden>${brandPanel(c.brand, "Same as the video")}</div></div>`;
}

// The card on a video's page: one crop for every clip of this video (so all its clips come out the same), and its own
// watermark; both start as the project's.
let clipReel = null;
// The monitor in the Branding tab (Crop & watermark): a clip of this video (the picked one, else the first with a video) with the
// video's crop box, the site's watermark areas and your watermarks drawn on it. The tab beside it holds the controls.
function lookStage(r, p, fmt, c) {
  const src = c?.file && c.status !== "processing" ? c : r.clips.find((x) => x.file && x.status !== "processing");
  const w = src?.width || (fmt === "landscape" ? 16 : 9), h = src?.height || (fmt === "landscape" ? 9 : 16);
  const width = w > h ? 300 : w === h ? 230 : 190;
  return `<div class="crop-stage" style="aspect-ratio:${w}/${h};width:${width}px">
      <div class="crop-under">${src ? videoBox(`/${src.file}?d=${src.duration}`, "width:100%;height:100%", true) : `<span>Your video</span>`}</div>
      <div class="crop-keep" data-tip="Drag the edges or corners; drag the middle to move the box">${["n", "s", "e", "w", "ne", "nw", "se", "sw"].map((x) => `<i class="h h-${x}" data-h="${x}"></i>`).join("")}</div>
      <div class="wm-layer">${wmAreas(p.site, shapeOfRatio(w / h))}</div></div>
    <div class="muted re-stage-note">${src ? `On ${esc(clipLabel(src, r.clips.indexOf(src)))}` : "No clip has a video yet"} · the box is what's kept</div>`;
}
// what the video's clips are trimmed to, in a few words (its Crops & trims section's hint)
const trimsSummary = (r) => { const n = (r.clips || []).filter((c) => c.file && !editSummary(c).startsWith("whole clip")).length; return n ? `${n} clip${n === 1 ? "" : "s"} trimmed` : "no trims"; };
// (2026-12-25, owner) Crops & trims: the crop, and the trims (what the project cuts from every clip, and each clip's own trim)
function reelLookCard(r, p, fmt) {
  const own = !!r.crop, c = cropOf(p, r, null), times = projectTimes(p), clips = (r.clips || []).filter((x) => x.file);
  return `<div class="re-sec lk" id="reel-look"><div class="lk-top">
    <div class="row between"><span class="row" style="gap:6px"><h3 class="re-h">Crops &amp; trims for this video</h3>${help("Drag the box on the video: everything outside it (red) is cut off. Set one crop here and every clip of this video is cut the same way, or keep the project's. Trims cut a clip's start, end or parts of it; what the project cuts from every new clip is in its Branding → Crops & trims.")}</span></div>
    <div class="muted crop-sum" style="font-size:var(--size-small)">${own ? "its own crop" : "project's crop"} · ${esc(trimsSummary(r))}</div>
    <section class="lk-card"><h4>✂ Crop</h4>
      <div class="lk-seg" role="radiogroup" aria-label="Which crop">
        <label class="lk-opt"><input type="radio" name="rl-crop" value="project" ${own ? "" : "checked"}><span>The project's crop</span></label>
        <label class="lk-opt"><input type="radio" name="rl-crop" value="own" ${own ? "checked" : ""}><span>One crop for every clip of this video</span></label></div>
      <div class="crop-grid">${EDGES.map((k) => `<div><span class="muted" style="font-size:var(--size-tiny);text-transform:capitalize">${k} %</span><input type="number" min="0" max="90" step="0.5" data-edge="${k}" value="${edgeNum(c[k])}"></div>`).join("")}</div>
      <div class="row" style="gap:6px;flex-wrap:wrap">
        <label class="check" style="margin:0" data-tip="Keep the box in the video's shape"><input type="checkbox" role="switch" class="crop-lock" ${c.lock ? "checked" : ""}> Lock shape</label>
        <span class="grow"></span>
        <button type="button" class="ghost small crop-site" data-tip="Set the box so it cuts away the site's watermark areas">⌖ Site's marks</button>
        <button type="button" class="ghost small crop-corner" data-tip="A typical corner watermark: 8% off the bottom">Bottom 8%</button>
        <button type="button" class="ghost small icon-only crop-reset" data-tip="Reset: cut nothing off" aria-label="Reset">↺</button></div>
      <div class="muted" style="font-size:var(--size-small)">Drag the box on the video: everything outside it is cut off.</div></section>
    <section class="lk-card"><h4>✂ Trims</h4>
      <div class="muted" style="font-size:var(--size-small)">${times.length ? `Cut from every clip when it arrived (the project's): ${esc(timesText(times))}.` : "The project cuts nothing from new clips."} Each clip can also be trimmed on its own:</div>
      ${clips.length ? `<div class="lk-trims">${clips.map((x, i) => `<div class="lk-trim row" style="gap:8px"><b style="font-size:var(--size-small)">${esc(clipLabel(x, r.clips.indexOf(x)))}</b><span class="muted grow" style="font-size:var(--size-small)">${esc(editSummary(x))}</span><button type="button" class="ghost small lk-trim-go" data-clip="${esc(x.id)}" data-tip="Open this clip's trim, speed &amp; sound">Trim…</button></div>`).join("")}</div>` : `<div class="muted" style="font-size:var(--size-small)">No clip has a video yet.</div>`}</section></div>
    <div class="lk-save"><button type="button" id="rl-save" disabled>Save</button>
      <span class="muted" style="font-size:var(--size-small)">Applies at the next <b>Build</b>.</span></div>
  </div>`;
}
// (2026-12-25, owner) Watermarks: the video's own choice, and the watermark maker, as one section
function reelWatermarkCard(r, p) {
  return `<div class="re-sec lk" id="reel-look-wm"><div class="lk-top">
    <div class="row between"><span class="row" style="gap:6px"><h3 class="re-h">Watermarks for this video</h3></span></div>
    <div class="muted" style="font-size:var(--size-small)">${esc(r.brand ? brandSummary(r.brand) : "project's watermark")}</div>
    <section class="lk-card lk-wm" id="lk-wm"><h4>💧 Watermarks</h4>${brandPanel(r.brand, "Same as the project")}</section></div>
    ${installed("watermarks") ? `<section class="lk-card lk-mk" id="lk-wmmaker"><h4>✏️ Watermark maker</h4><div class="lk-maker-host"></div></section>` : ""}
    <div class="lk-save"><button type="button" id="rl-save2" disabled>Save</button>
      <span class="muted" style="font-size:var(--size-small)">Applies at the next <b>Build</b>.</span></div>
  </div>`;
}
function wireReelLook(r, p) {
  const card = $("#reel-look"), wm = $("#reel-look-wm");
  if (!card || !wm) return;
  const ed = card.closest(".crop-ed") || $(".re-clip.crop-ed"), panel = $(".brand-panel", wm);   // the box is drawn on the video above; its controls are in the tab below
  if (!ed) return;
  if (!card.closest(".crop-ed")) ed.ctl = card;
  const mode = () => $("input[name=rl-crop]:checked", card).value;
  const crop = () => Object.fromEntries(EDGES.map((k) => [k, Number($(`[data-edge=${k}]`, card).value) || 0]));
  const look = () => ({ crop: mode() === "own" ? crop() : null, ...brandField(panel.value?.()) });
  const start = JSON.stringify({ crop: r.crop ?? null, ...brandField(r.brand) });
  const saves = [$("#rl-save"), $("#rl-save2")];
  const changed = () => { const off = JSON.stringify(look()) === start; saves.forEach((b) => { b.disabled = off; }); card.classList.toggle("dirty", !off); wm.classList.toggle("dirty", !off); };
  wireCrop(ed, () => { if (mode() !== "own") $("input[value=own]", card).checked = true; changed(); });
  $$("input[name=rl-crop]", card).forEach((x) => x.onchange = () => {
    if (mode() === "project") { const c = p.crop || {}; EDGES.forEach((k) => $(`[data-edge=${k}]`, card).value = Number(c[k] || 0)); ed.refit(); }
    changed();
  });
  wireBrandPanel(panel, ed, r.brand, p.brand, changed);
  $$(".lk-trim-go", card).forEach((b) => b.onclick = () => { RE.sel = b.dataset.clip; RE.btab = "scenes"; RE.trim = true; render(); });   // that clip's Trim, speed & sound
  const mkHost = $(".lk-maker-host", wm);   // (2026-12-25, owner) the watermark maker is part of the Watermarks section, always shown
  if (mkHost) { if (typeof renderMarkPage === "function") renderMarkPage("new", mkHost); else mkHost.innerHTML = `<div class="muted">The watermark maker is loading…</div>`; }
  const save = () => {
    card.classList.remove("dirty"); wm.classList.remove("dirty");
    editStep(`Changed the crop & watermark of “${short(r.title)}”`, `reels/${r.id}`, look(), { crop: r.crop ?? null, ...brandField(r.brand) }, pagePath(), false)
      .then(() => toast("Saved. Rebuild to use it.")).catch(() => {});
  };
  saves.forEach((b) => { b.onclick = save; });
}

// ---- A project's defaults: every new video starts with them (trims of its clips, its sound, caption site, thumbnail),
// and each video or clip can change its own later. Trims start from the site's start/end marks in Connections.
const siteAreasCrop = (site, shape) => {   // the smallest crop that cuts the site's watermark areas away (as the server does)
  const cut = { top: 0, bottom: 0, left: 0, right: 0 };
  for (const a of siteMarksFor(site, shape)) {
    const need = { top: a.y + a.h, bottom: 100 - a.y, left: a.x + a.w, right: 100 - a.x };
    const k = Object.keys(need).reduce((m, x) => need[x] < need[m] ? x : m, "top");
    cut[k] = Math.max(cut[k], Math.min(40, Math.ceil(need[k] * 2) / 2));
  }
  return cut;
};

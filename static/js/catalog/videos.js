// ------------------------------------------------------------ Catalog → Videos
// Short videos kept to play behind a scene (its BG tab). Each comes in at the quality chosen (a darkened or blurred
// background needs only 480 or 720), as MP4 without sound, only the part wanted (start, length). From Wikimedia Commons
// the smallest of its own copies that's still good enough is downloaded. Projects and videos list the ones they use
// (Default settings → Videos; Components → Videos); a scene's BG tab offers only those.
const VQ_LABEL = { original: "Original (largest file)", 1080: "1080p", 720: "720p (good for most)", 480: "480p (enough for a dark or blurred background)", 360: "360p (smallest)" };
const VQ = { quality: "720", start: "", length: "" };   // how new videos come in (uploads and Commons)
const vidOf = (id) => (S.videos || []).find((x) => x.id === id);
const vidUrl = (v) => "/" + String(v.url).split("/").map(encodeURIComponent).join("/");
const vidPoster = (v) => v.poster_url ? "/" + String(v.poster_url).split("/").map(encodeURIComponent).join("/") : "";
const vqName = (q) => q === "original" ? "original" : `${q}p`;
const vidTagsOf = (x) => [...new Set([x.scene3d ? "3d scene" : "video", ...srcTagsOf(x), ...(x.tags || [])])].filter(Boolean);   // (2026-12-17) its source tags
const qualitySelect = (cls, val, tip) => `<select class="${cls}" style="width:auto;max-width:100%" data-tip="${esc(tip)}">${(S.video_qualities || Object.keys(VQ_LABEL)).map((k) => `<option value="${k}" ${String(val) === String(k) ? "selected" : ""}>${esc(VQ_LABEL[k] || k)}</option>`).join("")}</select>`;
const spanFields = (cls) => `<span class="row" style="gap:4px;font-size:var(--size-small)" data-tip="Keep only part of it (empty = from the start, all of it). Shorter is smaller: a scene's background loops anyway."><span class="muted">From</span><input type="number" class="${cls}-start" min="0" step="0.5" value="${esc(VQ.start)}" placeholder="0" style="width:64px"><span class="muted">s, keep</span><input type="number" class="${cls}-len" min="0" max="600" step="0.5" value="${esc(VQ.length)}" placeholder="all" style="width:64px"><span class="muted">s</span></span>`;
function videoLibrary() {
  const vtab = mTab("videos"), every = libraryVideos().filter((x) => inMTab("videos", vtab, x)), hiddenN = every.filter((x) => x.hidden).length, all = SHOW_HIDDEN_VID ? every : every.filter((x) => !x.hidden), tf = tagFilter("vid", all, vidTagsOf), af = accFilter("vid", tf.list);
  const shown = sortList("vid", byMeaning("vid", af.list) || af.list.filter((x) => matches("vid", [mediaText(x), ...vidTagsOf(x)].join(" "))));
  const item = (x) => `<figure class="img-item vid-item ${x.hidden ? "is-hidden" : ""}" data-vid="${esc(x.id)}"><div class="vid-pic" data-ct="preview">${x.scene3d ? `<img data-src="/${esc(x.preview_url || x.url)}" alt="">` : vidPoster(x) ? `<img data-src="${esc(vidPoster(x))}" alt="">` : ""}<span class="vid-len" data-ct="length">${secs(x.duration)} s</span></div>
      <figcaption><span class="im-nm" data-tip="${esc(x.name)}">${esc(x.name)}</span>${meaningBadge("vid", x.id)}<span class="ct-wrap" data-ct="accuracy">${accBadge(af.valOf(x))}</span>${alertBadge(x)}
        <button type="button" class="ghost small im-edit" data-tip="${x.scene3d ? "Change it in the 3D scene maker" : "Edit: details, accuracy score"}" aria-label="Edit ${esc(x.name)}">✎ Edit</button>
        ${x.scene3d ? `<button type="button" class="ghost small vid-details" data-tip="Its name, description, tags, accuracy score, hide, delete" aria-label="Details of ${esc(x.name)}">Details</button><span class="badge">3D scene</span>` : ""}
        ${x.hidden ? `<span class="badge im-hid">hidden</span>` : ""}
        <span class="im-tagline" data-ct="tags">${(x.tags || []).map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("") || `<span class="muted">no tags of yours</span>`}</span>
        <span class="muted im-src" data-ct="source">${x.scene3d ? `${sceneShots(x)} · plays in your videos, no video file` : `${esc(vqName(x.quality))}${x.width ? ` · ${x.width}×${x.height}` : ""} · ${esc(fmtBytes(x.size))} · ${x.source === "commons" ? `<a href="${safeHref(x.landing || "#")}" target="_blank" rel="noopener" data-tip="${esc(x.credit || "")}">Commons ${esc(x.license === "cc0" ? "CC0" : x.license === "pd" ? "public domain" : x.license_name || "")}</a>` : x.license ? `<a href="${safeHref(x.landing || "#")}" target="_blank" rel="noopener" data-tip="${esc([x.license_warning, x.credit].filter(Boolean).join(" · "))}">${esc(sourceName(x))}</a>` : "uploaded"}`}</span>${ctWhen(x)}</figcaption></figure>`;
  const pg = pageOf("vid", shown), bar = pageBar("vid", pg, shown.length);
  return `<div class="card nofold" id="vid-lib">${mTabsBar("videos")}<div class="row between" style="margin-top:10px"><h3>${vtab ? esc(vtab.name) : "Your videos"}</h3><span class="muted" style="font-size:var(--size-small)" data-tip="${esc(`${all.length} video${all.length === 1 ? "" : "s"} · ${fmtBytes(all.reduce((a, x) => a + (x.size || 0), 0))}`)}">${resultsCount(shown.length)}</span></div>
    <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><button type="button" class="small" id="vid-add" data-tip="Upload video files, or find free ones in Online libraries">＋ Add videos</button>
      <span class="grow"></span><label class="check" style="margin:0" data-tip="Also show the hidden videos"><input type="checkbox" role="switch" id="vid-hidden" ${SHOW_HIDDEN_VID ? "checked" : ""}> Show hidden${hiddenN ? ` (${hiddenN})` : ""}</label>${searchBox("vid", "Search names, descriptions, aliases, tags…")}${meaningToggle("vid")}${sortSelect("vid", all)}</div>
    <span class="muted" id="vid-note" style="font-size:var(--size-small)"></span>${meaningNote("vid")}
    ${tf.html}${af.html}
    <div data-pg-anchor="vid"></div>${bar}<div class="img-grid" data-ct-page="videos">${pg.items.map(item).join("") || emptyBox(all.length ? NOTHING : "No videos yet: add some, or find free ones in Online libraries.")}</div>${bar}</div>`;
}
const readSpan = (root, cls) => { VQ.start = $(`.${cls}-start`, root)?.value.trim() ?? VQ.start; VQ.length = $(`.${cls}-len`, root)?.value.trim() ?? VQ.length; return { ...(VQ.start ? { start: VQ.start } : {}), ...(VQ.length ? { length: VQ.length } : {}) }; };
function wireVideoLibrary() {
  const lib = $("#vid-lib");
  if (!lib) return;
  $("#vid-add").onclick = () => addDialog("videos");
  wireMTabs("videos", () => { renderPage(); lazyMedia(); });
  const again = () => { delete PG.vid; renderPage(); lazyMedia(); };
  wireTagFilter("vid", again);
  wireAccFilter("vid", again);
  wireSearch("vid", again);
  wireMeaning("vid", again);
  $("#vid-hidden")?.addEventListener("change", (e) => { SHOW_HIDDEN_VID = e.target.checked; again(); });
  wirePageBars(lib, () => { renderPage(); lazyMedia(); });
  $$(".vid-item", lib).forEach((fig) => {
    const id = fig.dataset.vid, x = vidOf(id) || imageOf(id);
    const pic = $(".vid-pic", fig);   // it plays while the pointer is on it
    if (x.scene3d) { playSceneOn(pic, x); $(".im-edit", fig).onclick = () => makerOf(x).open(); $(".vid-details", fig).onclick = () => mediaEdit("images", id); return; }
    pic.addEventListener("mouseenter", () => { if ($("video", pic)) return; const v = Object.assign(document.createElement("video"), { src: vidUrl(x), muted: true, loop: true, playsInline: true, autoplay: true }); v.className = "vid-hover"; pic.prepend(v); });
    pic.addEventListener("mouseleave", () => dropMedia($("video", pic), true));
    $(".im-edit", fig).onclick = () => mediaEdit("videos", id);
  });
}
// Catalog → Videos to pick one (a video card's video): resolves with its id, "" for "No video" (shown when it has one), or null.
function pickVideo(title, cur = "") {
  const all = (S.videos || []).filter((v) => !v.hidden || v.id === cur);
  return pickDialog({ title, key: "pv",
    body: () => all.length ? `<div class="tp-pick-grid">${all.map((v) => `<button type="button" class="tp-pick vid-tick" data-pv="${esc(v.id)}" aria-pressed="${v.id === cur}"><b>${v.id === cur ? "✓ " : ""}${esc(v.name)}</b>
        ${vidPoster(v) ? `<img src="${esc(vidPoster(v))}" alt="">` : ""}<span class="muted" style="font-size:var(--size-tiny)">${secs(v.duration)} s · ${esc(vqName(v.quality))} · ${esc(fmtBytes(v.size))}</span></button>`).join("")}</div>`
      : `<div class="empty">No videos yet: add some in <a href="/library/videos">Catalog → Videos</a> (uploads, or free ones from Online libraries).</div>`,
    foot: `<div class="row window-buttons">${cur ? `<button type="button" class="ghost" data-pk-none>No video</button>` : ""}<button value="cancel" class="ghost" formnovalidate>Cancel</button></div>` });
}
// Images → ✕ on a thing: take it out of the scene (its size, morph and generate settings go with it; the ones after move up).
function dropThing(c, n) {
  const own = c.images || {}, things = [...(own.things || [])], sizes = [...(own.thing_sizes || [])];
  things.splice(n, 1); if (sizes.length > n) sizes.splice(n, 1);
  const shift = (obj) => { const out = {}; Object.entries(obj || {}).forEach(([k, v]) => { const m = /^things\.(\d+)$/.exec(k); if (!m) out[k] = v; else if (Number(m[1]) < n) out[k] = v; else if (Number(m[1]) > n) out[`things.${Number(m[1]) - 1}`] = v; }); return out; };
  const morphs = shift(own.morphs), layers = shift(own.layers), variants = shift(own.variants);   // each morph, layer and variant stays with its thing
  const images = { ...own, things, ...(sizes.length ? { thing_sizes: sizes } : {}), morphs, layers, variants };
  if (!Object.keys(variants).length) delete images.variants;
  if (!things.length) { delete images.things; delete images.thing_sizes; }
  if (!Object.keys(morphs).length) delete images.morphs;
  if (!Object.keys(layers).length) delete images.layers;
  return { images };
}
// ---- Cards (2026-11-29): a project's and a video's characters, places and things (their Images) and their videos
// (their Videos). A scene names cards, so it can name one before it has its file; a card's file can be picked, uploaded
// or generated from a prompt (✨), and every scene and video that names it then uses it.
const Cards_videos = (o) => (o?.videos || []).filter((x) => x && typeof x === "object");   // a project's or video's video cards
const cardsOf = (r) => ({ images: [...(r?.images || []), ...(reelProject(r)?.images || [])], videos: [...(r?.videos || []), ...(reelProject(r)?.videos || [])] });
const cardById = (r, id) => cardsOf(r).images.find((x) => x.id === id);
const vcardById = (r, id) => cardsOf(r).videos.find((x) => x.id === id);
// A scene's picture, by a card's id or (older) a Catalog id: {name, url ("" when the card has none yet), card?, image?}.
// (2026-12-01) Only the video's or its project's own: a card, or a Catalog picture one of those cards uses (older scenes
// name pictures so); anything else (a JSON import naming one of your images) isn't shown.
function picOf(r, id) {
  if (!id) return null;
  const c = cardById(r, id);
  if (c) return { name: c.name, url: storyPic(c), card: c, image: mediaOf("images", c.library) };
  const via = cardsOf(r).images.find((x) => x.library === id), im = via ? mediaOf("images", id) : null;
  return im ? { name: im.name, url: "/" + im.url, card: via, image: im } : null;
}

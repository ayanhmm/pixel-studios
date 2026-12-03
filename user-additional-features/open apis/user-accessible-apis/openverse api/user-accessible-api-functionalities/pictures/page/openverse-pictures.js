// Openverse pictures: the search box under ＋ Add → Online libraries (an open API of its own, 2026-12-03).
// ---- Openverse pictures (Catalog → Images): free photos, illustrations and artwork, saved into your images with their
// licence, credit and tags. Searched and saved by the studio (GET openverse/images/search, POST openverse/images/save).
const OI = { q: "", category: "", shape: "", size: "", ext: "", all: false, source: "", exclude: "", tags: "", page: 1, pages: 0, count: 0, results: null, busy: false, error: "", related: "", bare: false, hidden: 0 };
function ovImagesBox() {
  const opt = (v, list) => list.map(([k, l]) => `<option value="${k}" ${v === k ? "selected" : ""}>${l}</option>`).join("");
  return `<div class="card" id="oi-box"><div class="row between"><div class="row" style="gap:6px"><h3>Openverse: free photos &amp; illustrations</h3>${help("Openverse (by WordPress) searches hundreds of millions of openly licensed pictures from Flickr, museums, Wikimedia and more. By default only CC0, Public Domain and CC BY (free for monetised videos; CC BY needs its credit, which is kept) are shown. Save puts one in your images with its licence, credit and tags.")}</div>
      <a href="https://openverse.org" target="_blank" rel="noopener" class="small">openverse.org ↗</a></div>
    <div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap">
      <input type="search" class="oi-q" value="${esc(OI.q)}" placeholder="e.g. temple at night, banana, planet" style="flex:1;min-width:200px" data-nodirty>
      <select class="oi-cat" style="width:auto">${opt(OI.category, [["", "Any kind"], ["photograph", "Photos"], ["illustration", "Illustrations"], ["digitized_artwork", "Artwork"]])}</select>
      <select class="oi-shape" style="width:auto" data-tip="Tall ones fit 9:16 backgrounds">${opt(OI.shape, [["", "Any shape"], ["tall", "Tall (for 9:16)"], ["wide", "Wide"], ["square", "Square"]])}</select>
      <select class="oi-size" style="width:auto">${opt(OI.size, [["", "Any size"], ["large", "Large"], ["medium", "Medium"], ["small", "Small"]])}</select>
      <label class="check" style="margin:0" data-tip="Also show licences with limits (non-commercial, no changes, share-alike). They're marked, and saving one asks first."><input type="checkbox" class="oi-all" ${OI.all ? "checked" : ""}> All licences</label>
      <button type="button" class="oi-go">Search</button></div>
    <details class="clip-prompt src-more"><summary>More filters${moreCount([OI.ext, OI.source, OI.exclude, OI.bare])}</summary>
      <div class="src-grid">
        <label>For props</label><label class="check" style="margin:0" data-tip="Only pictures without a background, to use as a scene's thing or character: SVGs, and PNGs whose edges are see-through (each is checked once; a slower search). Pick PNG or SVG as the file type for more of them."><input type="checkbox" class="oi-bare" ${OI.bare ? "checked" : ""}> Background-less only</label>
        <label>File type</label><select class="oi-ext" style="width:auto">${opt(OI.ext, [["", "Any"], ["jpg", "JPEG"], ["png", "PNG"], ["svg", "SVG"], ["gif", "GIF"]])}</select>
        <label>From</label><span class="row" style="gap:6px;flex-wrap:wrap"><input class="oi-src" placeholder="only these sources, e.g. flickr,wikimedia" value="${esc(OI.source)}" style="flex:1;min-width:150px">
          <input class="oi-ex" placeholder="leave out sources" value="${esc(OI.exclude)}" style="flex:1;min-width:120px"></span>
      </div></details>
    <div class="row" style="gap:8px;margin-top:8px;align-items:flex-start"><span class="muted" style="font-size:12px;padding-top:6px;white-space:nowrap">Tags for what you save</span><div class="grow oi-tags">${tagEditor("oi_tags", OI.tags)}</div></div>
    <div class="oi-res">${oiResults()}</div></div>`;
}
function oiResults() {
  const top = srcStates(OI, `Searching Openverse…${OI.bare ? " (and checking which have no background)" : ""}`);
  if (top) return top;
  const saved = new Set((S.images || []).map((x) => x.openverse_id).filter(Boolean));
  return `${srcRelated(OI, "oi")}
    <div class="muted" style="font-size:12px;margin:8px 0">${OI.related ? `${OI.results.length} like it` : `${OI.count} found · page ${OI.page} of ${OI.pages || 1}${OI.hidden ? ` · ${OI.hidden} on this page left out (with a background, or couldn't be checked)` : ""}`}</div>
    ${OI.results.length ? `<div class="cm-grid">${OI.results.map((x) => `<div class="cm-card" data-oi="${esc(x.id)}">
      <a href="${safeHref(x.landing || x.url)}" target="_blank" rel="noopener" class="cm-pic" data-tip="Open its page"><img src="${esc(x.thumb)}" alt="" loading="lazy" referrerpolicy="no-referrer"></a>
      <div class="cm-body"><div class="cm-name" data-tip="${esc([x.title, (x.tags || []).map((t) => t.name).join(", ")].filter(Boolean).join(" · "))}">${esc(x.title)}</div>
        <div class="muted cm-sub">${esc((x.filetype || "").toUpperCase())}${x.width ? ` · ${x.width}×${x.height}` : ""}${x.source ? ` · ${esc(x.source)}` : ""}${x.creator ? ` · ${esc(x.creator)}` : ""}</div>
        <div class="muted cm-sub"><a href="#" class="oi-like" data-tip="Find more like this one">more like this</a>${bareBadge(x) ? ` ${bareBadge(x)}` : ""}</div>
        <div class="row" style="gap:4px;margin-top:auto">${srcLicence(x, x.license_url || "#", x.safe ? (x.license === "by" ? "Free to use; credit the creator (the credit line is kept)" : "Free to use, no credit needed") : x.warning, licenceCode(x))}
          <span class="grow"></span>${srcSave(saved.has(x.id), "oi")}</div></div></div>`).join("")}</div>`
      : nothingFound(OI.all ? "" : ", or tick All licences")}
    ${OI.related ? "" : srcPager("oi", OI.page > 1, OI.page < (OI.pages || 1))}`;
}
function wireOvImages() {
  const box = $("#oi-box");
  if (!box) return;
  wireTagEditors($(".oi-tags", box));
  $("[name=oi_tags]", box).addEventListener("input", (e) => { OI.tags = e.target.value; });
  sourceSearch({ st: OI, box, pre: "oi", draw: oiResults, paging: "page", url: "/api/openverse/images/search",
    read: () => Object.assign(OI, { q: $(".oi-q", box).value.trim(), category: $(".oi-cat", box).value, shape: $(".oi-shape", box).value, size: $(".oi-size", box).value, all: $(".oi-all", box).checked,
      ext: $(".oi-ext", box).value, source: $(".oi-src", box).value.replace(/\s+/g, ""), exclude: $(".oi-ex", box).value.replace(/\s+/g, ""), related: "", bare: $(".oi-bare", box).checked }),
    params: (page) => ({ q: OI.q, page: String(page), ...(OI.category ? { category: OI.category } : {}), ...(OI.shape ? { aspect_ratio: OI.shape } : {}), ...(OI.size ? { size: OI.size } : {}),
      ...(OI.ext ? { extension: OI.ext } : {}), ...(OI.source ? { source: OI.source } : {}), ...(OI.exclude ? { excluded_source: OI.exclude } : {}), ...(OI.all ? { all: "1" } : {}), ...(OI.bare ? { transparent: "1" } : {}) }),
    take: (d) => ({ results: d.results, count: d.count, pages: d.pages, hidden: d.hidden || 0 }),
    like: { url: "/api/openverse/related", name: "Openverse", query: (x) => ({ kind: "images", id: x.id, ...(OI.all ? { all: "1" } : {}) }) },
    card: [".cm-card", (card) => OI.results.find((y) => y.id === card.dataset.oi)],
    save: { ask: (x) => `“${x.title}” is ${licenceCode(x)}: ${x.warning}\n\nSave it anyway? Only if that's fine for how you'll use it.`,
      send: (x) => call("POST", "openverse/images/save", { id: x.id, tags: OI.tags, q: OI.q, ...(x.safe ? {} : { allow: true }) }),
      done: (d, x) => toast(d.existing ? "Already in your images" : `Saved “${d.image.name}” to your images${x.license === "by" ? ", credit line kept" : ""}`) } });
}

ADDONS["openverse-pictures"] = { libraries: [
  { kind: "images", key: "ovimages", order: 2, icon: "🖼", name: "Openverse", what: "Free photos, illustrations and artwork", box: ovImagesBox, wire: wireOvImages },
] };

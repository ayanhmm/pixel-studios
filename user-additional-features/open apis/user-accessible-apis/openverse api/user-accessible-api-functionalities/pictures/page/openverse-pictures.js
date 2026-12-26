// Openverse pictures: the search box under ＋ Add → Online libraries (an open API of its own, 2026-12-03).
// ---- Openverse pictures (Catalog → Images): free photos, illustrations and artwork, saved into your images with their
// licence, credit and tags. Searched and saved by the studio (GET openverse/images/search, POST openverse/images/save).
const OI = { q: "", category: "", shape: "", size: "", ext: "", all: false, source: "", exclude: "", tags: "", page: 1, pages: 0, count: 0, results: null, busy: false, error: "", related: "", bare: false, hidden: 0 };
function ovImagesBox() {
  return srcFrame("oi", { title: "Openverse: free photos &amp; illustrations", about: help("Openverse (by WordPress) searches hundreds of millions of openly licensed pictures from Flickr, museums, Wikimedia and more. By default only CC0, Public Domain and CC BY (free for monetised videos; CC BY needs its credit, which is kept) are shown. Save puts one in your images with its licence, credit and tags."), site: outLink(S.config?.openverse_site), results: oiResults(), body: `${srcQuery("oi", OI.q, "e.g. temple at night, banana, planet", `${srcPick("oi-cat", [["", "Any kind"], ["photograph", "Photos"], ["illustration", "Illustrations"], ["digitized_artwork", "Artwork"]], OI.category)}
      ${srcPick("oi-shape", [["", "Any shape"], ["tall", "Tall (for 9:16)"], ["wide", "Wide"], ["square", "Square"]], OI.shape, "Tall ones fit 9:16 backgrounds")}
      ${srcPick("oi-size", [["", "Any size"], ["large", "Large"], ["medium", "Medium"], ["small", "Small"]], OI.size)}
      ${srcTick("oi-all", OI.all, "All licences", "Also show licences with limits (non-commercial, no changes, share-alike). They're marked, and saving one asks first.")}`)}
    ${srcMore([OI.ext, OI.source, OI.exclude, OI.bare], `
        <label>For props</label>${srcTick("oi-bare", OI.bare, "Background-less only", "Only pictures without a background, to use as a scene's thing or character: SVGs, and PNGs whose edges are see-through (each is checked once; a slower search). Pick PNG or SVG as the file type for more of them.")}
        <label>File type</label>${srcPick("oi-ext", [["", "Any"], ["jpg", "JPEG"], ["png", "PNG"], ["svg", "SVG"], ["gif", "GIF"]], OI.ext)}
        <label>From</label><span class="row" style="gap:6px;flex-wrap:wrap"><input class="oi-src" placeholder="only these sources, e.g. flickr,wikimedia" value="${esc(OI.source)}" style="flex:1;min-width:150px">
          <input class="oi-ex" placeholder="leave out sources" value="${esc(OI.exclude)}" style="flex:1;min-width:120px"></span>`)}
    ${srcTags("oi", OI.tags)}` });
}
function oiResults() {
  const top = srcStates(OI, `Searching Openverse…${OI.bare ? " (and checking which have no background)" : ""}`);
  if (top) return top;
  const saved = new Set((S.images || []).map((x) => x.openverse_id).filter(Boolean));
  return `${srcRelated(OI, "oi")}
    <div class="muted" style="font-size:var(--size-small);margin:8px 0">${OI.related ? `${OI.results.length} like it` : `${OI.count} found · page ${OI.page} of ${OI.pages || 1}${OI.hidden ? ` · ${OI.hidden} on this page left out (with a background, or couldn't be checked)` : ""}`}</div>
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

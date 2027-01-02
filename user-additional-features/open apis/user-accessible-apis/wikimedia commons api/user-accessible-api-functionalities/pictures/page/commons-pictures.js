// Wikimedia Commons pictures: the search box under ＋ Add → Online libraries (an open API of its own, 2026-12-03).
// ---- Wikimedia Commons (Catalog → Images): free pictures and SVG drawings, saved
// into your images with their licence and credit. Only free-to-use licences; SVGs are kept as code.
const CM = { q: "", type: libDefault("cm", "type"), shape: libDefault("cm", "shape"), license: libDefault("cm", "license"), logos: libDefault("cm", "logos"), tags: "", offsets: [0], next: null, results: null, hidden: 0, busy: false, error: "",
  quality: libDefault("cm", "quality"), minw: "", minh: "", cat: "", deep: libDefault("cm", "deep"), depicts: "", depictsName: "", depictsList: [], plain: true, not: "", note: "", searched: "", bare: libDefault("cm", "bare") };
function commonsBox() {
  return srcFrame("cm", { title: "🔎 Wikimedia Commons: free pictures &amp; SVG drawings", about: help("wikimedia-commons-pictures.search"), site: outLink(S.config?.commons_site), results: cmResults(), body: `${srcQuery("cm", CM.q, "e.g. moon, rocket, village house, cartoon cat", `${libPick("cm", "type", "cm-type", CM.type)}
      ${libPick("cm", "shape", "cm-shape", CM.shape)}
      ${libPick("cm", "license", "cm-lic", CM.license)}
      ${libTickBox("cm", "logos", "cm-logos", CM.logos)}`)}
    ${srcMore([CM.quality, CM.minw, CM.minh, CM.cat, CM.depicts, CM.not, CM.bare], `
        <label>${libLabel("cm", "bare")}</label>${libTickBox("cm", "bare", "cm-bare", CM.bare)}
        <label>${libLabel("cm", "quality")}</label>${libPick("cm", "quality", "cm-quality", CM.quality)}
        <label>At least</label><span class="row" style="gap:6px"><input class="cm-minw" type="number" min="0" max="99999" placeholder="width" value="${esc(CM.minw)}" style="width:90px"> × <input class="cm-minh" type="number" min="0" max="99999" placeholder="height" value="${esc(CM.minh)}" style="width:90px"> px
          <button type="button" class="ghost small cm-bgpreset" data-tip="Big enough for a 9:16 background: at least 1900 px high, a photo, quality images">Background preset</button></span>
        <label>Category</label><span class="row" style="gap:6px;flex-wrap:wrap"><input class="cm-cat" placeholder="e.g. Moon drawings" value="${esc(CM.cat)}" style="flex:1;min-width:160px">
          ${libTickBox("cm", "deep", "cm-deep", CM.deep)}</span>
        <label>Shows</label><span class="row" style="gap:6px;flex-wrap:wrap"><input class="cm-dep-q" placeholder="what the picture shows, e.g. cat" value="${esc(CM.depictsName)}" style="flex:1;min-width:160px">
          <button type="button" class="ghost small cm-dep-find" data-tip="Find it on Wikidata, then pick the right one">Find</button>
          <select class="cm-dep" style="width:auto"><option value="">Anything</option>${CM.depictsList.map((x) => `<option value="${esc(x.id)}" ${CM.depicts === x.id ? "selected" : ""}>${esc(x.label)}${x.description ? ` (${esc(short(x.description, 40))})` : ""}</option>`).join("")}${CM.depicts && !CM.depictsList.some((x) => x.id === CM.depicts) ? `<option value="${esc(CM.depicts)}" selected>${esc(CM.depicts)}</option>` : ""}</select></span>
        <label>Leave out</label><span class="row" style="gap:6px;flex-wrap:wrap"><label class="check" style="margin:0"><input type="checkbox" class="cm-plain" ${CM.plain ? "checked" : ""}> diagrams, maps, charts and logos</label>
          <input class="cm-not" placeholder="other words, with commas" value="${esc(CM.not)}" style="flex:1;min-width:140px"></span>`)}
    ${srcTags("cm", CM.tags)}` });
}
function cmResults() {
  const top = srcStates(CM, `Searching Wikimedia Commons…${CM.bare ? " (and checking which have no background)" : ""}`);
  if (top) return top;
  const saved = new Set((S.images || []).map((x) => x.commons_title).filter(Boolean));
  return `<div class="muted" style="font-size:var(--size-small);margin:8px 0">${CM.results.length} shown${CM.hidden ? ` · ${CM.hidden} left out (licence${CM.bare ? ", shape or background" : " or shape"})` : ""}${CM.note && !/with a background/.test(CM.note) ? ` · ${esc(CM.note)}` : ""}</div>
    ${CM.results.length ? `<div class="cm-grid">${CM.results.map((x) => `<div class="cm-card ${x.mime === "image/svg+xml" ? "is-svg" : ""}" data-cm="${esc(x.title)}">
      <a href="${safeHref(x.landing)}" target="_blank" rel="noopener" class="cm-pic" data-tip="Open its page on Commons"><img src="${esc(x.thumb)}" alt="" loading="lazy" referrerpolicy="no-referrer"></a>
      <div class="cm-body"><div class="cm-name" data-tip="${esc([x.name, x.description, (x.categories || []).length ? "Categories: " + x.categories.join(", ") : ""].filter(Boolean).join(" · "))}">${esc(x.name)}</div>
        <div class="muted cm-sub">${x.mime === "image/svg+xml" ? "SVG" : x.mime === "image/png" ? "PNG" : "JPEG"} · ${x.width}×${x.height}${x.creator ? ` · ${esc(x.creator)}` : ""}</div>
        ${bareBadge(x) ? `<div class="cm-sub">${bareBadge(x)}</div>` : ""}
        <div class="row" style="gap:4px;margin-top:auto">${srcLicence(x, x.license_url || x.landing, x.safe ? (x.license === "by" ? "Free to use; credit the author (the credit line is kept)" : "Free to use, no credit needed") : x.warning, cmLicence(x))}
          <span class="grow"></span>${srcSave(saved.has(x.title), "cm")}</div></div></div>`).join("")}</div>`
      : nothingFound(`${CM.type === "svg" ? ", or another kind of file" : ""}${CM.license === "free" || CM.license === "all" ? "" : ", or another licence"}`)}
    ${srcPager("cm", CM.offsets.length > 1, CM.next != null, true)}`;
}
function wireCommons() {
  const box = $("#cm-box");
  if (!box) return;
  wireTagEditors($(".cm-tags", box));
  $("[name=cm_tags]", box).addEventListener("input", (e) => { CM.tags = e.target.value; });
  sourceSearch({ st: CM, box, pre: "cm", draw: cmResults, paging: ["offsets", 0], url: "/api/commons/search",
    read: () => { CM.q = $(".cm-q", box).value.trim(); CM.type = $(".cm-type", box).value; CM.shape = $(".cm-shape", box).value; CM.license = $(".cm-lic", box).value; CM.logos = $(".cm-logos", box).checked;
      Object.assign(CM, { quality: $(".cm-quality", box).value, minw: $(".cm-minw", box).value.trim(), minh: $(".cm-minh", box).value.trim(), cat: $(".cm-cat", box).value.trim(),
        deep: $(".cm-deep", box).checked, depicts: $(".cm-dep", box).value, plain: $(".cm-plain", box).checked, not: $(".cm-not", box).value.trim(), bare: $(".cm-bare", box).checked }); },
    params: (offset) => ({ q: CM.q, type: CM.type, shape: CM.shape, license: CM.license, offset: String(offset), ...(CM.logos ? { logos: "1" } : {}),
      ...(CM.quality ? { quality: CM.quality } : {}), ...(CM.minw ? { minw: CM.minw } : {}), ...(CM.minh ? { minh: CM.minh } : {}), ...(CM.cat ? { cat: CM.cat } : {}),
      ...(CM.cat && CM.deep ? { deep: "1" } : {}), ...(CM.depicts ? { depicts: CM.depicts } : {}), ...(CM.plain ? { plain: "1" } : {}), ...(CM.not ? { not: CM.not } : {}), ...(CM.bare ? { transparent: "1" } : {}) }),
    take: (d) => ({ results: d.results, hidden: d.hidden, next: d.next, note: d.note || "", searched: d.searched || "" }),
    card: [".cm-card", (card) => CM.results.find((y) => y.title === card.dataset.cm)],
    save: { ask: (x) => `“${x.name}” is ${cmLicence(x)}: ${x.warning}\n\nSave it anyway? Only if that's fine for how you'll use it.`,
      send: (x) => call("POST", "commons/save", { title: x.title, tags: CM.tags, q: CM.q, ...(x.safe ? {} : { allow: true }) }),
      done: (d, x) => toast(d.existing ? "Already in your images" : `Saved “${d.image.name}” to your images${d.image.kind === "svg" ? " (as SVG code)" : ""}${x.license === "by" || x.license === "by-sa" ? ", credit line kept" : ""}`) } });
  $(".cm-bgpreset", box).onclick = () => { $(".cm-minh", box).value = 1900; $(".cm-quality", box).value = "quality"; $(".cm-type", box).value = "photo"; $(".cm-shape", box).value = "tall"; };
  const findDepicts = async () => {   // Wikidata items by that name: pick the one meant
    const w = $(".cm-dep-q", box).value.trim(); if (!w) return;
    const r = await fetch("/api/commons/depicts?" + new URLSearchParams({ q: w })), d = await r.json().catch(() => ({}));
    if (!r.ok) return toast(d.error || "Couldn't look it up");
    CM.depictsName = w; CM.depictsList = d.results || [];
    const sel = $(".cm-dep", box);
    sel.innerHTML = `<option value="">Anything</option>${CM.depictsList.map((x) => `<option value="${esc(x.id)}">${esc(x.label)}${x.description ? ` (${esc(short(x.description, 40))})` : ""}</option>`).join("")}`;
    sel.value = "";   // never picked for you: Wikidata's matches are loose (an exact name can be an obscure item)
    if (CM.depictsList.length) { sel.focus(); sel.showPicker?.(); }
    toast(CM.depictsList.length ? `Found ${CM.depictsList.length}: pick the one you mean in the list` : "Nothing found by that name");
  };
  $(".cm-dep-find", box).onclick = findDepicts;
  $(".cm-dep-q", box).onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); findDepicts(); } };
}

ADDONS["wikimedia-commons-pictures"] = { libraries: [
  { kind: "images", key: "commons", order: 1, icon: "🏛", name: "Wikimedia Commons", what: "Free pictures and SVG drawings", box: commonsBox, wire: wireCommons },
] };

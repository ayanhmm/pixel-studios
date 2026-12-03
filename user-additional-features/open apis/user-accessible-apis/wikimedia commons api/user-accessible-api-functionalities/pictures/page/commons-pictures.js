// Wikimedia Commons pictures: the search box under ＋ Add → Online libraries (an open API of its own, 2026-12-03).
// ---- Wikimedia Commons (Catalog → Images): free pictures and SVG drawings, saved
// into your images with their licence and credit. Only free-to-use licences; SVGs are kept as code.
const CM = { q: "", type: "svg", shape: "any", license: "free", logos: false, tags: "", offsets: [0], next: null, results: null, hidden: 0, busy: false, error: "",
  quality: "", minw: "", minh: "", cat: "", deep: false, depicts: "", depictsName: "", depictsList: [], plain: true, not: "", note: "", searched: "", bare: false };
function commonsBox() {
  return `<div class="card" id="cm-box"><div class="row between"><div class="row" style="gap:6px"><h3>🔎 Wikimedia Commons: free pictures &amp; SVG drawings</h3>${help("Wikimedia Commons is the free media library behind Wikipedia: over 100 million pictures, photos and SVG drawings. Search it here and save what you need into your images, with its licence, author and credit line kept beside it. Only free-to-use licences are shown: CC0 and public domain (no credit needed) and CC BY (credit the author; the credit line is kept). The Licence list narrows it (no credit needed, CC0 only, CC BY only…); share-alike (CC BY-SA) and files that look like a brand's logo (Logos too) only when you choose them, and saving one asks first. Everything you save is tagged “wikimedia commons”. SVGs are saved as their code, so they stay sharp, can be tagged as characters, places or things, and a drawn character can be rigged.")}</div>
      <a href="https://commons.wikimedia.org" target="_blank" rel="noopener" class="small">commons.wikimedia.org ↗</a></div>
    <div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap">
      <input type="search" class="cm-q" value="${esc(CM.q)}" placeholder="e.g. moon, rocket, village house, cartoon cat" style="flex:1;min-width:200px" data-nodirty>
      <select class="cm-type" style="width:auto" data-tip="What kind of file">${[["svg", "SVG drawings"], ["png", "PNG pictures"], ["photo", "Photos (JPEG)"], ["any", "Any picture"]].map(([k, l]) => `<option value="${k}" ${CM.type === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <select class="cm-shape" style="width:auto" data-tip="Its shape: tall ones fit 9:16 backgrounds">${[["any", "Any shape"], ["tall", "Tall (for 9:16)"], ["wide", "Wide"], ["square", "Square-ish"]].map(([k, l]) => `<option value="${k}" ${CM.shape === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <select class="cm-lic" style="width:auto" data-tip="Which licences to show. Only free-to-use ones are ever offered; share-alike is marked and asks before saving.">${[["free", "Free to use (CC0, public domain, CC BY)"], ["nocredit", "No credit needed (CC0, public domain)"], ["cc0", "CC0 only"], ["pd", "Public domain only"], ["by", "CC BY only (credit kept)"], ["by-sa", "Share-alike only (CC BY-SA)"], ["all", "All free, with share-alike"]].map(([k, l]) => `<option value="${k}" ${CM.license === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <label class="check" style="margin:0" data-tip="Also show files that look like a brand's logo: a logo can be a trademark even when the file is free. They're marked, and saving one asks first."><input type="checkbox" class="cm-logos" ${CM.logos ? "checked" : ""}> Logos too</label>
      <button type="button" class="cm-go">Search</button></div>
    <details class="clip-prompt src-more"><summary>More filters${moreCount([CM.quality, CM.minw, CM.minh, CM.cat, CM.depicts, CM.not, CM.bare])}</summary>
      <div class="src-grid">
        <label>For props</label><label class="check" style="margin:0" data-tip="Only pictures without a background, to use as a scene's thing or character: SVG drawings, and PNGs whose edges are see-through (each is checked once; a slower search)"><input type="checkbox" class="cm-bare" ${CM.bare ? "checked" : ""}> Background-less only</label>
        <label>Quality</label><select class="cm-quality" data-tip="Pictures Commons' community has judged good">${[["", "Any"], ["quality", "Quality images"], ["featured", "Featured pictures (the very best)"]].map(([k, l]) => `<option value="${k}" ${CM.quality === k ? "selected" : ""}>${l}</option>`).join("")}</select>
        <label>At least</label><span class="row" style="gap:6px"><input class="cm-minw" type="number" min="0" max="99999" placeholder="width" value="${esc(CM.minw)}" style="width:90px"> × <input class="cm-minh" type="number" min="0" max="99999" placeholder="height" value="${esc(CM.minh)}" style="width:90px"> px
          <button type="button" class="ghost small cm-bgpreset" data-tip="Big enough for a 9:16 background: at least 1900 px high, a photo, quality images">Background preset</button></span>
        <label>Category</label><span class="row" style="gap:6px;flex-wrap:wrap"><input class="cm-cat" placeholder="e.g. Moon drawings" value="${esc(CM.cat)}" style="flex:1;min-width:160px">
          <label class="check" style="margin:0" data-tip="Its sub-categories too (a very big tree falls back to the category alone)"><input type="checkbox" class="cm-deep" ${CM.deep ? "checked" : ""}> and its sub-categories</label></span>
        <label>Shows</label><span class="row" style="gap:6px;flex-wrap:wrap"><input class="cm-dep-q" placeholder="what the picture shows, e.g. cat" value="${esc(CM.depictsName)}" style="flex:1;min-width:160px">
          <button type="button" class="ghost small cm-dep-find" data-tip="Find it on Wikidata, then pick the right one">Find</button>
          <select class="cm-dep" style="width:auto"><option value="">Anything</option>${CM.depictsList.map((x) => `<option value="${esc(x.id)}" ${CM.depicts === x.id ? "selected" : ""}>${esc(x.label)}${x.description ? ` (${esc(short(x.description, 40))})` : ""}</option>`).join("")}${CM.depicts && !CM.depictsList.some((x) => x.id === CM.depicts) ? `<option value="${esc(CM.depicts)}" selected>${esc(CM.depicts)}</option>` : ""}</select></span>
        <label>Leave out</label><span class="row" style="gap:6px;flex-wrap:wrap"><label class="check" style="margin:0"><input type="checkbox" class="cm-plain" ${CM.plain ? "checked" : ""}> diagrams, maps, charts and logos</label>
          <input class="cm-not" placeholder="other words, with commas" value="${esc(CM.not)}" style="flex:1;min-width:140px"></span>
      </div></details>
    <div class="row" style="gap:8px;margin-top:8px;align-items:flex-start"><span class="muted" style="font-size:12px;padding-top:6px;white-space:nowrap">Tags for what you save</span><div class="grow cm-tags">${tagEditor("cm_tags", CM.tags)}</div></div>
    <div class="cm-res">${cmResults()}</div></div>`;
}
function cmResults() {
  const top = srcStates(CM, `Searching Wikimedia Commons…${CM.bare ? " (and checking which have no background)" : ""}`);
  if (top) return top;
  const saved = new Set((S.images || []).map((x) => x.commons_title).filter(Boolean));
  return `<div class="muted" style="font-size:12px;margin:8px 0">${CM.results.length} shown${CM.hidden ? ` · ${CM.hidden} left out (licence${CM.bare ? ", shape or background" : " or shape"})` : ""}${CM.note && !/with a background/.test(CM.note) ? ` · ${esc(CM.note)}` : ""}</div>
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

// ambientCG materials: the search box under Catalog → Images → Online libraries (an open API of its own, 2026-12-27).
// Free surface materials (all CC0): search with previews, see how big a material's 1K JPG download is, and save the one
// you pick into your images, tagged "surface material" and "ambientcg", with its maps, source and licence. The 3D player's
// Surface → Made of lists it under Yours. Searched and saved by the studio (GET ambientcg/materials/search, POST ambientcg/materials/save).
const AC = { q: "", tags: "", page: 1, pages: 0, count: 0, results: null, busy: false, error: "" };
function acBox() {
  return srcFrame("ac", { title: "ambientCG: free surface materials", about: help("ambientCG shares surface materials (wood, stone, metal, fabric, ground…) that anyone may use for anything (CC0, no credit needed). Saving one downloads only that material, at 1K in JPG, and keeps only the maps the 3D player uses: its colour, height, shine, corner shading and metal. Use it in a 3D prop, 3D words or a smooth world: Surface → Made of → Yours."),
    body: `${srcQuery("ac", AC.q, "e.g. wood, brick, rusty metal, moss", "")}
    ${srcTags("ac", AC.tags)}`, results: acResults() });
}
function acResults() {
  const top = srcStates(AC, "Searching ambientCG…");
  if (top) return top;
  const saved = new Set((S.images || []).map((x) => x.ambientcg_id).filter(Boolean));
  return `<div class="muted" style="font-size:var(--size-small);margin:8px 0">${AC.count} found · page ${AC.page} of ${AC.pages || 1}</div>
    ${AC.results.length ? `<div class="cm-grid">${AC.results.map((x) => `<div class="cm-card" data-ac="${esc(x.id)}">
      <a href="${safeHref(x.landing || "#")}" target="_blank" rel="noopener" class="cm-pic" data-tip="Open its page on ambientCG"><img src="${esc(x.thumb)}" alt="" loading="lazy" referrerpolicy="no-referrer"></a>
      <div class="cm-body"><div class="cm-name" data-tip="${esc([x.title, (x.tags || []).join(", ")].filter(Boolean).join(" · "))}">${esc(x.title)}</div>
        <div class="muted cm-sub">${x.has_download ? `1K JPG${x.size_text ? ` · ${esc(x.size_text)} to download` : ""}` : "no 1K JPG download"}${x.category ? ` · ${esc(x.category)}` : ""}</div>
        <div class="row" style="gap:4px;margin-top:auto">${srcLicence({ safe: true }, x.license_url || "#", "Free to use for anything, no credit needed", "CC0")}
          <span class="grow"></span>${x.has_download ? srcSave(saved.has(x.id), "ac") : ""}</div></div></div>`).join("")}</div>`
      : nothingFound("")}
    ${srcPager("ac", AC.page > 1, AC.page < (AC.pages || 1))}`;
}
function wireAc() {
  const box = $("#ac-box");
  if (!box) return;
  wireTagEditors($(".ac-tags", box));
  $("[name=ac_tags]", box).addEventListener("input", (e) => { AC.tags = e.target.value; });
  sourceSearch({ st: AC, box, pre: "ac", draw: acResults, paging: "page", url: "/api/ambientcg/materials/search",
    read: () => Object.assign(AC, { q: $(".ac-q", box).value.trim() }),
    params: (page) => ({ q: AC.q, page: String(page) }),
    take: (d) => ({ results: d.results.map((x) => ({ ...x, safe: true })), count: d.count, pages: d.pages }),
    card: [".cm-card", (card) => AC.results.find((y) => y.id === card.dataset.ac)],
    save: { busy: (x) => x.size_text ? `Downloading ${x.size_text}…` : "Downloading…",
      send: (x) => call("POST", "ambientcg/materials/save", { id: x.id, tags: AC.tags }),
      done: (d) => toast(d.existing ? "Already in your images" : `Saved “${d.image.name}” as a surface material (${(d.maps || []).length} maps)`) } });
}

ADDONS["ambientcg-materials"] = { libraries: [
  { kind: "images", key: "ambientcg", order: 6, icon: "🧱", name: "ambientCG", what: "Free surface materials for 3D (CC0)", box: acBox, wire: wireAc },
] };

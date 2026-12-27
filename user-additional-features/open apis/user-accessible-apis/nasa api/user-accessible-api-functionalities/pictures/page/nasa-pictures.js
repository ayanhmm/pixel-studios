// NASA pictures: the search box under ＋ Add → Online libraries (an open API of its own, 2026-12-27).
const NAP = { q: "", shape: "any", rights: "nasa", from: "", to: "", tags: "", page: 1, pages: 0, count: 0, hidden: 0, results: null, busy: false, error: "" };
function nasaPicturesBox() {
  return srcFrame("nap", { title: "NASA: free pictures", about: help(`NASA's Image and Video Library: planets, nebulae, rockets, astronauts, the Earth from space, old missions. No account or key. The copy downloaded is the smallest that still fills a screen, so a huge original is never fetched when a ready one will do. ${NASA_ABOUT}`), site: outLink(S.config?.nasa_site), results: napResults(),
    body: `${srcQuery("nap", NAP.q, "e.g. nebula, moon landing, saturn, earth at night", nasaFilters("nap", NAP))}${nasaYears("nap", NAP)}${srcTags("nap", NAP.tags)}` });
}
function napResults() {
  const saved = new Set((S.images || []).map((x) => x.nasa_id).filter(Boolean));
  return nasaResults("nap", NAP, (x) => [x.width ? `${x.width}×${x.height}` : "", x.size ? fmtBytes(x.size) : ""].filter(Boolean).join(" · "), () => "", (x) => srcSave(saved.has(x.id), "nap"));
}
function wireNasaPictures() {
  const box = $("#nap-box");
  if (!box) return;
  wireTagEditors($(".nap-tags", box));
  $("[name=nap_tags]", box).addEventListener("input", (e) => { NAP.tags = e.target.value; });
  sourceSearch({ st: NAP, box, pre: "nap", draw: napResults, paging: "page", url: "/api/nasa/pictures/search",
    read: () => nasaRead("nap", NAP, box), params: (page) => nasaParams(NAP, page), take: nasaTake,
    card: ["[data-nasa]", (card) => NAP.results.find((y) => y.id === card.dataset.nasa)],
    save: { ask: nasaAsk, send: (x) => call("POST", "nasa/pictures/save", { id: x.id, tags: NAP.tags, q: NAP.q, ...(x.safe ? {} : { allow: true }) }),
      done: (d) => toast(d.existing ? "Already in your images" : `Saved “${d.image.name}” to your images, credit line kept`) } });
}

ADDONS["nasa-pictures"] = { libraries: [
  { kind: "images", key: "nasa", order: 4, icon: "🪐", name: "NASA", what: "Free pictures of space, the Earth and missions", box: nasaPicturesBox, wire: wireNasaPictures },
] };

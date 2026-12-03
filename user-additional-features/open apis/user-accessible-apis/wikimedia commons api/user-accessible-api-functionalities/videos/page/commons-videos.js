// Wikimedia Commons videos: the search box under ＋ Add → Online libraries (an open API of its own, 2026-12-03).
// Wikimedia Commons videos (a pop-up from Catalog → Videos): search, then Save at the quality chosen.
const VC = { q: "", license: "free", shape: "any", tags: "", offsets: [0], next: null, results: null, hidden: 0, busy: false, error: "" };
function commonsVideoBox() {
  return `<div class="card" id="cv-box"><div class="row between"><div class="row" style="gap:6px"><h3>🔎 Wikimedia Commons: free videos</h3>${help("Free videos from Wikimedia Commons (time-lapses, clouds, the sea, space, cities, old films), with their licence, author and credit line kept. Only free-to-use licences are shown (CC0, public domain, CC BY; share-alike when you choose it, and saving one asks first). Each is saved at the quality chosen: Commons' own smaller copy is downloaded when it's enough, so a 480p background never downloads a 4K file. Saved videos are tagged “wikimedia commons” and play without sound.")}</div>
      <a href="https://commons.wikimedia.org/wiki/Category:Videos" target="_blank" rel="noopener" class="small">commons.wikimedia.org ↗</a></div>
    <div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap">
      <input type="search" class="cv-q" value="${esc(VC.q)}" placeholder="e.g. clouds timelapse, ocean waves, night sky, city traffic" style="flex:1;min-width:200px" data-nodirty>
      <select class="cv-shape" style="width:auto" data-tip="Its shape: most are wide; a scene crops it to fill">${[["any", "Any shape"], ["tall", "Tall (for 9:16)"], ["wide", "Wide"]].map(([k, l]) => `<option value="${k}" ${VC.shape === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <select class="cv-lic" style="width:auto">${[["free", "Free to use (CC0, public domain, CC BY)"], ["nocredit", "No credit needed (CC0, public domain)"], ["all", "All free, with share-alike"]].map(([k, l]) => `<option value="${k}" ${VC.license === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <button type="button" class="cv-go">Search</button></div>
    <div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap"><span class="muted" style="font-size:12px">Save at</span>${qualitySelect("cv-quality", VQ.quality, "Its short side at most this: 480 or 720 is plenty for a background")}${spanFields("cv")}</div>
    <div class="row" style="gap:8px;margin-top:8px;align-items:flex-start"><span class="muted" style="font-size:12px;padding-top:6px;white-space:nowrap">Tags for what you save</span><div class="grow cv-tags">${tagEditor("cv_tags", VC.tags)}</div></div>
    <div class="cv-res">${cvResults()}</div></div>`;
}
function cvResults() {
  const top = srcStates(VC, "Searching Wikimedia Commons…");
  if (top) return top;
  const saved = new Set((S.videos || []).map((x) => x.commons_title).filter(Boolean));
  return `<div class="muted" style="font-size:12px;margin:8px 0">${VC.results.length} shown${VC.hidden ? ` · ${VC.hidden} left out (licence or shape)` : ""}</div>
    ${VC.results.length ? `<div class="cm-grid">${VC.results.map((x) => `<div class="cm-card" data-cv="${esc(x.title)}">
      <a href="${safeHref(x.landing)}" target="_blank" rel="noopener" class="cm-pic" data-tip="Open its page on Commons"><img src="${esc(x.thumb)}" alt="" loading="lazy" referrerpolicy="no-referrer"></a>
      <div class="cm-body"><div class="cm-name" data-tip="${esc([x.name, x.description].filter(Boolean).join(" · "))}">${esc(x.name)}</div>
        <div class="muted cm-sub">${secs(x.duration)} s · ${x.width}×${x.height} · ${esc(fmtBytes(x.size))} original${x.creator ? ` · ${esc(x.creator)}` : ""}</div>
        <div class="muted cm-sub" data-tip="The sizes Commons has ready (short side): the smallest one that's at least the quality chosen is downloaded">ready at ${esc((x.sizes || []).map((s) => s + "p").join(", ") || "its own size")}</div>
        <div class="row" style="gap:4px;margin-top:auto">${srcLicence(x, x.license_url || x.landing, x.safe ? (x.license === "by" ? "Free to use; credit the author (the credit line is kept)" : "Free to use, no credit needed") : x.warning, cmLicence(x))}
          <span class="grow"></span>${saved.has(x.title) ? `<span class="badge ready" data-tip="Saved before (Save again keeps another copy at another quality or part)">saved</span>` : ""}<button type="button" class="small cv-save">Save</button></div></div></div>`).join("")}</div>`
      : nothingFound(VC.license === "nocredit" ? ", or another licence" : "")}
    ${srcPager("cv", VC.offsets.length > 1, VC.next != null, true)}`;
}
function wireCommonsVideo() {
  const box = $("#cv-box");
  if (!box) return;
  wireTagEditors($(".cv-tags", box));
  $("[name=cv_tags]", box).addEventListener("input", (e) => { VC.tags = e.target.value; });
  $(".cv-quality", box).onchange = (e) => { VQ.quality = e.target.value; };
  sourceSearch({ st: VC, box, pre: "cv", draw: cvResults, paging: ["offsets", 0], url: "/api/commons/search",
    read: () => { VC.q = $(".cv-q", box).value.trim(); VC.shape = $(".cv-shape", box).value; VC.license = $(".cv-lic", box).value; },
    params: (offset) => ({ q: VC.q, type: "video", shape: VC.shape, license: VC.license, offset: String(offset) }),
    take: (d) => ({ results: d.results, hidden: d.hidden, next: d.next }),
    card: ["[data-cv]", (card) => VC.results.find((y) => y.title === card.dataset.cv)],
    save: { keep: true, ask: (x) => `“${x.name}” is ${cmLicence(x)}: ${x.warning}\n\nSave it anyway? Only if that's fine for how you'll use it.`,
      busy: () => `Saving at ${vqName(VQ.quality)}…`,
      send: (x) => { const span = readSpan(box, "cv");
        return call("POST", "videos/commons", { title: x.title, quality: VQ.quality, q: VC.q, ...Object.fromEntries(Object.entries(span).map(([k, v]) => [k, Number(v)])), tags: VC.tags, ...(x.safe ? {} : { allow: true }) }); },
      done: (d, x) => toast(d.existing ? "Already in your videos at that quality" : `Saved “${d.video.name}” to your videos at ${vqName(d.video.quality)} (${fmtBytes(d.video.size)})${x.license === "by" || x.license === "by-sa" ? ", credit line kept" : ""}`) } });
}

ADDONS["wikimedia-commons-videos"] = { libraries: [
  { kind: "videos", key: "commonsv", order: 1, icon: "🎬", name: "Wikimedia Commons", what: "Free videos (time-lapses, nature, space, cities)", box: commonsVideoBox, wire: wireCommonsVideo },
] };

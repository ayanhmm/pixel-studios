// LottieFiles: an open API of its own (2026-12-03). Its search box for animations, listed under ＋ Add → Online libraries. Playing saved ones is the studio's.
// The shared search box (sourceSearch and its pieces) is the studio's.
// ---- LottieFiles: free animations made by animators (Catalog → Images). A saved one is a picture (its still) plus its
// animation file, and plays as a scene's thing. Searched and saved by the studio (GET lottie/search, POST lottie/save).
const LT = { q: "", sort: "best", ui: false, brands: false, tags: "", afters: [""], next: null, results: null, hidden: 0, busy: false, error: "", maxkb: "", minfps: "", creator: "" };
function lottieBox() {
  return `<div class="card" id="lt-box"><div class="row between"><div class="row" style="gap:6px"><h3>🎞 LottieFiles: free animations</h3>${help("LottieFiles holds thousands of small vector animations made by real animators: a walking elephant, a spinning planet, a launching rocket. Search it here and save what you need into your images: it's kept as a picture (its still) plus its animation, and plays as a scene's thing in previews and in videos made on this Mac. Free ones use the Lottie Simple License: free for commercial use and changes, credit not required (a credit line is kept anyway); the animation itself can't be resold. Hidden unless you ask: user-interface animations (loaders, buttons…) and ones that look like a brand, logo or famous character, since a file is only as safe as whoever uploaded it. Saving one of those asks first. Everything you save is tagged “lottiefiles” and “animated”. Search is fuzzy: only the first results are usually on-topic.")}</div>
      <a href="https://lottiefiles.com" target="_blank" rel="noopener" class="small">lottiefiles.com ↗</a></div>
    <div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap">
      <input type="search" class="lt-q" value="${esc(LT.q)}" placeholder="e.g. tiger, rocket, atom, octopus" style="flex:1;min-width:200px" data-nodirty>
      <select class="lt-sort" style="width:auto" data-tip="The order of the results on this page">${[["best", "Best match"], ["downloads", "Most downloaded"], ["likes", "Most liked"]].map(([k, l]) => `<option value="${k}" ${LT.sort === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <label class="check" style="margin:0" data-tip="Also show user-interface animations: loaders, spinners, buttons, ticks, progress bars."><input type="checkbox" class="lt-ui" ${LT.ui ? "checked" : ""}> UI animations too</label>
      <label class="check" style="margin:0" data-tip="Also show ones that look like a brand, logo or famous character. They're marked, and saving one asks first."><input type="checkbox" class="lt-brands" ${LT.brands ? "checked" : ""}> Brands too</label>
      <button type="button" class="lt-go">Search</button></div>
    <details class="clip-prompt src-more"><summary>More filters${moreCount([LT.maxkb, LT.minfps, LT.creator])}</summary>
      <div class="src-grid">
        <label>File size</label><select class="lt-max" style="width:auto" data-tip="Smaller files load and render faster">${[["", "Up to 3 MB"], ["1024", "Up to 1 MB"], ["300", "Up to 300 KB"], ["100", "Up to 100 KB"]].map(([k, l]) => `<option value="${k}" ${LT.maxkb === k ? "selected" : ""}>${l}</option>`).join("")}</select>
        <label>Smoothness</label><select class="lt-fps" style="width:auto">${[["", "Any"], ["24", "24 frames a second or more"], ["30", "30 or more"], ["60", "60 (very smooth)"]].map(([k, l]) => `<option value="${k}" ${LT.minfps === k ? "selected" : ""}>${l}</option>`).join("")}</select>
        <label>Animator</label><span class="row" style="gap:6px"><input class="lt-creator" placeholder="only this animator's (username), for one style" value="${esc(LT.creator)}" style="flex:1;min-width:180px"></span>
      </div><div class="muted" style="font-size:11px;margin-top:4px">LottieFiles' search takes only words, so these are worked out by the studio from the results (fewer may be shown).</div></details>
    <div class="row" style="gap:8px;margin-top:8px;align-items:flex-start"><span class="muted" style="font-size:12px;padding-top:6px;white-space:nowrap">Tags for what you save</span><div class="grow lt-tags">${tagEditor("lt_tags", LT.tags)}</div></div>
    <div class="lt-res">${ltResults()}</div></div>`;
}
const kb = (n) => n > 1e6 ? `${(n / 1e6).toFixed(1)} MB` : `${Math.max(1, Math.round(n / 1e3))} KB`;
function ltResults() {
  const top = srcStates(LT, "Searching LottieFiles…");
  if (top) return top;
  const saved = new Set((S.images || []).map((x) => x.lottie_id).filter(Boolean).map(String));
  return `<div class="muted" style="font-size:12px;margin:8px 0">${LT.results.length} shown${LT.hidden ? ` · ${LT.hidden} left out (user-interface, brands, or by the size, smoothness or animator filters)` : ""}</div>
    ${LT.results.length ? `<div class="cm-grid">${LT.results.map((x) => `<div class="cm-card" data-lt="${esc(String(x.id))}">
      <a href="${safeHref(x.landing)}" target="_blank" rel="noopener" class="cm-pic" data-tip="Open its page on LottieFiles"><img src="${esc(x.gif || x.thumb)}" alt="" loading="lazy" referrerpolicy="no-referrer"></a>
      <div class="cm-body"><div class="cm-name" data-tip="${esc(x.name)}">${esc(x.name)}</div>
        <div class="muted cm-sub">${x.size ? kb(x.size) : ""}${x.fps ? ` · ${Math.round(x.fps)} fps` : ""}${x.downloads ? ` · ⬇ ${x.downloads}` : ""}${x.likes ? ` · ♥ ${x.likes}` : ""}</div>
        ${x.creator ? `<div class="muted cm-sub">by ${esc(x.creator)}${x.creator_username ? ` · <a href="#" class="lt-only" data-creator="${esc(x.creator_username)}" data-tip="Search only this animator's work, for one style">only theirs</a>` : ""}</div>` : ""}
        <div class="row" style="gap:4px;margin-top:auto">${srcLicence(x, x.license_url, x.safe ? "Free to use in your videos, credit not required (a credit line is kept). Not to be resold as an animation." : x.warning, "Lottie licence")}
          ${x.ui ? `<span class="badge" data-tip="Looks like a user-interface animation">UI</span>` : ""}
          <span class="grow"></span>${srcSave(saved.has(String(x.id)), "lt")}</div></div></div>`).join("")}</div>`
      : emptyBox("Nothing found. Try other or simpler words (one animal or object works best).")}
    ${srcPager("lt", LT.afters.length > 1, LT.next, true)}`;
}
function wireLottie() {
  const box = $("#lt-box");
  if (!box) return;
  wireTagEditors($(".lt-tags", box));
  $("[name=lt_tags]", box).addEventListener("input", (e) => { LT.tags = e.target.value; });
  sourceSearch({ st: LT, box, pre: "lt", draw: ltResults, paging: ["afters", ""], url: "/api/lottie/search",
    read: () => { LT.q = $(".lt-q", box).value.trim(); LT.sort = $(".lt-sort", box).value; LT.ui = $(".lt-ui", box).checked; LT.brands = $(".lt-brands", box).checked;
      Object.assign(LT, { maxkb: $(".lt-max", box).value, minfps: $(".lt-fps", box).value, creator: $(".lt-creator", box).value.trim() }); },
    params: (after) => ({ q: LT.q, sort: LT.sort, ...(after ? { after } : {}), ...(LT.ui ? { ui: "1" } : {}), ...(LT.brands ? { brands: "1" } : {}),
      ...(LT.maxkb ? { maxkb: LT.maxkb } : {}), ...(LT.minfps ? { minfps: LT.minfps } : {}), ...(LT.creator ? { creator: LT.creator } : {}) }),
    take: (d) => ({ results: d.results, hidden: d.hidden, next: d.next }),
    rows: ({ restart }) => $$(".lt-only", box).forEach((a) => a.onclick = (e) => { e.preventDefault(); $(".lt-creator", box).value = a.dataset.creator; box.querySelector(".src-more").open = true; restart(); }),
    card: [".cm-card", (card) => LT.results.find((y) => String(y.id) === card.dataset.lt)],
    save: { ask: (x) => `“${x.name}”: ${x.warning}\n\nSave it anyway? Only if that's fine for how you'll use it.`,
      send: (x) => call("POST", "lottie/save", { id: x.id, tags: LT.tags, q: LT.q, ...(x.safe ? {} : { allow: true }) }),
      done: (d) => {
        toast(d.existing ? "Already in your images" : `Saved “${d.image.name}” to your images as an animation, credit line kept`);
        if (!d.existing) {   // looked at across its loop now: measured for scenes, and flagged if it goes blank
          S.images = [...(S.images || []).filter((y) => y.id !== d.image.id), d.image];
          const key = "/" + d.image.url; fitOf(key);
          Promise.resolve(FIT[key]).then((f) => { if (f?.blank >= 0.25) toast(`“${d.image.name}” shows next to nothing for about ${Math.round(f.blank * 100)}% of its loop. In scenes, set Things → “Animations play” to once or still.`); });
        }
      } } });
}

ADDONS["lottiefiles-animations"] = { libraries: [
  { kind: "images", key: "lottie", order: 3, icon: "▶", name: "LottieFiles", what: "Free animations", box: lottieBox, wire: wireLottie },
] };

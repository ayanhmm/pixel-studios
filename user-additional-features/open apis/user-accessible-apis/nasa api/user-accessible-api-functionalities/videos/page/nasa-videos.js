// NASA videos: the search box under ＋ Add → Online libraries (an open API of its own, 2026-12-27).
// NASA's search doesn't say how long or how big a video is: each card asks when it comes into view, a few at a time.
const NAV = { q: "", shape: "any", rights: "nasa", from: "", to: "", tags: "", page: 1, pages: 0, count: 0, hidden: 0, results: null, busy: false, error: "" };
const navSizes = new Map(), navWaiting = [];   // a video's id → {duration, sizes: {quality: bytes}} or {error}
let navAsking = 0;
const NAV_MOST = 600 * 1024 * 1024;   // what the studio downloads at most (Videos.MAX_DOWNLOAD)
function nasaVideosBox() {
  return srcFrame("nav", { title: "NASA: free videos", about: help(`NASA's Image and Video Library: launches, spacewalks, the Earth from space, animations of planets, old missions. No account or key. Each card says how long the video is and how much is downloaded at the quality chosen: NASA keeps smaller copies, so 360p of a video whose original is 4 GB can be a few MB. Saved videos play without sound; NASA's often have music that belongs to someone else, and none of it is kept. ${NASA_ABOUT}`), site: outLink(S.config?.nasa_site), results: navResults(),
    body: `${srcQuery("nav", NAV.q, "e.g. rocket launch, earth from space, spacewalk, mars", nasaFilters("nav", NAV))}
    <div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap"><span class="muted" style="font-size:var(--size-small)">Save at</span>${qualitySelect("nav-quality", VQ.quality, "Its short side at most this: 360 or 480 is plenty for a blurred or dark background. 480p and 720p download the same copy.")}${spanFields("nav")}</div>
    ${nasaYears("nav", NAV)}${srcTags("nav", NAV.tags)}` });
}
function navSizeText(x) {
  const f = navSizes.get(x.id);
  if (!f) return "Asking how big it is…";
  const n = f.sizes?.[VQ.quality], long = f.duration ? `${secs(f.duration)} s · ` : "";
  return `${long}${!n ? "size not known" : n > NAV_MOST ? `${fmtBytes(n)} at ${vqName(VQ.quality)}: too big` : `${fmtBytes(n)} at ${vqName(VQ.quality)}`}`;
}
const navSizeTip = (x) => { const s = navSizes.get(x.id)?.sizes || {}; return Object.keys(s).length ? `What is downloaded: ${Object.keys(s).map((q) => `${vqName(q)} ${fmtBytes(s[q])}`).join(" · ")}. At most ${fmtBytes(NAV_MOST)}; what you keep is smaller.` : "NASA's library didn't say"; };
function navResults() {
  const saved = new Set((S.videos || []).map((x) => x.nasa_id).filter(Boolean));
  return nasaResults("nav", NAV, () => "", (x) => `<div class="muted cm-sub nav-size" data-tip="${esc(navSizeTip(x))}">${esc(navSizeText(x))}</div>`,
    (x) => `${saved.has(x.id) ? `<span class="badge ready" data-tip="Saved before (Save again keeps another copy at another quality or part)">saved</span>` : ""}<button type="button" class="small nav-save">Save</button>`);
}
function navShowSize(x) {
  const line = $$("#nav-box [data-nasa]").find((c) => c.dataset.nasa === x.id)?.querySelector(".nav-size");
  if (line) { line.textContent = navSizeText(x); line.dataset.tip = navSizeTip(x); }
}
function navNextSize() {
  while (navAsking < 3 && navWaiting.length) {
    const x = navWaiting.shift();
    if (navSizes.has(x.id) || !NAV.results?.includes(x)) continue;   // known, or another search since
    navAsking++;
    fetch("/api/nasa/videos/sizes?" + new URLSearchParams({ id: x.id })).then((r) => r.ok ? r.json() : { error: true }).catch(() => ({ error: true }))
      .then((d) => { navSizes.set(x.id, d); navAsking--; navShowSize(x); navNextSize(); });
  }
}
function wireNasaVideos() {
  const box = $("#nav-box");
  if (!box) return;
  wireTagEditors($(".nav-tags", box));
  $("[name=nav_tags]", box).addEventListener("input", (e) => { NAV.tags = e.target.value; });
  $(".nav-quality", box).onchange = (e) => { VQ.quality = e.target.value; (NAV.results || []).forEach(navShowSize); };
  const seen = new IntersectionObserver((all) => all.filter((e) => e.isIntersecting).forEach((e) => {
    seen.unobserve(e.target);
    const x = NAV.results?.find((y) => y.id === e.target.dataset.nasa);
    if (x && !navSizes.has(x.id)) { navWaiting.push(x); navNextSize(); }
  }));
  sourceSearch({ st: NAV, box, pre: "nav", draw: navResults, paging: "page", url: "/api/nasa/videos/search",
    read: () => nasaRead("nav", NAV, box), params: (page) => nasaParams(NAV, page), take: nasaTake,
    card: ["[data-nasa]", (card) => NAV.results.find((y) => y.id === card.dataset.nasa), (card) => seen.observe(card)],
    save: { keep: true, ask: nasaAsk, busy: () => `Saving at ${vqName(VQ.quality)}…`,
      send: (x) => { const span = readSpan(box, "nav");
        return call("POST", "nasa/videos/save", { id: x.id, quality: VQ.quality, q: NAV.q, ...Object.fromEntries(Object.entries(span).map(([k, v]) => [k, Number(v)])), tags: NAV.tags, ...(x.safe ? {} : { allow: true }) }); },
      done: (d) => toast(d.existing ? "Already in your videos at that quality" : `Saved “${d.video.name}” to your videos at ${vqName(d.video.quality)} (${fmtBytes(d.video.size)}), credit line kept`) } });
}

ADDONS["nasa-videos"] = { libraries: [
  { kind: "videos", key: "nasav", order: 2, icon: "🚀", name: "NASA", what: "Free videos (launches, the Earth from space, planets)", box: nasaVideosBox, wire: wireNasaVideos },
] };

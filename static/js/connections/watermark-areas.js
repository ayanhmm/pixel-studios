// ---- Connections: where each site puts its watermark. Areas are % of the picture, so they fit any shape; every crop box of a
// project on that site shades them and writes "watermark" on them. Drag an area to move it, its corner to resize it.
const openMarks = new Set();
const MARK_SHAPES = ["all", "vertical", "landscape", "square", "portrait"];
function marksEditor(x) {
  const by = x.watermarks_by_shape || {};
  return `<div class="mark-ed" data-site="${esc(x.id)}">
      <div>
        <div class="we-tabs m-tabs">${MARK_SHAPES.map((k) => `<button type="button" class="ghost small m-tab ${k === "all" ? "on" : ""} ${by[k] ? "own" : ""}" data-shape="${k}" data-tip="${k === "all" ? "Where it is on every shape of video, unless a shape has its own" : `Where it is on ${esc(SHAPES[k][0])} downloads`}">${k === "all" ? "All shapes" : esc(SHAPES[k][0].split(" ")[1])}</button>`).join("")}</div>
        <div class="mark-stage" style="aspect-ratio:9/16;width:150px"><span class="mark-bg">${esc(x.name)}</span></div>
        <div class="muted m-note" style="font-size:11px;margin-top:4px;max-width:220px"></div>
      </div>
      <div class="grow">
        <div class="row" style="gap:6px"><b style="font-size:13px">Where its watermark is</b>${help(`Where ${x.name} puts its watermark on downloaded videos. The crop boxes of your projects on this site shade these areas and mark them “watermark”, so you can crop them away. Drag an area to move it and its corner to resize it. A site often puts it elsewhere on a landscape or square video: pick that shape and press “Give this shape its own” to mark it there (a dot shows on its tab).${x.watermarks_note ? " About the default: " + x.watermarks_note : ""}`)}</div>
        <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="ghost small m-own" hidden>✎ Give this shape its own</button><button type="button" class="ghost small m-same" hidden data-tip="Forget this shape's own areas: use the ones for all shapes">↺ Same as all shapes</button></div>
        <div class="row" style="gap:6px;margin-top:10px"><b style="font-size:13px">When in the video</b>${help(`Parts of ${x.name}'s videos with a mark on the whole picture: an intro logo, an end card, or a logo that flashes in the middle. Add one per time it shows; “before the end” counts back from the end (2 to 0 = the last 2 s). New clips from this site are trimmed or cut there; you can change each clip.${x.times_note ? " About the default: " + x.times_note : ""}`)}</div>
        ${timesEditor(x.times, "m-times")}
        <div class="row" style="margin-top:6px;gap:6px">
          <button type="button" class="ghost small m-add">+ Add an area</button>
          <button type="button" class="small m-save" data-save disabled>Save</button>
          ${x.watermarks_own || Object.keys(by).length ? `<button type="button" class="ghost small m-reset" data-tip="Forget your areas (every shape) and use the default">Use the default</button>` : ""}
        </div>
      </div>
    </div>`;
}
function wireMarks(ed) {
  const x = siteOf(ed.dataset.site), stage = $(".mark-stage", ed);
  const copy = (l) => (l || []).map((a) => ({ ...a }));
  const by0 = x.watermarks_by_shape || {};
  const work = { all: copy(x.watermarks) };   // the areas per tab; a shape without its own isn't in here
  Object.entries(by0).forEach(([k, l]) => { work[k] = copy(l); });
  const before = { all: copy(x.watermarks), ...Object.fromEntries(Object.entries(by0).map(([k, l]) => [k, copy(l)])) };
  const changed = new Set();
  let tab = "all";
  const areas = () => work[tab] || work.all;
  const dirty = () => { ed.classList.add("dirty"); $(".m-save", ed).disabled = false; changed.add(tab); };
  const draw = () => {
    const own = tab === "all" || !!work[tab];
    $$(".m-tab", ed).forEach((b) => { b.classList.toggle("on", b.dataset.shape === tab); b.classList.toggle("own", b.dataset.shape !== "all" && !!work[b.dataset.shape]); });
    const R = tab === "all" ? 9 / 16 : SHAPES[tab][1];
    stage.style.aspectRatio = String(R); stage.style.width = R >= 1 ? "240px" : Math.round(260 * R) + "px";
    stage.classList.toggle("inherited", !own);
    $(".m-own", ed).hidden = own; $(".m-same", ed).hidden = tab === "all" || !own;
    $(".m-note", ed).textContent = tab === "all" ? "Used for every shape that has no areas of its own." : own ? `Its own areas on ${SHAPES[tab][0]} videos.` : `Same as all shapes. Press “Give this shape its own” if it's elsewhere on ${SHAPES[tab][0]} videos.`;
    $(".m-add", ed).disabled = !own;
    $$(".mark-box", stage).forEach((b) => b.remove());
    areas().forEach((a, i) => stage.insertAdjacentHTML("beforeend", `<div class="mark-box" data-i="${i}" style="left:${a.x}%;top:${a.y}%;width:${a.w}%;height:${a.h}%">
      <span>${esc(a.label || "watermark")}</span>${own ? `<i class="mh" data-i="${i}"></i><button type="button" class="mx" data-i="${i}" aria-label="Remove this area">×</button>` : ""}</div>`));
  };
  stage.addEventListener("pointerdown", (e) => {
    const box = e.target.closest(".mark-box");
    if (!box || e.target.closest(".mx") || e.button !== 0 || (tab !== "all" && !work[tab])) return;
    e.preventDefault();
    hideTip();
    const i = Number(box.dataset.i), a = areas()[i], s0 = { ...a }, rr = stage.getBoundingClientRect(), x0 = e.clientX, y0 = e.clientY;
    const resize = e.target.classList.contains("mh");
    pointerDrag(box, e, (ev) => {
      const dx = (ev.clientX - x0) / rr.width * 100, dy = (ev.clientY - y0) / rr.height * 100, r1 = (v) => Math.round(v * 10) / 10;
      if (resize) { a.w = r1(Math.max(2, Math.min(100 - a.x, s0.w + dx))); a.h = r1(Math.max(2, Math.min(100 - a.y, s0.h + dy))); }
      else { a.x = r1(Math.max(0, Math.min(100 - a.w, s0.x + dx))); a.y = r1(Math.max(0, Math.min(100 - a.h, s0.y + dy))); }
      Object.assign(box.style, { left: a.x + "%", top: a.y + "%", width: a.w + "%", height: a.h + "%" });
      dirty();
    });
  });
  stage.addEventListener("click", (e) => { const b = e.target.closest(".mx"); if (b) { areas().splice(Number(b.dataset.i), 1); draw(); dirty(); } });
  ed.addEventListener("click", (e) => { const t = e.target.closest(".m-tab"); if (t) { tab = t.dataset.shape; draw(); } });
  $(".m-own", ed).onclick = () => { work[tab] = copy(work.all); dirty(); draw(); };
  $(".m-same", ed).onclick = () => { delete work[tab]; dirty(); draw(); };
  wireTimes($(".m-times", ed), () => { ed.classList.add("dirty"); $(".m-save", ed).disabled = false; changed.add("times"); });
  $(".m-add", ed).onclick = () => { if (areas().length >= 6) return toast("At most 6 areas per site."); areas().push({ label: "watermark", x: 62, y: 88, w: 34, h: 8 }); draw(); dirty(); };
  const send = (body) => call("POST", `sites/${encodeURIComponent(x.id)}/watermarks`, body);
  const page = addr(connPageOf(x));
  const sendAll = async (w, times, which) => {   // the base areas (with the timed marks), then each shape that changed
    if (which.has("all") || which.has("times")) await send({ areas: w.all, times });
    for (const k of MARK_SHAPES.slice(1)) if (which.has(k)) await send(w[k] ? { shape: k, areas: w[k] } : { shape: k, same: true });
  };
  $(".m-save", ed).onclick = async () => {
    ed.classList.remove("dirty");
    const now = JSON.parse(JSON.stringify(work)), which = new Set(changed), times = readTimes($(".m-times", ed)), wasOwn = !!x.watermarks_own || !!x.trim_own;
    await act(`Changed the watermark marks of “${x.name}”`, () => sendAll(now, times, which),
      async () => { if (wasOwn) await sendAll(before, x.times, which); else { await send({ reset: true }); await sendAll(before, x.times, new Set(Object.keys(by0))); } }, page)
      .then(() => toast(`Watermark areas of ${x.name} saved`)).catch(() => ed.classList.add("dirty"));
  };
  $(".m-reset", ed)?.addEventListener("click", () => act(`Set the watermark areas of “${x.name}” back to the default`, () => send({ reset: true }),
    () => sendAll(before, x.times, new Set(["all", ...Object.keys(by0)])), page).catch(() => {}));
  draw();
}

const fmtBytes = (n) => (n = Number(n) || 0) >= 1e9 ? `${(n / 1e9).toFixed(1)} GB` : n >= 1e6 ? `${(n / 1e6).toFixed(n >= 1e8 ? 0 : 1)} MB` : n >= 1e3 ? `${Math.round(n / 1e3)} KB` : `${n} B`;   // a file's size, everywhere
const PREVIEW_SECS = 5.6;   // how long a template plays with sample pictures (a scene without a length of its own, too)
const DEFAULT_TINT = "#4a6cf7";   // a morph's tint before one is chosen
const SITE_KINDS = ["video", "clipping", "captions", "audio", "images", "scoring", "background-removal", "render"];   // Connections' sections, named as on screen
const SITE_KIND_WHAT = { video: "Video (makes video from words)", clipping: "Clipping (cuts long videos into shorts)", captions: "Captions (adds captions to a finished video)", audio: "Audio (music or voiceovers)",
  images: "Images (makes pictures)", scoring: "Scoring (rates a generation)", "background-removal": "Background removal (cuts a subject out)", render: "Renderer (turns a described scene into a video)" };   // the site editor's Kind menu
const OLD_KIND = { generation: "video", caption: "captions", image: "images" };   // older names
const siteKind = (x) => { const k = OLD_KIND[x?.kind] || x?.kind; return SITE_KINDS.includes(k) ? k : "video"; };
const MEDIUM_WORD = { image: "pictures", video: "videos", audio: "sounds" };
const KIND_INFO = {
  video: ["Video", "AI sites that make video from your words. Free plans change often, so check each one."],
  render: ["Renderers", "Tools that turn a described scene (a template, a JSON timeline, HTML or code) into a finished video, rather than making it from words: renderer websites and open APIs, and renderers on this Mac (HyperFrames draws the studio's own scenes). A project can be made on one. Free plans change often, so check each one."],
  clipping: ["Clipping", "Sites that turn a long video into short clips: they find the moments, reframe to 9:16 and add captions. A clipping project keeps the long video's link with each short. Every free plan has limits (watermark, 720p, or clips kept only a few days), so check each one."],
  captions: ["Captions", "Sites that add animated captions to a finished video. On a video's page, <b>Final video → Captions</b> exports the video, opens the site, and picks up the captioned video when you download it; that version is then the one posted."],
  audio: ["Audio", "Sites that find or make music and voices, and voice models on this Mac. Your own audio files are in <a href=\"/catalog/audios\">Catalog → Audios</a>. Check each track's licence before posting, especially on a monetised account."],
  images: ["Images", "Sites that make pictures, and image models on this Mac. Your own pictures are in <a href=\"/catalog/images\">Catalog → Images</a>."],
  scoring: ["Scoring", "Sites and models that rate how well a file matches what it was meant to show (its name and description): Catalog → ✎ Edit → Accuracy score uses the ones for that kind of file. Each one here works on this kind of file. Free Hugging Face Spaces can sleep or break; each card says how it was when last checked."],
  "semantic-index": ["Semantic index", "Search the Catalog by what things mean (the semantic search add-on): an embedder reads each picture's, sound's and video's name, description, other names and tags, and a search's words are read the same way. Embedders on this Mac are added here."],
  "background-removal": ["Background removal", "Websites, open APIs and tools on this Mac that take the background away, for this kind of file. For pictures: the subject on a see-through PNG, so a photo works as a prop (Catalog → Images → ✎ Edit → Remove background, or “Without its background” when you pick a picture). For videos: the clip without its background (on the website or API itself, for now). A remover on this Mac (Locally hosted, such as Apple Vision) is the fastest and most private."],
};
// Sites of a kind that have a page to open: online ones, and local tools of the "web page" kind. Local services
// (a voice, word timings) answer the studio, not a browser, so they're left out wherever the next step opens a site.
const pageSites = (k) => sitesOfKind(k).filter((x) => !x.local || (S.local_models || []).find((m) => m.id === x.id)?.type === "page");
// Options for a list of sites: the online ones, then models on this Mac in their own group.
const byPlace = (list, fn) => { const here = list.filter((x) => x.local); return list.filter((x) => !x.local).map(fn).join("") + (here.length ? `<optgroup label="On this Mac">${here.map(fn).join("")}</optgroup>` : ""); };
const sitesOfKind = (k) => S.sites.filter((x) => siteKind(x) === k);
// A video's project as that video sees it: the settings it kept when the project's defaults changed after it was made
// (r.frozen), over the project's current ones. New videos follow the project; existing ones keep what they had.
const reelProject = (r) => {
  const p = projectOf(r?.project_id);
  if (!p || !r?.frozen) return p;
  const o = { ...p };
  for (const [k, w] of Object.entries(r.frozen)) { if (w && "v" in w) o[k] = w.v; else delete o[k]; }
  return o;
};
const isClipping = (p) => siteKind(siteOf(p?.site)) === "clipping";
let CONN_MEDIUM = "";   // the medium of the Connections page on screen (scorers and removers), for its local models and ＋
function renderSites(kind = "video", medium = "") {
  // websites (yours, then the built-in ones) apart from open APIs (free, no account); local models have their own section
  CONN_MEDIUM = medium;
  const list = sitesOfKind(kind).filter((x) => !medium || siteMedia(x).includes(medium)), isApi = (x) => x.type === "api";
  const mine = list.filter((x) => x.custom && !isApi(x)), builtIn = list.filter((x) => !x.custom && !x.local && !isApi(x));
  const apis = [...list.filter((x) => x.custom && isApi(x)), ...list.filter((x) => !x.custom && !x.local && isApi(x))];
  const from = `<span style="text-transform:none;letter-spacing:0">(from its config file)</span>`;
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between"><h2>${KIND_INFO[kind][0]}${medium ? `: ${MEDIUM_WORD[medium]}` : ""}</h2><span class="row" style="gap:8px">${guideLink("help-catalog", "How Connections works")}<button type="button" class="icon-only" id="add-site" data-tip="Add your own website or open API" aria-label="Add your own website or open API">＋</button></span></div>
      <div class="muted">${KIND_INFO[kind][1]}${["video", "clipping", "captions"].includes(kind) ? " Each download is matched to its site by where your Mac says it came from." : ""}</div>
    </div>
    ${mine.length ? `<div class="side-title">Your websites</div><div class="site-grid">${mine.map(siteCard).join("")}</div>` : ""}
    ${builtIn.length ? `<div class="side-title">Built-in websites ${from}</div>
    <div class="site-grid">${builtIn.map(siteCard).join("")}</div>` : ""}
    <div class="side-title row" style="gap:8px;align-items:center">Open APIs ${help("Free services the studio (or you, or an AI agent) can ask directly, with no account or key: built-in ones that come with the studio, and yours (＋ → Open API). Where the studio already uses one, its note says where (for example Catalog → Images → Openverse).")}${helpMore(MORE_APIS)}</div>
    ${apis.length ? `<div class="site-grid">${apis.map(siteCard).join("")}</div>` : `<div class="muted" style="font-size:12px;margin:6px 0 14px">None here yet. Press ＋ and choose Open API to add one.</div>`}
    ${connLocalSection(kind)}`;
  pageTabs();
  connWireLocal(kind);
  $("#add-site").onclick = () => editSite(null, kind, medium);
  $$("[data-site-tile]").forEach((b) => b.onclick = () => siteModal(siteOf(b.dataset.siteTile)));
}


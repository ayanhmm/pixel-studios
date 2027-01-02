// ------------------------------------------------------------ Project

// Crop & formats (cutting off watermarks, and the shapes a video is made in), drawn: drag the box's edges or corners (or the middle to move it); red is cut off. The numbers stay
// in step. Percentages are of the downloaded video, so the box sits on a frame in the project's shape (the shape the
// sites make), or on one of the project's own clips after "Show a clip behind".
// "Lock shape" keeps the box in the version's shape (9:16, 16:9, 1:1, 4:5), so what you frame is exactly what's kept.
// A project has its main crop (its own shape, used for posting) and up to 4 extra versions, each made from every clip
// and built into its own finished video, for posting the same video in other shapes.
const EDGES = ["top", "bottom", "left", "right"];
const SHAPES = { vertical: ["Vertical 9:16", 9 / 16], landscape: ["Landscape 16:9", 16 / 9], square: ["Square 1:1", 1], portrait: ["Portrait 4:5", 4 / 5],
  pin: ["Tall 2:3", 2 / 3], classic: ["Classic 4:3", 4 / 3] };
// What each version is for: [id, name, shape], grouped by where it's posted. The plain shapes are presets too (id = shape).
const PRESET_GROUPS = [
  ["Instagram", [["ig-reel", "Instagram Reel", "vertical"], ["ig-story", "Instagram Story", "vertical"], ["ig-post-portrait", "Instagram post, portrait", "portrait"], ["ig-post-square", "Instagram post, square", "square"]]],
  ["YouTube", [["yt-short", "YouTube Short", "vertical"], ["yt-video", "YouTube video", "landscape"]]],
  ["TikTok", [["tiktok", "TikTok video", "vertical"]]],
  ["Facebook", [["fb-reel", "Facebook Reel", "vertical"], ["fb-post", "Facebook feed post", "portrait"], ["fb-square", "Facebook post, square", "square"]]],
  ["X (Twitter)", [["x-video", "X video, wide", "landscape"], ["x-square", "X video, square", "square"]]],
  ["LinkedIn", [["li-square", "LinkedIn post, square", "square"], ["li-portrait", "LinkedIn post, portrait", "portrait"], ["li-wide", "LinkedIn video, wide", "landscape"]]],
  ["Pinterest", [["pinterest-pin", "Pinterest pin", "pin"], ["pin-video", "Pinterest video, tall", "vertical"]]],
  ["Snapchat", [["snap", "Snapchat Spotlight", "vertical"]]],
  ["Plain shapes", Object.entries(SHAPES).map(([k, [label]]) => [k, label, k])],
];
const PRESETS = Object.fromEntries(PRESET_GROUPS.flatMap(([, list]) => list.map(([id, name, shape]) => [id, { name, shape }])));
const ratioTag = (shape) => SHAPES[shape][0].split(" ")[1];
// Everything about one size choice: a preset ("ig-post-square"), one of your saved sizes ("c-<id>", kept in settings),
// or the size a version already has when its saved size was removed ("own-1200x628").
function sizeInfo(id) {
  if (PRESETS[id]) { const { name, shape } = PRESETS[id]; return { id, name, shape, ratio: SHAPES[shape][1], tag: ratioTag(shape) }; }
  const own = (id || "").match(/^own-(\d+)x(\d+)$/);
  const c = own ? { name: `Custom ${own[1]}×${own[2]}`, width: +own[1], height: +own[2] } : customSizes().find((x) => "c-" + x.id === id);
  if (c) return { id, name: c.name, shape: "custom", width: c.width, height: c.height, ratio: c.width / c.height, tag: `${c.width}×${c.height}` };
  return sizeInfo("square");
}
const sizeIdOf = (v) => v.shape === "custom" ? (customSizes().some((x) => "c-" + x.id === v.preset) ? v.preset : `own-${v.width}x${v.height}`)
  : PRESETS[v.preset]?.shape === v.shape ? v.preset : v.shape;
const customSizes = () => S.config?.custom_sizes || [];
// Saved without redrawing the page, so a crop being edited (not saved yet) stays as it is.
async function saveSizes(list) {
  const res = await fetch("/api/settings", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ custom_sizes: list }) })
    .catch(() => null);
  const d = res ? await res.json().catch(() => ({})) : {};
  if (!res?.ok) { showError(d.error || "Pixel Studios didn't answer, so the size wasn't saved."); throw new Error(d.error || "offline"); }
  S.config = { ...S.config, custom_sizes: d.custom_sizes || [] };
  return d;
}
const MAX_VERSIONS = studioLimit("crop-versions");   // extra crop versions (configs/lists/limits.json)
const mainShapeNote = (fmt) => SHAPES[fmt][0] + (fmt === "landscape" ? " · YouTube videos" : " · Instagram Reels, YouTube Shorts") + " · the project's shape, used for posting";
const cropSummary = (c = {}) => EDGES.some((k) => Number(c[k] || 0)) ? EDGES.map((k) => `${k} ${+Number(c[k] || 0).toFixed(1)}%`).join(" · ") : "nothing cut off";
const cropsSummary = (crop, crops = []) => cropSummary(crop) + (crops.length ? ` · +${crops.length} version${crops.length === 1 ? "" : "s"}` : "");
// ---- Your own watermarks: an add-on (user-additional-features/watermarks/). The studio keeps the saved ones and the
// settings that name them; making, placing, drawing and stamping them are the add-on's, and fill the places below.
// A setting lists which go on a video: {marks: [{mark, x?, y?, size?, opacity?}, …]} (what's left out comes from the
// watermark's own place for the video's shape), {off: true} = none, and "not set" = the same as the level up
// (clip → video → project). Older settings were one {mark, x, y, size, opacity}; they still work.
const NO_WATERMARKS = "Watermarks cannot connect. Ask the administrator.";
const WATERMARKS_DO = "Watermarks are your own marks, pictures or lines of text, stamped on your videos when they're built.";
const watermarks = () => installed("watermarks") ? addOn("watermarks") : null;   // its page part (null while missing, or loading)
// A watermark setting as part of what's saved: left out without the add-on, so it stays as it is.
const brandField = (b) => installed("watermarks") ? { brand: b ?? null } : {};
const marksList = () => S.watermarks || [];
const markOf = (id) => marksList().find((m) => m.id === id);
const brandItems = (b) => !b || b.off ? [] : Array.isArray(b.marks) ? b.marks : b.mark ? [b] : [];
const brandActive = (b) => brandItems(b).some((m) => markOf(m.mark));
function brandOf(project, reel, clip) {
  for (const o of [clip, reel]) if (o && o.brand !== undefined && o.brand !== null) return o.brand;
  return project?.brand || null;
}
const cropOf = (project, reel, clip) => (clip?.crop) || (reel?.crop) || project?.crop || {};
const brandSummary = (b) => { const xs = brandItems(b).filter((m) => markOf(m.mark)); return xs.length ? xs.map((m) => markOf(m.mark).name).join(", ") : "no watermark"; };
// The shape closest to a width / height (as the studio picks it at Build).
const shapeOfRatio = (r) => Object.keys(SHAPES).reduce((best, k) => Math.abs(Math.log(r / SHAPES[k][1])) < Math.abs(Math.log(r / SHAPES[best][1])) ? k : best, "vertical");
// The Mac fonts text is drawn in (templates' font settings, text watermarks).
const fontOf = (id) => (S.watermark_fonts || []).find((f) => f.id === id) || (S.watermark_fonts || [])[0] || { id: "", name: "Arial Bold", css: "Arial", weight: 700 };
// The "Your watermarks" panel on a project, video or clip; without the add-on it says so, and the setting is kept.
const brandPanel = (b, inheritLabel = "") => watermarks()?.panel(b, inheritLabel)
  ?? `<div class="brand-panel"><b style="font-size:var(--size-note)">Your watermarks</b><div class="muted no-watermarks" style="font-size:var(--size-small)">${installed("watermarks") ? "Loading…" : NO_WATERMARKS}</div></div>`;
// Wire a panel. stageEd = the crop box it's drawn on; panel.value() = the setting (undefined = the level above).
function wireBrandPanel(panel, stageEd, initial, inherited, onChange) {
  if ($(".no-watermarks", panel)) { panel.value = () => initial ?? undefined; return; }
  watermarks().wirePanel(panel, stageEd, initial, inherited, onChange);
}
const drawBrand = (ed, b, draggable) => watermarks()?.draw(ed, b, draggable);   // a setting's watermarks on a crop box
// Resources → Branding → Watermarks (and a watermark's own page): the add-on's.
function renderWatermarks() {
  if (watermarks()) return watermarks().list();
  $("#main").innerHTML = `<div class="card"><h2>Watermarks</h2>${installed("watermarks") ? `<div class="empty">Loading…</div>`   // (its script is on the way)
    : `<div class="no-agent"><p><b>${NO_WATERMARKS}</b></p><p class="muted">${WATERMARKS_DO}</p></div>`}</div>`;
  pageTabs();
}
// (2026-12-09, owner) Branding → 🖼 Thumbnails: the cover maker add-on's cover templates; without it, who to ask
function renderThumbnails() {
  const cm = installed("cover-maker") ? addOn("cover-maker") : null;
  if (cm?.thumbs) { cm.thumbs($("#main")).then(() => pageTabs(), () => pageTabs()); pageTabs(); return; }
  $("#main").innerHTML = `<div class="card"><h2>Thumbnails</h2>${installed("cover-maker") ? `<div class="empty">Loading…</div>`
    : `<div class="no-agent"><p><b>Thumbnail templates come with the Cover maker add-on.</b></p><p class="muted">${ADDON_ASK}</p></div>`}</div>`;
  pageTabs();
}
// A finished video built without the watermarks it's set to carry (the studio says why): shown by it until rebuilt.
const noMarkNote = (r, cls = "") => r?.no_watermark ? `<div class="err no-mark ${cls}">⚠ ${esc(r.no_watermark)}</div>` : "";

// Where a site puts its watermark, drawn over a picture: shaded boxes marked "watermark" (Connections → the site → Watermark areas).
const siteMarksFor = (site, shape) => (shape && site?.watermarks_by_shape?.[shape]) || site?.watermarks || [];
const wmAreas = (siteId, shape) => siteMarksFor(siteOf(siteId), shape).map((a) =>
  `<div class="wm-area" style="left:${a.x}%;top:${a.y}%;width:${a.w}%;height:${a.h}%"><span>${esc(a.label || "watermark")}</span></div>`).join("");
const fillMarks = (root, siteId) => $$(".wm-layer", root).forEach((l) => l.innerHTML = wmAreas(siteId, l.closest("[data-src]")?.dataset.src));

// The size picker of a version: a button, and a menu whose groups (Instagram, YouTube, …, Your sizes, Plain shapes)
// open and close, ending with "+ Add a custom size…" (saved in settings, for every project).
function sizePicker(id) {
  const x = sizeInfo(id);
  return `<div class="size-pick" data-value="${esc(x.id)}">
    <button type="button" class="ghost size-btn" aria-haspopup="true" aria-expanded="false"><span class="size-cur">${esc(x.name)}</span><span class="size-tag">${esc(x.tag)}</span><span class="size-caret">▾</span></button>
    <div class="size-menu" hidden></div></div>`;
}
function sizeMenu(cur) {
  const groups = [...PRESET_GROUPS.slice(0, -1).map(([g, list]) => [g, list.map(([id]) => id)]),
    ["Your sizes", customSizes().map((c) => "c-" + c.id)], [PRESET_GROUPS.at(-1)[0], PRESET_GROUPS.at(-1)[1].map(([id]) => id)]];
  return groups.map(([g, ids]) => `<details class="size-grp"><summary>${esc(g)}</summary>
      ${ids.map((id) => { const x = sizeInfo(id); return `<div class="size-item ${id === cur ? "on" : ""}"><button type="button" data-pick="${esc(id)}">${esc(x.name)}<span class="size-tag">${esc(x.tag)}</span></button>
        ${id.startsWith("c-") ? `<button type="button" class="mini-btn" data-unsize="${esc(id.slice(2))}" data-tip="Remove this size from the list (versions using it keep it)" aria-label="Remove">${ICON.cross}</button>` : ""}</div>`; }).join("")
        || `<div class="muted" style="font-size:var(--size-small);padding:4px 10px">None yet: add one below.</div>`}</details>`).join("")
    + `<div class="size-new"><button type="button" class="ghost small" data-size-new>+ Add a custom size…</button>
      <div class="size-form" hidden><input data-sn="name" maxlength="40" placeholder="Name, e.g. Twitch clip"><div class="row" style="gap:6px;flex-wrap:nowrap">
        <input data-sn="width" type="number" min="64" max="4096" step="2" placeholder="width px"><span>×</span><input data-sn="height" type="number" min="64" max="4096" step="2" placeholder="height px"></div>
        <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="small" data-size-save>Save size</button><span class="muted" style="font-size:var(--size-tiny)">even numbers, 64–4096</span></div></div></div>`;
}
const stageSize = (fmt) => fmt === "landscape" ? "aspect-ratio:16/9;width:300px" : "aspect-ratio:9/16;width:170px";
const edgeNum = (v) => +Math.max(0, Math.min(90, Number(v) || 0)).toFixed(1);   // a crop edge, in %: 0 to 90, one decimal


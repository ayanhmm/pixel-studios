// ---- The scene overview sheet (2026-12-26, owner: "a sheet of small frames of each clip"). Every scene of a video as a row of small pictures, so a still scene, a wrong
// picture or an odd cut is seen at a glance, before or after Compile. A scene with an up-to-date clip shows frames read from it ("Made"); since 2026-12-29 a scene with no
// clip yet, or an out-of-date one, is drawn from its layout at the same moments ("Preview": the core's sceneStill, with its subtitles). The browser does it all itself:
// nothing is sent, made or kept. A row opens its scene; the sheet can be saved as one picture.
const OV_FRAMES = 4, OV_WIDTH = 220;
/** The moments (seconds into the part that is used) of n frames, evenly over a length of d seconds. */
const ovMoments = (d, n = OV_FRAMES) => [...Array(n).keys()].map((i) => d * (i + 0.5) / n);
/** Small pictures of a clip at even moments of the part that is used: canvases with .at (seconds). gone(): stop. */
async function clipFrames(c, n = OV_FRAMES, gone = () => false) {
  const v = document.createElement("video"), soon = (what, ms = 12000) => new Promise((ok, no) => { const stop = setTimeout(() => no(new Error("it took too long to read")), ms); v.addEventListener(what, () => { clearTimeout(stop); ok(); }, { once: true }); v.addEventListener("error", () => { clearTimeout(stop); no(new Error("it can't be read")); }, { once: true }); });
  v.muted = true; v.preload = "auto"; v.playsInline = true; const ready = soon("loadeddata"); v.src = `/${c.file}?d=${c.duration}`;
  try {
    await ready; const from = Number(c.edit?.start) || 0, till = Math.min(Number(c.edit?.end) || v.duration, v.duration), out = [];
    for (const at of ovMoments(till - from, n)) {
      if (gone()) break;
      const there = soon("seeked"); v.currentTime = from + at; await there;
      const cv = document.createElement("canvas"), k = OV_WIDTH / Math.max(v.videoWidth, 1); cv.width = OV_WIDTH; cv.height = Math.round(v.videoHeight * k); cv.getContext("2d").drawImage(v, 0, 0, cv.width, cv.height); cv.at = at; out.push(cv);
    }
    return out;
  } finally { v.removeAttribute("src"); v.load(); }
}
/** Small pictures of a scene drawn from its layout (not made), at the same moments a made clip would give: canvases with
 *  .at, and .note on the list when part of it can't be drawn faithfully. Null when it has no layout to draw. */
async function layoutFrames(r, c, n = OV_FRAMES, gone = () => false) {
  const doc = await stillDoc(r, c, { subtitles: true, height: r.format === "landscape" ? OV_WIDTH * 9 / 16 * 2 : OV_WIDTH * 16 / 9 });
  if (!doc) return null;
  if (doc.threeD && !addOn("3d-player")?.still) { const out = []; out.note = "A 3D scene: it can be seen once it's made"; return out; }
  const out = [];
  for (const at of ovMoments(Number(sceneSecs(c)) || doc.duration, n)) {
    if (gone()) break;
    const big = await stillAt(doc, at);
    if (!big) throw new Error("it couldn't be drawn");
    const cv = document.createElement("canvas"); cv.width = OV_WIDTH; cv.height = Math.round(big.height * OV_WIDTH / big.width); cv.getContext("2d").drawImage(big, 0, 0, cv.width, cv.height);
    big.width = big.height = 0;   // (let the big one go)
    cv.at = at; out.push(cv);
    if (big.lost) out.note = "Its background video isn't shown";
  }
  return out;
}
/** How each scene shows on the sheet: "made" (frames of its clip), "preview" (drawn from its layout) or "none". */
function overviewKind(r, c) {
  const made = c.file && !c.file_missing, parts = typeof sceneParts === "function" ? sceneParts(r, c) : null;
  if (made && (!parts || sceneCurrent(r, c))) return "made";   // (a clip from a site, or a scene made from what it is now)
  return parts ? "preview" : "none";
}
/** How different two frames are, 0 to 1 (the average change of a pixel). */
function frameChange(a, b) {
  const small = (cv) => { const s = document.createElement("canvas"); s.width = 24; s.height = 24; const g = s.getContext("2d"); g.drawImage(cv, 0, 0, 24, 24); return g.getImageData(0, 0, 24, 24).data; }, p = small(a), q = small(b); let sum = 0;
  for (let i = 0; i < p.length; i++) if (i % 4 !== 3) sum += Math.abs(p[i] - q[i]); return sum / (24 * 24 * 3 * 255);
}
const OV_TAG = { made: "Made", preview: "Preview" };
function overviewRow(r, c, i, kind) {
  const outOfDate = kind === "preview" && c.file && !c.file_missing, what = kind === "none" ? (c.file ? "can't be shown" : "not made yet") : kind === "preview" ? (outOfDate ? "made before its last change" : "not made yet") : `${secs(sceneSecs(c))} s`;
  return `<div class="osh-row" data-clip="${esc(c.id)}"><button type="button" class="osh-go" data-tip="Open this scene"><b>${i + 1}</b><span class="osh-name">${esc(short(clipLabel(c, i), 40))}</span>${OV_TAG[kind] ? `<span class="osh-tag ${kind}">${OV_TAG[kind]}</span>` : ""}<span class="muted">${what}</span><span class="osh-note" role="status"></span></button>
    <div class="osh-frames" style="--of:${OV_FRAMES}" aria-label="${esc(`Scene ${i + 1}, ${OV_TAG[kind] || "no pictures"}`)}">${kind === "none" ? `<span class="muted osh-wait">Make this scene to see it here.</span>` : `<span class="muted osh-wait">${kind === "made" ? "Reading…" : "Drawing…"}</span>`}</div></div>`;
}
async function overviewSheet(r) {
  const clips = r.clips || [], wide = r.format === "landscape", kinds = new Map(clips.map((c) => [c.id, overviewKind(r, c)])); let live = true;
  modal(`<h2>Overview sheet</h2><div class="muted">Four moments of each scene, in order. "Made" frames come from the scene's clip; a "Preview" is drawn from its layout, before it's made. Click a scene to open it.</div>
    <div class="osh-sheet ${wide ? "wide" : ""}">${clips.map((c, i) => overviewRow(r, c, i, kinds.get(c.id))).join("") || `<div class="empty">This video has no scenes yet.</div>`}</div>
    <div class="row osh-foot"><button type="button" class="ghost osh-save" disabled>Save as a picture</button><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => true, { cls: "wide xwide", onClose: () => { live = false; } });
  const root = $("#modal-body"), rows = new Map($$(".osh-row", root).map((el) => [el.dataset.clip, el])), got = new Map(), gone = () => !live;
  $$(".osh-go", root).forEach((b) => { b.onclick = () => { const id = b.closest(".osh-row").dataset.clip; closeModal(); RE.sel = id; RE.btab = "scenes"; render(); }; });
  const show = (c, fs) => { const row = rows.get(c.id), box = $(".osh-frames", row); got.set(c.id, fs); fs.kind = kinds.get(c.id);
    box.replaceChildren(...fs.map((cv) => { const f = document.createElement("figure"), t = document.createElement("figcaption"); t.textContent = `${cv.at.toFixed(1)} s`; cv.setAttribute("role", "img"); cv.setAttribute("aria-label", `At ${cv.at.toFixed(1)} s`); f.append(cv, t); return f; }));
    if (!fs.length && fs.note) box.innerHTML = `<span class="muted osh-wait">${esc(fs.note)}.</span>`;
    const note = fs.note || (fs.length > 1 && fs.every((x, i) => !i || frameChange(fs[i - 1], x) < 0.004) ? "Hardly anything moves" : "");
    $(".osh-note", row).textContent = note; };
  const todo = clips.filter((c) => kinds.get(c.id) !== "none"), work = async () => {
    for (let c = todo.shift(); c && live; c = todo.shift()) {
      const box = $(".osh-frames", rows.get(c.id));
      try { const fs = kinds.get(c.id) === "made" ? await clipFrames(c, OV_FRAMES, gone) : await layoutFrames(r, c, OV_FRAMES, gone); if (!live) return; if (fs) show(c, fs); else box.innerHTML = `<span class="muted osh-wait">Make this scene to see it here.</span>`; }
      catch (e) { if (live) box.innerHTML = `<span class="muted osh-wait">${esc(`This scene can't be shown: ${String(e?.message || e).replace(/\.$/, "")}.`)}</span>`; }
    } };
  await Promise.all([work(), work()]);   // (two at a time: each reads a whole clip, or draws a scene)
  const save = $(".osh-save", root); if (!live || !save || ![...got.values()].some((f) => f.length)) return; save.disabled = false; save.onclick = () => { const a = document.createElement("a"); a.href = overviewPicture(r, got).toDataURL("image/jpeg", 0.88); a.download = `${(r.title || "video").replace(/[\\/:*?"<>|]+/g, " ").trim().slice(0, 80)} - overview.jpg`; a.click(); };
}
/** The sheet as one picture: a row per scene, its number and name before it (and "Preview" under a drawn one). */
function overviewPicture(r, got) {
  const rows = r.clips.map((c, i) => [c, i, got.get(c.id)]).filter(([, , f]) => f?.length), gap = 8, side = 200, h = Math.max(...rows.map(([, , f]) => f[0].height)), cv = document.createElement("canvas"), g = cv.getContext("2d");
  cv.width = side + (OV_WIDTH + gap) * OV_FRAMES + gap; cv.height = rows.length * (h + gap) + gap; g.fillStyle = "#14161b"; g.fillRect(0, 0, cv.width, cv.height); g.textBaseline = "top";
  rows.forEach(([c, i, fs], k) => { const y = gap + k * (h + gap); g.fillStyle = "#fff"; g.font = "600 26px system-ui"; g.fillText(String(i + 1), 16, y + 4); g.font = "15px system-ui"; const words = clipLabel(c, i).split(/\s+/), lines = [""]; words.forEach((w) => { const l = `${lines.at(-1)} ${w}`.trim(); if (g.measureText(l).width > side - 32 && lines.at(-1)) lines.push(w); else lines[lines.length - 1] = l; });
    lines.slice(0, 6).forEach((l, n) => g.fillText(l, 16, y + 42 + n * 20)); if (fs.kind === "preview") { g.fillStyle = "#f0b44c"; g.font = "600 14px system-ui"; g.fillText("Preview", 16, y + 42 + Math.min(6, lines.length) * 20 + 6); } fs.forEach((f, n) => g.drawImage(f, side + n * (OV_WIDTH + gap), y)); });
  return cv;
}

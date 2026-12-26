// ---- The scene overview sheet (2026-12-26, owner: "a sheet of small frames of each clip"). Every scene of a video as a row of small pictures taken from its made clip, so a still scene, a wrong
// picture or an odd cut is seen at a glance, before or after Compile. The browser reads the clips itself: nothing is sent, made or kept. A row opens its scene; the sheet can be saved as one picture.
const OV_FRAMES = 4, OV_WIDTH = 220;
/** Small pictures of a clip at even moments of the part that is used: canvases with .at (seconds). gone(): stop. */
async function clipFrames(c, n = OV_FRAMES, gone = () => false) {
  const v = document.createElement("video"), soon = (what, ms = 12000) => new Promise((ok, no) => { const stop = setTimeout(() => no(new Error("it took too long to read")), ms); v.addEventListener(what, () => { clearTimeout(stop); ok(); }, { once: true }); v.addEventListener("error", () => { clearTimeout(stop); no(new Error("it can't be read")); }, { once: true }); });
  v.muted = true; v.preload = "auto"; v.playsInline = true; const ready = soon("loadeddata"); v.src = `/${c.file}?d=${c.duration}`;
  try {
    await ready; const from = Number(c.edit?.start) || 0, till = Math.min(Number(c.edit?.end) || v.duration, v.duration), out = [];
    for (let i = 0; i < n && !gone(); i++) {
      const at = from + (till - from) * (i + 0.5) / n, there = soon("seeked"); v.currentTime = at; await there;
      const cv = document.createElement("canvas"), k = OV_WIDTH / Math.max(v.videoWidth, 1); cv.width = OV_WIDTH; cv.height = Math.round(v.videoHeight * k); cv.getContext("2d").drawImage(v, 0, 0, cv.width, cv.height); cv.at = at - from; out.push(cv);
    }
    return out;
  } finally { v.removeAttribute("src"); v.load(); }
}
/** How different two frames are, 0 to 1 (the average change of a pixel). */
function frameChange(a, b) {
  const small = (cv) => { const s = document.createElement("canvas"); s.width = 24; s.height = 24; const g = s.getContext("2d"); g.drawImage(cv, 0, 0, 24, 24); return g.getImageData(0, 0, 24, 24).data; }, p = small(a), q = small(b); let sum = 0;
  for (let i = 0; i < p.length; i++) if (i % 4 !== 3) sum += Math.abs(p[i] - q[i]); return sum / (24 * 24 * 3 * 255);
}
async function overviewSheet(r) {
  const clips = r.clips || [], wide = r.format === "landscape"; let live = true;
  modal(`<h2>Overview sheet</h2><div class="muted">Four moments of each scene, in order. Click a scene to open it.</div>
    <div class="osh-sheet ${wide ? "wide" : ""}">${clips.map((c, i) => `<div class="osh-row" data-clip="${esc(c.id)}"><button type="button" class="osh-go" data-tip="Open this scene"><b>${i + 1}</b><span class="osh-name">${esc(short(clipLabel(c, i), 40))}</span><span class="muted">${c.file ? `${secs(sceneSecs(c))} s` : "not made yet"}</span><span class="osh-note"></span></button>
      <div class="osh-frames" style="--of:${OV_FRAMES}">${c.file ? `<span class="muted osh-wait">Reading…</span>` : `<span class="muted osh-wait">Make this scene to see it here.</span>`}</div></div>`).join("") || `<div class="empty">This video has no scenes yet.</div>`}</div>
    <div class="row osh-foot"><button type="button" class="ghost osh-save" disabled>Save as a picture</button><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => true, { cls: "wide xwide", onClose: () => { live = false; } });
  const root = $("#modal-body"), rows = new Map($$(".osh-row", root).map((el) => [el.dataset.clip, el])), got = new Map();
  $$(".osh-go", root).forEach((b) => { b.onclick = () => { const id = b.closest(".osh-row").dataset.clip; closeModal(); RE.sel = id; RE.btab = "scenes"; render(); }; });
  const todo = clips.filter((c) => c.file), work = async () => { for (let c = todo.shift(); c && live; c = todo.shift()) { const box = $(".osh-frames", rows.get(c.id)); try { const fs = await clipFrames(c, OV_FRAMES, () => !live); if (!live) return; got.set(c.id, fs); box.replaceChildren(...fs.map((cv) => { const f = document.createElement("figure"), t = document.createElement("figcaption"); t.textContent = `${cv.at.toFixed(1)} s`; f.append(cv, t); return f; }));
    if (fs.length > 1 && fs.every((x, i) => !i || frameChange(fs[i - 1], x) < 0.004)) $(".osh-note", rows.get(c.id)).textContent = "Hardly anything moves"; } catch (e) { box.innerHTML = `<span class="muted osh-wait">${esc(`This clip can't be shown: ${e.message}.`)}</span>`; } } };
  await Promise.all([work(), work()]);   // (two at a time: each reads a whole clip)
  const save = $(".osh-save", root); if (!live || !save || !got.size) return; save.disabled = false; save.onclick = () => { const a = document.createElement("a"); a.href = overviewPicture(r, got).toDataURL("image/jpeg", 0.88); a.download = `${(r.title || "video").replace(/[\\/:*?"<>|]+/g, " ").trim().slice(0, 80)} - overview.jpg`; a.click(); };
}
/** The sheet as one picture: a row per scene, its number and name before it. */
function overviewPicture(r, got) {
  const rows = r.clips.map((c, i) => [c, i, got.get(c.id)]).filter(([, , f]) => f?.length), gap = 8, side = 200, h = Math.max(...rows.map(([, , f]) => f[0].height)), cv = document.createElement("canvas"), g = cv.getContext("2d");
  cv.width = side + (OV_WIDTH + gap) * OV_FRAMES + gap; cv.height = rows.length * (h + gap) + gap; g.fillStyle = "#14161b"; g.fillRect(0, 0, cv.width, cv.height); g.textBaseline = "top";
  rows.forEach(([c, i, fs], k) => { const y = gap + k * (h + gap); g.fillStyle = "#fff"; g.font = "600 26px system-ui"; g.fillText(String(i + 1), 16, y + 4); g.font = "15px system-ui"; const words = clipLabel(c, i).split(/\s+/), lines = [""]; words.forEach((w) => { const l = `${lines.at(-1)} ${w}`.trim(); if (g.measureText(l).width > side - 32 && lines.at(-1)) lines.push(w); else lines[lines.length - 1] = l; });
    lines.slice(0, 6).forEach((l, n) => g.fillText(l, 16, y + 42 + n * 20)); fs.forEach((f, n) => g.drawImage(f, side + n * (OV_WIDTH + gap), y)); });
  return cv;
}

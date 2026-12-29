// Cover maker (an add-on, 2026-12-09, owner): a video's cover (a YouTube thumbnail, 1280×720, or any size: Shorts, Instagram,
// Pinterest… or your own) made from its own frames, characters and title, laid out by a cover template (built in, or your
// own: GET/POST/DELETE /api/cover-maker/templates). Opened from the video's Branding → YouTube thumbnail → 🎨 Cover maker…;
// it saves through the studio's thumbnail route as an undoable step (thumbStep: undo brings the old thumbnail back) and
// keeps the design on the video (its cover field: what it opens with next time; copied wherever the video goes).
// Background, characters and title are dragged on the preview (a corner handle resizes; arrows nudge, Shift more; ↶ undo).
// Each character can be shown as one of its variants and held in a pose (Catalog → Templates → Poses). Resources →
// Branding → 🖼 Thumbnails lists the cover templates (thumbs). On its own (start.sh) it makes a cover from pictures on this
// Mac and downloads it.
const CVM = { tpls: [], sel: "", layout: null, size: null, filter: "" };
const clone = (x) => JSON.parse(JSON.stringify(x));
const loadImg = (url) => new Promise((ok) => { if (!url) return ok(null); const i = new Image(); i.onload = () => ok(i); i.onerror = () => ok(null); i.src = url; });
// The video's own pictures, in the order its scenes use them: its characters and its places.
function reelPics(r) {
  const chars = [], places = [], seen = new Set();
  for (const c of r?.clips || []) {
    const add = (id, list) => { if (!id || seen.has(id)) return; const p = picOf(r, id); if (p?.url) { seen.add(id); list.push({ id, name: p.name || "picture", url: p.url }); } };
    (c.images?.characters || []).forEach((id) => add(id, chars));
    add(c.images?.place, places);
  }
  return { chars, places };
}
// A frame of the finished video at t seconds, as a canvas (null when there's no video).
function frameAt(r, t) {
  return new Promise((ok) => {
    if (!r?.final_file) return ok(null);
    const v = document.createElement("video");
    v.muted = true; v.preload = "auto"; v.src = "/" + r.final_file;
    v.onloadeddata = () => { v.currentTime = Math.min(Math.max(0, t), Math.max(0, (v.duration || 0) - 0.05)); };
    v.onseeked = () => { const c = document.createElement("canvas"); c.width = v.videoWidth; c.height = v.videoHeight; c.getContext("2d").drawImage(v, 0, 0); ok(c); };
    v.onerror = () => ok(null);
  });
}
// (2026-12-09, owner: "allow both") A still of one of the video's scenes: the studio's own sceneStill (moved to the
// core on 2026-12-29, static/js/scene-render/still.js, so the overview sheet draws scenes the same way), with captions
// left off: the cover has its own title.
// The video's scenes a still can be drawn of (made from a template): [{c, i, label, dur, hold}]
const stillScenes = (r) => (r?.clips || []).map((c, i) => { const p = typeof sceneParts === "function" ? sceneParts(r, c) : null; return p ? { c, i, label: typeof clipLabel === "function" ? clipLabel(c, i) : `Scene ${i + 1}`, dur: Number(p.duration) || 4 } : null; }).filter(Boolean);
const cover = (g, img, x, y, w, h) => {   // img fills the box, cut to fit
  const s = Math.max(w / img.width, h / img.height), iw = img.width * s, ih = img.height * s;
  g.drawImage(img, x + (w - iw) / 2, y + (h - ih) / 2, iw, ih);
};
function lines(g, text, max) {   // the title, broken into lines that fit
  const out = []; let line = "";
  for (const w of String(text).split(/\s+/).filter(Boolean)) {
    const t = line ? line + " " + w : w;
    if (g.measureText(t).width > max && line) { out.push(line); line = w; } else line = t;
  }
  if (line) out.push(line);
  return out.slice(0, 4);
}


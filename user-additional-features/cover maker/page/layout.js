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
// (2026-12-09, owner: "allow both") A still of one of the video's scenes at t seconds, drawn by the studio's own sceneDoc
// (its template, characters, things and place, as the video shows them), as a canvas the size of the scene's frame at
// 720 px high (null when the scene isn't made from a template). Every animation is paused at t, what it shows is written
// into the element (so the still needs no animation), pictures become data: addresses, a background video becomes its
// frame, and the whole is drawn through an SVG foreignObject. Captions are left off: the cover has its own title.
const dataUrl = async (u) => { try { const b = await (await fetch(u)).blob(); return await new Promise((ok) => { const fr = new FileReader(); fr.onload = () => ok(fr.result); fr.onerror = () => ok(u); fr.readAsDataURL(b); }); } catch { return u; } };
const SKIP = new Set(["offset", "computedOffset", "easing", "composite"]);
/** Every animation in stage paused at t s and written into its element, pictures as data: addresses, a background video
 *  as its frame at t, canvases as pictures: so it can be drawn without moving. */
async function freeze(stage, t) {
  await Promise.all([...stage.querySelectorAll("img")].map((i) => i.complete ? 0 : new Promise((ok) => { i.onload = i.onerror = ok; setTimeout(ok, 4000); })));
  const at = Math.max(0, Number(t) || 0) * 1000;
  const anims = stage.getAnimations({ subtree: true });
  anims.forEach((a) => { a.pause(); a.currentTime = at; });
  const keep = [];   // [element, property, value] of everything an animation shows now
  anims.forEach((a) => { const el = a.effect?.target; if (!el) return; const cs = getComputedStyle(el);
    (a.effect.getKeyframes?.() || []).forEach((k) => Object.keys(k).forEach((p) => { if (!SKIP.has(p)) { const css = p.replace(/[A-Z]/g, (m) => "-" + m.toLowerCase()); keep.push([el, css, cs.getPropertyValue(css)]); } })); });
  anims.forEach((a) => a.cancel());
  stage.querySelectorAll("*").forEach((el) => { if (el.style) el.style.animation = "none"; });
  keep.forEach(([el, p, v]) => el.style.setProperty(p, v));
  for (const v of stage.querySelectorAll("video")) {   // a background video: its frame at t
    const f = await new Promise((ok) => { const x = document.createElement("video"); x.muted = true; x.src = v.currentSrc || v.src; x.onloadeddata = () => { x.currentTime = Math.min(t, (x.duration || 1) - 0.05); }; x.onseeked = () => { const cv = document.createElement("canvas"); cv.width = x.videoWidth; cv.height = x.videoHeight; cv.getContext("2d").drawImage(x, 0, 0); ok(cv.toDataURL("image/jpeg", 0.9)); }; x.onerror = () => ok(""); setTimeout(() => ok(""), 6000); });
    const im = document.createElement("img"); im.src = f; im.setAttribute("style", v.getAttribute("style") || ""); im.className = v.className; v.replaceWith(im);
  }
  stage.querySelectorAll("canvas").forEach((cv) => { try { const im = document.createElement("img"); im.src = cv.toDataURL(); im.setAttribute("style", cv.getAttribute("style") || ""); im.className = cv.className; cv.replaceWith(im); } catch { cv.remove(); } });
  for (const i of stage.querySelectorAll("img")) if (i.getAttribute("src") && !i.src.startsWith("data:")) i.src = await dataUrl(i.src);
  for (const i of stage.querySelectorAll("image")) { const u = i.getAttribute("href") || i.getAttribute("xlink:href"); if (u && !u.startsWith("data:")) { const d = await dataUrl(new URL(u, location.href).href); i.setAttribute("href", d); i.removeAttribute("xlink:href"); } }
  const inlineUrls = async (text) => { let out = text; for (const m of new Set([...text.matchAll(/url\((['"]?)([^'")]+)\1\)/g)].map((x) => x[2]).filter((u) => !u.startsWith("data:") && !u.startsWith("#")))) out = out.split(m).join(await dataUrl(new URL(m, location.href).href)); return out; };
  for (const st of stage.querySelectorAll("style")) st.textContent = await inlineUrls(st.textContent);
  for (const el of stage.querySelectorAll("[style*='url(']")) el.setAttribute("style", await inlineUrls(el.getAttribute("style")));
}
/** A frozen stage drawn through an SVG foreignObject onto a w × h canvas (null when it can't be). */
async function stageCanvas(stage, w, h, bgc) {
  const xml = new XMLSerializer().serializeToString(stage.firstElementChild);
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}"><foreignObject x="0" y="0" width="${w}" height="${h}"><div xmlns="http://www.w3.org/1999/xhtml" style="position:relative;width:${w}px;height:${h}px;overflow:hidden;container-type:size;background:${bgc}">${xml}</div></foreignObject></svg>`;
  const img = await loadImg("data:image/svg+xml;charset=utf-8," + encodeURIComponent(svg));
  if (!img) return null;
  const out = document.createElement("canvas"); out.width = w; out.height = h; out.getContext("2d").drawImage(img, 0, 0, w, h);
  return out;
}
async function sceneStill(r, c, t) {
  const parts = typeof sceneParts === "function" ? sceneParts(r, c) : null;
  if (!parts) return null;
  await fitsReady([...(parts.content.chars || []), ...(parts.content.things || [])]);
  await svgChars([...elementSvgs(parts.settings), ...svgPlace(parts.content.place), ...(parts.content.switchUrls || []), ...(parts.content.viewChars || []).flatMap((v) => Object.values(v || {}))]);
  const doc = sceneDoc(parts.slots, parts.settings, { ...parts.content, subtitles: false, chars: await svgChars(parts.content.chars || []), things: await svgChars(parts.content.things || []) }, { duration: parts.duration });
  const wide = (r.format || r.final_format) === "landscape", h = 720, w = Math.round(wide ? h * 16 / 9 : h * 9 / 16);
  const stage = Object.assign(document.createElement("div"), { className: "tp-stage cvm-still" });
  stage.style.cssText = `position:fixed;left:-99999px;top:0;width:${w}px;height:${h}px;aspect-ratio:auto;border-radius:0;pointer-events:none`;
  stage.innerHTML = doc.html;
  document.body.appendChild(stage);
  try {
    const at = Math.min(Number(t) || 0, (doc.duration || parts.duration || 1) - 0.01);
    await still3d(stage, at);   // (2026-12-26) a 3D scene or character stands as it is at that moment, not as its first picture
    await freeze(stage, at);
    return await stageCanvas(stage, w, h, getComputedStyle(stage).backgroundColor || "#000");
  } finally { stage.remove(); }
}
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


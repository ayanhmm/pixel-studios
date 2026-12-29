// ---- A scene drawn as a still picture at any moment, without making it (2026-12-29: moved here from the cover maker
// add-on, so the overview sheet can use it too). The scene is laid out by the studio's own sceneDoc (its template,
// characters, things and place, as the video shows them) in a hidden stage; every animation is paused at the moment and
// what it shows is written into the element, pictures become data: addresses, a background video becomes its frame, and
// the whole is drawn through an SVG foreignObject onto a canvas. Nothing is sent to the server, made or kept.
const stillImage = (url) => new Promise((ok) => { if (!url) return ok(null); const i = new Image(); i.onload = () => ok(i); i.onerror = () => ok(null); i.src = url; });
const stillDataUrl = async (u) => { try { const b = await (await fetch(u)).blob(); return await new Promise((ok) => { const fr = new FileReader(); fr.onload = () => ok(fr.result); fr.onerror = () => ok(u); fr.readAsDataURL(b); }); } catch { return u; } };
const STILL_SKIP = new Set(["offset", "computedOffset", "easing", "composite"]);
/** Every animation in stage paused at t s and written into its element, pictures as data: addresses, a background video
 *  as its frame at t, canvases as pictures: so it can be drawn without moving. Answers {lost}: how many background
 *  videos gave no frame. */
async function freezeStage(stage, t) {
  await Promise.all([...stage.querySelectorAll("img")].map((i) => i.complete ? 0 : new Promise((ok) => { i.onload = i.onerror = ok; setTimeout(ok, 4000); })));
  const at = Math.max(0, Number(t) || 0) * 1000, anims = stage.getAnimations({ subtree: true }), keep = [];   // keep: [element, property, value] of everything an animation shows now
  anims.forEach((a) => { a.pause(); a.currentTime = at; });
  anims.forEach((a) => { const el = a.effect?.target; if (!el) return; const cs = getComputedStyle(el);
    (a.effect.getKeyframes?.() || []).forEach((k) => Object.keys(k).forEach((p) => { if (!STILL_SKIP.has(p)) { const css = p.replace(/[A-Z]/g, (m) => "-" + m.toLowerCase()); keep.push([el, css, cs.getPropertyValue(css)]); } })); });
  anims.forEach((a) => a.cancel());
  stage.querySelectorAll("*").forEach((el) => { if (el.style) el.style.animation = "none"; });
  keep.forEach(([el, p, v]) => el.style.setProperty(p, v));
  let lost = 0;
  for (const v of stage.querySelectorAll("video")) {   // a background video: its frame at t
    const f = await new Promise((ok) => { const x = document.createElement("video"); x.muted = true; x.src = v.currentSrc || v.src; x.onloadeddata = () => { x.currentTime = Math.min(t, (x.duration || 1) - 0.05); }; x.onseeked = () => { const cv = document.createElement("canvas"); cv.width = x.videoWidth; cv.height = x.videoHeight; cv.getContext("2d").drawImage(x, 0, 0); ok(cv.toDataURL("image/jpeg", 0.9)); x.removeAttribute("src"); x.load(); }; x.onerror = () => ok(""); setTimeout(() => ok(""), 6000); });
    if (!f) lost++;
    const im = document.createElement("img"); im.src = f; im.setAttribute("style", v.getAttribute("style") || ""); im.className = v.className; v.replaceWith(im);
  }
  stage.querySelectorAll("canvas").forEach((cv) => { try { const im = document.createElement("img"); im.src = cv.toDataURL(); im.setAttribute("style", cv.getAttribute("style") || ""); im.className = cv.className; cv.replaceWith(im); } catch { cv.remove(); } });
  for (const i of stage.querySelectorAll("img")) if (i.getAttribute("src") && !i.src.startsWith("data:")) i.src = await stillDataUrl(i.src);
  for (const i of stage.querySelectorAll("image")) { const u = i.getAttribute("href") || i.getAttribute("xlink:href"); if (u && !u.startsWith("data:")) { const d = await stillDataUrl(new URL(u, location.href).href); i.setAttribute("href", d); i.removeAttribute("xlink:href"); } }
  const inlineUrls = async (text) => { let out = text; for (const m of new Set([...text.matchAll(/url\((['"]?)([^'")]+)\1\)/g)].map((x) => x[2]).filter((u) => !u.startsWith("data:") && !u.startsWith("#")))) out = out.split(m).join(await stillDataUrl(new URL(m, location.href).href)); return out; };
  for (const st of stage.querySelectorAll("style")) st.textContent = await inlineUrls(st.textContent);
  for (const el of stage.querySelectorAll("[style*='url(']")) el.setAttribute("style", await inlineUrls(el.getAttribute("style")));
  return { lost };
}
/** A frozen stage drawn through an SVG foreignObject onto a w × h canvas (null when it can't be). */
async function stageCanvas(stage, w, h, bgc) {
  const xml = new XMLSerializer().serializeToString(stage.firstElementChild);
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}"><foreignObject x="0" y="0" width="${w}" height="${h}"><div xmlns="http://www.w3.org/1999/xhtml" style="position:relative;width:${w}px;height:${h}px;overflow:hidden;container-type:size;background:${bgc}">${xml}</div></foreignObject></svg>`;
  const img = await stillImage("data:image/svg+xml;charset=utf-8," + encodeURIComponent(svg));
  if (!img) return null;
  const out = document.createElement("canvas"); out.width = w; out.height = h; out.getContext("2d").drawImage(img, 0, 0, w, h);
  return out;
}
/** The scene's drawing, ready to be frozen at any moment: {html, duration, w, h, threeD} (null when the scene isn't made
 *  from a template). opts: subtitles (default false: a cover has its own title), height (default 720). */
async function stillDoc(r, c, opts = {}) {
  const parts = typeof sceneParts === "function" ? sceneParts(r, c) : null;
  if (!parts) return null;
  await fitsReady([...(parts.content.chars || []), ...(parts.content.things || [])]);
  await svgChars([...elementSvgs(parts.settings), ...svgPlace(parts.content.place), ...(parts.content.switchUrls || []), ...(parts.content.viewChars || []).flatMap((v) => Object.values(v || {}))]);
  const content = { ...parts.content, chars: await svgChars(parts.content.chars || []), things: await svgChars(parts.content.things || []) };
  if (!opts.subtitles) content.subtitles = false;
  const doc = sceneDoc(parts.slots, parts.settings, content, { duration: parts.duration });
  const wide = (r.format || r.final_format) === "landscape", h = Math.round(opts.height || 720), w = Math.round(wide ? h * 16 / 9 : h * 9 / 16);
  return { html: doc.html, duration: doc.duration || parts.duration || 1, w, h, threeD: /data-ps3d/.test(doc.html) };
}
/** One still of a doc from stillDoc at t seconds, as a canvas (and {lost} on it: background videos with no frame). */
async function stillAt(doc, t) {
  const stage = Object.assign(document.createElement("div"), { className: "tp-stage cvm-still" });
  stage.style.cssText = `position:fixed;left:-99999px;top:0;width:${doc.w}px;height:${doc.h}px;aspect-ratio:auto;border-radius:0;pointer-events:none`;
  stage.innerHTML = doc.html;
  document.body.appendChild(stage);
  try {
    const at = Math.min(Math.max(0, Number(t) || 0), doc.duration - 0.01);
    await still3d(stage, at);   // (2026-12-26) a 3D scene or character stands as it is at that moment, not as its first picture
    const { lost } = await freezeStage(stage, at), cv = await stageCanvas(stage, doc.w, doc.h, getComputedStyle(stage).backgroundColor || "#000");
    if (cv) cv.lost = lost;
    return cv;
  } finally { stage.replaceChildren(); stage.remove(); }
}
/** A still of one of the video's scenes at t seconds, as a canvas the size of the scene's frame at opts.height (720) px
 *  high: null when the scene isn't made from a template. opts.subtitles draws its subtitles too. */
async function sceneStill(r, c, t, opts = {}) {
  const doc = await stillDoc(r, c, opts);
  return doc ? stillAt(doc, t) : null;
}

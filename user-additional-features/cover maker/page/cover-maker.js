// Cover maker (an add-on, 2026-12-09, Ayan): a video's cover (a YouTube thumbnail, 1280×720, or any size: Shorts, Instagram,
// Pinterest… or your own) made from its own frames, characters and title, laid out by a cover template (built in, or your
// own: GET/POST/DELETE /api/cover-maker/templates). Opened from the video's Branding → YouTube thumbnail → 🎨 Cover maker…;
// it saves through the studio's thumbnail route as an undoable step (thumbStep: undo brings the old thumbnail back) and
// keeps the design on the video (its cover field: what it opens with next time; copied wherever the video goes).
// Background, characters and title are dragged on the preview (a corner handle resizes; arrows nudge, Shift more; ↶ undo).
// Each character can be shown as one of its variants and held in a pose (Catalog → Templates → Poses). Resources →
// Branding → 🖼 Thumbnails lists the cover templates (thumbs). On its own (start.sh) it makes a cover from pictures on this
// Mac and downloads it.
(() => {
  const CM = { tpls: [], sel: "", layout: null, size: null, filter: "" };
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
  // (2026-12-09, Ayan: "allow both") A still of one of the video's scenes at t seconds, drawn by the studio's own sceneDoc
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
      await freeze(stage, Math.min(Number(t) || 0, (doc.duration || parts.duration || 1) - 0.01));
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

  // ---- Sizes (2026-12-09, Ayan: "allow specifying dimensions… give some existing dimensions for famous formats"): a list like
  // the video sizes' (groups that open and close), and a custom width × height. Everything in a layout is in % of the cover.
  const SIZE_GROUPS = [["YouTube", [["yt-thumb", "YouTube thumbnail", 1280, 720], ["yt-shorts", "YouTube Shorts / Reels cover", 1080, 1920]]],
    ["Instagram", [["ig-post", "Instagram post", 1080, 1080], ["ig-portrait", "Instagram portrait", 1080, 1350]]],
    ["Facebook / X", [["fb-link", "Facebook / X link", 1200, 630]]], ["Pinterest", [["pin", "Pinterest pin", 1000, 1500]]]];
  const SIZES = SIZE_GROUPS.flatMap(([, l]) => l), DEF_SIZE = { w: 1280, h: 720, preset: "yt-thumb" };
  const presetOf = (w, h) => SIZES.find(([, , a, b]) => a === w && b === h)?.[0] || "custom";
  const okSize = (z) => { const w = Math.round(Number(z?.w)), h = Math.round(Number(z?.h)); return w >= 200 && w <= 4096 && h >= 200 && h <= 4096 ? { w, h, preset: SIZES.some(([id, , a, b]) => id === z.preset && a === w && b === h) ? z.preset : presetOf(w, h) } : { ...DEF_SIZE }; };
  const sizeName = (z) => SIZES.find(([id]) => id === z?.preset)?.[1] || "Custom size";
  const sizeOf = (t) => okSize(t?.size || DEF_SIZE);
  const sizePick = (z) => `<div class="size-pick cvm-sizepick"><button type="button" class="ghost size-btn cvm-size-btn" aria-haspopup="true" aria-expanded="false" data-tip="The cover's size"><span class="size-cur">${esc(sizeName(z))}</span><span class="size-tag">${z.w}×${z.h}</span><span class="size-caret">▾</span></button>
    <div class="size-menu cvm-size-menu" hidden>${SIZE_GROUPS.map(([g, l]) => `<details class="size-grp" ${l.some(([id]) => id === z.preset) ? "open" : ""}><summary>${esc(g)}<span class="size-n">${l.length}</span></summary>${l.map(([id, n, w, h]) => `<div class="size-item ${id === z.preset ? "on" : ""}"><button type="button" data-pick="${id}" data-cvsize="${id}">${esc(n)}<span class="size-tag">${w}×${h}</span></button></div>`).join("")}</details>`).join("")}
      <div class="size-new"><b style="font-size:13px">Custom size</b><div class="size-form"><span class="row" style="gap:6px;align-items:center"><input type="number" class="cvm-szw" min="200" max="4096" step="1" value="${z.w}" aria-label="Width (pixels)"> × <input type="number" class="cvm-szh" min="200" max="4096" step="1" value="${z.h}" aria-label="Height (pixels)"></span><button type="button" class="small cvm-szgo">Use this size</button></div></div></div></div>`;

  // Draws the cover on cv (its size is the cover's): layout (a cover template's), bg (an image or canvas), chars ([img|null]),
  // title text. Answers where each part is, in the canvas's pixels: {bg, chars: [box|null], title} (for dragging them).
  function draw(cv, layout, bg, chars, title) {
    const W = cv.width, H = cv.height, U = Math.min(W, H), g = cv.getContext("2d"), boxes = { chars: [] };   // (characters and the title are sized by the shorter side: a tall cover keeps them in proportion)
    g.clearRect(0, 0, W, H);
    g.fillStyle = "#1b1f2a"; g.fillRect(0, 0, W, H);
    const bb = layout.bgbox || { x: 0, y: 0, w: 100, h: 100 }, bx = bb.x / 100 * W, by = bb.y / 100 * H, bw = bb.w / 100 * W, bh = bb.h / 100 * H;
    boxes.bg = { x: bx, y: by, w: bw, h: bh };
    if (bg) {
      g.save(); g.beginPath(); g.rect(bx, by, bw, bh); g.clip();
      if (layout.fit === "whole" && bg.width / bg.height < bw / bh - 0.01) {   // (2026-12-09) the whole of a narrower still (a vertical scene), its sides filled by itself, blurred and darker
        const blur = Math.round(28 * Math.max(W, H) / 1280);
        g.save(); g.filter = `blur(${blur}px) brightness(0.55)`; cover(g, bg, bx - blur * 1.5, by - blur * 1.5, bw + blur * 3, bh + blur * 3); g.restore();
        const h = bh, w = bg.width * h / bg.height; g.shadowColor = "rgba(0,0,0,.5)"; g.shadowBlur = 30; g.drawImage(bg, bx + (bw - w) / 2, by, w, h);
      } else cover(g, bg, bx, by, bw, bh);
      g.restore();
    }
    if (layout.dim) { g.fillStyle = `rgba(0,0,0,${layout.dim / 100})`; g.fillRect(0, 0, W, H); }
    (layout.chars || []).forEach((slot, i) => {
      const img = chars[i];
      if (!img) return boxes.chars.push(null);
      const h = slot.h / 100 * U, w = img.width * h / img.height, x = slot.x / 100 * W - w / 2, y = slot.y / 100 * H - h;
      boxes.chars.push({ x, y, w, h });
      g.save();
      if (slot.rot || slot.flip) {   // (2026-12-09) turned about its middle (clockwise degrees), then mirrored
        g.translate(x + w / 2, y + h / 2);
        if (slot.rot) g.rotate(slot.rot * Math.PI / 180);
        if (slot.flip) g.scale(-1, 1);
        g.translate(-(x + w / 2), -(y + h / 2));
      }
      g.shadowColor = "rgba(0,0,0,.45)"; g.shadowBlur = 24;
      g.drawImage(img, x, y, w, h);
      g.restore();
    });
    const t = layout.title, size = t.size / 100 * U, text = t.caps ? String(title).toUpperCase() : String(title);
    g.font = `900 ${size}px "Arial Black", "Helvetica Neue", Arial, sans-serif`;
    g.textBaseline = "middle";
    const maxW = t.w / 100 * W, ls = lines(g, text, maxW), lh = size * 1.08, top = t.y / 100 * H - (ls.length * lh) / 2 + lh / 2;
    const align = t.align || "center", ax = align === "left" ? t.x / 100 * W - maxW / 2 : align === "right" ? t.x / 100 * W + maxW / 2 : t.x / 100 * W;
    boxes.title = { x: t.x / 100 * W - maxW / 2, y: top - lh / 2, w: maxW, h: Math.max(1, ls.length) * lh };
    g.textAlign = align;
    if (t.band) { g.fillStyle = t.band; const pad = size * 0.35; g.fillRect(t.w >= 100 ? 0 : t.x / 100 * W - maxW / 2 - pad, top - lh / 2 - pad / 2, t.w >= 100 ? W : maxW + pad * 2, ls.length * lh + pad); }
    ls.forEach((l, k) => {
      const y = top + k * lh;
      if (t.outline) { g.lineJoin = "round"; g.lineWidth = Math.max(2, size * 0.14); g.strokeStyle = t.outline; g.strokeText(l, ax, y); }
      g.fillStyle = t.color; g.fillText(l, ax, y);
    });
    return boxes;
  }

  // ---- A character held in a pose (2026-12-09, Ayan: "allow thumbnail maker to choose character's variant and pose"). A drawn
  // (2D) picture: drawn by the studio's own scene (a still character with the pose), frozen as sceneStill does, everything
  // but the character hidden, cut to it. A 3D character: the 3D player poses the model and takes its picture; without it,
  // its poster (the list says so). Answers an image (canvas) or null.
  const POSED = new Map();   // (url|model)+pose → a promise of the canvas (the last few kept)
  const trim = (cv) => {   // a canvas cut to what's drawn on it
    const g = cv.getContext("2d"), { width: w, height: h } = cv, d = g.getImageData(0, 0, w, h).data;
    let x0 = w, y0 = h, x1 = -1, y1 = -1;
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) if (d[(y * w + x) * 4 + 3] > 8) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; }
    if (x1 < 0) return null;
    const out = document.createElement("canvas"); out.width = x1 - x0 + 1; out.height = y1 - y0 + 1;
    out.getContext("2d").drawImage(cv, x0, y0, out.width, out.height, 0, 0, out.width, out.height);
    return out;
  };
  async function posed2d(pic, pose) {
    if (typeof sceneDoc !== "function") return null;
    const svg = typeof SVG_TEXT[pic.url] === "string" && SVG_TEXT[pic.url] ? SVG_TEXT[pic.url] : await fetch(pic.url).then((r) => r.ok ? r.text() : "").catch(() => "");
    if (!/<svg[\s>]/i.test(svg)) return null;
    const cb = TPL().blocks.find((b) => b.kind === "character" && b.motion === "still") || blockOf("wave-hello");
    const doc = sceneDoc({ ...soloSlots(cb), layout: "one-centre" }, {}, { place: "", chars: [{ svg, url: "", moves: { ...(pic.moves || {}), pose }, tags: pic.tags || [] }], things: [], text: "", narration: "", subtitles: false }, { duration: 4 });
    const S0 = 1080, stage = Object.assign(document.createElement("div"), { className: "tp-stage cvm-still" });
    stage.style.cssText = `position:fixed;left:-99999px;top:0;width:${S0}px;height:${S0}px;aspect-ratio:auto;border-radius:0;pointer-events:none;background:transparent`;
    stage.innerHTML = doc.html;
    document.body.appendChild(stage);
    try {
      await freeze(stage, 2.5);
      const c0 = stage.querySelector(".c.c0");
      if (!c0) return null;
      stage.querySelectorAll("*").forEach((el) => { if (el.style) el.style.visibility = "hidden"; });
      [c0, ...c0.querySelectorAll("*")].forEach((el) => { if (el.style) el.style.visibility = "visible"; });
      const cv = await stageCanvas(stage, S0, S0, "transparent");
      return cv && trim(cv);
    } finally { stage.remove(); }
  }
  async function posed3d(pic, pose) {
    const pl = addOn("3d-player");
    if (!pl?.scene || !window.PS3D) return null;
    const plan = pl.scene(pic.model, { mv: pic.moves || {}, tags: pic.tags || [], said: [], speaks: false, motion: "still", x: 50, i: 0, start: 0, delay: 0, enter: 0, walk: false, pose });
    const tmp = document.createElement("div"); tmp.innerHTML = `<img ${plan.attrs}>`;
    const el = tmp.firstElementChild, o = JSON.parse(el?.dataset.ps3dOpts || "{}");
    const host = document.createElement("div");
    host.style.cssText = "position:fixed;left:-10000px;top:0;width:512px;height:768px";
    document.body.append(host);
    let st = null;
    try {
      st = await PS3D.stage(host, { buffer: `/user-data/${pic.model}`, view: o.view });
      st.set({ ...o, moves: JSON.parse(el?.dataset.ps3dMoves || "[]"), said: [] });
      const img = await loadImg(st.poster(720, 2));
      if (!img) return null;
      const cv = document.createElement("canvas"); cv.width = img.width; cv.height = img.height; cv.getContext("2d").drawImage(img, 0, 0);
      return trim(cv) || cv;
    } finally { st?.dispose(); host.remove(); }
  }
  /** A character's picture for the cover: pic {url, model?, moves?, tags?}, pose (an id, or ""). */
  function charImage(pic, pose) {
    if (!pic?.url) return Promise.resolve(null);
    const p = pose && typeof poseOf === "function" ? poseOf(pose) : null, type = pic.model ? "3d" : "rigged-2d";
    if (!p || moveType(p) !== type) return loadImg(pic.url);
    const key = (pic.model || pic.url) + "|" + pose;
    if (!POSED.has(key)) {
      POSED.set(key, (pic.model ? posed3d(pic, pose) : posed2d(pic, pose)).catch(() => null).then((x) => x || loadImg(pic.url)));
      while (POSED.size > 12) POSED.delete(POSED.keys().next().value);
    }
    return POSED.get(key);
  }

  // ---- The editor: the preview with its parts to drag, and the settings on the left. Used by the video's pop-up and by the
  // Thumbnails tab (a template).
  const field = (label, html) => `<label class="cvm-f"><span>${label}</span>${html}</label>`;
  const tplCards = () => CM.tpls.map((t) => `<button type="button" class="cvm-tpl ${t.id === CM.sel ? "on" : ""}" data-cm="${esc(t.id)}" data-tip="${esc(t.description || "")}"><b>${esc(t.name)}</b><span class="muted">${t.builtin ? "built in" : "yours"} · ${sizeOf(t).w}×${sizeOf(t).h}</span></button>`).join("");
  // the style fields in two parts (2026-12-09: the pop-ups show them on different tabs): the background's and the title's
  const styleBg = (l) => `<div class="cvm-style cvm-style-bg">
      ${field("Background", `<select class="cvm-bg"><option value="frame" ${l.bg === "frame" ? "selected" : ""}>A frame of the video</option><option value="place" ${l.bg === "place" ? "selected" : ""}>A scene's place</option></select>`)}
      ${field("Darker", `<input type="range" class="cvm-dim" min="0" max="80" value="${l.dim || 0}">`)}
</div>`;
  const styleTitle = (l) => `<div class="cvm-style cvm-style-title">
      ${field("Title size", `<input type="range" class="cvm-size" min="3" max="30" value="${l.title.size}">`)}
      ${field("Title colour", `<input type="color" class="cvm-color" value="${l.title.color}">`)}
      ${field("Outline", `<span class="row" style="gap:4px"><input type="checkbox" class="cvm-out-on" ${l.title.outline ? "checked" : ""}><input type="color" class="cvm-out" value="${l.title.outline || "#000000"}"></span>`)}
      ${field("Band behind", `<span class="row" style="gap:4px"><input type="checkbox" class="cvm-band-on" ${l.title.band ? "checked" : ""}><input type="color" class="cvm-band" value="${l.title.band || "#111111"}"></span>`)}
      ${field("Capitals", `<input type="checkbox" class="cvm-caps" ${l.title.caps ? "checked" : ""}>`)}
      ${field("Align", `<select class="cvm-align">${[["left", "Left"], ["center", "Centre"], ["right", "Right"]].map(([k, n]) => `<option value="${k}" ${(l.title.align || "center") === k ? "selected" : ""}>${n}</option>`).join("")}</select>`)}</div>`;
  const restyle = (root, l) => { const bg = $(".cvm-style-bg", root), tt = $(".cvm-style-title", root); if (bg) bg.outerHTML = styleBg(l); if (tt) tt.outerHTML = styleTitle(l); };
  const styleFields = (l) => `<div class="cvm-style">
      ${field("Background", `<select class="cvm-bg"><option value="frame" ${l.bg === "frame" ? "selected" : ""}>A frame of the video</option><option value="place" ${l.bg === "place" ? "selected" : ""}>A scene's place</option></select>`)}
      ${field("Darker", `<input type="range" class="cvm-dim" min="0" max="80" value="${l.dim || 0}">`)}
      ${field("Title size", `<input type="range" class="cvm-size" min="3" max="30" value="${l.title.size}">`)}
      ${field("Title colour", `<input type="color" class="cvm-color" value="${l.title.color}">`)}
      ${field("Outline", `<span class="row" style="gap:4px"><input type="checkbox" class="cvm-out-on" ${l.title.outline ? "checked" : ""}><input type="color" class="cvm-out" value="${l.title.outline || "#000000"}"></span>`)}
      ${field("Band behind", `<span class="row" style="gap:4px"><input type="checkbox" class="cvm-band-on" ${l.title.band ? "checked" : ""}><input type="color" class="cvm-band" value="${l.title.band || "#111111"}"></span>`)}
      ${field("Capitals", `<input type="checkbox" class="cvm-caps" ${l.title.caps ? "checked" : ""}>`)}
      ${field("Align", `<select class="cvm-align">${[["left", "Left"], ["center", "Centre"], ["right", "Right"]].map(([k, n]) => `<option value="${k}" ${(l.title.align || "center") === k ? "selected" : ""}>${n}</option>`).join("")}</select>`)}</div>`;
  const SEGS = [["tpl", "🧩 Template"], ["chars", "🧍 Characters"], ["title", "🔤 Title"], ["bg", "🖼 Background"]];   // the pop-ups' tabs
  const segBar = (items, on) => tabBar(items, on, { attr: "cvmseg", cls: "cvm-tabs", label: "Cover settings" });
  const readStyle = (root, l) => {
    const v = (c) => root.querySelector(c);
    l.bg = v(".cvm-bg").value; l.dim = Number(v(".cvm-dim").value) || 0;
    l.title = { ...l.title, size: Number(v(".cvm-size").value), color: v(".cvm-color").value, outline: v(".cvm-out-on").checked ? v(".cvm-out").value : "", band: v(".cvm-band-on").checked ? v(".cvm-band").value : "", caps: v(".cvm-caps").checked, align: v(".cvm-align").value };
    return l;
  };
  async function loadTemplates() {
    // (read without the studio's call(): that redraws the page after it, and the Thumbnails page reads them as it's drawn)
    const d = await fetch("/api/cover-maker/templates").then((x) => x.ok ? x.json() : null).catch(() => null);
    CM.tpls = d?.templates || [];
    if (!CM.tpls.some((t) => t.id === CM.sel)) CM.sel = CM.tpls[0]?.id || "";
    const t = CM.tpls.find((x) => x.id === CM.sel);
    CM.layout = clone(t?.layout || null); CM.size = sizeOf(t);
  }
  const posesFor = (type) => (S.poses || []).filter((q) => !type || moveType(q) === type);
  const poseOptions = (type, sel) => {
    const opt = (q) => `<option value="${esc(q.id)}" ${q.id === sel ? "selected" : ""}>${esc(q.name)}</option>`;
    if (type) return posesFor(type).map(opt).join("");
    return [["rigged-2d", "Drawn pictures (2D)"], ["3d", "3D characters"]].map(([k, n]) => { const xs = posesFor(k); return xs.length ? `<optgroup label="${n}">${xs.map(opt).join("")}</optgroup>` : ""; }).join("");
  };
  const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
  const r1 = (v) => Math.round(v * 10) / 10;

  /** The preview's parts to drag, over the canvas: [data-el] boxes (bg, c0…, title) with a corner handle each; arrows nudge
   *  (Shift: more), + and − resize, ⌘Z / Ctrl+Z undoes. ed: {cv, ov, layout(), boxes, changed(), undoPush()}. */
  function wireDrag(ed) {
    const { cv, ov } = ed;
    let drag = null, sel = "";
    const pc = (b) => ({ left: b.x / cv.width * 100, top: b.y / cv.height * 100, width: b.w / cv.width * 100, height: b.h / cv.height * 100 });
    const label = { bg: "The background", title: "The title" };
    ed.overlay = () => {
      const b = ed.boxes || {}, items = [];
      if (b.bg && ed.hasBg?.()) items.push(["bg", b.bg]);
      (b.chars || []).forEach((x, i) => { if (x) items.push(["c" + i, x]); });
      if (b.title) items.push(["title", b.title]);
      ov.innerHTML = items.map(([k, x]) => { const p = pc(x); const nm = label[k] || `Character ${Number(k.slice(1)) + 1}`;
        return `<div class="cvm-box ${k === sel ? "on" : ""}" data-el="${k}" tabindex="0" role="button" aria-label="${nm}: drag to move it, the corner to resize it; arrows move it (Shift: more), + and − resize it" style="left:${p.left}%;top:${p.top}%;width:${p.width}%;height:${p.height}%"><span class="cvm-h ${k.startsWith("c") ? "top" : ""}" aria-hidden="true"></span></div>`; }).join("");
    };
    const move = (k, dx, dy, resize, base) => {   // dx, dy in % of the cover; base: the layout when it started
      const l = ed.layout(), b0 = base || l;
      if (k === "title") {
        const t = l.title, t0 = b0.title;
        if (!resize) { t.x = r1(clamp(t0.x + dx, 0, 100)); t.y = r1(clamp(t0.y + dy, 0, 100)); return; }
        const bh = (ed.boxes?.title?.h || 1) / cv.height * 100 || 1;
        t.w = r1(clamp(t0.w + dx * 2, 10, 100)); t.size = r1(clamp(t0.size * (1 + dy / Math.max(2, base ? ed.drag0h : bh)), 3, 30));
      } else if (k === "bg") {
        const g0 = b0.bgbox || { x: 0, y: 0, w: 100, h: 100 }, g = l.bgbox = { ...(l.bgbox || g0) };
        if (!resize) { g.x = r1(clamp(g0.x + dx, -100, 100)); g.y = r1(clamp(g0.y + dy, -100, 100)); } else { g.w = r1(clamp(g0.w + dx, 10, 300)); g.h = r1(clamp(g0.h + dy, 10, 300)); }
        if (g.x === 0 && g.y === 0 && g.w === 100 && g.h === 100) delete l.bgbox;
      } else {
        const i = Number(k.slice(1)), c = l.chars[i], c0 = b0.chars[i];
        if (!c) return;
        if (!resize) { c.x = r1(clamp(c0.x + dx, 0, 100)); c.y = r1(clamp(c0.y + dy, 0, 100)); } else c.h = r1(clamp(c0.h - dy * cv.height / Math.min(cv.width, cv.height), 10, 150));   // (its handle is at the top: its feet stay)
      }
    };
    ov.addEventListener("pointerdown", (e) => {
      const box = e.target.closest("[data-el]");
      if (!box) return;
      e.preventDefault();
      sel = box.dataset.el; ed.overlay(); ov.querySelector(`[data-el="${sel}"]`)?.focus({ preventScroll: true });
      ed.onPick?.(sel);
      const r = cv.getBoundingClientRect();
      drag = { k: sel, x: e.clientX, y: e.clientY, w: r.width, h: r.height, resize: !!e.target.closest(".cvm-h"), base: clone(ed.layout()), moved: false };
      ed.drag0h = (ed.boxes?.title?.h || 1) / cv.height * 100;
      ov.setPointerCapture?.(e.pointerId);
    });
    ov.addEventListener("pointermove", (e) => {
      if (!drag) return;
      const dx = (e.clientX - drag.x) / drag.w * 100, dy = (e.clientY - drag.y) / drag.h * 100;
      if (!drag.moved && Math.abs(dx) + Math.abs(dy) < 0.3) return;
      if (!drag.moved) { drag.moved = true; ed.undoPush(drag.base); }
      move(drag.k, dx, dy, drag.resize, drag.base);
      ed.changed(true);
    });
    const end = () => { if (drag?.moved) ed.changed(); drag = null; };
    ov.addEventListener("pointerup", end); ov.addEventListener("pointercancel", end);
    ov.addEventListener("keydown", (e) => {
      const box = e.target.closest("[data-el]");
      if (!box) return;
      const step = e.shiftKey ? 5 : 1, k = box.dataset.el;
      const d = { ArrowLeft: [-step, 0], ArrowRight: [step, 0], ArrowUp: [0, -step], ArrowDown: [0, step] }[e.key];
      const grow = e.key === "+" || e.key === "=" ? 1 : e.key === "-" || e.key === "_" ? -1 : 0;
      if (!d && !grow) return;
      e.preventDefault();
      sel = k; ed.undoPush(clone(ed.layout()));
      if (d) move(k, d[0], d[1], false);
      else move(k, grow * step * 2, k.startsWith("c") ? -grow * step * 2 : grow * step, true);
      ed.changed().then?.(() => ov.querySelector(`[data-el="${k}"]`)?.focus({ preventScroll: true }));
    });
  }

  /** One cover editor in root: opts {layout, size, title, way?, chars: async (i) → {img}, bg: async () → img, video?}.
   *  Answers {redraw, layout(), size(), setSize(z), undo(), cv}. */
  function editor(root, opts) {
    const cv = $(".cvm-canvas", root), ov = $(".cvm-ov", root), undoBtn = $(".cvm-undo", root);
    const hist = [];
    const ed = { cv, ov, boxes: null, hasBg: opts.hasBg || (() => true) };
    ed.layout = () => opts.state.layout;
    ed.undoPush = (snap) => { hist.push({ layout: snap, size: { ...opts.state.size } }); if (hist.length > 50) hist.shift(); undoBtn.disabled = false; };
    let n = 0;
    ed.redraw = async (quick) => {
      const k = ++n, st = opts.state;
      if (cv.width !== st.size.w || cv.height !== st.size.h) { cv.width = st.size.w; cv.height = st.size.h; }
      const box = cv.parentElement; box.style.aspectRatio = `${st.size.w} / ${st.size.h}`; box.style.width = `min(100%, calc(64vh * ${(st.size.w / st.size.h).toFixed(4)}))`;   // a tall cover fits the window
      const [bg, chars] = await Promise.all([opts.bg(), Promise.all((st.layout.chars || []).map((_, i) => opts.char(i)))]);
      if (k !== n) return;   // a newer drawing was asked for meanwhile
      ed.boxes = draw(cv, st.layout, bg, chars, opts.title());
      ed.overlay();
      if (!quick) opts.onChange?.();
    };
    ed.changed = (quick) => ed.redraw(quick);
    ed.undo = () => { const h = hist.pop(); if (!h) return; opts.state.layout = h.layout; opts.state.size = h.size; undoBtn.disabled = !hist.length; if ($(".cvm-sizepick", root)) { $(".cvm-sizepick", root).outerHTML = sizePick(h.size); wireSize(); } opts.onUndo?.(); ed.redraw(); };
    wireDrag(ed);
    undoBtn.onclick = ed.undo;
    root.addEventListener("keydown", (e) => { if ((e.metaKey || e.ctrlKey) && !e.shiftKey && e.key.toLowerCase() === "z" && !e.target.matches("input[type=text], input:not([type]), textarea")) { e.preventDefault(); ed.undo(); } });
    // the size list
    const menu = $(".cvm-size-menu", root), btn = $(".cvm-size-btn", root);
    const setSize = (z, quiet) => { if (!quiet) ed.undoPush(clone(opts.state.layout)); opts.state.size = okSize(z); $(".cvm-sizepick", root).outerHTML = sizePick(opts.state.size); wireSize(); ed.redraw(); };
    const wireSize = () => {
      const m = $(".cvm-size-menu", root), b = $(".cvm-size-btn", root);
      b.onclick = (e) => { e.stopPropagation(); m.hidden = !m.hidden; b.setAttribute("aria-expanded", String(!m.hidden)); };
      m.onclick = (e) => {
        e.stopPropagation();
        const p = e.target.closest("[data-cvsize]");
        if (p) { const [id, , w, h] = SIZES.find(([x]) => x === p.dataset.cvsize); return setSize({ w, h, preset: id }); }
        if (e.target.closest(".cvm-szgo")) {
          const w = Number($(".cvm-szw", m).value), h = Number($(".cvm-szh", m).value);
          if (!(w >= 200 && w <= 4096 && h >= 200 && h <= 4096)) return toast("A cover is 200 to 4096 pixels wide and high.");
          setSize({ w: Math.round(w), h: Math.round(h) });
        }
      };
    };
    if (menu && btn) wireSize();
    root.addEventListener("click", (e) => { const m = $(".cvm-size-menu", root); if (m && !m.hidden && !e.target.closest(".cvm-sizepick")) { m.hidden = true; $(".cvm-size-btn", root)?.setAttribute("aria-expanded", "false"); } });
    ed.setSize = setSize;
    return ed;
  }
  const stageHtml = (z) => `<div class="cvm-stagebox"><canvas class="cvm-canvas" width="${z.w}" height="${z.h}" aria-label="The cover"></canvas><div class="cvm-ov" aria-label="The cover's parts"></div></div>
    <div class="row cvm-under" style="gap:8px;margin-top:8px;align-items:center"><button type="button" class="ghost small cvm-undo" disabled data-tip="Undo the last move, resize or size change (⌘Z)">↶ Undo</button><span class="muted" style="font-size:12px">Drag the background, characters and title; a corner resizes. Arrows move the one picked (Shift: more).</span></div>`;
  // (2026-12-09, Ayan: "change them into choose dropdown then settings appear form, like templates editor > staging") one
  // character's settings at a time: pick which in a menu, its form shows below.
  const charRow = (i, html) => `<div class="cvm-charrow" data-i="${i}">${html}</div>`;
  const whoSel = (n, sel, nameOf) => field("Character", `<select class="cvm-who" aria-label="Which character's settings">${Array.from({ length: n }, (_, k) => `<option value="${k}" ${k === sel ? "selected" : ""}>Character ${k + 1}${nameOf(k) ? ` · ${esc(short(nameOf(k), 24))}` : ""}</option>`).join("")}</select>`);
  const rotField = (i, v) => field("Turn", `<span class="row cvm-rotrow" style="gap:6px;flex:1"><input type="range" class="cvm-rot" data-i="${i}" min="-180" max="180" step="1" value="${v || 0}" style="flex:1" aria-label="Turn by an angle"><input type="number" class="cvm-rot cvm-rotn" data-i="${i}" min="-180" max="180" step="1" value="${v || 0}" style="width:64px" aria-label="Angle in degrees">°<button type="button" class="ghost small cvm-rot0" data-i="${i}" data-tip="Straight again (0°)">↺</button></span>`);
  // the angle in degrees, clockwise, about the character's middle; one undo step for each go at the slider
  const wireRot = (root, get, redraw, ed) => {
    let armed = true;
    root.addEventListener("input", (e) => {
      if (!e.target.matches(".cvm-rot")) return;
      const i = Number(e.target.dataset.i), c = get(i);
      if (!c) return;
      if (armed) { ed.undoPush(clone(ed.layout())); armed = false; }
      const v = Math.max(-180, Math.min(180, Math.round(Number(e.target.value)) || 0));
      e.target.closest(".cvm-rotrow").querySelectorAll(".cvm-rot").forEach((x) => { if (x !== e.target) x.value = v; });
      if (v) c.rot = v; else delete c.rot;
      redraw();
    });
    root.addEventListener("change", (e) => { if (e.target.matches(".cvm-rot")) armed = true; });
    root.addEventListener("click", (e) => {
      const b = e.target.closest(".cvm-rot0");
      if (!b) return;
      const c = get(Number(b.dataset.i));
      if (!c || !c.rot) return;
      ed.undoPush(clone(ed.layout())); delete c.rot;
      b.closest(".cvm-rotrow").querySelectorAll(".cvm-rot").forEach((x) => { x.value = 0; });
      redraw();
    });
  };
  const slotPose = (i, type, sel, note = "") => field("Pose", `<select class="cvm-pose" data-i="${i}" ${type === "" ? "disabled" : ""}><option value="">${type === "" ? "None (this picture has no joints)" : "None"}</option>${type === "" ? "" : poseOptions(type, sel)}</select>`) + note;

  // ---- The pop-up for a studio video: its frames, characters and title. It opens with the video's own design (r.cover) if
  // it has one.
  async function open(r, k = 0) {   // k: which of the video's covers (0 the main cover, then its more covers, covers[k-1])
    await loadTemplates();
    if (!CM.layout) return toast("No cover templates could be read.");
    const pics = reelPics(r), dur = Number(r.final_duration) || 0, scenes = stillScenes(r);
    const extra = Array.isArray(r.covers) ? r.covers : [];
    if (k < 0 || k > extra.length) k = 0;
    const one = k ? extra[k - 1] : r.cover, was = one && typeof one === "object" ? clone(one) : null;
    if (was?.template && CM.tpls.some((t) => t.id === was.template)) CM.sel = was.template;
    const st = { layout: was?.layout ? clone(was.layout) : clone(CM.layout), size: okSize(was?.size || CM.size) };
    let way = was?.way === "scene" && scenes.length ? "scene" : "layout";
    // each character place: its picture (an id or ""), its variant
    const slot = (i) => st.layout.chars[i];
    (st.layout.chars || []).forEach((c, i) => { if (!was) { c.pic = pics.chars[i]?.id || ""; } else c.pic = pics.chars.some((p) => p.id === c.pic) ? c.pic : ""; });
    const sceneK = Math.max(0, scenes.findIndex((x) => x.c.id === was?.scene?.clip));
    const fitDef = was?.scene?.fit || ((r.format || r.final_format) === "landscape" ? "fill" : "whole");
    const at0 = was?.scene?.at ?? (scenes[sceneK]?.dur || 4) * 0.6;
    modal(`<h2>🎨 Cover maker</h2>
      <div class="muted" style="font-size:13px">A cover for “${esc(r.title)}” from its frames, its characters and its title, laid out by a cover template. The design is kept with the video.</div>
      <div class="cvm-top">
        <div class="cvm-toprow cvm-covers"><span class="cvm-lbl">Cover</span><select class="cvm-cover-pick" aria-label="Which cover of this video" style="width:auto">${[r.cover ? "Main cover" : "Main cover", ...extra.map((x) => x.name)].map((n, i) => `<option value="${i}" ${i === k ? "selected" : ""}>${esc(short(n, 30))}</option>`).join("")}</select>
        <button type="button" class="ghost small cvm-cover-add" ${extra.length >= 10 ? "disabled" : ""} data-tip="Another cover of this video (a copy of this one to change: another size, another look)">＋ Add a cover</button>
        <button type="button" class="ghost small cvm-cover-name" ${k ? "" : "hidden"} data-tip="Rename this cover">✎ Rename</button><button type="button" class="ghost small cvm-cover-del" ${k ? "" : "hidden"} data-tip="Take this cover off the video">🗑 Remove</button></div>
        <div class="cvm-toprow"><span class="cvm-lbl">Size</span>${sizePick(st.size)}<span class="cvm-lbl" style="margin-left:8px">Made from</span><div class="seg cvm-ways" role="group" aria-label="How the cover is made"><button type="button" class="seg-b cvm-way on" data-way="layout" aria-pressed="true">🧩 A cover layout</button><button type="button" class="seg-b cvm-way" data-way="scene" aria-pressed="false" ${scenes.length ? "" : "disabled"} data-tip="${scenes.length ? "A still of one of the video's scenes, drawn by its scene template with its characters and place, at a moment you choose; the title goes on top" : "None of the video's scenes is made from a template"}">🎬 From a scene template</button></div></div></div>
      <div class="cvm-grid"><div class="cvm-left">
        ${segBar(SEGS, "tpl")}
        <div class="cvm-card cvm-pane" data-pane="tpl"><div class="cvm-sec"><h3>Cover template</h3><div class="cvm-tpls">${tplCards()}</div>
        <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="ghost small cvm-save-tpl" data-tip="Keep this layout, its size, places and colours as a cover template of your own (Branding → Thumbnails)">＋ Save as my template</button><button type="button" class="ghost small cvm-del-tpl" ${CM.tpls.find((t) => t.id === CM.sel)?.builtin ? "hidden" : ""}>🗑 Delete template</button></div></div></div>
        <div class="cvm-card cvm-pane" data-pane="chars" hidden><div class="cvm-sec"><h3>Characters</h3><div class="cvm-chars"></div></div></div>
        <div class="cvm-card cvm-pane" data-pane="title" hidden><div class="cvm-sec"><h3>Title</h3>
${field("Title", `<input class="cvm-title" maxlength="120" value="${esc(was?.title ?? r.title ?? "")}">`)}
          ${styleTitle(st.layout)}</div></div>
        <div class="cvm-card cvm-pane" data-pane="bg" hidden>
        <div class="cvm-scenebox cvm-sec" hidden><h3>Scene</h3>
          ${field("Scene", `<select class="cvm-scene">${scenes.map((x, k) => `<option value="${k}" ${k === sceneK ? "selected" : ""}>${esc(short(x.label, 40))}</option>`).join("")}</select>`)}
          ${field("Fit", `<select class="cvm-fit"><option value="whole" ${fitDef === "whole" ? "selected" : ""}>The whole scene, sides blurred</option><option value="fill" ${fitDef === "fill" ? "selected" : ""}>Fill the cover (cut to fit)</option></select>`)}
          ${field("Moment", `<span class="row" style="gap:6px"><input type="range" class="cvm-st" min="0" max="${scenes[sceneK]?.dur || 4}" step="0.1" value="${Number(at0).toFixed(1)}" style="flex:1"><span class="muted cvm-stv" style="font-size:12px"></span></span>`)}
          <div class="muted" style="font-size:12px;margin:2px 0 6px">The title's place comes from the cover layout picked last; its colours and size are below.</div></div>
          <div class="cvm-lay cvm-sec"><h3>Background</h3>
        ${dur ? field("Frame", `<span class="row" style="gap:6px"><input type="range" class="cvm-t" min="0" max="${dur}" step="0.1" value="${Math.min(was?.frame ?? Math.min(1, dur / 3), dur).toFixed(1)}" style="flex:1"><span class="muted cvm-tv" style="font-size:12px"></span></span>`) : `<div class="muted" style="font-size:12px;margin:6px 0">No finished video yet: the background is a scene's place.</div>`}
        ${pics.places.length > 1 ? field("Place", `<select class="cvm-place">${pics.places.map((p) => `<option value="${esc(p.id)}" ${p.id === was?.place ? "selected" : ""}>${esc(short(p.name, 30))}</option>`).join("")}</select>`) : ""}</div>
          <div class="cvm-sec"><h3>Look</h3>${styleBg(st.layout)}</div></div>
      </div><div class="cvm-right">${stageHtml(st.size)}</div></div>
      <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="ghost cvm-dl0" data-tip="Download this cover as a PNG (any size)">⬇ PNG</button><button type="button" class="ghost cvm-keep" data-tip="Keep this design with the video (it opens like this next time) without changing its thumbnail">💾 Keep the design</button><button type="button" class="cvm-use">Use as the thumbnail</button></div>`, () => {}, { cls: "wide", nodirty: true });
    const root = $("#modal-body");
    let curSeg = "tpl";
    const segPick = wireTabBar(root, "cvmseg", (k) => { curSeg = k; }, { panes: [".cvm-pane", "data-pane"] });
    let frame = null, still = null;
    const charPic = (i) => { const c = slot(i); if (!c?.pic) return null; return slotPicOf(r, c.pic, c.variant || "") || null; };
    const charType = (i) => { const p = charPic(i); if (!p) return null; if (p.model) return "3d"; const im = picOf(r, slot(i).pic)?.image; return pictureType(im) === "rigged-2d" ? "rigged-2d" : ""; };
    let charSel = 0;   // which character place's form shows
    const charRows = () => {   // the chosen character place of the template: its picture, variant, pose, turn, mirrored
      const n = (st.layout.chars || []).length;
      charSel = Math.max(0, Math.min(charSel, n - 1));
      $(".cvm-chars", root).innerHTML = n ? whoSel(n, charSel, (k) => pics.chars.find((p) => p.id === slot(k).pic)?.name || "") + [charSel].map((i) => {
        const c = slot(i), im = c.pic ? picOf(r, c.pic)?.image : null, vs = variantsOf(im), type = charType(i);
        const note3d = type === "3d" && !(addOn("3d-player") && window.PS3D) ? `<div class="muted" style="font-size:11px">Without the 3D player its poster is shown, not posed.</div>` : "";
        return charRow(i, field("Picture", `<select class="cvm-chp" data-i="${i}"><option value="">None</option>${pics.chars.map((p) => `<option value="${esc(p.id)}" ${c.pic === p.id ? "selected" : ""}>${esc(short(p.name, 30))}</option>`).join("")}</select>`)
          + (vs.length ? field("Variant", `<select class="cvm-var" data-i="${i}">${vs.map((v) => `<option value="${esc(v.default ? "" : v.id)}" ${(c.variant || "") === (v.default ? "" : v.id) ? "selected" : ""}>${esc(short(v.name, 30))}${v.default ? " (main)" : ""}</option>`).join("")}</select>`) : "")
          + (c.pic ? slotPose(i, type === "3d" && !(addOn("3d-player") && window.PS3D) ? "3d" : type, c.pose || "", note3d) : "")
          + (c.pic ? rotField(i, c.rot) : "")
          + field("Mirrored", `<input type="checkbox" class="cvm-flip" data-i="${i}" ${c.flip ? "checked" : ""}>`));
      }).join("") : `<div class="muted" style="font-size:12px;margin:6px 0">This template has no characters.</div>`;
      if (n && !pics.chars.length) $(".cvm-chars", root).insertAdjacentHTML("beforeend", `<div class="muted" style="font-size:12px">The video's scenes have no characters yet.</div>`);
    };
    const placeUrl = () => (pics.places.find((p) => p.id === $(".cvm-place", root)?.value) || pics.places[0])?.url;
    const ed = editor(root, {
      state: st,
      title: () => $(".cvm-title", root).value,
      hasBg: () => true,
      bg: async () => way === "scene" ? still : st.layout.bg === "frame" && frame ? frame : await loadImg(placeUrl()) || frame,
      char: (i) => way === "scene" ? null : charImage(charPic(i), slot(i)?.pose || ""),
      onUndo: () => { restyle(root, st.layout); charRows(); const bgF = $(".cvm-bg", root)?.closest(".cvm-f"); if (bgF) bgF.hidden = way === "scene"; },
    });
    ed.onPick = (k) => { if (/^c\d+$/.test(k) && Number(k.slice(1)) !== charSel) { charSel = Number(k.slice(1)); charRows(); } };
    wireRot(root, (i) => way === "scene" ? null : slot(i), () => redraw(), ed);
    const redraw = () => { if (way === "scene") st.layout.fit = $(".cvm-fit", root).value; else if (st.layout.fit) delete st.layout.fit; readStyle(root, st.layout); return ed.redraw(); };
    const grab = async () => { const t = Number($(".cvm-t", root)?.value || 0); if ($(".cvm-tv", root)) $(".cvm-tv", root).textContent = t.toFixed(1) + " s"; frame = await frameAt(r, t); redraw(); };
    const pick = (id) => {
      const keep = (st.layout.chars || []).map((c) => ({ pic: c.pic, variant: c.variant }));
      CM.sel = id; const t = CM.tpls.find((x) => x.id === id);
      ed.undoPush(clone(st.layout));
      st.layout = clone(t.layout); st.size = sizeOf(t);
      (st.layout.chars || []).forEach((c, i) => { c.pic = keep[i]?.pic ?? pics.chars[i]?.id ?? ""; if (keep[i]?.variant) c.variant = keep[i].variant; });
      ed.setSize(st.size, true);
      $(".cvm-tpls", root).innerHTML = tplCards();
      restyle(root, st.layout);
      $(".cvm-del-tpl", root).hidden = !!t.builtin;
      charRows(); redraw();
    };
    const snap = async () => {   // the scene still at its moment
      const x = scenes[Number($(".cvm-scene", root).value) || 0], t = Number($(".cvm-st", root).value) || 0;
      $(".cvm-stv", root).textContent = t.toFixed(1) + " s";
      const n = (snap.n = (snap.n || 0) + 1);
      const got = x ? await sceneStill(r, x.c, t).catch(() => null) : null;
      if (n !== snap.n) return;   // a newer moment was asked for meanwhile
      still = got; if (!got) toast("That scene couldn't be drawn as a still."); redraw();
    };
    const setWay = (w) => {
      way = w;
      root.querySelectorAll(".cvm-way").forEach((b) => { const on = b.dataset.way === w; b.classList.toggle("on", on); b.setAttribute("aria-pressed", String(on)); });
      root.querySelectorAll('[data-cvmseg="tpl"], [data-cvmseg="chars"]').forEach((x) => { x.hidden = w === "scene"; });   // (a scene's still has no template or character places of its own)
      if (w === "scene" && (curSeg === "tpl" || curSeg === "chars")) segPick("bg");
      $(".cvm-scenebox", root).hidden = w !== "scene"; root.querySelectorAll(".cvm-lay").forEach((x) => { x.hidden = w === "scene"; });
      const bgF = $(".cvm-bg", root)?.closest(".cvm-f"); if (bgF) bgF.hidden = w === "scene";
      if (w === "scene") snap(); else redraw();
    };
    // the design as the video keeps it (its cover field)
    const design = () => {
      const l = clone(readStyle(root, st.layout));
      (l.chars || []).forEach((c) => { if (!c.pic) { delete c.pic; delete c.variant; } if (!c.variant) delete c.variant; if (!c.pose) delete c.pose; if (!c.flip) delete c.flip; if (!c.rot) delete c.rot; });
      if (way !== "scene") delete l.fit;
      const d = { way, template: CM.sel, size: { ...st.size }, layout: l, title: $(".cvm-title", root).value.slice(0, 120) };
      if ($(".cvm-t", root)) d.frame = Number($(".cvm-t", root).value) || 0;
      if ($(".cvm-place", root)) d.place = $(".cvm-place", root).value;
      const x = scenes[Number($(".cvm-scene", root)?.value) || 0];
      if (x) d.scene = { clip: x.c.id, at: Number($(".cvm-st", root).value) || 0, fit: $(".cvm-fit", root).value };
      if (way === "scene" && !x) d.way = "layout";
      return d;
    };
    const keep = (more) => {   // this cover's design into the video (the main one: cover; else its place in covers)
      const d = design(), body = {};
      if (k) { const l = extra.map((x) => clone(x)); l[k - 1] = { ...d, name: extra[k - 1].name }; body.covers = more ? [...l, more] : l; } else { body.cover = d; if (more) body.covers = [...extra, more]; }
      return call("POST", `reels/${r.id}`, body).then((x) => { if (x) { r.cover = x.cover; r.covers = x.covers; } return x; }).catch(() => null);
    };
    const reopen = async (n) => { const full = await (await fetch(`/api/reels/${r.id}`)).json().catch(() => null); if (full) { Object.assign(r, { cover: full.cover, covers: full.covers }); if (!full.covers) delete r.covers; if (!full.cover) delete r.cover; } open(r, n); };
    $(".cvm-cover-pick", root).onchange = async (e) => { const n = Number(e.target.value); if (await keep()) reopen(n); };
    $(".cvm-cover-add", root).onclick = async () => {
      const name = prompt("A name for the new cover:", `Cover ${extra.length + 2}`.slice(0, 40));
      if (!name || !name.trim()) return;
      const d = { ...design(), name: name.trim().slice(0, 40) };
      if (await keep(d)) reopen(extra.length + 1);
    };
    $(".cvm-cover-name", root).onclick = async () => {
      const name = prompt("A new name for this cover:", extra[k - 1].name);
      if (!name || !name.trim()) return;
      const l = extra.map((x) => clone(x)); l[k - 1] = { ...design(), name: name.trim().slice(0, 40) };
      if (await call("POST", `reels/${r.id}`, { covers: l }).catch(() => null)) reopen(k);
    };
    $(".cvm-cover-del", root).onclick = async () => {
      if (!confirm(`Take the cover “${extra[k - 1].name}” off this video?`)) return;
      const l = extra.filter((_, i) => i !== k - 1);
      if (await call("POST", `reels/${r.id}`, { covers: l.length ? l : null }).catch(() => null)) reopen(0);
    };
    $(".cvm-dl0", root).onclick = () => ed.cv.toBlob((b) => { const a = document.createElement("a"); a.href = URL.createObjectURL(b); a.download = `${(k ? extra[k - 1].name : "cover").replace(/[^\w-]+/g, "-")}-${st.size.w}x${st.size.h}.png`; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 5000); }, "image/png");
    root.addEventListener("click", (e) => { const wb = e.target.closest(".cvm-way"); if (wb && !wb.disabled) return setWay(wb.dataset.way); const b = e.target.closest("[data-cm]"); if (b) pick(b.dataset.cm); });
    root.addEventListener("input", (e) => { if (e.target.matches(".cvm-st")) { clearTimeout(snap.t); snap.t = setTimeout(snap, 200); return; } if (e.target.matches(".cvm-t")) { clearTimeout(grab.t); grab.t = setTimeout(grab, 150); } else if (e.target.closest(".cvm-style, .cvm-title, .cvm-place")) redraw(); });
    root.addEventListener("change", (e) => {
      const i = Number(e.target.dataset.i);
      if (e.target.matches(".cvm-who")) { charSel = Number(e.target.value) || 0; return charRows(); }
      if (e.target.matches(".cvm-fit")) return redraw();
      if (e.target.matches(".cvm-scene")) { const x = scenes[Number(e.target.value) || 0]; const s0 = $(".cvm-st", root); s0.max = x.dur; s0.value = (x.dur * 0.6).toFixed(1); snap(); return; }
      if (e.target.matches(".cvm-chp")) { const c = slot(i); c.pic = e.target.value; delete c.variant; const ty = charType(i); if (c.pose && (!ty || moveType(poseOf(c.pose)) !== ty)) delete c.pose; charRows(); return redraw(); }
      if (e.target.matches(".cvm-var")) { const c = slot(i); if (e.target.value) c.variant = e.target.value; else delete c.variant; const ty = charType(i); if (c.pose && (!ty || moveType(poseOf(c.pose)) !== ty)) delete c.pose; charRows(); return redraw(); }
      if (e.target.matches(".cvm-pose")) { if (e.target.value) slot(i).pose = e.target.value; else delete slot(i).pose; return redraw(); }
      if (e.target.matches(".cvm-flip")) { if (e.target.checked) slot(i).flip = true; else delete slot(i).flip; return redraw(); }
      if (e.target.closest(".cvm-style, .cvm-place")) redraw();
    });
    $(".cvm-save-tpl", root).onclick = async () => {
      const name = prompt("A name for this cover template:", `${CM.tpls.find((t) => t.id === CM.sel)?.name || "Cover"} (mine)`.slice(0, 40));
      if (!name) return;
      const d = await call("POST", "cover-maker/templates", { name: name.trim(), size: { w: st.size.w, h: st.size.h }, layout: tplLayout(design().layout) }).catch(() => null);
      if (!d) return;
      const l = st.layout; await loadTemplates(); CM.sel = d.id; $(".cvm-tpls", root).innerHTML = tplCards(); $(".cvm-del-tpl", root).hidden = false; st.layout = l; toast(`Saved the cover template “${d.name}”`);
    };
    $(".cvm-del-tpl", root).onclick = async () => {
      const t = CM.tpls.find((x) => x.id === CM.sel);
      if (!t || t.builtin || !confirm(`Delete the cover template “${t.name}”? It moves to Recently deleted (⚙ ▾).`)) return;
      if (!await call("DELETE", `cover-maker/templates/${t.id}`).catch(() => null)) return;
      await loadTemplates(); pick(CM.sel); toast("Deleted");
    };
    $(".cvm-keep", root).onclick = async (e) => { e.target.disabled = true; const d = await keep(); e.target.disabled = false; if (d) toast("Kept the cover design with the video"); };
    $(".cvm-use", root).onclick = async (e) => {
      e.target.disabled = true;
      await redraw();
      const blob = await new Promise((ok) => ed.cv.toBlob(ok, "image/png"));
      const d = blob && await thumbStep(r, `Made the thumbnail of “${short(r.title)}” with the cover maker`, () => upload(`reels/${r.id}/thumbnail/upload`, new File([blob], "cover.png", { type: "image/png" })));
      if (d) await keep();
      e.target.disabled = false;
      if (!d) return;
      $("#modal").close(); toast("The cover is the video's thumbnail now (↶ undo brings the old one back)"); refresh(true);
    };
    charRows();
    if (way === "scene") setWay("scene");
    else if ($(".cvm-t", root)) grab(); else redraw();
    return ed;
  }
  // A template keeps the layout without the video's own pictures and variants (characters differ per video); poses stay.
  const tplLayout = (l) => { const x = clone(l); (x.chars || []).forEach((c) => { delete c.pic; delete c.variant; }); delete x.fit; return x; };

  // ---- Resources → Branding → 🖼 Thumbnails (2026-12-09, Ayan: "here thumbnail templates are shown and can be created - ui
  // can be similar to catalog>templates"): the cover templates as cards, each drawn at its own size with sample pictures.
  const SAMPLES = () => ({ place: typeof SAMPLE === "object" ? SAMPLE.place : "", chars: typeof SAMPLE === "object" ? SAMPLE.chars : [] });
  const sampleChar = (i) => { const u = SAMPLES().chars[i % Math.max(1, SAMPLES().chars.length)]; return u ? { url: u } : null; };
  const SAMPLE_TITLE = "Your title here";
  async function drawSample(cv, t) {
    const z = sizeOf(t); cv.width = z.w; cv.height = z.h;
    const [bg, chars] = await Promise.all([loadImg(SAMPLES().place), Promise.all((t.layout.chars || []).map((c, i) => charImage(sampleChar(i), c.pose || "")))]);
    return draw(cv, t.layout, bg, chars, SAMPLE_TITLE);
  }
  const sizeMatch = (t, f) => !f || (f === "custom" ? sizeOf(t).preset === "custom" : sizeOf(t).preset === f);
  async function thumbs(main) {
    const tabs = () => { if (main.id === "main" && typeof pageTabs === "function") pageTabs(); };   // (the studio's Branding menu on top)
    if (!main.querySelector(".cvt-grid")) { main.innerHTML = `<div class="card"><h2>Thumbnails</h2><div class="empty">Loading…</div></div>`; tabs(); }
    await loadTemplates();
    const sk = "cv-thumbs", f = CM.filter;
    const list = CM.tpls.filter((t) => sizeMatch(t, f) && matches(sk, [t.name, t.description, sizeName(sizeOf(t)), t.builtin ? "built in" : "yours"].join(" ")));
    const card = (t) => { const z = sizeOf(t); return `<div class="tp-card cvt-card" data-cvt="${esc(t.id)}" tabindex="0" role="button" aria-label="${esc(t.name)}">
        <div class="cvt-pv"><canvas class="cvt-cv" width="${z.w}" height="${z.h}" aria-hidden="true"></canvas></div>
        <div class="tp-card-body"><div class="row between" style="gap:4px;align-items:flex-start"><b class="tp-name grow">${esc(t.name)}</b>
          ${kebab(t.builtin ? [["open", "👁 Open"], ["dup", "⧉ Duplicate to change"]] : [["open", "✎ Edit"], ["dup", "⧉ Duplicate"], ["del", "🗑 Delete", "danger"]])}</div>
          <div class="muted tp-note">${esc(t.description || "")}</div>
          <div class="row" style="gap:4px;margin-top:auto;flex-wrap:wrap"><span class="badge ${t.builtin ? "" : "ready"}">${t.builtin ? "built in" : "yours"}</span><span class="badge">${esc(sizeName(z))} · ${z.w}×${z.h}</span>${(t.layout.chars || []).length ? `<span class="badge">${t.layout.chars.length} character${t.layout.chars.length === 1 ? "" : "s"}</span>` : ""}</div></div></div>`; };
    main.innerHTML = `<div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>Thumbnails</h2>${help("Cover templates: where a video's cover puts its background (a frame of the video or a scene's place), up to three characters (each may hold a pose) and its title, how the title looks, and the cover's size (a YouTube thumbnail, a Shorts or Reels cover, an Instagram or Pinterest post, or your own). A video's 🎨 Cover maker (Branding → YouTube thumbnail) lays its cover out by one. Built-in ones are duplicated to change. Drawn here with sample pictures.")}</div>
        <button type="button" class="icon-only cvt-new" data-tip="New thumbnail template" aria-label="New thumbnail template">＋</button></div>
      <div class="row tp-search" style="gap:8px;margin:8px 0"><select class="cvt-size" aria-label="Size" style="width:auto"><option value="">All sizes</option>${SIZES.map(([id, n, w, h]) => `<option value="${id}" ${f === id ? "selected" : ""}>${esc(n)} (${w}×${h})</option>`).join("")}<option value="custom" ${f === "custom" ? "selected" : ""}>Custom sizes</option></select><span class="grow"></span>${searchBox(sk, "Search thumbnail templates")}</div>
      <div class="card-grid tp-grid cvt-grid">${list.map(card).join("") || emptyBox(CM.tpls.length ? "No thumbnail template matches." : "No thumbnail templates.")}</div></div>`;
    tabs();
    main.querySelectorAll(".cvt-card").forEach((el) => { const t = CM.tpls.find((x) => x.id === el.dataset.cvt); if (t) drawSample($(".cvt-cv", el), t); });
    wireSearch(sk, () => thumbs(main));
    $(".cvt-size", main).onchange = (e) => { CM.filter = e.target.value; thumbs(main); };
    $(".cvt-new", main).onclick = () => editTemplate(main, null, "cv-big-title");
    const act0 = async (id, what) => {
      const t = CM.tpls.find((x) => x.id === id);
      if (!t) return;
      if (what === "open") return editTemplate(main, t);
      if (what === "dup") return editTemplate(main, null, t.id);
      if (what === "del") {
        if (!confirm(`Delete the thumbnail template “${t.name}”? It moves to Recently deleted (⚙ ▾), where it can be brought back.`)) return;
        if (!await call("DELETE", `cover-maker/templates/${t.id}`).catch(() => null)) return;
        toast(`Deleted “${t.name}” (Recently deleted brings it back)`); thumbs(main);
      }
    };
    if (main._cvtKebab) main.removeEventListener("kebab", main._cvtKebab);   // (#main stays: one listener, this drawing's)
    main._cvtKebab = (e) => { const c = e.target.closest("[data-cvt]"); if (c) act0(c.dataset.cvt, e.detail); };
    main.addEventListener("kebab", main._cvtKebab);
    main.querySelectorAll(".cvt-card").forEach((el) => {
      el.addEventListener("click", (e) => { if (!e.target.closest(".kebab")) act0(el.dataset.cvt, "open"); });
      el.addEventListener("keydown", (e) => { if ((e.key === "Enter" || e.key === " ") && e.target === el) { e.preventDefault(); act0(el.dataset.cvt, "open"); } });
    });
  }
  /** A thumbnail template in the editor: t (yours: saved over it; built in: saved as a copy), or a new one from `from`. */
  function editTemplate(main, t, from) {
    const base = t || CM.tpls.find((x) => x.id === from) || CM.tpls[0];
    if (!base) return;
    const ro = !!t?.builtin, isNew = !t;
    const st = { layout: clone(base.layout), size: sizeOf(base) };
    modal(`<h2>${isNew ? "New thumbnail template" : ro ? `👁 ${esc(t.name)}` : `✎ ${esc(t.name)}`}</h2>
      <div class="muted" style="font-size:13px">${ro ? "A built-in template: change it here and save it as a copy of your own." : "Drag the background, characters and title; the corner of each resizes it. Shown with sample pictures."}</div>
      <div class="cvm-grid"><div class="cvm-left">
        ${segBar([["tpl", "📝 Template"], ["chars", "🧍 Characters"], ["title", "🔤 Title"], ["bg", "🖼 Background"]], "tpl")}
        <div class="cvm-card cvm-pane" data-pane="tpl"><div class="cvm-sec"><h3>Template</h3>
        ${field("Name", `<input class="cvt-name" maxlength="40" value="${esc(isNew || ro ? `${base.name} (mine)`.slice(0, 40) : t.name)}">`)}
        ${field("About", `<input class="cvt-desc" maxlength="200" value="${esc(base.description || "")}">`)}
        <div class="cvm-toprow"><span class="cvm-lbl">Size</span>${sizePick(st.size)}</div></div></div>
        <div class="cvm-card cvm-pane" data-pane="chars" hidden><div class="cvm-sec"><h3>Characters</h3>
        ${field("Characters", `<select class="cvt-n">${[0, 1, 2, 3].map((k) => `<option value="${k}" ${(st.layout.chars || []).length === k ? "selected" : ""}>${k}</option>`).join("")}</select>`)}
        <div class="cvm-chars"></div></div></div>
        <div class="cvm-card cvm-pane" data-pane="title" hidden><div class="cvm-sec"><h3>Title</h3>
        ${field("Title (sample)", `<input class="cvm-title" maxlength="120" value="${SAMPLE_TITLE}">`)}
          ${styleTitle(st.layout)}</div></div>
        <div class="cvm-card cvm-pane" data-pane="bg" hidden><div class="cvm-sec"><h3>Background</h3>${styleBg(st.layout)}</div></div>
      </div><div class="cvm-right">${stageHtml(st.size)}</div></div>
      <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="cvt-save">${ro || isNew ? "＋ Save as my template" : "💾 Save"}</button></div>`, () => {}, { cls: "wide", nodirty: true });
    const root = $("#modal-body");
    wireTabBar(root, "cvmseg", null, { panes: [".cvm-pane", "data-pane"] });
    let tSel = 0;   // which character place's form shows
    const charRows = () => {
      const n = (st.layout.chars || []).length;
      tSel = Math.max(0, Math.min(tSel, n - 1));
      $(".cvm-chars", root).innerHTML = n ? whoSel(n, tSel, () => "") + [tSel].map((i) => { const c = st.layout.chars[i]; return charRow(i, slotPose(i, null, c.pose || "") + rotField(i, c.rot) + field("Mirrored", `<input type="checkbox" class="cvm-flip" data-i="${i}" ${c.flip ? "checked" : ""}>`)); }).join("")
        + `<div class="muted" style="font-size:11px">A template keeps each place's pose and turn; a video picks its own pictures and variants.</div>` : "";
    };
    const ed = editor(root, {
      state: st, title: () => $(".cvm-title", root).value,
      bg: () => loadImg(SAMPLES().place),
      char: (i) => charImage(sampleChar(i), st.layout.chars[i]?.pose || ""),
      onUndo: () => { restyle(root, st.layout); charRows(); },
    });
    const redraw = () => { readStyle(root, st.layout); return ed.redraw(); };
    ed.onPick = (k) => { if (/^c\d+$/.test(k) && Number(k.slice(1)) !== tSel) { tSel = Number(k.slice(1)); charRows(); } };
    wireRot(root, (i) => st.layout.chars[i], redraw, ed);
    root.addEventListener("input", (e) => { if (e.target.closest(".cvm-style, .cvm-title")) redraw(); });
    root.addEventListener("change", (e) => {
      const i = Number(e.target.dataset.i);
      if (e.target.matches(".cvm-who")) { tSel = Number(e.target.value) || 0; return charRows(); }
      if (e.target.matches(".cvt-n")) {
        ed.undoPush(clone(st.layout));
        const n = Number(e.target.value), cs = st.layout.chars || [];
        st.layout.chars = Array.from({ length: n }, (_, k) => cs[k] || { x: r1((k + 1) * 100 / (n + 1)), y: 100, h: 70 });
        charRows(); return redraw();
      }
      if (e.target.matches(".cvm-pose")) { if (e.target.value) st.layout.chars[i].pose = e.target.value; else delete st.layout.chars[i].pose; return redraw(); }
      if (e.target.matches(".cvm-flip")) { if (e.target.checked) st.layout.chars[i].flip = true; else delete st.layout.chars[i].flip; return redraw(); }
      if (e.target.closest(".cvm-style")) redraw();
    });
    $(".cvt-save", root).onclick = async (e) => {
      const name = $(".cvt-name", root).value.trim();
      if (!name) return toast("Give the template a name.");
      e.target.disabled = true;
      const body = { name, description: $(".cvt-desc", root).value.trim(), size: { w: st.size.w, h: st.size.h }, layout: tplLayout(readStyle(root, st.layout)) };
      if (t && !ro) body.id = t.id;
      const d = await call("POST", "cover-maker/templates", body).catch(() => null);
      e.target.disabled = false;
      if (!d) return;
      $("#modal").close(); toast(`Saved the thumbnail template “${d.name}”`); thumbs(main);
    };
    charRows(); redraw();
    return ed;
  }
  const count = () => CM.tpls.length;

  // ---- A video's covers drawn from their designs (r.cover, r.covers): for Branding → YouTube thumbnail, which shows each
  // and lets you use one as the thumbnail (2026-12-09, Ayan: "option to select and see cover on Branding > YT thumbnail").
  async function renderDesign(r, d, cv) {
    const z = okSize(d.size), l = clone(d.layout), pics = reelPics(r), title = d.title ?? r.title ?? "";
    cv.width = z.w; cv.height = z.h;
    if (d.way === "scene" && d.scene) {
      const c = (r.clips || []).find((x) => x.id === d.scene.clip), still = c ? await sceneStill(r, c, d.scene.at).catch(() => null) : null;
      return draw(cv, { ...l, chars: [], fit: d.scene.fit || "fill" }, still, [], title);
    }
    const frame = l.bg === "frame" && r.final_file ? await frameAt(r, d.frame || 0) : null;
    const bg = frame || await loadImg((pics.places.find((p) => p.id === d.place) || pics.places[0])?.url);
    const chars = await Promise.all((l.chars || []).map((c) => c.pic ? charImage(slotPicOf(r, c.pic, c.variant || ""), c.pose || "") : null));
    return draw(cv, l, bg, chars, title);
  }
  function strip(r, box) {
    if (!box) return;
    const all = [r.cover ? { d: r.cover, n: "Main cover", k: 0 } : null, ...(r.covers || []).map((d, i) => ({ d, n: d.name, k: i + 1 }))].filter(Boolean);
    box.innerHTML = `<b style="font-size:13px">Covers made with the cover maker</b>` + (all.length ? `<div class="row" style="gap:10px;flex-wrap:wrap;margin-top:6px">${all.map((x) => `<div class="th-cv" data-k="${x.k}" style="display:grid;gap:4px;width:170px"><canvas class="th-cv-pv" style="max-width:170px;max-height:110px;width:auto;height:auto;justify-self:start;background:#1b1f2a;border-radius:6px" aria-label="${esc(x.n)}"></canvas>
        <span style="font-size:12px"><b>${esc(short(x.n, 22))}</b> <span class="muted">${okSize(x.d.size).w}×${okSize(x.d.size).h}</span></span>
        <span class="row" style="gap:4px"><button type="button" class="small th-cv-use" data-tip="Make this cover the video's YouTube thumbnail">Use</button><button type="button" class="ghost small th-cv-edit">✎ Edit</button></span></div>`).join("")}</div>`
      : `<div class="muted" style="font-size:12px">None yet: 🎨 Cover maker… makes one and keeps its design here.</div>`);
    box.querySelectorAll(".th-cv").forEach((el) => {
      const x = all.find((a) => a.k === Number(el.dataset.k)), cv = $(".th-cv-pv", el);
      renderDesign(r, x.d, cv).catch(() => {});
      $(".th-cv-edit", el).onclick = () => open(r, x.k);
      $(".th-cv-use", el).onclick = async (e) => {
        e.target.disabled = true;
        const big = document.createElement("canvas"); await renderDesign(r, x.d, big);
        const blob = await new Promise((ok) => big.toBlob(ok, "image/png"));
        const d = blob && await thumbStep(r, `Made the thumbnail of “${short(r.title)}” from its cover “${x.n}”`, () => upload(`reels/${r.id}/thumbnail/upload`, new File([blob], "cover.png", { type: "image/png" })));
        e.target.disabled = false; if (d) { toast(`“${x.n}” is the video's thumbnail now (↶ undo brings the old one back)`); refresh(true); }
      };
    });
  }

  // On its own (start.sh): pictures from this Mac and a title, downloaded as a PNG.
  async function page(main) {
    await loadTemplates();
    if (!CM.layout) { main.innerHTML = `<div class="card"><h2>🎨 Cover maker</h2><div class="muted">No cover templates could be read.</div></div>`; return; }
    const st = { layout: clone(CM.layout), size: { ...CM.size } };
    main.innerHTML = `<div class="card"><h2>🎨 Cover maker</h2><div class="muted" style="font-size:13px">A cover (a YouTube thumbnail, a Shorts or Instagram cover, or any size) from a background picture, up to three characters and a title. In the studio it uses a video's own frames, characters and title, and saves the cover as its thumbnail.</div>
      <div class="cvm-grid"><div class="cvm-left">
        <div class="row" style="gap:8px;align-items:center"><b style="font-size:13px">Size</b>${sizePick(st.size)}</div>
        <b style="font-size:13px">Cover template</b><div class="cvm-tpls">${tplCards()}</div>
        ${field("Title", `<input class="cvm-title" maxlength="120" value="Your title here">`)}
        ${field("Background", `<input type="file" class="cvm-bgfile" accept="image/*">`)}
        <div class="cvm-chars"></div>${styleFields(st.layout)}</div>
      <div class="cvm-right">${stageHtml(st.size)}
        <div class="row" style="justify-content:flex-end;margin-top:8px"><button type="button" class="cvm-dl">⬇ Download the cover</button></div></div></div></div>`;
    const files = { bg: null, chars: [] };
    const fromFile = (f) => f ? loadImg(URL.createObjectURL(f)) : Promise.resolve(null);
    const charRows = () => { $(".cvm-chars", main).innerHTML = (st.layout.chars || []).map((_, i) => field(`Character ${i + 1}`, `<input type="file" class="cvm-chfile" data-i="${i}" accept="image/*">`)).join(""); };
    const ed = editor(main, { state: st, title: () => $(".cvm-title", main).value, bg: async () => files.bg, char: async (i) => files.chars[i] || null, onUndo: () => { $(".cvm-style", main).outerHTML = styleFields(st.layout); } });
    const redraw = () => { readStyle(main, st.layout); return ed.redraw(); };
    main.addEventListener("click", (e) => { const b = e.target.closest("[data-cm]"); if (!b) return; CM.sel = b.dataset.cm; const t = CM.tpls.find((x) => x.id === CM.sel); ed.undoPush(clone(st.layout)); st.layout = clone(t.layout); $(".cvm-tpls", main).innerHTML = tplCards(); $(".cvm-style", main).outerHTML = styleFields(st.layout); charRows(); ed.setSize(sizeOf(t), true); });
    main.addEventListener("input", (e) => { if (e.target.closest(".cvm-style, .cvm-title")) redraw(); });
    main.addEventListener("change", async (e) => {
      if (e.target.matches(".cvm-bgfile")) files.bg = await fromFile(e.target.files[0]);
      if (e.target.matches(".cvm-chfile")) files.chars[Number(e.target.dataset.i)] = await fromFile(e.target.files[0]);
      if (e.target.closest(".cvm-style, .cvm-bgfile, .cvm-chfile")) redraw();
    });
    $(".cvm-dl", main).onclick = () => ed.cv.toBlob((b) => { const a = document.createElement("a"); a.href = URL.createObjectURL(b); a.download = "cover.png"; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 5000); }, "image/png");
    charRows(); redraw();
  }

  ADDONS["cover-maker"] = { open, page, thumbs, count, strip, renderDesign, draw, reelPics, sceneStill, stillScenes, charImage, okSize, SIZES, editTemplate };
})();

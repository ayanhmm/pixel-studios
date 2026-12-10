// ---- Where the drawing really is in a picture (auto-trim). Many pictures have wide empty margins, so the same "38%"
// box made some look small. Each picture is measured once: the box around everything that isn't empty (see-through, or
// the colour of its corners), as parts of the picture {x, y, w, h} plus its shape ar (width / height). An animation is
// measured over its whole loop, so nothing is cut off as it moves. Kept with the image (fit) so it's done once; scenes
// then fit that box, not the picture's margins, to the size the template gives.
const FIT_V = 6;   // 6 (2026-12-01): a rigged picture's reach measured right (it came out about twice too far); 5 (2026-12-01): every picture is measured (not only things), a rigged one's reach too, and a see-through one in Catalog → Images is cropped to its drawing   // 2: animations also say how much of their loop is blank (blank) and their fullest moment (best); 3: a picture with a solid background is measured whole (it's seen whole); 4: an SVG's glow part (ps-glow) is left out, and an animation that grows in or fades out says its steady part (seg)
const fitCurrent = (im) => im?.fit?.v === FIT_V || (im?.fit?.v === 5 && !(im.rig || []).length);   // older ones are measured again (5 adds reach and the crop; 6 only redoes rigged ones)
const FIT = {};   // address → fit, null (couldn't be measured: shown as before) or a Promise while measuring
const fitKey = (u) => String(typeof u === "object" ? u?.url || "" : u || "");
const fitImg = (key) => (S.images || []).find((x) => "/" + x.url === key || x.url === key.replace(/^\//, ""));
function fitOf(u) {   // the fit when known; starts measuring when it isn't (draw again once fitReady resolves)
  const key = fitKey(u);
  if (!key) return null;
  if (!(key in FIT)) { const im = fitImg(key); if (fitCurrent(im)) FIT[key] = im.fit; else FIT[key] = measureFit(key).then((f) => (FIT[key] = f)); }
  return FIT[key] instanceof Promise ? null : FIT[key];
}
const fitsReady = (us) => Promise.all((us || []).map((u) => (fitOf(u), FIT[fitKey(u)])).filter((v) => v instanceof Promise));
const FIT_LIMIT = (f) => {   // a little air round it, and never blown up from a speck
  const pad = 0.02, w = Math.min(1, f.w + 2 * pad), h = Math.min(1, f.h + 2 * pad);
  const x = Math.max(0, Math.min(1 - w, f.x - pad)), y = Math.max(0, Math.min(1 - h, f.y - pad));
  return w < 0.12 && h < 0.12 ? null : { x, y, w, h, ar: f.ar, v: FIT_V, ...(f.blank != null ? { blank: f.blank, best: f.best } : {}), ...(f.seg ? { seg: f.seg } : {}) };
};
async function measureFit(key) {
  let f = null;
  try {
    const im = fitImg(key), anim = lottieOf(key);
    f = anim ? await measureLottie(anim) : await measurePicture(key + (im?.cropped ? `?c=${im.cropped.times || 1}` : ""));
    // a see-through picture in Catalog → Images with empty margins is cropped to its drawing (2026-12-01), then measured
    // again: its box is the picture (the original is kept in media/images/originals/)
    if (f && im && !anim && cropWanted(im, f)) {
      const pad = 0.01, x = Math.max(0, f.x - pad), y = Math.max(0, f.y - pad), box = { x, y, w: Math.min(1 - x, f.w + 2 * pad), h: Math.min(1 - y, f.h + 2 * pad) };
      // (code review 2026-12-08 #40) a quiet request (no red error for something the user didn't do) and a normal
      // refresh, which waits while the user is typing
      const d = await fetch(`/api/images/${encodeURIComponent(im.id)}/crop`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(box) })
        .then((r) => r.ok ? r.json() : null).catch(() => null);
      if (d) { Object.assign(im, d); refresh(); f = await measurePicture(key + `?c=${d.cropped?.times || 1}`); }
    }
    f = f && FIT_LIMIT(f);
    if (f && im && (im.rig || []).length && !anim) { const rc = await measureReach(im).catch(() => null); if (rc) f.reach = rc; }   // how far its moving parts reach
    if (f && im) fetch(`/api/images/${encodeURIComponent(im.id)}`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ fit: f }) })
      .then((r) => r.ok && (im.fit = f)).catch(() => {});   // kept with the image: measured once
  } catch (e) { f = null; }
  return f;
}
// Cropped when it's see-through, has empty margins (more than 3% of a side) and can be (as Library.cropError says: in
// Catalog → Images, SVG or PNG, not rigged, not a place or background)
function cropWanted(im, f) {
  if (im.model) return false;   // (2026-12-03) a 3D picture's poster is the model's own view: cut, the model would no longer sit on it
  if (!/^media\/images\/library\//.test(im.file || "") || !/\.(svg|png)$/i.test(im.file || "") || im.kind === "lottie" || im.lottie) return false;
  if ((im.rig || []).length || (im.tags || []).some((t) => t === "place" || t === "background" || t === "component") || im.transparent === false) return false;   // components sit where they're drawn on a character
  if (f.w >= 1 && f.h >= 1) return false;   // nothing to cut (or no see-through parts: measured whole)
  return f.x > 0.03 || f.y > 0.03 || 1 - f.x - f.w > 0.03 || 1 - f.y - f.h > 0.03;
}
// A rigged picture's reach: the box round everything it covers while it moves (its own Movements, and the catalog's
// movements tagged like it: a sword swung up), in parts of the picture. Each movement is posed as it really plays: all
// its parts together at each of its keys and at 20 moments between (2026-12-01; first each part was taken at the far
// end of every movement at once, poses never drawn, which made a swordsman's reach almost two pictures wide).
const STEP_RANGE = { swing: (a) => [-12 * a, 12 * a], nod: (a) => [-3 * a, 8 * a], spin: () => [-180, 180] };
function keyDeg(keys, t) {   // a keys step's angle at t (0–1 of its loop), straight between its keys
  const ks = keys.filter((k) => Number.isFinite(Number(k.at))).map((k) => [Number(k.at), Number(k.deg) || 0]).sort((a, b) => a[0] - b[0]);
  if (!ks.length) return 0;
  if (t <= ks[0][0]) return ks[0][1];
  for (let n = 1; n < ks.length; n++) if (t <= ks[n][0]) { const [a0, d0] = ks[n - 1], [a1, d1] = ks[n]; return a1 > a0 ? d0 + (d1 - d0) * (t - a0) / (a1 - a0) : d1; }
  return ks[ks.length - 1][1];
}
function movePoses(im) {   // [{part: deg}]: every pose its movements take
  const tags = im.tags || [], poses = [], moves = [];
  (im.moves?.custom || []).forEach((c) => { const ms = moveSteps(c, tags); if (ms && c.on !== false) moves.push([ms.steps, Number(c.amount ?? 1)]); });
  (S.movements || []).filter((m) => !m.action && moveType(m) === "rigged-2d" && (m.tags || []).some((t) => tags.includes(t))).forEach((m) => moves.push([(wayFor(m, tags) || m).steps, 1]));
  for (const [steps, amt] of moves) {
    const st = (steps || []).filter((x) => x.part && x.part !== "whole"), ts = new Set(Array.from({ length: 21 }, (_, n) => n / 20));
    st.forEach((x) => x.kind === "keys" && (x.keys || []).forEach((k) => Number.isFinite(Number(k.at)) && ts.add(Number(k.at))));
    for (const t of ts) {
      const p = {};
      st.forEach((x) => { const a = Number(x.amount ?? 1) * amt * (x.mirror ? -1 : 1); if (x.kind === "keys") p[x.part] = keyDeg(x.keys || [], t) * a; });
      if (Object.values(p).some((d) => d)) poses.push(p);
    }
    st.forEach((x) => {   // a sway or nod: each end of it (small)
      if (!STEP_RANGE[x.kind]) return;
      const a = Number(x.amount ?? 1) * amt * (x.mirror ? -1 : 1);
      STEP_RANGE[x.kind](a).forEach((d) => poses.push({ [x.part]: d }));
    });
  }
  return poses;
}
async function measureReach(im) {
  const poses = movePoses(im);
  if (!poses.length) return null;
  const t = await fetch("/" + im.url, { cache: "reload" }).then((r) => r.ok ? r.text() : "").catch(() => "");
  const rig = t && rigSvg(t, "mr");
  if (!rig) return null;
  const box = Object.assign(document.createElement("div"), { style: "position:fixed;left:-9999px;top:0;width:400px;height:400px;visibility:hidden;pointer-events:none" });
  box.innerHTML = rig.html;
  document.body.appendChild(box);
  try {
    const svg = box.querySelector("svg"), vb = svg?.viewBox?.baseVal;
    if (!svg || !vb?.width || !vb?.height) return null;
    svg.querySelectorAll('[id="mr-ps-glow"]').forEach((g) => g.remove());   // a halo isn't the thing
    const el = (p) => svg.querySelector(`[id="mr-ps-${p}"]`), parts = [...new Set(poses.flatMap(Object.keys))].filter(el);
    const pivot = (g) => { const pv = (g.getAttribute("data-pivot") || "").trim().split(/[\s,]+/).map(Number); if (pv.length === 2 && pv.every(Number.isFinite)) return pv; const b = g.getBBox(); return [b.x + b.width / 2, b.y]; };
    // the drawn rig pivots each part by CSS (transform-origin); here the pivot is in rotate(a x y), so the CSS one goes
    // (both together turned each part about twice its pivot: the reach came out 4 pictures wide, 2026-12-01)
    parts.forEach((p) => { el(p).style.transformOrigin = "0 0"; el(p).style.transformBox = "view-box"; });
    const orig = new Map(parts.map((p) => [p, el(p).getAttribute("transform") || ""]));
    const turn = (p, a) => { const g = el(p), [x, y] = pivot(g); g.setAttribute("transform", `rotate(${a} ${x} ${y}) ${orig.get(p)}`.trim()); };
    const rest = (p) => { const o = orig.get(p); if (o) el(p).setAttribute("transform", o); else el(p).removeAttribute("transform"); };
    let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity;
    const take = () => { const b = svg.getBBox(); if (!b.width && !b.height) return; x0 = Math.min(x0, b.x); y0 = Math.min(y0, b.y); x1 = Math.max(x1, b.x + b.width); y1 = Math.max(y1, b.y + b.height); };
    take();
    for (const p of poses) {   // the whole pose at once (a forearm turns inside its turned arm)
      parts.forEach((q) => (p[q] ? turn(q, p[q]) : rest(q)));
      take();
    }
    if (!(x1 > x0 && y1 > y0)) return null;
    const r4 = (v) => Math.round(v * 10000) / 10000;
    return { x: r4((x0 - vb.x) / vb.width), y: r4((y0 - vb.y) / vb.height), w: r4((x1 - x0) / vb.width), h: r4((y1 - y0) / vb.height) };
  } finally { box.remove(); }
}
// A picture or SVG: drawn small on a canvas; the box round every pixel that isn't see-through (or, for a picture with
// no see-through parts, every pixel unlike its corners).
async function measurePicture(url) {
  const img = new Image(), src = await withoutGlow(url);
  img.src = src || url;
  try { await img.decode(); } finally { if (src) URL.revokeObjectURL(src); }
  const ar = (img.naturalWidth || 1) / (img.naturalHeight || 1), W = ar >= 1 ? 240 : Math.max(8, Math.round(240 * ar)), H = ar >= 1 ? Math.max(8, Math.round(240 / ar)) : 240;
  const cv = Object.assign(document.createElement("canvas"), { width: W, height: H }), g = cv.getContext("2d", { willReadFrequently: true });
  g.drawImage(img, 0, 0, W, H);
  const d = g.getImageData(0, 0, W, H).data, at = (x, y) => (y * W + x) * 4;
  let clear = false;
  for (let i = 3; i < d.length; i += 16) if (d[i] < 245) { clear = true; break; }
  // no see-through parts: its background shows, so the whole picture is what's seen (trimming to the drawing inside
  // would blow it up and let its background spill over whatever is next to it)
  if (!clear) return { x: 0, y: 0, w: 1, h: 1, ar };
  const full = (i) => d[i + 3] > 24;   // drawn: not (nearly) see-through
  let x0 = W, y0 = H, x1 = -1, y1 = -1;
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) if (full(at(x, y))) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; }
  if (x1 < 0) return null;
  return { x: x0 / W, y: y0 / H, w: (x1 - x0 + 1) / W, h: (y1 - y0 + 1) / H, ar };
}
// An SVG with a glow part (ps-glow: a soft halo, often filling its whole frame) without it, as an address to measure; or
// null. The halo is light round the thing, not the thing: counted, it made bold props show at about half their size.
async function withoutGlow(url) {
  if (!/\.svg(\?|$)/i.test(url)) return null;
  const t = await fetch(url).then((r) => r.ok ? r.text() : "").catch(() => "");
  if (!/id\s*=\s*["']ps-glow["']/.test(t)) return null;
  const doc = new DOMParser().parseFromString(t, "image/svg+xml");
  if (doc.querySelector("parsererror")) return null;
  doc.querySelectorAll('[id="ps-glow"]').forEach((g) => g.remove());
  return URL.createObjectURL(new Blob([new XMLSerializer().serializeToString(doc)], { type: "image/svg+xml" }));
}
// An animation: played off screen and looked at on 16 frames across its loop; the box round everything drawn on any of
// them (a background that fills the whole frame is left out, as in scenes).
async function measureLottie(url) {
  const lib = await loadLottie(), data = await lottieData(url);
  if (!lib || !data?.w || !data?.h) return null;
  const ar = data.w / data.h, W = 360, H = Math.round(360 / ar);
  const box = Object.assign(document.createElement("div"), { style: `position:fixed;left:-9999px;top:0;width:${W}px;height:${H}px;pointer-events:none` });
  document.body.appendChild(box);
  try {
    const a = lib.loadAnimation({ container: box, renderer: "svg", loop: false, autoplay: false, animationData: structuredClone(data), rendererSettings: { preserveAspectRatio: "xMidYMid meet" } });
    await new Promise((ok) => { a.addEventListener("DOMLoaded", ok); setTimeout(ok, 3000); });
    lottieNoBackground(a);
    const svg = a.renderer?.svgElement;
    if (!svg) { a.destroy(); return null; }
    let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity, blanks = 0, best = 0, bestArea = -1;
    const areas = [];
    const n = Math.max(1, Math.floor(a.totalFrames || 1)), K = 16;
    const shown = (el) => { for (let e = el; e && e !== svg; e = e.parentElement) { if (e.style?.display === "none" || e.getAttribute("display") === "none" || e.getAttribute("opacity") === "0" || e.style?.opacity === "0") return false; } return true; };
    for (let k = 0; k < K; k++) {
      a.goToAndStop(Math.min(n - 1, Math.floor(k * n / K)), true);
      let fx0 = Infinity, fy0 = Infinity, fx1 = -Infinity, fy1 = -Infinity;
      svg.querySelectorAll("path").forEach((p) => {
        if (!p.getAttribute("d") || !shown(p)) return;
        if (p.getAttribute("fill-opacity") === "0" && (p.getAttribute("stroke-opacity") === "0" || !p.getAttribute("stroke") || p.getAttribute("stroke") === "none")) return;
        let bb, m; try { bb = p.getBBox(); m = p.getCTM(); } catch (e) { return; }
        if (!m || (!bb.width && !bb.height)) return;
        [[bb.x, bb.y], [bb.x + bb.width, bb.y], [bb.x, bb.y + bb.height], [bb.x + bb.width, bb.y + bb.height]].forEach(([px, py]) => {
          const X = m.a * px + m.c * py + m.e, Y = m.b * px + m.d * py + m.f;
          fx0 = Math.min(fx0, X); fx1 = Math.max(fx1, X); fy0 = Math.min(fy0, Y); fy1 = Math.max(fy1, Y);
        });
      });
      const area = fx1 > fx0 && fy1 > fy0 ? (Math.min(W, fx1) - Math.max(0, fx0)) * (Math.min(H, fy1) - Math.max(0, fy0)) : 0;
      areas.push(area);
      if (area < W * H * 0.004) blanks++;   // next to nothing drawn on this frame
      if (area > bestArea) { bestArea = area; best = k / K; }
      if (area > 0) { x0 = Math.min(x0, fx0); x1 = Math.max(x1, fx1); y0 = Math.min(y0, fy0); y1 = Math.max(y1, fy1); }
    }
    a.destroy();
    if (!(x1 > x0 && y1 > y0)) return null;
    const cx = (v, M) => Math.max(0, Math.min(M, v));
    x0 = cx(x0, W); x1 = cx(x1, W); y0 = cx(y0, H); y1 = cx(y1, H);
    // its steady part: from the first to the last moment it's at least half as full as at its fullest. One that grows
    // in or shrinks away (LottieFiles "Atom" vanished about 5 s into a scene) loops only that part in scenes.
    const full = areas.map((v) => v >= bestArea * 0.5), s0 = full.indexOf(true), s1 = full.lastIndexOf(true);
    const seg = s0 >= 0 && (s0 > 0 || s1 < K - 1) && (s1 - s0) / K >= 0.3 ? [Math.round(s0 / K * 1000) / 1000, Math.round(s1 / K * 1000) / 1000] : null;
    return { x: x0 / W, y: y0 / H, w: (x1 - x0) / W, h: (y1 - y0) / H, ar, blank: Math.round(blanks / K * 100) / 100, best: Math.round(best * 1000) / 1000, ...(seg ? { seg } : {}) };
  } finally { box.remove(); }
}
// Measures your images that are used as things and not measured yet, one at a time in the background.
let fitQueueOn = false;
async function measureLibrary() {
  if (fitQueueOn) return;
  fitQueueOn = true;
  try {
    for (const im of (S.images || []).filter((x) => !fitCurrent(x))) {   // every picture (2026-12-01): characters' footprints keep them apart
      const key = "/" + im.url;
      if (key in FIT) continue;
      fitOf(key);
      await FIT[key];
      await new Promise((ok) => setTimeout(ok, 50));
    }
  } finally { fitQueueOn = false; }
}
// Plays every [data-lottie] spot inside el (looping; paused at its middle when play is false). Returns a stop function.
async function playLotties(el, play = true) {
  const spots = [...el.querySelectorAll("[data-lottie]")];
  if (!spots.length) return () => {};
  const lib = await loadLottie().catch(() => null), anims = [];
  if (!lib) return () => {};
  for (const sp of spots) {
    const data = await lottieData(sp.dataset.lottie);
    if (!data || !sp.isConnected) continue;
    sp.innerHTML = "";
    const how = sp.dataset.plays || "loop", best = Number(sp.dataset.best || 0.5);
    const a = lib.loadAnimation({ container: sp, renderer: "svg", loop: how === "loop", autoplay: play && how !== "still", animationData: structuredClone(data), rendererSettings: { preserveAspectRatio: "xMidYMid meet" } });
    a.addEventListener("DOMLoaded", () => { const cut = lottieSteady(a, sp, how); if (!play || how === "still") a.goToAndStop(Math.floor(a.totalFrames * best), true); else if (cut) a.goToAndPlay(0, true); lottieNoBackground(a); });
    anims.push(a);
  }
  return () => anims.forEach((a) => a.destroy());
}
// For a render: puts the player and each animation inside the scene's HTML, so the renderer needs nothing else. HyperFrames
// finds lottie-web's animations by itself and draws each frame at its exact time.
async function withLottie(html) {
  const urls = [...new Set([...html.matchAll(/data-lottie="([^"]+)"/g)].map((m) => m[1]))];
  if (!urls.length) return html;
  const lib = await fetch("/vendor/lottie/lottie_light.min.js").then((r) => r.text()), data = {};
  for (const u of urls) data[u] = await lottieData(u);
  const safe = (t) => t.replace(/</g, "\\u003c");
  return html + `<script>${lib}</script><script>(function(){var D=${safe(JSON.stringify(data))};var noBg=${lottieNoBackground.toString()};var steady=${lottieSteady.toString()};window.__hfLottie=window.__hfLottie||[];document.querySelectorAll("[data-lottie]").forEach(function(el){var d=D[el.getAttribute("data-lottie")];if(!d)return;el.innerHTML="";var how=el.getAttribute("data-plays")||"loop",best=Number(el.getAttribute("data-best")||0.5);var a=lottie.loadAnimation({container:el,renderer:"svg",loop:how==="loop",autoplay:false,animationData:d,rendererSettings:{preserveAspectRatio:"xMidYMid meet"}});a.addEventListener("DOMLoaded",function(){steady(a,el,how);noBg(a);if(how==="still")a.goToAndStop(Math.floor(a.totalFrames*best),true);});if(how!=="still")window.__hfLottie.push(a);});})();</script>`;
}


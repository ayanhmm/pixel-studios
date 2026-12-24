// ---- (2026-12-08, owner: "drag to re position + allow size adjustment of videos on the editor screen, maybe even crop in
// different shapes") a piece on a video track: its place and size on the frame (box: fractions of it; none = the whole
// frame), its edges cut off (crop: fractions of its own picture) and a shape. Drawn the way the export makes it
// (FilmEditor.geo and shape): fit = all of what's left shows in its box, fill = it covers its box.
const FE_SHAPES = [["rect", "▭ Rectangle"], ["rounded", "▢ Rounded"], ["circle", "◯ Circle / oval"], ["heart", "♥ Heart"], ["star", "★ Star"], ["diamond", "◆ Diamond"]];
const fePlaced = (x) => !!(x.box || x.crop || (x.shape && x.shape !== "rect"));
const feBox = (x) => x.box || { x: 0, y: 0, w: 1, h: 1 };
function feGeo(x, W, H, sw, sh) {   // in px of a frame W × H: the region (rx, ry, rw, rh) and the picture in it (mx, my, mw, mh)
  const b = feBox(x), c = x.crop || {}, l = c.l || 0, t = c.t || 0, cw = sw * (1 - l - (c.r || 0)), ch = sh * (1 - t - (c.b || 0));
  const bx = b.x * W, by = b.y * H, bw = b.w * W, bh = b.h * H;
  if (x.fit === "fill") { const k = Math.max(bw / cw, bh / ch); return { rx: bx, ry: by, rw: bw, rh: bh, mw: sw * k, mh: sh * k, mx: (bw - cw * k) / 2 - l * sw * k, my: (bh - ch * k) / 2 - t * sh * k }; }
  const k = Math.min(bw / cw, bh / ch), rw = cw * k, rh = ch * k;
  return { rx: bx + (bw - rw) / 2, ry: by + (bh - rh) / 2, rw, rh, mw: sw * k, mh: sh * k, mx: -l * sw * k, my: -t * sh * k };
}
function feShapePath(shape, w, h) {   // the same points as FilmEditor.shape
  const P = (a, b) => `${(a * w).toFixed(1)} ${(b * h).toFixed(1)}`;
  if (shape === "diamond") return `M${P(0.5, 0)}L${P(1, 0.5)}L${P(0.5, 1)}L${P(0, 0.5)}Z`;
  if (shape === "star") { let d = ""; for (let k = 0; k < 10; k++) { const a = (-90 + 36 * k) * Math.PI / 180, r = k % 2 ? 0.2 : 0.5; d += `${k ? "L" : "M"}${P(0.5 + r * Math.cos(a), 0.55 + r * Math.sin(a))}`; } return d + "Z"; }
  if (shape === "heart") return `M${P(.5, .95)}C${P(.2, .72)} ${P(0, .55)} ${P(0, .32)}C${P(0, .14)} ${P(.14, .02)} ${P(.3, .02)}C${P(.4, .02)} ${P(.47, .08)} ${P(.5, .17)}C${P(.53, .08)} ${P(.6, .02)} ${P(.7, .02)}C${P(.86, .02)} ${P(1, .14)} ${P(1, .32)}C${P(1, .55)} ${P(.8, .72)} ${P(.5, .95)}Z`;
  return "";
}
function feLayerGeo(el, x) {
  const rg = el.parentElement, scr = $(".fe-screen", FE.root);
  if (!fePlaced(x)) { rg.style.cssText = ""; el.style.cssText = `object-fit:${x.fit === "fill" ? "cover" : "contain"}`; return; }
  const sw = el.videoWidth || el.naturalWidth, sh = el.videoHeight || el.naturalHeight;
  if (!sw || !sh) { rg.style.visibility = "hidden"; return; }
  const g = feGeo(x, scr.clientWidth, scr.clientHeight, sw, sh), sp = x.shape || "rect", r = Math.max(0, Math.min(0.5, x.round ?? 0.12)) * Math.min(g.rw, g.rh);
  const clip = sp === "circle" ? "clip-path:ellipse(50% 50% at 50% 50%);" : ["heart", "star", "diamond"].includes(sp) ? `clip-path:path("${feShapePath(sp, g.rw, g.rh)}");` : sp === "rounded" ? `border-radius:${r.toFixed(1)}px;` : "";
  rg.style.cssText = `left:${g.rx}px;top:${g.ry}px;width:${g.rw}px;height:${g.rh}px;right:auto;bottom:auto;${clip}`;
  el.style.cssText = `left:${g.mx}px;top:${g.my}px;width:${g.mw}px;height:${g.mh}px;max-width:none;max-height:none;object-fit:fill`;
}
// the handles on the screen for the one selected piece on a video track while it shows: drag it to move it, its corners
// and edges to size it (⇧ keeps its shape); in ✂ Crop, its edges cut it instead
function feHandles() {
  const scr = FE.root && $(".fe-screen", FE.root);
  if (!scr) return;
  let hb = $(".fe-hbox", scr);
  const x = FE.sel.size === 1 ? feItem([...FE.sel][0]) : null, tr = x && feTrack(x.track);
  const show = x && tr && tr.kind === "video" && !tr.hide && !tr.lock && !x.missing && FE.t >= x.at && FE.t < feEnd(x) && !FE.playing;
  if (!show) { hb?.remove(); return; }
  if (!hb) {
    hb = Object.assign(document.createElement("div"), { className: "fe-hbox" });
    hb.innerHTML = ["nw", "n", "ne", "e", "se", "s", "sw", "w"].map((k) => `<i data-hh="${k}" class="${k}"></i>`).join("");
    hb.addEventListener("pointerdown", feHandleDown);
    scr.append(hb);
  }
  const W = scr.clientWidth, H = scr.clientHeight, crop = FE.hm === "crop", el = FE.els.get(x.id);
  let r = (() => { const b = feBox(x); return { rx: b.x * W, ry: b.y * H, rw: b.w * W, rh: b.h * H }; })();
  if (crop && el && (el.videoWidth || el.naturalWidth)) r = feGeo(x, W, H, el.videoWidth || el.naturalWidth, el.videoHeight || el.naturalHeight);
  hb.dataset.id = x.id;
  hb.classList.toggle("crop", crop);
  hb.style.cssText = `left:${r.rx}px;top:${r.ry}px;width:${r.rw}px;height:${r.rh}px`;
  hb.dataset.tip = crop ? "Drag an edge to cut that side off (✂ Crop, in its settings: back to ✥ Move and size)" : "Drag to move it; drag a corner or edge to size it (⇧ keeps its shape). Its settings on the right: place, crop and shape";
}
function feHandleDown(e) {
  if (e.button !== 0) return;
  const hb = e.currentTarget, x = feItem(hb.dataset.id), scr = $(".fe-screen", FE.root);
  if (!x) return;
  e.preventDefault(); e.stopPropagation();
  const k = e.target.dataset.hh || "", W = scr.clientWidth, H = scr.clientHeight, x0 = e.clientX, y0 = e.clientY, before = JSON.stringify(FE.doc);
  const b0 = { ...feBox(x) }, c0 = { l: 0, t: 0, r: 0, b: 0, ...(x.crop || {}) }, crop = FE.hm === "crop", rect0 = hb.getBoundingClientRect();
  let moved = false;
  const snap = (v, marks, px, size) => { for (const m of marks) if (Math.abs(v - m) * size < px) return m; return v; };
  pointerDrag(hb, e, (ev) => {
    const dx = (ev.clientX - x0) / W, dy = (ev.clientY - y0) / H;
    if (!moved && Math.abs(ev.clientX - x0) + Math.abs(ev.clientY - y0) < 3) return;
    moved = true;
    if (crop) {   // an edge cuts its side: the share of the picture that's left, by how far it moved over what shows
      if (!k) return;
      const fx = (ev.clientX - x0) / Math.max(1, rect0.width) * (1 - c0.l - c0.r), fy = (ev.clientY - y0) / Math.max(1, rect0.height) * (1 - c0.t - c0.b), c = { ...c0 };
      if (k.includes("w")) c.l = Math.max(0, Math.min(0.9, 0.95 - c0.r, c0.l + fx));
      if (k.includes("e")) c.r = Math.max(0, Math.min(0.9, 0.95 - c0.l, c0.r - fx));
      if (k.includes("n")) c.t = Math.max(0, Math.min(0.9, 0.95 - c0.b, c0.t + fy));
      if (k.includes("s")) c.b = Math.max(0, Math.min(0.9, 0.95 - c0.t, c0.b - fy));
      for (const q of ["l", "t", "r", "b"]) c[q] = Math.round(c[q] * 1000) / 1000;
      if (c.l || c.t || c.r || c.b) x.crop = c; else delete x.crop;
    } else {
      const b = { ...b0 };
      if (!k) { b.x = b0.x + dx; b.y = b0.y + dy;   // moved: its edges and middle stick to the frame's
        if (!(ev.metaKey || ev.ctrlKey)) { b.x = snap(b.x, [0, 0.5 - b.w / 2, 1 - b.w], 8, W); b.y = snap(b.y, [0, 0.5 - b.h / 2, 1 - b.h], 8, H); } }
      else {
        if (k.includes("w")) { b.x = Math.min(b0.x + b0.w - 0.05, b0.x + dx); b.w = b0.x + b0.w - b.x; }
        if (k.includes("e")) b.w = Math.max(0.05, b0.w + dx);
        if (k.includes("n")) { b.y = Math.min(b0.y + b0.h - 0.05, b0.y + dy); b.h = b0.y + b0.h - b.y; }
        if (k.includes("s")) b.h = Math.max(0.05, b0.h + dy);
        if (ev.shiftKey && k.length === 2) {   // a corner with ⇧: its shape kept
          const s = Math.max(b.w / b0.w, b.h / b0.h);
          b.w = b0.w * s; b.h = b0.h * s;
          if (k.includes("w")) b.x = b0.x + b0.w - b.w;
          if (k.includes("n")) b.y = b0.y + b0.h - b.h;
        }
      }
      b.x = Math.max(-1, Math.min(1.9, b.x)); b.y = Math.max(-1, Math.min(1.9, b.y)); b.w = Math.min(3, b.w); b.h = Math.min(3, b.h);
      for (const q of ["x", "y", "w", "h"]) b[q] = Math.round(b[q] * 1000) / 1000;
      if (b.x === 0 && b.y === 0 && b.w === 1 && b.h === 1) delete x.box; else x.box = b;
    }
    feSync(false);
  }, () => {
    if (!moved) return;
    FE.hist.push({ label: crop ? `Cropped “${x.name}”` : k ? `Sized “${x.name}”` : `Moved “${x.name}” on the screen`, doc: before });
    if (FE.hist.length > 150) FE.hist.shift();
    FE.fut = [];
    feDirty(); feInsp();
  });
}
function feCut(dir) {
  const ts = [...new Set(FE.doc.items.flatMap((x) => [x.at, feEnd(x)]).concat(0))].sort((a, b) => a - b);
  const t = dir > 0 ? ts.find((v) => v > FE.t + 0.001) : [...ts].reverse().find((v) => v < FE.t - 0.001);
  if (t != null) { fePause(); feSeek(t); }
}


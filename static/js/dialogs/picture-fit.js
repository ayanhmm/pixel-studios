// ------------------------------------------------------------ Crop and resize a picture to the size a maker needs (2026-12-27, owner)
// Some makers need a picture of an exact size (a blocky character's skin: 64×64). One of another size isn't refused: this window opens
// over the maker, shows the picture with a box on it and, beside it, what comes out. Drag the box or its edges, or type its place.
//   const canvas = await pictureFit(file, { title, why, sizes: [{ name, w, h }], sharp: true })   → a canvas of the size, or null (Cancel)
// sharp: each small square takes one colour of the picture (pixel art); off: the colours are blended (photos, drawings).
// The picture is only read here, on this Mac: nothing is saved until the maker is.
const FIT_MIN = 4;   // the smallest box, in the picture's own pixels
/** A chosen file → its picture, or a plain sentence why not. */
async function chosenPicture(file) {
  const img = new Image(), url = URL.createObjectURL(file);
  try { img.src = url; await img.decode(); if (!img.naturalWidth || !img.naturalHeight) throw new Error(); return img; }
  catch { throw new Error("That file isn't a picture the studio can read. Use a PNG, JPG or WebP."); }
  finally { URL.revokeObjectURL(url); }
}
/** The biggest box of a shape (width / height) in the middle of a picture. */
function fitBiggest(W, H, ratio) {
  const w = Math.min(W, H * ratio), h = w / ratio;
  return { x: Math.round((W - w) / 2), y: Math.round((H - h) / 2), w: Math.round(w), h: Math.round(h) };
}
/** The part of a picture inside a box, at a size. */
function fitDraw(img, b, w, h, sharp) {
  const cv = Object.assign(document.createElement("canvas"), { width: w, height: h }), g = cv.getContext("2d");
  if (!sharp) { g.imageSmoothingQuality = "high"; g.drawImage(img, b.x, b.y, b.w, b.h, 0, 0, w, h); return cv; }
  // the colour in the middle of each square, so squares drawn big (a skin saved at ten times its size) come back exactly
  const src = Object.assign(document.createElement("canvas"), { width: b.w, height: b.h }), sg = src.getContext("2d", { willReadFrequently: true });
  sg.drawImage(img, b.x, b.y, b.w, b.h, 0, 0, b.w, b.h);
  const from = sg.getImageData(0, 0, b.w, b.h).data, out = g.createImageData(w, h);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const i = (Math.floor((y + 0.5) * b.h / h) * b.w + Math.floor((x + 0.5) * b.w / w)) * 4;
    out.data.set(from.subarray(i, i + 4), (y * w + x) * 4);
  }
  g.putImageData(out, 0, 0);
  return cv;
}
async function pictureFit(file, { title = "Crop and resize", why = "", sizes, sharp = false }) {
  const img = await chosenPicture(file), W = img.naturalWidth, H = img.naturalHeight;
  const closest = sizes.map((s, i) => [Math.abs(Math.log((W / H) / (s.w / s.h))), i]).sort((a, b) => a[0] - b[0] || a[1] - b[1])[0][1];
  let size = sizes[closest], keep = true, box = fitBiggest(W, H, size.w / size.h);
  const whole = () => ({ x: 0, y: 0, w: W, h: H }), k = Math.min(420 / W, 420 / H), num = (id, name) => `<label class="fit-num"><span>${name}</span><input type="number" step="1" data-fit="${id}"></label>`;
  const d = document.createElement("dialog"); d.className = "fit-win"; d.setAttribute("aria-label", title);
  d.innerHTML = `<h2>${esc(title)}</h2><p class="muted fit-why">${esc(why)} This picture is ${W}×${H}. Put the box round the part you want: it is resized for you.</p>
    <div class="fit-cols"><div class="crop-stage fit-stage" style="width:${Math.max(40, Math.round(W * k))}px;aspect-ratio:${W}/${H}"><img alt="The picture you chose" draggable="false" class="${sharp ? "is-sharp" : ""}">
        <div class="crop-keep" tabindex="0" role="group" aria-label="The part that is kept: arrow keys move it, plus and minus resize it">${["n", "s", "e", "w", "ne", "nw", "se", "sw"].map((h) => `<i class="h h-${h}" data-h="${h}"></i>`).join("")}</div></div>
      <div class="fit-side"><b>What you get</b><canvas class="fit-out ${sharp ? "is-sharp" : ""}" role="img" aria-label="The picture as it will be used"></canvas>
        <label>Size <select class="fit-size">${sizes.map((s, i) => `<option value="${i}" ${i === closest ? "selected" : ""}>${esc(s.name)}</option>`).join("")}</select></label>
        <div class="fit-nums">${num("x", "Left")}${num("y", "Top")}${num("w", "Width")}${num("h", "Height")}</div>
        <label class="check" data-tip="Off: the box can be any shape, and what is in it is stretched to the size"><input type="checkbox" role="switch" class="fit-keep" checked> Keep the shape</label>
        <label class="check" data-tip="On for pixel pictures: every small square keeps one clean colour. Off for photos and smooth drawings: the colours are blended"><input type="checkbox" role="switch" class="fit-sharp" ${sharp ? "checked" : ""}> Sharp squares</label>
        <div class="row fit-quick"><button type="button" class="ghost small fit-whole" data-tip="Everything in the picture, stretched if its shape is another">Whole picture</button><button type="button" class="ghost small fit-big" data-tip="As much of the picture as this shape allows">Biggest box</button></div></div></div>
    <div class="row window-buttons"><button type="button" class="ghost fit-no">Cancel</button><button type="button" class="fit-yes">Use this picture</button></div>`;
  const q = (s) => $(s, d), pic = q(".fit-stage img"), keepEl = q(".crop-keep");
  const shown = document.createElement("canvas"), z = Math.min(1, 1200 / Math.max(W, H)); shown.width = Math.max(1, Math.round(W * z)); shown.height = Math.max(1, Math.round(H * z));
  shown.getContext("2d").drawImage(img, 0, 0, shown.width, shown.height); pic.src = shown.toDataURL("image/png");
  const ratio = () => size.w / size.h, clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  /** Sets the box, kept inside the picture and, with the shape kept, in the shape (from its width). ax, ay: the side that stays (0 left / top, 1 right / bottom). */
  const put = (b, ax = 0, ay = 0) => {
    let w = clamp(b.w, FIT_MIN, W), h = clamp(b.h, FIT_MIN, H);
    if (keep) { const right = b.x + b.w * ax, low = b.y + b.h * ay, roomW = ax ? right : W - Math.max(0, b.x), roomH = ay ? low : H - Math.max(0, b.y); w = Math.max(Math.min(W, H * ratio(), FIT_MIN), Math.min(w, roomW, roomH * ratio())); h = w / ratio(); b = { x: ax ? right - w : b.x, y: ay ? low - h : b.y }; }
    w = clamp(Math.round(w), 1, W); h = clamp(Math.round(h), 1, H);
    box = { x: clamp(Math.round(b.x), 0, W - w), y: clamp(Math.round(b.y), 0, H - h), w, h }; draw();
  };
  const draw = () => {
    Object.assign(keepEl.style, { left: `${box.x / W * 100}%`, top: `${box.y / H * 100}%`, width: `${box.w / W * 100}%`, height: `${box.h / H * 100}%` });
    $$("[data-fit]", d).forEach((i) => { if (document.activeElement !== i) i.value = box[i.dataset.fit]; });
    const out = q(".fit-out"), cv = fitDraw(img, box, size.w, size.h, q(".fit-sharp").checked); out.width = size.w; out.height = size.h; out.style.aspectRatio = `${size.w}/${size.h}`; out.getContext("2d").drawImage(cv, 0, 0);
  };
  q(".fit-stage").onpointerdown = (e) => {
    const h = e.target.dataset?.h || (e.target === keepEl ? "move" : ""); if (!h) return;
    e.preventDefault(); keepEl.focus(); const r = q(".fit-stage").getBoundingClientRect(), was = { ...box }, x0 = e.clientX, y0 = e.clientY; keepEl.classList.add("dragging");
    const move = (ev) => {
      const dx = (ev.clientX - x0) * W / r.width, dy = (ev.clientY - y0) * H / r.height;
      if (h === "move") { box = { ...was, x: clamp(Math.round(was.x + dx), 0, W - was.w), y: clamp(Math.round(was.y + dy), 0, H - was.h) }; draw(); return; }
      const left = h.includes("w"), top = h.includes("n"); let w = was.w + (left ? -dx : h.includes("e") ? dx : 0), t = was.h + (top ? -dy : h.includes("s") ? dy : 0);
      if (keep) { if (h === "n" || h === "s") w = t * ratio(); else if (h.length === 2) w = Math.max(w, t * ratio()); w = Math.max(FIT_MIN, w); t = w / ratio(); }
      w = Math.max(FIT_MIN, w); t = Math.max(FIT_MIN, t);
      put({ x: left ? was.x + was.w - w : was.x, y: top ? was.y + was.h - t : was.y, w, h: t }, left ? 1 : 0, top ? 1 : 0);
    };
    const up = () => { keepEl.classList.remove("dragging"); removeEventListener("pointermove", move); removeEventListener("pointerup", up); removeEventListener("pointercancel", up); };
    addEventListener("pointermove", move); addEventListener("pointerup", up); addEventListener("pointercancel", up);
  };
  keepEl.onkeydown = (e) => {
    const n = e.shiftKey ? 10 : 1, go = { ArrowLeft: [-n, 0], ArrowRight: [n, 0], ArrowUp: [0, -n], ArrowDown: [0, n] }[e.key], grow = { "+": n, "=": n, "-": -n, _: -n }[e.key];
    if (go) { e.preventDefault(); box = { ...box, x: clamp(box.x + go[0], 0, W - box.w), y: clamp(box.y + go[1], 0, H - box.h) }; draw(); }
    else if (grow) { e.preventDefault(); put({ ...box, w: box.w + grow, h: box.h + grow }); }
  };
  $$("[data-fit]", d).forEach((i) => { i.oninput = () => { const v = Number(i.value); if (i.value === "" || !Number.isFinite(v)) return; const f = i.dataset.fit; if (f === "x") box = { ...box, x: clamp(Math.round(v), 0, W - box.w) }; else if (f === "y") box = { ...box, y: clamp(Math.round(v), 0, H - box.h) }; else return put({ ...box, [f]: v, ...(keep && f === "h" ? { w: v * ratio() } : {}) }); draw(); }; i.onblur = draw; });
  q(".fit-size").onchange = (e) => { size = sizes[e.target.value]; keep ? put(fitBiggest(W, H, ratio())) : draw(); };
  q(".fit-keep").onchange = (e) => { keep = e.target.checked; keep ? put(box) : draw(); };
  q(".fit-sharp").onchange = draw;
  q(".fit-whole").onclick = () => { if (Math.abs(W / H / ratio() - 1) > 0.002) { keep = false; q(".fit-keep").checked = false; } box = whole(); draw(); };
  q(".fit-big").onclick = () => { keep = true; q(".fit-keep").checked = true; box = fitBiggest(W, H, ratio()); draw(); };
  document.body.append(d);
  return new Promise((res) => {
    const done = (v) => { if (d.open) d.close(); d.remove(); res(v); };
    q(".fit-no").onclick = () => done(null);
    q(".fit-yes").onclick = () => done(fitDraw(img, box, size.w, size.h, q(".fit-sharp").checked));
    d.oncancel = (e) => { if (e.target !== d) return; e.preventDefault(); done(null); };   // Esc
    draw(); d.showModal(); keepEl.focus();
  });
}

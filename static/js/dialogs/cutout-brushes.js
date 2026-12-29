// ---- Erase and Bring back (2026-12-29): finishing a cut-out's clean-up by hand, on the After side of Clean up
// (cutout-clean.js). Erase makes what's under the brush see-through; Bring back paints it back from the original picture.
// Size, Zoom and Undo; the result is drawn at the cut-out's full size and sent as a PNG (/images/<id>/cutout/brushed).
const CC_ZOOM = [[1, "Fit"], [2, "2×"], [4, "4×"]];
function ccBrushHtml() {
  return `<div class="row cc-brushes" style="gap:12px;flex-wrap:wrap;align-items:center">
    <span role="radiogroup" aria-label="Brush" class="row" style="gap:6px;align-items:center">Brush
      ${[["", "None"], ["erase", "Erase"], ["back", "Bring back"]].map(([k, l], i) => `<label class="cc-on"><input type="radio" name="cc-brush" value="${k}" ${i === 0 ? "checked" : ""}> ${l}</label>`).join("")}</span>
    <label class="row" style="gap:6px;align-items:center">Size <input type="range" class="cc-size" min="2" max="120" value="24" aria-label="Brush size"></label>
    <label class="row" style="gap:6px;align-items:center">Zoom <select class="cc-zoom" aria-label="Zoom">${CC_ZOOM.map(([k, l]) => `<option value="${k}">${l}</option>`).join("")}</select></label>
    <button type="button" class="ghost small cc-brush-undo" disabled>Undo</button>
  </div>`;
}
/** Wires the brushes in root. full(): a promise of the After picture at full size (a data address); original: the
 *  picture it was cut from; changed(n): called with the number of strokes so far. Answers {strokes(), blob()}. */
function ccBrushes(root, { full, original, changed = () => {} }) {
  const view = $(".cc-after", root).parentElement, img = $(".cc-after", root), undoBtn = $(".cc-brush-undo", root);
  let cv = null, g = null, orig = null, steps = [], dropped = 0, down = false, last = null;   // dropped: strokes older than Undo reaches
  const load = (u) => new Promise((ok, no) => { const i = new Image(); i.onload = () => ok(i); i.onerror = () => no(new Error("The picture couldn't be loaded.")); i.src = u; });
  const ready = async () => {   // the canvas, first time a brush is picked
    if (cv) return;
    const [after, o] = await Promise.all([full().then(load), load(original).catch(() => null)]);
    cv = document.createElement("canvas"); cv.className = "cc-canvas"; cv.width = after.naturalWidth; cv.height = after.naturalHeight;
    cv.setAttribute("aria-label", "The cleaned cut-out: draw on it to erase or bring back");
    g = cv.getContext("2d", { willReadFrequently: true }); g.drawImage(after, 0, 0); orig = o;
    img.hidden = true; view.append(cv); zoom();
    cv.addEventListener("pointerdown", (e) => { if (!tool()) return; e.preventDefault(); try { cv.setPointerCapture(e.pointerId); } catch { /* a pointer the page didn't start (a test, a pen gone) can't be captured */ } remember(); down = true; last = at(e); dab(last, last); });
    cv.addEventListener("pointermove", (e) => { if (!down) return; const p = at(e); dab(last, p); last = p; });
    const up = () => { if (down) { down = false; changed(steps.length + dropped); } };
    cv.addEventListener("pointerup", up); cv.addEventListener("pointercancel", up);
  };
  const tool = () => $('input[name="cc-brush"]:checked', root)?.value || "";
  const size = () => Number($(".cc-size", root).value) || 24;
  const at = (e) => { const r = cv.getBoundingClientRect(); return [(e.clientX - r.left) * cv.width / r.width, (e.clientY - r.top) * cv.height / r.height]; };
  const remember = () => { steps.push(g.getImageData(0, 0, cv.width, cv.height)); if (steps.length > 20) { steps.shift(); dropped++; } undoBtn.disabled = false; };
  const dab = ([x0, y0], [x1, y1]) => {   // a stroke from one point to the next, as a line of round dabs
    const r = size() / 2, n = Math.max(1, Math.ceil(Math.hypot(x1 - x0, y1 - y0) / (r / 3)));
    g.save(); g.beginPath();
    for (let i = 0; i <= n; i++) { const x = x0 + (x1 - x0) * i / n, y = y0 + (y1 - y0) * i / n; g.moveTo(x + r, y); g.arc(x, y, r, 0, Math.PI * 2); }
    if (tool() === "erase") { g.globalCompositeOperation = "destination-out"; g.fill(); }
    else if (orig) { g.clip(); g.drawImage(orig, 0, 0, cv.width, cv.height); }
    g.restore();
  };
  const zoom = () => {
    const k = Number($(".cc-zoom", root).value) || 1, el = cv || img;
    view.classList.toggle("cc-zoomed", k > 1);
    el.style.width = k > 1 ? `${k * 100}%` : ""; el.style.maxWidth = k > 1 ? "none" : ""; el.style.maxHeight = k > 1 ? "none" : "";
  };
  root.addEventListener("change", (e) => {
    if (e.target.name === "cc-brush" && e.target.value) ready().catch((err) => showError(err.message));
    if (e.target.classList.contains("cc-zoom")) zoom();
  });
  undoBtn.onclick = () => { const s = steps.pop(); if (s) g.putImageData(s, 0, 0); undoBtn.disabled = !steps.length; changed(steps.length + dropped); };
  root.addEventListener("keydown", (e) => { if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "z" && steps.length) { e.preventDefault(); undoBtn.click(); } });
  return {
    strokes: () => steps.length + dropped,
    /** Starts again from a new After (another strength), when nothing is drawn yet. */
    reset: () => { if (!cv || steps.length + dropped) return; cv.remove(); cv = null; img.hidden = false; zoom(); if (tool()) ready().catch((err) => showError(err.message)); },
    blob: () => new Promise((ok) => cv.toBlob(ok, "image/png")),
  };
}

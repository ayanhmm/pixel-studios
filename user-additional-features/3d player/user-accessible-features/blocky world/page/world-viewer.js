// Blocky world: 🧊 Walk around a 3D world (2026-12-25). The land (a saved world's recipe) as a real 3D place: drag to look, W A S D to move,
// Q and E to go down and up (or the wheel to move forward and back), a preset view to jump to, the time and the weather to change, your own 3D things
// of Catalog → Images to stand in it (or walk to the building), 📷 to keep the present view as a picture and 🎬 to record a camera flight as a
// video (Catalog → Videos) for a scene's background. opts: {image} (a saved world's picture) or {spec} (a recipe). Names start with bw.

async function bwWalk(opts = {}) {
  const image = opts.image || null, spec0 = opts.spec || (image ? await bwRecipeOf(image) : null);
  if (!spec0) { showError("That picture has no world recipe in it, so it can't be opened in 3D. Build a world, then save it: its picture then carries the recipe."); return; }
  const st = bwModern(spec0);
  let S3 = null, people = [], live = true, busy = false, raf = 0, t0 = performance.now(), again = 0, view = null;   // view: a flight being previewed {flight, secs, from}
  const keys = new Set(), cam = { x: 0, y: 0, z: 0, yaw: 0, pitch: 0, fov: 62 };
  const host = opts.host || null, root = () => host || $("#modal-body"), note = (t) => { const n = $(".bw3-note", root()); if (n) n.textContent = t; };
  const dir = () => [Math.sin(cam.yaw) * Math.cos(cam.pitch), Math.sin(cam.pitch), -Math.cos(cam.yaw) * Math.cos(cam.pitch)];   // yaw 0 looks along -z (north)
  const camera = () => { const d = dir(); return { pos: [cam.x, cam.y, cam.z], look: [cam.x + d[0] * 10, cam.y + d[1] * 10, cam.z + d[2] * 10], fov: cam.fov, free: true }; };
  const jump = (view) => {   // a preset view: where bwCamera puts the camera, as a position and a way of looking
    const c = bwCamera(S3.w, view, 1), d = [c.look[0] - c.pos[0], c.look[1] - c.pos[1], c.look[2] - c.pos[2]], len = Math.hypot(...d) || 1;
    Object.assign(cam, { x: c.pos[0], y: c.pos[1], z: c.pos[2], yaw: Math.atan2(d[0], -d[2]), pitch: Math.asin(d[1] / len), fov: c.fov });
  };
  const build = async () => {   // (re)make the scene: first time, and when the time of day or the weather changes
    note("Building the land…");
    cancelAnimationFrame(raf); S3?.dispose();
    const host = $(".bw3-stage", root()), old = $(".bw3-cv", root()), cv = document.createElement("canvas"); cv.className = "bw3-cv"; cv.width = 960; cv.height = 560; cv.tabIndex = 0; old ? old.replaceWith(cv) : host.prepend(cv);
    S3 = await bwScene(st, cv, 960, 560); if (!live) { S3.dispose(); return; }
    people = await bwPlaceModels(S3, st.models);
    if (cam.x === 0 && cam.z === 0) jump("front");
    wireCanvas(cv); note("Drag to look · W A S D to move · Q E down and up · the wheel moves forward and back.");
    loop();
  };
  const loop = () => {
    if (!live || !S3) return;
    if (!busy) {
      const sp = (keys.has("shift") ? 0.5 : 0.18), f = dir(), r = [Math.cos(cam.yaw), 0, Math.sin(cam.yaw)];
      for (const [k, v] of [["w", 1], ["s", -1]]) if (keys.has(k)) { cam.x += f[0] * sp * v; cam.y += f[1] * sp * v; cam.z += f[2] * sp * v; }
      for (const [k, v] of [["d", 1], ["a", -1]]) if (keys.has(k)) { cam.x += r[0] * sp * v; cam.z += r[2] * sp * v; }
      if (keys.has("e")) cam.y += sp; if (keys.has("q")) cam.y -= sp;
      const t = (performance.now() - t0) / 1000;
      people.forEach((p) => p.update(((t % 8) / 8), t));
      let c = camera();
      if (view) { const u = (performance.now() - view.from) / 1000 / view.secs; if (u >= 1) stopView(); else { c = bwFlightCam(S3.w, view.flight, u); people.forEach((p) => p.update(u, t)); } }
      S3.aim(c); S3.draw();
    }
    raf = requestAnimationFrame(loop);
  };
  const stopView = () => { view = null; const b = $(".bw3-prev", root()); if (b) b.textContent = "▶ Preview the flight"; note("Drag to look · W A S D to move · Q E down and up · the wheel moves forward and back."); };
  const wireCanvas = (cv) => {
    let drag = null;
    cv.onpointerdown = (e) => { drag = [e.clientX, e.clientY]; cv.setPointerCapture(e.pointerId); cv.focus(); };
    cv.onpointermove = (e) => { if (!drag) return; cam.yaw += (e.clientX - drag[0]) * 0.006; cam.pitch = Math.max(-1.4, Math.min(1.4, cam.pitch - (e.clientY - drag[1]) * 0.006)); drag = [e.clientX, e.clientY]; };
    cv.onpointerup = cv.onpointercancel = () => { drag = null; };
    cv.onwheel = (e) => { e.preventDefault(); const f = dir(), s = -Math.sign(e.deltaY) * 1.6; cam.x += f[0] * s; cam.y += f[1] * s; cam.z += f[2] * s; };
  };
  const onKey = (e) => { if (/input|select|textarea/i.test(e.target.tagName)) return; const k = e.key.toLowerCase(); if (["w", "a", "s", "d", "q", "e", "shift"].includes(k)) { e.type === "keydown" ? keys.add(k) : keys.delete(k); if (e.type === "keydown" && k !== "shift") e.preventDefault(); } };
  document.addEventListener("keydown", onKey); document.addEventListener("keyup", onKey);
  const options = (table, cur) => Object.entries(table).map(([k, v]) => `<option value="${esc(k)}" ${k === cur ? "selected" : ""}>${esc(bwLabel(v))}</option>`).join("");
  const markup = (host ? "" : `<h2>🧊 Walk around: ${esc(st.name)}</h2>`) + `
    <div class="muted" style="font-size:12px;margin-bottom:6px">The same land as a real 3D place (same recipe and seed). Our own blocks, painted by the studio.</div>
    <div class="bw3-stage"><div class="muted bw3-note" role="status" aria-live="polite" style="font-size:12px;margin-top:6px"></div></div>
    <div class="bw3-bar"><label>Go to <select class="bw3-view" aria-label="A view to jump to">${Object.entries(BW_VIEWS).map(([k, v]) => `<option value="${k}">${esc(v)}</option>`).join("")}</select></label>
      <label>Time <select class="bw3-time">${options(BW_TIMES, st.time)}</select></label><label>Weather <select class="bw3-weather">${options(BW_WEATHER, st.weather)}</select></label></div>
    ${host ? "" : `<details class="bw-sec" open><summary>Your own 3D things in it: <b class="bw-now bw3-mnow">${st.models.length || "none"}</b></summary><div class="bw3-models bw-models">${bwModelsHtml(st)}</div></details>`}
    <div class="bw3-bar"><label>Save the view as <select class="bw3-shape">${Object.entries(BW_SHAPES).map(([k, v]) => `<option value="${k}" ${k === st.shape ? "selected" : ""}>${esc(v[0])}</option>`).join("")}</select></label><button type="button" class="ghost small bw3-shot">📷 Save this view as a picture</button></div>
    <div class="bw3-bar"><label>Camera flight <select class="bw3-flight">${Object.entries(BW_FLIGHTS).map(([k, v]) => `<option value="${k}">${esc(v)}</option>`).join("")}</select></label>
      <label>Seconds <input type="number" class="bw3-secs" min="3" max="20" value="6" style="width:64px"></label><button type="button" class="ghost small bw3-prev">▶ Preview the flight</button><button type="button" class="ghost small bw3-rec">🎬 Record the flight as a video</button><span class="muted bw3-prog" style="font-size:12px"></span></div>
    <div class="muted" style="font-size:12px">The video goes to Catalog → Videos (tags: background, blocky world, camera flight): use it as a scene's background in its BG tab. Recording runs in real time and needs the studio open in Chrome or Safari.</div>
    ${host ? `<div class="row" style="margin-top:12px;justify-content:flex-end"><button type="button" class="ghost bw3-stop">■ Close the preview</button></div>` : `<div class="row" style="margin-top:12px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`}`;
  const teardown = () => { live = false; cancelAnimationFrame(raf); document.removeEventListener("keydown", onKey); document.removeEventListener("keyup", onKey); S3?.dispose(); S3 = null; };
  if (host) host.innerHTML = markup;
  else modal(markup, async () => true, { cls: "wide xwide", nodirty: true, onClose: () => { teardown(); refresh(true); opts.back?.(); } });
  if (!host) { root().dataset.nodirty = ""; MODAL.dirty = false; }   // (nothing here is a form to save: the changes are only looked at)
  const r = root(), sync = () => { st.time = $(".bw3-time", r).value; st.weather = $(".bw3-weather", r).value; };
  $(".bw3-view", r).onchange = (e) => { if (S3) jump(e.target.value); };
  for (const sel of [".bw3-time", ".bw3-weather"]) $(sel, r).onchange = async () => { sync(); await build(); };
  if ($(".bw3-models", r)) bwModelsWire($(".bw3-models", r), st, () => { $(".bw3-mnow", r).textContent = st.models.length || "none"; clearTimeout(again); again = setTimeout(build, 300); });   // (the land is built again with the list)
  $(".bw3-shot", r).onclick = async () => {
    if (!S3 || busy) return; busy = true; const b = $(".bw3-shot", r); b.disabled = true; note("Drawing it full size…");
    try { const got = await bwShot(S3, st, camera(), `${st.name} (3D view)`, $(".bw3-shape", r).value); if (got?.id) toast("Saved to Catalog → Images (a background)"); }
    catch (e) { showError("The picture couldn't be saved: " + String(e.message || e).slice(0, 160)); }
    busy = false; b.disabled = false; note("Drag to look · W A S D to move · Q E down and up.");
  };
  $(".bw3-prev", r).onclick = () => {   // the flight's camera plays on the canvas here, as it will be recorded (the shape of the picture aside)
    if (!S3) return; if (view) { stopView(); return; }
    view = { flight: $(".bw3-flight", r).value, secs: Math.max(3, Math.min(20, +$(".bw3-secs", r).value || 6)), from: performance.now() };
    $(".bw3-prev", r).textContent = "■ Stop the preview"; note("Previewing the flight… (press again to stop)");
  };
  $(".bw3-rec", r).onclick = async () => {
    if (!S3 || busy) return; busy = true; const b = $(".bw3-rec", r); b.disabled = true;
    try {
      const got = await bwSaveFlight(st, { flight: $(".bw3-flight", r).value, seconds: +$(".bw3-secs", r).value || 6, shape: $(".bw3-shape", r).value }, {}, (u) => { const p = $(".bw3-prog", r); if (p) p.textContent = `Recording… ${Math.round(u * 100)}%`; });
      if (got?.id) toast("Saved to Catalog → Videos (a background video)");
    } catch (e) { showError("The flight couldn't be recorded: " + String(e.message || e).slice(0, 200)); }
    busy = false; b.disabled = false; const p = $(".bw3-prog", r); if (p) p.textContent = "";
  };
  if (host) $(".bw3-stop", r).onclick = () => { teardown(); host.innerHTML = ""; opts.onStop?.(); };
  build();
}

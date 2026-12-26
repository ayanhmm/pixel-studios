// 3D worlds: 🧊 Walk around a 3D world (2026-12-25). The land (a saved world's recipe) as a real 3D place: drag to look, W A S D to move,
// Q and E to go down and up (or the wheel to move forward and back), a preset view to jump to, the time and the weather to change, your own 3D things
// of the library's Images to stand in it (or walk to the building), 📷 to keep the present view as a picture and 🎬 to record a camera flight as a
// video (the library's Videos) for a scene's background. opts: {image} (a saved world's picture) or {spec} (a recipe). Names start with wd.

// (2026-12-26, owner) how fast you move: ¼ to 6 times the usual pace, set with the slider, its − and ＋, or the [ and ] keys. Kept while the page is open.
const WD_WALK = { speed: 1, steps: [0.25, 0.5, 0.75, 1, 1.5, 2, 3, 4, 6], say: "Drag to look · W A S D to move · Q E down and up · the wheel moves forward and back · [ ] slower and faster · Shift runs." };
const wdPace = (n) => `${n}×`;
async function wdWalk(opts = {}) {
  const image = opts.image || null, spec0 = opts.spec || (image ? await wdRecipeOf(image) : null);
  if (!spec0) { showError("That picture has no world recipe in it, so it can't be opened in 3D. Build a world, then save it: its picture then carries the recipe."); return; }
  const st = wdModern(spec0);
  let S3 = null, people = [], live = true, busy = false, raf = 0, t0 = performance.now(), last = 0, again = 0, view = null;   // view: a flight being previewed {flight, secs, from}
  const keys = new Set(), cam = { x: 0, y: 0, z: 0, yaw: 0, pitch: 0, fov: 62 };
  const host = opts.host || null, root = () => host || $("#modal-body"), note = (t) => { const n = $(".wd3-note", root()); if (n) n.textContent = t; };
  const dir = () => [Math.sin(cam.yaw) * Math.cos(cam.pitch), Math.sin(cam.pitch), -Math.cos(cam.yaw) * Math.cos(cam.pitch)];   // yaw 0 looks along -z (north)
  const camera = () => { const d = dir(); return { pos: [cam.x, cam.y, cam.z], look: [cam.x + d[0] * 10, cam.y + d[1] * 10, cam.z + d[2] * 10], fov: cam.fov, free: true }; };
  const jump = (view) => {   // a preset view: where wdCamera puts the camera, as a position and a way of looking
    const c = wdCamera(S3.w, view, 1), d = [c.look[0] - c.pos[0], c.look[1] - c.pos[1], c.look[2] - c.pos[2]], len = Math.hypot(...d) || 1;
    Object.assign(cam, { x: c.pos[0], y: c.pos[1], z: c.pos[2], yaw: Math.atan2(d[0], -d[2]), pitch: Math.asin(d[1] / len), fov: c.fov });
  };
  const build = async () => {   // (re)make the scene: first time, and when the time of day or the weather changes
    note("Building the land…");
    cancelAnimationFrame(raf); S3?.dispose();
    const host = $(".wd3-stage", root()), old = $(".wd3-cv", root()), cv = document.createElement("canvas"); cv.className = "wd3-cv"; cv.width = 960; cv.height = 560; cv.tabIndex = 0; old ? old.replaceWith(cv) : host.prepend(cv);
    S3 = await wdKit(st).scene(st, cv, 960, 560); if (!live) { S3.dispose(); return; }
    people = await wdPlaceModels(S3, st.models);
    if (cam.x === 0 && cam.z === 0) jump("front");
    wireCanvas(cv); note(WD_WALK.say);
    loop();
  };
  const loop = () => {
    if (!live || !S3) return;
    const cv = $(".wd3-cv", root()), now = performance.now(), dt = Math.min(0.1, (now - last) / 1000); last = now;
    if (!busy && cv && cv.offsetParent) {   // (out of sight, on another tab: nothing is drawn, so it costs nothing)
      const sp = WD_WALK.speed * (keys.has("shift") ? 30 : 10.8) * dt, f = dir(), r = [Math.cos(cam.yaw), 0, Math.sin(cam.yaw)];
      for (const [k, v] of [["w", 1], ["s", -1]]) if (keys.has(k)) { cam.x += f[0] * sp * v; cam.y += f[1] * sp * v; cam.z += f[2] * sp * v; }
      for (const [k, v] of [["d", 1], ["a", -1]]) if (keys.has(k)) { cam.x += r[0] * sp * v; cam.z += r[2] * sp * v; }
      if (keys.has("e")) cam.y += sp; if (keys.has("q")) cam.y -= sp;
      const t = (performance.now() - t0) / 1000;
      people.forEach((p) => p.update(((t % 8) / 8), t));
      let c = camera();
      if (view) { const u = (performance.now() - view.from) / 1000 / view.secs; if (u >= 1) stopView(); else { c = wdFlightCam(S3.w, view.flight, u); people.forEach((p) => p.update(u, t)); } }
      S3.aim(c); S3.draw();
    }
    raf = requestAnimationFrame(loop);
  };
  const stopView = () => { view = null; const b = $(".wd3-prev", root()); if (b) b.textContent = "▶ Preview the flight"; note(WD_WALK.say); };
  const wireCanvas = (cv) => {
    let drag = null;
    cv.onpointerdown = (e) => { drag = [e.clientX, e.clientY]; cv.setPointerCapture(e.pointerId); cv.focus(); };
    cv.onpointermove = (e) => { if (!drag) return; cam.yaw += (e.clientX - drag[0]) * 0.006; cam.pitch = Math.max(-1.4, Math.min(1.4, cam.pitch - (e.clientY - drag[1]) * 0.006)); drag = [e.clientX, e.clientY]; };
    cv.onpointerup = cv.onpointercancel = () => { drag = null; };
    cv.onwheel = (e) => { e.preventDefault(); const f = dir(), s = -Math.sign(e.deltaY) * 1.6 * WD_WALK.speed; cam.x += f[0] * s; cam.y += f[1] * s; cam.z += f[2] * s; };
  };
  const pace = (by, to) => {   // the next step slower or faster (by), or straight to one (to)
    const S0 = WD_WALK.steps, i = to ?? Math.max(0, Math.min(S0.length - 1, S0.indexOf(WD_WALK.speed) + by));
    WD_WALK.speed = S0[i]; const r = $(".wd3-speed", root()), o = $(".wd3-pace", root()); if (r) { r.value = i; r.setAttribute("aria-valuetext", wdPace(S0[i])); } if (o) o.textContent = wdPace(S0[i]);
  };
  const onKey = (e) => { const cv = $(".wd3-cv", root()), k = e.key.toLowerCase();
    if (e.type === "keyup") { keys.delete(k); return; }
    if (!cv?.offsetParent || e.metaKey || e.ctrlKey || e.altKey || e.target.isContentEditable || (/input|select|textarea/i.test(e.target.tagName) && e.target.type !== "range")) return;   // (typing somewhere, a shortcut, or on another tab: not walking)
     if (k === "[" || k === "]") { pace(k === "]" ? 1 : -1); return; }
    if (["w", "a", "s", "d", "q", "e", "shift"].includes(k)) { keys.add(k); if (k !== "shift") e.preventDefault(); }
  };
  const still = () => keys.clear();   // (another window in front: the key's release never comes, so it would walk on)
  addEventListener("blur", still);
  document.addEventListener("keydown", onKey); document.addEventListener("keyup", onKey);
  const options = (table, cur) => Object.entries(table).map(([k, v]) => `<option value="${esc(k)}" ${k === cur ? "selected" : ""}>${esc(wdLabel(v))}</option>`).join("");
  const markup = (host ? "" : `<h2>🧊 Walk around: ${esc(st.name)}</h2>`) + `
    <div class="muted" style="font-size:var(--size-small);margin-bottom:6px">The same land as a real 3D place (same recipe and seed).</div>
    <div class="wd3-stage"><div class="muted wd3-note" role="status" aria-live="polite" style="font-size:var(--size-small);margin-top:6px"></div></div>
    <div class="wd3-bar"><label>Go to <select class="wd3-view" aria-label="A view to jump to">${optionList(Object.entries(WD_VIEWS))}</select></label><button type="button" class="ghost small wd3-reset" data-tip="Back to where you started, looking at the front">↺ Reset position</button>
      <label>Time <select class="wd3-time">${options(WD_TIMES, st.time)}</select></label><label>Weather <select class="wd3-weather">${options(WD_WEATHER, st.weather)}</select></label>
      <span class="wd3-speedbox" data-tip="How fast you move: also the [ and ] keys (hold Shift to run)"><span>Speed</span><button type="button" class="ghost small wd3-slow" aria-label="Move slower">−</button><input type="range" class="wd3-speed" min="0" max="${WD_WALK.steps.length - 1}" step="1" value="${WD_WALK.steps.indexOf(WD_WALK.speed)}" aria-label="Movement speed" aria-valuetext="${wdPace(WD_WALK.speed)}"><button type="button" class="ghost small wd3-fast" aria-label="Move faster">＋</button><b class="wd3-pace">${wdPace(WD_WALK.speed)}</b></span></div>
    ${host ? "" : `<details class="wd-sec" open><summary>Your own 3D things in it: <b class="wd-now wd3-mnow">${st.models.length || "none"}</b></summary><div class="wd3-models wd-models">${wdModelsHtml(st)}</div></details>`}
    <div class="wd3-bar"><label>Save the view as <select class="wd3-shape">${Object.entries(WD_SHAPES).map(([k, v]) => `<option value="${k}" ${k === st.shape ? "selected" : ""}>${esc(v[0])}</option>`).join("")}</select></label><button type="button" class="ghost small wd3-shot">📷 Save this view as a picture</button></div>
    <div class="wd3-bar"><label>Camera flight <select class="wd3-flight">${optionList(Object.entries(WD_FLIGHTS))}</select></label>
      <label>Seconds <input type="number" form="none" class="wd3-secs" min="3" max="20" value="6" style="width:64px"></label><button type="button" class="ghost small wd3-prev">▶ Preview the flight</button><button type="button" class="ghost small wd3-rec">🎬 Record the flight as a video</button><span class="muted wd3-prog" style="font-size:var(--size-small)"></span></div>
    <div class="muted" style="font-size:var(--size-small)">The video goes to the library's Videos (tags: background, ${esc(wdKit(st).tag)}, camera flight): use it as a scene's background in its BG tab. Recording runs in real time and needs the studio open in Chrome or Safari.</div>
    ${host ? `<div class="row window-buttons"><button type="button" class="ghost wd3-stop">■ Close the preview</button></div>` : `<div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`}`;
  const teardown = () => { live = false; cancelAnimationFrame(raf); document.removeEventListener("keydown", onKey); document.removeEventListener("keyup", onKey); removeEventListener("blur", still); S3?.dispose(); S3 = null; };
  if (host) host.innerHTML = markup;
  else modal(markup, async () => true, { cls: "wide xwide", nodirty: true, onClose: () => { teardown(); refresh(true); opts.back?.(); } });
  if (!host) { root().dataset.nodirty = ""; MODAL.dirty = false; }   // (nothing here is a form to save: the changes are only looked at)
  const r = root(), sync = () => { st.time = $(".wd3-time", r).value; st.weather = $(".wd3-weather", r).value; };
  $(".wd3-speed", r).oninput = (e) => pace(0, +e.target.value); $(".wd3-slow", r).onclick = () => pace(-1); $(".wd3-fast", r).onclick = () => pace(1);
  $(".wd3-view", r).onchange = (e) => { if (S3) jump(e.target.value); };
  $(".wd3-reset", r).onclick = () => { if (!S3) return; if (view) stopView(); keys.clear(); $(".wd3-view", r).value = "front"; jump("front"); };   // (2026-12-26, owner) the place you began in; the time, weather and speed stay
  for (const sel of [".wd3-time", ".wd3-weather"]) $(sel, r).onchange = async () => { sync(); await build(); };
  if ($(".wd3-models", r)) wdModelsWire($(".wd3-models", r), st, () => { $(".wd3-mnow", r).textContent = st.models.length || "none"; clearTimeout(again); again = setTimeout(build, 300); });   // (the land is built again with the list)
  $(".wd3-shot", r).onclick = async () => {
    if (!S3 || busy) return; busy = true; const b = $(".wd3-shot", r); b.disabled = true; note("Drawing it full size…");
    try { const got = await wdShot(S3, st, camera(), `${st.name} (3D view)`, $(".wd3-shape", r).value); if (got?.id) toast("Saved to the library's Images (a background)"); }
    catch (e) { showError("The picture couldn't be saved: " + String(e.message || e).slice(0, 160)); }
    busy = false; b.disabled = false; note(WD_WALK.say);
  };
  $(".wd3-prev", r).onclick = () => {   // the flight's camera plays on the canvas here, as it will be recorded (the shape of the picture aside)
    if (!S3) return; if (view) { stopView(); return; }
    view = { flight: $(".wd3-flight", r).value, secs: Math.max(3, Math.min(20, +$(".wd3-secs", r).value || 6)), from: performance.now() };
    $(".wd3-prev", r).textContent = "■ Stop the preview"; note("Previewing the flight… (press again to stop)");
  };
  $(".wd3-rec", r).onclick = async () => {
    if (!S3 || busy) return; busy = true; const b = $(".wd3-rec", r); b.disabled = true;
    try {
      const got = await wdSaveFlight(st, { flight: $(".wd3-flight", r).value, seconds: +$(".wd3-secs", r).value || 6, shape: $(".wd3-shape", r).value }, {}, (u) => { const p = $(".wd3-prog", r); if (p) p.textContent = `Recording… ${Math.round(u * 100)}%`; });
      if (got?.id) toast("Saved to the library's Videos (a background video)");
    } catch (e) { showError("The flight couldn't be recorded: " + String(e.message || e).slice(0, 200)); }
    busy = false; b.disabled = false; const p = $(".wd3-prog", r); if (p) p.textContent = "";
  };
  if (host) $(".wd3-stop", r).onclick = () => { teardown(); host.innerHTML = ""; opts.onStop?.(); };
  build();
}

/** Can this picture be walked in: one of our worlds, with its recipe (a picture taken while walking has the tag, but no recipe). */
const wdWalkable = (x, K) => (x.tags || []).includes(K.tag) && !!(prefs[K.prefsKey]?.[x.id] || WD_RECIPE.test(x.description || ""));
/** Walk around in the Library's ✎ Edit of a saved world (2026-12-26, owner): the core's edit pop-up shows it as one of its tabs. */
function wdEditTabs(kind, x) {
  if (kind !== "images" || !Object.values(WD_KITS).some((K) => wdWalkable(x, K))) return [];
  let at = null;
  return [{ key: "walk", icon: "compass", label: "Walk around", wide: true, open: (host, leave) => { at = host; wdWalk({ image: x, host, onStop: leave }); }, close: () => $(".wd3-stop", at || document.createElement("div"))?.click() }];
}

/** The Workshop's Walk around tab (2026-12-26, owner: "for 3d worlds, add a new tab for walk around as well"): your saved worlds of one kind down
 *  the side, and the picked one as a place to walk in beside them. It is only made in 3D once you pick one. opts: {kit, image (the one to start in)}. */
function wdWalkDesk({ kit, image = null }) {
  const K = WD_KITS[kit], mine = (S.images || []).filter((x) => wdWalkable(x, K)).sort((a, b) => (b.created || "").localeCompare(a.created || ""));
  const list = mine.map((x) => `<button type="button" class="wd-place" data-id="${esc(x.id)}" aria-pressed="false" data-find="${esc([x.name, ...(x.tags || [])].join(" "))}"><img src="/${esc(x.url)}" alt="" loading="lazy"><span>${esc(x.name)}</span></button>`).join("");
  const host = () => $(".wd-walkhost", $("#modal-body")), stop = () => host()?.querySelector(".wd3-stop")?.click();
  const pickOne = `<div class="wd-pickone">${sfEmpty({ icon: "compass", title: mine.length ? "Pick a world to walk in" : `You have no ${K.tag} yet`, text: mine.length ? "It opens here as a real 3D place: look around, change the time and the weather, take pictures and record a camera flight." : "Build one and save it; then it is here to walk in.", button: mine.length ? null : ["wd-buildone", "Build one"] })}</div>`;
  modal(`<h2>${K.icon} Walk around</h2><div class="muted" style="font-size:var(--size-small);margin-bottom:10px">Your saved worlds as real 3D places.</div>
    <div class="wd-walkdesk ${mine.length ? "" : "none"}">${mine.length ? `<div class="wd-places"><input type="search" class="wd-find" placeholder="Search your worlds…" aria-label="Search your worlds"><div class="wd-placelist">${list}</div></div>` : ""}
      <div class="wd-walkmain"><h3 class="wd-herename" hidden></h3>${pickOne}<div class="wd-walkhost"></div></div></div>`, () => {}, { cls: "wide xwide", nodirty: true, onClose: () => { stop(); refresh(true); } });
  const r = $("#modal-body"); r.dataset.nodirty = "";
  const open = (x) => {
    stop(); $$(".wd-place", r).forEach((b) => { const on = b.dataset.id === x.id; b.classList.toggle("on", on); b.setAttribute("aria-pressed", String(on)); });
    $(".wd-pickone", r).hidden = true; $(".wd-herename", r).hidden = false; $(".wd-herename", r).textContent = x.name;
    wdWalk({ image: x, host: host(), onStop: () => { if (!$(".wd-pickone", r)) return; $(".wd-pickone", r).hidden = false; $(".wd-herename", r).hidden = true; $$(".wd-place", r).forEach((b) => { b.classList.remove("on"); b.setAttribute("aria-pressed", "false"); }); } });
  };
  $$(".wd-place", r).forEach((b) => b.onclick = () => open(mine.find((x) => x.id === b.dataset.id)));
  $(".wd-find", r) && ($(".wd-find", r).oninput = (e) => filterShown(e.target.value, $$(".wd-place", r)));
  $(".wd-buildone", r) && ($(".wd-buildone", r).onclick = async () => { await closeModal(); openWorkshopTool(kit, "Worlds"); });
  if (image) open(image);
}

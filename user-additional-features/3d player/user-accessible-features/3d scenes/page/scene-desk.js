// 3D scenes: the desk (2026-12-26). The picture is always there, with ▶ and the shots as a strip under it; Town, Cast and Camera beside it change it, and the
// Details section at the bottom names and saves it. D is the open desk; each tab (desk-*.js) draws itself from it. Names start with sc3.
const SC3_TABS = [["town", "land", "Town"], ["cast", "person", "Characters"], ["camera", "clip", "Camera"]];
/** opts: {image: a saved 3D scene to change, scene: one to start from}. */
function sc3Desk(opts = {}) {
  const old = opts.image || null, from = old?.scene3d || opts.scene, first = sc3Towns()[0]; if (!first && !from) { needAddOn("blocky-world"); return; }
  const root = () => $("#modal-body"), D = { scene: st3Clean(from ? JSON.parse(JSON.stringify(from)) : { world: sc3World(first[2]), cast: [], shots: [] }), stage: null, t: 0, playing: false, free: null, tab: opts.tab || "town", who: "", pick: null, shot: 0, above: "", worldId: "" };
  let live = true, timer = 0, last = 0;
  D.who = D.scene.cast[0]?.id || "";
  const size = () => { const [, w, h] = WD_SHAPES[D.scene.world.shape], k = 720 / Math.max(w, h); return [Math.round(w * k), Math.round(h * k)]; };
  const note = (t) => { const n = $(".s3-note", root()); if (n) n.textContent = t; };
  D.camera = () => D.free || D.stage?.cameraAt(D.t) || null;
  D.draw = () => { if (D.stage) D.stage.show(D.t, D.free); };
  D.length = () => Math.max(0.1, D.stage?.seconds || 0);
  const clock = () => { const r = $(".s3-time", root()); if (!r) return; r.max = D.length(); r.value = D.t; $(".s3-clock", root()).textContent = `${D.t.toFixed(1)} of ${D.length().toFixed(1)} s`; $$(".s3-bit", root()).forEach((b, i) => { const s = D.stage?.shots[i]; b.classList.toggle("now", !!s && D.t >= s.t0 && (D.t < s.t1 || i === D.stage.shots.length - 1)); }); };
  const dots = () => { const s = $(".s3-plan svg", root()); if (s && D.tab === "cast") s.innerHTML = sc3PlanSvg(D); };
  D.go = (t) => { D.t = Math.max(0, Math.min(D.length(), t)); D.draw(); clock(); dots(); };
  D.look = (cam) => { D.playing = false; button(); D.free = cam; D.draw(); if (D.tab === "camera") { const m = $(".s3-moved", root()); if (m) m.hidden = false; } else dots(); };
  D.strip = () => { const el = $(".s3-strip", root()); if (!el) return; const shots = D.stage?.shots || [], all = shots.reduce((n, s) => n + s.secs, 0) || 1;
    el.innerHTML = shots.map((s, i) => `<button type="button" class="s3-bit" style="flex:${(s.secs / all).toFixed(3)} 1 0" data-shot="${i}" aria-pressed="${D.shot === i}" data-tip="Shot ${i + 1}, ${sc3Secs(s.secs)}">${i + 1}</button>`).join(""); el.hidden = !shots.length;
    $$(".s3-bit", el).forEach((b) => { b.onclick = () => { D.shot = +b.dataset.shot; D.free = null; D.tab = "camera"; D.redraw(); D.go(D.stage.shots[D.shot].t0); }; }); clock(); };
  const button = () => { const b = $(".s3-play", root()); if (b) b.textContent = D.playing ? "❚❚ Pause" : "▶ Play"; };
  const build = oneAtATime(async () => {   // the land and cast again, on a new canvas that takes the old one's place when it is ready
    const [w, h] = size(), cv = document.createElement("canvas"); cv.className = "s3-cv"; cv.width = w; cv.height = h; cv.tabIndex = 0; cv.setAttribute("aria-label", "The 3D scene. " + SC3_FLY_SAYS);
    note("Building the town…");
    try {
      const stage = await st3Stage(cv, st3Play(D.scene), w, h); if (!live) { stage.dispose(); return; }
      const box = $(".s3-stage", root()), was = D.stage; D.stage = stage; D.above = sc3Above(stage); D.t = Math.min(D.t, D.length());
      box.replaceChildren(cv, ...(stage.sky ? [stage.sky] : [])); box.style.aspectRatio = `${w} / ${h}`; was?.dispose();
      sc3Fly(cv, () => st3CamOf(D.camera()) || D.camera(), D.look); D.draw(); D.strip(); note(D.scene.cast.length && stage.cast.length < D.scene.cast.length ? "Someone in the cast is gone from the library, so they aren't shown." : "");
      const plan = $(".s3-plan", root()); if (plan) { const im = $("img", plan); im.src = D.above; im.hidden = false; $("svg", plan).setAttribute("viewBox", `0 0 ${stage.ground.size} ${stage.ground.size}`); } if (D.stale || !was) { D.stale = false; D.redraw(); } dots();   // (!was: a tab opened before the first town was ready has no working buttons yet)
    } catch (e) { note("The town couldn't be built: " + String(e.message || e).slice(0, 200)); }
  }, () => live);
  /** After a change. what: "land" or "cast" (built again) or "shots" (only the camera). */
  D.changed = (what) => { MODAL.dirty = true; if (what === "shots" && D.stage) { D.stage.shoot(st3Play(D.scene).shots); D.strip(); D.draw(); return; } D.stale = what === "cast"; clearTimeout(timer); timer = setTimeout(build, 180); };
  D.redraw = () => {
    const r = root(), pane = $(".s3-pane", r); if (!pane) return; const open = $$("details[open]", pane).map((d) => d.className);
    const [html, wire] = { town: [sc3TownHtml, sc3TownWire], cast: [sc3CastHtml, sc3CastWire], camera: [sc3CameraHtml, sc3CameraWire] }[D.tab];
    pane.innerHTML = html(D); open.forEach((c) => { const d = c && pane.querySelector(`details.${c.split(" ")[0]}`); if (d) d.open = true; });
    $$("[data-s3tab]", r).forEach((b) => { const on = b.dataset.s3tab === D.tab; b.classList.toggle("on", on); b.setAttribute("aria-selected", String(on)); });
    if (D.stage || D.tab === "town") wire(D, pane);
  };
  const tick = (now) => { if (!live) return; const dt = Math.min(0.1, (now - last) / 1000); last = now; if (D.playing && D.stage) { D.t += dt; if (D.t >= D.length()) { D.t = D.length(); D.playing = false; button(); } D.draw(); clock(); dots(); } requestAnimationFrame(tick); };
  const save = async (asNew) => {
    if (!D.stage) return false; const d = detailsOf(root()), name = (d.name || "My 3D scene").slice(0, 80); D.playing = false; button(); note("Keeping it…");
    const picture = await sc3Picture(D.scene, Math.min(D.length() / 2, (D.stage.shots[0]?.t1 ?? 1) * 0.6)), scene = { ...D.scene, seconds: st3Round(D.stage.seconds) };
    const got = await sc3Keep(old && !asNew ? old : null, name, picture, scene, d).catch((e) => { showError("The 3D scene couldn't be saved: " + String(e.message || e).slice(0, 200)); return null; });
    note(""); if (!got) return false; toast(`“${name}” saved to the library's Images. Use it as a scene's background.`); return true;
  };
  modal(`<h2>${old ? "Change a 3D scene" : "Make a 3D scene"}</h2>
    <div class="s3-desk"><div class="s3-left"><div class="s3-stage"></div><div class="s3-strip" hidden></div>
        <div class="s3-bar"><button type="button" class="s3-play">▶ Play</button><input type="range" form="none" class="s3-time" min="0" max="1" step="0.01" value="0" aria-label="The moment shown" data-nodirty><span class="muted s3-clock"></span></div><div class="muted s3-note" role="status" aria-live="polite"></div></div>
      <div class="mk-sided s3-sided">${tabBar(SC3_TABS.map(([k, ic, l]) => [k, sideTab(ic, l)]), D.tab, { attr: "s3tab", cls: "mk-side", label: "Making a 3D scene", navAttrs: 'data-head="Scene"' })}<div class="mk-pane s3-pane"></div></div></div>
    ${detailsBoard({ name: old?.name || "My 3D scene", tags: (old?.tags || []).filter((t) => !SC3_TAGS.includes(t)).join(","), about: old?.description || "", note: "Its tags always include 3D scene and background. It is one place: a video can use several.",
      buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button>${old ? `<button value="copy" class="ghost">Save as a new one</button>` : ""}<button value="save" data-save>${old ? "Save" : "Save to library"}</button>` })}`,
    (fd, v) => save(v === "copy"), { cls: "wide xwide", onClose: () => { live = false; clearTimeout(timer); D.stage?.dispose(); D.stage = null; refresh(true); } });
  const r = root(); wireTagEditors(r);
  $(".s3-play", r).onclick = () => { if (!D.stage) return; D.free = null; if (!D.playing && D.t >= D.length() - 0.02) D.t = 0; D.playing = !D.playing; button(); if (D.tab === "camera") D.redraw(); };
  $(".s3-time", r).oninput = (e) => { e.stopPropagation(); D.playing = false; D.free = null; button(); D.go(+e.target.value); };
  $$("[data-s3tab]", r).forEach((b) => { b.onclick = () => { D.tab = b.dataset.s3tab; D.pick = null; D.redraw(); }; });
  D.redraw(); build(); requestAnimationFrame((t) => { last = t; tick(t); });
  return D;
}
/** One moment of a scene, drawn full size, as a canvas. */
async function sc3Picture(scene, t) {
  const [, w, h] = WD_SHAPES[wdModern(scene.world).shape], cv = document.createElement("canvas"), box = document.createElement("div"), out = document.createElement("canvas"); cv.width = out.width = w; cv.height = out.height = h; box.append(cv);
  const stage = await st3Stage(cv, st3Play(scene), w, h);
  try { stage.show(t); const g = out.getContext("2d"); g.drawImage(cv, 0, 0); if (stage.sky) g.drawImage(stage.sky, 0, 0); } finally { stage.dispose(); }
  return out;
}
const SC3_TAGS = ["3d scene", "background", "place"];
/** Keep it in the library: a new picture that carries the scene, or the same one changed (old). → the picture. */
async function sc3Keep(old, name, canvas, scene, d = {}) {
  let im = old;
  if (!im) { im = await saveImage(name, await canvasPng(canvas), SC3_TAGS); if (!im?.id) return null; }
  const got = await call("POST", "3d-player/stage", { id: im.id, scene, ...(old ? { picture: canvas.toDataURL("image/png") } : {}) }); if (!got?.id) return null;
  if (old && name !== old.name) await call("POST", `images/${im.id}`, { name });
  await keepDetails("images", got, { tags: d.tags || [], about: d.about || "" }, { always: SC3_TAGS, edit: !!old });
  return got;
}

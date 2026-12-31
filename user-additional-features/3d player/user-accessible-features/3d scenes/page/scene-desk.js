// 3D scenes: the desk (2026-12-26). The picture is always there, with ▶ and the shots as a strip under it; the tabs beside it (SC3_TABS) change it, and the
// Details section at the bottom names and saves it. D is the open desk; each tab (desk-*.js) draws itself from it. Names start with sc3.
/** opts: {image: a saved 3D scene to change, scene: one to start from, tab, voice: [a video's id, its scene's id] (heard with it)}. */
function sc3Desk(opts = {}) {
  const old = opts.image || null, from = old?.scene3d || opts.scene, first = sc3Towns()[0]; if (!first && !from) { needAddOn("blocky-world"); return; }
  const root = () => windowWith(".s3-desk"), D = { scene: st3Clean(from ? JSON.parse(JSON.stringify(from)) : { world: sc3World(first[2]), cast: [], shots: [], sounds: true }), stage: null, t: 0, playing: false, free: null, tab: opts.tab || "town", who: "", pick: null, shot: 0, above: "", worldId: "", old, said: [], voice: null, thing: "", checks: [] }, tabs = [...SC3_TABS].sort((a, b) => a.at - b.at), speaker = sc3WithSounds(D, typeof sc3Speaker === "function" ? sc3Speaker() : { start() {}, stop() {} });   // (2026-12-28) its voice and its sounds
  let live = true, timer = 0, last = 0, checking = 0;
  D.who = D.scene.cast[0]?.id || ""; D.thing = D.scene.props?.[0]?.id || ""; D.effect = D.scene.effects?.[0]?.id || "";
  // Undo and Redo: the scene as it was after each change (a drag, or typing, counts once)
  let was = JSON.stringify(D.scene), keeping = 0; const past = [], next = [], history = () => { for (const [cls, list] of [["undo", past], ["redo", next]]) { const b = $(`.s3-${cls}`, root()); if (b) b.disabled = !list.length; } };
  const kept = () => { clearTimeout(keeping); keeping = 0; const now = JSON.stringify(D.scene); if (now === was) return; past.push(was); if (past.length > 60) past.shift(); next.length = 0; was = now; history(); };
  D.keep = () => { clearTimeout(keeping); keeping = setTimeout(kept, 350); };
  const step = (from, to) => { kept(); if (!from.length) return; to.push(was); was = from.pop(); D.scene = JSON.parse(was); D.stop(); D.free = null; D.pick = null; const has = (list, id) => (list?.some((x) => x.id === id) ? id : list?.[0]?.id || ""); D.who = has(D.scene.cast, D.who); D.thing = has(D.scene.props, D.thing); D.effect = has(D.scene.effects, D.effect); D.shot = Math.max(0, Math.min(D.shot, D.scene.shots.length - 1)); D.changed("cast"); D.redraw(); history(); };
  const play = () => st3Play(D.scene, { said: D.said, marks: D.marks });
  const size = () => { const [, w, h] = WD_SHAPES[D.scene.world.shape], k = 720 / Math.max(w, h); return [Math.round(w * k), Math.round(h * k)]; };
  const note = (t) => { const n = $(".s3-note", root()); if (n) n.textContent = t; };
  D.camera = () => D.free || D.stage?.cameraAt(D.t) || null;
  D.draw = () => { if (D.stage) D.stage.show(D.t, D.free); };
  D.length = () => Math.max(0.1, D.stage?.seconds || 0, D.voice?.length || 0);
  D.hush = () => speaker.stop(); D.stop = () => { D.playing = false; speaker.stop(); button(); };
  const clock = () => { const r = $(".s3-time", root()); if (!r) return; r.max = D.length(); r.value = D.t; $(".s3-clock", root()).textContent = `${D.t.toFixed(1)} of ${D.length().toFixed(1)} s`; $$(".s3-bit", root()).forEach((b, i) => { const s = D.stage?.shots[i]; b.classList.toggle("now", !!s && D.t >= s.t0 && (D.t < s.t1 || i === D.stage.shots.length - 1)); }); };
  const dots = () => { const s = $(".s3-plan svg", root()); if (s) s.innerHTML = sc3PlanSvg(D); };
  D.dots = dots;
  D.go = (t) => { D.t = Math.max(0, Math.min(D.length(), t)); D.draw(); clock(); dots(); };
  D.look = (cam) => { D.stop(); D.free = cam; D.draw(); if (D.tab === "camera") { const m = $(".s3-moved", root()); if (m) m.hidden = false; } else dots(); };
  D.strip = () => { const el = $(".s3-strip", root()); if (!el) return; const shots = D.stage?.shots || [], all = shots.reduce((n, s) => n + s.secs, 0) || 1;
    el.innerHTML = shots.map((s, i) => `<button type="button" class="s3-bit" style="flex:${(s.secs / all).toFixed(3)} 1 0" data-shot="${i}" aria-pressed="${D.shot === i}" data-tip="Shot ${i + 1}, ${sc3Secs(s.secs)}${D.checks.filter((w) => w.shot === i).map((w) => `. ${esc(w.text)}`).join("")}">${i + 1}${D.checks.some((w) => w.shot === i) ? `<i class="s3-flag" aria-label="may look wrong"></i>` : ""}</button>`).join(""); el.hidden = !shots.length;
    $$(".s3-bit", el).forEach((b) => { b.onclick = () => { D.shot = +b.dataset.shot; D.free = null; D.tab = "camera"; D.redraw(); D.go(D.stage.shots[D.shot].t0); }; }); clock(); };
  /** Look for shots that may look wrong, a moment after the last change (it draws every shot, so not at each click). */
  const check = (now) => { clearTimeout(checking); const run = () => { if (!live || !D.stage || typeof sc3Checks !== "function") return; const was = JSON.stringify(D.checks); D.checks = sc3Checks(D.stage, D.scene); D.draw(); if (JSON.stringify(D.checks) !== was) { D.strip(); if (D.tab === "camera" && !$(".s3-pane", root())?.contains(document.activeElement?.matches("input, select") ? document.activeElement : null)) D.redraw(); } }; if (now) run(); else checking = setTimeout(() => (D.playing ? check() : run()), 700); };
  const button = () => { const b = $(".s3-play", root()); if (b) b.textContent = D.playing ? "❚❚ Pause" : "▶ Play"; };
  const build = oneAtATime(async () => {   // the land and cast again, on a new canvas that takes the old one's place when it is ready
    const [w, h] = size(), cv = document.createElement("canvas"); cv.className = "s3-cv"; cv.width = w; cv.height = h; cv.tabIndex = 0; cv.setAttribute("aria-label", "The 3D scene. " + SC3_FLY_SAYS);
    note("Building the town…");
    try {
      const stage = await st3Stage(cv, play(), w, h); if (!live) { stage.dispose(); return; }
      const box = $(".s3-stage", root()), was = D.stage; D.stage = stage; D.above = sc3Above(stage); D.t = Math.min(D.t, D.length());
      box.replaceChildren(cv, ...(stage.sky ? [stage.sky] : [])); box.style.aspectRatio = `${w} / ${h}`; was?.dispose();
      sc3Fly(cv, () => st3CamOf(D.camera()) || D.camera(), D.look, (e, c) => (D.tab === "things" ? D.grab?.(e, c) : null)); D.draw(); D.strip(); check(); note(D.scene.cast.length && stage.cast.length < D.scene.cast.length ? "Someone in the cast is gone from the library, so they aren't shown." : "");
      const plan = $(".s3-plan", root()); if (plan) { const im = $("img", plan); im.src = D.above; im.hidden = false; $("svg", plan).setAttribute("viewBox", `0 0 ${stage.ground.size} ${stage.ground.size}`); } if (D.stale || !was) { D.stale = false; D.redraw(); } dots(); if (D.playing) speaker.start(D.voice?.voices || [], D.t);   // (!was: a tab opened before the first town was ready has no working buttons yet)
    } catch (e) { note("The town couldn't be built: " + String(e.message || e).slice(0, 200)); }
  }, () => live);
  /** After a change. what: "land" or "cast" (built again) or "shots" (only the camera). */
  D.changed = (what) => { MODAL.dirty = true; D.keep(); if (what === "shots" && D.stage) { D.stage.shoot(play().shots); D.strip(); D.draw(); check(); return; } D.stale = what === "cast"; clearTimeout(timer); timer = setTimeout(build, 180); };
  /** Built again without anything of the scene having changed (another voice to hear it with). */
  D.quiet = (what) => { const was = MODAL.dirty; D.changed(what); MODAL.dirty = was; };
  D.redraw = () => {
    const r = root(), pane = $(".s3-pane", r); if (!pane) return; const open = $$("details[open]", pane).map((d) => d.className);
    const { html, wire } = tabs.find((x) => x.id === D.tab) || tabs[0];
    pane.innerHTML = html(D); open.forEach((c) => { const d = c && pane.querySelector(`details.${c.split(" ")[0]}`); if (d) d.open = true; });
    $$("[data-s3tab]", r).forEach((b) => { const on = b.dataset.s3tab === D.tab; b.classList.toggle("on", on); b.setAttribute("aria-selected", String(on)); });
    if (D.stage || D.tab === "town") wire(D, pane);
  };
  const tick = (now) => { if (!live) return; const dt = Math.min(0.1, (now - last) / 1000); last = now; if (D.playing && D.stage) { D.t += dt; if (D.t >= D.length()) { D.t = D.length(); D.stop(); } D.draw(); clock(); dots(); } requestAnimationFrame(tick); };
  const save = async (asNew) => {
    if (!D.stage) return false; const d = detailsOf(root()), name = (d.name || "My 3D scene").slice(0, 80); D.stop(); check(true);
    if (D.checks.length && !confirm(`${D.checks.length === 1 ? "One shot may look wrong" : "Some shots may look wrong"}:\n\n${D.checks.slice(0, 6).map((w) => `Shot ${w.shot + 1}: ${w.text}`).join("\n")}\n\nSave it like this? (Cancel shows them in Camera.)`)) { D.tab = "camera"; D.redraw(); return false; }
    note("Keeping it…");
    const picture = await sc3Picture(D.scene, Math.min(D.length() / 2, (D.stage.shots[0]?.t1 ?? 1) * 0.6)), scene = { ...D.scene, seconds: st3Round(D.length()) };
    const got = await sc3Keep(old && !asNew ? old : null, name, picture, scene, d).catch((e) => { showError("The 3D scene couldn't be saved: " + String(e.message || e).slice(0, 200)); return null; });
    note(""); if (!got) return false; toast(`“${name}” saved to the Video library. Use it as a scene's background.`); return true;
  };
  modal(`<h2>${old ? "Change a 3D scene" : "Make a 3D scene"}</h2>
    <div class="s3-desk"><div class="s3-left"><div class="s3-stage"></div><div class="s3-strip" hidden></div>
        <div class="s3-bar"><button type="button" class="s3-play">▶ Play</button><input type="range" form="none" class="s3-time" min="0" max="1" step="0.01" value="0" aria-label="The moment shown" data-nodirty><span class="muted s3-clock"></span>${sc3SoundSwitch(D)}<span class="s3-acts"><button type="button" class="ghost small s3-undo" aria-label="Undo" data-tip="Undo (⌘Z)" disabled>${lineIcon("undo", 15)}</button><button type="button" class="ghost small s3-redo" aria-label="Redo" data-tip="Redo (⇧⌘Z)" disabled>${lineIcon("redo", 15)}</button></span></div><div class="muted s3-note" role="status" aria-live="polite"></div></div>
      <div class="mk-sided s3-sided">${tabBar(tabs.map((x) => [x.id, sideTab(x.icon, x.label)]), D.tab, { attr: "s3tab", cls: "mk-side", label: "Making a 3D scene", navAttrs: 'data-head="Scene"' })}<div class="mk-pane s3-pane"></div></div></div>
    ${detailsBoard({ name: old?.name || "My 3D scene", tags: (old?.tags || []).join(","), own: SC3_TAGS, about: old?.description || "", note: "It is one place: a video can use several.",
      buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button>${old ? `<button value="copy" class="ghost">Save as a new one</button>` : ""}<button value="save" data-save>${old ? "Save" : "Save to library"}</button>` })}`,
    (fd, v) => save(v === "copy"), { cls: "wide xwide", onClose: () => { live = false; clearTimeout(timer); clearTimeout(checking); clearTimeout(keeping); speaker.stop(); D.stage?.dispose(); D.stage = null; refresh(true); } });
  const r = root(); wireTagEditors(r); sc3SoundSwitchWire(D, r);
  $(".s3-play", r).onclick = () => { if (!D.stage) return; D.free = null; if (!D.playing && D.t >= D.length() - 0.02) D.t = 0; D.playing = !D.playing; button(); if (D.playing) speaker.start(D.voice?.voices || [], D.t); else speaker.stop(); if (D.tab === "camera") D.redraw(); };
  $(".s3-undo", r).onclick = () => step(past, next); $(".s3-redo", r).onclick = () => step(next, past);
  $(".s3-desk", r).addEventListener("keydown", (e) => { if (!(e.metaKey || e.ctrlKey) || e.key.toLowerCase() !== "z" || e.target.matches("input[type=text], input[type=search], input[type=number]")) return; e.preventDefault(); e.stopPropagation(); if (e.shiftKey) step(next, past); else step(past, next); });
  $(".s3-time", r).oninput = (e) => { e.stopPropagation(); D.stop(); D.free = null; D.go(+e.target.value); };
  $$("[data-s3tab]", r).forEach((b) => { b.onclick = () => { D.tab = b.dataset.s3tab; D.pick = null; D.redraw(); }; });
  D.redraw(); build(); if (opts.voice && typeof sc3UseVoice === "function") sc3UseVoice(D, ...opts.voice); requestAnimationFrame((t) => { last = t; tick(t); });
  return D;
}
/** One moment of a scene, drawn full size, as a canvas. */
async function sc3Picture(scene, t) {
  const [, w, h] = WD_SHAPES[wdModern(scene.world).shape], cv = document.createElement("canvas"), box = document.createElement("div"), out = document.createElement("canvas"); cv.width = out.width = w; cv.height = out.height = h; box.append(cv);
  const stage = await st3Stage(cv, st3Play(scene), w, h);
  try { stage.show(t); const g = out.getContext("2d"); g.drawImage(cv, 0, 0); if (stage.sky) g.drawImage(stage.sky, 0, 0); } finally { stage.dispose(); }
  return out;
}
const SC3_TAGS = ["3d", "3d scene", "background", "place"];
/** Keep it in the library: a new picture that carries the scene, or the same one changed (old). → the picture. */
async function sc3Keep(old, name, canvas, scene, d = {}) {
  let im = old;
  if (!im) { im = await saveImage(name, await canvasPng(canvas), SC3_TAGS); if (!im?.id) return null; }
  const got = await call("POST", "3d-player/stage", { id: im.id, scene, ...(old ? { picture: canvas.toDataURL("image/png") } : {}) }); if (!got?.id) return null;
  if (old && name !== old.name) await call("POST", `images/${im.id}`, { name });
  await keepDetails("images", got, { tags: d.tags || [], about: d.about || "" }, { always: SC3_TAGS, edit: !!old });
  return got;
}

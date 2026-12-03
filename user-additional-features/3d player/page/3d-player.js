// The 3D player's part of the studio's page (2026-12-03): import a .glb as a picture (with a poster made from the same view the
// player draws), a page that shows each 3D model alive, and what a scene needs to play one. The runtime itself is ps3d.js (it also
// goes inside each scene that is rendered). Registers what it offers in ADDONS["3d-player"]. Names start with p3 so they never
// meet app.js's.

const P3_TEST_MOVES = [   // what the page's buttons play: steps like a movement card's
  { name: "Wave", moves: [{ part: "arm-r", kind: "keys", duration: 1.4, keys: [{ at: 0, deg: -10 }, { at: 0.2, deg: -140 }, { at: 0.4, deg: -112 }, { at: 0.6, deg: -140 }, { at: 0.8, deg: -112 }, { at: 1, deg: -10 }] },
    { part: "forearm-r", kind: "swing", amount: 2, speed: 2 }] },
  { name: "Nod", moves: [{ part: "head", kind: "nod", amount: 1.5 }] },
  { name: "Swing arms and legs", moves: [{ part: "arm-l", kind: "swing", amount: 2 }, { part: "arm-r", kind: "swing", amount: -2 }, { part: "leg-l", kind: "swing", amount: -1.4 }, { part: "leg-r", kind: "swing", amount: 1.4 }] },
  { name: "Bob", moves: [{ part: "whole", kind: "bob", amount: 1 }] },
];

async function p3Read(file) {   // a .glb read on a hidden canvas: its poster and what it has
  const buffer = await file.arrayBuffer();
  const host = document.createElement("div");
  host.style.cssText = "position:fixed;left:-10000px;top:0;width:512px;height:768px";
  document.body.append(host);
  try {
    const stage = await PS3D.stage(host, { buffer, still: true });
    const i = stage.info;
    return { buffer, poster: stage.poster(512), meta: { bones: i.bones, joints: i.joints, clips: i.clips, shapes: i.shapes, units: i.units, aspect: Math.round(i.aspect * 1000) / 1000, height: Math.round(i.height * 1000) / 1000, three: "0.170" } };
  } finally { host.remove(); }
}

/** Add a model file as a picture of Catalog → Images; returns the picture (null when the file couldn't be read). */
async function p3Import(file, name = "", opts = {}) {
  let r;
  try { r = await p3Read(file); }
  catch (e) { showError(`“${file.name}” couldn't be read as a 3D model (${String(e?.message || e).slice(0, 160)}).`); return null; }
  const title = (name || file.name.replace(/\.[^.]*$/, "")).slice(0, opts.variant ? 40 : 80);
  const up = await upload(`3d-player/upload?name=${encodeURIComponent(title)}`, new Blob([r.buffer]), file.name);
  const im = await call("POST", "3d-player/models", { name: title, file: up.file, poster: r.poster, meta: r.meta, ...(opts.id ? { id: opts.id, rename: !!opts.rename, ...(opts.variant ? { variant: opts.variant } : {}) } : {}) });
  if (!opts.id) toast(`“${title}” added to Catalog → Images (3D)`);
  return im;
}

const p3Models = () => (S.images || []).filter((x) => x.model);

// The built-in actions, as on a drawn character (the same names, so ✎ Edit → Movements keeps them in the same place)
const P3_ACTS = [["idle", "Breathing and a slow head", false], ["blink", "Blinking", false], ["talk", "Talks with the words", false], ["nod", "Nods while talking", true], ["wave", "Waves (in a wave scene)", true], ["walk", "Walks (while it walks in)", true]];
const p3Keys = (part, duration, field, list, extra = {}) => ({ part, kind: "keys", duration, keys: list.map(([at, v]) => ({ at, [field]: v })), ...extra });
function p3Action(name, { arm = "arm-r" } = {}) {   // a built-in action as movement steps
  if (name === "nod") return [p3Keys("head", 1.4, "swing", [[0, 0], [0.25, 9], [0.6, -4], [1, 0]])];
  if (name === "wave") { const s = arm === "arm-l" ? 1 : -1; return [p3Keys(arm, 2.2, "deg", [[0, 0], [0.18, 140 * s], [0.32, 115 * s], [0.46, 145 * s], [0.6, 115 * s], [0.74, 140 * s], [1, 0]], { once: true })]; }
  // (2026-12-03) a fuller walk: arms swing wider with the elbows bent, the hips roll a little with each step, and the body
  // bobs once per step (it was too small to read); legs as before
  if (name === "walk") return [p3Keys("leg-l", 1, "swing", [[0, 0], [0.25, 26], [0.75, -26], [1, 0]]), p3Keys("leg-r", 1, "swing", [[0, 0], [0.25, -26], [0.75, 26], [1, 0]]),
    p3Keys("arm-l", 1, "swing", [[0, 0], [0.25, -28], [0.75, 28], [1, 0]]), p3Keys("arm-r", 1, "swing", [[0, 0], [0.25, 28], [0.75, -28], [1, 0]]),
    p3Keys("forearm-l", 1, "swing", [[0, -14], [1, -14]]), p3Keys("forearm-r", 1, "swing", [[0, -14], [1, -14]]),
    p3Keys("spine", 1, "deg", [[0, 2], [0.5, -2], [1, 2]]), { part: "whole", kind: "bob", amount: 0.6, duration: 0.5 }];
  return [];
}
/** What a scene's 3D character does: its built-in actions and its movements as timed steps. c: {mv (its Movements), tags, said:
 *  [{start, end}], speaks, motion (the template's), x, i, start (when its loops begin), delay, enter, walk}. */
function p3Plan(c) {
  const mv = c.mv || {}, on = (a) => mv.moves?.[a]?.on !== false, sp = (a) => Number(mv.moves?.[a]?.speed) || 1, am = (a) => mv.moves?.[a]?.amount ?? 1;
  const said = (c.said || []).map((w) => ({ start: w.start, end: w.end })), s0 = said[0]?.start ?? 0, s1 = said.at(-1)?.end ?? 0, steps = [], sounds = [];
  const heard = (sfx, start, cycle, once) => { if ((sfx || []).length) sounds.push([sfx, { start, cycle: Math.max(0.1, cycle), ...(once ? { iter: 1 } : {}) }]); };
  const add = (list, speed, amount, more) => list.forEach((st) => steps.push({ ...st, amount: Number(st.amount ?? 1) * Number(amount), speed: Number(st.speed || 1) * Number(speed), ...more }));
  const act = (a, def, more) => { const list = mv.moves?.[a]?.steps || def; add(list, sp(a), am(a), more); heard(mv.moves?.[a]?.sfx, more.start, (Number(list[0]?.duration) || 1.2) / sp(a), a === "wave"); };
  if (c.speaks && said.length && on("nod")) act("nod", p3Action("nod"), { start: s0, end: s1 });
  if (c.motion === "wave" && on("wave")) { const arm = mv.moves?.wave?.part || ((c.x > 50) !== (c.i === 1) ? "arm-r" : "arm-l"); act("wave", p3Action("wave", { arm }), { start: c.delay + c.enter }); }
  const bodyMove = (mv.custom || []).some((m) => m.on !== false && typeFits(m.movement, "3d") && (moveSteps(m, c.tags || [])?.steps || []).some((s) => s.part === "body"));   // (its own way of walking: side view…)
  if (c.walk && on("walk") && !bodyMove) act("walk", p3Action("walk"), { start: c.delay, end: c.delay + c.enter });
  (mv.custom || []).forEach((m) => {
    if (m.on === false || !typeFits(m.movement, "3d")) return;   // (a drawn picture's movement, e.g. from a cast: not for a 3D body)
    const ms = moveSteps(m, c.tags || []); if (!ms) return;
    const moment = m.from != null && m.to != null && Number(m.to) <= Number(m.from);   // an action: once, at that moment
    const when = moment ? "moment" : m.from != null && m.to != null ? "window" : m.when || ms.when || "always";
    if (when === "talking" && !said.length) return;
    const time = when === "window" ? { start: Number(m.from), end: Number(m.to) } : when === "talking" ? { start: s0, end: s1 } : when === "still" && said.length ? { start: s1 } : { start: Number(m.from ?? c.start ?? 0) };
    const once = moment || (m.once ?? ms.once);
    add(ms.steps || [], m.speed || 1, m.amount ?? 1, { ...time, ...(once ? { once: true } : {}), ...(moment ? { end: time.start + Math.max(0.2, ...(ms.steps || []).map((s) => (Number(s.duration) || 1.2) / (Number(m.speed) || 1))) } : {}) });
    heard(m.sfx, time.start, (Number(ms.steps?.[0]?.duration) || 1.2) / (Number(m.speed) || 1), m.once ?? ms.once);
  });
  return { steps, sounds, said: c.speaks && on("talk") ? said : [], opts: { ...(on("idle") ? {} : { idle: false }), ...(on("blink") ? {} : { blink: false }) } };
}
/** The attributes a scene's picture carries so the player can draw the model over its poster. */
function p3Attrs(im, moves = [], said = [], opts = {}) {
  if (!im?.model) return "";
  return ` data-ps3d="/user-data/${esc(im.model)}"${moves.length ? ` data-ps3d-moves="${esc(JSON.stringify(moves))}"` : ""}${said.length ? ` data-ps3d-said="${esc(JSON.stringify(said))}"` : ""}${Object.keys(opts).length ? ` data-ps3d-opts="${esc(JSON.stringify(opts))}"` : ""}`;
}
/** For a scene: {attrs, sounds: [[sfx list, {start, cycle, iter}]]} (the sounds of the movements it plays). */
function p3Scene(model, c) {
  const p = p3Plan(c);
  return { attrs: p3Attrs({ model }, p.steps, p.said, p.opts), sounds: p.sounds };
}

/** The parts a model's movements can move (for the Movements panel, which drawn and 3D pictures share). */
const P3_DIGITS = ["l", "r"].flatMap((s) => [`fingers-${s}`, ...["thumb", "index", "middle", "ring", "pinky"].map((d) => `${d}-${s}`), `toes-${s}`, ...[1, 2, 3, 4, 5].map((i) => `toe${i}-${s}`)]);
const p3Parts = (x) => {
  const had = x.model_meta?.joints || [];
  const j = x.character_spec ? [...new Set([...had, "hand-l", "hand-r", "foot-l", "foot-r", ...P3_DIGITS])] : had;   // (characters saved before these were found: a built body always has them)
  const f = (x.model_meta?.shapes || []).length ? ["eyes", "mouth", "mouth-open", "brows", "eyebrows"] : [];
  return [...new Set([...(j.includes("head") ? ["head"] : []), ...j, ...f, ...(x.model_meta?.units || []), ...(j.length ? ["body"] : []), "whole"])];
};

/** The Movements panel's preview for a 3D picture: pic {model, tags, aspect}, played as a scene of this motion would, over and over. */
async function p3Play(box, pic, moves, motion = "talk") {
  let live = box._p3;
  if (!live || live.model !== pic.model || !box.contains(live.host)) {
    box._stop?.();
    box.innerHTML = "";
    const host = document.createElement("div");
    host.className = "c3-view p3-play";
    host.style.cssText = `position:relative;height:300px;width:${Math.round(300 * (pic.aspect || 0.65))}px;margin:90px auto 24px`;   // room above for raised arms and jumps
    host.title = "Drag to turn, scroll to come closer, double-click to face the front";
    box.append(host);
    live = box._p3 = { model: pic.model, host, view: {}, t0: performance.now(), stage: null, set: null };
    box._stop = () => { live.stage?.dispose(); box._p3 = null; };
    PS3D.stage(host, { buffer: `/user-data/${pic.model}`, room: true }).then((st) => {
      if (box._p3 !== live) return st.dispose();
      live.stage = st; if (live.set) st.set(live.set);
      PS3D.orbit(host, live.view, () => st.set(live.view));
      const tick = () => { if (box._p3 !== live || !host.isConnected) { st.dispose(); return; } st.seek(((performance.now() - live.t0) / 1000) % 8); requestAnimationFrame(tick); };
      requestAnimationFrame(tick);
    }).catch((e) => { host.textContent = "This model couldn't be shown: " + String(e?.message || e).slice(0, 160); });
  }
  const walk = motion === "walk-in";
  const plan = p3Plan({ mv: moves, tags: pic.tags || [], said: motion === "still" ? [] : [{ start: 0.6, end: 7 }], speaks: true, motion, x: 50, i: 0, start: 0, delay: 0.2, enter: walk ? 6 : 0.2, walk });
  live.set = { moves: plan.steps, said: plan.said, idle: plan.opts.idle !== false, blink: plan.opts.blink !== false };
  live.stage?.set(live.set); live.t0 = performance.now();
}

const P3_LIVE = [];   // the stages the page is showing (so they stop when the page redraws)
function p3Page(main) {
  P3_LIVE.splice(0).forEach((s) => { try { s.stop = true; s.dispose(); } catch { /* gone */ } });
  const ms = p3Models();
  main.innerHTML = `<div class="card"><div class="row between"><h2 style="margin:0">🧊 3D player</h2>
      <label class="ghost-btn" data-tip="A 3D character from your Mac: a .glb file (one file with the body, its bones and its look)">⬆ Import a 3D model<input type="file" class="p3-file" accept=".glb,.gltf,model/gltf-binary" multiple hidden></label></div>
    <div class="muted" style="margin-top:6px">3D characters (.glb) play in scenes like drawn ones: placed, sized and timed the same way, and moved by the same movements when the player knows their skeleton (head, arms, forearms, legs, shins). Each is also a picture in Catalog → Images (its poster).</div></div>
    ${ms.length ? ms.map((m) => `<div class="card p3-card" data-id="${esc(m.id)}"><div class="row" style="gap:16px;align-items:flex-start;flex-wrap:wrap">
      <div class="p3-view" style="position:relative;width:200px;height:${Math.round(200 / (m.model_meta?.aspect || 0.6))}px;background:repeating-conic-gradient(var(--line) 0 25%,transparent 0 50%) 0 0/16px 16px;border-radius:8px"><img src="/${esc(m.url)}" alt="" style="position:absolute;inset:0;width:100%;height:100%" class="p3-poster"></div>
      <div style="flex:1;min-width:220px"><b>${esc(m.name)}</b>
        <div class="muted p3-info" style="font-size:13px;margin:4px 0">Loading…</div>
        <div class="row" style="gap:6px;flex-wrap:wrap;margin:8px 0"><select class="p3-clip" style="width:auto" aria-label="Its own animation"></select>
          ${P3_TEST_MOVES.map((t, k) => `<button type="button" class="ghost small p3-try" data-k="${k}">${esc(t.name)}</button>`).join("")}
          <button type="button" class="ghost small p3-talk">Talk</button><button type="button" class="ghost small p3-stop">Still</button></div></div></div></div>`).join("")
      : `<div class="card muted">No 3D models yet: ⬆ Import a 3D model.</div>`}`;
  onFiles($(".p3-file", main), async (files) => {
    for (const f of files) await p3Import(f);
    refresh(true);
  });
  $$(".p3-card", main).forEach(async (card) => {
    const m = (S.images || []).find((x) => x.id === card.dataset.id), view = $(".p3-view", card), info = $(".p3-info", card);
    try {
      const stage = await PS3D.stage(view, { buffer: `/user-data/${m.model}` });
      P3_LIVE.push(stage); $(".p3-poster", card).style.opacity = "0";
      const turned = {}; PS3D.orbit(view, turned, () => stage.set(turned));
      const i = stage.info, sel = $(".p3-clip", card);
      sel.innerHTML = `<option value="">${i.clips.length ? "Its own animation…" : "No animation of its own"}</option>${i.clips.map((c) => `<option value="${esc(c.name)}">${esc(c.name || "clip")} (${c.seconds.toFixed(1)} s)</option>`).join("")}`;
      info.textContent = `${i.bones} bones, ${i.joints.length ? "knows: " + i.joints.join(", ") : "its skeleton isn't one the player knows, so only its own animation plays"}; face shapes: ${i.shapes.length ? i.shapes.join(", ") : "none"}.`;
      let t0 = performance.now(), mode = { moves: [], said: [] };
      const play = (o) => { mode = o; stage.set({ moves: o.moves || [], said: o.said || [], still: false }); t0 = performance.now(); };
      sel.onchange = () => { stage.set({ clip: sel.value }); t0 = performance.now(); };
      $$(".p3-try", card).forEach((b) => b.onclick = () => play({ moves: P3_TEST_MOVES[b.dataset.k].moves }));
      $(".p3-talk", card).onclick = () => play({ said: [{ start: 0, end: 600 }] });
      $(".p3-stop", card).onclick = () => play({});
      const tick = () => { if (stage.stop || !card.isConnected) { try { stage.dispose(); } catch { /* gone */ } return; } stage.seek((performance.now() - t0) / 1000); requestAnimationFrame(tick); };
      requestAnimationFrame(tick);
    } catch (e) { info.textContent = "This model couldn't be shown: " + String(e?.message || e).slice(0, 200); }
  });
}

ADDONS["3d-player"] = { import: p3Import, attrs: p3Attrs, scene: p3Scene, play: p3Play, parts: p3Parts, models: p3Models, mount: (root) => PS3D.mountAll(root), page: p3Page };

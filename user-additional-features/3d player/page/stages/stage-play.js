// 3D scenes: playing one (2026-12-26). st3Stage builds the land, its cast and its shots on a canvas and answers show(t): the picture at a moment, from
// the time alone. The maker's preview, a scene's preview in the studio and the renderer all use it, so what is previewed is what is made. The last part
// starts it inside a scene being rendered (server/service/SceneEmbedderImpl.java puts these files there). Names start with st3.

/** Put the camera exactly there (the maker drags it, so nothing moves it afterwards but the ground: it never goes under it). A wide picture is widened by its shape. */
function st3Aim(S, ground, cam) {
  const c = S.camera, [x, y, z] = cam.pos, n = ground.size, over = x > 0 && z > 0 && x < n && z < n && ground.free(x, z) ? ground.y(x, z) + 0.25 : -Infinity;
  c.fov = S.aspect > 1 ? cam.fov * 0.62 : cam.fov; c.position.set(x, Math.max(y, over), z); c.lookAt(...cam.look); if (cam.roll) c.rotateZ(-cam.roll * Math.PI / 180); c.updateProjectionMatrix();
  S.scene.fog.near = (S.t.near || 24) * 1.4; S.scene.fog.far = (S.t.far || 62) * (n / 40) * (y > 24 ? 2.4 : 1.7);
}
const st3Mix = (a, b, k) => a.map((v, i) => v + (b[i] - v) * k);
/** The camera at a moment of a shot (one of st3Order's, with t0 and t1). whereIs(id, t) → [x, y, z] of a cast member; tall(id): how high its head is. */
function st3ShotCam(w, shot, t, whereIs = () => null, tall = () => 1.6) {
  const even = Math.max(0, Math.min(1, (t - shot.t0) / Math.max(0.01, shot.t1 - shot.t0)));
  if (shot.flight) return wdFlightCam(w, shot.flight, even);
  const k = shot.ease === "even" ? even : st3Smooth(even), a = shot.from, b = shot.to || a, cam = { pos: st3Mix(a.pos, b.pos, k), look: st3Mix(a.look, b.look, k), fov: a.fov + (b.fov - a.fov) * k };
  const film = (q) => (shot.round || shot.shake || shot.lean ? st3Handled(q, shot, t, even) : q), now = shot.follow && whereIs(shot.follow.who, t); if (!now) return film(cam);
  if (shot.follow.how === "look") return film({ ...cam, look: [now[0], now[1] + tall(shot.follow.who) * 0.8, now[2]] });
  const was = shot.follow.at || whereIs(shot.follow.who, shot.t0), by = now.map((v, i) => v - was[i]); return film({ ...cam, pos: cam.pos.map((v, i) => v + by[i]), look: cam.look.map((v, i) => v + by[i]) });
}

/** When each effect starts and stops: at its word, else its own second; secs 0: until the end. */
const st3EffectTimes = (list) => list.map((e, i) => { const t0 = e.at ?? e.start; return { ...e, seed: 40 + i * 7, t0, t1: e.secs > 0 ? t0 + e.secs : Infinity }; });

/** Build it. play: what st3Play answered. → {S (the land), ground, cast, shots, seconds, shoot(shots), show(t, cam), cameraAt(t), whereIs(id, t), resize(w, h), dispose()}; cam: look from there instead of the shot's camera. */
async function st3Stage(canvas, play, width, height) {
  const S = await wdScene({ ...play.world, view: "front" }, canvas, width, height), ground = st3Ground(S), W = S.w;
  const wide = { t0: 0, t1: 1, from: wdCamera(W, "front", width / height) };
  let { list: shots, end: shotsEnd } = st3Order(play.shots, (s) => s.secs);
  const plans = new Map(), movers = new Map((play.props || []).map((p) => [p.id, st3Mover(p, ground)])), high = new Map();
  const whereIs = (id, t) => (plans.get(id) || movers.get(id))?.place(t) || null, tall = (id) => high.get(id) || 1.6;
  const shotAt = (t) => { let k = shots.length ? 0 : -1; shots.forEach((x, i) => { if (t >= x.t0 - 1e-6) k = i; }); return k; }, filmed = (s, t) => (s ? st3ShotCam(W, s, Math.max(t, s.t0), whereIs, tall) : wide.from), cameraAt = (t) => filmed(shots[shotAt(t)], t);
  const seats = st3Seats(S.THREE, play.cast, plans, movers), { order, loop } = st3Riders(play.cast);   // (stage-rides.js)
  for (const c of order) plans.set(c.id, st3Plan(c, ground, (t) => cameraAt(t).pos, whereIs, loop.has(c.id) ? null : seats));
  const cast = [], carry = play.props ? st3Carry(play.cast.map((c) => ({ id: c.id, name: c.name, plan: plans.get(c.id) })), play.props) : null;   // (stage-props.js)
  for (const c of play.cast) { try { const a = await st3Actor(S, c, plans.get(c.id), play.walk, play.said, carry?.arms.get(c.id), { plans, whereIs, tall, eye: (t) => cameraAt(t).pos }); high.set(c.id, a.tall); seats.measure(c.id, a.root); seats.rises.set(c.id, a.rise); cast.push(a); } catch (e) { console.warn("3D scene: a character was left out:", e); } }
  for (const m of play.things || []) { try { (await wdAddCharacter(S, { name: m.name, model: m.glb }, { ...m, walk: false })).update(0, 0); } catch (e) { console.warn("3D scene: a thing was left out:", e); } }
  const props = carry ? await st3Things(S, ground, play.props, carry, new Map(cast.map((a) => [a.id, a])), movers) : null; props?.list.forEach((x) => high.set(x.id, Math.max(0.5, x.tall))); if (props && play.cast.some((c) => c.steps.some((s) => s.do === "ride"))) { props.list.forEach((x) => seats.measure(x.id, x.root, x.p.scale)); props.settle(); }
  const effects = play.effects?.length ? st3Effects(S, st3EffectTimes(play.effects), (e, t) => { if (!e.on) return [e.x, ground.y(e.x, e.z) + e.up, e.z]; const p = plans.has(e.on) ? whereIs(e.on, t) : props?.held(e.on, t) ? props.at(e.on) : movers.get(e.on)?.at(t).pos; return p && [p[0], p[1] + e.up, p[2]]; }) : null, lens = st3Lens(S);
  const look = play.look ? st3StyleOf(play.look) : null; if (look) await st3Styled(S, look);   // (2026-12-28) a video style made for 3D scenes (stage-style.js); none: as before
  const falls = play.world.weather === "rain" || play.world.weather === "snow", sky = document.createElement("canvas"); let drawn = false;   // over the picture: rain and snow, and what one shot leaves while the next begins
  sky.width = width; sky.height = height; sky.style.cssText = "position:absolute;inset:0;width:100%;height:100%;pointer-events:none"; canvas.after(sky);
  return { S, ground, cast, plans, movers, props, effects, get wrong() { return [...(carry ? [...carry.wrong, ...(props?.far() || [])] : []), ...st3RideFaults(play.cast, plans, seats, loop, tall)]; }, sky, cameraAt, whereIs, tall, planOf: (id) => plans.get(id) || movers.get(id), low: (id, t) => cast.find((a) => a.id === id)?.low(t) || 0,
    get shots() { return shots; }, get seconds() { return Math.max(shotsEnd, ...[...plans.values(), ...movers.values()].map((p) => p.end), 0); },
    /** Other shots, on the same land and cast (the maker changes them all the time). */
    shoot(list) { ({ list: shots, end: shotsEnd } = st3Order(list, (s) => s.secs)); },
    show(t, cam = null) {
      t = st3StyleTime(look, t);   // (in whole pictures when the look asks for it)
      S.time(t);   // (the wind, the waves: world-motion.js)
      for (const a of cast) a.stand(t);
      st3StyleBob(look, cast, t);   // (hand puppets, when the look asks for it)
      if (props) props.show(t);
      const g = sky.getContext("2d"), film = (s, own) => { const c = own || filmed(s, t); st3Aim(S, ground, c); effects?.show(t, S.camera); if (own) S.draw(); else lens.draw(s, c); };
      if (drawn || falls) { g.clearRect(0, 0, sky.width, sky.height); drawn = false; }
      const i = shotAt(t), over = cam ? null : st3Between(shots, i, t);
      if (over?.old) { film(over.old); g.globalAlpha = over.k; g.drawImage(canvas, 0, 0, sky.width, sky.height); g.globalAlpha = 1; drawn = true; }
      film(shots[i], cam);
      if (over?.cover) { g.globalAlpha = over.dark; g.fillStyle = over.cover; g.fillRect(0, 0, sky.width, sky.height); g.globalAlpha = 1; drawn = true; }
      if (falls) wdFalling(sky, play.world.weather, t);
      if (st3StyleOver(look, canvas, sky, t)) drawn = true;   // (big pixels, a lamp, curtains: when the look asks for them)
    },
    resize(w, h) { S.resize(w, h); sky.width = w; sky.height = h; },
    dispose() { sky.remove(); lens.dispose(); S.scene.traverse((o) => { if (o.isSkinnedMesh) { o.geometry.dispose(); o.material.map?.dispose(); o.material.dispose(); } }); S.dispose(); } };
}
/** Draw one inside its box (a .ps3d-land of a scene), at the box's own size. → the stage, with seek(t). */
async function st3Fill(box) {
  const play = JSON.parse(box.dataset.ps3dLand); st3KeepSurfaces(play);
  const cv = document.createElement("canvas"), k = Math.min(1, 1920 / Math.max(box.offsetWidth, box.offsetHeight, 1));
  cv.style.cssText = "position:absolute;inset:0;width:100%;height:100%;display:block"; cv.width = Math.max(2, Math.round(box.offsetWidth * k)); cv.height = Math.max(2, Math.round(box.offsetHeight * k)); box.append(cv);
  const stage = await st3Stage(cv, play, cv.width, cv.height); stage.seek = (t) => stage.show(t + (play.from || 0)); stage.seek(0);
  return stage;
}

/** (2026-12-28) The saved materials a play brought along, added to the list of pictures where it hasn't them (a rendered video has none). */
function st3KeepSurfaces(play) {
  if (!Array.isArray(play?.surfaces) || typeof S === "undefined" || !Array.isArray(S.images)) return;
  for (const x of play.surfaces) if (x && typeof x.id === "string" && typeof x.file === "string" && x.material && typeof x.material === "object" && !S.images.some((y) => y.id === x.id)) S.images.push(x);
}

// ---- in the studio's page: a scene's preview -----------------------------------------------------------------------------------
const ST3_ON = new WeakSet();
PS3D.mountLands = async (root = document) => {
  for (const box of root.querySelectorAll(".ps3d-land")) {
    if (ST3_ON.has(box)) continue; ST3_ON.add(box);
    try {
      const t0 = performance.now(), stage = await st3Fill(box);
      const tick = () => { if (!box.isConnected) return stage.dispose(); if (box.offsetParent) stage.seek((performance.now() - t0) / 1000); requestAnimationFrame(tick); };
      tick();
    } catch (e) { ST3_ON.delete(box); console.warn("3D scene:", e); }   // (its picture stays)
  }
};
/** The same scenes held t seconds in: shot(box) turns what is drawn into still pictures. */
PS3D.stillLands = async (root, t, shot) => {
  for (const box of root.querySelectorAll(".ps3d-land")) {
    if (ST3_ON.has(box)) continue; ST3_ON.add(box);
    try { const stage = await st3Fill(box); stage.seek(t); shot(box); stage.dispose(); } catch (e) { ST3_ON.delete(box); console.warn("3D scene:", e); }   // (its picture stays)
  }
};
// ---- inside a scene that is being rendered: the renderer drives it with hf-seek ------------------------------------------------
/** srcs64: three.js, packed (null: the 3D characters of the same scene brought it); glbs: {a model's address: its file, packed}. */
PS3D.bootLands = (srcs64, glbs) => {
  let last = 0; const stages = [];
  const ready = (async () => {
    const txt = async (b) => new TextDecoder().decode(await PS3D.unpack(b)), from = srcs64 || PS3D.srcs64, srcs = { three: await txt(from.three), gltf: await txt(from.gltf), bgu: await txt(from.bgu) };
    PS3D.fetchSrcs = async () => srcs;
    for (const [url, b] of Object.entries(glbs)) WD_GLB.set(url, (await PS3D.unpack(b)).buffer);
    for (const box of document.querySelectorAll(".ps3d-land")) stages.push(await st3Fill(box));
  })();
  ((window.__hf = window.__hf || {}).buildReady = window.__hf.buildReady || {}).lands = ready;
  window.addEventListener("hf-seek", (e) => { last = e.detail.time; for (const s of stages) s.seek(last); });
  ready.then(() => { for (const s of stages) s.seek(last); });
};

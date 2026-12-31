// 3D scenes: shots that may look wrong (2026-12-26, owner: "warn about bad shots before saving"): somebody cut off at the edge, somebody talking with their back to the camera, or something
// standing in the way. Each shot is looked at three times on the land itself, as it will be filmed. The desk lists them and asks before saving; Auto-pilot gets them with what it made. Names start with sc3.
/** What may look wrong. stage: st3Stage's; scene: what it was built from. → [{shot (its place in the list), t, who (a cast id), kind: "edge"|"away"|"blocked", text}]. The stage is left showing another moment. */
function sc3Checks(stage, scene) {
  const { S } = stage, { THREE } = S, cam = S.camera, out = [], V = (p) => new THREE.Vector3(...p), ray = new THREE.Raycaster(), own = new Set([...stage.cast.map((a) => a.root), ...(stage.props?.list || []).map((x) => x.root), ...(stage.effects?.roots || [])]);
  const land = S.scene.children.filter((o) => !own.has(o) && !o.isLight), name = (id) => scene.cast.find((c) => c.id === id)?.name || "Somebody", deg = (a, b) => Math.abs(Math.atan2(Math.sin(a - b), Math.cos(a - b))) * 180 / Math.PI;
  /** How somebody stands in the picture now. */
  const seen = (a, t) => {
    const stood = stage.whereIs(a.id, t), h = a.tall, feet = [stood[0], stood[1] - (stage.low?.(a.id, t) || 0), stood[2]], up = (k, side = 0) => { const right = new THREE.Vector3(1, 0, 0).applyQuaternion(cam.quaternion).multiplyScalar(side * h); return V(feet).add(new THREE.Vector3(0, h * k, 0)).add(right); }, on = (v) => { const front = v.clone().applyMatrix4(cam.matrixWorldInverse).z < -0.05, p = v.clone().project(cam); return { x: p.x, y: p.y, front }; };
    const top = on(up(1)), chin = on(up(0.76)), mid = on(up(0.88)), left = on(up(0.88, -0.12)), right = on(up(0.88, 0.12)), foot = on(up(0));
    return { a, feet, head: up(0.88), mid, front: mid.front, size: Math.abs(top.y - foot.y) / 2, headIn: mid.front && Math.abs(mid.x) < 1 && Math.abs(mid.y) < 1,
      cut: mid.front && ((left.x < -1.02 && right.x > -1) || (right.x > 1.02 && left.x < 1)) && chin.y > -1 && top.y < 1 ? "side" : mid.front && Math.abs(mid.x) < 1 && top.y > 1.04 && chin.y < 1 && (top.y - 1) / (top.y - chin.y) > 0.3 ? "top" : "", away: deg(a.plan.facing(t), Math.atan2(cam.position.x - feet[0], cam.position.z - feet[2])) };
  };
  const inWay = (one, all) => {
    const from = cam.position.clone(), to = one.head, far = from.distanceTo(to), dir = to.clone().sub(from).normalize(); ray.set(from, dir); ray.near = 0; ray.far = Math.max(0.1, far - one.a.tall * 0.25);
    for (const o of all) { if (o === one || !o.front) continue; const p = V(o.feet), foot = new THREE.Vector3(p.x - from.x, 0, p.z - from.z), flat = new THREE.Vector3(dir.x, 0, dir.z), len = flat.length() || 1, along = foot.dot(flat) / (len * len), at = from.clone().addScaledVector(dir, along);
      if (along > 0.1 && along < far - 0.4 && Math.hypot(at.x - p.x, at.z - p.z) < o.a.tall * 0.12 && at.y > p.y && at.y < p.y + o.a.tall) return name(o.a.id); }
    for (const x of stage.props?.list || []) { const box = new THREE.Box3().setFromObject(x.root), hit = ray.ray.intersectBox(box, new THREE.Vector3()); if (hit && hit.distanceTo(from) < ray.far && !(box.containsPoint(to))) return x.p.name; }
    return ray.intersectObjects(land, true).length ? "the town" : "";
  };
  const near = (o) => o.head.distanceTo(cam.position);   // (somebody nearer than who it is about, seen from behind, is an over-the-shoulder view: fine at the edge)
  stage.shots.forEach((s, shot) => {
    const len = s.t1 - s.t0; if (len < 0.1) return; const found = new Map(), add = (kind, who, t, text) => { const k = `${kind} ${who}`, f = found.get(k) || { shot, t, who, kind, text, n: 0 }; f.n++; found.set(k, f); };
    for (const t of [s.t0 + Math.min(0.1, len / 4), (s.t0 + s.t1) / 2, s.t1 - Math.min(0.1, len / 4)]) {
      stage.show(t); cam.updateMatrixWorld(true); S.scene.updateMatrixWorld(true);
      const all = stage.cast.filter((a) => a.root.visible).map((a) => seen(a, t)), talks = all.filter((o) => o.headIn && o.size > 0.12 && o.a.plan.steps.some((x) => x.do === "talk" && t >= x.t0 && t < x.t1)), led = all.find((o) => o.a.id === s.follow?.who), main = [...new Set([...(led ? [led] : []), ...talks])];
      if (!main.length) { const mid = all.filter((o) => o.headIn && o.size > 0.25).sort((a, b) => Math.abs(a.mid.x) - Math.abs(b.mid.x))[0]; if (mid) main.push(mid); }
      for (const o of all) if (o.cut && (o.size > 0.25 || main.includes(o)) && !(o.away > 110 && main.some((m) => m !== o && near(m) > near(o)))) add("edge", o.a.id, t, `${name(o.a.id)}'s head is cut off at the ${o.cut === "top" ? "top" : "side"}.`);
      if (led && !led.headIn && !led.cut) add("edge", led.a.id, t, `It follows ${name(led.a.id)}, but their face isn't in the picture.`);
      for (const o of talks) if (o.away > 105) add("away", o.a.id, t, `${name(o.a.id)} talks with their back to the camera.`);
      if (!talks.length && main.length === 1 && main[0].headIn && main[0].away > 120 && !main[0].a.plan.walks.some((w) => t >= w.t0 && t < w.t0 + w.walk.secs) && !all.some((o) => o !== main[0] && o.headIn && o.away < 90)) add("away", main[0].a.id, t, `${name(main[0].a.id)} is seen from behind, and nobody faces the camera.`);
      for (const o of main) if (o.headIn) { const what = inWay(o, all); if (what) add("blocked", o.a.id, t, `${what === "the town" ? "Something in the town" : what} is in front of ${name(o.a.id)}'s face.`); }
    }
    out.push(...[...found.values()].filter((f) => f.n > 1).map(({ n, ...f }) => ({ ...f, t: st3Round(f.t) })));   // (twice of three: somebody walking out of the picture is fine)
  });
  return out;
}
/** The desk's list of them, over the Camera tab. */
const sc3ChecksHtml = (D) => !D.checks?.length ? "" : `<div class="s3-look"><b>${D.checks.length === 1 ? "One shot may look wrong" : `${D.checks.length} things to look at`}</b>${D.checks.map((w, i) => `<div class="s3-lookrow" data-look="${i}"><span class="s3-num">${w.shot + 1}</span><span class="grow">${esc(w.text)}</span><button type="button" class="ghost small s3-lookgo">Show</button><button type="button" class="ghost small s3-lookfix" data-tip="Films them again from a side where their face can be seen">Film again</button></div>`).join("")}</div>`;
function sc3ChecksWire(D, root) {
  $$("[data-look]", root).forEach((el) => { const w = D.checks[+el.dataset.look], pick = () => { D.shot = w.shot; D.free = null; };
    $(".s3-lookgo", el).onclick = () => { pick(); D.redraw(); D.go(w.t); };
    $(".s3-lookfix", el).onclick = () => { const s = D.scene.shots[w.shot], at = D.stage.shots[w.shot].t0; let best = null;
      for (const kind of ["half", "full", "close"]) { const from = sc3Frame(D.stage, w.who, kind, w.t); if (!from) continue; const now = { ...s, from, ease: "smooth", follow: { who: w.who, how: "along", at: D.stage.whereIs(w.who, w.t) } }; delete now.to; delete now.flight; D.scene.shots[w.shot] = now; D.stage.shoot(st3Play(D.scene, { said: D.said || [], marks: D.marks }).shots); if (!sc3Checks(D.stage, D.scene).some((x) => x.shot === w.shot)) { best = now; break; } best ||= now; }
      D.scene.shots[w.shot] = best || s; pick(); D.changed("shots"); D.redraw(); D.go(at); }; });
}

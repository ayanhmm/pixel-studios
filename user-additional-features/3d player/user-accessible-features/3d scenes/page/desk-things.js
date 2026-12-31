// 3D scenes: the desk's Things tab (2026-12-26, owner: "add a prop from the library and move it in the preview"): things from the library that stand in the scene and that people can
// pick up, give and drop (Characters tab). A thing is moved by dragging it in the picture or on the plan, or with its numbers. Names start with sc3.
/** A step's choice of a thing, and of who gets it. */
const sc3ThingPick = (D, s, others) => `${(D.scene.props || []).length ? sc3Pick("s3-prop", "Thing", [["", "Choose one…"], ...D.scene.props.map((p) => [p.id, p.name])], s.prop) : `<span class="s3-warn">Add a thing first, in the Things tab.</span>`}${s.do === "give" ? sc3Pick("s3-gets", "To", [["", "Choose someone…"], ...others.map((x) => [x.id, x.name])], s.to) : ""}`;
/** The things on the plan from above. */
const sc3ThingDots = (D) => (D.scene.props || []).map((p) => { const at = D.stage?.props?.at(p.id) || [p.x, 0, p.z]; return `<g class="s3-dot" data-p="${p.id}" transform="translate(${at[0]} ${at[2]})"><rect x="-.95" y="-.95" width="1.9" height="1.9" rx=".35" fill="#f2c14e" stroke="${D.thing === p.id && D.tab === "things" ? "#111" : "#fff"}" stroke-width="${D.thing === p.id && D.tab === "things" ? 0.4 : 0.22}"/></g>`; }).join("");
function sc3ThingsHtml(D) {
  const props = D.scene.props || [], p = props.find((x) => x.id === D.thing), lib = wdLibrary(), person = (x) => (x.tags || []).some((t) => /character/.test(t)), made = [...lib.filter((x) => !person(x)), ...lib.filter(person)];
  const mine = props.map((x) => { const im = mediaOf("images", x.image); return `<button type="button" class="s3-who" data-thing="${x.id}" aria-pressed="${D.thing === x.id}" style="--tone:#f2c14e">${im ? `<img src="/${esc(im.preview_url || im.url)}" alt="">` : ""}<span>${esc(x.name || "?")}${im ? "" : " (gone from the library)"}</span></button>`; }).join("");
  const add = props.length >= ST3_MAX.props ? `<div class="muted s3-say">That is the most a scene holds (${ST3_MAX.props}).</div>` : `<details class="s3-addthing" ${props.length ? "" : "open"}><summary>Add a thing</summary>${made.length ? `<input type="search" class="s3-findface" placeholder="Search your 3D models…" aria-label="Search your 3D models"><div class="s3-faces">${made.map((x) => `<button type="button" class="s3-face" data-addthing="${esc(x.id)}" data-text="${esc([x.name, ...(x.tags || [])].join(" "))}"><img src="/${esc(x.preview_url || x.url)}" alt="" loading="lazy"><span>${esc(x.name)}</span></button>`).join("")}</div>` : `<div class="muted s3-say">You have no 3D models yet: build a prop in Blocky art or Basic art, under Props.</div>`}</details>`;
  const write = props.length < ST3_MAX.props ? `<div class="s3-addwords"></div>` : "";
  const users = p ? D.scene.cast.filter((c) => c.steps.some((s) => s.prop === p.id)).map((c) => c.name) : [];
  const one = !p ? "" : `<div class="s3-sec"><div class="s3-lab">${esc(p.name)}</div><div class="s3-fields">
      ${sc3Box("s3-pscale", "Size", p.scale, { min: 0.1, max: 8 })}${sc3Box("s3-pup", "Height off the ground", p.up, { min: 0, max: 20, tip: "For a thing on a table: how high its foot is, in blocks" })}${sc3Turns("s3-p", p)}
      ${sc3Made("s3-pmade", p)}${sc3Pick("s3-pwobble", "Wobble", [["none", "None"], ["gentle", "Gentle"], ["strong", "Strong"]], p.wobble?.how || "none")}${p.wobble ? sc3Box("s3-pwobat", "Starts at", p.wobble.at || 0, { min: 0, max: 600, step: 0.5, unit: "s", tip: "When it starts to wobble, in seconds from the start of the scene" }) + `<label class="s3-f" data-tip="It starts when this word is said in the scene (instead of at a time)">Or on the word <input type="text" class="s3-pwobword" maxlength="60" value="${esc(p.wobble.word || "")}"></label><span class="s3-pwobbeat">${sc3Beat(p.wobble, D.marks, "It starts to wobble")}</span>` : ""}
      <button type="button" class="ghost small s3-pcopy" ${props.length < ST3_MAX.props ? "" : "disabled"}>Duplicate</button><button type="button" class="ghost small s3-pout">Take out</button></div>
      <div class="muted s3-say">${users.length ? `Used by ${esc(users.join(", "))}. This is where it lies before they pick it up.` : "Drag it in the picture to move it. To have somebody use it, give them the step “Pick up a thing” in Characters."}</div>${sc3MoverHtml(D, p)}</div>`;
  return `<div class="s3-castdesk"><div>${sc3PlanHtml(D)}<div class="muted s3-say">The land from above; the front is at the bottom. Drag a yellow square to move that thing.</div></div><div class="s3-castside">${props.length ? `<div class="s3-whos">${mine}</div>` : ""}${add}${write}</div></div>${one}`;
}
function sc3ThingsWire(D, root) {
  const props = D.scene.props || [], p = props.find((x) => x.id === D.thing), done = () => { D.changed("cast"); D.redraw(); };
  /** Put it there now, on the land as it stands; built whole again only where somebody uses it (their hands and the drops follow). */
  const put = (q) => { const on = D.stage?.props?.list.find((x) => x.id === q.id); MODAL.dirty = true; D.keep(); if (!on || q.steps?.length) return D.changed("cast"); Object.assign(on.p, { x: q.x, z: q.z, up: q.up, scale: q.scale, turn: q.turn, tilt: q.tilt, roll: q.roll }); D.stage.props.settle(); D.draw(); };
  const add = (im, like = {}, ahead = 12) => { const S0 = D.stage, w = S0?.S.w, n = D.scene.props?.length || 0, [x, z] = like.x != null ? [like.x + 0.8, like.z] : S0 ? S0.ground.near(w.hx + (n % 5 - 2) * 1.2, w.hz + ahead) : [20, 26]; let k = 1; while (props.some((q) => q.id === `p${k}`)) k++;
    (D.scene.props ||= []).push({ up: 0, scale: 1, turn: 0, ...like, id: `p${k}`, image: im.id, name: im.name, x: st3Round(x), z: st3Round(z) }); D.thing = `p${k}`; done(); };
  $$("[data-thing]", root).forEach((b) => { b.onclick = () => { D.thing = b.dataset.thing; D.pick = null; D.redraw(); }; });
  $$("[data-addthing]", root).forEach((b) => { b.onclick = () => add(mediaOf("images", b.dataset.addthing)); });
  addOn("3d-words")?.writer($(".s3-addwords", root), (im) => add(im, {}, 7));   // (nearer the houses than a small thing: words are wide, and right in front of the camera they would be out of the picture)
  const find = $(".s3-findface", root); if (find) find.oninput = () => filterShown(find.value, $$(".s3-face", root));
  sc3PlanDrag(D, root, (kind, id, [x, z], end) => { if (kind !== "p") return; const q = props.find((y) => y.id === id); D.thing = id; if (x != null) { Object.assign(q, { x, z }); if (end || !q.steps?.length) put(q); } if (end) D.redraw(); },
    ([x, z]) => { const s = p?.steps?.[D.pick?.step]; if (!s) return false; Object.assign(s, { x, z }); D.pick = null; done(); return true; });
  /** In the picture: a thing under the pointer is dragged over the ground at its own height, instead of turning the camera. */
  D.grab = (e, cv) => {
    if (!D.stage?.props) return null; const { S } = D.stage, { THREE } = S, box = cv.getBoundingClientRect(), ray = new THREE.Raycaster(), aim = (ev) => ray.setFromCamera(new THREE.Vector2((ev.clientX - box.left) / box.width * 2 - 1, 1 - (ev.clientY - box.top) / box.height * 2), S.camera);
    aim(e); const hits = D.stage.props.list.map((x) => { const d = ray.ray.intersectBox(new THREE.Box3().setFromObject(x.root).expandByScalar(0.12), new THREE.Vector3()); return d && { x, far: d.distanceTo(ray.ray.origin) }; }).filter(Boolean).sort((a, b) => a.far - b.far)[0]; if (!hits) return null;
    const q = props.find((y) => y.id === hits.x.id), high = D.stage.ground.y(q.x, q.z) + q.up, plane = new THREE.Plane(new THREE.Vector3(0, 1, 0), -high), at = () => ray.ray.intersectPlane(plane, new THREE.Vector3()), from = at(), was = [q.x, q.z], n = D.stage.ground.size; if (!from) return null;
    D.thing = q.id;
    return { move(ev) { aim(ev); const now = at(); if (!now) return; const hold = (v) => st3Round(Math.max(0.5, Math.min(n - 0.5, v))); q.x = hold(was[0] + now.x - from.x); q.z = hold(was[1] + now.z - from.z); put(q); D.dots(); }, end() { D.redraw(); } };
  };
  if (!p) return;
  for (const [cls, key, lo, hi] of [["s3-pscale", "scale", 0.1, 8], ["s3-pup", "up", 0, 20], ["s3-pturn", "turn", -360, 360], ["s3-ptilt", "tilt", -90, 90], ["s3-proll", "roll", -180, 180]]) $(`.${cls}`, root).onchange = (e) => { p[key] = st3Round(st3Num(e.target.value, lo, hi, p[key] || 0)); put(p); };
  $(".s3-pmade", root).onchange = (e) => { if (e.target.value === "none") delete p.made; else p.made = e.target.value; done(); };
  $(".s3-pwobble", root).onchange = (e) => { if (e.target.value === "none") delete p.wobble; else p.wobble = { ...(p.wobble || {}), how: e.target.value }; done(); };   // (built again: the wobble is part of how it is drawn)
  const wob = $(".s3-pwobat", root), word = $(".s3-pwobword", root);
  if (wob) wob.onchange = (e) => { p.wobble.at = st3Round(st3Num(e.target.value, 0, 600, 0)); delete p.wobble.word; delete p.wobble.beat; word.value = ""; done(); };
  if (word) word.onchange = (e) => { const w = e.target.value.trim(); if (w) { p.wobble.word = w; delete p.wobble.at; delete p.wobble.beat; } else delete p.wobble.word; done(); };
  const wobBeat = $(".s3-pwobbeat .s3-beat", root); if (wobBeat) wobBeat.onchange = () => { if (wobBeat.value) { p.wobble.beat = wobBeat.value; delete p.wobble.word; delete p.wobble.at; } else delete p.wobble.beat; done(); };   // (2026-12-30) on a beat
  sc3MoverWire(D, root, p, done);
  $(".s3-pcopy", root).onclick = () => add({ id: p.image, name: p.name }, JSON.parse(JSON.stringify(p)));
  $(".s3-pout", root).onclick = () => { sc3Gone(D, p.id); D.scene.props = props.filter((x) => x !== p); D.scene.cast.forEach((c) => c.steps.forEach((s) => { if (s.prop === p.id) s.prop = ""; })); D.thing = D.scene.props[0]?.id || ""; if (!D.scene.props.length) delete D.scene.props; done(); };
}
SC3_TABS.push({ id: "things", icon: "cube", label: "Things", at: 2, html: sc3ThingsHtml, wire: sc3ThingsWire });

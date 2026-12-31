// 3D scenes: the desk's Camera tab (2026-12-26, owner: "camera moved by dragging, exact numbers available behind it"): the shots, one after the other with a cut
// between them. The picture is the camera: drag it, then say what the view is for. Names start with sc3.
/** How a shot is filmed: how it begins, its colours, what is behind, the camera's own movement. */
function sc3FilmHtml(s, i) {
  const some = ["cut", "look", "blur", "rays", "shade", "shake", "lean", "round"].filter((k) => s[k]).length, none = (list, first) => [["", first], ...Object.entries(list)];
  return `<details class="s3-film" ${some ? "open" : ""}><summary>Film style${some ? ` · ${some} set` : ""}</summary><div class="s3-fields">
      ${sc3Pick("s3-cut", "Begins", none(ST3_CUTS, i ? "With a plain cut" : "At once"), s.cut || "")}${sc3Pick("s3-look2", "Colours", none(ST3_LOOKS, "As they are"), s.look || "")}${sc3Pick("s3-blur", "Background", none(ST3_BLURS, "Sharp"), s.blur || "")}${sc3Pick("s3-shake", "Hand-held", none(ST3_SHAKES, "No, steady"), s.shake || "")}${sc3Pick("s3-rays", "Light rays", none(ST3_RAYS, "None"), s.rays || "")}${sc3Pick("s3-shade", "Corner shading", none(ST3_SHADES, "None"), s.shade || "")}
      ${s.flight ? "" : sc3Box("s3-round", "Circles round", s.round || "", { min: -720, max: 720, step: 15, unit: "°", hold: "0", tip: "The camera goes round what it looks at while the shot lasts: 90 is a quarter of the way, minus goes the other way" })}${sc3Box("s3-lean", "Leans", s.lean || "", { min: -60, max: 60, step: 1, unit: "°", hold: "0", tip: "A tilted picture feels uneasy: 8 to 15 is enough" })}
      <button type="button" class="ghost small s3-lookall" data-tip="Every shot gets these colours">Same colours for every shot</button></div></details>`;
}
function sc3CameraHtml(D) {
  const shots = D.scene.shots, i = D.shot, s = shots[i], cast = D.scene.cast, cam = (label, which) => { const c = s?.[which]; return c ? `<div class="s3-nums"><b>${label}</b>${["pos", "look"].map((k) => `<span>${k === "pos" ? "stands at" : "looks at"}</span>${c[k].map((v, n) => `<input type="number" form="none" step="0.1" class="s3-num3" data-w="${which}" data-k="${k}" data-n="${n}" value="${v}" aria-label="${label}, ${k === "pos" ? "stands at" : "looks at"}, ${["across", "up", "towards the front"][n]}">`).join("")}`).join("")}<span>width of view</span><input type="number" form="none" step="1" min="12" max="100" class="s3-num3" data-w="${which}" data-k="fov" value="${c.fov}" aria-label="${label}, width of view in degrees"></div>` : ""; };
  const frames = `<div class="s3-sec"><div class="s3-lab">Find a view</div><div class="s3-fields">
      ${cast.length ? `<select class="s3-framewho" aria-label="Who to look at">${optionList(cast.map((c) => [c.id, c.name]), D.frameWho || cast[0].id)}</select>${Object.entries(SC3_FRAMES).map(([k, v]) => `<button type="button" class="ghost small s3-frame" data-frame="${k}">${v}</button>`).join("")}` : ""}
      <select class="s3-view" aria-label="A view of the town"><option value="">The town…</option>${optionList(Object.entries(WD_VIEWS))}</select></div>
      <div class="muted s3-say">${SC3_FLY_SAYS}.</div></div>`;
  const free = `<div class="s3-moved" ${D.free ? "" : "hidden"}><b>You moved the camera.</b><div class="s3-fields">${shots.length < ST3_MAX.shots ? `<button type="button" class="small s3-newshot">＋ New shot from here</button>` : ""}${s && !s.flight ? `<button type="button" class="ghost small s3-asstart">Start shot ${i + 1} here</button><button type="button" class="ghost small s3-asend">End shot ${i + 1} here</button>` : ""}<button type="button" class="ghost small s3-backcam">Back to the shot</button></div></div>`;
  const one = !s ? "" : `<div class="s3-sec s3-one"><div class="s3-lab">Shot ${i + 1}</div><div class="s3-fields">${sc3Box("s3-shotsecs", "Lasts", s.secs, { min: 0.3, max: ST3_MAX.secs, unit: "s" })}
      ${s.flight ? "" : `<span class="s3-f">${s.to ? `Moves to a second view <button type="button" class="ghost small s3-noend">Stand still instead</button>` : "Stands still"}</span>`}
      ${s.to || s.flight ? "" : `<button type="button" class="ghost small s3-push">Push in slowly</button>`}${s.to ? sc3Pick("s3-ease", "Speed", [["smooth", "Soft start and stop"], ["even", "Even"]], s.ease) : ""}
      ${sc3Pick("s3-flight", "Ready flight", [["", "None"], ...Object.entries(WD_FLIGHTS)], s.flight || "")}
      ${(cast.length || D.scene.props?.length) && !s.flight ? sc3Pick("s3-follow", "Follows", [["", "Nobody"], ...[...cast, ...(D.scene.props || [])].flatMap((c) => [[`${c.id} look`, `${c.name}: turns after them`], [`${c.id} along`, `${c.name}: moves with them`]])], s.follow ? `${s.follow.who} ${s.follow.how}` : "") : ""}${sc3Cue(s.word, "It cuts to this shot", s, D.marks)}</div>
      ${sc3FilmHtml(s, i)}
      ${s.flight ? "" : `<details class="s3-exact"><summary>Exact numbers</summary>${cam("Start", "from")}${cam("End", "to")}</details>`}
      <div class="s3-fields"><button type="button" class="ghost small s3-earlier" ${i ? "" : "disabled"}>Earlier</button><button type="button" class="ghost small s3-later" ${i < shots.length - 1 ? "" : "disabled"}>Later</button><button type="button" class="ghost small s3-copyshot" ${shots.length < ST3_MAX.shots ? "" : "disabled"}>Duplicate</button><button type="button" class="ghost small s3-delshot">Delete</button></div></div>`;
  const none = shots.length ? "" : `<div class="s3-none"><b>No shots yet</b><div class="muted">Move the camera in the picture and press “New shot from here”, or start from three ready ones.</div><button type="button" class="small s3-three">Make three shots for me</button></div>`;
  return `${typeof sc3ChecksHtml === "function" ? sc3ChecksHtml(D) : ""}${free}${none}${one}${frames}`;
}
function sc3CameraWire(D, root) {
  const shots = D.scene.shots, i = D.shot, s = shots[i], done = () => { D.changed("shots"); D.redraw(); }, on = (sel, fn, ev = "onclick") => { const el = $(sel, root); if (el) el[ev] = () => fn(el); };
  const here = () => st3CamOf(D.camera()), pickShot = (n) => { D.shot = n; D.free = null; };
  on(".s3-newshot", () => { shots.splice(shots.length ? i + 1 : 0, 0, { secs: 3, from: here(), ease: "smooth" }); pickShot(shots.length > 1 ? i + 1 : 0); done(); D.go(D.stage.shots[D.shot]?.t0 || 0); });
  on(".s3-asstart", () => { s.from = here(); if (s.follow) s.follow.at = D.stage.whereIs(s.follow.who, D.t); D.free = null; done(); D.go(D.stage.shots[i].t0); }); on(".s3-asend", () => { s.to = here(); D.free = null; done(); D.go(D.stage.shots[i].t1 - 0.01); }); if (typeof sc3ChecksWire === "function") sc3ChecksWire(D, root);
  on(".s3-backcam", () => { D.free = null; D.redraw(); D.draw(); });
  on(".s3-three", () => { D.scene.shots = sc3ThreeShots(D.stage, D.scene.cast[0]?.id); pickShot(0); done(); D.go(0); });
  $$(".s3-frame", root).forEach((b) => { b.onclick = () => { D.frameWho = $(".s3-framewho", root).value; const c = sc3Frame(D.stage, D.frameWho, b.dataset.frame, D.t); if (c) D.look(c); }; });
  on(".s3-framewho", (el) => { D.frameWho = el.value; }, "onchange"); on(".s3-view", (el) => { if (el.value) D.look(st3CamOf(wdCamera(D.stage.S.w, el.value, 1))); }, "onchange");
  if (!s) return;
  on(".s3-shotsecs", (el) => { s.secs = st3Num(el.value, 0.3, ST3_MAX.secs, 3); D.changed("shots"); D.strip(); }, "onchange"); on(".s3-noend", () => { delete s.to; done(); }); on(".s3-push", () => { s.to = sc3Nearer(s.from, 0.8); done(); });
  for (const [sel, key] of [[".s3-cut", "cut"], [".s3-look2", "look"], [".s3-blur", "blur"], [".s3-shake", "shake"], [".s3-rays", "rays"], [".s3-shade", "shade"], [".s3-round", "round"], [".s3-lean", "lean"]]) on(sel, (el) => { const got = st3ShotOf({ ...s, [key]: el.value }, [...D.scene.cast, ...(D.scene.props || [])])?.[key]; if (got) s[key] = got; else delete s[key]; D.free = null; D.changed("shots"); if (key === "cut") D.go(D.stage.shots[i].t0 + 0.2); }, "onchange");
  on(".s3-lookall", () => { shots.forEach((x) => { if (s.look) x.look = s.look; else delete x.look; }); D.changed("shots"); toast("Every shot has these colours now."); });
  on(".s3-ease", (el) => { s.ease = el.value; D.changed("shots"); }, "onchange"); on(".s3-word", (el) => { const w = el.value.trim(); if (w) { s.word = w; delete s.beat; } else delete s.word; D.changed("shots"); D.redraw(); }, "onchange"); sc3BeatWire(root, s, () => { D.changed("shots"); D.redraw(); });
  on(".s3-flight", (el) => { if (el.value) { s.from ||= here(); s.flight = el.value; delete s.follow; } else { delete s.flight; s.from ||= here(); } done(); }, "onchange");
  on(".s3-follow", (el) => { const [who, how] = el.value.split(" "); if (who) s.follow = { who, how, at: D.stage.whereIs(who, D.stage.shots[i].t0) }; else delete s.follow; done(); }, "onchange");
  $$(".s3-num3", root).forEach((el) => { el.onchange = () => { const c = s[el.dataset.w], v = Number(el.value); if (!Number.isFinite(v)) return; if (el.dataset.k === "fov") c.fov = Math.max(12, Math.min(100, v)); else c[el.dataset.k][+el.dataset.n] = v; D.free = null; D.changed("shots"); D.go(D.stage.shots[i][el.dataset.w === "to" ? "t1" : "t0"] - (el.dataset.w === "to" ? 0.01 : 0)); }; });
  const swap = (j) => { [shots[i], shots[j]] = [shots[j], shots[i]]; pickShot(j); done(); D.go(D.stage.shots[j].t0); };
  on(".s3-earlier", () => swap(i - 1)); on(".s3-later", () => swap(i + 1)); on(".s3-copyshot", () => { shots.splice(i + 1, 0, JSON.parse(JSON.stringify(s))); pickShot(i + 1); done(); });
  on(".s3-delshot", () => { shots.splice(i, 1); pickShot(Math.max(0, i - 1)); done(); D.go(D.stage.shots[D.shot]?.t0 || 0); });
}
SC3_TABS.push({ id: "camera", icon: "clip", label: "Camera", at: 3, html: sc3CameraHtml, wire: sc3CameraWire });

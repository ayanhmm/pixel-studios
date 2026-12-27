// Page checks: the 3D preview boxes and a template's own preview (2026-12-26, owner: "we only have 2 degrees of rotation while actually we should have 3",
// "in 3d words editor, the preview box is faulty", "the Blocky town · 3D scene, this template seems faulty").
export default async function (check) {
  // where a stage has drawn something: [left, top, right, bottom] in parts of its box (0 to 1), or null
  const inkOf = (stage) => { const c = stage.canvas, d = document.createElement("canvas"), W = d.width = 200, H = d.height = 140, g = d.getContext("2d"); g.drawImage(c, 0, 0, W, H); const px = g.getImageData(0, 0, W, H).data;
    let l = W, t = H, r = -1, b = -1; for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) if (px[(y * W + x) * 4 + 3] > 60) { l = Math.min(l, x); r = Math.max(r, x); t = Math.min(t, y); b = Math.max(b, y); }
    return r < 0 ? null : [l / W, t / H, (r + 1) / W, (b + 1) / H]; };
  const wide = async () => w3Build("title", heldValues((await ADDONS["3d-words"].fonts()).at(-1).params, { text: "HELLO" }));
  const boxed = async (run) => { const d = document.createElement("div"), v = document.createElement("div"); d.style.cssText = "position:fixed;left:0;top:0;width:453px;opacity:0;pointer-events:none"; v.style.cssText = "position:relative;width:453px;height:320px"; d.append(v); document.body.append(d);
    let stage = null; try { return await run(v, d, async (o) => { stage?.dispose(); return stage = await PS3D.stage(v, { buffer: await wide(), still: true, ...o }); }); } finally { stage?.dispose(); d.remove(); } };

  await check("a 3D preview box: something wide and low is in the middle, big, and whole from every side, leaned over too", async () => {
    if (!ADDONS["3d-words"]) return true;
    return boxed(async (v, d, put) => { const stage = await put({ fill: true }), bad = [];
      for (const [yaw, lift, roll] of [[0, 0, 0], [-25, 8, 0], [60, 30, 0], [0, 0, 90], [0, 0, 45], [140, -60, -150]]) { stage.set({ yaw, lift, roll, zoom: 1 }); stage.seek(0); const i = inkOf(stage);
        if (!i || i[0] < 0.005 || i[1] < 0.005 || i[2] > 0.995 || i[3] > 0.995 || Math.abs(i[0] + i[2] - 1) > 0.12 || Math.abs(i[1] + i[3] - 1) > 0.12) bad.push([yaw, lift, roll, i]); }
      stage.set({ yaw: 0, lift: 0, roll: 0 }); stage.seek(0); const f = inkOf(stage); if (f[2] - f[0] < 0.75) bad.push(["small", f]);
      return !bad.length || JSON.stringify(bad); });
  });
  await check("a 3D preview turns three ways: Horizontal, Vertical and Lean, by slider and by dragging, and a double-click sets all back", async () => {
    if (!ADDONS["3d-player"]) return true;
    const d = document.createElement("div"), v = document.createElement("div"), view = {}; v.style.cssText = "width:200px;height:200px"; d.append(v); document.body.append(d); v.setPointerCapture = () => {};
    try { let drawn = 0; PS3D.orbit(v, view, () => drawn++); const s = [...d.querySelectorAll(".ps3d-angles input")], names = s.map((i) => i.dataset.k).join(), left = new Set(s.map((i) => Math.round(i.getBoundingClientRect().left)));
      s[2].value = 40; s[2].dispatchEvent(new Event("input", { bubbles: true })); const slid = view.roll, at = (type, x, more) => v.dispatchEvent(new PointerEvent(type, { bubbles: true, clientX: x, clientY: 50, ...more }));
      at("pointerdown", 50, { altKey: true }); at("pointermove", 100, { altKey: true }); at("pointerup", 100); const dragged = view.roll, yaw = view.yaw; v.dispatchEvent(new MouseEvent("dblclick", { bubbles: true }));
      return (names === "yaw,lift,roll" && left.size === 1 && slid === 40 && dragged === 70 && yaw === 0 && view.roll === 0 && s[2].value === "0" && drawn === 3) || JSON.stringify({ names, left: [...left], slid, dragged, yaw, view, drawn }); } finally { d.remove(); }
  });
  await check("a saved angle can lean, is framed whole, and one saved before leaning existed looks as it did", async () => {
    if (!ADDONS["3d-words"]) return true;
    return boxed(async (v, d, put) => { const flat = await put({ view: { turn: 30, tilt: 10, spin: 0 } }), was = flat.info.aspect, old = flat.poster(200), zero = await put({ view: { turn: 30, tilt: 10, roll: 0, spin: 0 } }), same = zero.poster(200) === old && zero.info.aspect === was, up = (await put({ view: { turn: 0, tilt: 0, roll: 90, spin: 0 } })).info.aspect;
      return (same && was > 1 && up < 1) || JSON.stringify({ same, was, up }); });
  });
  await check("a 3D picture on a layer turns about three axes: its two turns reach the player, and nothing is added when they aren't set", async () => {
    if (!ADDONS["3d-player"]) return true;
    const optsOf = (look) => { const d = document.createElement("div"); d.innerHTML = `<img${ADDONS["3d-player"].scene("a/b.glb", { mv: {}, tags: [], said: [], start: 0, delay: 0, enter: 0, x: 50, i: 0, thing: true, look }).attrs}>`; return JSON.parse(d.firstChild.dataset.ps3dOpts); };
    const set = optsOf({ turn: 50, tilt: -20, rotate: 5 }), none = optsOf({ rotate: 5 }), old = optsOf(undefined);
    return (set.yaw === 50 && set.lift === -20 && !("yaw" in none) && !("lift" in none) && JSON.stringify(none) === JSON.stringify(old) && lyRange("things.0", "tilt").join() === "-90,90") || JSON.stringify({ set, none, old });
  });
  await check("a thing tipped in a land or a 3D scene stands on the ground by its lowest point, about its middle", async () => {
    if (!ADDONS["3d-player"]) return true;
    const { THREE } = await PS3D.lib(await PS3D.fetchSrcs()), box = new THREE.Mesh(new THREE.BoxGeometry(2, 4, 1)), root = new THREE.Group(); box.position.y = 2; root.add(box);
    const flat = wdTipped(THREE, root, 90, 0), over = wdTipped(THREE, root, 0, 90), near = (a, b) => Math.abs(a - b) < 0.001, m = wdModelOf({ image: "x", turn: -0.5, tilt: 200 }), plain = wdModelOf({ image: "x", turn: 3 });
    return (near(flat.tall, 1) && near(flat.y, 0.5) && near(flat.z, -2) && near(over.tall, 2) && near(over.y, 1) && m.turn === 3.5 && m.tilt === 90 && plain.turn === 3 && !("tilt" in plain)) || JSON.stringify({ flat, over, m, plain });
  });
  await check("a 3D scene is in the Video library (tab 3D scenes, its length and shots, Edit and Details), not in the Image library", async () => {
    const id = "img-selftestscene2", made = $("#main").innerHTML, was = prefs.vidTab, cam = { pos: [20, 12, 34], look: [20, 8, 16], fov: 50 };
    S.images.push({ id, name: "Selftest market talk", url: "a/b.png", kind: "picture", tags: ["place"], scene3d: { seconds: 9, world: {}, cast: [], shots: [{ secs: 4, from: cam }, { secs: 5, from: cam }] } });
    try {
      const inImages = libraryImages().some((x) => x.id === id), x = libraryVideos().find((v) => v.id === id), tab = MTAB.videos.fixed[0];
      SEARCH.vid = "Selftest market talk"; prefs.vidTab = ""; $("#main").innerHTML = videoLibrary(); wireVideoLibrary(); const card = $(`[data-vid="${id}"]`), text = card?.textContent || "";
      return (!inImages && x.duration === 9 && inMTab("videos", tab, x) && !inMTab("videos", tab, { id: "vid-x" }) && /2 shots/.test(text) && /3D scene/.test(text) && !!$(".im-edit", card) && !!$(".vid-details", card) && !$(".vid-play", card)) || JSON.stringify([inImages, x?.duration, text]);
    } finally { S.images = S.images.filter((v) => v.id !== id); SEARCH.vid = ""; prefs.vidTab = was; $("#main").innerHTML = made; }
  });
  await check("a template's preview shows its own picture and words; a 3D scene plays in it; without one, or once it's gone, the sample", async () => {
    const a = tplSample({ slots: { layout: "full-picture" } }), id = "img-selftestscene", scene = { seconds: 9 }; S.images.push({ id, name: "x", url: "a/b.png", scene3d: scene });
    try { const b = tplSample({ slots: { layout: "full-picture" }, preview: { place: id, text: "Hi" } }), gone = tplSample({ slots: {}, preview: { place: "img-gone" } }), t = { preview: { place: id } };
      return (a.place === SAMPLE.place && a.text === SAMPLE.text && !a.stage3d && b.place === "/a/b.png" && b.text === "Hi" && b.narration === SAMPLE.narration && (b.stage3d === scene || !addOn("3d-player")) && gone.place === SAMPLE.place && tplSampleSecs(t) === 9 && tplSampleSecs({}) === PREVIEW_SECS) || JSON.stringify([a, b, gone]); }
    finally { S.images = S.images.filter((x) => x.id !== id); }
  });
}

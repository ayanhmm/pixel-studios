// Auto-pilot: builds and 3D saves the model asked for, done by an open page.
  // ---------------------------------------------------------------- builds the model asked for (run by an open page)
  // build_video can't run on the server alone: scenes are made by the page (voices, generated cards), as ▶ Make all does.
  // While this tab has shown Auto-pilot, it takes waiting builds one at a time and reports back to the chat.
  function startRunner() {
    if (startRunner.on) return;
    startRunner.on = true;
    const tick = async () => {
      try {
        if (!AP.jobBusy && window.pixelStudios?.makeAllScenes && document.body.dataset.makeAll !== "running") {
          window.pixelStudios.autopilotRunner = true;   // (2026-12-09) the studio sees a page takes jobs, so it needn't open a hidden one
          const { jobs = [] } = await api("GET", "/jobs?runner=1");
          const j = jobs[0];
          if (j) await runJob(j);
        }
      } catch { /* the studio is busy or stopped: try again later */ }
      setTimeout(tick, 5000);
    };
    setTimeout(tick, 1500);
  }
  /** The add-on that makes it, or a sentence saying it isn't here. */
  const maker = (id, name) => { if (!ADDONS[id]) throw new Error(`The ${name} add-on isn't installed. Contact the app administrator to get it.`); return ADDONS[id]; };
  async function makePropJob(j) {
    const player = maker("3d-player", "3D player"), s = j.spec || {};
    const engine = (player.propEngines || []).find((e) => e.id === (s.engine || "builtin"));
    if (!engine) throw new Error("That prop maker add-on isn't installed. Contact the app administrator to get it.");
    const base = { x: 0, y: 0.5, z: 0, w: 0.4, h: 0.4, d: 0.4, rx: 0, ry: 0, rz: 0, color: "#b8862f", finish: "matte", hole: false, part: "", pivot: "" };
    const recipe = s.shapes ? engine.fromShapes(s.shapes.map((x) => ({ ...base, ...x })), j.title) : (await engine.recipes()).find((r) => r.id === s.recipe);
    if (!recipe) throw new Error("No such recipe.");
    // how it was made is kept in its file, so ✎ Edit opens the maker again
    const bare = await engine.build(recipe, s.values || {}), glb = player.keepMade ? player.keepMade(bare, s.shapes ? { engine: engine.id, shapes: s.shapes.map((x) => ({ ...base, ...x })) } : { engine: engine.id, recipe: recipe.id, values: s.values || {} }) : bare;
    const im = await player.import(new File([glb], `${j.title.replace(/[^\w -]+/g, "") || "prop"}.glb`), j.title);
    if (!im) throw new Error("The model couldn't be read.");
    const have = im.tags || [], look = await pressOn(im.id, s.pictures);
    await call("POST", `images/${im.id}`, { description: j.description, source: "Auto-pilot", ...(j.aliases ? { aliases: j.aliases } : {}), tags: [...new Set([...(engine.tag ? [engine.tag] : []), ...(j.tags || []), ...have])].slice(0, 12) });
    if (s.save_recipe) await engine.save({ ...recipe, name: j.title });
    return { made: [im.id], failed: [], image: im.id, ...look };
  }
  /** A smooth 3D world, or a blocky prop (a recipe and its values), world (its choices, and a camera flight through it as a video if asked) or character (a body, its colours and the pictures on it) made with the
   *  makers' own code, then described and tagged as Auto-pilot's. A world keeps its recipe in its description (so it opens as a 3D place), so it is described by the maker itself. */
  async function makeArtJob(j) {
    const s = j.spec || {}, world = j.kind === "blockyworld" || j.kind === "world3d", chr = j.kind === "blockychar";
    const bw = j.kind === "world3d" ? maker("basic-world", "World maker") : chr ? maker("blocky-characters", "Blocky character maker") : maker("blocky-world", "Blocky world maker");
    const { flight, ...land } = s, [first0, ...rest0] = j.tags || [];
    if (world && land.models) {   // a model named by its name: found in the library (one that isn't there is said, not left out)
      land.models = land.models.map((m) => { const im = (S.images || []).find((x) => x.model && !x.hidden && (x.id === m.image || String(x.name).toLowerCase() === String(m.image).toLowerCase())); if (!im) throw new Error(`There is no 3D model “${m.image}” in Catalog → Images (it needs a model file).`); return { ...m, image: im.id, name: im.name }; });
    }
    if (world && land.pictures) land.pictures = land.pictures.map(pictureOf);
    const im = j.kind === "blockyprop" ? await bw.makeProp(s.recipe, s.values || {}, j.title)
      : chr ? await bw.make({ ...s, name: j.title }, { tags: j.tags || [] })
      : await bw.makeWorld({ ...land, name: j.title }, { description: j.description, source: "Auto-pilot", ...(j.aliases ? { aliases: j.aliases } : {}), tags: rest0.slice(0, 4), ...(flight ? { flight: { flight: flight.move, seconds: flight.seconds, shape: land.shape || "vertical" } } : {}) });
    if (!im?.id) throw new Error("It couldn't be saved.");
    const look = j.kind === "blockyprop" ? await pressOn(im.id, s.pictures) : {};
    // its kind (thing, place) first, then the maker's own tags: Blocky art's list is found by them, so they mustn't be cut off at 12
    const tags = [...new Set([first0, ...(im.tags || []), ...rest0])].filter(Boolean).slice(0, 12);
    await call("POST", `images/${im.id}`, { ...(world ? {} : { description: j.description, source: "Auto-pilot", ...(j.aliases ? { aliases: j.aliases } : {}) }), tags });
    return { made: [im.id, ...(im.flight?.id ? [im.flight.id] : [])], failed: [], image: im.id, ...look, ...(im.flight?.id ? { video: im.flight.id } : {}) };
  }
  async function makeMovementJob(j) {
    const player = ADDONS["3d-player"], s = j.spec || {};
    if (!player?.retargetClip) throw new Error("The movement maker add-on isn't installed. Contact the app administrator to get it.");
    const m = ((await call("GET", "state")).images || []).find((x) => x.id === s.model);
    if (!m?.model) throw new Error("That 3D character isn't there any more.");
    const own = !s.file && player.stepKinds?.[s.kind];
    const save = async (steps, once, from) => {
      const d = await call("POST", "movements", { name: j.title, description: `3D: ${from}. Edit its steps like any movement.`, tags: ["3d", "3d movement", "made"], type: "3d", steps, when: "always", ...(once ? { once: true } : {}) });
      const id = d?.id || d?.movement?.id || "";
      return { made: [id], failed: [], movement: id };
    };
    if (own) {   // (2026-12-11) a kind that writes its own keys (raise a hand, wave, sit…): nothing to fit
      const made = player.makeSteps(s.kind, s.values || {}, player.parts(m));
      return save(made.steps, !made.loops, `made with the movement maker (${own.label})`);
    }
    let buf, once = s.once, from;
    if (s.file) {
      const r = await fetch("/user-data/" + s.file.split("/").map(encodeURIComponent).join("/"));
      if (!r.ok) throw new Error("The clip file couldn't be read.");
      buf = await r.arrayBuffer(); from = "imported from a clip file";
    } else {
      const kind = player.clipKinds?.[s.kind], values = {};
      if (!kind) throw new Error("The movement maker doesn't make that kind of movement.");
      for (const p of kind.params) values[p.key] = p.def;
      if (kind.length) values.length = kind.length.def;
      buf = await player.makeClip(s.kind, { ...values, ...(s.values || {}) }); once = kind.once; from = `made with the movement maker (${kind.label}, BoneDry)`;
    }
    const host = document.createElement("div");
    host.style.cssText = "position:fixed;left:-9999px;top:0;width:320px;height:320px";
    document.body.append(host);
    let stage = null;
    try {
      stage = await player.stage(host, { buffer: `/user-data/${m.model}`, view: m.model_meta?.view });
      const res = await player.retargetClip(buf, stage, { once });
      return await save(res.steps, !res.loops, `${from}, fitted on a 3D character`);
    } finally { stage?.dispose(); host.remove(); }
  }
  /** (2026-12-09) A 3D character the model built, saved as the builder saves one (its poster needs WebGL), with the description, tags and other names the model gave. */
  async function saveCharacterJob(j) {
    const player = maker("3d-player", "3D player");
    const r = await (await fetch("/api/3d-characters/build", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ spec: j.spec }) })).json();
    if (r.error) throw new Error(r.error);
    const bytes = await fetch(`/user-data/${r.file}`).then((x) => x.arrayBuffer());
    const im = await player.import(new File([bytes], `${j.title}.glb`), j.title, j.image ? { id: j.image, rename: true } : {});
    if (!im) throw new Error("The model couldn't be read.");
    await call("POST", "3d-characters/spec", { id: im.id, spec: { ...j.spec, name: j.title } });
    // (2026-12-09) the description, tags and aliases the model gave, kept with what the import set; the source is Auto-pilot
    if (j.description || (j.tags || []).length) {
      const have = (await call("GET", `images/${im.id}`).catch(() => null))?.tags || im.tags || [];
      await call("POST", `images/${im.id}`, { description: j.description, source: "Auto-pilot", ...(j.aliases ? { aliases: j.aliases } : {}), tags: [...new Set([...(j.tags || []), ...have])].slice(0, 12) });
    }
    return { made: [im.id], failed: [], image: im.id };
  }
  /** (2026-12-26) A cover from a cover template, drawn and saved as the Cover desk does it. */
  async function makeCoverJob(j) {
    const im = await maker("cover-maker", "Cover maker").makeCover({ ...j.spec, name: j.title });
    if (!im?.id) throw new Error("It couldn't be saved.");
    await call("POST", `images/${im.id}`, { description: j.description, source: "Auto-pilot", ...(j.aliases ? { aliases: j.aliases } : {}), tags: [...new Set(["thumbnail", ...(j.tags || [])])].slice(0, 12) });
    return { made: [im.id], failed: [], image: im.id };
  }
  /** (2026-12-26) A 3D scene from a plan in words, made by the 3D scene maker itself: it finds the ground and works out the cameras. */
  async function makeSceneJob(j) {
    let looked = [];
    const im = await maker("3d-scenes", "3D scene maker").make(j.spec, j.title, { tags: j.tags || [], about: j.description }, (list) => { looked = list; });
    if (!im?.id) throw new Error("It couldn't be saved.");
    await call("POST", `images/${im.id}`, { source: "Auto-pilot", ...(j.aliases ? { aliases: j.aliases } : {}) });
    return { made: [im.id], failed: [], image: im.id, ...(looked.length ? { look: looked.slice(0, 12).map((x) => String(x).slice(0, 200)) } : {}) };
  }
  /** A picture named by its id or its name, found in the library (one that isn't there is said, not left out). */
  const pictureOf = (p) => { if (p.words) return p; const im = (S.images || []).find((x) => x.url && !x.model && !x.hidden && (x.id === p.image || String(x.name).toLowerCase() === String(p.image).toLowerCase())); if (!im) throw new Error(`There is no picture “${p.image}” in Catalog → Images.`); return { ...p, image: im.id }; };
  /** (2026-12-26) Pictures pressed onto a saved 3D thing, by the 3D player's own code. */
  async function pressOn(id, pictures) {
    if (!pictures) return {};
    if (!(S.images || []).some((x) => x.id === id)) await refresh();   // (just made)
    const got = await maker("3d-player", "3D player").putPictures(id, pictures.map(pictureOf));
    return got.missed.length ? { look: got.missed.map((i) => `Picture ${i + 1} has nothing under it there: move it, or pick another side.`) } : {};
  }
  const picturesJob = async (j) => ({ made: [j.image], failed: [], image: j.image, ...await pressOn(j.image, j.spec.pictures || []) });
  /** (2026-12-26) Cards of a studio pack, brought in by the Studio packs page's own import; agent instructions switched off. */
  const importPackJob = (j) => maker("studio-packs", "Studio packs").importPack(j.spec.pack, j.spec.picks, { instructionsOn: false });
  /** What a page can be asked to do besides building a video: a job's kind (server/tools/PageJobKind.java lists the same ones) → who does it. Each answers {made, failed, image?, video?, movement?}. */
  const JOBS = { character3d: saveCharacterJob, prop3d: makePropJob, pictures3d: picturesJob, movement3d: makeMovementJob, world3d: makeArtJob, scene3d: makeSceneJob, blockyprop: makeArtJob, blockyworld: makeArtJob, blockychar: makeArtJob, cover: makeCoverJob, pack: importPackJob };
  async function runJob(j) {
    const path = `/chats/${encodeURIComponent(j.chat)}/jobs/${encodeURIComponent(j.id)}`;
    try { await api("POST", path, { state: "taken" }); } catch { return; }   // another page took it
    AP.jobBusy = j.id;
    toast(`Auto-pilot: making “${j.title}”…`);
    let report = null, ok = false;
    const tell = async () => {
      try { await api("POST", path, { state: ok ? "done" : "failed", report }); } catch { /* reported next time the chat is read */ }
      AP.jobBusy = "";
      if (onPage() && AP.cid === j.chat) pollChat();
    };
    if (JOBS[j.kind]) {
      try { report = await JOBS[j.kind](j); ok = true; } catch (e) { report = { made: [], failed: [String(e.message || e)] }; }
      return tell();
    }
    try { report = await window.pixelStudios.makeAllScenes(j.video, { build: true }); ok = !!report && !(report.failed || []).length; }
    catch (e) { report = { failed: [String(e.message || e)] }; }
    if (!report) report = { failed: ["Another make-all was running in this tab"] };
    // (2026-12-14) the ⚠ Warnings about this video as the page sees them (text cut off or too small, captions over faces,
    // overlaps), with the compiled video's own checks: Auto-pilot's review_video reads them from here
    if (report.built && typeof reelWarnings === "function") try {
      const r = await call("GET", `reels/${j.video}`);   // (2026-12-18) the full video, fresh after the build: S.reels only holds each video's outline (no scene details), which made every scene read "no template"
      report.warnings = (await reelWarnings(r, { force: true })).slice(0, 40).map((w) => ({ scene: w.scene, kind: w.kind, text: String(w.text).slice(0, 300) }));
    } catch { /* the review reads the server's own checks without them */ }
    return tell();
  }

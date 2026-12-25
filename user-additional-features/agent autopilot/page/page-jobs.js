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
  async function makePropJob(j) {
    const player = ADDONS["3d-player"], s = j.spec || {};
    if (!player) throw new Error("The 3D player add-on isn't installed. Contact the app administrator to get it.");
    const engine = (player.propEngines || []).find((e) => e.id === (s.engine || "builtin"));
    if (!engine) throw new Error("That prop maker add-on isn't installed. Contact the app administrator to get it.");
    const base = { x: 0, y: 0.5, z: 0, w: 0.4, h: 0.4, d: 0.4, rx: 0, ry: 0, rz: 0, color: "#b8862f", finish: "matte", hole: false, part: "", pivot: "" };
    const recipe = s.shapes ? engine.fromShapes(s.shapes.map((x) => ({ ...base, ...x })), j.title) : (await engine.recipes()).find((r) => r.id === s.recipe);
    if (!recipe) throw new Error("No such recipe.");
    const glb = await engine.build(recipe, s.values || {});
    const im = await player.import(new File([glb], `${j.title.replace(/[^\w -]+/g, "") || "prop"}.glb`), j.title);
    if (!im) throw new Error("The model couldn't be read.");
    const have = im.tags || [];
    await call("POST", `images/${im.id}`, { description: j.description, source: "Auto-pilot", ...(j.aliases ? { aliases: j.aliases } : {}), tags: [...new Set([...(j.tags || []), ...have])].slice(0, 12) });
    if (s.save_recipe) await engine.save({ ...recipe, name: j.title });
    return { made: [im.id], failed: [], image: im.id };
  }
  /** A blocky prop (a recipe and its values) or world (its choices) made with the Blocky world maker's own code, then described and tagged as Auto-pilot's. */
  async function makeBlockyJob(j) {
    const bw = ADDONS["blocky-world"], s = j.spec || {};
    if (!bw) throw new Error("The Blocky world maker add-on isn't installed. Contact the app administrator to get it.");
    const im = j.kind === "blockyprop" ? await bw.makeProp(s.recipe, s.values || {}, j.title) : await bw.makeWorld({ ...s, name: j.title });
    if (!im?.id) throw new Error("It couldn't be saved.");
    // its kind (thing, place) first, then the maker's own tags: Blocky art's list is found by them, so they mustn't be cut off at 12
    const [first, ...rest] = j.tags || [], tags = [...new Set([first, ...(im.tags || []), ...rest])].filter(Boolean).slice(0, 12);
    await call("POST", `images/${im.id}`, { description: j.description, source: "Auto-pilot", ...(j.aliases ? { aliases: j.aliases } : {}), tags });
    return { made: [im.id], failed: [], image: im.id };
  }
  async function makeMovementJob(j) {
    const player = ADDONS["3d-player"], s = j.spec || {};
    if (!player?.retargetClip) throw new Error("The movement maker add-on isn't installed. Contact the app administrator to get it.");
    const m = ((await call("GET", "state")).images || []).find((x) => x.id === s.model);
    if (!m?.model) throw new Error("That 3D character isn't there any more.");
    const own = !s.file && player.stepKinds?.[s.kind];
    const save = async (steps, once, from) => {
      const d = await call("POST", "movements", { name: j.title, description: `3D: ${from}. Edit its steps like any movement.`, tags: ["3d", "made"], type: "3d", steps, when: "always", ...(once ? { once: true } : {}) });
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
  async function runJob(j) {
    const path = `/chats/${encodeURIComponent(j.chat)}/jobs/${encodeURIComponent(j.id)}`;
    try { await api("POST", path, { state: "taken" }); } catch { return; }   // another page took it
    AP.jobBusy = j.id;
    toast(`Auto-pilot: making “${j.title}”…`);
    let report = null, ok = false;
    if (j.kind === "character3d") {   // (2026-12-09) a 3D character the model built: saved as the builder saves one (the poster needs WebGL)
      try {
        const player = ADDONS["3d-player"];
        if (!player) throw new Error("The 3D player add-on isn't installed. Contact the app administrator to get it.");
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
        report = { made: [im.id], failed: [], image: im.id }; ok = true;
      } catch (e) { report = { made: [], failed: [String(e.message || e)] }; }
      try { await api("POST", path, { state: ok ? "done" : "failed", report }); } catch { /* reported next time */ }
      AP.jobBusy = "";
      if (onPage() && AP.cid === j.chat) pollChat();
      return;
    }
    if (j.kind === "blockyprop" || j.kind === "blockyworld") {   // (2026-12-25) a blocky prop or world: drawn by the Blocky world maker's own code
      try { report = await makeBlockyJob(j); ok = true; }
      catch (e) { report = { made: [], failed: [String(e.message || e)] }; }
      try { await api("POST", path, { state: ok ? "done" : "failed", report }); } catch { /* reported next time */ }
      AP.jobBusy = "";
      if (onPage() && AP.cid === j.chat) pollChat();
      return;
    }
    if (j.kind === "prop3d" || j.kind === "movement3d") {   // (2026-12-10) a 3D prop or movement: made with the 3D player's own engines
      try { report = await (j.kind === "prop3d" ? makePropJob(j) : makeMovementJob(j)); ok = true; }
      catch (e) { report = { made: [], failed: [String(e.message || e)] }; }
      try { await api("POST", path, { state: ok ? "done" : "failed", report }); } catch { /* reported next time */ }
      AP.jobBusy = "";
      if (onPage() && AP.cid === j.chat) pollChat();
      return;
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
    try { await api("POST", path, { state: ok ? "done" : "failed", report }); } catch { /* reported next time the chat is read */ }
    AP.jobBusy = "";
    if (onPage() && AP.cid === j.chat) pollChat();
  }

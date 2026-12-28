// 3D worlds: 🌍 Build a world (2026-12-25, for blocky worlds; 2026-12-26 for every kind of world: the kits of world-looks.js). Pick the land, the
// water, the main building, the time of day, the weather, the camera, the shape and size, and what is scattered about, see it, and save it as a
// picture (tagged background, place, the kind of world) to use behind a scene. The side menu (2026-12-26, owner): Land, Scenery, Sky and camera, 3D things,
// Camera flight and Walk around, where the world on screen opens as a real 3D place; its name, tags and description are the Details section at the
// bottom. The recipe is kept on this Mac (the kit's prefsKey), so "Build another like this" starts from it. Names start with wd.

const WD_LEVELS = ["None", "A few", "Some", "Lots"];
const wdDefault = (kit) => ({ name: wdKit(kit).title, seed: 1 + Math.floor(Math.random() * 99999), biome: "meadow", water: "river", centre: "house", time: "noon", weather: "clear", view: "front", shape: "vertical", size: 40, trees: 0.5, hills: 0.5, path: true, clouds: true, scatter: { flowers: 1, bushes: 1 }, ...(wdKit(kit).defaults || {}), kit: wdKit(kit).id });
/** A saved recipe made whole: what it doesn't say is the usual, and one from before the wider maker (river: true, house: true…) is read in the new words. */
function wdModern(spec) {
  const s = { ...wdDefault(spec), ...spec }, K = wdKit(spec);
  s.kit = K.id;
  if (spec?.river === false && !spec.water) s.water = "none";
  if (spec?.house === false && !spec.centre) s.centre = "none";
  delete s.river; delete s.house;
  s.scatter = { ...s.scatter };
  s.models = (Array.isArray(s.models) ? s.models : []).slice(0, 8).map((m) => ({ ...m }));   // (its own list: the builder changes it)
  if (Array.isArray(spec?.pictures) && spec.pictures.length) s.pictures = spec.pictures.slice(0, 12).map((p) => ({ ...p })); else delete s.pictures;
  if (spec?.seed == null) s.seed = 1 + Math.floor(Math.random() * 99999);
  return s;
}

/** The tags a world's picture always has (2026-12-27): 3D (and the kit's own family, "blocky 3d"), a background and a place, the kind of world, its land, time and weather. */
const wdTags = (st) => { const K = wdKit(st); return [...new Set(["3d", ...(K.tags || []), "background", "place", K.tag, K.biomes[st.biome].name.toLowerCase(), WD_TIMES[st.time].name.toLowerCase(), ...(st.weather !== "clear" ? [WD_WEATHER[st.weather].toLowerCase()] : [])])]; };
/** Draw a world full size and save it as a picture in the library (tags background, place, the kind of world…); the upload's answer, with the recipe kept for "Build another like this"
 *  (on this Mac, and in the picture's description so any copy opens in 3D: world-3d.js). extra: {description, tags, aliases, source}, flight: {flight, seconds, shape, walk}
 *  (also record a camera flight through it as a video: the answer then has .flight). */
async function wdSaveWorld(spec, extra = {}) {
  const st = wdModern(spec), K = wdKit(st), name = String(st.name || K.title).trim().slice(0, 80) || K.title, [, w, h] = WD_SHAPES[st.shape], cv = await wdRender(st, w, h), blob = await canvasPng(cv);
  const tags = [...new Set([...wdTags(st), ...(extra.tags || [])])].slice(0, 12).join(",");
  const got = await saveImage(name, blob, tags.split(","));
  if (got?.id) {
    (prefs[K.prefsKey] ||= {})[got.id] = { ...st, name }; savePrefs();
    got.tags = tags.split(",");
    await call("POST", `images/${got.id}`, { description: wdDescribe({ ...st, name }, extra.description), ...(extra.source ? { source: extra.source } : {}), ...(extra.aliases ? { aliases: extra.aliases } : {}) }).catch(() => {});   // (the recipe goes in the description: world-3d.js)
    if (extra.flight) got.flight = await wdSaveFlight(st, { name: `${name} flight`, ...extra.flight }, { tags: extra.tags, description: extra.description, aliases: extra.aliases, source: extra.source }, extra.onProgress);
  }
  return got;
}

const WD_TABS = [["land", "land", "Land"], ["scenery", "tree", "Scenery"], ["sky", "sun", "Sky and camera"], ["things", "cube", "3D things"], ["pictures", "photo", "Pictures and text"], ["flight", "clip", "Camera flight"], ["walk", "movement", "Walk around"]];
/** The builder's window. opts: {kit (which kind of world), spec (a recipe to start from), tab}. */
async function wdBuilder(opts = {}) {
  const st = wdModern({ ...(opts.spec || {}), kit: opts.spec?.kit || opts.kit }), K = wdKit(st);
  const T = { biome: K.biomes, water: K.waters, centre: K.centres, time: WD_TIMES, weather: WD_WEATHER, view: WD_VIEWS, shape: WD_SHAPES, size: K.sizes, ...(K.lights ? { light: WD_LIGHTS } : {}), wind: WD_WIND, waves: WD_WAVES, ...(K.grounds ? { ground: K.grounds } : {}), ...(K.plants ? { plants: K.plants } : {}), ...(K.waterLooks ? { water_look: K.waterLooks, underwater: K.underwater } : {}) };   // (wind, waves, ground: 2026-12-27; left out of the recipe until they are picked)
  const at = (key) => String(st[key] ?? Object.keys(T[key])[0]);
  // the Surface (world-surface.js, 2026-12-27): left out of the recipe while it is None, not worn and not dirty
  const surfaceRows = () => wdSurfaceParams(S.images).map(({ group, ...p }) => p), sf = heldValues(surfaceRows(), st.surface || {});
  if (K.lights) st.light = WD_LIGHTS[st.light] ? st.light : "flat";
  let live = true, timer = 0, pane = opts.tab || "land";
  const fl = { on: false, kind: "path", secs: 6 };   // (a camera flight to record too: not part of the land's recipe)
  const root = () => windowWith(".wd-sided");
  const note = (t) => { const n = $(".wd-note", root()); if (n && n.textContent !== t) n.textContent = t; };
  const show = oneAtATime(async () => {
    note("Building the land…");
    try {
      const [, w, h] = WD_SHAPES[st.shape], k = 480 / Math.max(w, h), cv = await wdRender(st, Math.round(w * k), Math.round(h * k));
      if (live) { poListMissed($(".wd-pics", root()), cv.missed); const img = $(".wd-prev", root()); img.src = cv.toDataURL(); img.style.aspectRatio = `${w} / ${h}`; note("Drawn small here; saved full size."); }
    } catch (e) { note("The land couldn't be drawn: " + String(e.message || e).slice(0, 200)); }
  }, () => live);
  // the flight playing in the picture's place (world-3d.js, wdFlightPreview): it stops when the land changes or another tab opens
  let flight = null, turn = 0;
  const stopFlight = () => { turn++; flight?.stop(); flight = null; const r = root(), b = $(".wd-fplay", r); $(".wd-fhost", r)?.replaceChildren(); $(".wd-left", r)?.classList.remove("flying"); if (b) b.textContent = "Preview the flight"; };
  const playFlight = async () => {
    stopFlight();
    const mine = turn, r = root(); $(".wd-left", r).classList.add("flying"); $(".wd-fplay", r).textContent = "Stop the preview";
    try {
      const got = await wdFlightPreview($(".wd-fhost", r), st, () => ({ flight: fl.kind, seconds: fl.secs }), (what, u) => { if (mine === turn) note(what === "building" ? "Building the land in 3D…" : `${WD_FLIGHTS[fl.kind]}: ${Math.floor(u * fl.secs)} of ${fl.secs} s`); });
      if (mine !== turn || !live) got.stop(); else flight = got;
    } catch (e) { if (mine === turn) { stopFlight(); note("The flight couldn't be played: " + String(e.message || e).slice(0, 200)); } }
  };
  const endFlight = () => { if ($(".wd-left", root())?.classList.contains("flying")) { stopFlight(); note("Drawn small here; saved full size."); } };
  const changed = () => { detailsOwn(root(), wdTags(st)); endFlight(); clearTimeout(timer); timer = setTimeout(show, 260); };
  const scattered = () => Object.entries(st.scatter).filter(([, v]) => v).map(([k]) => K.scatter[k]?.[0]).filter(Boolean).join(", ") || "nothing";
  const cards = (key) => `<div class="wd-cards">${Object.entries(T[key]).map(([k, v]) => `<button type="button" class="wd-card ${at(key) === k ? "on" : ""}" aria-pressed="${at(key) === k}" data-k="${key}" data-v="${k}"><b>${esc(wdLabel(v))}</b></button>`).join("")}</div>`;
  const section = (title, key) => `<div class="wd-grp"><div class="wd-lab">${title} <b class="wd-now" data-for="${key}">${esc(wdLabel(T[key][at(key)] ?? ""))}</b></div>${cards(key)}</div>`;
  const paneOf = (id, html) => `<div class="wd-pane" data-bp="${id}" ${pane === id ? "" : "hidden"}>${html}</div>`;
  const body = () => paneOf("land", section("Land", "biome") + section("Water", "water") + section("Main building", "centre") + section("Size of the land", "size"))
    + paneOf("scenery", `<div class="wd-grp"><div class="wd-lab">Scattered about <b class="wd-now" data-for="scatter">${esc(scattered())}</b></div>
      <div class="wd-scatter">${Object.entries(K.scatter).map(([k, d]) => `<label>${esc(d[0])}<select class="wd-sc" data-k="${k}">${WD_LEVELS.map((l, i) => `<option value="${i}" ${(st.scatter[k] || 0) === i ? "selected" : ""}>${l}</option>`).join("")}</select></label>`).join("")}</div></div>
      <div class="wd-grp"><div class="wd-lab">Trees and hills</div><div class="wd-sliders"><label>Trees <input type="range" class="wd-r" data-k="trees" min="0" max="100" value="${Math.round(st.trees * 100)}"></label><label>Hills <input type="range" class="wd-r" data-k="hills" min="0" max="100" value="${Math.round(st.hills * 100)}"></label></div>
        <div class="row" style="gap:14px;flex-wrap:wrap;margin-top:6px">${[["path", "Path to the building"], ["clouds", "Clouds"]].map(([k, n]) => `<label class="check" style="margin:0"><input type="checkbox" role="switch" class="wd-c" data-k="${k}" ${st[k] ? "checked" : ""}> ${n}</label>`).join("")}</div></div>
      <details class="wd-grp wd-moving" ${st.wind && st.wind !== "none" || st.waves && st.waves !== "still" || st.ground && st.ground !== "smooth" ? "open" : ""}><summary class="wd-lab">Wind, waves and ground</summary>
        <div class="muted" style="font-size:var(--size-small)">Wind and waves move in the camera flight, when you walk around and in 3D scenes; the picture here stands still.</div>
        ${section("Wind", "wind") + section("Waves", "waves") + (K.grounds ? section("Ground", "ground") : "")}</details>
      ${K.plants || K.waterLooks ? `<details class="wd-grp wd-nature" ${st.plants && st.plants !== "simple" || st.water_look && st.water_look !== "plain" || st.underwater && st.underwater !== "none" ? "open" : ""}><summary class="wd-lab">Plants and water</summary>
        <div class="muted" style="font-size:var(--size-small)">Trees that branch, a meadow of grass and flowers, water you can see through and light moving under it. Clear water draws the land twice, so it renders more slowly.</div>
        ${(K.plants ? section("Plants", "plants") : "") + (K.waterLooks ? section("How the water looks", "water_look") + section("Under the water", "underwater") : "")}</details>` : ""}
      ${K.surface ? `<details class="wd-grp wd-surface" ${st.surface ? "open" : ""}><summary class="wd-lab">Surface</summary>
        <div class="muted" style="font-size:var(--size-small)">What the ground and the buildings are made of, and how worn and dirty they are, and whether light seems to come through them. Plants and water stay as they are.</div>
        <div class="wd-sf">${settingRows(surfaceRows(), sf)}</div></details>` : ""}`)
    + paneOf("sky", section("Time of day", "time") + section("Weather", "weather") + (K.lights ? section("Light", "light") : "") + section("Camera", "view") + section("Shape of the picture", "shape"))
    + paneOf("things", `<div class="wd-grp"><div class="wd-lab">Your own 3D things</div>
      <div class="muted" style="font-size:var(--size-small)">They stand in the land: in the picture, in the camera flight and when you walk around.</div><div class="wd-models">${wdModelsHtml(st)}</div></div>`)
    + paneOf("pictures", `<div class="wd-pics"></div>`)
    + paneOf("flight", `<div class="wd-grp"><div class="wd-lab">A camera flight <b class="wd-now wd-fnow">${esc(WD_FLIGHTS[fl.kind])}</b></div>
      <div class="muted" style="font-size:var(--size-small)">The camera moves through your land: a video to use behind a scene. Pick a way, press Preview, and it plays on the left in the picture's shape.</div>
      <div class="wd-flights">${Object.entries(WD_FLIGHTS).map(([k, v]) => `<button type="button" class="wd-flight ${fl.kind === k ? "on" : ""}" aria-pressed="${fl.kind === k}" data-f="${k}">${wdFlightPic(k)}<span><b>${esc(v)}</b><small class="muted">${WD_FLIGHT_SAYS[k]}</small></span></button>`).join("")}</div>
      <div class="wd-flen"><span>Length</span>${rangeBox("wd-fsecs", 3, 20, fl.secs, { unit: " s", label: "Length in seconds" })}</div>
      <div class="row" style="gap:12px;flex-wrap:wrap;align-items:center;margin-top:12px"><button type="button" class="wd-fplay">Preview the flight</button>
        <label class="check" style="margin:0"><input type="checkbox" role="switch" class="wd-fon" ${fl.on ? "checked" : ""}> Record it too when I save ${help("Saving then also makes the flight as a video, in the library's Videos (it takes about as long as the flight). Use it as a scene's background in its BG tab.")}</label></div></div>`);
  modal(`<h2>${K.icon} Build ${esc(K.noun)}</h2><div class="muted" style="font-size:var(--size-small);margin-bottom:6px">${esc(K.intro)}</div>
    <div class="mk-sided wd-sided">${tabBar(WD_TABS.map(([k, ic, l]) => [k, sideTab(ic, l)]), pane, { attr: "bwt", cls: "mk-side", label: `Building ${K.noun}`, navAttrs: 'data-head="World"' })}
    <div class="wd-build ${pane === "walk" ? "walking" : ""}"><div class="wd-left"><div class="wd-fhost"></div><img class="wd-prev" alt="The world as it is now" style="width:100%;border-radius:12px;background:var(--panel2);min-height:120px;aspect-ratio:9/16"><div class="muted wd-note" role="status" style="font-size:var(--size-small);margin-top:6px"></div>
        <div class="row" style="margin-top:8px;gap:8px"><button type="button" class="ghost small wd-seed">🎲 Another land</button><button type="button" class="ghost small wd-surprise">✨ Surprise me</button></div></div>
      <div class="wd-right"><div class="wd-body">${body()}</div>
        <div class="wd-pane wd-walkpane" data-bp="walk" ${pane === "walk" ? "" : "hidden"}><div class="muted" style="font-size:var(--size-small)">The land as it is now (saved or not) as a real 3D place: look around, preview and record a camera flight. It loads when you press Preview.</div>
          <div class="row" style="margin-top:8px"><button type="button" class="wd-walkpv">▶ Preview</button></div><div class="wd-walkhost"></div></div></div></div></div>
    ${detailsBoard({ name: st.name, namePlaceholder: K.title, tags: "", own: wdTags(st), about: "",
      buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button value="save" data-save class="wd-save" data-tip="Draws it full size and keeps it in the library's Images, to use behind a scene">Save to library</button>` })}`,
  async () => {
    const d = detailsOf(root()), name = (d.name || K.title).slice(0, 80); st.name = name;
    $(".wd-save", root()).disabled = true; endFlight(); note("Drawing it full size…");
    const got = await wdSaveWorld(st, { tags: d.tags, description: d.about, ...(fl.on ? { flight: { flight: fl.kind, seconds: fl.secs, shape: st.shape }, onProgress: (u) => note(`Recording the flight… ${Math.round(u * 100)}%`) } : {}) }).catch((e) => { showError("The picture couldn't be saved: " + String(e.message || e).slice(0, 160)); return null; });
    if (!got) { $(".wd-save", root())?.removeAttribute("disabled"); return false; }
    toast(`“${name}” saved to the library's Images${got.flight ? " (and its flight to its Videos)" : ""}`);
    return true;
  }, { cls: "wide xwide", nodirty: true, onClose: () => { live = false; stopWalk(); stopFlight(); refresh(true); } });
  root().dataset.nodirty = "";
  wireTagEditors(root());
  // Walk around: the world is only made in 3D when its Preview button is pressed (owner, 2026-12-26), and lives outside the choices, so changing them never stops it
  const host = $(".wd-walkhost", root()), stopWalk = () => host.querySelector(".wd3-stop")?.click(), pv = $(".wd-walkpv", root());
  pv.onclick = () => { stopWalk(); st.name = detailsOf(root()).name || st.name; pv.textContent = "↻ Preview again"; wdWalk({ spec: st, host, onStop: () => { pv.textContent = "▶ Preview"; } }); };
  $$("[data-bwt]", root()).forEach((b) => b.onclick = () => {
    pane = b.dataset.bwt; if (pane !== "flight") endFlight(); $$("[data-bwt]", root()).forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-selected", String(x === b)); });
    $$("[data-bp]", root()).forEach((x) => { x.hidden = x.dataset.bp !== pane; }); $(".wd-build", root()).classList.toggle("walking", pane === "walk");
  });
  const wire = () => {
    const r = $(".wd-body", root()), now = (k) => { const e = $(`.wd-now[data-for="${k}"]`, r); if (e) e.textContent = wdLabel(T[k][st[k]] ?? ""); };
    $$(".wd-card", r).forEach((b) => b.onclick = () => { const k = b.dataset.k; st[k] = k === "size" ? +b.dataset.v : b.dataset.v; $$(`.wd-card[data-k="${k}"]`, r).forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-pressed", String(x === b)); }); now(k); changed(); });
    $$(".wd-r", r).forEach((i) => i.oninput = () => { st[i.dataset.k] = +i.value / 100; changed(); });
    $$(".wd-c", r).forEach((i) => i.onchange = () => { st[i.dataset.k] = i.checked; changed(); });
    $$(".wd-sc", r).forEach((s) => s.onchange = () => { st.scatter[s.dataset.k] = +s.value; $(`.wd-now[data-for="scatter"]`, r).textContent = scattered(); changed(); });
    wdModelsWire($(".wd-models", r), st, () => { changed(); });
    const sfBox = $(".wd-sf", r); if (sfBox) wireSettingRows(sfBox, sf, () => { const s = wdSurfaceOf(sf); if (s) st.surface = s; else delete st.surface; changed(); });
    wdPicturesPart($(".wd-pics", r), st, $(".wd-prev", root()), changed);
    $(".wd-fon", r).onchange = (e) => { fl.on = e.target.checked; };
    $$(".wd-flight", r).forEach((b) => b.onclick = () => { fl.kind = b.dataset.f; $(".wd-fnow", r).textContent = WD_FLIGHTS[fl.kind]; $$(".wd-flight", r).forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-pressed", String(x === b)); }); });
    $(".wd-fsecs", r).oninput = (e) => { fl.secs = Math.max(3, Math.min(20, +e.target.value || 6)); };
    $(".wd-fplay", r).onclick = () => { if ($(".wd-left", root()).classList.contains("flying")) endFlight(); else playFlight(); };
  };
  $(".wd-seed", root()).onclick = () => { st.seed = 1 + Math.floor(Math.random() * 99999); changed(); };
  $(".wd-surprise", root()).onclick = () => {
    const q = Math.random; st.seed = 1 + Math.floor(q() * 99999); for (const k of ["biome", "water", "centre", "time"]) st[k] = wdPick(Object.keys(T[k]), q);
    st.weather = wdPick(["clear", "clear", "cloudy", "rain", "snow", "fog"], q); st.scatter = {}; for (let i = 0; i < 4; i++) st.scatter[wdPick(Object.keys(K.scatter).filter((k) => k !== "boats" || st.water !== "none"), q)] = 1 + Math.floor(q() * 3);
    $(".wd-body", root()).innerHTML = body(); wire(); changed();
  };
  wire(); show();
}

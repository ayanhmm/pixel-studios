// Blocky world: 🌍 Build a blocky world (2026-12-25; wider the same day, owner: "a lot of things can be made"). Pick the land (12), the water,
// the main building or village (14), the time of day (6), the weather (5), the camera (8), the shape and size, what is scattered about (16 kinds,
// none to lots), see it, and save it as a picture (tagged background, place, blocky world) to use behind a scene. The recipe is kept on this
// Mac (prefs.bwWorlds), so "Build another like this" starts from it. Names start with bw.

const BW_SIZES = { 32: "Small", 40: "Medium", 56: "Large" };
const BW_LEVELS = ["None", "A few", "Some", "Lots"];
const bwDefault = () => ({ name: "Blocky world", seed: 1 + Math.floor(Math.random() * 99999), biome: "meadow", water: "river", centre: "house", time: "noon", weather: "clear", view: "front", shape: "vertical", size: 40, trees: 0.5, hills: 0.5, path: true, clouds: true, scatter: { flowers: 1, bushes: 1 } });
/** A saved recipe from before the wider maker (river: true, house: true…) read in the new words. */
function bwModern(spec) {
  const s = { ...bwDefault(), ...spec };
  if (spec?.river === false && !spec.water) s.water = "none";
  if (spec?.house === false && !spec.centre) s.centre = "none";
  delete s.river; delete s.house;
  s.models = (Array.isArray(s.models) ? s.models : []).slice(0, 8).map((m) => ({ ...m }));   // (its own list: the builder changes it)
  if (spec?.seed == null) s.seed = 1 + Math.floor(Math.random() * 99999);
  return s;
}
const bwLabel = (v) => (Array.isArray(v) ? v[0] : typeof v === "object" ? v.name : v);
const bwPick = (list, r) => list[Math.floor(r() * list.length)];

/** Draw a world full size and save it as a picture in Catalog → Images (tags background, place, blocky world…); the upload's answer, with the recipe kept for "Build another like this"
 *  (on this Mac, and in the picture's description so any copy opens in 3D: world-3d.js). extra: {description, tags, aliases, source} (Auto-pilot's), flight: {flight, seconds, shape, walk}
 *  (also record a camera flight through it as a video: the answer then has .flight). */
async function bwSaveWorld(spec, extra = {}) {
  const st = bwModern(spec), name = String(st.name || "Blocky world").trim().slice(0, 80) || "Blocky world", [, w, h] = BW_SHAPES[st.shape], cv = await bwRender(st, w, h), blob = await bwBlob(cv);
  const tags = ["background", "place", "blocky world", BW_BIOMES[st.biome].name.toLowerCase(), BW_TIMES[st.time].name.toLowerCase(), ...(st.weather !== "clear" ? [BW_WEATHER[st.weather].toLowerCase()] : []), ...(extra.tags || [])].join(",");
  const got = await upload(`images/upload?name=${encodeURIComponent(name)}&tags=${encodeURIComponent(tags)}`, blob, `${name}.png`);
  if (got?.id) {
    (prefs.bwWorlds ||= {})[got.id] = { ...st, name }; savePrefs();
    got.tags = tags.split(",");
    await call("POST", `images/${got.id}`, { description: bwDescribe({ ...st, name }, extra.description), ...(extra.source ? { source: extra.source } : {}), ...(extra.aliases ? { aliases: extra.aliases } : {}) }).catch(() => {});   // (the recipe goes in the description: world-3d.js)
    if (extra.flight) got.flight = await bwSaveFlight(st, { name: `${name} flight`, ...extra.flight }, { tags: extra.tags, description: extra.description, aliases: extra.aliases }, extra.onProgress);
  }
  return got;
}

async function bwBuilder(opts = {}) {
  const st = bwModern(opts.spec || {});
  let busy = false, again = false, live = true, timer = 0;
  const fl = opts.fl || { on: false, kind: "path", secs: 6 };   // (a camera flight to record too: not part of the land's recipe)
  const root = () => $("#modal-body");
  const note = (t) => { const n = $(".bw-note", root()); if (n) n.textContent = t; };
  const show = async () => {
    if (busy) { again = true; return; }
    busy = true; again = false; note("Building the land…");
    try {
      const [, w, h] = BW_SHAPES[st.shape], k = 480 / Math.max(w, h), cv = await bwRender(st, Math.round(w * k), Math.round(h * k));
      if (live) { const img = $(".bw-prev", root()); img.src = cv.toDataURL(); img.style.aspectRatio = `${w} / ${h}`; note("Drawn small here; saved full size."); }
    } catch (e) { note("The land couldn't be drawn: " + String(e.message || e).slice(0, 200)); }
    finally { busy = false; if (again && live) show(); }
  };
  const changed = () => { clearTimeout(timer); timer = setTimeout(show, 260); };
  const cards = (key, table) => `<div class="bw-cards">${Object.entries(table).map(([k, v]) => `<button type="button" class="bw-card ${String(st[key]) === k ? "on" : ""}" data-k="${key}" data-v="${k}"><b>${esc(bwLabel(v))}</b></button>`).join("")}</div>`;
  const section = (title, key, table) => `<div class="bw-grp"><div class="bw-lab">${title} <b class="bw-now" data-for="${key}">${esc(bwLabel(table[st[key]] ?? ""))}</b></div>${cards(key, table)}</div>`;
  const scatter = () => `<div class="bw-grp"><div class="bw-lab">Scattered about <b class="bw-now" data-for="scatter">${esc(Object.entries(st.scatter).filter(([, v]) => v).map(([k]) => BW_SCATTER[k]?.[0]).filter(Boolean).join(", ") || "nothing")}</b></div>
    <div class="bw-scatter">${Object.entries(BW_SCATTER).map(([k, d]) => `<label>${esc(d[0])}<select class="bw-sc" data-k="${k}">${BW_LEVELS.map((l, i) => `<option value="${i}" ${(st.scatter[k] || 0) === i ? "selected" : ""}>${l}</option>`).join("")}</select></label>`).join("")}</div></div>`;
  let pane = "land";
  const body = () => `${tabBar([["land", "Land"], ["scenery", "Scenery"], ["sky", "Sky and camera"], ["things", "3D things and flight"]], pane, { attr: "bwt", cls: "imp-tabs dc-tabs", label: "Building a blocky world" })}
    <div class="bw-pane" data-bp="land" ${pane === "land" ? "" : "hidden"}>${section("Land", "biome", BW_BIOMES)}${section("Water", "water", BW_WATERS)}${section("Main building", "centre", Object.fromEntries(Object.entries(BW_CENTRES).map(([k, v]) => [k, v[0]])))}${section("Size of the land", "size", BW_SIZES)}</div>
    <div class="bw-pane" data-bp="scenery" ${pane === "scenery" ? "" : "hidden"}>${scatter()}
      <div class="bw-grp"><div class="bw-lab">Trees and hills</div><div class="bw-sliders"><label>Trees <input type="range" class="bw-r" data-k="trees" min="0" max="100" value="${Math.round(st.trees * 100)}"></label><label>Hills <input type="range" class="bw-r" data-k="hills" min="0" max="100" value="${Math.round(st.hills * 100)}"></label></div>
        <div class="row" style="gap:14px;flex-wrap:wrap;margin-top:6px">${[["path", "Path to the building"], ["clouds", "Clouds"]].map(([k, n]) => `<label class="check" style="margin:0"><input type="checkbox" class="bw-c" data-k="${k}" ${st[k] ? "checked" : ""}> ${n}</label>`).join("")}</div></div></div>
    <div class="bw-pane" data-bp="sky" ${pane === "sky" ? "" : "hidden"}>${section("Time of day", "time", BW_TIMES)}${section("Weather", "weather", BW_WEATHER)}${section("Camera", "view", BW_VIEWS)}${section("Shape of the picture", "shape", BW_SHAPES)}</div>
    <div class="bw-pane" data-bp="things" ${pane === "things" ? "" : "hidden"}><div class="bw-grp"><div class="bw-lab">Your own 3D things <b class="bw-now bw-mnow">${st.models.length ? st.models.length : "none"}</b></div><div class="bw-models">${bwModelsHtml(st)}</div></div>
      <div class="bw-grp"><div class="bw-lab">A camera flight <b class="bw-now bw-fnow">${fl.on ? esc(BW_FLIGHTS[fl.kind]) : "none"}</b></div>
        <div class="muted" style="font-size:12px">Besides the picture, record the camera moving through the land as a video for a scene's background (Catalog → Videos). Saving then takes about as long as the flight. Your own 3D things stand in the land and in the flight.</div>
        <div class="row" style="gap:10px;flex-wrap:wrap;margin-top:6px"><label class="check" style="margin:0"><input type="checkbox" class="bw-fon" ${fl.on ? "checked" : ""}> Also record a flight</label>
          <label style="margin:0">Flight <select class="bw-fkind">${Object.entries(BW_FLIGHTS).map(([k, v]) => `<option value="${k}" ${fl.kind === k ? "selected" : ""}>${esc(v)}</option>`).join("")}</select></label>
          <label style="margin:0">Seconds <input type="number" class="bw-fsecs" min="3" max="20" value="${fl.secs}" style="width:64px"></label></div></div></div>
    <div class="row" style="margin-top:12px;gap:8px"><button type="button" class="ghost small bw-seed">🎲 Another land</button><button type="button" class="ghost small bw-surprise">✨ Surprise me</button></div>`;
  modal(`<h2>🌍 Build a blocky world</h2><div class="muted" style="font-size:12px;margin-bottom:6px">Our own blocks, painted by the studio. A picture to use behind a scene: stand your blocky characters in front of it.</div>
    <div class="row" style="gap:18px;align-items:flex-start;flex-wrap:wrap"><div class="bw-left"><img class="bw-prev" alt="" style="width:100%;border-radius:12px;background:var(--panel2);min-height:120px;aspect-ratio:9/16"><div class="muted bw-note" style="font-size:12px;margin-top:6px"></div></div>
      <div class="bw-right"><label>Name <input class="bw-name" maxlength="80" value="${esc(st.name)}"></label><div class="bw-body">${body()}</div></div></div>
    <div class="row" style="margin-top:12px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button value="save" data-save class="bw-save">Save to Catalog → Images</button></div>`,
  async () => {
    const name = ($(".bw-name", root()).value || "Blocky world").trim().slice(0, 80); st.name = name;
    $(".bw-save", root()).disabled = true; note("Drawing it full size…");
    const got = await bwSaveWorld(st, fl.on ? { flight: { flight: fl.kind, seconds: fl.secs, shape: st.shape }, onProgress: (u) => note(`Recording the flight… ${Math.round(u * 100)}%`) } : {}).catch((e) => { showError("The picture couldn't be saved: " + String(e.message || e).slice(0, 160)); return null; });
    if (!got) { $(".bw-save", root())?.removeAttribute("disabled"); return false; }
    toast(`“${name}” saved to Catalog → Images${got.flight ? " (and its flight to Catalog → Videos)" : ""}`);
    return true;
  }, { cls: "wide xwide", nodirty: true, onClose: () => { live = false; walk.close(); refresh(true); } });
  root().dataset.nodirty = "";
  const walk = bwWalkSection(() => { st.name = ($(".bw-name", root())?.value || st.name).trim().slice(0, 80); return st; });
  const wire = () => {
    const r = root(), now = (k) => { const e = $(`.bw-now[data-for="${k}"]`, r); if (!e) return; const t = { biome: BW_BIOMES, water: BW_WATERS, centre: Object.fromEntries(Object.entries(BW_CENTRES).map(([a, v]) => [a, v[0]])), time: BW_TIMES, weather: BW_WEATHER, view: BW_VIEWS, shape: BW_SHAPES, size: BW_SIZES }[k]; e.textContent = bwLabel(t[st[k]] ?? ""); };
    $$("[data-bwt]", r).forEach((b) => b.onclick = () => { pane = b.dataset.bwt; $$("[data-bwt]", r).forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-selected", String(x === b)); }); $$("[data-bp]", r).forEach((x) => { x.hidden = x.dataset.bp !== pane; }); });
    $$(".bw-card", r).forEach((b) => b.onclick = () => { const k = b.dataset.k; st[k] = k === "size" ? +b.dataset.v : b.dataset.v; $$(`.bw-card[data-k="${k}"]`, r).forEach((x) => x.classList.toggle("on", x === b)); now(k); changed(); });
    $$(".bw-r", r).forEach((i) => i.oninput = () => { st[i.dataset.k] = +i.value / 100; changed(); });
    $$(".bw-c", r).forEach((i) => i.onchange = () => { st[i.dataset.k] = i.checked; changed(); });
    $$(".bw-sc", r).forEach((s) => s.onchange = () => { st.scatter[s.dataset.k] = +s.value; $(`.bw-now[data-for="scatter"]`, r).textContent = Object.entries(st.scatter).filter(([, v]) => v).map(([k]) => BW_SCATTER[k][0]).join(", ") || "nothing"; changed(); });
    const mbox = $(".bw-models", r); if (mbox) bwModelsWire(mbox, st, () => { $(".bw-mnow", r).textContent = st.models.length || "none"; changed(); });
    $(".bw-fon", r).onchange = (e) => { fl.on = e.target.checked; $(".bw-fnow", r).textContent = fl.on ? BW_FLIGHTS[fl.kind] : "none"; };
    $(".bw-fkind", r).onchange = (e) => { fl.kind = e.target.value; $(".bw-fnow", r).textContent = fl.on ? BW_FLIGHTS[fl.kind] : "none"; };
    $(".bw-fsecs", r).onchange = (e) => { fl.secs = Math.max(3, Math.min(20, +e.target.value || 6)); e.target.value = fl.secs; };
    $(".bw-seed", r).onclick = () => { st.seed = 1 + Math.floor(Math.random() * 99999); changed(); };
    $(".bw-surprise", r).onclick = () => {
      const q = Math.random; st.seed = 1 + Math.floor(q() * 99999); st.biome = bwPick(Object.keys(BW_BIOMES), q); st.water = bwPick(Object.keys(BW_WATERS), q); st.centre = bwPick(Object.keys(BW_CENTRES), q);
      st.time = bwPick(Object.keys(BW_TIMES), q); st.weather = bwPick(["clear", "clear", "cloudy", "rain", "snow", "fog"], q); st.scatter = {}; for (let i = 0; i < 4; i++) st.scatter[bwPick(Object.keys(BW_SCATTER).filter((k) => k !== "boats" || st.water !== "none"), q)] = 1 + Math.floor(q() * 3);
      $(".bw-body", r).innerHTML = body(); wire(); changed();
    };
  };
  wire(); show();
}

// (2026-12-26, owner) "Walk around this world in 3D" is its own section below the builder, always there; the world is only drawn (and
// the 3D scene made) when its Preview button is pressed. In a Workshop page the builder is a section of the page and this is the next one;
// as a pop-up it is the last part of the pop-up.
function bwWalkSection(getSpec) {
  const dlg = $("#modal"), inline = dlg.classList.contains("ws-inline");
  const sec = document.createElement("section");
  sec.className = "bw-walksec" + (inline ? " card" : "");
  sec.innerHTML = `<h3 class="bw-walkh">🧊 Walk around this world in 3D</h3>
    <div class="muted" style="font-size:12px">The land as it is now (saved or not) as a real 3D place: look around, stand your 3D things in it, preview and record a camera flight. It loads when you press Preview.</div>
    <div class="row" style="margin-top:8px"><button type="button" class="bw-walkpv">▶ Preview</button></div><div class="bw-walkhost"></div>`;
  inline ? dlg.after(sec) : $("#modal-body").append(sec);
  const host = $(".bw-walkhost", sec), btn = $(".bw-walkpv", sec);
  btn.onclick = () => { host.innerHTML = ""; btn.textContent = "↻ Preview again"; bwWalk({ spec: getSpec(), host, onStop: () => { btn.textContent = "▶ Preview"; } }); };
  return { close: () => { host.querySelector(".bw3-stop")?.click(); sec.remove(); } };
}

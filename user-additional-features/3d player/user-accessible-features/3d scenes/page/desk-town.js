// 3D scenes: the desk's Town tab (2026-12-26): where the scene happens, the time of day, the weather, the light and the picture's shape. Names start with sc3.
const sc3Same = (a, b) => ["kit", "seed", "biome", "centre", "size", "water"].every((k) => a[k] === b[k]);
function sc3TownHtml(D) {
  const w = D.scene.world, mine = (S.images || []).filter((x) => Object.values(WD_KITS).some((K) => wdWalkable(x, K))).sort((a, b) => (b.created || "").localeCompare(a.created || ""));
  const ready = sc3Towns().map(([id, name, recipe]) => { const on = sc3Same(w, sc3World(recipe)); return `<button type="button" class="s3-town" data-town="${id}" aria-pressed="${on}"><span class="s3-townpic" data-draw="${id}"></span><span>${esc(name)}</span></button>`; }).join("");
  const saved = mine.map((x) => `<button type="button" class="s3-town" data-world="${esc(x.id)}" data-text="${esc([x.name, ...(x.tags || [])].join(" "))}" aria-pressed="${D.worldId === x.id}"><img src="/${esc(x.url)}" alt="" loading="lazy"><span>${esc(x.name)}</span></button>`).join("");
  return `<div class="s3-sec"><div class="s3-lab">Ready towns</div><div class="s3-towns">${ready}</div></div>
    <div class="s3-sec"><div class="s3-lab">Your worlds</div>${mine.length ? `${mine.length > 6 ? `<input type="search" class="s3-find" placeholder="Search your worlds…" aria-label="Search your worlds">` : ""}<div class="s3-towns s3-mine">${saved}</div>` : `<div class="muted s3-say">None yet. Build one in Blocky art or Basic art, under Worlds, and it can be used here.</div>`}</div>
    <div class="s3-sec"><div class="s3-lab">Look</div><div class="s3-fields">
      ${sc3Pick("s3-time", "Time", Object.entries(WD_TIMES).map(([k, v]) => [k, v.name]), w.time)}${sc3Pick("s3-weather", "Weather", Object.entries(WD_WEATHER), w.weather)}
      ${w.kit === "blocky-world" ? sc3Pick("s3-light", "Light", Object.entries(ST3_LIGHTS), D.scene.light) : ""}${sc3Pick("s3-shape", "Shape", Object.entries(WD_SHAPES).map(([k, v]) => [k, v[0]]), w.shape)}</div></div>`;
}
const SC3_TOWN_PICS = {};   // a ready town's picture, drawn once while the page is open
async function sc3DrawTowns(root) {
  for (const [id, , recipe] of sc3Towns()) {
    if (!root.isConnected) return;
    const at = () => $(`[data-draw="${id}"]`, root); if (!at()) continue;
    try { SC3_TOWN_PICS[id] ||= (await wdRender({ ...sc3World(recipe), light: "soft", view: "high" }, 240, 180)).toDataURL("image/jpeg", 0.85); if (at()) at().innerHTML = `<img src="${SC3_TOWN_PICS[id]}" alt="">`; } catch { /* its name says it */ }
    await new Promise((r) => setTimeout(r, 30));
  }
}
function sc3TownWire(D, root) {
  const use = (recipe, id = "") => { const { time, weather, shape } = D.scene.world; D.scene.world = wdModern({ ...recipe, shape, ...(id ? {} : { time, weather }) }); D.worldId = id; D.scene.shots = D.scene.shots.length && sc3ClearShots(D) ? [] : D.scene.shots; D.changed("land"); D.redraw(); };
  $$("[data-town]", root).forEach((b) => { b.onclick = () => use(sc3Town(b.dataset.town)); });
  $$("[data-world]", root).forEach((b) => { b.onclick = async () => { const r = await wdRecipeOf(mediaOf("images", b.dataset.world)); if (r) use(r, b.dataset.world); }; });
  const find = $(".s3-find", root); if (find) find.oninput = () => filterShown(find.value, $$(".s3-mine .s3-town", root));
  for (const k of ["time", "weather", "shape"]) $(`.s3-${k}`, root).onchange = (e) => { D.scene.world[k] = e.target.value; D.changed("land"); };
  const light = $(".s3-light", root); if (light) light.onchange = () => { D.scene.light = light.value; D.changed("land"); };
  sc3DrawTowns(root);
}
/** Shots are places in a land, so in another land they may look at nothing: the person says whether to start them again. */
const sc3ClearShots = (D) => confirm(`Your ${D.scene.shots.length === 1 ? "shot was" : `${D.scene.shots.length} shots were`} set in the other town. Clear ${D.scene.shots.length === 1 ? "it" : "them"} and start the camera again here? (Cancel keeps ${D.scene.shots.length === 1 ? "it" : "them"}.)`);
SC3_TABS.push({ id: "town", icon: "land", label: "Town", at: 0, html: sc3TownHtml, wire: sc3TownWire });

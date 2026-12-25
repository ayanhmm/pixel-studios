// Blocky world: the builders and the Workshop page (2026-12-25). 🌍 Build a blocky world: pick the land, the time of day and the camera
// angle, see it, and save it as a picture (tagged background, place, blocky world) to use behind a scene. 🧱 Make blocky props: tick
// trees, a house, a chest… and add them as 3D things (tagged blocky prop) that the 3D player shows like any 3D model. The recipe of a
// world is kept on this Mac (prefs.bwWorlds), so "Build another like this" starts from it. Registers ADDONS["blocky-world"]. Names start with bw.

const BW_PROP_VIEW = { turn: 32, tilt: 12, spin: 0 };   // a prop is seen from a corner above, so its depth shows (its View angle changes that)
const BW_BIOMES = { meadow: "Meadow", forest: "Forest", desert: "Desert", snow: "Snow" };
const bwDefault = () => ({ name: "Blocky world", seed: 1 + Math.floor(Math.random() * 99999), biome: "meadow", time: "noon", view: "front", shape: "vertical", trees: 0.5, hills: 0.5, river: true, house: true, path: true, clouds: true });

async function bwBuilder(opts = {}) {
  const st = { ...bwDefault(), ...(opts.spec || {}) }, view = {};
  let busy = false, again = false, live = true, timer = 0;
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
  const changed = () => { clearTimeout(timer); timer = setTimeout(show, 220); };
  const cards = (key, table) => `<div class="bw-cards">${Object.entries(table).map(([k, v]) => `<button type="button" class="bw-card ${st[key] === k ? "on" : ""}" data-k="${key}" data-v="${k}"><b>${esc(Array.isArray(v) ? v[0] : v.name || v)}</b></button>`).join("")}</div>`;
  const body = () => `<h4>Land</h4>${cards("biome", BW_BIOMES)}<h4>Time of day</h4>${cards("time", BW_TIMES)}<h4>Camera</h4>${cards("view", BW_VIEWS)}<h4>Shape</h4>${cards("shape", BW_SHAPES)}
    <div class="bw-sliders"><label>Trees <input type="range" class="bw-r" data-k="trees" min="0" max="100" value="${Math.round(st.trees * 100)}"></label><label>Hills <input type="range" class="bw-r" data-k="hills" min="0" max="100" value="${Math.round(st.hills * 100)}"></label></div>
    <div class="row" style="gap:14px;flex-wrap:wrap;margin-top:6px">${[["river", "River"], ["house", "House"], ["path", "Path to the house"], ["clouds", "Clouds"]].map(([k, n]) => `<label class="check" style="margin:0"><input type="checkbox" class="bw-c" data-k="${k}" ${st[k] ? "checked" : ""}> ${n}</label>`).join("")}</div>
    <div class="row" style="margin-top:10px"><button type="button" class="ghost small bw-seed">🎲 Another land</button></div>`;
  modal(`<h2>🌍 Build a blocky world</h2><div class="muted" style="font-size:12px;margin-bottom:6px">Our own blocks, painted by the studio. A picture to use behind a scene: stand your blocky characters in front of it.</div>
    <div class="row" style="gap:18px;align-items:flex-start;flex-wrap:wrap"><div style="width:340px;max-width:100%"><img class="bw-prev" alt="" style="width:100%;border-radius:12px;background:var(--panel2);min-height:120px;aspect-ratio:9/16"><div class="muted bw-note" style="font-size:12px;margin-top:6px"></div></div>
      <div style="flex:1;min-width:320px;max-height:64vh;overflow:auto;padding-right:6px"><label>Name <input class="bw-name" maxlength="80" value="${esc(st.name)}"></label><div class="bw-body">${body()}</div></div></div>
    <div class="row" style="margin-top:12px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button value="save" data-save class="bw-save">Save to Catalog → Images</button></div>`,
  async () => {
    const name = ($(".bw-name", root()).value || "Blocky world").trim().slice(0, 80); st.name = name;
    $(".bw-save", root()).disabled = true; note("Drawing it full size…");
    const [, w, h] = BW_SHAPES[st.shape], cv = await bwRender(st, w, h), blob = await bwBlob(cv);
    const tags = ["background", "place", "blocky world", BW_BIOMES[st.biome].toLowerCase(), BW_TIMES[st.time].name.toLowerCase()].join(",");
    const got = await upload(`images/upload?name=${encodeURIComponent(name)}&tags=${encodeURIComponent(tags)}`, blob, `${name}.png`).catch((e) => { showError("The picture couldn't be saved: " + String(e.message || e).slice(0, 160)); return null; });
    if (!got) { $(".bw-save", root())?.removeAttribute("disabled"); return false; }
    if (got.id) { (prefs.bwWorlds ||= {})[got.id] = { ...st }; savePrefs(); }
    toast(`“${name}” saved to Catalog → Images`);
    return true;
  }, { cls: "wide xwide", nodirty: true, onClose: () => { live = false; refresh(true); } });
  const wire = () => {
    const r = root();
    $$(".bw-card", r).forEach((b) => b.onclick = () => { st[b.dataset.k] = b.dataset.v; $$(`.bw-card[data-k="${b.dataset.k}"]`, r).forEach((x) => x.classList.toggle("on", x === b)); changed(); });
    $$(".bw-r", r).forEach((i) => i.oninput = () => { st[i.dataset.k] = +i.value / 100; changed(); });
    $$(".bw-c", r).forEach((i) => i.onchange = () => { st[i.dataset.k] = i.checked; changed(); });
    $(".bw-seed", r).onclick = () => { st.seed = 1 + Math.floor(Math.random() * 99999); changed(); };
  };
  wire(); show();
}

/** The props dialog: every prop as a picture to tick, then added as 3D models. */
async function bwPropsBuilder() {
  const player = needAddOn("3d-player");
  if (!player) return;
  let live = true;
  const root = () => $("#modal-body");
  modal(`<h2>🧱 Make blocky props</h2><div class="muted" style="font-size:12px;margin-bottom:6px">Tick what you want: each becomes a 3D thing in Catalog → Images (3D) that you can place in a scene, next to your blocky characters.</div>
    <div class="row" style="gap:8px;margin-bottom:8px"><button type="button" class="ghost small bw-all">Tick all</button><button type="button" class="ghost small bw-none">Tick none</button></div><div class="bw-props">${BW_PROPS.map((p) => `<label class="bw-prop"><input type="checkbox" data-id="${esc(p.id)}"><canvas width="110" height="110" data-id="${esc(p.id)}"></canvas><b>${esc(p.name)}</b></label>`).join("")}</div>
    <div class="muted bw-note" style="font-size:12px;margin-top:8px"></div>
    <div class="row" style="margin-top:12px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button value="save" data-save class="bw-save">Add the ticked props</button></div>`,
  async () => {
    const ids = $$("input[data-id]:checked", root()).map((i) => i.dataset.id), note = $(".bw-note", root());
    if (!ids.length) { toast("Tick at least one prop."); return false; }
    const atlas = await bwBlob(bwAtlas()), png = await atlas.arrayBuffer();
    let n = 0;
    for (const id of ids) {
      const p = BW_PROPS.find((x) => x.id === id); note.textContent = `Adding ${p.name}…`;
      const glb = bwGlb(bwMeshProp(p.make()), png, p.name);
      const im = await player.import(new File([glb], `${p.name}.glb`, { type: "model/gltf-binary" }), p.name, { view: BW_PROP_VIEW });
      if (!im) continue;
      const tags = [...new Set([...(im.tags || []), "blocky prop", "prop"])];
      await call("POST", `images/${im.id}`, { tags: tags.join(", ") }).catch(() => showError(`“${p.name}” was added, but its “blocky prop” tag couldn't be set.`));
      n++;
    }
    toast(`${n} blocky prop${n === 1 ? "" : "s"} added to Catalog → Images (3D)`);
    return true;
  }, { cls: "wide", nodirty: true, onClose: () => { live = false; refresh(true); } });
  $(".bw-all", root()).onclick = () => $$("input[data-id]", root()).forEach((i) => { i.checked = true; });
  $(".bw-none", root()).onclick = () => $$("input[data-id]", root()).forEach((i) => { i.checked = false; });
  for (const cv of $$("canvas[data-id]", root())) {   // each prop drawn small, one after the other
    if (!live) break;
    const t = await bwThumb(BW_PROPS.find((p) => p.id === cv.dataset.id).make(), 220).catch(() => null);
    if (t && live) cv.getContext("2d").drawImage(t, 0, 0, 110, 110);
  }
}

function bwPage(main) {
  const mine = (S.images || []).filter((x) => (x.tags || []).some((t) => t === "blocky world" || t === "blocky prop"));
  const card = (m) => { const world = (m.tags || []).includes("blocky world"); return `<div class="ws-card vr-card" data-id="${esc(m.id)}"><div class="vr-pic ws-pic" data-ct="preview"><img src="/${esc(m.url)}" alt="" loading="lazy"></div>
      <b class="ws-name" data-tip="${esc(m.name)}">${esc(m.name)}</b><span class="badge">${world ? "world" : "prop"}</span>
      <div class="row ws-acts" style="gap:4px" data-ct="actions">${world ? `<button type="button" class="ghost small bw-again" data-id="${esc(m.id)}">↻ Build another like this</button>` : `<button type="button" class="ghost small bw-angle" data-id="${esc(m.id)}" data-tip="Turn it to another angle: scenes and its picture use it">🧊 View angle</button>`}</div>${ctWhen(m)}</div>`; };
  const list = workshopCards("blocky-world", mine, { card, fields: [["preview", "Picture"], ["actions", "Build another button"]], empty: "Nothing yet: 🌍 Build a blocky world, or 🧱 Make blocky props.", placeholder: "Search your blocky worlds and props…" });
  main.innerHTML = `<div class="card"><div class="row between"><h2 style="margin:0">🌍 Blocky world maker</h2><span class="row" style="gap:8px"><button type="button" class="bw-new">🌍 Build a blocky world</button><button type="button" class="bw-props-btn">🧱 Make blocky props</button></span></div>
    <div class="muted" style="font-size:12px;margin-top:6px">Our own blocks, painted by the studio. Not Mojang's textures or worlds.</div>
    <div class="muted" style="margin-top:6px">A world is a picture (a meadow, a forest, a desert or a snowy land, by day or night, from four camera angles) to use behind a scene. Props (a tree, a house, a chest, a campfire…) are 3D things you place in the scene.</div></div>
    <div class="card">${list.html}</div>`;
  list.wire();
  $(".bw-new", main).onclick = () => bwBuilder();
  $(".bw-props-btn", main).onclick = () => bwPropsBuilder();
  $$(".bw-angle", main).forEach((b) => b.onclick = () => addOn("3d-player")?.viewAngle((S.images || []).find((x) => x.id === b.dataset.id)));
  $$(".bw-again", main).forEach((b) => b.onclick = () => bwBuilder({ spec: { ...(prefs.bwWorlds?.[b.dataset.id] || {}), seed: undefined, name: ((S.images || []).find((x) => x.id === b.dataset.id)?.name || "Blocky world") + " 2" } }));
}

ADDONS["blocky-world"] = { build: bwBuilder, props: bwPropsBuilder, page: bwPage, sections: ["Build a blocky world", "Make blocky props"] };

// The pinned tabs' pictures (ui/tab-symbols.js): a stepped hill with a sun, the same with a ＋, and a blocky tree. (If that file isn't
// here, the tabs show two letters, as any tab without a picture does.)
if (typeof TAB_PICTURES !== "undefined" && typeof nameTabSymbols === "function") {
  const hill = `<circle cx="20" cy="21" r="6.500"/><path d="M10 52V42h13V32h13V22h18v30z"/>`;
  TAB_PICTURES.blockyworld = ["#4fc46a", "#2a9b8a", hill]; TAB_PICTURES.blockyworldadd = ["#4fc46a", "#2a9b8a", hill + TAB_ADD];
  TAB_PICTURES.blockyprop = ["#d6a64a", "#8e5a2a", `<rect x="17" y="12" width="30" height="24" rx="2.500"/><rect x="27" y="36" width="10" height="17"/><path d="M24 20h6M34 26h6" stroke="C" stroke-width="3"/>`];
  nameTabSymbols({ "blocky world maker": "blockyworld", "build a blocky world": "blockyworldadd", "make blocky props": "blockyprop" });
}

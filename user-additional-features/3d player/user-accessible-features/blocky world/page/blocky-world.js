// Blocky world: the Workshop page and the registration (2026-12-25). The world builder, the walk around and the flights are the 3D player's (page/worlds/, for every kind of world);
// this file gives them the blocky kit. The props are
// prop-builder.js / prop-editor.js (🧱 Make blocky props), The page lists everything blocky, characters too. Names start with bw.

const BW_SIZES = { 32: "Small", 40: "Medium", 56: "Large" };
WD_KITS["blocky-world"] = { id: "blocky-world", tag: "blocky world", noun: "a blocky world", icon: "🌍", title: "Blocky world", prefsKey: "bwWorlds",
  intro: "Our own blocks, painted by the studio. A picture to use behind a scene: stand your blocky characters in front of it.",
  biomes: BW_BIOMES, waters: BW_WATERS, centres: Object.fromEntries(Object.entries(BW_CENTRES).map(([k, v]) => [k, v[0]])), scatter: BW_SCATTER, sizes: BW_SIZES, scene: bwScene };
const bwBuild = (opts = {}) => wdBuilder({ kit: "blocky-world", ...opts });

// (2026-12-25, owner: "a single option for blocky 3d art") the page lists everything blocky: the character maker's too, whose Edit it opens
const BW_KINDS = { "blocky character": ["character", "Characters"], "blocky world": ["world", "Worlds"], "blocky prop": ["prop", "Props"] };
function bwPage(main) {
  const mine = (S.images || []).filter((x) => (x.tags || []).some((t) => BW_KINDS[t]));
  const kindOf = (m) => Object.keys(BW_KINDS).find((k) => (m.tags || []).includes(k));
  const card = (m) => { const kind = kindOf(m), world = kind === "blocky world"; return `<div class="ws-card vr-card" data-id="${esc(m.id)}"><div class="vr-pic ws-pic" data-ct="preview"><img src="/${esc(m.preview_url || m.url)}" alt="" loading="lazy"></div>
      <b class="ws-name" data-tip="${esc(m.name)}">${esc(m.name)}</b><span class="badge">${BW_KINDS[kind][0]}</span>
      <div class="row ws-acts" style="gap:4px" data-ct="actions">${world ? `<button type="button" class="ghost small bw-walk" data-id="${esc(m.id)}" data-tip="Open it as a real 3D place: walk around, stand characters in it, save views, record a camera flight as a video">🧊 Walk around it</button><button type="button" class="ghost small bw-again" data-id="${esc(m.id)}">↻ Build another like this</button>` : `${kind === "blocky character" && ADDONS["blocky-characters"] ? `<button type="button" class="ghost small bw-edit" data-id="${esc(m.id)}">✎ Edit</button>` : ""}<button type="button" class="ghost small bw-angle" data-id="${esc(m.id)}" data-tip="Turn it to another angle: scenes and its picture use it">🧊 View angle</button>`}</div>${ctWhen(m)}</div>`; };
  const list = workshopCards("blocky-world", mine, { card, fields: [["preview", "Picture"], ["actions", "Buttons (walk around, build another, view angle, edit)"]],
    filters: { all: ["All", () => true], ...Object.fromEntries(Object.entries(BW_KINDS).map(([k, [, many]]) => [k, [many, (m) => kindOf(m) === k]])) },
    empty: "Nothing yet: make a blocky character, world or prop.", placeholder: "Search your blocky art…" });
  main.innerHTML = `<div class="card"><div class="row between"><h2 style="margin:0">🌍 Blocky world maker</h2><span class="row" style="gap:8px"><button type="button" class="bw-new">🌍 Build a blocky world</button><button type="button" class="bw-props-btn">🧱 Make blocky props</button></span></div>
    <div class="muted" style="font-size:var(--size-small);margin-top:6px">Our own blocks, painted by the studio. Not Mojang's textures or worlds.</div>
    <div class="muted" style="margin-top:6px">A world is a picture (twelve lands, water, a house or a whole village or castle, six times of day, weather, eight camera angles) to use behind a scene, and a real 3D place too: 🧊 walk around it, stand your characters in it, and record a camera flight through it as a video background. Props (more than 60: trees, houses, towers, furniture, boats, a rainbow… or built block by block) are 3D things you place in the scene.</div></div>
    <div class="card">${list.html}</div>`;
  list.wire();
  $(".bw-new", main).onclick = () => bwBuild();
  $(".bw-props-btn", main).onclick = () => bwPropsBuilder();
  $$(".bw-edit", main).forEach((b) => b.onclick = () => ADDONS["blocky-characters"].build({ image: (S.images || []).find((x) => x.id === b.dataset.id) }));
  $$(".bw-angle", main).forEach((b) => b.onclick = () => addOn("3d-player")?.viewAngle((S.images || []).find((x) => x.id === b.dataset.id)));
  $$(".bw-walk", main).forEach((b) => b.onclick = () => wdWalk({ image: (S.images || []).find((x) => x.id === b.dataset.id) }));
  $$(".bw-again", main).forEach((b) => b.onclick = () => bwBuild({ spec: { ...(prefs.bwWorlds?.[b.dataset.id] || {}), seed: undefined, name: ((S.images || []).find((x) => x.id === b.dataset.id)?.name || "Blocky world") + " 2" } }));
}

// makeProp: one recipe saved as a 3D thing without the window (Studio packs' blocky sets, Auto-pilot and MCP use it); values are the recipe's own choices.
async function bwMakeProp(recipeId, values, name, tags = []) {
  const p = bwPropById(recipeId); if (!p) throw new Error(`no blocky prop recipe “${recipeId}”`);
  return bwSaveProp(bwMake(p, values), name || p.name, [p.group.toLowerCase(), ...tags]);
}
ADDONS["blocky-world"] = { build: bwBuild, props: bwPropsBuilder, makeProp: bwMakeProp, makeWorld: wdSaveWorld, walk: wdWalk, flight: wdSaveFlight, page: bwPage, sections: ["Build a blocky world", "Make blocky props"] };

// The pinned tabs' pictures (ui/tab-symbols.js): a stepped hill with a sun, the same with a ＋, and a blocky tree. (If that file isn't
// here, the tabs show two letters, as any tab without a picture does.)
if (typeof TAB_PICTURES !== "undefined" && typeof nameTabSymbols === "function") {
  const hill = `<circle cx="20" cy="21" r="6.500"/><path d="M10 52V42h13V32h13V22h18v30z"/>`;
  TAB_PICTURES.blockyworld = ["#4fc46a", "#2a9b8a", hill]; TAB_PICTURES.blockyworldadd = ["#4fc46a", "#2a9b8a", hill + TAB_ADD];
  TAB_PICTURES.blockyprop = ["#d6a64a", "#8e5a2a", `<rect x="17" y="12" width="30" height="24" rx="2.500"/><rect x="27" y="36" width="10" height="17"/><path d="M24 20h6M34 26h6" stroke="C" stroke-width="3"/>`];
  nameTabSymbols({ "blocky world": "blockyworld", "blocky props": "blockyprop", "2d world desk": "blockyworld", "world desk": "blockyworld", "blocky world maker": "blockyworld", "build a blocky world": "blockyworldadd", "make blocky props": "blockyprop", "blocky prop maker": "blockyprop" });
}

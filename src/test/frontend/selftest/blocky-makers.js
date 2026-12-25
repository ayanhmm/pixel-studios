// Page checks: the blocky makers (2026-12-25). Auto-pilot reads what can be made from the Blocky world maker's catalog file, and the
// blocky studio packs name recipes by id: both must match the recipes the page really has.
const show = (o) => JSON.stringify(o);

export default async function (check) {
  if (!ADDONS["blocky-world"] || typeof BW_PROPS === "undefined") return;   // (the add-on isn't here)
  const catalog = await fetch("/addons/blocky-world/catalog/blocky-catalog.json").then((r) => r.json());

  await check("the blocky catalog Auto-pilot reads lists the same prop recipes, sliders and choices as the page", () => {
    const line = (p) => show([p.id, p.group, p.name, p.what, (p.params || []).map((q) => [q.key, q.label, q.type, q.min, q.max, q.step, q.options, q.def])]);
    const file = catalog.props.map(line), page = BW_PROPS.map(line);
    const off = [...page.filter((x) => !file.includes(x)), ...file.filter((x) => !page.includes(x))];
    return !off.length || off.slice(0, 4).join("\n");
  });

  await check("the blocky catalog lists the same lands, water, buildings, times, weathers, cameras, shapes, sizes and scattered things as the page", () => {
    const page = { biome: BW_BIOMES, water: BW_WATERS, centre: BW_CENTRES, time: BW_TIMES, weather: BW_WEATHER, view: BW_VIEWS, shape: BW_SHAPES, size: BW_SIZES, scatter: BW_SCATTER };
    const off = Object.keys(page).filter((k) => { const names = Object.fromEntries(Object.entries(page[k]).map(([id, v]) => [id, bwLabel(v)])); return show(names) !== show(catalog.world[k]); });
    return !off.length && show(catalog.world.scatterLevels) === show(BW_LEVELS) || off.join();
  });

  await check("every item of a blocky studio pack is a recipe the page has, with values it takes", async () => {
    if (typeof SPK_KINDS === "undefined") return true;   // (the studio packs add-on isn't here)
    const packs = (await call("GET", "studio-packs/packs")).packs.filter((p) => p.id.startsWith("blocky-")), bad = [];
    let n = 0;
    for (const p of packs) for (const it of (await call("GET", `studio-packs/packs/${p.id}`)).items || []) {
      const r = bwPropById(it.data?.recipe); n++;
      if (it.kind !== "blocky" || !r) { bad.push(`${p.id}: ${it.title}`); continue; }
      for (const k of Object.keys(it.data.values || {})) if (!(r.params || []).some((q) => q.key === k)) bad.push(`${p.id}: ${it.title}: ${k}`);
    }
    return packs.length >= 8 && n > 0 && !bad.length || show({ packs: packs.length, n, bad });
  });
}

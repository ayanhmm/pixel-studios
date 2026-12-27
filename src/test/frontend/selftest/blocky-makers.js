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

  await check("each kind of 3D world's catalog lists the same lands, water, buildings, times, weathers, cameras, shapes, sizes, scattered things, surfaces and flights as the page", async () => {
    const names = (o) => show(Object.fromEntries(Object.entries(o).map(([id, v]) => [id, wdLabel(v)]))), off = [];
    for (const [id, file] of [["blocky-world", "blocky-catalog"], ["basic-world", "world-catalog"]]) {
      const K = WD_KITS[id]; if (!K) continue;   // (that maker isn't here)
      const c = await fetch(`/addons/${id}/catalog/${file}.json`).then((r) => r.json());
      const page = { biome: K.biomes, water: K.waters, centre: K.centres, time: WD_TIMES, weather: WD_WEATHER, view: WD_VIEWS, shape: WD_SHAPES, size: K.sizes, scatter: K.scatter, ...(K.lights ? { light: WD_LIGHTS } : {}), wind: WD_WIND, waves: WD_WAVES, ...(K.grounds ? { ground: K.grounds } : {}), ...(K.plants ? { plants: K.plants } : {}), ...(K.waterLooks ? { water_look: K.waterLooks, underwater: K.underwater } : {}) };
      off.push(...Object.keys(page).filter((k) => names(page[k]) !== show(c.world[k])).map((k) => `${id}: ${k}`));
      if (show(c.world.scatterLevels) !== show(WD_LEVELS) || show(c.flights) !== show(WD_FLIGHTS)) off.push(`${id}: levels or flights`);
      if (!!K.surface !== !!c.world.surface || K.surface && typeof WD_HANDMADE !== "undefined" && show(c.world.surface.made) !== show({ none: "As it is", ...Object.fromEntries(Object.entries(WD_HANDMADE).map(([k, d]) => [k, d.name])), ...Object.fromEntries(Object.entries(WD_PRESETS).map(([k, d]) => [k, d[0]])) })) off.push(`${id}: surface`);   // (2026-12-27)
    }
    return !off.length || off.join();
  });

  await check("the blocky catalog lists the same camera flights, character kinds, looks, colours and body places as the page", () => {
    if (typeof WD_FLIGHTS === "undefined" || typeof bkSpots === "undefined") return true;   // (the character maker isn't here)
    const types = Object.fromEntries(BK_TYPES.map(([t, n]) => [t, { name: n, looks: bkLooksOf(t).map((l) => [l.id, l.name]), colours: BK_FIELDS[t].map(([k, n2]) => [k, n2]), spots: bkSpots({ type: t, slim: false }).map((s) => [s.id, s.label, !!s.over]), choices: t === "toy" ? { hairStyle: TY_HAIR, ...TY_LISTS } : null }]));
    const file = Object.fromEntries(Object.entries(catalog.characters.types).map(([t, v]) => [t, { name: v.name, looks: v.looks.map((l) => [l.id, l.name]), colours: v.colours.map((c) => [c.key, c.label]), spots: v.spots.map((s) => [s.id, s.label, s.over]), choices: v.choices ? Object.fromEntries(Object.entries(v.choices).map(([k, list]) => [k, list.map((x) => [x.id, x.name])])) : null }]));
    const off = [];
    if (show(catalog.flights) !== show(WD_FLIGHTS)) off.push("flights");
    for (const t of new Set([...Object.keys(types), ...Object.keys(file)])) if (show(types[t]) !== show(file[t])) off.push(t);
    if (show(catalog.characters.hairStyles) !== show(["short", "long", "none"]) || catalog.characters.pictureMax !== BK_DECAL_MAX) off.push("hair or picture limit");
    return !off.length || off.join();
  });

  await check("a blocky world picture's description carries a recipe that opens it again as a 3D place", async () => {
    const spec = { biome: "desert", centre: "pyramid", time: "dawn", weather: "fog", seed: 77, name: "Recipe check", scatter: { rocks: 2 } }, back = await wdRecipeOf({ id: "none", description: wdDescribe(spec, "A check.") });
    return (back && back.biome === "desert" && back.centre === "pyramid" && back.seed === 77 && back.weather === "fog" && back.scatter.rocks === 2 && back.name === "Recipe check") || show(back);
  });

  await check("a camera flight keeps above the ground and inside the land, from its first moment to its last", () => {
    const w = bwGenerate(wdModern({ seed: 5, biome: "forest", centre: "village", size: 40 })), bad = [];
    for (const f of Object.keys(WD_FLIGHTS)) for (let i = 0; i <= 10; i++) {
      const c = wdFlightCam(w, f, i / 10);
      if (![...c.pos, ...c.look].every(Number.isFinite) || c.pos[0] < 0 || c.pos[0] > w.size + 1 || !(c.fov > 20 && c.fov < 100)) bad.push(`${f} ${i}`);
    }
    return !bad.length || bad.slice(0, 4).join();
  });

  await check("pictures on a blocky character land on the body place asked for, and only inside it", async () => {
    if (typeof bkApplyDecals === "undefined") return true;
    const cv = document.createElement("canvas"); cv.width = cv.height = 8; const g = cv.getContext("2d"); g.fillStyle = "#ff0000"; g.fillRect(0, 0, 8, 8);
    const img = new Image(); img.src = cv.toDataURL(); await img.decode();
    const d = bkDecalFromImage(img), spec = { type: "person", outer: true, decals: [{ spot: "body.front", ...d, size: 100, stretch: true, raised: true }] };
    const base = document.createElement("canvas"); base.width = base.height = 64; base.getContext("2d").fillStyle = "#00ff00"; base.getContext("2d").fillRect(0, 0, 64, 64);
    const out = await bkApplyDecals(base, spec), k = out.width / 64, over = bkSpots(spec).find((s) => s.id === "body.front").over, at = (x, y) => [...out.getContext("2d").getImageData(Math.floor(x * k), Math.floor(y * k), 1, 1).data];
    const inside = at(over[0] + over[2] / 2, over[1] + over[3] / 2), outside = at(over[0] - 2, over[1] + over[3] / 2);
    return (inside[0] > 200 && inside[1] < 60 && outside[0] < 60 && outside[1] > 200 && out.width >= 256) || show({ inside, outside, w: out.width });
  });

  await check("snow on a pine tree is a white cap on the needles, never the ground's snow block (its soil sides drew brown bands)", () => {
    const pine = bwPropById("pine"), snowy = bwMake(pine, { snow: "Yes" }), bare = bwMake(pine, { snow: "No" });
    const ground = snowy.cells.filter((c) => c[3] === BW.snow).length, soil = snowy.boxes.filter((b) => !/^snowTop$/.test(typeof b.tiles === "string" ? b.tiles : b.tiles.side)).length;
    return (!ground && !soil && snowy.boxes.length > 0 && !bare.boxes.length && snowy.cells.length === bare.cells.length) || show({ ground, soil, caps: snowy.boxes.length });
  });

  await check("the town street stands inside every size of land, its road level and free of trees, and smaller lands leave out what doesn't fit", () => {
    const bad = [], count = {};
    for (const size of [32, 40, 56]) {
      const w = bwGenerate(wdModern({ kit: "blocky-world", seed: 14, size, biome: "forest", centre: "town", trees: 1 })), S = w.size, cz0 = S / 2 - Math.round((9 * S) / 40), row = [];
      count[size] = w.plan.length; for (let x = 0; x < S; x++) row.push(w.top[x * S + Math.floor(cz0) + 7]);
      if (new Set(row).size !== 1) bad.push(`${size}: the road is ${[...new Set(row)]}`);
    }
    return (!bad.length && count[32] >= 6 && count[56] > count[32]) || show({ bad, count });
  });

  await check("a blocky face has its feelings, all shut at rest, so a saved character looks the same until one is asked for", async () => {
    if (typeof bkGlbOf === "undefined") return true;
    const look = bkLook("person", "explorer"), st = { name: "x", type: "person", look: look.id, colors: bkColors("person", look), hairStyle: "short", slim: false, mode: "paint", upload: null, outer: true, eyeRow: 4, mouthRow: 6, decals: [] };
    const glb = await bkGlbOf(st), dv = new DataView(glb.buffer || glb, glb.byteOffset || 0), size = dv.getUint32(12, true), g = JSON.parse(new TextDecoder().decode(new Uint8Array(dv.buffer, dv.byteOffset + 20, size))), mesh = g.meshes[0];
    const names = mesh.extras.targetNames.join(), same = mesh.primitives.every((p) => !p.targets || p.targets.length === 6), shut = mesh.primitives.slice(1).filter((p) => { const a = g.accessors[p.attributes.POSITION]; return a.count > 4 && a.count <= 8 && a.max && a.max[1] - a.min[1] > 0.2; }).length;
    return (names === "mouthOpen,blink,smile,angry,surprised,worried" && mesh.weights.every((v) => v === 0) && same && !shut) || show({ names, same, shut });
  });

  await check("every item of a blocky studio pack is a recipe or world the page has, with values it takes", async () => {
    if (typeof SPK_KINDS === "undefined") return true;   // (the studio packs add-on isn't here)
    const packs = (await call("GET", "studio-packs/packs")).packs.filter((p) => p.id.startsWith("blocky-")), bad = [];
    let n = 0, lands = 0;
    for (const p of packs) for (const it of (await call("GET", `studio-packs/packs/${p.id}`)).items || []) {
      n++;
      if (it.kind === "blockyworld") {
        lands++; const w = it.data?.world || {};
        for (const [k, t] of [["biome", BW_BIOMES], ["water", BW_WATERS], ["centre", BW_CENTRES], ["time", WD_TIMES], ["weather", WD_WEATHER], ["view", WD_VIEWS], ["shape", WD_SHAPES], ["light", WD_LIGHTS]]) if (w[k] !== undefined && !t[w[k]]) bad.push(`${p.id}: ${it.title}: ${k} ${w[k]}`);
        for (const k of Object.keys(w.scatter || {})) if (!BW_SCATTER[k]) bad.push(`${p.id}: ${it.title}: scatter ${k}`);
        continue;
      }
      const r = bwPropById(it.data?.recipe);
      if (it.kind !== "blocky" || !r) { bad.push(`${p.id}: ${it.title}`); continue; }
      for (const k of Object.keys(it.data.values || {})) if (!(r.params || []).some((q) => q.key === k)) bad.push(`${p.id}: ${it.title}: ${k}`);
    }
    return packs.length >= 10 && n > 0 && lands >= 10 && !bad.length || show({ packs: packs.length, n, lands, bad });
  });
}

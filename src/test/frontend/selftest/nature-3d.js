// Page checks: plants and water in smooth 3D lands (2026-12-28): branching trees with a meadow of grass and flowers, clear water and light patterns
// under the water. Each starts off and leaves old lands as they were; on, it draws without a shader error and the same moment always looks the same.
export default async function (check) {
  if (typeof WD_KITS === "undefined" || !WD_KITS["basic-world"] || typeof st3Stage === "undefined") return;   // (the World maker isn't here)
  const show = (o) => JSON.stringify(o), cam = { pos: [20, 9, 38], look: [20, 5, 18], fov: 55 };
  /** Pictures of a land in a 3D scene at some moments, with any shader error the browser printed meanwhile. */
  const pictures = async (world, times) => {
    const cv = document.createElement("canvas"), wrong = [], was = console.error, warned = console.warn;
    console.error = console.warn = (...a) => { const t = a.map(String).join(" "); if (/WebGLProgram|Shader Error|ERROR: 0:/.test(t)) wrong.push(t.slice(0, 300)); (/warn/.test(String(a[0])) ? warned : was).apply(console, a); };
    try { const stage = await st3Stage(cv, st3Play({ world: wdModern(world), cast: [], shots: [{ secs: 9, from: cam }] }), 90, 160);
      try { return { at: times.map((t) => { stage.show(t); return cv.toDataURL(); }), wrong }; } finally { stage.dispose(); } }
    finally { console.error = was; console.warn = warned; }
  };
  const base = { kit: "basic-world", seed: 11, size: 40, biome: "meadow", water: "lake", trees: 0.6, clouds: false };

  await check("plants and water: an old land has none of the new choices, and the builder offers them only for smooth lands", () => {
    const old = wdModern(base), K = WD_KITS["basic-world"], blocky = WD_KITS["blocky-world"];
    return (!("plants" in old) && !("water_look" in old) && !("underwater" in old) && K.plants?.branching && K.waterLooks?.clear && K.underwater?.soft && (!blocky || !blocky.plants && !blocky.waterLooks)) || show([old, Object.keys(K)]);
  });

  await check("branching trees: each leafy kind grows from its recipe the same way twice, pines and palms keep their own, and a meadow is copies of one clump", async () => {
    const THREE = await wdThree(), pen = () => wbPen(THREE), bad = [];
    for (const kind of Object.keys(WB_BRANCHING)) { const a = pen(), b = pen(); wbBranchingTree(kind)(a, wdRandom(4)); wbBranchingTree(kind)(b, wdRandom(4)); if (show(a.points()) !== show(b.points()) || a.points().length < 300) bad.push(kind); }
    if (wbBranchingTree("pine") || wbBranchingTree("palm") || wbBranchingTree("cactus")) bad.push("pine, palm or cactus");
    const L = wbLand({ ...base, seed: 11 }), meadow = wbMeadow(THREE, L, { path: () => 0, zones: [] }, () => true);
    if (!meadow.length || !meadow.every((m) => m.isInstancedMesh && m.count > 0) || meadow[0].count < 200) bad.push("meadow " + meadow.map((m) => m.count));
    meadow.forEach((m) => { m.geometry.dispose(); m.material.dispose(); });
    return !bad.length || bad.join();
  });

  await check("branching trees, grass and flowers: a land with them draws without a shader error, the same each time, and differs from one without; wind moves the meadow", async () => {
    const plain = await pictures(base, [0.5]), grown = await pictures({ ...base, plants: "branching" }, [0.5, 0.5]), windy = await pictures({ ...base, plants: "branching", wind: "strong" }, [0.5, 1.7, 0.5]);
    return (grown.at[0] === grown.at[1] && grown.at[0] !== plain.at[0] && !grown.wrong.length && windy.at[0] === windy.at[2] && windy.at[0] !== windy.at[1] && !windy.wrong.length) || show([grown.at[0] === grown.at[1], grown.at[0] !== plain.at[0], windy.at[0] !== windy.at[1], ...grown.wrong, ...windy.wrong]);
  });

  await check("clear water and light under it: each draws without a shader error, the same each time, and differs from the plain water; the light moves with the time", async () => {
    const plain = await pictures(base, [0.5]), clear = await pictures({ ...base, water_look: "clear" }, [0.5, 0.5]), lit = await pictures({ ...base, underwater: "bright" }, [0.5, 0.5, 2.5]), both = await pictures({ ...base, water_look: "clear", underwater: "soft", waves: "gentle" }, [1]);
    return (clear.at[0] === clear.at[1] && clear.at[0] !== plain.at[0] && lit.at[0] === lit.at[1] && lit.at[0] !== plain.at[0] && lit.at[0] !== lit.at[2] && ![...clear.wrong, ...lit.wrong, ...both.wrong].length)
      || show([clear.at[0] === clear.at[1], clear.at[0] !== plain.at[0], lit.at[0] !== plain.at[0], lit.at[0] !== lit.at[2], ...clear.wrong, ...lit.wrong, ...both.wrong]);
  });
}

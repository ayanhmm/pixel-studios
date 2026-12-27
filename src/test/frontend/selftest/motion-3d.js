// Page checks: things that move in 3D lands and scenes (2026-12-27): wind, waves, ground, light rays, corner shading (2026-12-28), wobble and rough. Everything new starts off and leaves
// old lands, scenes, props and words as they were; on, a picture follows from the video's time only (the same moment always looks the same).
export default async function (check) {
  if (typeof wdWaveParts === "undefined" || typeof st3Stage === "undefined") return;   // (the 3D player isn't here)
  const cam = { pos: [20, 12, 34], look: [20, 8, 16], fov: 50 }, show = (o) => JSON.stringify(o);
  /** Pictures of a scene at some moments, with any shader error the browser printed meanwhile. */
  const pictures = async (world, times, shot = {}) => {
    const cv = document.createElement("canvas"), box = document.createElement("div"); box.append(cv); const wrong = [], was = console.error, warned = console.warn;
    console.error = console.warn = (...a) => { const t = a.map(String).join(" "); if (/WebGLProgram|Shader Error|ERROR: 0:/.test(t)) wrong.push(t.slice(0, 300)); (/warn/.test(String(a[0])) ? warned : was).apply(console, a); };
    try { const stage = await st3Stage(cv, st3Play({ world, cast: [], shots: [{ secs: 9, from: cam, ...shot }] }), 90, 160);
      try { return { at: times.map((t) => { stage.show(t); return cv.toDataURL(); }), wrong }; } finally { stage.dispose(); } }
    finally { console.error = was; console.warn = warned; }
  };

  await check("wind, waves and ground: a land without them keeps its recipe, and the waves the page works out are the ones it draws", () => {
    const old = wdModern({ kit: "blocky-world", seed: 7 }), parts = wdWaveParts("stormy", 7), again = wdWaveParts("stormy", 7), [h, dx] = wdWaveAt(parts, 3, 4, 1.2), step = (wdWaveAt(parts, 3.001, 4, 1.2)[0] - wdWaveAt(parts, 2.999, 4, 1.2)[0]) / 0.002;
    const bad = [];
    if ("wind" in old || "waves" in old || "ground" in old) bad.push("old recipe");
    if (wdWaveParts("still", 7).length || wdWaveParts("nonsense", 7).length || show(parts) !== show(again) || parts.length !== 4) bad.push("parts " + show(parts));
    if (!(Math.abs(h) < 1) || Math.abs(dx - step) > 0.01) bad.push(`slope ${dx} ${step}`);
    if (!/vec3 wdWave\(vec2 p, float t\)/.test(wdWaveGLSL(parts)) || wdGroundBumps("smooth", 3, 4, 7) !== 0 || wdGroundBumps("rocky", 3, 4, 7) === 0) bad.push("glsl or ground");
    return !bad.length || bad.join("; ");
  });

  await check("a blocky land with wind and waves moves with the video's time, the same moment looks the same, and without them it stands still", async () => {
    if (!WD_KITS["blocky-world"]) return true;
    const base = { kit: "blocky-world", seed: 7, size: 32, biome: "meadow", centre: "village", clouds: false };
    const still = await pictures(wdModern(base), [0.5, 1.7]), moving = await pictures(wdModern({ ...base, wind: "strong", waves: "stormy" }), [0.5, 1.7, 0.5]);
    return (still.at[0] === still.at[1] && moving.at[0] !== moving.at[1] && moving.at[0] === moving.at[2] && !moving.wrong.length && !still.wrong.length) || show([still.at[0] === still.at[1], moving.at[0] !== moving.at[1], moving.at[0] === moving.at[2], ...moving.wrong]);
  });

  await check("a smooth land with wind, waves and bumpy ground draws without a shader error and moves with time", async () => {
    if (!WD_KITS["basic-world"]) return true;
    const base = { kit: "basic-world", seed: 5, size: 40, biome: "meadow", trees: 0.8, scatter: { flowers: 2, bushes: 1 }, clouds: false };
    const plain = await pictures(wdModern(base), [0.5]), moving = await pictures(wdModern({ ...base, wind: "gentle", waves: "gentle", ground: "bumpy" }), [0.5, 1.7, 0.5]);
    return (moving.at[0] !== moving.at[1] && moving.at[0] === moving.at[2] && moving.at[0] !== plain.at[0] && !moving.wrong.length) || show([moving.at[0] !== moving.at[1], moving.at[0] === moving.at[2], ...moving.wrong]);
  });

  await check("light rays are a shot's choice: kept only when known, and they change the picture", async () => {
    if (!WD_KITS["blocky-world"]) return true;
    const world = wdModern({ kit: "blocky-world", seed: 7, size: 32, biome: "meadow", time: "noon", clouds: false }), kept = st3ShotOf({ from: cam, rays: "strong" }), dropped = st3ShotOf({ from: cam, rays: "laser" });
    const sunward = { from: { pos: [16, 9, 30], look: [-10, 30, -90], fov: 60 } }, plain = await pictures(world, [0.5], sunward), rayed = await pictures(world, [0.5, 0.5], { ...sunward, rays: "strong" });
    return (kept.rays === "strong" && !("rays" in dropped) && !("rays" in st3ShotOf({ from: cam })) && rayed.at[0] === rayed.at[1] && !rayed.wrong.length && rayed.at[0] !== plain.at[0]) || show([kept, dropped, rayed.at[0] === plain.at[0], ...rayed.wrong]);
  });

  await check("live corner shading (2026-12-28) is a shot's choice: kept only when known, it draws without a shader error, the same each time, and darkens the picture", async () => {
    if (!WD_KITS["blocky-world"]) return true;
    const world = wdModern({ kit: "blocky-world", seed: 7, size: 32, biome: "meadow", time: "noon", clouds: false }), kept = st3ShotOf({ from: cam, shade: "soft" }), dropped = st3ShotOf({ from: cam, shade: "pitch" });
    const plain = await pictures(world, [0.5]), shaded = await pictures(world, [0.5, 0.5], { shade: "strong" });
    return (kept.shade === "soft" && !("shade" in dropped) && !("shade" in st3ShotOf({ from: cam })) && shaded.at[0] === shaded.at[1] && !shaded.wrong.length && shaded.at[0] !== plain.at[0]) || show([kept, dropped, shaded.at[0] === plain.at[0], ...shaded.wrong]);
  });

  await check("a thing's wobble is kept only when it is gentle or strong, starts at a time or on a word, and an old thing has none", () => {
    const s = st3Clean({ world: { kit: "blocky-world" }, cast: [], props: [{ image: "a" }, { image: "b", wobble: { how: "strong", at: 2.04 } }, { image: "c", wobble: { how: "gentle", word: " hello " } }, { image: "d", wobble: { how: "wild" } }], shots: [] });
    const [a, b, c, d] = s.props;
    return (!("wobble" in a) && show(b.wobble) === show({ how: "strong", at: 2.04 }) && show(c.wobble) === show({ how: "gentle", word: "hello" }) && !("wobble" in d)) || show(s.props);
  });

  await check("rough 3D words: off they are byte for byte as before, on they get bumps, the same each time, and still stand on the ground", async () => {
    if (!ADDONS["3d-words"]) return true;
    const fonts = await ADDONS["3d-words"].fonts(), f = fonts.find((x) => x.id === "title") || fonts[0], v = (more) => heldValues(f.params, { text: "Hi", size: 2, ...more }), bytes = async (more) => new Uint8Array(await w3Build(f.id, v(more))).join();
    const plain = await bytes({}), off = await bytes({ rough: 0 }), on = await bytes({ rough: 0.8, bumps: 0.1 }), again = await bytes({ rough: 0.8, bumps: 0.1 });
    const a = poRead(await w3Build(f.id, v({ rough: 0.8, bumps: 0.1 }))).json, low = Math.min(...a.accessors.filter((x) => x.min).map((x) => x.min[1]));
    return (plain === off && on !== plain && on === again && Math.abs(low) < 0.01 && a.extras.words.values.rough === 0.8 && !("rough" in poRead(await w3Build(f.id, v({}))).json.extras.words.values)) || show([plain === off, on !== plain, on === again, low]);
  });
}

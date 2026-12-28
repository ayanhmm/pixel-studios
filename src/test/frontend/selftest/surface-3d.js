// Page checks: the Surface section (2026-12-27): what props, 3D words, smooth worlds, things and characters are made of (paper, card, felt, a simple or a
// measured material), worn, dirty and soft glow (2026-12-28). Off, everything is as before; on, it draws without a shader error and the same moment always looks the same.
export default async function (check) {
  if (typeof wdDress === "undefined" || typeof st3Stage === "undefined") return;   // (the 3D player isn't here)
  const show = (o) => JSON.stringify(o), cam = { pos: [20, 12, 34], look: [20, 8, 16], fov: 50 };
  /** A box, a ball and a floor, dressed in a surface (or not), drawn twice: [picture, picture again, shader errors]. */
  const drawn = async (surface) => {
    const { THREE } = await PS3D.lib(await PS3D.fetchSrcs()), cv = document.createElement("canvas"), wrong = [], was = console.error, warned = console.warn;
    console.error = console.warn = (...a) => { const t = a.map(String).join(" "); if (/WebGLProgram|Shader Error|ERROR: 0:/.test(t)) wrong.push(t.slice(0, 300)); (/warn/.test(String(a[0])) ? warned : was).apply(console, a); };
    const renderer = new THREE.WebGLRenderer({ canvas: cv, preserveDrawingBuffer: true }); renderer.setSize(96, 96, false);
    try {
      const scene = new THREE.Scene(), root = new THREE.Group(), cam3 = new THREE.PerspectiveCamera(45, 1, 0.1, 50); cam3.position.set(2.4, 2, 3.2); cam3.lookAt(0, 0.4, 0);
      root.add(new THREE.Mesh(new THREE.BoxGeometry(1, 1, 1), new THREE.MeshStandardMaterial({ color: "#c08040", roughness: 0.6 })));
      const ball = new THREE.Mesh(new THREE.SphereGeometry(0.4, 24, 16), new THREE.MeshLambertMaterial({ color: "#5080c0" })); ball.position.set(1, 0, 0.3); root.add(ball);
      const floor = new THREE.Mesh(new THREE.PlaneGeometry(6, 6), new THREE.MeshStandardMaterial({ color: "#88aa66" })); floor.rotation.x = -Math.PI / 2; floor.position.y = -0.5; root.add(floor);
      scene.add(root, new THREE.HemisphereLight(0xffffff, 0x666666, 1.4)); const sun = new THREE.DirectionalLight(0xffffff, 2); sun.position.set(2, 4, 3); scene.add(sun);
      if (surface) await wdDress(THREE, root, surface, { renderer });
      const one = () => { renderer.render(scene, cam3); return cv.toDataURL(); };
      return [one(), one(), wrong];
    } finally { renderer.dispose(); renderer.forceContextLoss(); console.error = was; console.warn = warned; }
  };

  await check("Surface: paper, card and felt are the studio's own, every simple and measured material is listed (Yours only once you saved one), and none leaves things as they are", async () => {
    const groups = wdMadeGroups([]), made = wdSurfaceParams([]).find((p) => p.key === "made"), bad = [];
    if (show(groups.map(([g, l]) => [g, l.length])) !== show([["The studio's own", 3], ["Simple", 18], ["Measured", WD_MEASURED.materials.length]])) bad.push("groups " + show(groups.map(([g, l]) => [g, l.length])));
    if (made?.def !== "none" || !made.options.includes("felt") || !made.options.includes("pb-copper") || made.group !== "Surface") bad.push("made " + show(made?.def));
    if (wdSurfaceOf({ made: "none", worn: 0, dirty: 0 }) !== null || show(wdSurfaceOf({ made: "card", worn: 0.333 })) !== show({ made: "card", worn: 0.33 })) bad.push("surfaceOf");
    if (show(wdPatternBytes("paper", 32)) !== show(wdPatternBytes("paper", 32)) || show(wdPatternBytes("paper", 32)) === show(wdPatternBytes("felt", 32))) bad.push("patterns");
    if (WD_MEASURED.licence !== "CC0 1.0 Universal" || /https?:/.test(show(WD_MEASURED.materials))) bad.push("measured");
    return !bad.length || bad.join("; ");
  });

  await check("Surface: paper, card, felt and gold draw without a shader error, each looks its own, the same each time, and None changes nothing", async () => {
    const plain = await drawn(null), none = await drawn({ made: "none" }), list = {}, wrong = [];
    for (const made of ["paper", "card", "felt", "gold"]) { const [a, b, w] = await drawn({ made, worn: 0.3, dirty: 0.2 }); list[made] = a; wrong.push(...w); if (a !== b) wrong.push(made + " changes between two pictures"); }
    const looks = new Set(Object.values(list));
    return (none[0] === plain[0] && looks.size === 4 && !looks.has(plain[0]) && !wrong.length) || show([none[0] === plain[0], looks.size, ...wrong]);
  });

  await check("Surface: a prop made of felt carries its recipe and corner shading, shows dressed, and one with none is as before", async () => {
    const eng = (ADDONS["3d-player"]?.propEngines || []).find((g) => g.id === "builtin");
    if (!eng || typeof p3pBuild === "undefined") return true;
    const recipes = await eng.recipes(), r = recipes[0], values = (more) => heldValues(r.params, { ...more });
    const off = new Uint8Array(p3pBuild(r, values({}))).join(), was = new Uint8Array(p3pBuild(r, Object.fromEntries(Object.entries(values({})).filter(([k]) => !["made", "worn", "dirty"].includes(k))))).join();
    const felt = poRead(p3pBuild(r, values({ made: "felt", dirty: 0.4 }))).json, has = r.params.some((p) => p.key === "made");
    return (off === was && has && show(felt.scenes[0].extras.psSurface) === show({ made: "felt", dirty: 0.4 }) && felt.meshes.every((m) => m.primitives.every((p) => "COLOR_0" in p.attributes))) || show([off === was, has, felt.scenes[0].extras]);
  });

  await check("Surface: 3D words of card keep their letters' colours and their recipe, and words with none are byte for byte as before", async () => {
    if (!ADDONS["3d-words"]) return true;
    const fonts = await ADDONS["3d-words"].fonts(), f = fonts.find((x) => x.id === "title") || fonts[0], v = (more) => heldValues(f.params, { text: "Hi", size: 2, ...more });
    const plain = new Uint8Array(await w3Build(f.id, v({}))).join(), none = new Uint8Array(await w3Build(f.id, v({ made: "none" }))).join(), card = poRead(await w3Build(f.id, v({ made: "card", worn: 0.5 }))).json;
    return (plain === none && show(card.scenes[0].extras.psSurface) === show({ made: "card", worn: 0.5 }) && card.extras.words.values.made === "card" && !("made" in poRead(await w3Build(f.id, v({}))).json.extras.words.values)) || show([plain === none, card.scenes[0].extras]);
  });

  await check("Surface: a smooth land of card, worn and dirty, draws without a shader error, the same each time, and differs from one with none", async () => {
    if (!WD_KITS["basic-world"]) return true;
    const base = { kit: "basic-world", seed: 5, size: 40, biome: "meadow", trees: 0.5, clouds: false };
    const pics = async (world, times) => {
      const cv = document.createElement("canvas"), wrong = [], was = console.error, warned = console.warn;
      console.error = console.warn = (...a) => { const t = a.map(String).join(" "); if (/WebGLProgram|Shader Error|ERROR: 0:/.test(t)) wrong.push(t.slice(0, 300)); (/warn/.test(String(a[0])) ? warned : was).apply(console, a); };
      try { const stage = await st3Stage(cv, st3Play({ world, cast: [], shots: [{ secs: 9, from: cam }] }), 90, 160); try { return { at: times.map((t) => { stage.show(t); return cv.toDataURL(); }), wrong }; } finally { stage.dispose(); } }
      finally { console.error = was; console.warn = warned; }
    };
    const plain = await pics(wdModern(base), [0.5]), dressed = await pics(wdModern({ ...base, surface: { made: "card", worn: 0.4, dirty: 0.3 } }), [0.5, 0.5]);
    return (dressed.at[0] === dressed.at[1] && dressed.at[0] !== plain.at[0] && !dressed.wrong.length && !("surface" in wdModern(base))) || show([dressed.at[0] === dressed.at[1], dressed.at[0] !== plain.at[0], ...dressed.wrong]);
  });

  await check("Soft glow (2026-12-28): kept from 0 to 1, a land with it draws without a shader error, the same each time, and differs from one without it", async () => {
    if (!WD_KITS["basic-world"]) return true;
    const base = { kit: "basic-world", seed: 5, size: 40, biome: "meadow", trees: 0.5, clouds: false, surface: { made: "felt" } }, glowing = { ...base, surface: { made: "felt", glow: 0.8 } };
    const wrong = [], was = console.error, warned = console.warn, at = [];   // (a canvas each: one let go loses its graphics context for good)
    console.error = console.warn = (...a) => { const t = a.map(String).join(" "); if (/WebGLProgram|Shader Error|ERROR: 0:/.test(t)) wrong.push(t.slice(0, 300)); (/warn/.test(String(a[0])) ? warned : was).apply(console, a); };
    try { for (const w of [base, glowing, glowing]) { const cv = document.createElement("canvas"), stage = await st3Stage(cv, st3Play({ world: wdModern(w), cast: [], shots: [{ secs: 9, from: cam }] }), 90, 160); try { stage.show(0.5); at.push(cv.toDataURL()); } finally { stage.dispose(); } } }
    finally { console.error = was; console.warn = warned; }
    const kept = wdSurfaceOf({ glow: 1.7 }), only = wdSurfaceOf({ glow: 0.4 });
    return (kept?.glow === 1 && only?.glow === 0.4 && wdSurfaceParams([]).some((p) => p.key === "glow" && p.def === 0) && at[1] === at[2] && at[1] !== at[0] && !wrong.length) || show([kept, only, at[1] === at[2], at[1] !== at[0], ...wrong]);
  });

  await check("Surface: a thing or a character in a 3D scene keeps only paper, card or felt", () => {
    const s = st3Clean({ world: { kit: "blocky-world" }, cast: [{ image: "x", made: "felt", steps: [] }, { image: "y", made: "gold", steps: [] }], props: [{ image: "a", made: "card" }, { image: "b" }], shots: [] });
    return (s.cast[0].made === "felt" && !("made" in s.cast[1]) && s.props[0].made === "card" && !("made" in s.props[1]) && wdModelOf({ image: "a", made: "paper" }).made === "paper" && !("made" in wdModelOf({ image: "a", made: "lava" }))) || show([s.cast, s.props]);
  });
  await check("Surface: a saved material goes with the 3D scene, so a rendered video (which has no list of your pictures) still has it", () => {
    if (typeof st3Backdrop === "undefined" || typeof st3KeepSurfaces === "undefined" || typeof S === "undefined" || !Array.isArray(S.images)) return true;
    const mine = { id: "check-saved-surface", name: "Check stone", tags: ["surface material"], file: "media/images/library/check-stone.jpg", material: { metal: 0, rough: 0.8, size: 2, maps: { height: "media/images/library/check-stone-height.jpg" } } };
    const kept = S.images.slice(), scene = (made) => ({ world: wdModern({ kit: "basic-world", seed: 5, size: 40, ...(made ? { surface: { made } } : {}) }), cast: [], shots: [{ secs: 1, from: cam }] });
    const read = (html) => { const box = document.createElement("div"); box.innerHTML = html; const d = box.firstElementChild.dataset; return { play: JSON.parse(d.ps3dLand), pictures: JSON.parse(d.ps3dPictures || "[]") }; };
    try {
      S.images.push(mine);
      const named = read(st3Backdrop(scene("saved:" + mine.id))), plain = read(st3Backdrop(scene("felt")));
      S.images.splice(0, S.images.length);   // (as in a render: no pictures)
      const before = wdMadeOf("saved:" + mine.id, S.images); st3KeepSurfaces(named.play); const after = wdMadeOf("saved:" + mine.id, S.images);
      const ok = named.play.surfaces?.length === 1 && named.pictures.includes("user-data/" + mine.file) && named.pictures.includes("user-data/" + mine.material.maps.height) && !("surfaces" in plain.play) && !plain.pictures.length && before === null && after?.maps?.color === mine.file;
      return ok || show([named.play.surfaces, named.pictures, plain.play.surfaces, before, after]);
    } finally { S.images.splice(0, S.images.length, ...kept); }
  });
}

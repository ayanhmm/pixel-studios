// Page checks: video styles made for 3D scenes (2026-12-28). The studio hands the 3D player plain values (stage-style.js turns them into flat faces, tints,
// glowing or inked edges, floor lines, a sky, paper or card, and steps in time). On smooth and blocky lands, and on stand-ins for smooth, blocky and toy
// characters, each draws without a shader error (2026-12-28: and the last three, with their pixels, lamp, curtains and bobbing), the same moment twice the same, unlike the plain land; no look leaves everything as it was.
export default async function (check) {
  if (typeof st3StyleOf === "undefined" || typeof st3Stage === "undefined" || typeof WD_KITS === "undefined") return;   // (the 3D player isn't here)
  const show = (o) => JSON.stringify(o), cam = { pos: [20, 9, 38], look: [20, 5, 18], fov: 55 };
  const NEON = { facets: true, tint: "#0c1030", tint_mix: 0.6, rim: "#29e3ff", rim_glow: 0.7, grid: "#ff3fb4", grid_glow: 0.6, sky: "#0a0620", light: 0.65, seed: 5 };
  const PAPER = { made: "paper", facets: true, pastel: 0.4, ink: 0.5, light: 1.1, sky: "#efe6d4", fps: 15, seed: 5 };
  const watch = async (fn) => {
    const wrong = [], was = console.error, warned = console.warn;
    console.error = console.warn = (...a) => { const t = a.map(String).join(" "); if (/WebGLProgram|Shader Error|ERROR: 0:/.test(t)) wrong.push(t.slice(0, 300)); (/warn/.test(String(a[0])) ? warned : was).apply(console, a); };
    try { return { got: await fn(), wrong }; } finally { console.error = was; console.warn = warned; }
  };
  /** Pictures of a land at some moments, with a look or none; extra(S): put more in before it is drawn. */
  const pictures = (world, look, times, extra = null) => watch(async () => {
    const cv = document.createElement("canvas"), play = st3Play({ world: wdModern(world), cast: [], shots: [{ secs: 9, from: cam }] }, { look });
    const stage = await st3Stage(cv, play, 90, 160);
    try { if (extra) await extra(stage.S); return times.map((t) => { stage.show(t); return cv.toDataURL(); }); } finally { stage.dispose(); }
  });
  const lands = [["smooth", { kit: "basic-world", seed: 11, size: 40, biome: "meadow", water: "lake", trees: 0.6, clouds: false, wind: "strong" }], ["blocky", { kit: "blocky-world", seed: 14, size: 40, biome: "forest", centre: "town", trees: 1 }]].filter(([, w]) => WD_KITS[w.kit]);

  await check("a 3D look is only plain values: what isn't known is dropped, nothing known is null, and a play has none unless one is given", () => {
    const a = st3StyleOf({ facets: true, rim: "#ABCDEF", rim_glow: 3, fps: 12, made: "gold", sky: "red", light: 9, seed: -7, wings: 1 }), none = st3StyleOf({ fps: 12, made: "gold" });
    const p = st3Play({ world: wdModern({ kit: "basic-world" }), cast: [], shots: [] });
    return (a.facets && a.rim === "#abcdef" && a.rim_glow === 1 && !a.fps && !a.made && !a.sky && a.light === 2 && a.seed === 7 && !("wings" in a) && none === null && !("look" in p) && st3StyleTime(null, 0.53) === 0.53 && Math.abs(st3StyleTime({ fps: 10 }, 0.53) - 0.5) < 1e-9) || show([a, none, p.look]);
  });

  await check("Low Poly Neon 3D and Papercraft on smooth and blocky lands: no shader error, the same twice, unlike the land as it is; Papercraft moves in whole pictures", async () => {
    const bad = [];
    for (const [name, world] of lands) {
      const plain = await pictures(world, null, [0.5, 0.5]), neon = await pictures(world, NEON, [0.5, 0.5]), paper = await pictures(world, PAPER, [0.51, 0.52, 0.51, 1.4]);
      if (plain.got[0] !== plain.got[1]) bad.push(`${name}: the plain land changes`);
      if (neon.got[0] !== neon.got[1] || neon.got[0] === plain.got[0] || neon.wrong.length) bad.push(`${name} neon: ${neon.got[0] === plain.got[0] ? "as plain" : ""} ${neon.wrong.join(" ")}`);
      if (paper.got[0] !== paper.got[2] || paper.got[0] !== paper.got[1] || paper.got[0] === plain.got[0] || paper.wrong.length) bad.push(`${name} paper: ${paper.got[0] !== paper.got[1] ? "not in steps" : ""} ${paper.wrong.join(" ")}`);
    }
    return lands.length === 0 || !bad.length || bad.join("; ");
  });

  await check("on stand-ins for a smooth, a blocky and a toy character (standard, plain and shiny materials), both looks draw without a shader error and change them", async () => {
    const world = lands[0]?.[1]; if (!world) return true;
    const figures = (S) => { const T = S.THREE, at = [[18, 22], [20, 22], [22, 22]];
      const parts = [new T.Mesh(new T.SphereGeometry(0.8, 24, 16), new T.MeshStandardMaterial({ color: "#c98a6b", roughness: 0.6 })), new T.Mesh(new T.BoxGeometry(1, 1.6, 0.6), new T.MeshLambertMaterial({ color: "#3d7be0" })),
        new T.Mesh(new T.CapsuleGeometry(0.5, 0.9, 6, 12), new T.MeshPhongMaterial({ color: "#f2c94c", shininess: 60 }))];
      parts.forEach((m, i) => { m.position.set(at[i][0], S.at?.(at[i][0], at[i][1]) + 1 || 6, at[i][1]); S.scene.add(m); });
      return parts; };
    const bad = [];
    for (const [nm, look] of [["neon", NEON], ["paper", PAPER]]) {
      const was = await pictures(world, null, [0.5], async (S) => { figures(S); }), got = await pictures(world, null, [0.5, 0.5], async (S) => { figures(S); await st3Styled(S, st3StyleOf(look)); });
      if (got.wrong.length || got.got[0] !== got.got[1] || got.got[0] === was.got[0]) bad.push(`${nm}: ${got.wrong.join(" ") || "same as without"}`);
    }
    return !bad.length || bad.join("; ");
  });

  await check("Papercraft on a land that already has a surface (felt): the land keeps its own, so no part has two grains", async () => {
    const world = lands[0]?.[1]; if (!world) return true;
    const r = await watch(async () => {
      const cv = document.createElement("canvas"), stage = await st3Stage(cv, st3Play({ world: wdModern({ ...world, surface: { made: "felt" } }), cast: [], shots: [{ secs: 9, from: cam }] }, { look: PAPER }), 90, 160);
      try { stage.show(0.5); const twice = []; stage.S.scene.traverse((o) => { if (!o.isMesh) return; for (const m of [].concat(o.material)) if ((m?.userData?.wdKeys || []).filter((k) => k.startsWith("wd-surface")).length > 1) twice.push(o.name || o.type); }); return twice; } finally { stage.dispose(); }
    });
    return (!r.got.length && !r.wrong.length) || show([r.got, r.wrong]);
  });

  // (2026-12-28) the last three: over the drawn picture (big pixels in few shades, a lamp, curtains) and the cast bobbing
  const BOX = { made: "card", facets: true, tint: "#b98a5a", tint_mix: 0.27, ink: 0.45, spot: 0.35, light: 1.05, sky: "#d8c3a0", fps: 15, seed: 5 };
  const SPRITE = { pixels: 60, shades: 4, ink: 0.5, light: 1.1, sky: "#6fb7ff", fps: 15, seed: 5 };
  const PUPPET = { made: "felt", curtain: "#8e1b24", bob: 0.5, spot: 0.6, tint: "#ffb070", tint_mix: 0.12, light: 0.9, sky: "#1a1010", fps: 15, seed: 5 };
  /** The picture as a viewer sees it: the 3D canvas and the canvas above it together. */
  const seen = (world, look, times) => watch(async () => {
    const cv = document.createElement("canvas"), stage = await st3Stage(cv, st3Play({ world: wdModern(world), cast: [], shots: [{ secs: 9, from: cam }] }, { look }), 90, 160);
    try { return times.map((t) => { stage.show(t); const out = document.createElement("canvas"); out.width = 90; out.height = 160; const g = out.getContext("2d"); g.drawImage(cv, 0, 0); g.drawImage(stage.sky, 0, 0); return out; }); } finally { stage.dispose(); }
  });

  await check("Cardboard Diorama, HD Pixel Sprite 3D and Hand Puppet Theater on smooth and blocky lands: no shader error, the same twice, unlike the land as it is; the pixel style is in big squares of few shades", async () => {
    const bad = [], url = (c) => c.toDataURL();
    for (const [name, world] of lands) {
      const plain = await seen(world, null, [0.5]);
      for (const [nm, look] of [["box", BOX], ["sprite", SPRITE], ["puppet", PUPPET]]) {
        const r = await seen(world, look, [0.51, 0.52]);
        if (r.wrong.length || url(r.got[0]) !== url(r.got[1]) || url(r.got[0]) === url(plain.got[0])) bad.push(`${name} ${nm}: ${r.wrong.join(" ") || "same as plain or not steady"}`);
        if (nm === "sprite") { const d = r.got[0].getContext("2d").getImageData(0, 0, 90, 160).data, col = (x) => Math.floor((x + 0.5) * Math.round(60 * 90 / 160) / 90), levels = new Set(); let blocks = true;
          for (let y = 0; y < 160; y++) for (let x = 0; x < 90; x++) { const i = (y * 90 + x) * 4; levels.add(d[i]); if (x > 0 && col(x) === col(x - 1) && Math.abs(d[i] - d[i - 4]) > 2) blocks = false; }
          if (!blocks || levels.size > 6) bad.push(`${name} sprite: ${blocks ? "" : "not in squares "}${levels.size} shades of red`); }
      }
    }
    return lands.length === 0 || !bad.length || bad.join("; ");
  });

  await check("bobbing: each of the cast goes up a little, to its own beat, worked out from the time alone; no bob leaves them where they stand", () => {
    const cast = () => [0, 1].map(() => ({ root: { position: { y: 2 } }, tall: 1.6 })), at = (look, t) => { const c = cast(); st3StyleBob(look, c, t); return c.map((a) => a.root.position.y); };
    const a = at(PUPPET, 0.3), b = at(PUPPET, 0.3), none = at({ ...PUPPET, bob: 0 }, 0.3);
    return (a[0] === b[0] && a[1] === b[1] && a.every((y) => y >= 2 && y < 2.2) && a[0] !== a[1] && none.every((y) => y === 2) && st3StyleOf({ bob: 3, pixels: 9000, shades: 1, curtain: "#ABC123" }).pixels === 480) || show([a, b, none]);
  });
}

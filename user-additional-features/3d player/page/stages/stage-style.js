// 3D scenes: a whole look laid over one (2026-12-28, owner: "five 3D styles in the video styles add-on … one general core hook that passes a style's plain
// settings to whatever draws the 3D scene"). The studio's scene drawing asks its add-ons for a look made for 3D scenes (scene-render/context.js,
// sceneAddOn3dLook) and gives it to the backdrop as plain values; here they become changes to the scene's materials, lights and sky, made once
// after the land and its cast are built. This file knows no style by name: only these values. Nothing saved is touched, and with no look
// the scene is drawn exactly as before. Every picture follows from the time and the look's seed: no Math.random, no clock. Names start with st3.
//
// look: {facets (flat faces), tint (a colour), tint_mix 0..1 (how far every colour goes towards it), pastel 0..1 (towards white), rim (a colour),
//   rim_glow 0..1 (a glowing edge round everything), ink 0..1 (a dark edge round everything, like a cut edge), grid (a colour), grid_glow 0..1
//   (glowing lines one block apart on what faces up), sky (a colour: the sky and the haze), light 0.2..2 (how bright the lamps and the sun are),
//   made (paper, card or felt: what everything is made of, unless it already has a surface), fps (0, 10 or 15: the scene moves on in whole
//   pictures), seed (a whole number); over the drawn picture (2026-12-28): pixels 60..480 (that many big square pixels down it), shades 2..32
//   (that many steps of each colour), spot 0..1 (dark round the edges, like one lamp on a stage), curtain (a colour: stage curtains at the
//   sides and the top), bob 0..1 (the cast bob up and down a little, like hand puppets)}

const ST3_STYLE_MADE = ["paper", "card", "felt"];
const st3Hex = (v) => (typeof v === "string" && /^#[0-9a-f]{6}$/i.test(v) ? v.toLowerCase() : null);
const st3Part = (v) => (typeof v === "number" && Number.isFinite(v) ? Math.min(1, Math.max(0, v)) : 0);
/** Only the values this file knows, each checked. Nothing it can use: null (the scene as it was). */
function st3StyleOf(raw) {
  if (!raw || typeof raw !== "object") return null;
  const o = {};
  if (raw.facets === true) o.facets = true;
  for (const k of ["tint", "rim", "grid", "sky", "curtain"]) { const c = st3Hex(raw[k]); if (c) o[k] = c; }
  for (const k of ["tint_mix", "pastel", "rim_glow", "ink", "grid_glow", "spot", "bob"]) { const v = st3Part(raw[k]); if (v > 0) o[k] = Math.round(v * 1000) / 1000; }
  if (!o.tint) delete o.tint_mix; if (!o.rim) delete o.rim_glow; if (!o.grid) delete o.grid_glow;
  if (typeof raw.light === "number" && Number.isFinite(raw.light) && raw.light !== 1) o.light = Math.round(Math.min(2, Math.max(0.2, raw.light)) * 100) / 100;
  if (ST3_STYLE_MADE.includes(raw.made)) o.made = raw.made;
  if (raw.fps === 10 || raw.fps === 15) o.fps = raw.fps;
  if (Number.isInteger(raw.pixels) && raw.pixels >= 60) o.pixels = Math.min(480, raw.pixels);
  if (Number.isInteger(raw.shades) && raw.shades >= 2 && raw.shades <= 32) o.shades = raw.shades;
  if (!Object.keys(o).length) return null;
  o.seed = Number.isInteger(raw.seed) ? Math.abs(raw.seed) % 100000 : 1;
  return o;
}
/** The moment a picture shows: on a grid of whole pictures when the look asks for it, else as it is. */
const st3StyleTime = (look, t) => (look?.fps ? Math.floor(t * look.fps + 1e-6) / look.fps : t);

const ST3_STYLE_HEAD_V = "varying vec3 st3W;";
const ST3_STYLE_V = "st3W = (inverse(viewMatrix) * mvPosition).xyz;";
const ST3_STYLE_HEAD_F = "varying vec3 st3W; uniform vec3 st3Tint, st3Rim, st3Grid; uniform float st3TintMix, st3Pastel, st3RimGlow, st3Ink, st3GridGlow, st3Shift;";
// after the colour and the bumps are known, before the light falls on them: the colours moved, the edges inked or lit, the lines on the floor
const ST3_STYLE_F = `{ vec3 st3V = normalize(vViewPosition); float st3Edge = pow(1. - abs(dot(normal, st3V)), 3.);
  diffuseColor.rgb = mix(diffuseColor.rgb, st3Tint, st3TintMix);
  diffuseColor.rgb = mix(diffuseColor.rgb, vec3(1.), st3Pastel * .55);
  diffuseColor.rgb *= 1. - st3Ink * smoothstep(.25, .7, st3Edge) * .8;
  totalEmissiveRadiance += st3Rim * st3RimGlow * st3Edge * 2.2;
  vec2 st3G = st3W.xz + st3Shift; vec2 st3L = abs(fract(st3G - .5) - .5) / max(fwidth(st3G), vec2(1e-4));
  float st3Line = 1. - min(min(st3L.x, st3L.y), 1.), st3Up = smoothstep(.8, .95, dot(normal, normalize((viewMatrix * vec4(0., 1., 0., 0.)).xyz)));
  totalEmissiveRadiance += st3Grid * st3GridGlow * st3Line * st3Up * 1.6; }`;

/** Lay a look over a built scene (S: the land as world-looks.js makes it, with its cast in it). Answers once a surface's maps are in. */
async function st3Styled(S, look) {
  if (!look) return;
  const THREE = S.THREE;
  if (look.made) await wdDress(THREE, S.scene, { made: look.made }, { keep: true, shift: (look.seed % 97) * 0.37 });   // (what has a surface keeps it: one grain, never two)
  const lin = (c) => new THREE.Color(c).convertSRGBToLinear(), shift = (look.seed % 97) * 0.173;
  const U = { st3Tint: { value: lin(look.tint || "#000000") }, st3Rim: { value: lin(look.rim || "#000000") }, st3Grid: { value: lin(look.grid || "#000000") },
    st3TintMix: { value: look.tint_mix || 0 }, st3Pastel: { value: look.pastel || 0 }, st3RimGlow: { value: look.rim_glow || 0 }, st3Ink: { value: look.ink || 0 }, st3GridGlow: { value: look.grid_glow || 0 }, st3Shift: { value: shift } };
  const shaded = look.tint_mix || look.pastel || look.rim_glow || look.ink || look.grid_glow, done = new WeakSet();
  const one = (m) => {
    if (!m || done.has(m) || !(m.isMeshStandardMaterial || m.isMeshLambertMaterial || m.isMeshPhongMaterial || m.isMeshToonMaterial)) return;   // (glowing, unlit parts stay: lamps and windows)
    done.add(m);
    if (look.facets && !m.flatShading) { m.flatShading = true; m.needsUpdate = true; }
    if (!shaded) return;
    const was = m.onBeforeCompile;
    m.onBeforeCompile = (sh, r) => { was?.call(m, sh, r); Object.assign(sh.uniforms, U);
      sh.vertexShader = ST3_STYLE_HEAD_V + "\n" + sh.vertexShader.replace("#include <project_vertex>", "#include <project_vertex>\n" + ST3_STYLE_V);
      sh.fragmentShader = ST3_STYLE_HEAD_F + "\n" + sh.fragmentShader.replace("#include <emissivemap_fragment>", "#include <emissivemap_fragment>\n" + ST3_STYLE_F); };
    wdKeyOn(m, "st3-style"); m.needsUpdate = true;
  };
  S.scene.traverse((o) => {
    if (o.isMesh && o.material) (Array.isArray(o.material) ? o.material : [o.material]).forEach(one);
    if (o.isLight && look.light) o.intensity *= look.light;
  });
  if (look.sky) { const c = new THREE.Color(look.sky); S.scene.background = c; S.scene.fog?.color.copy(c); }
}

/** The cast bob a little, each to its own beat, like hand puppets (after they stand: stand(t) puts them back each picture). */
function st3StyleBob(look, cast, t) {
  if (!look?.bob) return;
  cast.forEach((a, i) => { const k = (look.seed % 89) * 0.11 + i * 1.7; a.root.position.y += look.bob * 0.09 * (a.tall || 1.6) * Math.abs(Math.sin(t * 5.2 + k)); });
}
/** Over the drawn picture (on the canvas above it, sky, which the scene clears next time): big pixels in few shades, a lamp's light,
 *  curtains. canvas: the 3D picture, just drawn. → true when it drew. */
function st3StyleOver(look, canvas, sky, t) {
  if (!look || !(look.pixels || look.shades || look.spot || look.curtain)) return false;
  const W = sky.width, H = sky.height, g = sky.getContext("2d");
  if (look.pixels || look.shades) {
    const h = Math.min(H, look.pixels || H), w = Math.max(1, Math.round(h * W / H)), small = st3Small(w, h), q = small.getContext("2d", { willReadFrequently: true });
    const f = (look.seed % 7) / 7;   // (the grid moved by part of a pixel: Variation)
    q.imageSmoothingEnabled = true; q.clearRect(0, 0, w, h); q.drawImage(canvas, -f, -f, w + 1, h + 1); q.drawImage(sky, -f, -f, w + 1, h + 1);   // (what is already above: rain, a shot leaving)
    if (look.shades) { const d = q.getImageData(0, 0, w, h), n = look.shades - 1; for (let i = 0; i < d.data.length; i += 4) for (let c = 0; c < 3; c++) d.data[i + c] = Math.round(Math.round(d.data[i + c] / 255 * n) / n * 255); q.putImageData(d, 0, 0); }
    g.save(); g.clearRect(0, 0, W, H); g.imageSmoothingEnabled = false; g.drawImage(small, 0, 0, W, H); g.restore();
  }
  if (look.spot) { const r = g.createRadialGradient(W / 2, H * 0.45, Math.min(W, H) * 0.2, W / 2, H * 0.45, Math.hypot(W, H) * 0.6); r.addColorStop(0, "rgba(0,0,0,0)"); r.addColorStop(1, `rgba(0,0,0,${0.85 * look.spot})`); g.fillStyle = r; g.fillRect(0, 0, W, H); }
  if (look.curtain) st3Curtains(g, W, H, look.curtain, look.seed);
  return true;
}
const ST3_SMALL = {};
const st3Small = (w, h) => { const c = (ST3_SMALL.c ||= document.createElement("canvas")); if (c.width !== w) c.width = w; if (c.height !== h) c.height = h; return c; };
/** Stage curtains: two drapes with folds at the sides, a scalloped top and the stage's front edge below (still: they don't move). */
function st3Curtains(g, W, H, colour, seed) {
  const side = W * 0.11, top = H * 0.08, fold = Math.max(6, W / 48), folds = g.createPattern(st3Fold(fold * 2), "repeat-x"), scallop = W / 20;
  const drape = (x0, x1) => { g.fillStyle = colour; g.fillRect(x0, 0, x1 - x0, H); g.save(); g.translate((seed % 13) * fold / 13, 0); g.fillStyle = folds; g.fillRect(x0 - fold * 2, 0, x1 - x0 + fold * 2, H); g.restore(); };
  g.save(); g.beginPath(); g.rect(0, 0, side, H); g.rect(W - side, 0, side, H); g.clip(); drape(0, side); drape(W - side, W); g.restore();
  for (const [shade, dy] of [["rgba(0,0,0,.35)", 0.04], [colour, 0]]) { g.fillStyle = shade; g.fillRect(0, 0, W, top); for (let x = 0; x < W; x += scallop * 2) { g.beginPath(); g.arc(x + scallop, top * (1 + dy), scallop, 0, Math.PI); g.fill(); } }
  g.fillStyle = "rgba(20,10,5,.85)"; g.fillRect(0, H * 0.94, W, H * 0.06);
}
const st3Fold = (w) => { const c = document.createElement("canvas"); c.width = Math.max(2, Math.round(w)); c.height = 1; const q = c.getContext("2d"), lg = q.createLinearGradient(0, 0, c.width, 0);
  lg.addColorStop(0, "rgba(0,0,0,0)"); lg.addColorStop(0.5, "rgba(0,0,0,.45)"); lg.addColorStop(1, "rgba(0,0,0,0)"); q.fillStyle = lg; q.fillRect(0, 0, c.width, 1); return c; };

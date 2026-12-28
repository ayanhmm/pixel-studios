// Test part of the `video_styles` group: node video_styles.mjs
// The studio's whole scene drawing (static/js/scene-render) and the add-on's page code run for real in node, on the
// studio's own Story card template: with the add-on and no style (or None) a scene is the same text as without the
// add-on; a style's look sits over the pictures and under the words; its movement jumps in whole frames while the
// captions stay smooth; the same scene drawn twice is the same; and nothing in the add-on uses chance or the clock.
import fs from "fs"; import vm from "vm"; import path from "path"; import assert from "assert"; import { fileURLToPath } from "url";

const here = path.dirname(fileURLToPath(import.meta.url)), addon = path.join(here, "../.."), root = path.join(addon, "../.."), studio = path.join(root, "static/js");
const res = path.join(root, "src/main/resources/templates"), styles = path.join(addon, "user-accessible-functionalities");
const styleDirs = () => fs.readdirSync(styles).filter((d) => fs.statSync(path.join(styles, d)).isDirectory()).sort();
const blocks = {};
for (const k of fs.readdirSync(path.join(res, "blocks"))) for (const f of fs.readdirSync(path.join(res, "blocks", k))) { const b = JSON.parse(fs.readFileSync(path.join(res, "blocks", k, f), "utf8")); blocks[b.id] = b; }
const story = JSON.parse(fs.readFileSync(path.join(res, "templates/story-card.json"), "utf8")).slots;
const manifest = (d) => JSON.parse(fs.readFileSync(path.join(styles, d, "addon.json"), "utf8"));
const SCENE_FILES = ["frame-steps", "context", "timing", "background", "lip-sync", "characters", "things", "text-and-camera", "html", "blend", "moves"];

// A page with the studio's scene drawing, and (with) the add-on and its styles listed as the studio lists add-ons.
// with3d (2026-12-28): the 3D player is in the list of add-ons too, and draws a 3D scene as a box that shows the look it was given.
function page(withAddOn, only = null, with3d = false) {
  const c = { console, Intl, Math, JSON, Number, String, Object, Array, Set, Map, isFinite, setTimeout: () => 0, S: { addons: [] }, ADDONS: {},
    blockOf: (id) => blocks[id] || null, imageOf: () => null, morphFilter: () => "", facesMirror: () => false, fitOf: () => null, lottieOf: () => "", addOn: (id) => (with3d && id === "3d-player" ? { backdrop: (scene, o) => `<div class="ps3d-land" data-look='${JSON.stringify(o.look || null)}'></div>` } : null), bgMotionHtml: () => "", morphLayers: () => "", MAX_THINGS: 6,
    fontOf: () => ({ css: "Georgia", weight: 700 }), watermarks: () => [] };
  vm.createContext(c);
  const load = (f) => vm.runInContext(fs.readFileSync(f, "utf8"), c, { filename: f });
  vm.runInContext(`const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));`, c);
  for (const f of SCENE_FILES) load(path.join(studio, "scene-render", f + ".js"));
  if (withAddOn) {
    const top = JSON.parse(fs.readFileSync(path.join(addon, "addon.json"), "utf8"));
    for (const f of top.scripts.filter((f) => !/catalog-tab/.test(f))) load(path.join(addon, f));   // (the page's windows need the studio's dialogs)
    for (const d of styleDirs().filter((d) => !only || only.includes(d))) {
      const m = manifest(d);
      for (const f of m.scripts) load(path.join(styles, d, f));
      c.S.addons.push({ id: m.id, name: m.name, what: m.what, order: m.order, video_style: m.video_style });
    }
    if (with3d) c.S.addons.push({ id: "3d-player", name: "3D player" });
  }
  return new Proxy(c, { get: (t, k) => (typeof k === "string" && /^[A-Za-z_$][\w$]*$/.test(k) ? vm.runInContext(k, t) : t[k]) });
}
const CONTENT = { text: "The end of the line", narration: "one two three four five six", chars: [], things: [], place: "" };
// a scene's HTML with its random name taken out (it only keeps two scenes on one page apart)
const draw = (P, settings = {}, content = CONTENT) => { const d = P.sceneDoc(story, settings, content, { duration: 4 }); return { ...d, html: d.html.replace(/ps[a-z0-9]{7}/g, "psX") }; };
const styled = (P, id, set = {}) => ({ video_style: { id, settings: P.vstSettings(P.vstOf(id), set), seed: P.vstSeed("v1", "s1", 1) } });

const plain = page(false), P = page(true);
const before = draw(plain).html;
assert(before.length > 2000 && before.includes('class="ps-scene"'), "a scene is drawn in node");
// ---- no style: the same text as without the add-on
assert.strictEqual(draw(P).html, before, "with the add-on and no style, a scene is drawn as before");
assert.strictEqual(draw(P, { video_style: { id: "no-such-style", settings: {} } }).html, before, "a style that isn't here draws nothing");
assert.strictEqual(P.sceneAddOnFrames({}), 0, "no style: smooth");
assert.ok(!/steps\(/.test(before), "no style: no stepped timing");

// ---- the styles: listed from their addon.json, in their order, with plain settings
const list = P.vstList();
assert.strictEqual(JSON.stringify(list.map((s) => s.id)), JSON.stringify(styleDirs().map((d) => manifest(d)).filter((m) => m.video_style.works !== "3d").sort((a, b) => a.order - b.order).map((m) => m.id)), "every style folder is listed, in its order (without the 3D player, not the ones for 3D scenes)");
for (const s of list) {
  assert.ok(["any", "artwork"].includes(s.works), `${s.id}: says where it works`);
  assert.ok(s.settings.length >= 3 && s.settings.every((x) => x.help), `${s.id}: a few settings, each with hover help`);
  assert.ok(s.settings.some((x) => x.key === "variation") && s.settings.some((x) => x.key === "movement"), `${s.id}: Variation and Movement are visible settings`);
  assert.ok(s.creation_style?.title && s.creation_style?.text, `${s.id}: a Creation style card for agents`);
  for (const x of s.settings) assert.ok(x.type !== "number" || (x.default >= x.min && x.default <= x.max), `${s.id}.${x.key}: its default is in its range`);
}

// ---- a style's look: over the pictures, under the big text and captions; the same twice
for (const s of list) {
  const a = draw(P, styled(P, s.id)), b = draw(P, styled(P, s.id));
  assert.strictEqual(a.html, b.html, `${s.id}: the same scene drawn twice is the same`);
  const h = a.html, look = h.indexOf('class="vst-look"'), ov = h.indexOf('<div class="ov"'), cam = h.indexOf('<div class="cam"');
  assert.ok(cam > 0 && look > cam && look < ov, `${s.id}: its look sits after the pictures and before the big text`);
  assert.ok(h.includes(`ps-scene vst-${s.id}`), `${s.id}: names itself on the scene`);
  // movement in whole frames: the background's zoom is stepped; the captions' words are not
  const fps = P.vstMovement(P.vstSettings(s, {}).movement);
  assert.ok(fps === 10 || fps === 15, `${s.id}: jumps 10 or 15 times a second by default`);
  assert.strictEqual(P.sceneAddOnFrames(styled(P, s.id)), fps, `${s.id}: asks for its frame rate`);
  assert.ok(/steps\(\d+, jump-end\)/.test(h), `${s.id}: stepped movement`);
  const caps = h.match(/<div class="cap[^"]*"[\s\S]*$/)?.[0] || "";
  assert.ok(caps && !/steps\(/.test(caps.split('<div class="tr"')[0]), `${s.id}: the captions keep smooth timing`);
  // Smooth: the look stays, and the scene's own movement is as without a style (only the look's own loops step)
  const smooth = draw(P, styled(P, s.id, { movement: "Smooth" })).html;
  assert.ok(smooth.includes('class="vst-look"'), `${s.id}: Smooth still has its look`);
  assert.strictEqual(P.sceneAddOnFrames(styled(P, s.id, { movement: "Smooth" })), 0, `${s.id}: Smooth asks for no frame rate`);
  const ownKf = (x) => [...x.matchAll(/@keyframes (psX-(?!vst-)[\w-]+)\{/g)].map((m) => m[1]);
  assert.ok(ownKf(smooth).length && !/@keyframes psX-(?!vst-)[\w-]+\{[^@]*jump-end/.test(smooth), `${s.id}: Smooth leaves the scene's own keyframes smooth`);
  // a different Variation gives other grain
  const other = { video_style: { id: s.id, settings: P.vstSettings(s, { variation: 7 }), seed: P.vstSeed("v1", "s1", 7) } };
  const cast = { ...CONTENT, chars: ["a.png"] };   // (the whiteboard's hand moves only when there is someone to draw)
  assert.notStrictEqual(draw(P, other, cast).html, draw(P, styled(P, s.id), cast).html, `${s.id}: another Variation looks different`);
}

// ---- what some styles promise, in the scene they draw
{
  const h = (id, set = {}) => draw(P, styled(P, id, set)).html;
  // a look's own @keyframes reach the scene's CSS (they are written with the rest)
  for (const [id, nm] of [["silent-film", "sf-grain"], ["paper-cutout-puppet", "pc-wobble"], ["whiteboard-explainer", "wb-pen"]]) assert.ok(h(id).includes(`@keyframes psX-vst-${nm}{`), `${id}: its keyframes are in the scene`);
  const px = h("pixel-art");
  assert.strictEqual((px.match(/primitiveUnits="objectBoundingBox"/g) || []).length, 3, "Pixel Art: one filter each for wide, square and tall pictures, sized in parts of the picture");
  assert.ok(/@container \(aspect-ratio < 0\.8\)/.test(px), "Pixel Art: the scene's frame picks the tall one");
  assert.notStrictEqual(h("pixel-art", { pixels: 60 }), px, "Pixel Art: Pixels down the picture changes the squares");
  // (2026-12-27, seen in a browser: a cover in the board's colour was a white box) each picture is cut away and uncovered
  const two = { ...CONTENT, chars: ["a.png"], things: ["b.png"] }, wbOf = (set, dur) => P.sceneDoc(story, styled(P, "whiteboard-explainer", set), two, { duration: dur }).html.replace(/ps[a-z0-9]{7}/g, "psX");
  const wb = wbOf({ start: 1, draw_time: 2, overlap: 50 }, 10);
  assert.ok(/psX-vst-wb-draw0 2s steps\(30, jump-end\) 1s both/.test(wb), "Whiteboard: the first character is drawn from second 1 for 2 seconds, in 15 steps a second");
  assert.ok(/psX-vst-wb-draw1 2s steps\(30, jump-end\) 2s both/.test(wb), "Whiteboard: the next starts half way through (Overlap 50%)");
  assert.ok(/\.c0>\*\{clip-path:inset\(/.test(wb) && /@property --psX-wb0\{/.test(wb), "Whiteboard: the picture is cut away, not covered");
  { const m = [...wbOf({ start: 1, draw_time: 4 }, 6).matchAll(/vst-wb-draw\d ([\d.]+)s [^)]*\) ([\d.]+)s both/g)]; assert.ok(m.length === 2 && Number(m[1][1]) + Number(m[1][2]) <= 4.6, "Whiteboard: a short scene is drawn by three quarters of it: " + m.map((x) => x[0])); }
  assert.ok(!/vst-wb-draw\d \d/.test(wbOf({ reveal: false }, 10)), "Whiteboard: Draw while you watch off: nothing is cut away");
  assert.ok(/\.c>\*\{opacity:0\}/.test(h("stick-figure-story")) && /\.c0::after\{background-image:url\("data:image\/svg\+xml/.test(h("stick-figure-story")), "Stick figures: the character's picture is hidden and a figure drawn in its box");
  assert.ok(/vst-stick-walk0/.test(h("stick-figure-story", { swing: true })), "Stick figures: Swing arms and legs steps through poses");
  assert.ok(/\.bg\{background:[^}]*#f4f1ea!important/.test(h("minimal-counter-story")), "Minimal Counter Story: the background becomes its plain colour");
  assert.ok(/feFuncR type="discrete"/.test(h("limited-animation")) && !/feFuncR/.test(h("limited-animation", { bands: 9 })), "Limited Animation: colour bands, none at 9");
  const dpg = h("dark-pixel-grunge");
  assert.ok((dpg.match(/primitiveUnits="objectBoundingBox"/g) || []).length === 3 && /psX-vst-dpg-tall/.test(dpg) && /@keyframes psX-vst-dpg-grime\{/.test(dpg), "Dark Pixel Grunge: the shared pixels (its own filter names) and grime that moves each frame");
  assert.ok(!/vst-dpg-grime/.test(h("dark-pixel-grunge", { grime: 0 })), "Dark Pixel Grunge: no grime at 0");
  { const c = h("colored-shadow-puppetry"); assert.ok(/\.c0\{filter:brightness\(0\) invert\(\.5\) sepia\(1\)[^}]*mix-blend-mode:multiply/.test(c) && /@keyframes psX-vst-csp-lamp\{/.test(c), "Shadow Puppetry: each puppet a see-through colour, and the lamp flickers"); }
  assert.ok(!/vst-csp-lamp/.test(h("colored-shadow-puppetry", { flicker: 0 })), "Shadow Puppetry: no flicker at 0");
  { const m = h("stop-motion-play"); assert.ok(/@keyframes psX-vst-smp-shift\{/.test(m) && /\.c0\{rotate:-?[\d.]+deg\}/.test(m) && /vst-smp-surface/.test(m), "Stop Motion: the frame shifts, pieces stand crooked, the clay shows"); }
  assert.ok(!/vst-smp-shift|vst-smp-surface|rotate:/.test(h("stop-motion-play", { jitter: 0, tilt: 0, surface: "None" })), "Stop Motion: all off at 0 and None");
  { const w = h("woodcut-print"); assert.ok(/<filter id="psX-vst-wc-ink"/.test(w) && /tableValues="0\.11[0-9]* 0\.[0-9]+ 0\.93[0-9]*"/.test(w) && !/vst-wc-second/.test(w), "Woodcut: three shades, ink to paper, no second ink by default"); }
  assert.ok(/vst-wc-second/.test(h("woodcut-print", { second_ink: true })) && !/vst-wc-lines/.test(h("woodcut-print", { lines: 0 })), "Woodcut: second ink when on, no carved lines at 0");
  { const a = (h("sketch-note").match(/vst-sn-boil\d/g) || []).length, b = /vst-sn-boil/.test(h("sketch-note", { boil: 0 })); assert.ok(a >= 6 && !b, "Sketch Note: three wobble filters, none at 0: " + a + " " + b); }
}

// ---- found by looking at them (2026-12-27): what can't be read or made out
{
  const h = (id, set = {}) => draw(P, styled(P, id, set)).html;
  for (const id of ["minimal-counter-story", "stick-figure-story", "sketch-note", "whiteboard-explainer", "woodcut-print"]) assert.ok(/\.cap\{text-shadow:0 0 \.05em #000/.test(h(id)), `${id}: a light look's captions have a dark edge`);
  // a 3D scene is the background, with its people in it: no style may take it away
  for (const id of ["minimal-counter-story", "stick-figure-story", "whiteboard-explainer", "colored-shadow-puppetry"]) {
    const x = P.sceneDoc(story, styled(P, id), { ...CONTENT, stage3d: "scene.json" }, { duration: 4 }).html;
    assert.ok(/\.bg\{[^}]*opacity:0\.75/.test(x) && !/\.bg>\*[^}]*visibility:hidden/.test(x), `${id}: a 3D scene stays to be seen`);
  }
  assert.strictEqual(P.vstLevels(2).split(" ").every((x) => Number(x) > 0.05 && Number(x) < 0.95), true, "few shades: none is pushed to black or full colour: " + P.vstLevels(2));
  assert.ok(/vst-sn-pencil/.test(h("sketch-note")) && /mode="color-dodge"/.test(h("sketch-note")), "Sketch Note: lines from the picture, not only more contrast");
  assert.ok(!/\.cam\{filter:url\(#psX-vst-wc-ink\)/.test(h("woodcut-print", { second_ink: true })) && /\.cam\{filter:url\(#psX-vst-wc-ink\)/.test(h("woodcut-print")), "Woodcut: with a second ink no filter lies over the whole picture (it would print it in the first ink)");
  assert.ok(/slope="60"/.test(h("dark-pixel-grunge")), "pixels are made solid again, so a small preview isn't dark");
}

// ---- frame steps: the grid and the keyframes
{
  const st = P.frameSteps({ frames: "0%{opacity:0}40%{opacity:.5}to{opacity:1}", dur: 1.03, delay: 0.21, fps: 10 });
  assert.strictEqual(Number(st.dur.toFixed(3)), 1, "length on the frame grid");
  assert.strictEqual(Number(st.delay.toFixed(3)), 0.2, "start on the frame grid");
  assert.ok(st.frames.startsWith("0%{opacity:0;animation-timing-function:steps(4, jump-end)}40%"), st.frames);
  const merged = P.frameSteps({ frames: "55%{a:1}56%{a:2}", dur: 1, fps: 15 });
  assert.ok(/^53.3333%\{a:1;a:2;/.test(merged.frames) && merged.easing === "steps(8, jump-end)", "two keyframes on one frame: the later wins: " + merged.frames);
  assert.ok(P.frameSteps({ frames: "from{x:1}to{x:2}", dur: 1, delay: -0.34, fps: 15, neg: true }).delay < 0, "an animation already under way keeps its negative start");
}

// ---- which style a scene has
{
  const pr = { video_style: "paper-cutout-puppet", video_style_settings: { edges: 10 } }, v = { video_style: "silent-film" };
  assert.deepStrictEqual(JSON.parse(JSON.stringify(P.vstPicked(pr, {}, {}))), { id: "paper-cutout-puppet", settings: { edges: 10 } }, "the project's");
  assert.strictEqual(P.vstPicked(pr, v, {}).id, "silent-film", "the video's wins");
  assert.strictEqual(P.vstPicked(pr, v, { video_style: "none" }), null, "None on a scene turns it off");
  assert.strictEqual(P.vstPicked(pr, { video_style: "" }, {}).id, "paper-cutout-puppet", "empty follows the level above");
  assert.strictEqual(P.vstPicked(null, null, null), null, "nothing: no style");
  const tp = { video_style: "paper-cutout-puppet" };
  assert.strictEqual(P.vstPicked(pr, v, {}, tp).id, "paper-cutout-puppet", "the template's comes before the video's");
  assert.strictEqual(P.vstPicked(pr, v, { video_style: "silent-film" }, tp).id, "silent-film", "the scene's own comes before its template's");
  assert.strictEqual(P.vstPicked(pr, v, {}, { video_style: "none" }), null, "None on a template turns it off for its scenes");
  // the template editor's preview: the draft's own, else what it follows
  const d = P.vstForDraft({ video_style: "", video_style_settings: {} }, [tp, v, pr], ["v1", "s1"]);
  assert.ok(d.id === "paper-cutout-puppet" && d.seed === P.vstSeed("v1", "s1", d.settings.variation), "a scene's draft follows its template");
  assert.strictEqual(P.vstForDraft({ video_style: "none" }, [tp, v, pr], ["v1", "s1"]), null, "a draft set to None has no style");
  assert.strictEqual(P.vstForDraft({ video_style: "silent-film", video_style_settings: { grain: 0 } }, [], []).settings.grain, 0, "a template's draft on its own page");
  const s = P.vstOf("silent-film"), set = P.vstSettings(s, { grain: 500, tone: "Purple", scratches: "on", wings: 3 });
  assert.ok(set.grain === 100 && set.tone === "Grey" && set.scratches === true && !("wings" in set), "settings are checked: " + JSON.stringify(set));
  assert.strictEqual(P.vstSeed("a", "b", 1), P.vstSeed("a", "b", 1), "a seed is fixed");
}

// ---- one style folder gone: the other still works, nothing breaks
{
  const one = page(true, ["silent film"]);
  assert.strictEqual(JSON.stringify(one.vstList().map((s) => s.id)), '["silent-film"]', "only the style that's there is listed");
  assert.strictEqual(draw(one, styled(P, "paper-cutout-puppet")).html, before, "a scene with a style that's gone is drawn as before");
  assert.ok(draw(one, styled(P, "silent-film")).html.includes("vst-look"));
}

// ---- (2026-12-28) styles made for 3D scenes: listed only with the 3D player; plain values to what draws the 3D scene; nothing else changes
{
  const P3 = page(true, null, true), ids3d = styleDirs().map(manifest).filter((m) => m.video_style.works === "3d").map((m) => m.id);
  assert.ok(ids3d.includes("low-poly-neon-3d") && ids3d.includes("papercraft"), "Low Poly Neon 3D and Papercraft are there");   // (and the three after them: below)
  const all3 = P3.vstList();
  assert.strictEqual(all3.length, list.length + ids3d.length, "with the 3D player, the styles for 3D scenes are listed too");
  const plain3 = P3.sceneDoc(story, {}, CONTENT, { duration: 4 }).html.replace(/ps[a-z0-9]{7}/g, "psX");
  assert.strictEqual(plain3, before, "with the 3D player and no style, a scene is as before");
  const land = { ...CONTENT, stage3d: { world: {}, cast: [], shots: [] } }, at3 = (set, content) => P3.sceneDoc(story, set, content, { duration: 4 }).html.replace(/ps[a-z0-9]{7}/g, "psX");
  const plainLand = at3({}, land);
  assert.ok(/data-look='null'/.test(plainLand), "a 3D scene with no style gets no look");
  const st3 = (id, set = {}, v = 1) => ({ video_style: { id, settings: P3.vstSettings(P3.vstOf(id), { ...set, variation: v }), seed: P3.vstSeed("v1", "s1", v) } });
  for (const id of ids3d) {
    const s = P3.vstOf(id);
    assert.ok(s && s.works === "3d" && s.settings.some((x) => x.key === "variation") && s.settings.some((x) => x.key === "movement") && s.creation_style?.title, `${id}: listed, for 3D scenes, with Movement, Variation and a Creation style card`);
    assert.ok(s.settings.every((x) => x.help && (x.type !== "number" || (x.default >= x.min && x.default <= x.max))), `${id}: every setting has help and a default in range`);
    // no 3D scene: nothing changes at all, not even the movement
    assert.strictEqual(draw(P3, st3(id)).html, before, `${id}: on a scene without a 3D scene, nothing changes`);
    assert.strictEqual(P3.sceneAddOnFrames(st3(id, { movement: "10 a second" }), CONTENT), 0, `${id}: no 3D scene, no steps`);
    assert.strictEqual(P3.sceneAddOn3dLook(st3(id), CONTENT), null, `${id}: no 3D scene, no look`);
    // a 3D scene: its plain values reach what draws it, the same twice; another Variation, another seed
    const a = at3(st3(id), land), b = at3(st3(id), land), look = JSON.parse(a.match(/data-look='([^']*)'/)[1]);
    assert.ok(a === b && look && Object.values(look).every((v) => ["number", "string", "boolean"].includes(typeof v)), `${id}: plain values, the same twice: ` + JSON.stringify(look));
    assert.strictEqual(look.seed, P3.vstSeed("v1", "s1", 1), `${id}: the seed goes with it`);
    assert.notStrictEqual(at3(st3(id, {}, 7), land), a, `${id}: another Variation, another look`);
    const fps = P3.vstMovement(P3.vstSettings(s, {}).movement);
    assert.strictEqual(look.fps || 0, fps, `${id}: the 3D scene moves in the same steps as the rest`);
    assert.strictEqual(P3.sceneAddOnFrames(st3(id, { movement: "10 a second" }), land), 10, `${id}: with a 3D scene, the steps it asks for`);
    assert.ok(!/class="vst-look"/.test(a), `${id}: no second filter or grain over the pictures (the 3D scene has the look)`);
    // None on the scene: as before
    assert.strictEqual(at3({ video_style: null }, land), plainLand, `${id}: None brings the 3D scene back as it was`);
  }
  const neon = JSON.parse(at3(st3("low-poly-neon-3d"), land).match(/data-look='([^']*)'/)[1]), paper = JSON.parse(at3(st3("papercraft"), land).match(/data-look='([^']*)'/)[1]);
  assert.ok(neon.facets === true && neon.rim === "#29e3ff" && neon.grid === "#ff3fb4" && neon.rim_glow > 0 && neon.tint_mix > 0 && !neon.made && !neon.fps, "Low Poly Neon 3D: flat faces, neon edges and floor lines, darker, smooth: " + JSON.stringify(neon));
  assert.ok(!("grid" in JSON.parse(at3(st3("low-poly-neon-3d", { grid: false }), land).match(/data-look='([^']*)'/)[1])), "Low Poly Neon 3D: no floor lines when off");
  assert.ok(paper.made === "paper" && paper.fps === 15 && paper.ink > 0 && paper.pastel > 0 && paper.sky === "#efe6d4", "Papercraft: paper, 15 a second, cut edges, soft colours: " + JSON.stringify(paper));
  assert.strictEqual(JSON.parse(at3(st3("papercraft", { paper: "Card" }), land).match(/data-look='([^']*)'/)[1]).made, "card", "Papercraft: card");
  const lookOf = (id, set) => JSON.parse(at3(st3(id, set), land).match(/data-look='([^']*)'/)[1]);
  assert.ok(ids3d.length === 5 && ["cardboard-diorama", "hd-pixel-sprite-3d", "hand-puppet-theater"].every((id) => ids3d.includes(id)), "all five styles for 3D scenes are there");
  const box = lookOf("cardboard-diorama"), sprite = lookOf("hd-pixel-sprite-3d"), puppet = lookOf("hand-puppet-theater");
  assert.ok(box.made === "card" && box.tint === "#b98a5a" && box.tint_mix > 0 && box.ink > 0 && box.spot > 0 && box.fps === 15, "Cardboard Diorama: card, pulled to brown, cut edges, a lamp: " + JSON.stringify(box));
  assert.ok(sprite.pixels === 240 && sprite.shades === 8 && sprite.ink > 0 && !sprite.made && !sprite.facets && sprite.fps === 15, "HD Pixel Sprite 3D: big pixels and few shades, made once by the 3D player: " + JSON.stringify(sprite));
  assert.ok(puppet.made === "felt" && puppet.curtain === "#8e1b24" && puppet.bob > 0 && puppet.spot > 0 && puppet.fps === 15, "Hand Puppet Theater: felt, curtains, bobbing, a stage lamp: " + JSON.stringify(puppet));
  const bare = lookOf("hand-puppet-theater", { curtains: false, felt: false });
  assert.ok(!("curtain" in bare) && !("made" in bare), "Hand Puppet Theater: no curtains and no felt when off");
  // only plain values pass: anything else is dropped by the studio
  assert.deepStrictEqual(JSON.parse(JSON.stringify(P3.scenePlainLook({ a: 1, B: 2, c: { d: 1 }, e: "x".repeat(41), f: true, g: NaN }))), { a: 1, f: true }, "the studio passes only small names and plain values");
  // the 3D player gone: they aren't listed, and a scene with one is drawn as before (its saved choice is kept, not applied)
  const P0 = page(true, null, false);
  assert.ok(!P0.vstList().some((s) => ids3d.includes(s.id)) && !P0.vstOf("papercraft"), "without the 3D player, the styles for 3D scenes aren't listed");
  assert.strictEqual(draw(P0, st3("papercraft"), land).html, draw(P0, {}, land).html, "without the 3D player, a scene with one is drawn as before");
}

// ---- no chance, no clock: the add-on's code never uses Math.random, Date or performance
const files = [];
const walk = (d) => { for (const f of fs.readdirSync(d)) { const p = path.join(d, f); if (fs.statSync(p).isDirectory()) { if (f !== "test") walk(p); } else if (f.endsWith(".js")) files.push(p); } };
walk(addon);
for (const f of files) assert.ok(!/Math\.random|Date\.now|new Date|performance\.now/.test(fs.readFileSync(f, "utf8")), `${path.relative(addon, f)}: no chance or clock`);
for (const f of files) assert.ok(fs.readFileSync(f, "utf8").split("\n").length <= 300, `${path.relative(addon, f)}: under 300 lines`);
console.log("video styles: ok");

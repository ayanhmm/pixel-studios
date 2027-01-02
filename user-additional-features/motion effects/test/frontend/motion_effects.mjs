// Test part of the `motion_effects` group: node motion_effects.mjs
// The add-on's own page code (the timing core, the shapes, the four effects) and the studio's scene drawing of big text,
// captions and cast paths (static/js/scene-render), run for real in node: every frame comes from its time alone (the
// same scene drawn twice is the same text), Hindi letters stay whole, each effect does what it says, and with every
// effect at None (or the add-on missing) a scene is drawn exactly as without the add-on.
import fs from "fs"; import vm from "vm"; import path from "path"; import assert from "assert"; import { fileURLToPath } from "url";

const here = path.dirname(fileURLToPath(import.meta.url)), addon = path.join(here, "../.."), root = path.join(addon, "../.."), studio = path.join(root, "static/js");
const fx = path.join(addon, "user-accessible-functionalities");
const fxDirs = () => fs.readdirSync(fx).filter((d) => fs.statSync(path.join(fx, d)).isDirectory()).sort();   // (each effect's folder; not the README)
const load = (ctx, f) => vm.runInContext(fs.readFileSync(f, "utf8"), ctx, { filename: f });
// (2027-01-02) The studio's list of add-ons as the page gets it (AddOnData.out): each effect's id, name, what it does and order,
// from its addon.json: where the effects' names and order come from now.
const listed = () => fxDirs().map((d) => JSON.parse(fs.readFileSync(path.join(fx, d, "addon.json"), "utf8"))).map((m) => ({ id: m.id, name: m.name, what: m.what, ...(Number.isFinite(m.order) ? { order: m.order } : {}) }));
// A page with the studio's scene drawing of text and cast paths, and (with) the add-on and its effects.
function page(withAddOn) {
  const c = { console, Intl, Math, JSON, Number, String, Object, Array, Set, Map, isFinite, S: { addons: withAddOn ? listed() : [] }, ADDONS: {},
    EASES: { linear: "linear", springy: "cubic-bezier(.34,1.56,.64,1)", gentle: "ease-in-out", snappy: "cubic-bezier(.7,0,.2,1)" }, CAST_ENTER: {}, CAST_EXIT: {} };
  vm.createContext(c);
  vm.runInContext(`const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));`, c);
  load(c, path.join(studio, "scene-render/blend.js"));
  load(c, path.join(studio, "scene-render/text-and-camera.js"));
  load(c, path.join(studio, "scene-render/context.js"));
  if (withAddOn) {
    for (const f of ["core/timing.js", "core/geometry.js", "core/registry.js", "page/motion-effects.js"]) load(c, path.join(addon, f));
    for (const d of fxDirs()) for (const f of JSON.parse(fs.readFileSync(path.join(fx, d, "addon.json"), "utf8")).scripts) load(c, path.join(fx, d, f));
  }
  return new Proxy(c, { get: (t, k) => (typeof k === "string" && /^[A-Za-z_$][\w$]*$/.test(k) ? vm.runInContext(k, t) : t[k]) });   // (its consts and functions by name)
}
// A scene's drawing context, as sceneCtx makes it (the parts big text and captions use).
function sceneCtx(c, settings, { text = "Make it move", motion = "fade", cap = "words", words } = {}) {
  const kf = [], id = "psT";
  const said = words || ["one", "two", "three", "four", "five", "six", "seven"].map((w, i) => ({ word: w, start: 0.4 + i * 0.4, end: 0.8 + i * 0.4 }));
  const val = (k, key) => settings[k]?.[key] ?? ({ colour: "#ffffff", highlight: "#ffcc00", fill: "#ff0", font: "x", position: "bottom", delay: 0.3, size: 6, speed: 18 })[key];
  const num = (k, key, d) => { const v = Number(val(k, key)); return Number.isFinite(v) ? v : d; };
  const A = (name, frames, dur, delay = 0, o = {}) => { const nm = `${id}-${name}`; kf.push(`@keyframes ${nm}{${frames}}`); return `${nm} ${Math.max(0.01, dur).toFixed(3)}s ${o.easing || "ease-in-out"} ${Math.max(0, delay).toFixed(3)}s ${o.iter || 1} ${o.fill || "both"}${o.dir ? " " + o.dir : ""}`; };
  return { id, kf, val, num, A, anims: c.animCss, content: { text }, bt: { motion }, cap: { motion: cap }, D: 4, EV: {}, textAt: "top", LY: {}, said, exitsAt: [],
    zOf: () => "", fontCss: () => "font-family:x", CU: () => "" };
}
const draw = (c, settings, o) => { const ctx = sceneCtx(c, settings, o); return { text: c.sceneBigText(ctx), caps: c.sceneCaptions(ctx), kf: ctx.kf.join("\n") }; };

const P = page(true), plain = page(false);
const plainJson = (x) => JSON.parse(JSON.stringify(x)), same = (a, b, msg) => assert.deepStrictEqual(plainJson(a), plainJson(b), msg);   // (values from the page's own realm)

// ---- the timing core
for (const n of P.MFX_EASE_NAMES) { const e = P.mfxEase(n); assert.strictEqual(e(0), 0, n); assert.strictEqual(e(1), 1, n); }
const sp = P.mfxSpring({ stiffness: 180, damping: 14 });
assert(Math.abs(sp.at(sp.settle) - 1) <= 0.0011 && sp.at(0) === 0 && sp.settle > 0.2 && sp.settle < 3, "a spring settles at 1");
assert(Math.max(...Array.from({ length: 60 }, (_, i) => sp.at(i / 30))) > 1.01, "an underdamped spring goes past 1 and back");
assert(Math.abs(P.mfxBezier(0.42, 0, 0.58, 1)(0.5) - 0.5) < 1e-4, "cubic-bezier: the middle of ease-in-out");
same([0, 1, 2, 3, 4].map((i) => P.mfxStagger(i, 5, { each: 0.1, from: "center" })), [0.2, 0.1, 0, 0.1, 0.2].map((x) => P.mfxStagger(0, 1) + x), "stagger from the centre");
assert.strictEqual(P.mfxTween([{ at: 0, v: 0 }, { at: 1, v: 10 }], 0.5), 5, "keyframes between two keys");
assert.strictEqual(P.mfxBake((p) => `opacity:${P.mfxNum(p)}`, 2), "0%{opacity:0}50%{opacity:0.5}100%{opacity:1}", "a baked @keyframes body");
assert.strictEqual(P.mfxNum(-0.0001), "0", "never -0");

// ---- shapes and curves
const sq = [{ x: 0, y: 0 }, { x: 10, y: 0 }, { x: 10, y: 10 }, { x: 0, y: 10 }];
same(P.mfxAlong(sq, 0.5, { closed: true }), { x: 10, y: 10, angle: 90 }, "halfway round a square, heading down");
const curve = P.mfxSmooth([{ x: 0, y: 0 }, { x: 10, y: 10 }, { x: 20, y: 0 }], 8);
assert(curve.length === 17 && curve[8].x === 10 && curve[8].y === 10, "a smooth curve goes through its points");
for (const s of Object.keys(P.MFX_SHAPES)) assert.strictEqual(P.mfxShape(s).length, P.MFX_MORPH_POINTS, s + ": resampled");
const al = P.mfxAlign(P.mfxShape("Circle"), P.mfxShape("Star"));
assert(al.length === P.MFX_MORPH_POINTS && P.mfxArea(al) * P.mfxArea(P.mfxShape("Circle")) > 0, "lined up: the same way round");

// ---- Hindi letters stay whole
same(P.mfxGraphemes("क्षमा"), ["क्ष", "मा"], "a conjunct and a vowel sign stay with their letter");
same(P.mfxGraphemes("नमस्ते"), ["न", "म", "स्ते"]);
same(P.mfxGraphemes("hi you"), ["h", "i", " ", "y", "o", "u"]);

// ---- with every effect at None (or no add-on), a scene is drawn as before
for (const motion of ["fade", "punch", "type", "lower-third"]) for (const cap of ["words", "karaoke", "subtitles", "plain"]) {
  const a = draw(plain, {}, { motion, cap }), b = draw(P, { big_text: { fx_letters: "None", fx_line: "None", fx_shape: "None", fx_path: "None" }, captions: { fx_letters: "None", fx_line: "None" } }, { motion, cap });
  same(b, a, `${motion} / ${cap}: unchanged with the effects at None`);
}

// ---- each effect
const once = draw(P, { big_text: { fx_letters: "Rise", fx_line: "Underline", fx_shape: "Circle", fx_shape_to: "Star", fx_path: "Loop" }, captions: { fx_letters: "Pop", fx_line: "Highlight" } }, { text: "नमस्ते दुनिया" });
const again = draw(P, { big_text: { fx_letters: "Rise", fx_line: "Underline", fx_shape: "Circle", fx_shape_to: "Star", fx_path: "Loop" }, captions: { fx_letters: "Pop", fx_line: "Highlight" } }, { text: "नमस्ते दुनिया" });
same(again, once, "the same scene drawn twice is the same text (frames come from time alone)");
assert(!/Math\.random|Date\.now|new Date|performance\.now/.test(fxDirs().flatMap((d) => fs.readdirSync(path.join(fx, d, "page")).filter((f) => f.endsWith(".js")).map((f) => fs.readFileSync(path.join(fx, d, "page", f), "utf8"))).join("") + fs.readFileSync(path.join(addon, "core/timing.js"), "utf8")), "no clock or random numbers in the effects");

const letters = draw(P, { big_text: { fx_letters: "Pop", fx_letter_gap: 0.1 } }, { text: "नमस्ते दुनिया" });
const spans = [...letters.text.matchAll(/display:inline-block;animation:(\S+) 0\.550s linear (\S+)s/g)];
assert.strictEqual(spans.length, 6, "one moving span per letter: न म स्ते and दु नि या, as whole letters");
same(spans.map((m) => Number(m[2])), [0.3, 0.4, 0.5, 0.6, 0.7, 0.8], "each letter 0.1 s after the one before, from the block's start");
assert(letters.text.includes(">स्ते<") && letters.text.includes(">दु<"), "conjuncts and vowel signs inside one letter");
assert(!/psT-t \d/.test(letters.text), "the whole text's fade gives way to the letters");
const kfPop = letters.kf.match(/@keyframes psT-fx-ll-big_text-pop-spring\{([^}]+\}[^@]*)/);
assert(kfPop && kfPop[1].startsWith("0%{opacity:0;scale:0}") && /100%\{opacity:1;scale:1\}/.test(kfPop[1]), "pop: from nothing to full size");
const lower = draw(P, { big_text: { fx_letters: "Rise" } }, { motion: "lower-third" });
assert(/psT-t 0\.600s/.test(lower.text) && (lower.text.match(/inline-block/g) || []).length === 10, "a lower third keeps its bar's slide, with its letters coming in");

const capsL = draw(P, { captions: { fx_letters: "Fade in" } }, { cap: "words" });
assert((capsL.caps.match(/inline-block/g) || []).length === "onetwothreefourfivesixseven".length, "captions: every letter");
assert(/animation:psT-fx-ll-captions-fadein-spring 0\.550s linear 0\.800s/.test(capsL.caps), "a word's letters start as it is said (two at 0.8 s)");
assert.strictEqual((draw(P, { captions: { fx_letters: "Fade in" } }, { cap: "karaoke" }).caps.match(/inline-block/g) || []).length, 0, "karaoke keeps its own colour fill");

const line = draw(P, { big_text: { fx_line: "Box", fx_line_colour: "#00ff00", fx_line_time: 1 } });
assert(/<svg[^>]+animation:psT-fx-dl-sweep 1\.000s linear 0\.300s[^>]*><path d="M3 4 L97 3[^"]*" fill="none" stroke="#00ff00"/.test(line.text), "a box round the text, in its colour, uncovered over its time once the text is in");
assert(!/pathLength|dasharray/.test(line.text), "nothing depends on the path's length (non-scaling strokes may not honour it)");
const sweep = line.kf.match(/@keyframes psT-fx-dl-sweep\{(.*)\}/)[1];
const sweepPts = [...sweep.matchAll(/clip-path:polygon\(([^)]*)\)/g)].map((m) => m[1].split(",").length);
assert(sweepPts.length > 10 && sweepPts.every((n) => n === sweepPts[0]), "the sweep keeps the same number of points in every frame (so it moves smoothly)");
const under = draw(P, { big_text: { fx_line: "Underline", fx_line_colour: "#00ff00" } });
assert(/box-decoration-break:clone;animation:psT-fx-dl-underline 0\.600s linear 0\.300s/.test(under.text) && /background-image:linear-gradient\(#00ff00,#00ff00\)/.test(under.text) && !under.text.includes("<svg"),
  "an underline is the text's own background, one copy on every line it wraps onto");
assert(/@keyframes psT-fx-dl-underline\{0%\{background-size:0% 0\.09em\}.*100%\{background-size:100% 0\.09em\}\}/.test(under.kf), "growing from nothing to the whole line");
const lineAfter = draw(P, { big_text: { fx_line: "Underline", fx_letters: "Rise", fx_letter_gap: 0.1 } }, { text: "abcd" });
assert(/psT-fx-dl-underline 0\.600s linear 0\.900s/.test(lineAfter.text), "after the letters (the last starts at 0.6 s and takes 0.55 s)");
const capLine = draw(P, { captions: { fx_line: "Highlight" } });
assert.strictEqual((capLine.caps.match(/fx-dl-highlight 0\.600s/g) || []).length, 2, "captions: a line for each group of words");
const capAfter = draw(P, { captions: { fx_line: "Strike", fx_letters: "Fade in" } }), capAt = [...capAfter.caps.matchAll(/fx-dl-strike 0\.600s linear (\S+)s/g)].map((m) => Number(m[1]));
assert(capAt.length === 2 && capAt[0] > 0.5, "captions: after the group's letters (not at its start), as its README says");

const morph = draw(P, { big_text: { fx_shape: "Blob", fx_shape_to: "Heart", fx_morph_time: 2 } });
const dk = morph.kf.match(/@keyframes psT-fx-mo-blob-heart\{(.*?)\}\n?/s);
assert(dk && /^0%\{d:path\("M/.test(dk[1]), "the shape melts as keyframes of its path");
const first = dk[1].match(/0%\{d:path\("([^"]+)"\)/)[1];
assert.strictEqual(first.split("L").length, P.MFX_MORPH_POINTS, "every step has the same points");
assert(/psT-fx-mo-blob-heart 2\.000s linear 0\.900s/.test(morph.text) && /psT-fx-mo-pop 0\.500s linear 0\.300s/.test(morph.text), "pops in with the text, then melts over its time");
const still = draw(P, { big_text: { fx_shape: "Star" } });
assert(still.text.includes("<svg") && !/fx-mo-star/.test(still.kf), "Stays the same: a shape that doesn't melt");

const path_ = draw(P, { big_text: { fx_path: "Arc", fx_path_time: 2 } });
const pk = path_.kf.match(/@keyframes psT-fx-mp-arc-t_add\{(.*)\}/);
assert(pk && /100%\{translate:0cqmin 0cqmin;rotate:0deg\}/.test(pk[1]) && /^0%\{translate:-70cqmin 40cqmin;rotate:-?\d/.test(pk[1]), "flies in along its arc, turned, and lands upright in its place");
assert(/psT-fx-mp-arc-t_add 2\.000s linear 0\.300s/.test(path_.text), "from the text's start, over its time");
assert(/animation-composition:[^;]*add/.test(path_.text), "added to the text's own place and movement (its translate in Layers), not instead of them");
const upright = draw(P, { big_text: { fx_path: "Wave", fx_path_turn: "Stays upright" } });
assert(/rotate:0deg/.test(upright.kf) && !/rotate:-?[1-9]/.test(upright.kf.match(/fx-mp-wave-u_add\{.*\}/)[0]), "Stays upright: no turn");

// ---- a cast member's path as a smooth curve (the studio's sceneCastMotion with the add-on's points)
const castCtx = (c) => { const ctx = sceneCtx(c, {}); ctx.A = ctx.A; return ctx; };
const member = { path: { points: [{ x: 10, y: 20 }, { x: 50, y: 60 }, { x: 90, y: 20 }], duration: 3, mode: "once", curve: "smooth", turn: true } };
const withCurve = P.sceneCastMotion(castCtx(P), member, "t0", 0, (y) => `top:${Number(y).toFixed(1)}%`, true);
const kfs = withCurve.list.join(" ");
assert(/psT-pat0 3\.000s linear/.test(kfs) && /psT-ptt0_add 3\.000s linear/.test(kfs), "a smooth path goes at an even pace, and turns with it (added to any turn it has)");
const castKf = (c, ctx, nm) => ctx.kf.find((k) => k.startsWith(`@keyframes psT-${nm}{`));
const cc = castCtx(P); P.sceneCastMotion(cc, member, "t0", 0, (y) => `top:${Number(y).toFixed(1)}%`, true);
const pa = castKf(P, cc, "pat0"), pt = castKf(P, cc, "ptt0_add");
assert(pa.includes("0.00%{left:10.00%;top:20.0%}") && pa.includes("100.00%{left:90.00%;top:20.0%}") && (pa.match(/%\{left/g) || []).length === 25, "through its points, as one curve");
assert(/0\.00%\{rotate:\d/.test(pt) && /100\.00%\{rotate:-\d/.test(pt), "turned down the dip going in, up it coming out (a thing's y counts down)");
const straight = page(false), sc = castCtx(straight);
straight.sceneCastMotion(sc, member, "t0", 0, (y) => `top:${Number(y).toFixed(1)}%`, true);
assert.strictEqual(castKf(straight, sc, "pat0"), "@keyframes psT-pat0{0.0%{left:10%;top:20.0%}50.0%{left:50%;top:60.0%}100.0%{left:90%;top:20.0%}}", "without the add-on: straight stretches, as before");
assert(!castKf(straight, sc, "ptt0_add"), "and no turning");

// ---- review 2026-12-15: headings never take the long way round (or flip over)
same(plainJson(P.mfxUnwrap([178, -176, -170])), [178, 184, 190], "178 to -176 turns on 6 degrees, not 354 back");
const steps = (a) => Math.max(0, ...a.slice(1).map((x, i) => Math.abs(x - a[i])));
for (const h of [-180, -120, -91, -90, -89, -30, 0, 60, 89, 90, 91, 150, 179, 180, 270, 359]) {
  const u = P.mfxUpright(h); assert(Math.abs(u) <= 60, `upright tilt of ${h} is never upside down`);
  assert(Math.abs(P.mfxUpright(h + 0.5) - u) <= 1.01, `and changes a little when the heading does (${h})`);
}
for (const n of Object.keys(P.MFX_TEXT_PATHS)) {   // every text path: no jump between two of its 40 keyframes
  const k = draw(P, { big_text: { fx_path: n } }).kf.match(/fx-mp-[a-z]+-t_add\{(.*)\}/)[1];
  const rot = [...k.matchAll(/rotate:(-?[\d.]+)deg/g)].map((m) => Number(m[1]));
  assert(rot.length === 41 && rot.every((r) => Math.abs(r) <= 60), `${n}: leans at most 60 degrees at every frame, so even between frames it is never upside down`);
}
const castTurns = (m, face = false) => { const c = castCtx(P); P.sceneCastMotion(c, { path: { duration: 3, curve: "smooth", turn: true, face, ...m } }, "t0", 0, (y) => `top:${Number(y).toFixed(1)}%`, true);
  const k = castKf(P, c, "ptt0_add"); return { k, at: [...(k || "").matchAll(/([\d.]+)%\{rotate:(-?[\d.]+)deg\}/g)].map((x) => [Number(x[1]), Number(x[2])]) }; };
const left = castTurns({ points: [{ x: 90, y: 50 }, { x: 50, y: 52 }, { x: 10, y: 48 }], mode: "once" }).at.map((x) => x[1]);
assert(steps(left) < 30 && Math.abs(Math.abs(left[0]) - 180) < 20, "a path going left, wobbling past straight left: no spin the long way round");
const loop = castTurns({ points: [{ x: 20, y: 20 }, { x: 80, y: 20 }, { x: 80, y: 80 }, { x: 20, y: 80 }], mode: "loop" }).at.map((x) => x[1]);
assert(steps(loop.slice(0, -1)) < 60 && Math.abs((loop.at(-1) - loop[0]) % 360) < 0.01, "over and over: one continuous turn that ends on its first heading (no jump at the seam)");
const pp = castTurns({ points: [{ x: 10, y: 20 }, { x: 50, y: 60 }, { x: 90, y: 20 }], mode: "pingpong" });
assert(/psT-ptt0_add 6\.000s linear 0\.000s infinite backwards/.test(P.sceneCastMotion(castCtx(P), { path: { points: [{ x: 10, y: 20 }, { x: 50, y: 60 }, { x: 90, y: 20 }], duration: 3, mode: "pingpong", curve: "smooth", turn: true } }, "t0", 0, (y) => `top:${y}%`, true).list.join(" ")),
  "back and forth: one turn animation for the way there and back (twice as long, not played backwards)");
const ppThere = pp.at.find((x) => x[0] === 0)[1], ppBack = pp.at.find((x) => x[0] === 100)[1];
assert(Math.abs(Math.abs(ppBack - ppThere) - 180) < 1, "coming back it faces the other way (turned round, not flying backwards)");
const two = castTurns({ points: [{ x: 10, y: 80 }, { x: 90, y: 20 }], mode: "once" }).at;
assert(two.length === 13 && two.every((x) => Math.abs(x[1] - two[0][1]) < 0.01) && two[0][1] !== 0, "two points: a straight line it still turns along");

// ---- saved values that are no look: nothing drawn, nothing thrown
for (const v of ["constructor", "toString", "__proto__", "hasOwnProperty"]) {
  const d = draw(P, { big_text: { fx_letters: v, fx_line: v, fx_shape: v, fx_shape_to: v, fx_path: v, fx_letter_ease: v } });
  same(d, draw(plain, {}), `"${v}" picks no effect`);
}
assert.strictEqual(P.mfxEase("constructor")(0.5), P.mfxEase("Smooth")(0.5), "an unknown easing name is Smooth");

// ---- letters: all in before the scene ends; scripts that join; long, space-free and empty text
const long = draw(P, { big_text: { fx_letters: "Fade in", fx_letter_gap: 0.3 } }, { text: "a".repeat(20) + " " + "b".repeat(20) });
const lastStart = Math.max(...[...long.text.matchAll(/linear (\S+)s 1 both/g)].map((m) => Number(m[1])));
assert(lastStart + P.MFX_LETTER_TIME <= 4 + 1e-9, `every letter is in by the scene's end (last starts ${lastStart} s of 4)`);
assert(!long.text.includes("white-space:nowrap"), "a 20-letter word may break across lines");
const short = draw(P, { big_text: { fx_letters: "Fade in" } }, { text: "short words" });
assert.strictEqual((short.text.match(/white-space:nowrap/g) || []).length, 2, "short words stay whole");
const thai = draw(P, { big_text: { fx_letters: "Rise" } }, { text: "สวัสดีชาวโลก" });
assert(!thai.text.includes("nowrap") && (thai.text.match(/inline-block/g) || []).length > 5, "Thai (no spaces between words) can still wrap");
for (const t of ["مرحبا بالعالم", "اردو زبان", "שלום עולם"]) {
  const r = draw(P, { big_text: { fx_letters: "Pop" } }, { text: t });
  assert.strictEqual((r.text.match(/inline-block/g) || []).length, 1, `${t}: comes in as one piece (letters stay joined, in order)`);
  assert(r.text.includes(`dir="auto"`) && r.text.includes(t), `${t}: whole and in its own direction`);
  const c = draw(P, { captions: { fx_letters: "Pop" } }, { words: [{ word: t.split(" ")[0], start: 0.5, end: 1 }, { word: t.split(" ")[1], start: 1, end: 1.5 }] });
  same(c.caps, draw(plain, {}, { words: [{ word: t.split(" ")[0], start: 0.5, end: 1 }, { word: t.split(" ")[1], start: 1, end: 1.5 }] }).caps, `${t}: captions left as they were`);
}
const empty = P.MFX_EFFECTS.find((e) => e.id === "letter-by-letter").text(sceneCtx(P, { big_text: { fx_letters: "Rise" } }), "big_text", { text: "", start: 0.3, ends: 0.3 });
assert(empty && empty.inner === "" && empty.ends === 0.3, "empty text: nothing, and no error");

// ---- effects never use or name each other (each folder works alone)
const effects = fxDirs().map((d) => ({ d, ...JSON.parse(fs.readFileSync(path.join(fx, d, "addon.json"), "utf8")) }));
const filesOf = (dir) => fs.readdirSync(dir, { withFileTypes: true }).flatMap((f) => f.isDirectory() ? filesOf(path.join(dir, f.name)) : [path.join(dir, f.name)]);
for (const e of effects) for (const f of filesOf(path.join(fx, e.d))) {
  const txt = fs.readFileSync(f, "utf8").toLowerCase();
  for (const o of effects) if (o !== e) for (const w of [o.id, o.name.toLowerCase(), o.d]) assert(!txt.includes(w), `${path.relative(fx, f)} names another effect: ${w}`);
}
assert(!/letter-by-letter|drawn-lines|motion-paths|"morph"/.test(["core/timing.js", "core/geometry.js", "core/registry.js", "page/catalog-tab.js", "page/motion-effects.js"].map((f) => fs.readFileSync(path.join(addon, f), "utf8")).join("")), "the add-on's own code names no effect");

// ---- (2027-01-02) the effects' names and order come from their addon.json, as they were in their scripts
assert.deepStrictEqual(plainJson(P.mfxList().map((e) => [e.id, e.name])),
  [["letter-by-letter", "Letter by letter"], ["drawn-lines", "Drawn lines"], ["morph", "Morph"], ["motion-paths", "Motion paths"]], "the effects' names and order, from their files");

// ---- an effect whose script loads before the list of effects still registers
const early = { console, Intl, Math, JSON, Number, String, Object, Array, Set, Map, isFinite, S: { addons: [] }, ADDONS: {} };
vm.createContext(early);
load(early, path.join(fx, "morph", "page", "morph.js"));
for (const f of ["core/timing.js", "core/geometry.js", "core/registry.js"]) load(early, path.join(addon, f));
assert.deepStrictEqual(plainJson(vm.runInContext("MFX_EFFECTS.map((e) => e.id)", early)), ["morph"], "loaded first, registered once the list is there");

console.log("motion effects: all checks passed");

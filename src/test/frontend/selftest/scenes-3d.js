// Page checks: 3D scenes (2026-12-26): a cast on a land with camera shots, played behind a scene. Old scenes are drawn exactly as before.
import { wait, draw, base } from "./helpers.js";
export default async function (check) {
  await check("a scene without a 3D scene is drawn exactly as it was, with the 3D player or without it", () => {
    const b = base(), html = () => ["zoom", "pan", "still"].map((m) => { const bg = TPL().blocks.find((x) => x.kind === "background" && x.motion === m); return draw({ ...b.slots, ...(bg ? { background: bg.id } : {}) }, b.settings, { motion: ["parallax"] }).html; }).join("\n").replace(/\bps[a-z0-9]{6,9}\b/g, "ps");   // (each drawing has a name of its own)
    const now = html(), player = ADDONS["3d-player"]; delete ADDONS["3d-player"];
    try { return (now === html() && !now.includes("ps3d-land")) || "it changed"; } finally { if (player) ADDONS["3d-player"] = player; }
  });
  if (typeof st3Clean === "undefined" || !WD_KITS["blocky-world"]) return;   // (the 3D player or the blocky lands aren't here)
  const cam = { pos: [20, 12, 34], look: [20, 8, 16], fov: 50 }, world = wdModern({ kit: "blocky-world", seed: 7, size: 32, biome: "meadow", centre: "village" });

  await check("a scene whose place is a 3D scene plays it over its picture, and the block's zoom stays off it", () => {
    const b = base(), zoom = TPL().blocks.find((x) => x.kind === "background" && x.motion === "zoom"), stage3d = { world, cast: [], shots: [{ secs: 2, from: cam }] };
    const h = draw({ ...b.slots, background: zoom.id }, b.settings, { stage3d }).html, el = document.createElement("template"); el.innerHTML = h;
    const land = el.content.querySelector(".ps3d-land"), play = land && JSON.parse(land.dataset.ps3dLand);
    return (land?.dataset.ps3dKit === "blocky-world" && play.shots.length === 1 && play.world.light === "soft" && !/-bg\{from\{transform:scale/.test(h)) || h.slice(0, 200);
  });

  await check("a 3D scene is made whole and safe: numbers held to their range, unknown steps, shots and people left out", () => {
    const s = st3Clean({ world, cast: [{ image: "img-a", x: "9e9", z: -4, scale: 99, steps: [{ do: "fly" }, { do: "walk", x: 5, z: 6, pace: "jet" }] }, { name: "no model" }], shots: [{ from: cam, secs: 900, follow: { who: "c9" } }, { from: { pos: [1, 2] } }, { flight: "orbit" }] });
    const c = s.cast[0], ok = s.cast.length === 1 && c.x === 200 && c.z === 0 && c.scale === 8 && c.steps[0].do === "wait" && c.steps[1].pace === "walk" && s.shots.length === 2 && s.shots[0].secs === ST3_MAX.secs && !s.shots[0].follow && s.shots[1].flight === "orbit";
    return (ok && JSON.stringify(st3Clean(s)) === JSON.stringify(s)) || JSON.stringify(s).slice(0, 600);
  });

  await check("steps and cuts start when their word is said: the first time, the second, several words, and in order when it isn't", () => {
    const said = "Good morning! The bread is hot, the bread is ready.".split(" ").map((word, i) => ({ word, start: i / 2, end: i / 2 + 0.4 })), at = (w) => st3Said(said, w);
    const o = st3Order([{ secs: 9 }, { secs: 2, at: 3 }, { secs: 1 }, { secs: 1, together: true }], (s) => s.secs).list.map((s) => [s.t0, s.t1]);
    return ([at("bread"), at("BREAD 2"), at("the bread"), at("cake"), at("bread 3")].join() === "1.5,3.5,1," + "," && JSON.stringify(o) === "[[0,3],[3,5],[5,6],[5,6]]") || JSON.stringify([at("bread"), at("BREAD 2"), at("the bread"), at("cake"), at("bread 3"), o]);
  });

  await check("a feeling takes no time and stays: the next step starts at once, and an unknown one becomes a smile", () => {
    const c = st3Clean({ world, cast: [{ image: "img-a", x: 5, z: 5, steps: [{ do: "face", feel: "angry", secs: 9 }, { do: "talk", secs: 2 }, { do: "face", feel: "grumpy" }] }], shots: [] }).cast[0].steps, o = st3Order(c, (s) => s.secs).list.map((s) => [s.t0, s.t1]);
    return (c[0].feel === "angry" && c[0].secs === 0 && c[2].feel === "smile" && JSON.stringify(o) === "[[0,0],[0,2],[2,2]]") || JSON.stringify({ c, o });
  });

  await check("a walk keeps to free ground, goes round what is in the way, and ends where it was sent", () => {
    const n = 20, wall = (x, z) => z > 8 && z < 10 && x > 3 && x < 20, S = { w: { size: n, hx: 10, hz: 10, ground: 1, top: [] }, at: () => 1, floor: (x, z) => wall(x, z) ? NaN : 1 };
    const g = st3Ground(S), way = g.way([12.5, 4.5], [12.5, 15.5]), bad = [], w = st3Walk(g, way, 2.4, 0);
    for (let t = 0; t <= w.secs; t += 0.05) { const [x, , z] = w.at(t); if (wall(x, z)) bad.push([x.toFixed(1), z.toFixed(1)].join()); }
    const end = w.at(w.secs); return (way.reached && !bad.length && Math.hypot(end[0] - 12.5, end[2] - 15.5) < 0.1 && w.len > 20) || JSON.stringify({ r: way.reached, bad: bad.slice(0, 4), end, len: w.len });
  });

  await check("the same moment of a 3D scene is the same picture however it is reached, and another shot is another picture", async () => {
    const cv = document.createElement("canvas"), box = document.createElement("div"); box.append(cv);
    const stage = await st3Stage(cv, st3Play({ world, cast: [], shots: [{ secs: 1, from: cam, to: { ...cam, pos: [20, 12, 28] } }, { secs: 1, from: { ...cam, pos: [8, 14, 30] } }] }), 90, 160), at = (t) => { stage.show(t); return cv.toDataURL(); };
    try { const a = at(0.4), b = at(0.9), c = at(1.5), again = at(0.4); return (a === again && a !== b && b !== c && stage.seconds === 2) || "pictures"; } finally { stage.dispose(); }
  });

  await check("the scripts a render gets start on their own, without the studio's page (a name only the page has would leave a still picture)", async () => {
    const urls = (id, pick = () => true) => (S.addons.find((a) => a.id === id)?.scripts || []).filter(pick), at = (parts) => urls("3d-player", (u) => parts.some((x) => u.endsWith(`/${x}.js`)));
    const runtime = at(["three-loader", "skeleton-names", "face-and-keys", "wearables", "model", "scene-driver"]), lands = [...at(["world-looks", "world-motion", "world-3d", "world-light"]), ...at(["cut", "land-pictures"]), ...at(["stage-ground", "stage-movers", "stage-rides", "stage-props", "stage-gestures", "stage-actors", "stage-effects", "stage-lens", "stage-style", "stage-play"])], bad = [];
    const text = async (list) => (await Promise.all(list.map((u) => fetch(u).then((r) => r.text())))).join("\n"), rows = await text(["/js/ui/setting-rows.js"]);
    for (const kit of ["blocky-world", "basic-world"].filter((k) => WD_KITS[k])) {
      const f = document.createElement("iframe"); f.style.display = "none"; document.body.append(f);
      f.contentWindow.LISTS = Object.fromEntries(Object.entries(window.LISTS || {}).filter(([k]) => k.startsWith("3d-")));   // (2027-01-02) as a render carries them (RenderLists)
      try { f.contentWindow.eval(await text(runtime)); f.contentWindow.eval(`(function(){const S={images:[]},ADDONS={},prefs={};\n${rows}\n${await text(lands)}\n${await text(urls(kit))}\nwindow.KITS=Object.keys(WD_KITS);})()`); if (f.contentWindow.KITS.join() !== kit) bad.push(`${kit}: not registered`); }
      catch (e) { bad.push(`${kit}: ${e.message}`); } finally { f.remove(); }
    }
    return !bad.length || bad.join("; ");
  });

  if (!ADDONS["3d-scenes"]) return;   // (the maker isn't here)
  await check("the 3D scene maker's catalog (read by Auto-pilot) lists the same towns, steps, views and flights as the page", async () => {
    const c = await fetch("/addons/3d-scenes/catalog/scene-catalog.json").then((r) => r.json()), first = (o) => Object.fromEntries(Object.entries(o).map(([k, v]) => [k, wdLabel(v)])), show = JSON.stringify;
    const page = { towns: Object.fromEntries(SC3_TOWNS.map(([id, name]) => [id, name])), steps: ST3_DO, paces: first(ST3_PACES), turns: ST3_TURNS, feelings: ST3_FACES, people: SC3_FRAMES, views: first(WD_VIEWS), flights: WD_FLIGHTS, lights: ST3_LIGHTS, time: first(WD_TIMES), weather: first(WD_WEATHER), shape: first(WD_SHAPES), most: ST3_MAX,
      looks_to: ST3_LOOKS_TO, thing_steps: ST3_THING_DO, effects: ST3_EFFECTS, cuts: ST3_CUTS, colours: ST3_LOOKS, blurs: ST3_BLURS, rays: ST3_RAYS, shades: ST3_SHADES, shakes: ST3_SHAKES, rides: ST3_RIDES, ...(typeof ST3_OWN_SOUND !== "undefined" ? { sounds: { own: ST3_OWN_SOUND, looped: Object.keys(ST3_LOOPED) } } : {}), ready: Object.fromEntries(Object.entries(SC3_READY).map(([id, [name, says, people, , thing]]) => [id, { name, says, people, ...(thing ? { thing: true } : {}) }])) };
    const off = Object.keys(page).filter((k) => show(page[k]) !== show(c[k])); return !off.length || off.map((k) => `${k}: ${show(page[k])} / ${show(c[k])}`).join("; ").slice(0, 500);
  });

  await check("a 3D scene that carries on keeps its word cues on its own clock: the same moments in every scene it plays through", () => {
    const b = base(), stage3d = { world, cast: [], shots: [{ secs: 1, from: cam }, { secs: 1, from: cam, word: "bread" }, { secs: 1, from: cam, word: "bread 2" }] };
    const words = (text, by) => text.split(" ").map((word, i) => ({ word, start: i / 2 + by, end: i / 2 + 0.4 + by })), one = "the bread is hot", two = "buy the bread now";
    const cuts = (c) => { const el = document.createElement("template"); el.innerHTML = draw(b.slots, b.settings, { stage3d, ...c }).html; const p = JSON.parse(el.content.querySelector(".ps3d-land").dataset.ps3dLand); return p.shots.map((s) => s.at ?? null).join() + "/" + (p.from || 0); };
    const first = cuts({ words: words(one, 0), bgWords: { before: [], after: words(two, 4) } }), second = cuts({ words: words(two, 0), keepBgIn: 4, bgWords: { before: words(one, 0), after: [] } }), alone = cuts({ words: words(one, 0) });
    return (first === ",0.5,5/0" && second === ",0.5,5/4" && alone === ",0.5,/0") || JSON.stringify({ first, second, alone });
  });

  await check("the words a kept background plays through are gathered from the scenes before and after, and stop where a new background starts", () => {
    const clip = (id, word, same) => ({ id, narration: word, length: 3, voice: { duration: 2, words: [{ word, start: 1, end: 1.5 }] }, ...(same ? { bg: { same: true } } : {}) }), r = { id: "r-t", clips: [clip("a", "one"), clip("b", "two", true), clip("c", "three", true), clip("d", "four")] };
    const say = (l) => l.map((w) => `${w.word}@${w.start.toFixed(2)}`).join(), got = (i, from) => { const x = bgRunWords(r, r.clips[i], r.clips[from]); return x ? `${say(x.before)}|${say(x.after)}` : "none"; }, [s0, s1] = r.clips.map(sceneSecs), two = `two@${(s0 + 1.15).toFixed(2)}`, three = `three@${(s0 + s1 + 1.15).toFixed(2)}`;
    const all = [got(0, 0), got(1, 0), got(3, 3)].join(" "), want = [`|${two},${three}`, `one@1.15|${three}`, "none"].join(" ");
    return all === want || `${all} / ${want}`;
  });

  await check("a cover's still of a 3D scene shows the moment asked for, not its first picture", async () => {
    const far = { ...cam, pos: [8, 14, 30] }, at = async (t) => { const el = document.createElement("div"); el.style.cssText = "position:fixed;left:-9999px;top:0;width:90px;height:160px"; el.innerHTML = st3Backdrop({ world, cast: [], shots: [{ secs: 1, from: cam }, { secs: 1, from: far }] }); document.body.append(el);
      try { await still3d(el, t); const im = el.querySelector(".ps3d-land img"); return im && !el.querySelector("canvas") ? im.src : ""; } finally { el.remove(); } };
    const a = await at(0.5), b2 = await at(1.5), c = await at(0.5); return (a.length > 500 && a === c && a !== b2) || JSON.stringify([a.length, b2.length, a === c]);
  });

  await check("the 3D scene desk opens on a town, makes three shots, and cuts between them on its strip", async () => {
    ADDONS["3d-scenes"].build({ tab: "camera" }); const root = () => document.querySelector("#modal-body"), till = async (f) => { for (let i = 0; i < 100 && !f(); i++) await wait(100); return f(); };
    try {
      if (!(await till(() => root().querySelector(".s3-cv")))) return "no picture: " + root().querySelector(".s3-note")?.textContent;
      await wait(50); root().querySelector(".s3-three").click(); await wait(100);
      const bits = root().querySelectorAll(".s3-bit").length, tabs = [...root().querySelectorAll("[data-s3tab]")].map((b) => b.dataset.s3tab).join();
      return (bits >= 1 && tabs === "ready,town,cast,things,effects,camera,voice" && root().querySelectorAll(".dt-board").length === 1) || JSON.stringify({ bits, tabs });
    } finally { MODAL.dirty = false; document.querySelector("#modal").close(); await wait(50); }
  });
}

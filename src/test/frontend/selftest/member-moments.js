// Page checks: a character or thing timed on a moment, parts that go or appear, a movement edited after its scene was made,
// and what the frame cuts off (2026-12-24).
import { draw, base, stand } from "./helpers.js";

const words = { words: ["a", "b", "c", "d"].map((w, i) => ({ word: w, start: 0.5 + i, end: 1.3 + i })) };   // d is said at 3.5 s
const RIG = { url: "/x.svg", svg: '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 400"><g id="ps-body"><rect x="70" y="100" width="60" height="280"/></g><g id="ps-head"><rect x="70" y="10" width="60" height="80"/></g><g id="ps-held"><rect x="130" y="180" width="30" height="60"/></g></svg>' };
const scene = (cast, more = {}) => { const b = base(); return draw(b.slots, { ...b.settings, cast }, { chars: [RIG], things: [], ...words, ...more }); };
// how an element of a drawn scene looks at some seconds
const lookAt = (html, sel, t, prop) => { const s = document.createElement("div"); s.style.cssText = "position:fixed;left:-9999px;width:360px;height:640px"; s.innerHTML = html; document.body.append(s);
  try { s.getAnimations({ subtree: true }).forEach((a) => { a.pause(); a.currentTime = t * 1000; }); return getComputedStyle(s.querySelector(sel))[prop]; } finally { s.remove(); } };

export default async function (check) {
  await check("a character comes in on a word, and goes out on one", () => {
    const d = scene({ characters: [{ enter: { style: "fade", duration: 0.2, when: "word:1" }, exit: { style: "fade", duration: 0.2, when: "word:3" } }] });
    const got = [1.4, 2, 3.4, 3.8].map((t) => Math.round(Number(lookAt(d.html, ".c0", t, "opacity"))));
    return JSON.stringify(got) === "[0,1,1,0]" && Math.abs(d.events["enter:characters.0"] - 1.5) < 0.01 && Math.abs(d.events["exit:characters.0"] - 3.5) < 0.01 || JSON.stringify([got, d.events]);
  });
  await check("a character comes in on a named mark (a song's beat); one the scene doesn't have falls back to its start (2026-12-30)", () => {
    const marks = { timeMarks: { beats: { label: "Beats", times: [0.5, 2, 2.5] } } };
    const d = scene({ characters: [{ enter: { style: "fade", duration: 0.2, when: "mark:beats:1" } }] }, marks);
    const e = scene({ characters: [{ enter: { style: "fade", duration: 0.2, when: "mark:beats:9" } }] }, marks);
    const plain = scene({ characters: [{ enter: { style: "fade", duration: 0.2 } }] }, marks).events["enter:characters.0"] ?? 0;   // where it comes in with no moment
    const got = [d.events["mark:beats:last"], d.events["enter:characters.0"], e.events["enter:characters.0"] ?? 0, plain];
    return Math.abs(got[0] - 2.5) < 0.01 && Math.abs(got[1] - 2) < 0.01 && Math.abs(got[2] - got[3]) < 0.01 || JSON.stringify(got);
  });
  await check("a character comes in a little before a named mark and goes out a little after one (2026-12-30)", () => {
    const marks = { timeMarks: { beats: { label: "Beats", times: [0.5, 2, 2.5] } } };
    const d = scene({ characters: [{ enter: { style: "fade", duration: 0.2, when: "mark:beats:1", offset: -0.25 }, exit: { style: "fade", duration: 0.2, when: "mark:beats:last", offset: 0.1 } }] }, marks);
    return Math.abs(d.events["enter:characters.0"] - 1.75) < 0.01 && Math.abs(d.events["exit:characters.0"] - 2.6) < 0.01 || JSON.stringify(d.events);
  });
  await check("already there, at a moment: not seen before it", () => {
    const d = scene({ characters: [{ enter: { style: "none", when: "word:1" } }] });
    const got = [1, 2].map((t) => Number(lookAt(d.html, ".c0", t, "opacity")));
    return JSON.stringify(got) === "[0,1]" || JSON.stringify(got);
  });
  await check("a path starts when another one's ends, whichever is drawn first", () => {
    const p = [{ x: 20, y: 0 }, { x: 60, y: 0 }];
    const d = scene({ characters: [{ path: { points: p, duration: 1, when: "pathend:characters.1" } }, { path: { points: p, duration: 1, when: "word:1" } }] }, { chars: [RIG, RIG] });
    return Math.abs(d.events["path:characters.0"] - 2.5) < 0.01 || JSON.stringify(d.events);
  });
  await check("a computer that asks for less motion still sees a scene's movements (2026-12-25)", () => {
    const s = document.createElement("div"); s.innerHTML = '<div class="ps-scene"><i></i></div>'; document.body.append(s);
    try {
      const rules = [...document.styleSheets].flatMap((x) => { try { return [...x.cssRules]; } catch { return []; } })
        .filter((r) => r.media && /prefers-reduced-motion/.test(r.media.mediaText)).flatMap((r) => [...r.cssRules]);
      const hit = (el) => rules.some((r) => r.selectorText.split(/,(?![^(]*\))/).some((q) => el.matches(q.trim().replace(/::(before|after)$/, ""))));
      const got = [rules.length > 0, hit(s.querySelector("i")), hit(s)];
      return got.join() === "true,false,true" || got.join();
    } finally { s.remove(); }
  });
  await check("a held thing goes at a word; one shown at a word isn't there before", () => {
    const d = scene({ characters: [{ part_times: [{ part: "held", show: false, when: "word:2" }] }] }), e = scene({ characters: [{ part_times: [{ part: "held", show: true, when: "word:2" }] }] });
    const got = [d, e].flatMap((x) => [2, 3].map((t) => lookAt(x.html, ".c0 .p-held", t, "visibility")));
    return got.join() === "visible,hidden,hidden,visible" || got.join();
  });
  await check("without moments a scene is drawn as before", () => {
    const at = (delay) => scene({ characters: [{ delay, enter: { style: "fade" } }] }), plain = at(1);
    return Math.abs(at(2).events["enter:characters.0"] - plain.events["enter:characters.0"] - 1) < 0.001 && !/visibility:/.test(plain.html) || JSON.stringify(plain.events);
  });
  await check("a movement's new steps make its scenes out of date; a scene from before this isn't touched", () => {
    const parts = { settings: { cast: { characters: [{ actions: [{ move: "mv-selftest1", when: "start" }] }] } }, content: { chars: [] } }, mv = { id: "mv-selftest1", steps: [{ part: "head", kind: "nod" }] }, was = S.movements;
    try {
      S.movements = [...(was || []), mv];
      const c = { rendered: { moves_sig: movesSig(parts) } }, before = movesCurrent(c, parts);
      mv.steps = [{ part: "head", kind: "shake" }];
      const got = [before, movesCurrent(c, parts), movesCurrent({ rendered: {} }, parts)];
      return got.join() === "true,false,true" || got.join();
    } finally { S.movements = was; }
  });
  await check("the editor keeps a moment, and deleting who it waits for sets it to the start", () => {
    const st = { cast: { characters: [{}, { enter: { style: "pop", when: "in:characters.0" }, part_times: [{ part: "held", show: false, when: "action:characters.0.0" }] }] }, settings: {} }, needs = { characters: 2 };
    const n = refsToMember(st, "characters", 0); castDelete(st, needs, "characters.0");
    const o = st.cast.characters[0];
    return n === 2 && o.enter.when === "start" && o.part_times[0].when === "start" || JSON.stringify([n, o]);
  });
  await check("a head outside the picture is said; a character walking out isn't", async () => {
    const r = { images: [], clips: [] }, c = { images: {} }, b = base(), back = stand(["svgChars"], [async (u) => u]);
    const at = (o) => sceneFraming(r, c, { slots: b.slots, settings: { ...b.settings, cast: { characters: [o] } }, content: { chars: [RIG], things: [], ...words }, duration: 5 });
    try {
      const [out, fine, walk] = [await at({ x: 50, lift: 70, size: 60 }), await at({ x: 50, size: 50 }), await at({ path: { points: [{ x: 50, y: 0 }, { x: 140, y: 0 }], duration: 2 } })];
      return out.some((x) => x.what === "head") && !fine.length && !walk.length || JSON.stringify({ out, fine, walk });
    } finally { back(); }
  });
}

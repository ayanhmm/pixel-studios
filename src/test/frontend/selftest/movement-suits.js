// Page checks: which characters a movement is made for, and the preview's warning for another one (2026-12-24).
import { stand, wait } from "./helpers.js";

const limb = ["arm-l", "arm-r", "leg-l", "leg-r", "head"], bent = [...limb, "forearm-l", "forearm-r", "shin-l", "shin-r"];
const SIMPLE = { id: "img-t1", name: "Simple", rig: limb }, JOINTED = { id: "img-t2", name: "Bends", rig: bent, tags: ["jointed"] }, THREE = { id: "img-t3", name: "Solid", model: "x.glb", model_meta: { joints: ["arm-l", "head"] } };
const m = (part, more = {}) => ({ id: "mv-t", name: "T", steps: [{ part, kind: "nod" }], ...more });

export default async function (check) {
  await check("each kind of movement suits its own kind of character, a face any drawn one", () => {
    const row = (mv) => [SIMPLE, JOINTED, THREE].map((x) => moveMisfit(mv, x) ? "warn" : "ok").join();
    const got = [m("arm-l"), m("forearm-l"), m("head", { tags: ["jointed"] }), m("arm-l", { type: "3d" }), m("head"), { action: "nod" }].map(row);
    return JSON.stringify(got) === JSON.stringify(["ok,warn,warn", "warn,ok,warn", "warn,ok,warn", "warn,warn,ok", "ok,ok,warn", "ok,ok,ok"]) || JSON.stringify(got);
  });
  await check("a face movement fits a drawing with that face's layer, not one that only talks", () => {
    const smile = { steps: [{ part: "mouth", kind: "show", position: "smile" }] }, face = ["head", "mouth-closed", "mouth-open", "mouth-smile"], got = [moveFitsAll(smile, face), moveFits(smile, face), moveFitsAll(smile, face.slice(0, 3)), !moveMisfit(smile, { name: "Face", rig: face }), moveMisfit(smile, SAMPLE_CHARACTER)];
    return got.slice(0, 4).join() === "true,true,false,true" && /mouth for that face/.test(got[4]) || got.join();
  });
  await check("a part it hasn't got is named", () => { const w = moveMisfit({ steps: [{ part: "forearm-l" }, { part: "held" }] }, JOINTED); return /Bends/.test(w) && /held/i.test(w) && !/forearm/i.test(w) || w; });
  await check("the sample character's parts are the ones in its drawing", async () => {
    const svg = await fetch(SAMPLE.chars[0]).then((r) => r.text()), ids = [...svg.matchAll(/id="ps-([^"]+)"/g)].map((x) => x[1]);
    return JSON.stringify(ids.sort()) === JSON.stringify([...SAMPLE_CHARACTER.rig].sort()) || ids.join();
  });
  await check("a picture that loads late isn't played over the one picked after it", async () => {
    const played = [], back = stand(["fetch", "tplPreview"], [(u) => wait(/slow/.test(u) ? 60 : 5).then(() => ({ text: async () => u })), (s, a, b, c, content) => played.push(content.chars[0].svg)]), stage = document.createElement("div");
    try { playMoves(stage, { url: "/slow-selftest.svg" }, {}); playMoves(stage, { url: "/quick-selftest.svg" }, {}); await wait(120); return played.join() === "/quick-selftest.svg" || played.join(); }
    finally { back(); }
  });
  await check("the Movements page: a jointed movement starts on a jointed character; another still plays, with a warning", async () => {
    const was = { m: S.movements, i: S.images, html: $("#main").innerHTML, mvc: { ...MVC } }, played = [], back = stand(["playMoves"], [(s, pic) => played.push(pic.url)]);
    try {
      S.movements = [m("forearm-l")]; S.images = [{ ...SIMPLE, url: "a.svg" }, { ...JOINTED, url: "b.svg" }];
      Object.assign(MVC, { sel: "mv-t", draft: null, on: "", variant: "" }); renderMovements(); await wait(20);
      const on = $(".mvc-on"), first = [on.value, $(".mvc-misfit").textContent];
      on.value = "img-t1"; on.dispatchEvent(new Event("change")); const second = $(".mvc-misfit").textContent;
      $(".mvc-suited").click(); const third = [on.value, $(".mvc-misfit").textContent];
      return first.join() === "img-t2," && /made for jointed/.test(second) && third.join() === "img-t2," && played.at(-2) === "/a.svg" && played.at(-1) === "/b.svg" || JSON.stringify([first, second, third, played]);
    } finally { back(); $(".mvc-stage")?._stop?.(); S.movements = was.m; S.images = was.i; Object.assign(MVC, was.mvc); $("#main").innerHTML = was.html; }
  });
}

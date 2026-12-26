// Page checks: the 3D player and the makers inside it.
import { wait, GLB_AT } from "./helpers.js";

export default async function (check) {
  const glbAt = GLB_AT;   // (the test suite passes a .glb it uploaded; without one, this check is skipped there)
  if (glbAt) await check("a 3D model read for its poster lets go of its graphics (code review 2026-12-08 #36)", async () => {
    const gls = [], gc = HTMLCanvasElement.prototype.getContext;
    HTMLCanvasElement.prototype.getContext = function (...a) { const g = gc.apply(this, a); if (g && /webgl/.test(a[0])) gls.push(g); return g; };
    try {
      const buf = await (await fetch("/user-data/" + glbAt)).arrayBuffer();
      const r = await p3Read(new File([buf], "m.glb"));
      return !!r?.poster && gls.length >= 1 && gls.every((g) => g.isContextLost()) || JSON.stringify({ poster: !!r?.poster, gls: gls.length, lost: gls.map((g) => g.isContextLost()) });
    } finally { HTMLCanvasElement.prototype.getContext = gc; }
  });

  // (2026-12-09) the add-ons inside the 3D player work in the page: each prop engine that is installed makes a .glb, the Make a prop form
  // opens, builds and shows a preview; the movement maker's BoneDry makes a clip. With none installed this passes (nothing to check).
  await check("the 3D player's own add-ons make props and movements in the page", async () => {
    const a = ADDONS["3d-player"], isGlb = (g) => g instanceof ArrayBuffer && new Uint8Array(g, 0, 4).join() === "103,108,84,70";
    if (!a) return true;
    for (const e of a.propEngines || []) {
      const list = typeof e.recipes === "function" ? await e.recipes() : e.recipes;
      if (!list.length) return e.id + ": no recipes";
      if (!isGlb(await e.build(list[0], {}))) return e.id + ": " + list[0].id + " is not a .glb";
    }
    if (typeof a.makeClip === "function" && !isGlb(await a.makeClip("walk", {}))) return "BoneDry made no clip";
    if ((a.propEngines || []).length) {
      p3PropMaker();
      let state = "";
      for (let i = 0; i < 100 && !/^[✓✗]/.test(state); i++) { await new Promise((r) => setTimeout(r, 200)); state = document.querySelector("#modal-body .p3q-state")?.textContent || ""; }
      const saveOn = !document.querySelector("#modal-body .p3q-go")?.disabled;
      MODAL.dirty = false; $("#modal").close();
      if (!state.startsWith("✓") || !saveOn) return "the Make a prop form: " + state;
    }
    return true;
  });

  // (2026-12-10, owner) Make a 3D model: cards inside cards, each with ← Back; a maker opened from a card has a ← Back too
  await check("Make a 3D model's cards, their makers and the Back buttons", async () => {
    const wait = (ms) => new Promise((r) => setTimeout(r, ms)), body = () => document.querySelector("#modal-body");
    const titles = () => [...body().querySelectorAll("[data-m3d] b")].map((b) => b.textContent).join("|");
    const pick = (k) => body().querySelector(`[data-m3d="${k}"]`).click();
    model3dDialog();
    if (titles() !== "Build from skeleton" + (installed("basic-world") || installed("blocky-world") ? "|Build a 3D world" : "") + "|Draw from scratch|Make a 3D movement") return titles();
    pick("skeleton"); if (titles() !== "Build a prop|Build a character") return titles();
    pick("prop"); if (titles() !== "Sculta|Pixel Studios 3D props maker" + (installed("blocky-world") ? "|Blocky props" : "")) return titles();
    body().querySelector(".m3d-back").click(); pick("character"); if (titles() !== "Pixel Studios 3D character maker" + (installed("blocky-characters") ? "|Blocky character maker" : "")) return titles();
    body().querySelector(".m3d-back").click(); body().querySelector(".m3d-back").click();
    pick("scratch"); if (titles() !== "Draw a prop") return titles();
    pick("prop"); if (titles() !== "Sculta|Pixel Studios 3D props maker") return titles();
    if (installed("prop-maker") && installed("3d-player")) {
      pick("builtin");
      for (let i = 0; i < 40 && !body().querySelector("[data-add]"); i++) await wait(100);
      if (!body().querySelector(".modal-back")) return "Draw a prop has no Back";
      body().querySelector('[data-add="box"]').click();
      let state = "";
      for (let i = 0; i < 80 && !/^[✓✗]/.test(state); i++) { await wait(150); state = body().querySelector(".p3d-state")?.textContent || ""; }
      if (!state.startsWith("✓")) return "drawing a box: " + state;
      MODAL.dirty = false; $("#modal").close();
    } else { MODAL.dirty = false; $("#modal").close(); }
    model3dDialog();
    pick("movement"); if (titles() !== "Build from skeleton|Import a clip file") return titles();
    pick("skeleton"); if (titles() !== "Pixel Studios 3D movements maker" || !body().textContent.includes("Based on BoneDry")) return titles();
    // with an add-on missing, its card says who to ask, and Back returns to the cards
    const addons = S.addons;
    try {
      S.addons = (S.addons || []).filter((a) => a.id !== "movement-maker");
      const had = ADDONS["movement-maker"]; delete ADDONS["movement-maker"];
      pick("maker"); await wait(200);
      const said = body().textContent.includes(ADDON_ASK);
      if (had) ADDONS["movement-maker"] = had;
      if (!said) return "a missing add-on: " + body().textContent.slice(0, 120);
      const back = body().querySelector(".modal-back"); if (!back) return "no Back on the missing add-on message";
      back.click(); await wait(200);
      if (titles() !== "Pixel Studios 3D movements maker") return "Back went to: " + titles();
    } finally { S.addons = addons; MODAL.dirty = false; $("#modal").close(); }
    return true;
  });
}

// Page checks: a page that is drawn stays still (2026-12-26, owner: "the entire page starts glitching"), and the Backgrounds part's side tabs.
import { stand, wait } from "./helpers.js";

export default async function (check) {
  const t = () => (TPL().templates || []).find((x) => x.id === "two-characters") || TPL().templates[0];
  const editor = (scene, ui) => ({ ro: false, ui, mode: scene ? "scene" : "template", base: t(), layers: { all: () => ({}) }, spoken: ["thunder"],
    st: { slots: { ...t().slots }, settings: {}, cast: t().cast ? JSON.parse(JSON.stringify(t().cast)) : null, sfx: [], elements: [], bg_motion: [] } });

  await check("only a request that changes something draws the page again: call() with a POST does, call() with a GET and askStudio() don't", async () => {
    let drawn = 0; const got = [], back = stand(["sendToStudio", "refresh"], [async () => ({ ok: 1 }), async () => { drawn++; }]);
    try {
      for (const f of [() => call("GET", "x"), () => askStudio("x", {}), () => call("POST", "x", {})]) { drawn = 0; await f(); got.push(drawn); }
    } finally { back(); }
    return got.join() === "0,0,1" || got.join();
  });

  await check("the template editor's Sound part asks for its suggested sounds once, however often it is drawn, and never draws the page", async () => {
    let asked = 0, drawn = 0; const was = { ...SFX_ASKED }, back = stand(["sendToStudio", "refresh"], [async () => { asked++; return { suggestions: [] }; }, async () => { drawn++; }]);
    try {
      SFX_ASKED.key = ""; const ed = editor(true, { slot: "sound" });
      for (let i = 0; i < 3; i++) { const box = document.createElement("div"); box.innerHTML = `<div class="sfx-sug-list"></div>`; await sfxSuggest(box, ed, () => {}); }
    } finally { back(); Object.assign(SFX_ASKED, was); }
    return (asked === 1 && drawn === 0) || `asked ${asked}, drawn ${drawn}`;
  });

  await check("no page sends a changing request (call with a POST) just because it was drawn: that would draw it again, for ever", async () => {
    const bad = []; let page = ""; const real = window.call;
    window.call = (method, path, ...more) => { if (method !== "GET") bad.push(`${page}: ${method} ${path}`); return real(method, path, ...more); };
    try { for (page of PAGES.filter((p) => p !== "addon")) { go(page); await wait(70); } await wait(300); }
    finally { window.call = real; go("home"); }
    return !bad.length || bad.join("; ");
  });

  await check("Backgrounds: its tabs stand down the side, the picked one fills the box beside them; the other parts keep their row of tabs", () => {
    const bad = [], host = document.createElement("div"); document.body.append(host);
    try {
      for (const [scene, want] of [[true, "block,settings,scene,motion,elements,instr"], [false, "block,settings,motion,elements,instr"]]) {
        const ed = editor(scene, { slot: "background", itab: "block" }); host.innerHTML = tplEditorGrid(ed);
        const tabs = [...host.querySelectorAll(".tpe-iside [role=tab]")];
        if (tabs.map((x) => x.dataset.itab).join() !== want) bad.push(`${scene ? "scene" : "template"}: ${tabs.map((x) => x.dataset.itab)}`);
        if (host.querySelector(".tpe-insp .tpe-itabs")) bad.push("the row of tabs is still there");
        wireTplEditor(host, ed, () => {});
        tabs.forEach((x) => {
          x.click();
          const open = [...host.querySelectorAll(".tpe-insp .tpe-ip")].filter((p) => !p.hidden).map((p) => p.dataset.ip).join();
          if (open !== x.dataset.itab || x.getAttribute("aria-selected") !== "true") bad.push(`${x.dataset.itab} opens "${open}"`);
          if (!host.querySelector(".tpe-insp-h").textContent.includes(x.querySelector(".tpe-txt").textContent)) bad.push(`${x.dataset.itab}: the box is headed "${host.querySelector(".tpe-insp-h").textContent}"`);
        });
      }
      // Camera has a side menu too, with Transitions and Video style in it; Layouts is Staging's, and both boxes are for their own part
      const cam = editor(false, { slot: "transition", itab: "block" }); host.innerHTML = tplEditorGrid(cam); wireTplEditor(host, cam);
      const names = (at) => [...host.querySelectorAll(at)].map((x) => x.querySelector(".tpe-txt").textContent.trim()).join();
      if (names(".tpe-iside .tpe-part") !== "Block,Settings,Transitions,Video style,Instruction") bad.push(`Camera: ${names(".tpe-iside .tpe-part")}`);
      if (names(".stage-side .tpe-part") !== "Layouts,Cast,Layers,Element-wise") bad.push(`Staging: ${names(".stage-side .tpe-part")}`);
      const was = { ...cam.st.slots }, press = (at) => { const b = host.querySelector(`${at} .tpe-blk:not(.on)`); b.click(); return b.dataset.blk; };
      const tr = press(".tpe-insp"), ly = press(".stage-main");
      if (cam.st.slots.transition !== tr || cam.st.slots.layout !== ly || cam.st.slots.camera !== was.camera) bad.push("a block went to another part");
      cam.pv?.stop();
      host.innerHTML = tplEditorGrid(editor(true, { slot: "sound", itab: "block" }));
      if (host.querySelector(".tpe-iside") || !host.querySelector(".tpe-insp .tpe-itabs")) bad.push("Sound lost its row of tabs");
    } finally { host.remove(); }
    return !bad.length || bad.join("; ");
  });
}

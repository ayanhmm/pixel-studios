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

  await check("Backdrop and Camera: a side menu left of the preview; the entry that merges Block, Settings and Instruction has them as a row of tabs", () => {
    const bad = [], host = document.createElement("div"); document.body.append(host);
    const names = (at) => [...host.querySelectorAll(at)].map((x) => x.querySelector(".tpe-txt").textContent.trim()).join();
    const row = () => [...host.querySelectorAll(".tpe-insp [data-itab]")].map((x) => x.textContent.trim()).join();
    try {
      for (const [scene, want] of [[true, "Kinetics,Background,Atmosphere,Ambient motion"], [false, "Kinetics,Atmosphere,Ambient motion"]]) {
        const ed = editor(scene, { slot: "background", itab: "block" }); ed.st.bg_motion = ["snow", "rain"];
        const draw = () => { host.innerHTML = tplEditorGrid(ed); wireTplEditor(host, ed); }; ed.redraw = draw; draw();
        if (names(".tpe-iside .tpe-part") !== want) bad.push(`${scene ? "scene" : "template"}: ${names(".tpe-iside .tpe-part")}`);
        const order = [...host.querySelector(".tpe-grid").children].map((x) => x.classList.contains("tpe-iside") ? "side" : x.classList.contains("tpe-stage") ? "preview" : x.classList.contains("tpe-insp") ? "box" : "blocks").join();
        if (order !== "blocks,side,preview,box") bad.push(`the order is ${order}`);
        for (const k of [...host.querySelectorAll(".tpe-iside [data-side]")].map((x) => x.dataset.side)) {
          host.querySelector(`.tpe-iside [data-side="${k}"]`).click();
          const on = host.querySelector(`.tpe-iside [data-side="${k}"]`), pane = k.split(":")[1], open = [...host.querySelectorAll(".tpe-insp .tpe-ip")].filter((p) => !p.hidden).map((p) => p.dataset.ip).join();
          if (open !== pane || on.getAttribute("aria-selected") !== "true") bad.push(`${k} opens "${open}"`);
          if (!host.querySelector(".tpe-insp-h").textContent.includes(on.querySelector(".tpe-txt").textContent)) bad.push(`${k}: the box is headed "${host.querySelector(".tpe-insp-h").textContent}"`);
          const two = [...host.querySelectorAll('.tpe-insp .tpe-ip:not([hidden]) [data-atab]')].map((x) => x.textContent.trim()).join();
          if (row().replace(" ·", "") !== (pane === "block" ? "Block,Settings,Instruction" : "") || (pane !== "block" && two !== "Block,Instruction")) bad.push(`${k}: its row of tabs is "${row()}"`);
        }
        ed.pv?.stop();
      }
      // Camera: its own three in Cam tracker, then Transitions and Video style; Layouts is Staging's, and both boxes are for their own part
      const cam = editor(false, { slot: "camera", itab: "block" }); host.innerHTML = tplEditorGrid(cam);
      if (names(".tpe-iside .tpe-part") !== "Cam tracker,Transitions,Video style" || row() !== "Block,Settings,Instruction") bad.push(`Camera: ${names(".tpe-iside .tpe-part")} / ${row()}`);
      cam.ui.slot = "transition"; host.innerHTML = tplEditorGrid(cam); wireTplEditor(host, cam);
      if (names(".stage-side .tpe-part") !== "Layouts,Cast,Layers,Element-wise") bad.push(`Staging: ${names(".stage-side .tpe-part")}`);
      const was = { ...cam.st.slots }, press = (at) => { const b = host.querySelector(`${at} .tpe-blk:not(.on)`); b.click(); return b.dataset.blk; };
      const tr = press(".tpe-insp"), ly = press(".stage-main");
      if (cam.st.slots.transition !== tr || cam.st.slots.layout !== ly || cam.st.slots.camera !== was.camera) bad.push("a block went to another part");
      cam.pv?.stop();
      host.innerHTML = tplEditorGrid(editor(true, { slot: "sound", itab: "block" }));
      if (host.querySelector(".tpe-iside") || row() !== "Block,Settings,SFX,Instruction" || !names(".tpe-grid > .tpe-parts .tpe-part.on").includes("Audio")) bad.push(`Audio: ${row()}`);
    } finally { host.remove(); }
    return !bad.length || bad.join("; ");
  });

  // (2026-12-27, owner: "The tabs and the headers should only show the heading, not the number of selected and all")
  await check("tabs, side menus and headings show their name only, no count, on every page", async () => {
    const bad = new Set(), at = "[role=tab], .re-tab:not(.fx-opt), .sf-item, h1, h2, h3, .re-pane-h, summary:not(.fx-menu summary)";
    const mine = (x) => { const c = x.cloneNode(true); c.querySelectorAll("button, select, input, [hidden]").forEach((y) => y.remove()); return [...c.querySelectorAll(".muted, .badge, .ep-hint, i, b")].some((y) => /^\d+$/.test(y.textContent.trim())); };
    try {
      for (const page of PAGES.filter((p) => p !== "addon")) {
        go(page); await wait(120);
        document.querySelectorAll("#main").forEach((m) => m.querySelectorAll(at).forEach((x) => { if (mine(x)) bad.add(`${page}: ${x.textContent.trim().replace(/\s+/g, " ").slice(0, 40)}`); }));
      }
    } finally { go("home"); }
    return !bad.size || [...bad].join("; ");
  });
}

// Page checks: the film editor add-on.
import { wait, stand } from "./helpers.js";

export default async function (check) {
  // (code review 2026-12-08 #14, #16) the film editor (an add-on: checked when it's installed). Its server calls and
  // the page's redraw are stood in for, so nothing is sent or changed.
  const fakeEditor = () => { const r = document.createElement("div"); r.innerHTML = `<button class="fe-play"></button><span class="fe-saved"></span>`; document.body.appendChild(r);
    Object.assign(FE, { root: r, ctx: { project: "selftest" }, doc: { tracks: [], items: [], media: [] }, els: new Map(), dirty: false, saving: false, playing: false, menu: null }); return r; };
  await check("closing the film editor during a save sends the changes made meanwhile, and asks when they couldn't be saved (code review 2026-12-08 #14)", async () => {
    if (typeof feClose !== "function") return true;
    const sent = [];
    let fail = false, asked = 0;
    const back = stand(["feSend", "refresh", "fePause", "confirm"], [async (m, path, body) => { sent.push(JSON.stringify(body)); if (fail) throw new Error("refused"); return {}; }, () => {}, () => {}, () => { asked++; return false; }]);
    try {
      fakeEditor();
      FE.saving = true; FE.dirty = true; FE.doc.name = "changed meanwhile";
      const closing = feClose();
      await wait(250);
      FE.saving = false;   // the save that was sending ends
      await closing;
      const first = { sent: sent.length, last: sent.at(-1)?.includes("changed meanwhile"), closed: FE.root === null };
      const r = fakeEditor(); fail = true; FE.dirty = true;
      await feClose();
      const second = { asked, open: FE.root === r };
      r.remove(); FE.root = null; FE.dirty = false; clearTimeout(FE.saveT);
      const got = { first, second };
      return JSON.stringify(got) === JSON.stringify({ first: { sent: 1, last: true, closed: true }, second: { asked: 1, open: true } }) || JSON.stringify(got);
    } finally { back(); }
  });
  await check("a piece copied in one film editor isn't pasted into another's files (code review 2026-12-08 #16)", async () => {
    if (typeof filmEditor !== "function") return true;
    const back = stand(["feGet", "refresh", "fePause"], [async () => { throw new Error("stand-in"); }, () => {}, () => {}]);
    try {
      FE.root = null; FE.ctx = { project: "selftest-a" };
      FE.clip = [{ id: "it-x", track: "v1", src: { media: "m-1" }, at: 0, len: 1 }]; FE.clipFrom = "project:selftest-a";
      await filmEditor({ project: "selftest-b" });
      const other = FE.clip;
      FE.clip = [{ id: "it-y" }]; FE.clipFrom = "project:selftest-b";
      await filmEditor({ project: "selftest-b" });
      const same = FE.clip;
      FE.clip = null; FE.clipFrom = undefined;
      return other === null && Array.isArray(same) && same.length === 1 || JSON.stringify({ other, same });
    } finally { back(); FE.root?.remove(); FE.root = null; document.documentElement.classList.remove("fe-open"); }
  });

  await check("the film editor: symbol buttons with names, no video name or shortcuts button; ＋ opens the Add pop-up; short right-click menus with sub-menus; the keys are in Site Settings (2026-12-24)", async () => {
    if (typeof feLayout !== "function") return true;
    const back = stand(["feSave", "feSend", "refresh"], [async () => {}, async () => ({}), () => {}]), bad = [];
    const root = Object.assign(document.createElement("div"), { className: "fe fe-inline", tabIndex: -1 });
    try {
      document.body.append(root);
      const piece = (id, at) => ({ id, track: "v1", src: { media: "m1" }, name: id, at, in: 0, len: 4, speed: 1, volume: 100, fade_in: 0, fade_out: 0 });
      Object.assign(FE, { root, inline: true, ctx: { reel: "selftest" }, els: new Map(), hist: [], fut: [], sel: new Set(), solo: new Set(), t: 0, scenes: {}, voices: [], notes: [], urls: {}, catalog: {}, post: null, binTab: "scenes", busy: "", busyNow: "", menu: null, addBox: null,
        doc: { w: 1080, h: 1920, name: "Selftest film", media: [{ id: "m1", kind: "video", name: "clip", duration: 8, sound: true }], tracks: [{ id: "v2", kind: "video", name: "Overlay" }, { id: "v1", kind: "video", name: "Video" }, { id: "a1", kind: "audio", name: "Voices" }], items: [piece("one", 0), piece("two", 4)] } });
      feLayout();
      const syms = [...root.querySelectorAll(".fe-top .fe-sym")];
      if (syms.length !== 9 || syms.some((b) => b.textContent.trim() || !b.getAttribute("aria-label") || !b.dataset.tip || !b.querySelector("svg"))) bad.push("symbols " + syms.length);
      if (root.querySelector(".fe-keys") || root.querySelector(".fe-top").textContent.includes("Selftest film")) bad.push("the name or the keys button is there");
      if (getComputedStyle(root.querySelector(".fe-screen")).isolation !== "isolate") bad.push("the preview's layers can cover the page's top bar");
      if (!SHORTCUTS.some(([a, r]) => a === "Film editor" && r.length > 15)) bad.push("the keys aren't in Site Settings");
      root.querySelector(".fe-add").click();
      const box = FE.addBox;
      if (!box || box.querySelectorAll("[data-bt]").length !== 6) bad.push("Add");
      const by = root.querySelector(".fe-add").getBoundingClientRect(), bx = box.getBoundingClientRect();
      if (getComputedStyle(box).position !== "absolute" || !(Math.abs(bx.top - by.bottom - 6) < 1.5 || Math.abs(by.top - bx.bottom - 6) < 1.5)) bad.push("the Add pop-up isn't by its button, as a part of the page");
      box?.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", bubbles: true }));
      if (FE.addBox || box?.isConnected) bad.push("Add stays after Esc");
      const right = (el) => el.dispatchEvent(new MouseEvent("contextmenu", { bubbles: true, cancelable: true, clientX: 200, clientY: 200 }));
      const lines = () => [...FE.menu.children].filter((b) => b.matches(".fe-m-line"));
      right(root.querySelector('.fe-item[data-id="one"]'));
      if (lines().length !== 4) bad.push("a piece's menu: " + lines().map((b) => b.textContent));
      const speed = lines().find((b) => /Speed/.test(b.textContent));
      const sub = feSubOpen(speed);
      [...sub.querySelectorAll("button")].find((b) => b.textContent.includes("0.5×")).click();
      if (feItem("one").speed !== 0.5 || feItem("one").len > 4.001 || FE.menu) bad.push("speed " + JSON.stringify(feItem("one")));   // slower, but not into the next piece
      right(root.querySelector('.fe-lane[data-track="v2"]'));
      if (!FE.menu || lines().length !== 3 || FE.menu.querySelectorAll("input[type=range]").length !== 2) bad.push("a track's menu");
      feMenuClose();
      FE.sel = new Set(["one"]); feInsp();
      if (!root.querySelector(".fe-left .fe-place") || root.querySelector(".fe-insp .fe-place") || !root.querySelector('.fe-insp [data-k="speed"]')) bad.push("the two sides");
      return !bad.length || bad.join("; ");
    } finally { clearTimeout(FE.saveT); FE.dirty = false; feMenuClose(); feAddClose(); root.remove(); Object.assign(FE, { root: null, inline: false, doc: null, ctx: null, sel: new Set(), hist: [], fut: [] }); back(); }
  });

  await check("pressing record again during the voice studio's 3-2-1 opens no second microphone (code review 2026-12-08 #23)", async () => {
    if (typeof vsRecord !== "function") return true;   // the voice studio isn't installed
    const md = navigator.mediaDevices, had = Object.getOwnPropertyDescriptor(Navigator.prototype, "mediaDevices");
    let opened = 0, stopped = 0;
    const fake = { getUserMedia: async () => { opened++; return { getTracks: () => [{ stop: () => { stopped++; } }] }; }, enumerateDevices: async () => [] };
    Object.defineProperty(navigator, "mediaDevices", { value: fake, configurable: true });
    const root = document.createElement("div");
    root.innerHTML = `<select class="vs-mic"><option value=""></option></select><input type="checkbox" class="vs-bns"><input type="checkbox" class="vs-countin" checked><div class="vs-count" hidden></div><div class="vs-rec-state"></div>`;
    document.body.appendChild(root);
    try {
      const first = vsRecord(root);
      await wait(50);
      await vsRecord(root);   // a second press during the count-in
      await first;   // (the count-in ends: no pop-up is open here, so it stops and lets the microphone go)
      return opened === 1 && stopped === 1 || JSON.stringify({ opened, stopped });
    } finally {
      root.remove(); delete navigator.mediaDevices; if (!had && md) Object.defineProperty(navigator, "mediaDevices", { value: md, configurable: true });
    }
  });
}

// Page checks: a window from outside the open one opens above it, a file chooser's Cancel closes nothing, and the crop and resize window (2026-12-27).
import { wait } from "./helpers.js";

export default async function (check) {
  const top = () => document.querySelector("#modal"), frames = () => document.querySelectorAll("#modal").length;
  const shut = async () => { for (let i = 0; i < 4 && top().open; i++) { MODAL.dirty = false; top().close(); await wait(60); } };
  const press = (sel) => { const b = document.querySelector(sel); b.dispatchEvent(new PointerEvent("pointerdown", { bubbles: true })); b.click(); };
  const picture = (w, h, draw) => new Promise((ok) => { const cv = Object.assign(document.createElement("canvas"), { width: w, height: h }); draw(cv.getContext("2d")); cv.toBlob((b) => ok(new File([b], "x.png", { type: "image/png" })), "image/png"); });

  await check("windows: Cancel in a file chooser never closes the window it was opened from (the chooser's own cancel travels up)", async () => {
    try {
      modal('<h2>Test</h2><input type="file" class="wa-file">', () => {});
      const e = new Event("cancel", { bubbles: true }); document.querySelector(".wa-file").dispatchEvent(e); await wait(60);
      if (!top().open) return "the window closed";
      top().dispatchEvent(new Event("cancel", { cancelable: true })); await wait(60);   // the window's own: Esc
      return !top().open || "Esc no longer closes it";
    } finally { await shut(); }
  });

  await check("windows: Site Settings, Recently deleted and Export & import open above an open Workshop window, and it is there again, unsaved changes and all", async () => {
    const bad = [], tool = workshopTools().find((t) => !wsMissing(t) && t.tabs?.some((x) => !x.href && !wsMissing(t, x)));
    if (!tool) return true;
    try {
      await openWorkshopTool(tool.id, tool.tabs.find((x) => !x.href && !wsMissing(tool, x)).name);
      for (let i = 0; i < 60 && !top().open; i++) await wait(100);
      if (!top().classList.contains("ws-inline")) return "no window in the page to try it on";
      const mine = top().querySelector("#modal-body").firstElementChild, path = location.pathname; MODAL.dirty = true;
      for (const name of ["site", "bin", "backup"]) {
        press(`[data-menu="${name}"]`); for (let i = 0; i < 40 && frames() < 2; i++) await wait(50);
        if (frames() !== 2 || !top().matches(":modal") || top().contains(mine) || !document.querySelector("#main").contains(mine)) bad.push(name + ": not above it");
        top().dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", bubbles: true, cancelable: true })); await wait(80);
        if (frames() !== 1 || !top().open || !top().contains(mine) || !MODAL.dirty || location.pathname !== path) bad.push(name + ": the window below isn't as it was");
      }
    } finally { await shut(); go("home"); }
    return !bad.length || bad.join("; ");
  });

  await check("windows: one that draws itself again fills its own frame; the page may change while one is above", async () => {
    const bad = []; let ended = 0;
    try {
      modal("<h2>Below</h2>", () => {}, { onClose: () => { ended++; } });
      modal("<h2>Below again</h2>", () => {}); if (frames() !== 1) bad.push("drawn again made a second frame");
      modal("<h2>Above</h2>", () => {}, { popup: true }); if (frames() !== 2 || ended) bad.push("popup: not above, or the one below was ended");
      modal("<h2>Above, its next step</h2>", () => {}); if (frames() !== 2) bad.push("a next step made another frame");
      top().close(); await wait(60);
      if (!/Below again/.test(top().textContent) || !top().open) bad.push("the one below isn't back");
    } finally { await shut(); }
    for (let i = 0; i < 40 && !ended; i++) await wait(50);   // (the "close" event comes a moment later on a busy page)
    if (ended !== 1) bad.push("its tidy-up ran " + ended + " times");
    return !bad.length || bad.join("; ");
  });

  await check("crop and resize: a pixel picture drawn ten times too big, with a border, comes out exact; the box keeps its shape and stays inside; Cancel answers null", async () => {
    const bad = [], colour = (x, y) => [x * 4, y * 4, (x * y) % 256], q = (s) => document.querySelector(".fit-win " + s);
    const file = await picture(700, 660, (g) => { g.fillStyle = "#fff"; g.fillRect(0, 0, 700, 660); for (let y = 0; y < 64; y++) for (let x = 0; x < 64; x++) { g.fillStyle = `rgb(${colour(x, y)})`; g.fillRect(30 + x * 10, 5 + y * 10, 10, 10); } });
    const set = (k, v) => { const i = q(`[data-fit=${k}]`); i.value = v; i.oninput(); }, box = () => ["x", "y", "w", "h"].map((k) => +q(`[data-fit=${k}]`).value);
    const SQUARE = { sizes: [{ name: "64", w: 64, h: 64 }], sharp: true };
    let answer = pictureFit(file, SQUARE); for (let i = 0; i < 60 && !document.querySelector(".fit-win"); i++) await wait(30);
    if (box().join() !== "20,0,660,660") bad.push("first box " + box());
    set("w", 640); set("x", 30); set("y", 5); if (box().join() !== "30,5,640,640") bad.push("typed box " + box());
    q(".fit-yes").click(); const cv = await answer, d = cv.getContext("2d").getImageData(0, 0, 64, 64).data;
    for (let y = 0; y < 64; y++) for (let x = 0; x < 64; x++) if (colour(x, y).some((c, i) => d[(y * 64 + x) * 4 + i] !== c)) { bad.push(`square ${x},${y} is another colour`); y = 64; break; }
    answer = pictureFit(file, SQUARE); for (let i = 0; i < 60 && !document.querySelector(".fit-win"); i++) await wait(30);
    set("w", 9999); const [x, y, w, h] = box(); if (w !== h || x + w > 700 || y + h > 660) bad.push("too big a box: " + box());
    q(".fit-no").click(); if (await answer !== null || document.querySelector(".fit-win")) bad.push("Cancel");
    return !bad.length || bad.join("; ");
  });

  // (2026-12-30, owner: "the voice studio section still remains open") every tool that opens its window in the page
  await check("leaving a Workshop tool closes its window, whichever tool; with changes not saved it asks, and Keep editing goes back to the tool", async () => {
    const bad = [], ask = () => document.querySelector("#ask-save"), one = (t) => t.tabs?.find((x) => !x.href && !x.at && !wsMissing(t, x)), tools = workshopTools().filter((t) => !wsMissing(t) && one(t));
    const open = async (t) => { await openWorkshopTool(t.id, one(t).name); for (let i = 0; i < 40 && !wsDialog().open; i++) await wait(50); await wait(60); return wsDialog().classList.contains("ws-inline"); };
    let tried = 0;
    try {
      for (const t of tools) {
        if (!(await open(t))) continue;   // (the film desk is a part of its page, not a window)
        tried++; MODAL.dirty = false; go("connections", "agents/providers"); await wait(120);
        if (wsDialog().open || document.querySelector("#main").contains(wsDialog()) || /ws-/.test(wsDialog().className)) bad.push(t.id + ": still there on the next page");
        await shut();
      }
      const t = tools[0];
      if (t && await open(t)) {
        const at = location.pathname; MODAL.dirty = true; go("connections", "agents/providers"); await wait(120);
        if (!ask()?.open) bad.push("changes not saved: it did not ask");
        else { [...ask().querySelectorAll("button")].find((b) => /Keep editing/.test(b.textContent)).click(); await wait(300);
          if (location.pathname !== at || !wsDialog().open || !document.querySelector("#ws-pane").contains(wsDialog()) || !MODAL.dirty) bad.push(`Keep editing: ${location.pathname}, ${wsDialog().className}`); }
      }
    } finally { if (ask()?.open) ask().close(); await shut(); go("home"); }
    return (!bad.length && (tried > 0 || !tools.length)) || bad.join("; ") || "no tool opened a window";
  });

  await check("a page chosen in the command palette closes the pop-up that was open; an action keeps it", async () => {
    const bad = [], pick = (x) => { openCommandPalette(); CMDK.shown = [x]; return cmdkPick(0); };
    try {
      go("ideas"); await wait(120); modal("<h2>TEST window</h2>", () => {});
      let ran = 0; await pick({ group: "Actions", label: "TEST", run: () => { ran++; } }); if (!ran || !top().open) bad.push("an action closed it");
      await pick({ group: "Pages", label: "TEST", href: "/instructions" }); await wait(100);
      if (top().open || location.pathname !== "/instructions") bad.push(`a page: ${top().open ? "open" : "closed"} on ${location.pathname}`);
    } finally { await shut(); go("home"); }
    return !bad.length || bad.join("; ");
  });

  await check("crop and resize: a skin on a white background keeps its body's colours (white eyes too), and its empty outer layer is clear", () => {
    if (typeof bkFromImage === "undefined") return true;
    const cv = Object.assign(document.createElement("canvas"), { width: 64, height: 64 }), g = cv.getContext("2d");
    g.fillStyle = "#fff"; g.fillRect(0, 0, 64, 64); g.fillStyle = "#c08050"; g.fillRect(8, 8, 8, 8); g.fillStyle = "#fff"; g.fillRect(9, 12, 1, 1); g.fillStyle = "#a02020"; g.fillRect(40, 8, 8, 2);   // a face with a white eye, and a hat's rim
    const d = bkFromImage(cv).getContext("2d").getImageData(0, 0, 64, 64).data, at = (x, y) => [...d.slice((y * 64 + x) * 4, (y * 64 + x) * 4 + 4)].join();
    const got = [at(8, 8), at(9, 12), at(40, 8), at(40, 12).split(",")[3], at(20, 36).split(",")[3]].join(" ");
    return got === "192,128,80,255 255,255,255,255 160,32,32,255 0 0" || got;
  });

  await check("crop and resize: a skin that fits is taken as it is, one that doesn't is offered the skin sizes", () => {
    if (typeof bkSkinFits === "undefined") return true;   // (the character maker may not be installed)
    const fits = (w, h) => bkSkinFits({ naturalWidth: w, naturalHeight: h });
    return ([[64, 64], [128, 128], [512, 512], [64, 32]].every((x) => fits(...x)) && ![[1024, 1024], [900, 700], [63, 64], [64, 65]].some((x) => fits(...x))
      && BK_SKIN_FIT.sizes.every((s) => fits(s.w, s.h))) || "sizes";
  });
}

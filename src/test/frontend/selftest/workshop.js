// Page checks: the Workshop page with every tool as a card, and the second side column that lists the tools (2026-12-25).
import { wait } from "./helpers.js";

export default async function (check) {
  const col = () => document.querySelector("#sub-rail"), now = () => [...col().querySelectorAll(".sub-item.on")].map((x) => x.dataset.tool).join();
  const until = async (ok) => { for (let i = 0; i < 60 && !ok(); i++) await wait(100); return ok(); };   // (a slow computer: up to 6 s)
  const seen = () => JSON.stringify({ path: location.pathname, page: view.page, tool: view.ws || "", hidden: col().hidden, width: col().getBoundingClientRect().width, body: document.body.className, window: innerWidth });
  const shut = async () => { const m = document.querySelector("#modal"); if (m.open) { MODAL.dirty = false; m.close(); await wait(80); } };

  await check("Workshop: its page shows every tool as a card with a picture and a line; one that isn't installed stays and says who to ask", async () => {
    const bad = [], was = S.addons;
    try {
      go("workshop"); await wait(100);
      const cards = [...document.querySelectorAll("#main .wk-card")];
      if (cards.map((c) => c.dataset.tool).join() !== workshopTools().map((t) => t.id).join()) bad.push("not one card for each tool");
      cards.forEach((c) => { if (!c.querySelector(".wk-pic :is(svg, img)") || !c.querySelector(".wk-text p").textContent) bad.push(c.dataset.tool + " has no picture or words"); });
      if (!/Workshop/.test(document.querySelector("#topbar .tb-title")?.textContent || "")) bad.push("the top bar doesn't say Workshop");
      S.addons = was.filter((a) => a.id !== "voice-studio"); render();
      const gone = document.querySelector('.wk-card[data-tool="voice-studio"]');
      if (!gone?.textContent.includes(ADDON_ASK) || gone.querySelector("[data-does]")) bad.push("a missing tool's card doesn't say who to ask");
      if (col().querySelector('[data-tool="voice-studio"]')) bad.push("a missing tool is in the column");
    } finally { S.addons = was; go("home"); }
    return !bad.length || bad.join("; ");
  });

  await check("Workshop: the side column is there on its page and on every tool's page, marks the one you are on, and is on no other page", async () => {
    const bad = [];
    for (const t of workshopTools().filter((x) => !wsMissing(x))) {
      wsGo(wsToolHref(t));
      if (document.documentElement.scrollWidth > innerWidth) bad.push(`${t.id}: wider than the window`);
      if (!await until(() => !col().hidden && col().getBoundingClientRect().width >= 50 && now() === t.id)) bad.push(`${t.id}: marked "${now()}" ${seen()}`);
    }
    for (const p of ["home", "all", "ideas", "help"]) { go(p); await wait(60); if (!col().hidden || col().getBoundingClientRect().width) bad.push("shows on " + p); }
    go("home");
    return !bad.length || bad.join("; ");
  });

  await check("Workshop: the side column opens by itself on hover, over the page (no button, nothing moves), and keeps each name for screen readers", async () => {
    const bad = []; go("workshop"); await wait(60);
    const rules = [...document.styleSheets].filter((s) => /shell\/workshop\.css/.test(s.href || "")).flatMap((s) => [...s.cssRules]).flatMap((r) => r.cssRules ? [...r.cssRules] : [r]).map((r) => r.cssText);
    if (!rules.some((r) => /#sub-rail:is\(:hover/.test(r) && /width/.test(r) && !/grid-template/.test(r))) bad.push("no hover rule opens it");
    if (rules.some((r) => /:hover/.test(r) && /grid-template-columns/.test(r))) bad.push("opening it moves the page");
    if (col().querySelector("button")) bad.push("it has a button");
    if (col().querySelector('[data-tool="template-editor"]').textContent !== "Template editor") bad.push("a tool has no name");
    go("home");
    return !bad.length || bad.join("; ");
  });

  await check("Workshop: every tool that makes things has its row of tabs, Overview first; each tab names a button of the page that is then not shown twice, and every button named on a card is there", async () => {
    const bad = [], rows = workshopTools().filter((t) => t.tabs).map((t) => t.id).join();
    if (rows !== "voice-studio,music-beds,sound-effects,drawing-desk,cover-maker,watermarks,film-editor,3d-player,blocky-world,3d-scenes,ideas-keeper") bad.push("tabs on: " + rows);
    for (const t of workshopTools().filter((x) => !x.page && !wsMissing(x) && ADDONS[wsPageId(x)]?.page)) {
      const words = [...(t.tabs || []).map((x) => x.button), ...(t.does || [])].filter((w) => typeof w === "string");
      wsGo(wsToolHref(t));
      let there = []; const heads = () => wsHeadButtons(document.querySelector("#main"));
      for (let i = 0; i < 100 && !(there.length >= words.length && words.every((w) => there.includes(w))); i++) { await wait(100); there = heads().map(wsLabel); }
      words.filter((w) => !there.includes(w)).forEach((w) => bad.push(`${t.id} has no "${w}" (${there}) ${seen()} ${document.querySelector("#main").textContent.trim().slice(0, 80)}`));
      const row = [...document.querySelectorAll("#main > .ws-tabs[data-wstool] [data-wstab]")].map((x) => x.dataset.wstab).join();
      if (row !== (t.tabs ? ["Overview", ...t.tabs.map((x) => x.name)].join() : "")) bad.push(`${t.id}: its tabs are "${row}"`);
      (t.tabs || []).filter((x) => x.button && heads().some((b) => wsLabel(b) === x.button && b.offsetWidth)).forEach((x) => bad.push(`${t.id}: "${x.button}" is a tab and a button`));
    }
    go("home");
    return !bad.length || bad.join("; ");
  });

  await check("Workshop: Back returns to the tab open before, and a new idea's window stays when a picture redraws its page", async () => {
    const bad = [], m = document.querySelector("#modal");
    try {
      await openWorkshopTool("music-beds"); await openWorkshopTool("drawing-desk", "SVG code");
      if (!await until(() => location.pathname === "/workshop/drawing-desk/svg-code" && m.open)) bad.push("SVG code didn't open: " + location.pathname);   // (2026-12-26) a tab left before its window opened is not one Back returns to
      await openWorkshopTool("drawing-desk", "Movements"); await until(() => location.pathname === "/workshop/drawing-desk/movements" && m.open);
      if (location.pathname !== "/workshop/drawing-desk/movements") bad.push("at " + location.pathname);
      history.back();
      if (!await until(() => location.pathname === "/workshop/drawing-desk/svg-code" && WS.tab === "SVG code" && m.open)) bad.push("Back: " + location.pathname + " " + WS.tab);
      await until(() => !WS.syncing);
      await openWorkshopTool("ideas-keeper", "Idea board"); renderIdeas();
      if (!m.isConnected || !m.open || !m.closest("#ws-pane") || !document.querySelector("#modal-body #new-idea")) bad.push("the idea's window is gone");
    } finally { MODAL.dirty = false; if (m.open) m.close(); go("home"); }
    return !bad.length || bad.join("; ");
  });

  await check("Workshop: a tab opens its maker in the page and is lit, a prop maker's other way is above it, Overview closes it; an add-on's older address lights its tab", async () => {
    const bad = [], m = document.querySelector("#modal"), lit = () => [...document.querySelectorAll("#main > .ws-tabs .on")].map((x) => x.dataset.wstab).join();
    try {
      if (!wsMissing(workshopTool("voice-studio"))) {
        await openWorkshopTool("voice-studio", "Equaliser");
        if (!(await until(() => m.open)) || !m.classList.contains("ws-inline") || lit() !== "Equaliser") bad.push(`Equaliser: open ${m.open}, lit "${lit()}"`);
        MODAL.dirty = false; document.querySelector('#main > .ws-tabs [data-wstab="Overview"]').click(); await wait(200);
        if (m.open || lit() !== "Overview") bad.push(`Overview didn't close it: lit "${lit()}"`);
      }
      const art = workshopTool("3d-player"), prop = art.tabs.find((x) => x.name === "Props");
      if (!wsMissing(art, prop)) {
        await openWorkshopTool("3d-player", prop.name); await until(() => m.open);
        if (now() !== "3d-player" || lit() !== prop.name || document.querySelectorAll(".ws-ways:not([hidden]) button").length !== wsWays(prop).length) bad.push(`${prop.name}: lit "${lit()}" in "${now()}"`);
      }
      await shut();
      if (installed("3d-characters")) { go("addon", "3d-characters"); await wait(80); if (now() !== "3d-player" || lit() !== "Characters") bad.push(`/addon/3d-characters: lit "${lit()}" in "${now()}"`); }
    } finally { await shut(); go("home"); }
    return !bad.length || bad.join("; ");
  });

  await check("Workshop: the one Props tab offers both prop makers, only the installed one when one is missing, and either add-on's address leads to it", () => {
    const t = workshopTool("3d-player"), x = t.tabs.find((y) => y.name === "Props"), was = S.addons, bad = [];
    const have = (...ids) => { S.addons = ["3d-player", ...ids].map((id) => ({ ...(was || []).find((a) => a.id === id), id })); return wsWays(x).map(([w]) => w.split(":")[0]).join(); };
    try {
      if (have("prop-maker", "sculta-prop-maker") !== "Prop maker,Prop maker,Sculta,Sculta") bad.push("both: " + wsWays(x).length);
      if (have("sculta-prop-maker") !== "Sculta,Sculta" || wsMissing(t, x)) bad.push("Sculta alone");
      if (have("prop-maker") !== "Prop maker,Prop maker" || wsMissing(t, x)) bad.push("prop maker alone");
      have(); if (!wsMissing(t, x)) bad.push("neither: not said");
      for (const id of x.any) if (workshopTool(id) !== t) bad.push(id + " leads elsewhere");
    } finally { S.addons = was; }
    return !bad.length || bad.join("; ");
  });

  await check("Workshop: Sound, Pictures and Video are sections of their own, and the three sound tools show one kind each", async () => {
    const bad = [], heads = WORKSHOP.map(([g]) => g).join();
    if (!heads.startsWith("Sound,Pictures,Video,")) bad.push("sections: " + heads);
    if (wsMissing(workshopTool("voice-studio"))) return !bad.length || bad.join("; ");
    const was = S.audio, made = { created: "2026-12-25", duration: 3, file: "x.wav" };
    try {
      S.audio = [{ id: "st-v", name: "v", tags: ["user recording"], ...made }, { id: "st-m", name: "m", music: { mood: "calm", key: "C" }, ...made }, { id: "st-e", name: "e", recipe: { layers: [1] }, ...made }];
      for (const [id, want] of [["voice-studio", "st-v"], ["music-beds", "st-m"], ["sound-effects", "st-e"]]) {
        wsGo(wsToolHref(workshopTool(id))); await wait(80);
        const got = [...document.querySelectorAll("#main .vsp-card")].map((c) => c.dataset.id).join();
        if (got !== want) bad.push(`${id} lists ${got}`);
      }
    } finally { S.audio = was; go("home"); }
    return !bad.length || bad.join("; ");
  });

  await check("Workshop: the cover maker and watermark maker have an Overview and a desk; the cover on the desk is still there when you come back, and a watermark opens on the desk", async () => {
    const bad = [], lit = () => document.querySelector("#main > .ws-tabs .on")?.dataset.wstab;
    const was = S.watermarks;
    try {
      if (!wsMissing(workshopTool("cover-maker"))) {
        await openWorkshopTool("cover-maker"); if (!(await until(() => document.querySelector("#main .cvt-card")))) bad.push("no cover templates on its Overview");
        await openWorkshopTool("cover-maker", "Cover desk"); await until(() => document.querySelector("#main .cvm-title"));
        if (lit() !== "Cover desk") bad.push(`cover desk: lit "${lit()}"`);
        const box = document.querySelector("#main .cvm-title"); if (box) box.value = "Selftest";
        await openWorkshopTool("cover-maker"); await until(() => document.querySelector("#main .cvt-card"));
        await openWorkshopTool("cover-maker", "Cover desk"); await until(() => document.querySelector("#main .cvm-title"));
        if (document.querySelector("#main .cvm-title")?.value !== "Selftest") bad.push("the cover on the desk was lost");
        CVM.desk?.remove(); CVM.desk = null;
      }
      if (!wsMissing(workshopTool("watermarks"))) {
        S.watermarks = [{ id: "wm-selftest", name: "Mine", kind: "text", text: "a" }];
        await openWorkshopTool("watermarks"); await wait(80);
        document.querySelector('#main [data-wm="wm-selftest"]')?.click(); await wait(80);
        if (lit() !== "Watermark desk" || document.querySelector("#main .we-name")?.value !== "Mine") bad.push("a watermark didn't open on the desk");
        document.querySelector("#main .we-cancel")?.click(); await wait(80);
        if (lit() !== "Overview") bad.push("closing it didn't go back to Overview");
      }
    } finally { S.watermarks = was; go("home"); }
    return !bad.length || bad.join("; ");
  });

  await check("Workshop: the equaliser's ＋ on a part of the sound makes one point and moves it; a sound effect's picture and sliders keep to its limits", () => {
    if (typeof eqEditor !== "function" || typeof sxShape !== "function") return true;   // not in this install
    const host = document.createElement("div"), bad = []; document.body.append(host);
    try {
      let n = 0; const ed = eqEditor(host, { bands: [], gain: 0 }, () => n++), more = host.querySelectorAll(".eq-more")[4];
      more.click(); more.click();
      if (ed.st.bands.length !== 1 || ed.st.bands[0].gain !== 3 || n !== 2) bad.push("＋ gave " + JSON.stringify(ed.st.bands));
      host.querySelector(".eq-flat").click(); if (ed.st.bands.length) bad.push("not flat");
      for (const f of [...Object.values(EQ_F), ...SX_WHOLE, ...Object.values(SX_KEYS).flat()]) if (sdFrom(f, 0) !== f.lo || sdFrom(f, SD_STEPS) !== f.hi || Math.abs(sdFrom(f, sdTo(f, f.def)) - f.def) > Math.max(f.step, f.def * 0.03)) bad.push(f.k + " slider");
      if (/NaN|undefined/.test(sxShape({ source: "sine", repeat: { count: 3, every: 0.2 } }, 1, 60, 20))) bad.push("picture");
    } finally { host.remove(); }
    return !bad.length || bad.join("; ");
  });

  await check("a guide that loads slowly isn't drawn over the page opened meanwhile", async () => {
    const real = window.fetch, keep = { ...DOCS }; let asked = 0;
    try {
      for (const k in DOCS) delete DOCS[k];
      window.fetch = async (url, ...more) => { if (!String(url).startsWith("/api/docs/")) return real(url, ...more); asked++; const r = await real(url, ...more); await wait(400); return r; };
      go("help"); await wait(50); go("workshop"); await wait(1200);
      return (asked === 1 && !!document.querySelector("#main .wk-card") && !document.querySelector("#doc-toc")) || JSON.stringify([asked, seen(), document.querySelector("#main").textContent.trim().slice(0, 80)]);
    } finally { window.fetch = real; Object.assign(DOCS, keep); go("home"); }
  });

  await check("Workshop: a menu opened from the left menu shows in front of the side column", async () => {
    go("workshop"); await until(() => document.body.classList.contains("has-sub-rail"));
    const b = document.querySelector('[data-rail-group="library"]'), z = (el) => Number(getComputedStyle(el).zIndex) || 0;
    try { openFly(b); await wait(60);   // (with less motion asked for, as on a Windows server, a style is only there a moment later)
      return z(document.querySelector("#sidebar")) > z(col()) || `menu ${z(document.querySelector("#sidebar"))}, column ${z(col())}, menu there: ${!!document.querySelector("#sidebar #rail-fly")} ${seen()}`; }
    finally { closeFly(); go("home"); }
  });

  await check("Workshop: Blocky art lists characters, worlds and props together, and every card's Edit opens that 3D thing", async () => {
    const maker = ADDONS["3d-player"], bad = [];
    if (!ADDONS["blocky-world"]?.page || !maker) return true;   // not in this install
    const was = S.images, edit = maker.editModel, got = [];
    try {
      const pic = (S.images || [])[0]?.url || "graphics/app-icons/images.svg";
      S.images = ["character", "world", "prop"].map((k) => ({ id: "selftest-" + k, name: k, url: pic, model: k === "world" ? undefined : "media/selftest.glb", tags: ["blocky " + k], created: "2026-12-25" }));
      maker.editModel = (x) => { got.push(x.id); };
      go("addon", "blocky-world"); await wait(100);
      const cards = [...document.querySelectorAll("#main .ws-card")].map((c) => c.dataset.id).sort().join();
      if (cards !== "selftest-character,selftest-prop,selftest-world") bad.push("cards: " + cards);
      for (const k of ["character", "prop"]) document.querySelector(`#main .ws-card[data-id="selftest-${k}"] .ws-edit`)?.click();
      if (got.join() !== "selftest-character,selftest-prop") bad.push("Edit gave " + got);
    } finally { S.images = was; maker.editModel = edit; go("home"); }
    return !bad.length || bad.join("; ");
  });
}

// Page checks: the Library's Edit pop-up, Site Settings, the character makers' side menus and the Workshop's Walk around tabs, laid out
// anew on 2026-12-26 (owner). Nothing is saved here.
import { wait, stand } from "./helpers.js";

const body = () => document.querySelector("#modal-body"), all = (s, r = document) => [...r.querySelectorAll(s)];
const shut = async () => { MODAL.dirty = false; document.querySelector("#modal")?.close?.(); await wait(30); };
const until = async (what) => { for (let i = 0; i < 60 && !what(); i++) await wait(50); return !!what(); };

export default async function (check) {
  await check("Edit: a picture, a sound and a video each show the thing with its facts, a side menu of symbols, and Details below whichever part is open", async () => {
    const bad = [], made = { created: "2026-12-26T10:00:00", tags: ["x"], url: "logo.svg", file: "logo.svg" };
    const things = { images: { id: "selftest-im", name: "A picture", kind: "picture", ...made }, audio: { id: "selftest-au", name: "A sound", kind: "effect", duration: 65, ...made }, videos: { id: "selftest-vi", name: "A video", duration: 3, ...made } };
    const was = { images: S.images, audio: S.audio, videos: S.videos }, tabWas = { ...ME_TAB };
    try {
      for (const [kind, x] of Object.entries(things)) {
        S[kind] = [...(S[kind] || []), x]; mediaEdit(kind, x.id, "about"); await wait(40);
        const r = body(), tabs = all(".me-sided > .mk-side .re-tab", r), open = () => all(".me-pane", r).filter((p) => !p.hidden).map((p) => p.dataset.mp).join();
        if (!r.querySelector({ images: ".me-pic", audio: ".me-audio", videos: ".me-video" }[kind]) || all(".me-facts dt", r).length < 2) bad.push(kind + ": the thing or its facts");
        if (tabs.some((t) => !t.querySelector("svg") || !t.textContent.trim())) bad.push(kind + ": a tab without a symbol or a name");
        if (tabs.map((t) => t.dataset.me).join() !== { images: "about,variants,cutout,alerts,score", audio: "about,alerts,score", videos: "about,alerts,score" }[kind]) bad.push(kind + ": " + tabs.map((t) => t.dataset.me));
        for (const t of tabs) { t.click(); if (open() !== t.dataset.me) bad.push(`${kind}: ${t.dataset.me} opened ${open()}`); }
        if (all(".dt-board .dt-name", r).length !== 1 || !r.querySelector(".dt-board [data-save]") || r.querySelector(".me-pane .dt-board")) bad.push(kind + ": Details");
        await shut();
      }
    } finally { Object.assign(S, was); Object.keys(ME_TAB).forEach((k) => delete ME_TAB[k]); Object.assign(ME_TAB, tabWas); }
    return !bad.length || bad.join("; ");
  });
  await check("Edit: a 3D world's recipe isn't shown in its description, and saving keeps it", async () => {
    const recipe = '\n[3D recipe] {"kind":"beach"}', x = { id: "selftest-wd", name: "A world", kind: "picture", url: "logo.svg", description: "A quiet beach." + recipe, tags: [] }, was = S.images, sent = [];
    S.images = [...(S.images || []), x];
    const back = stand(["call", "refresh"], [async (how, path, more) => { sent.push(more); return {}; }, async () => {}]);
    try {
      mediaEdit("images", x.id, "about"); await wait(40);
      const box = body().querySelector("[name=description]"), shown = box.value; box.value = "A loud beach.";
      body().querySelector(".dt-board [data-save]").click(); await until(() => sent.length);
      return (shown === "A quiet beach." && sent[0]?.description === "A loud beach." + recipe) || `${shown} | ${sent[0]?.description}`;
    } finally { back(); S.images = was; await shut(); }
  });

  await check("Edit: a saved 3D world has a Walk around tab of its own, made only when pressed; another picture has none", async () => {
    if (!ADDONS["3d-player"]?.editTabs || !ADDONS["basic-world"]) return true;
    const w = { id: "selftest-walk", name: "A world", kind: "picture", url: "logo.svg", description: 'A beach.\n[3D recipe] {"kit":"basic-world","biome":"beach"}', tags: ["3d world"] }, plain = { ...w, id: "selftest-plain", description: "A beach." };
    const was = S.images, tab = ME_TAB.images, bad = []; let made = 0, stopped = 0;
    S.images = [...(S.images || []), w, plain];
    const back = stand(["wdWalk"], [async (o) => { made++; o.host.innerHTML = '<button type="button" class="wd3-stop">x</button>'; o.host.firstChild.onclick = () => { stopped++; o.host.innerHTML = ""; o.onStop?.(); }; }]);
    try {
      mediaEdit("images", plain.id, "about"); await wait(40);
      if (body().querySelector('[data-me="walk"]')) bad.push("a picture with no recipe has the tab");
      await shut(); mediaEdit("images", w.id, "about"); await wait(40);
      const t = body().querySelector('[data-me="walk"]');
      if (!t) return "no Walk around tab";
      if (made) bad.push("made before it was asked for");
      t.click(); if (made !== 1 || body().querySelector('[data-mp="walk"]').hidden || !body().querySelector(".me-grid.solo")) bad.push("pressing it did not open the place at full width");
      body().querySelector('[data-me="score"]').click(); t.click(); if (made !== 1) bad.push("it was made again");
      if (modalDirty()) bad.push("walking counts as a change to save");
      await shut(); for (let i = 0; i < 40 && !stopped; i++) await wait(50);   // (the "close" event comes a moment later on a busy page)
      if (stopped !== 1) bad.push("closing Edit left it running");
    } finally { back(); S.images = was; ME_TAB.images = tab; await shut(); }
    return !bad.length || bad.join("; ");
  });

  await check("Walk around: Reset position goes back to the front view and leaves the time and speed alone", async () => {
    if (!ADDONS["3d-player"]?.editTabs || !ADDONS["basic-world"]) return true;
    const host = document.createElement("div"), kit = WD_KITS["basic-world"], was = kit.scene, aims = []; document.body.append(host);
    host.style.cssText = "position:fixed;left:0;top:0;width:600px";
    kit.scene = async () => ({ w: { size: 40, hx: 20, hz: 11, ground: 3, top: new Int16Array(1600).fill(3) }, at: () => 3, aim: (c) => aims.push(JSON.stringify(c.pos.map(Math.round))), draw() {}, dispose() {} });
    try {
      await wdWalk({ spec: { ...kit.defaults, kit: "basic-world", name: "x", biome: "meadow", time: "noon", weather: "clear", models: [] }, host });
      const q = (x) => host.querySelector(x), next = async () => { const n = aims.length; for (let i = 0; i < 40 && aims.length < n + 3; i++) await wait(50); return aims.at(-1); };
      const first = await next(); q(".wd3-view").value = "bird"; q(".wd3-view").onchange({ target: q(".wd3-view") }); q(".wd3-fast").click(); const speed = q(".wd3-pace").textContent, moved = await next();
      q(".wd3-reset").click(); const back = await next();
      const ok = first && moved !== first && back === first && q(".wd3-view").value === "front" && q(".wd3-pace").textContent === speed;
      q(".wd3-slow").click(); q(".wd3-stop").click(); return ok || [first, moved, back, q(".wd3-view")?.value].join(" | ");
    } finally { kit.scene = was; host.remove(); }
  });

  await check("Site Settings: every page opens from the side menu with its own heading and what it is for, and nothing on it scrolls inside the page's own scroll", async () => {
    const bad = [], m = () => document.querySelector("#modal");
    try {
      siteSettings({ group: "appearance" }); await wait(60);
      const groups = all("[data-ss-group]", m()).map((b) => b.dataset.ssGroup);
      if (groups.some((g) => !SS_LOOK[g])) bad.push("no colour or line for one of " + groups);
      for (const g of groups) {
        m().querySelector(`[data-ss-group="${g}"]`).click(); await wait(30);
        const subs = all("[data-ss-pick]", m()).map((b) => b.dataset.ssPick);
        for (const s of subs.length ? subs : [""]) {
          if (s) { all("[data-ss-pick]", m()).find((b) => b.dataset.ssPick === s).click(); await wait(30); }
          const h = m().querySelector(".ss-head"), name = s || SS_GROUPS.find(([k]) => k === g)[2];
          if (h.querySelector("h3").textContent !== name || !h.querySelector("p")?.textContent || !h.querySelector("svg")) bad.push(`${g}/${s}: heading`);
          if (!m().querySelector(".ss-pane").children.length || m().querySelector(".ss-pane .cap10")) bad.push(`${g}/${s}: page`);
        }
      }
    } finally { await shut(); }
    return !bad.length || bad.join("; ");
  });
  await check("Site Settings: a choice about looks has a picture of each option, and pressing one picks it", async () => {
    const was = prefs.topTabs || "open", bad = [];
    try {
      siteSettings({ group: "appearance" }); await wait(60);
      for (const id of Object.keys(SS_PICS)) {
        const tiles = all(`[data-ss="${id}"] .ss-tile`), options = SITE_SETTINGS.find((s) => s.id === id).options;
        if (tiles.length !== options.length || tiles.some((t) => !t.querySelector("svg"))) bad.push(id);
        if (tiles.filter((t) => t.getAttribute("aria-pressed") === "true").length !== 1) bad.push(id + ": which is on");
      }
      document.querySelector('[data-ss=toptabs] .ss-tile[data-v="names"]').click(); await wait(60);
      if (prefs.topTabs !== "names" || !document.querySelector('[data-ss=toptabs] .ss-tile[data-v="names"].on')) bad.push("pressing one");
    } finally { applyTopTabs(was); await shut(); }
    return !bad.length || bad.join("; ");
  });
  await check("Site Settings: the search finds settings, pages and shortcuts, a page opens from it, and it says when there is nothing", async () => {
    const type = async (t) => { const q = document.querySelector(".ss-q"); q.value = t; q.dispatchEvent(new Event("input", { bubbles: true })); await wait(40); };
    try {
      siteSettings({ group: "appearance" }); await wait(60);
      await type("autosave"); const setting = !!document.querySelector('.ss-pane [data-ss="autosave"]');
      await type("feature flags"); const open = document.querySelector('.ss-pane [data-ss-open="devtools"][data-sub="Feature flags"]'); open?.click(); await wait(40);
      const opened = document.querySelector(".ss-head h3").textContent, cleared = document.querySelector(".ss-q").value === "";
      await type("zzqq<b>"); const none = !!document.querySelector(".ss-none") && !document.querySelector(".ss-head h3 b");
      return (setting && opened === "Feature flags" && cleared && none) || `${setting} ${opened} ${cleared} ${none}`;
    } finally { await shut(); }
  });

  await check("the character makers have a side menu: each part opens alone, and the pictures on the body have one of their own", async () => {
    const bad = [];
    if (installed("blocky-characters")) {
      ADDONS["blocky-characters"].build();
      if (!await until(() => body()?.querySelector(".mk-sided > .mk-side .re-tab"))) bad.push("blocky: no side menu");
      else {
        const names = () => all("#modal-body .mk-side .re-tab").map((t) => t.querySelector(".mk-tab-word, span:last-of-type")?.textContent.trim() || t.textContent.trim()), n = names().length;
        if (n < 4) bad.push("blocky: " + names());
        for (let i = 0; i < n; i++) { all("#modal-body .mk-side .re-tab")[i].click(); await wait(30); if (all("#modal-body .mk-side .re-tab.on").length !== 1 || !all("#modal-body .mk-side .re-tab")[i].matches(".on")) bad.push("blocky: part " + i); }
      }
      await shut();
    }
    return !bad.length || bad.join("; ");
  });
  await check("a page that draws itself again never shows its old heading: it is in the top bar before the screen is painted", async () => {
    const bad = [], frame = () => new Promise((r) => requestAnimationFrame(r));
    const seen = () => all("#main h2").filter((h) => h.offsetParent && !h.closest("dialog") && !h.matches(".tb-moved")).map((h) => h.textContent.trim().slice(0, 30)).join();
    try {
      for (const [page, id] of [["instructions", "styles"], ["instructions", "guides"], ["captions"], ["watermarks"], ["templates", "movements"], ["templates", "images"]]) {
        go(page, id); await wait(250); const settled = seen();
        render(); await frame(); if (seen() !== settled) bad.push(`${page}: ${seen()}`);
      }
      go("instructions", "styles"); await wait(250); const settled = seen();
      for (let i = 0; i < 2; i++) { all("#main .sf-item")[1].click(); await frame(); if (seen() !== settled) bad.push("a folder pressed: " + seen()); }
    } finally { sfPick(LIBS.styles.searchKey, ""); go("home"); }
    return !bad.length || bad.join("; ");
  });
  await check("Workshop: Walk around has a tab beside Worlds in both kinds of 3D art, and only lists worlds it can walk in", async () => {
    const bad = [], was = S.images, add = (id, kit, recipe) => ({ id, name: id, kind: "picture", url: "logo.svg", tags: ["3d world", "blocky world"], description: recipe ? `x\n[3D recipe] {"kit":"${kit}"}` : "x" });
    try {
      for (const kit of ["basic-world", "blocky-world"]) {
        const tool = workshopTools().find((t) => (t.tabs || []).some((x) => x.name === "Walk around" && x.addon === kit));
        if (!installed(kit) || !installed("3d-player")) continue;
        if (!tool || tool.tabs.findIndex((x) => x.name === "Walk around") !== tool.tabs.findIndex((x) => x.name === "Worlds") + 1) { bad.push(kit + ": no tab beside Worlds"); continue; }
        S.images = [{ ...add("selftest-in", kit, true), tags: [WD_KITS[kit].tag] }, { ...add("selftest-out", kit, false), tags: [WD_KITS[kit].tag] }];
        ADDONS[kit].walkDesk(); await until(() => document.querySelector(".wd-walkdesk"));
        const names = all(".wd-walkdesk .wd-place").map((x) => x.textContent).join(); if (!names.includes("selftest-in") || names.includes("selftest-out")) bad.push(`${kit}: ${names}`);
        await shut();
        S.images = []; ADDONS[kit].walkDesk(); await wait(60); if (!document.querySelector(".wd-walkdesk .sf-empty, #modal-body .sf-empty")) bad.push(kit + ": nothing said when there is no world");
        await shut();
      }
    } finally { S.images = was; await shut(); }
    return !bad.length || bad.join("; ");
  });
}

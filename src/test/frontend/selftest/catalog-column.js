// Page checks: the Catalog's side column (2026-12-27, owner: "turn it into the workshop style", named as in the template editor, a page for each category).
import { wait } from "./helpers.js";

export default async function (check) {
  const open = async (path) => {
    history.pushState({}, "", path); window.dispatchEvent(new PopStateEvent("popstate"));
    for (let i = 0; i < 50 && !(location.pathname === path && document.querySelector("#main .tp-card, #main .empty, #main .card")); i++) await wait(100);
    await wait(250);
  };
  const col = () => document.querySelector("#sub-rail"), names = () => [...col().querySelectorAll(".sub-name")].map((x) => x.textContent);
  const title = () => document.querySelector("#topbar .tb-title, #topbar h1, #topbar b")?.textContent.trim() || document.querySelector("#topbar").textContent.trim();

  await check("Catalog: its button opens the page, with the side column beside the left menu; the Library has none", async () => {
    try {
      const b = document.querySelector('#rail-conn a[href="/catalog/browse-all"]');
      if (!b) return "no Catalog link in the left menu";
      b.click(); await wait(400);
      const there = location.pathname === "/catalog/browse-all" && !col().hidden && document.body.classList.contains("has-sub-rail"), menu = !!document.querySelector("#rail-fly");
      const on = [...col().querySelectorAll(".sub-item.on")].map((x) => x.textContent.trim()).join();
      go("library", "images"); await wait(300);
      return there && !menu && on === "Browse all" && col().hidden || JSON.stringify({ there, menu, on, library: !col().hidden });
    } finally { go("home"); }
  });

  await check("Catalog: every page opens with its group marked in the column and heading it, and its own tab lit in the group's row", async () => {
    const bad = [];
    try {
      for (const p of catalogPages()) {
        await open(addr("templates", p.id));
        const on = [...col().querySelectorAll(".sub-item.on")].map((x) => x.querySelector(".sub-name").textContent).join();
        const g = catalogGroups().find((x) => x.pages.some((y) => y.id === p.id)), row = [...document.querySelectorAll("#main > .cat-tabs .re-tab")].map(tabWords).join(), lit = [...document.querySelectorAll("#main > .cat-tabs .re-tab.on")].map(tabWords).join();
        if (on !== g.name) bad.push(`${p.id}: the column marks "${on}"`);
        if (!title().startsWith(g.name)) bad.push(`${p.id}: headed "${title().slice(0, 40)}"`);
        if (g.pages.length > 1 ? row !== g.pages.map((x) => x.name).join() || lit !== p.name : row) bad.push(`${p.id}: tabs "${row}", lit "${lit}"`);
        if (document.querySelector("#main .mi-nav, #main .cat-menu")) bad.push(`${p.id}: still has a row of categories`);
      }
    } finally { go("home"); }
    return !bad.length || bad.join("; ");
  });

  await check("Catalog: its block pages are called what the template editor calls them, and as the studio's own list of kinds does", () => {
    const t = TPL().templates[0], ed = { ro: false, mode: "template", base: t, ui: {}, layers: { all: () => ({}) }, st: { slots: { ...t.slots }, settings: {}, sfx: [], elements: [], bg_motion: [] } };
    const editor = ["background", "big_text", "camera"].flatMap((k) => tpeSide(ed, k).map((x) => x[1])), list = catalogPages().map((p) => p.name);
    const gone = editor.filter((n) => n !== "Atmosphere" && !(n === "Video style" && !installed("video-styles")) && !list.includes(n));   // (Atmosphere has no blocks, so no page)
    const kinds = BLOCK_KINDS.filter((k) => !list.includes(catalogKind(k).name)), told = TPL().kinds.filter(([k, n]) => KIND_NAMES[k] && n !== KIND_NAMES[k]).map(([, n]) => n);
    return !gone.length && !kinds.length && !told.length || JSON.stringify({ gone, kinds, told });
  });

  await check("Catalog: Smart overlays stands in In the scene; Text holds Motion effects, a tab for each effect, and Typography", () => {
    const at = Object.fromEntries(catalogSections().map(([n, list]) => [n, list.map((g) => g.name)])), tabs = (id) => catalogGroups().find((g) => g.id === id)?.pages.map((p) => p.name).join(), bad = [];
    if (installed("explainer-blocks") && !at["In the scene"].includes("Smart overlays")) bad.push("In the scene: " + at["In the scene"]);
    if (at["Over the scene"] || at.Text.at(-1) !== "Typography" || tabs("typography") !== "Title text,Captions") bad.push(`Text: ${at.Text}; ${tabs("typography")}`);
    if (TPL_ADDON_TABS["motion-effects"] && tabs("motion-effects") !== ["All effects", ...ADDONS["motion-effects"].effects().map((e) => e.name)].join()) bad.push("effects: " + tabs("motion-effects"));
    return !bad.length || bad.join("; ");
  });

  await check("Catalog: /catalog/explainers opens its first page, and each page shows only its own", async () => {
    const bad = [];
    try {
      for (const [key, at] of [["explainers", "xb"]]) {
        const pages = catalogPages().filter((p) => p.id.startsWith(key + "/")); if (!pages.length) continue;
        await open(`/catalog/${key}`);
        if (catalogNow() !== pages[0].id) bad.push(`${key} opens ${catalogNow()}`);
        const seen = [];
        for (const p of pages) { await open(addr("templates", p.id)); const ids = [...document.querySelectorAll(`#main [data-${at}]`)].map((x) => x.dataset[at] + ":" + (x.dataset.look || "")); if (!ids.length) bad.push(`${p.id}: no cards`); seen.push(...ids); }
        if (new Set(seen).size !== seen.length) bad.push(`${key}: a card is on two pages`);
      }
    } finally { go("home"); }
    return !bad.length || bad.join("; ");
  });

  await check("Catalog: Browse all has a card for every group; its buttons open that page, and Motion effects shows every effect or the one picked", async () => {
    const bad = [];
    try {
      await open("/catalog/browse-all");
      const heads = [...document.querySelectorAll("#main .wk-head")].map((x) => x.textContent).join(), column = [...col().querySelectorAll(".sub-cap")].map((x) => x.textContent).join();
      if (heads !== catalogSections().map(([n]) => n).join() || column !== heads) bad.push(`sections: page "${heads}", column "${column}"`);
      const cards = [...document.querySelectorAll("#main .wk-card")], names = cards.map((c) => c.querySelector("h3").textContent.trim()).join();
      if (names !== catalogGroups().map((g) => g.name).join()) bad.push(names);
      cards.find((c) => c.dataset.tool === "rigging").querySelector('[data-does="poses"]').click(); await wait(400);
      if (location.pathname !== "/catalog/poses") bad.push(`Poses opens ${location.pathname}`);
      if (TPL_ADDON_TABS["motion-effects"]) {
        const effects = () => new Set([...document.querySelectorAll("#main [data-mfx]")].map((x) => x.dataset.mfx));
        await open("/catalog/motion-effects"); const all = effects(), one = [...all][0];
        await open(`/catalog/motion-effects/${one}`);
        if (all.size < 2 || effects().size !== 1 || catalogNow() !== `motion-effects/${one}`) bad.push(`effects: ${all.size}, then ${effects().size}`);
      }
    } finally { go("home"); }
    return !bad.length || bad.join("; ");
  });
}

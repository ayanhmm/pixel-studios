// ------------------------------------------------------------ Left rail: the pages of a group open from its picture (2026-12-17)
// Concepts, Prompts, Branding, Catalog and Library each hold several pages (Connections: video, image, audio, AI agents…). Those used to
// be a row of tabs at the top of every page. Now the row is gone and pressing the group's picture in the rail opens a small menu
// (like Settings) with its pages; the sections inside one page (the second row of tabs) stay on the page.
let CAT_TAB = "templates";
const LIBRARY_TABS = ["audios", "images", "videos"];   // the Library menu's pages; the rest of /catalog/… belong to Catalog
const catTab = () => (TP_TABS.includes(view.reelId) || TPL_ADDON_TABS[view.reelId]) ? view.reelId : "templates";
const onCatalogTab = (k) => (view.page === "templates" || view.page === "template") && catTab() === k;   // the Catalog page showing (catalogNav, js/videos/page/cards.js, says which)
// (2026-12-18, owner) Workshop (was "Tools"): the add-ons that are tools to work in (drawing desk, voice studio…), one click from the left menu. An add-on that is not
// there is not listed; with none of them, the menu says to contact the administrator (above Template editor, which is always there). An add-on adds itself by having a page (ADDONS[id].page).
const TOOL_ADDONS = [["voice-studio", "music"], ["drawing-desk", "effects"], ["film-editor", "clip"], ["cover-maker", "thumbnail"], ["3d-player", "aspects"], ["3d-characters", "pose"], ["blocky-characters", "pose"], ["blocky-world", "blocks"], ["movement-maker", "movement"], ["prop-maker", "blocks"], ["sculta-prop-maker", "blocks"], ["studio-packs", "templates"]];
// (2026-12-19, owner) some Workshop pages are tabs of another one: the 3D character maker is a tab of the 3D player, the cover maker
// and the watermark maker are tabs of the film editor. Each stays its own add-on with its own address (/addon/3d-characters,
// /addon/cover-maker, and /addon/watermarks for the watermark maker); the tab row of the page they belong to links them
// (ui/workshop-sections.js), and the Workshop menu lists them on their own only when that page isn't there.
const WS_GROUPS = [["3d-player", [["3d-characters", "3D character maker"], ["blocky-characters", "Blocky character maker"], ["blocky-world", "Blocky world maker"]]], ["film-editor", [["cover-maker", "Cover maker"], ["watermarks", "Watermark maker"]]]];
const wsGroupOf = (id) => WS_GROUPS.find(([h, ms]) => h === id || ms.some(([m]) => m === id)) || null;
const wsHostHere = (host) => installed(host) && !!ADDONS[host]?.page;
const onToolPage = () => view.page === "addon" && (TOOL_ADDONS.some(([id]) => id === view.reelId) || WS_GROUPS.some(([, ms]) => ms.some(([m]) => m === view.reelId)));
const RAIL_GROUPS = {
  tools: () => {
    const inTab = (id) => WS_GROUPS.some(([h, ms]) => wsHostHere(h) && ms.some(([m]) => m === id));
    const items = TOOL_ADDONS.filter(([id]) => installed(id) && ADDONS[id]?.page && !inTab(id))
      .map(([id, ic]) => ({ href: addr("addon", id), label: (ADDON_INFO[id] || {}).name || id, ic: "line:" + ic, n: "", on: view.page === "addon" && (view.reelId === id || wsGroupOf(view.reelId)?.[0] === id) }));
    if (!items.length) items.push({ href: "#", label: "No workshop add-ons yet. " + ADDON_ASK, ic: "line:help", n: "", on: false, none: true });   // who to ask (no disappearing features)
    // (2026-12-19, owner) the template editor too (it's part of the studio); (2026-12-21, owner) on its own page: Overview and Templates desk
    items.push({ href: addr("template-editor"), label: "Template editor", ic: "line:templates", n: "", on: onTemplateEditor() });
    return items;
  },
  concepts: () => [["inbox", "AI scripts", "script", () => agentsOn() ? addOn("agent-autopilot")?.waiting() || S.config?.agent_scripts || 0 : 0], ["ideas", "Idea board", "bulb", () => (S.ideas || []).length]]
    .map(([k, l, ic, n]) => ({ href: addr(k), label: l, ic: "line:" + ic, n: n(), on: view.page === k })),
  instructions: () => [["", "Global instructions", "compass", () => LIBS.instructions.items().length], ["styles", "Creation style", "effects", () => LIBS.styles.items().length], ["guides", "Guides", "script", () => LIBS.guides.items().length]]
    .map(([k, l, ic, n]) => ({ href: addr("instructions", k), label: l, ic: "line:" + ic, n: n(), on: view.page === "instructions" && (view.reelId || "") === k })),
  connections: () => CONN_GROUPS.map(([g, gl, gic, subs]) => {
    const first = subs.find(([p]) => p === prefs["conn_" + g]) || subs[0];
    return { href: addr(first[0]), label: gl, ic: "line:" + ({ video: "clip", image: "photo", audio: "music", agents: "chip" }[g] || "chip"), n: subs.reduce((n, [p]) => n + connSites(p).length, 0), on: CONN_PAGE[view.page]?.group === g };
  }),
  branding: () => BRANDING_TABS.map(([k, l, ic, n]) => ({ href: addr(k), label: l, ic: "line:" + ({ hashtags: "hashtag", captions: "captions", watermarks: "watermark", thumbnails: "thumbnail" }[k] || "photo"), n: n(), on: view.page === k || (k === "hashtags" && view.page === "library") })),
  catalog: () => [["templates", "Templates", "templates", () => TPL().templates.length], ["motion", "Template blocks", "blocks", () => TPL().blocks.length],
    ...Object.entries(TPL_ADDON_TABS).map(([k, x]) => [k, x.label, "effects", () => x.count()]), ["explainers", "Explainer blocks", "explainer", () => ADDONS["explainer-blocks"]?.count?.() ?? 0],
    ["movements", "Movements", "movement", () => (S.movements || []).length], ["poses", "Poses", "pose", () => (S.poses || []).length], ["aspects", "Movable aspects", "aspects", () => (S.aspects || []).length]]
    .map(([k, l, ic, n]) => ({ href: addr("templates", k), label: l, ic: "line:" + ic, n: n(), on: onCatalogTab(k) })),
  library: () => [["audios", "Audios", "music", (S.audio || []).length], ["images", "Images", "photo", (S.images || []).length], ["videos", "Videos", "clip", (S.videos || []).length]]
    .map(([k, l, ic, n]) => ({ href: addr("templates", k), label: l, ic: "line:" + ic, n, on: onCatalogTab(k) })),
};
let flyFor = null;
function closeFly() {
  $("#rail-fly")?.remove();
  if (flyFor) { flyFor.setAttribute("aria-expanded", "false"); flyFor = null; }
}
function openFly(btn) {
  const key = btn.dataset.railGroup;
  closeFly();
  const items = RAIL_GROUPS[key]();
  const fly = document.createElement("div");
  fly.id = "rail-fly"; fly.className = "menu rail-fly"; fly.setAttribute("role", "menu"); fly.setAttribute("aria-label", btn.textContent.trim());
  fly.innerHTML = items.map((x) => `<a role="menuitem" class="fly-item ${x.on ? "on" : ""}" href="${esc(x.href)}" ${x.on ? 'aria-current="page"' : ""}>${x.ic.startsWith("line:") ? lineIcon(x.ic.slice(5), 22) : appIcon(x.ic, 22)}<span class="fly-l">${esc(x.label)}</span><span class="fly-n muted">${x.n || ""}</span></a>`).join("");
  btn.after(fly);
  btn.setAttribute("aria-expanded", "true"); flyFor = btn;
  const r = btn.getBoundingClientRect();
  fly.style.left = Math.round(r.right + 6) + "px";
  fly.style.top = Math.max(8, Math.min(innerHeight - fly.offsetHeight - 8, Math.round(r.top))) + "px";
  (fly.querySelector(".on") || fly.querySelector("a"))?.focus();
}
document.addEventListener("click", (e) => {
  const btn = e.target.closest?.("[data-rail-group]");
  if (btn) { e.preventDefault(); e.stopPropagation(); flyFor === btn ? closeFly() : openFly(btn); return; }
  if (flyFor && (e.target.closest?.("#rail-fly a") || !e.target.closest?.("#rail-fly"))) closeFly();   // a pick, or a click elsewhere
}, true);
document.addEventListener("keydown", (e) => {
  if (!flyFor) return;
  if (e.key === "Escape") { const b = flyFor; closeFly(); b.focus(); return; }
  if (["ArrowDown", "ArrowUp"].includes(e.key)) {
    e.preventDefault();
    const items = $$("#rail-fly a"), i = items.indexOf(document.activeElement);
    items[(i + (e.key === "ArrowDown" ? 1 : -1) + items.length) % items.length].focus();
  }
});


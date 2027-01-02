// ------------------------------------------------------------ The Workshop's tools: the one list, and the second side column (2026-12-25, owner)
// "When workshop button is pressed, it should open a workshop page … displaying all the workshops … the side drop down menus should
// appear as a sub side column besides the one we already have." So the Workshop button of the left menu opens a page (/workshop,
// pages/workshop.js) with every tool as a card, and on that page and on every tool's own page a second column beside the left menu
// (#sub-rail, styles/shell/workshop.css) lists the tools. Before, it was a drop-down, and a row of tabs on the pages of a group.
// Everything that lists the tools (the column, the page, ⌘K) reads WORKSHOP below.
//
// A tool: {id, name, pic (js/ui/tab-symbol-pictures.js), say (one plain line)}: from configs/lists/menu-workshop.json; and when it has them (WS_TOOL_CODE):
//   does: buttons for its card: a button's words on the tool's own page (pressed for you once the page is there), or [words, what to run].
//   tabs: a row of tabs under the top bar, after Overview (the tool's own page). (2026-12-25, owner: each tool here that makes things
//     has them.) A tab: {name, run (opens it; without it, the button called `button` is pressed)}, and:
//     addon: the add-on it needs; button: the page's own button it stands for (hidden there, so nothing shows twice);
//     any: add-ons of which one is enough (Props has two makers);
//     ways: the ways to do it, as buttons above its window, the first opened with the tab: [[words, run, the add-on it needs]];
//     holds: what its window holds, so the tab is lit when the page itself opened that window (a drawing's Open);
//     at/href/leave: a tab that is a page, not a window (is it showing; its address; close it first, true when it could).
//   sitePage: a tool that is one of the studio's own pages (the Ideas keeper is the Idea board page: /ideas), with tabs like an add-on's.
//   on, part: a tool that is one part of another add-on's page (/addon/<on>?part=<part>).
//   page: not an add-on but a page of the studio.   or: another add-on whose page it opens on when its own isn't installed.
const wsQuery = (k) => new URLSearchParams(location.search).get(k);
const wsGo = (href) => { if (location.pathname + location.search !== href) history.pushState(null, "", href); view = parseHash(); scrollTo(0, 0); render(); };
const wsDesk = (id, name) => ({ name, href: () => `/workshop/${id}?desk=1`, at: () => view.page === "addon" && view.reelId === id && wsQuery("desk") !== null });
const drawDesk = () => ADDONS["drawing-desk"];
const m3dHost = () => ADDONS["3d-player"], filmDesk = () => ADDONS["film-editor"];
const WS_OVERVIEW = "Overview";
const WS_TOOL_CODE = {
  "voice-studio": {
    tabs: [{ name: "Voice studio", button: "Record a new voice" }, { name: "Equaliser", button: "Equaliser" },
      { name: "Audio bridge", addon: "audio-bridge", holds: ".ab-desk", ways: [["Find the beats", () => ADDONS["audio-bridge"].desk(), "audio-bridge"], ["Cut a video to a song", () => ADDONS["audio-bridge"].cutDesk(), "audio-bridge"]] }] },
  "music-beds": { on: "voice-studio", part: "music", 
    tabs: [{ name: "Make a music bed", button: "Make a music bed" }] },
  "sound-effects": { on: "voice-studio", part: "effects", 
    tabs: [{ name: "SFX desk", button: "Make a sound effect" }, { name: "Sound from text", button: "Sound from text" }] },
  "drawing-desk": { tabs: [
    { name: "Drawing desk", button: "Make an SVG", holds: ".dc-svg", ways: [["Character", () => drawDesk().start("draw")], ["Scene", () => drawDesk().start("scene")], ["Object", () => drawDesk().start("object")]] },
    { name: "Build from skeleton", ways: [["Simple character", () => drawDesk().start("simple")], ["Jointed character", () => drawDesk().start("jointed")], ["Scene", () => drawDesk().start("scenebuild")]] },
    { name: "Movements", ways: [["With sliders", () => drawDesk().start("mv-skeleton")], ["From poses", () => drawDesk().start("mv-poses")], ["Import a movement file", () => drawDesk().start("mv-import")]] },
    { name: "SVG code", run: () => drawDesk().start("code") },
  ] },
  "cover-maker": { tabs: [wsDesk("cover-maker", "Cover desk")] },
  "watermarks": { tabs: [wsDesk("watermarks", "Watermark desk")] },
  "film-editor": { does: ["New project"],
    tabs: [{ name: "Film desk", run: () => filmDesk().desk(), at: () => !!filmDesk()?.onDesk(), leave: () => filmDesk().leave() }] },
  "template-editor": { page: "template-editor", does: [["New template", () => { TPED.id = ""; go("template", "new"); }]] },
  "3d-player": { does: ["Import a 3D model"], tabs: [
    { name: "Characters", addon: "3d-characters", run: () => ADDONS["3d-characters"].build() },
    { name: "Worlds", addon: "basic-world", run: () => ADDONS["basic-world"].build() },
    { name: "Walk around", addon: "basic-world", holds: ".wd-walkdesk", run: () => ADDONS["basic-world"].walkDesk() },
    { name: "Props", any: ["prop-maker", "sculta-prop-maker"], button: "Make a prop", ways: [
      ["Prop maker: with sliders", () => m3dHost().makeProp({ engine: "builtin" }), "prop-maker"], ["Prop maker: from shapes", () => m3dHost().drawProp({ engine: "builtin" }), "prop-maker"],
      ["Sculta: with sliders", () => m3dHost().makeProp({ engine: "sculta" }), "sculta-prop-maker"], ["Sculta: from shapes", () => m3dHost().drawProp({ engine: "sculta" }), "sculta-prop-maker"]] },
    { name: "3D words", addon: "3d-words", run: () => ADDONS["3d-words"].build() },
    { name: "Movements", addon: "movement-maker", button: "Make a movement", run: () => m3dHost().makeMovement({ mode: "make" }) },
  ] },
  "blocky-world": { or: "blocky-characters", tabs: [
    { name: "Characters", addon: "blocky-characters", run: () => ADDONS["blocky-characters"].build() },
    { name: "Worlds", addon: "blocky-world", button: "Build a blocky world" },
    { name: "Walk around", addon: "blocky-world", holds: ".wd-walkdesk", run: () => ADDONS["blocky-world"].walkDesk() },
    { name: "Props", addon: "blocky-world", button: "Make blocky props" },
    { name: "Movements", addon: "blocky-characters", run: () => ADDONS["blocky-characters"].moves ? ADDONS["blocky-characters"].moves() : showError("Blocky movements isn't loaded yet: Pixel Studios has to be restarted once to load it.") },
  ] },
  "3d-scenes": { tabs: [
    { name: "Scene desk", addon: "3d-scenes", button: "Make a 3D scene", run: () => ADDONS["3d-scenes"].build() },
  ] },
  "ideas-keeper": { sitePage: "ideas", 
    tabs: [{ name: "Idea board", run: () => newIdeaDialog() }] },
  "studio-packs": { does: ["Make a pack from your own cards"] },
};
// (2027-01-02, the owner: "one list per menu … what an entry opens stays in code, by id") The sections, and each tool's section, name,
// picture and line, are configs/lists/menu-workshop.json; WS_TOOL_CODE above is what each tool does. [[section name, [tool]]], in order.
const WORKSHOP = (() => {
  const m = LISTS_NOW()["menu-workshop"] || {}, tools = menuPlace(m.pages).filter((t) => WS_TOOL_CODE[t.id] || console.warn(`menu-workshop: "${t.id}" has no code in ui/workshop-menu.js`));
  return menuPlace(m.sections).map((s) => [s.name, tools.filter((t) => t.section === s.id).map((t) => ({ id: t.id, ...WS_TOOL_CODE[t.id], name: t.name, pic: t.picture, say: t.about || "" }))]).filter(([, xs]) => xs.length);
})();
const workshopTools = () => WORKSHOP.flatMap(([, tools]) => tools);
// the add-ons a tab is made of, and the ways of it that are installed
const wsTabAddons = (x) => x.any || (x.addon ? [x.addon] : []);
const wsWays = (x) => (x?.ways || []).filter(([, , id]) => !id || !S.addons || installed(id));
// a tool by its id, or by the id of an add-on that is one of its tabs (/addon/3d-characters, an older address, is part of Basic art)
const workshopTool = (id) => workshopTools().find((t) => t.id === id) || workshopTools().find((t) => t.tabs?.some((x) => wsTabAddons(x).includes(id)));
const wsToolPic = (t) => tabPicture(t.pic) || tabPicture("cube");
const wsPageId = (t) => t.on || (t.or && !installed(t.id) && installed(t.or) ? t.or : t.id);
// (2026-12-26, owner) every tool has its own address, /workshop/<tool>, and a window opened by a tab is /workshop/<tool>/<tab>
// (before: /addon/<add-on>?part=…&popup=…, which broke on Back and on reload). The same page code draws it: the address says which tool
// (view.ws), which of its tabs (view.tab) and which part of a shared page (view.part). Older /addon/… addresses still open (and become these).
const wsSlug = (n) => String(n || "").toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-+|-+$/g, "");
const wsToolHref = (t) => t.page ? addr(t.page) : `/workshop/${t.id}`;
function wsRoute(id, tab) {   // parseHash (core/dom.js): the view of /workshop/<id>/<tab>, or null (not a tool, or a page of the studio's own)
  const t = workshopTools().find((x) => x.id === id); if (!t || t.page) return null;
  const at = S.addons ? wsPageId(t) : t.on || t.id;
  return { page: t.sitePage || "addon", reelId: t.sitePage ? "" : at, ws: t.id, part: t.part || "", tab: tab || "" };
}
const wsTabOf = (t, slug) => slug ? (t.tabs || []).find((x) => wsSlug(x.name) === slug) : null;
// the add-on a tool (or one of its tabs) can't open without ("" when it is all there)
const wsMissing = (t, tab) => t.page || t.sitePage || !S.addons ? "" : [wsPageId(t), tab?.addon].filter(Boolean).find((id) => !installed(id)) || (tab?.any?.some(installed) === false ? tab.any[0] : "");
// the tool whose page is on screen (null on any other page)
const wsHere = () => view.ws ? workshopTools().find((t) => t.id === view.ws) || null : view.page !== "addon" ? null : workshopTools().find((t) => t.part && t.on === view.reelId && t.part === wsQuery("part")) || workshopTool(view.reelId) || null;   // (an older /addon/… address: workshopSections writes the new one)
const onToolPage = () => !!wsHere();
const onWorkshop = () => view.page === "workshop" || onToolPage() || onTemplateEditor();
const wsToolNow = () => view.page === "workshop" ? "" : onTemplateEditor() ? "template-editor" : wsHere().id;
// what a tool's card (and ⌘K) can start: its tabs, then its other buttons
const wsStarts = (t) => [...(t.tabs || []).map((x) => x.name), ...(t.does || []).map((d) => Array.isArray(d) ? d[0] : d)];

// Opens a tool on its Overview, or one thing it does. What is open on the page closes first (it asks when something isn't saved).
// From one tab to another the address keeps the earlier tab until the new one is written (WS.syncing), so Back returns to it.
async function openWorkshopTool(id, words = "") {
  const t = workshopTool(id), held = WS.syncing;
  if (t && (view.ws !== t.id || t.tabs?.some((x) => x.name === words && !x.href))) WS.syncing = true;
  try { await wsOpen(id, words); } finally { WS.syncing = held; }
}
async function wsOpen(id, words) {
  const t = workshopTool(id), tab = t.tabs?.find((x) => x.name === words), missing = wsMissing(t, tab);
  if (missing) { needAddOn(missing); return; }
  const m = wsDialog();
  if (m.open && m.classList.contains("ws-inline")) { await closeModal(); if (m.open) return; }
  const was = wsHere(), here = was?.tabs?.find((x) => x.at?.());
  if (here && here === tab) return;
  if (here?.leave && !(await here.leave())) return;
  const does = (t.does || []).map((d) => Array.isArray(d) ? d : [d, null]).find(([w]) => w === words);
  if (t.page) { does ? does[1]() : go(t.page); return; }
  if (tab?.href) { wsGo(tab.href()); return; }
  if (here || view.ws !== t.id) wsGo(wsToolHref(t));
  if (!tab && !does) return;
  const run = tab ? tab.run || wsWays(tab)[0]?.[1] : does[1], label = tab ? tab.button : does[0];
  const button = () => wsHeadButtons($("#main")).find((b) => wsLabel(b) === label);
  for (let i = 0; i < 80 && wsHere() === t; i++) {   // the page may still be loading its list
    if ((run ? $("#ws-pane") : button()) && ADDON_LOAD.ready) {   // (the add-ons' scripts load after the page: a tab that runs one waits for them)
      WS.fromPage = true;   // it opens in the page, as when its button there is pressed
      WS.tab = tab ? tab.name : ""; WS.way = 0;
      run ? run() : button().click();
      return;
    }
    await new Promise((r) => setTimeout(r, 100));
  }
}

// The column itself: drawn with the left menu (renderSidebar), and again only when it changes, so it keeps its scroll.
// (2026-12-25, owner: "open and close itself when the cursor hovers over it") It rests as a slim strip of symbols and opens over the
// page to show the names while the cursor (or the keyboard) is on it: all in styles/shell/workshop.css, no button and nothing kept.
// groups: [[its name ("" for none), [{id, name, pic (html), href, on, tool (a Workshop tool: opened by openWorkshopTool)}]]]; null: no column.
function sideColumn(label, groups) {
  const col = $("#sub-rail"); if (!col) return;
  document.body.classList.toggle("has-sub-rail", !!groups);
  col.hidden = !groups;
  if (!groups) return;
  const item = (x) => `<a class="sub-item ${x.on ? "on" : ""}" href="${esc(x.href)}" data-${x.tool ? "tool" : "page"}="${esc(x.id)}" ${x.on ? 'aria-current="page"' : ""}><span class="sub-ic" aria-hidden="true">${x.pic}</span><span class="sub-name">${esc(x.name)}</span></a>`;
  const html = `<nav aria-label="${esc(label)}">${groups.map(([group, items]) => (group ? `<div class="sub-cap">${esc(group)}</div>` : "") + items.map(item).join("")).join("")}</nav>`;
  if (col.dataset.sig === html) return;
  col.dataset.sig = html; col.innerHTML = html;
  $(".sub-item.on", col)?.scrollIntoView({ block: "nearest", inline: "nearest" });
}
function renderSideColumn() {
  if (onWorkshop()) renderWorkshopColumn(); else if (onCatalog()) renderCatalogColumn(); else sideColumn("", null);
}
function renderWorkshopColumn() {
  const now = wsToolNow();
  sideColumn("Workshop tools", [["", [{ id: "", name: "All tools", href: addr("workshop"), on: now === "", pic: tabPicture("/catalog") }]],
    ...WORKSHOP.map(([group, tools]) => [group, tools.filter((t) => !wsMissing(t)).map((t) => ({ id: t.id, name: t.name, href: wsToolHref(t), on: now === t.id, pic: wsToolPic(t), tool: true }))])   // a tool that isn't installed shows on the Workshop page, which says who to ask
      .filter(([, items]) => items.length)]);
}
$("#sub-rail")?.addEventListener("click", (e) => {
  const a = e.target.closest("[data-tool]");
  if (!a || e.metaKey || e.ctrlKey || e.shiftKey || e.button !== 0) return;   // ⌘-click: a new tab, as on any link
  e.preventDefault(); e.stopPropagation();
  openWorkshopTool(a.dataset.tool);
});

if (location.pathname.startsWith("/workshop/")) view = parseHash();   // (this file loads after core/dom.js, which first read the address)

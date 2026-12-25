// ------------------------------------------------------------ The Workshop's tools: the one list, and the second side column (2026-12-25, owner)
// "When workshop button is pressed, it should open a workshop page … displaying all the workshops … the side drop down menus should
// appear as a sub side column besides the one we already have." So the Workshop button of the left menu opens a page (/workshop,
// pages/workshop.js) with every tool as a card, and on that page and on every tool's own page a second column beside the left menu
// (#sub-rail, styles/shell/workshop.css) lists the tools. Before, it was a drop-down, and a row of tabs on the pages of a group.
// Everything that lists the tools (the column, the page, ⌘K) reads WORKSHOP below.
//
// A tool: {id, name, pic (js/ui/tab-symbol-pictures.js), say (one plain line)}, and when it has them:
//   does: buttons for its card: a button's words on the tool's own page (pressed for you once the page is there), or [words, what to run].
//   tabs: a row of tabs under the top bar, after Overview (the tool's own page). (2026-12-25, owner: each tool here that makes things
//     has them.) A tab: {name, run (opens it; without it, the button called `button` is pressed)}, and:
//     addon: the add-on it needs; button: the page's own button it stands for (hidden there, so nothing shows twice);
//     any: add-ons of which one is enough (the Props desk has two makers);
//     ways: the ways to do it, as buttons above its window, the first opened with the tab: [[words, run, the add-on it needs]];
//     holds: what its window holds, so the tab is lit when the page itself opened that window (a drawing's Open);
//     at/href/leave: a tab that is a page, not a window (is it showing; its address; close it first, true when it could).
//   on, part: a tool that is one part of another add-on's page (/addon/<on>?part=<part>).
//   page: not an add-on but a page of the studio.   or: another add-on whose page it opens on when its own isn't installed.
const wsQuery = (k) => new URLSearchParams(location.search).get(k);
const wsGo = (href) => { if (location.pathname + location.search !== href) history.pushState(null, "", href); view = parseHash(); scrollTo(0, 0); render(); };
const wsDesk = (id, name) => ({ name, href: () => addr("addon", id) + "?desk=1", at: () => view.page === "addon" && view.reelId === id && wsQuery("desk") !== null });
const drawDesk = () => ADDONS["drawing-desk"];
const m3dHost = () => ADDONS["3d-player"], filmDesk = () => ADDONS["film-editor"];
const WS_OVERVIEW = "Overview";
const WORKSHOP = [
  ["Sound", [   // three tools on the voice studio's one page, each showing its own kind (its `part`)
    { id: "voice-studio", name: "Voice studio", pic: "mic", say: "Record voiceovers, take after take, and polish them.",
      tabs: ["Record a new voice", "Equaliser"].map((name) => ({ name, button: name })) },
    { id: "music-beds", on: "voice-studio", part: "music", name: "Music beds", pic: "/audio", say: "Quiet music for under a voice, made on this Mac.",
      tabs: [{ name: "Make a music bed", button: "Make a music bed" }] },
    { id: "sound-effects", on: "voice-studio", part: "effects", name: "Sound effects", pic: "speaker", say: "Whooshes, hits, rain and other sounds for a scene.",
      tabs: ["Make a sound effect", "Sound from text"].map((name) => ({ name, button: name })) },
  ]],
  ["Pictures", [
    { id: "drawing-desk", name: "SVG art", pic: "nib", say: "Draw characters, things and places, with parts that can move.", tabs: [
      { name: "Drawing desk", button: "Make an SVG", run: () => drawDesk().desk(), holds: ".dc-svg" },
      { name: "Build from skeleton", ways: [["Simple character", () => drawDesk().start("simple")], ["Jointed character", () => drawDesk().start("jointed")], ["Scene", () => drawDesk().start("scenebuild")]] },
      { name: "Draw from scratch", ways: [["Character", () => drawDesk().start("draw")], ["Scene", () => drawDesk().start("scene")], ["Object", () => drawDesk().start("object")]] },
      { name: "Make an SVG movement", ways: [["With sliders", () => drawDesk().start("mv-skeleton")], ["From poses", () => drawDesk().start("mv-poses")], ["Import a movement file", () => drawDesk().start("mv-import")]] },
      { name: "Paste SVG code", run: () => drawDesk().start("code") },
    ] },
    { id: "cover-maker", name: "Cover maker", pic: "/thumbnails", say: "Lay out a thumbnail from pictures and a title.", tabs: [wsDesk("cover-maker", "Cover desk")] },
    { id: "watermarks", name: "Watermark maker", pic: "/watermarks", say: "Make the small mark that sits on your videos.", tabs: [wsDesk("watermarks", "Watermark desk")] },
  ]],
  ["Video", [
    { id: "film-editor", name: "Film editor", pic: "clapper", say: "Cut and join clips, sound and text on a timeline.", does: ["New project"],
      tabs: [{ name: "Film desk", run: () => filmDesk().desk(), at: () => !!filmDesk()?.onDesk(), leave: () => filmDesk().leave() }] },
    { id: "template-editor", name: "Template editor", pic: "/templates", page: "template-editor", say: "Decide how a scene looks and moves, part by part.", does: [["New template", () => { TPED.id = ""; go("template", "new"); }]] },
  ]],
  ["3D player", [
    { id: "3d-player", name: "Basic art", pic: "cube", say: "3D people, things and movements for your scenes: make them, turn them, try their moves.", does: ["Import a 3D model"], tabs: [
      { name: "Character desk", addon: "3d-characters", run: () => ADDONS["3d-characters"].build() },
      { name: "Props desk", any: ["prop-maker", "sculta-prop-maker"], button: "Make a prop", ways: [
        ["Prop maker: with sliders", () => m3dHost().makeProp({ engine: "builtin" }), "prop-maker"], ["Prop maker: from shapes", () => m3dHost().drawProp({ engine: "builtin" }), "prop-maker"],
        ["Sculta: with sliders", () => m3dHost().makeProp({ engine: "sculta" }), "sculta-prop-maker"], ["Sculta: from shapes", () => m3dHost().drawProp({ engine: "sculta" }), "sculta-prop-maker"]] },
      { name: "Movements desk", addon: "movement-maker", button: "Make a movement", run: () => m3dHost().makeMovement({ mode: "make" }) },
    ] },
    { id: "blocky-world", name: "Blocky art", pic: "blocky", or: "blocky-characters", say: "Blocky people, animals, lands and things, in a blocky-world style of our own.", tabs: [
      { name: "Character desk", addon: "blocky-characters", run: () => ADDONS["blocky-characters"].build() },
      { name: "2D world desk", addon: "blocky-world", button: "Build a blocky world" },
      { name: "Props desk", addon: "blocky-world", button: "Make blocky props" },
    ] },
  ]],
  ["Ready made", [
    { id: "studio-packs", name: "Studio packs", pic: "shop", say: "Packs of guides, styles, pictures and sounds to add to your own.", does: ["Make a pack from your own cards"] },
  ]],
];
const workshopTools = () => WORKSHOP.flatMap(([, tools]) => tools);
// the add-ons a tab is made of, and the ways of it that are installed
const wsTabAddons = (x) => x.any || (x.addon ? [x.addon] : []);
const wsWays = (x) => (x?.ways || []).filter(([, , id]) => !id || !S.addons || installed(id));
// a tool by its id, or by the id of an add-on that is one of its tabs (/addon/3d-characters, an older address, is part of Basic art)
const workshopTool = (id) => workshopTools().find((t) => t.id === id) || workshopTools().find((t) => t.tabs?.some((x) => wsTabAddons(x).includes(id)));
const wsToolPic = (t) => tabPicture(t.pic) || tabPicture("cube");
const wsPageId = (t) => t.on || (t.or && !installed(t.id) && installed(t.or) ? t.or : t.id);
const wsToolHref = (t) => t.page ? addr(t.page) : addr("addon", wsPageId(t)) + (t.part ? `?part=${t.part}` : "");
// the add-on a tool (or one of its tabs) can't open without ("" when it is all there)
const wsMissing = (t, tab) => t.page || !S.addons ? "" : [wsPageId(t), tab?.addon].filter(Boolean).find((id) => !installed(id)) || (tab?.any?.some(installed) === false ? tab.any[0] : "");
// the tool whose page is on screen (null on any other page)
const wsHere = () => view.page !== "addon" ? null : workshopTools().find((t) => t.part && t.on === view.reelId && t.part === wsQuery("part")) || workshopTool(view.reelId) || null;
const onToolPage = () => view.page === "addon" && !!workshopTool(view.reelId);
const onWorkshop = () => view.page === "workshop" || onToolPage() || onTemplateEditor();
const wsToolNow = () => view.page === "workshop" ? "" : onTemplateEditor() ? "template-editor" : wsHere().id;
// what a tool's card (and ⌘K) can start: its tabs, then its other buttons
const wsStarts = (t) => [...(t.tabs || []).map((x) => x.name), ...(t.does || []).map((d) => Array.isArray(d) ? d[0] : d)];

// Opens a tool on its Overview, or one thing it does. What is open on the page closes first (it asks when something isn't saved).
async function openWorkshopTool(id, words = "") {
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
  if (here || was !== t || view.reelId !== wsPageId(t)) wsGo(wsToolHref(t));
  if (!tab && !does) return;
  const run = tab ? tab.run || wsWays(tab)[0]?.[1] : does[1], label = tab ? tab.button : does[0];
  const button = () => wsHeadButtons($("#main")).find((b) => wsLabel(b) === label);
  for (let i = 0; i < 80 && wsHere() === t; i++) {   // the page may still be loading its list
    if (run ? $("#ws-pane") : button()) {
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
function renderWorkshopColumn() {
  const col = $("#sub-rail"); if (!col) return;
  const on = onWorkshop(), now = on ? wsToolNow() : null;
  document.body.classList.toggle("has-sub-rail", on);
  col.hidden = !on;
  if (!on) return;
  const item = (id, name, pic, href) => `<a class="sub-item ${now === id ? "on" : ""}" href="${esc(href)}" data-tool="${esc(id)}" ${now === id ? 'aria-current="page"' : ""}><span class="sub-ic" aria-hidden="true">${pic}</span><span class="sub-name">${esc(name)}</span></a>`;
  const html = `<nav aria-label="Workshop tools">${item("", "All tools", tabPicture("/catalog"), addr("workshop"))}${WORKSHOP.map(([group, tools]) => {
    const here = tools.filter((t) => !wsMissing(t));   // a tool that isn't installed shows on the Workshop page, which says who to ask
    return here.length ? `<div class="sub-cap">${esc(group)}</div>${here.map((t) => item(t.id, t.name, wsToolPic(t), wsToolHref(t))).join("")}` : "";
  }).join("")}</nav>`;
  if (col.dataset.sig === html) return;
  col.dataset.sig = html; col.innerHTML = html;
  $(".sub-item.on", col)?.scrollIntoView({ block: "nearest", inline: "nearest" });
}
$("#sub-rail")?.addEventListener("click", (e) => {
  const a = e.target.closest("[data-tool]");
  if (!a || e.metaKey || e.ctrlKey || e.shiftKey || e.button !== 0) return;   // ⌘-click: a new tab, as on any link
  if (!a.dataset.tool) return;   // All tools: a plain link
  e.preventDefault(); e.stopPropagation();
  openWorkshopTool(a.dataset.tool);
});

// ------------------------------------------------------------ Workshop pages: windows open on the page, not as pop-ups (2026-12-18, owner)
// On a tool's page (voice studio, drawing desk, film editor, 3D player… the WORKSHOP list of ui/workshop-menu.js) the page's buttons
// (Build a …, Make a …) and a list row's Edit open their window in the page. (2026-12-25, owner) The second side column lists the
// tools; a tool with `tabs` in that list has them in a row under the top bar, Overview first. The others (Studio packs) have no row: "‹ Back to …" above an open window goes back to the list.
// A window the page opens shows in a plain section of the page (#ws-pane) instead of
// a pop-up over it: the same window, the same buttons, just without the pop-up. Closing it (‹ Back, Cancel, Save, Esc, or the tool's own name in the side column)
// brings the list back, and asks first when something isn't saved, as a pop-up does.
// How: modal() (dialogs/modal.js) asks workshopInline() before it opens #modal; on a Workshop page the <dialog> is moved into the
// section and opened with show() (not showModal), and goes back to the end of <body> when it closes, so every other page keeps its
// pop-ups. Nothing in the add-ons changes: they still call modal(). A page that is drawn again while the window is open keeps it.
// What is not a window stays as it was: the film editor's full-screen editor opens over the page as before; windows opened from outside
// the page (top bar menus, the command palette, needAddOn's box: modal(..., { popup: true })) stay pop-ups, above the
// window that is open in the page (dialogs/window-over.js), which is there again when they close.
const WS = { tab: "", way: 0, dlg: null, page: "", fromPage: false, syncing: false, failed: "" };   // tab: the tab whose window is open (or opening); way: which of its ways
const wsDialog = () => WS.dlg || (WS.dlg = document.getElementById("modal"));
const wsText = (t) => String(t || "").replace(/\s+/g, " ").trim().replace(/^[^\p{L}\p{N}]+/u, "").replace(/^Create:\s*/, "").replace(/[…:]+$/, "").trim() || "Open";
const wsLabel = (b) => wsText(b.getAttribute("aria-label") || b.textContent);
// The page's own buttons at its top (its heading row or toolbar): not the Filters / Sort / Contents menus, not "?" or file pickers
function wsHeadButtons(main) {
  const kids = [...main.children].filter((c) => !c.matches("nav, .sub-nav, #ws-pane, template"));
  const top = (el) => { let t = el; while (t && t.parentElement !== main) t = t.parentElement; return t; };
  return $$("button", main).filter((b) => {
    if (b.closest("dialog, details, .ws-tabs") || b.matches(".help-i, [aria-haspopup], [data-help], .modal-x") || b.disabled) return false;
    if (kids.indexOf(top(b)) > 1) return false;
    return !!b.closest(".tb-toolbar, .tb-head, .p3-bar, .card > .row.between, .card > .row.between > span");
  });
}
function wsMark(on) {
  const pane = $("#ws-pane"), main = $("#main");
  if (!pane || !main) return;
  main.classList.toggle("ws-busy", on);
  pane.hidden = !on;
  wsTabMark();
}
// The tab that is lit: the open window's, the page a tab is (the Cover desk), an add-on's older address, else Overview; and the
// other ways to do what the open tab does, above its window
function wsTabMark() {
  const nav = $("#main > .ws-tabs[data-wstool]"), t = nav && workshopTool(nav.dataset.wstool); if (!t) return;
  const open = wsDialog().open && !$("#ws-pane")?.hidden, tab = open ? t.tabs.find((x) => x.name === WS.tab) || (!WS.tab && t.tabs.find((x) => x.holds && $(x.holds, wsDialog()))) : null;
  const on = (tab || t.tabs.find((x) => x.at?.()) || (!open && view.reelId !== wsPageId(t) && t.tabs.find((x) => wsTabAddons(x).includes(view.reelId))))?.name || WS_OVERVIEW;
  $$("[data-wstab]", nav).forEach((b) => { const me = b.dataset.wstab === on; b.classList.toggle("on", me); b.setAttribute("aria-selected", String(me)); });
  const ways = $("#ws-pane > .ws-ways"); if (!ways) return;
  const all = wsWays(tab); ways.hidden = all.length < 2;
  ways.innerHTML = all.map(([w], n) => `<button type="button" class="ghost small ${n === WS.way ? "on" : ""}" data-way="${n}" aria-pressed="${n === WS.way}">${esc(w)}</button>`).join("");
  $$("[data-way]", ways).forEach((b) => b.onclick = async () => {
    await closeModal(); if (wsDialog().open) return;
    WS.fromPage = true; WS.tab = tab.name; WS.way = Number(b.dataset.way); all[b.dataset.way][1]();
  });
}
// Only the page's own windows open in it: one opened from a click (or Enter / Space) inside the page. Site Settings, the command
// palette's actions and the top bar's menus still open as pop-ups.
const wsFrom = (e) => {
  if (!wsDialog().open) WS.tab = "";   // a tab says which it is after this; anything else pressed on the page is no tab's
  if (e.metaKey || e.ctrlKey || e.altKey) WS.fromPage = false;   // a shortcut (⌘, Site Settings…) is not the page's own window
  else if (e.type === "pointerdown" || e.key === "Enter" || e.key === " ") WS.fromPage = !!e.target?.closest?.("#main") && !e.target.closest("dialog");
};
document.addEventListener("pointerdown", wsFrom, true);
document.addEventListener("keydown", wsFrom, true);
// modal() asks this first: true = it opened #modal in the page's section
function workshopInline(m, popup = false) {
  if (!m.open && (m.classList.contains("ws-inline") || m.classList.contains("ws-float"))) wsClosed();   // closed, but its "close" event hasn't come yet
  const pane = $("#ws-pane");
  if (popup || m !== wsDialog() || !pane || !onToolPage() || m.open || !WS.fromPage) return false;
  WS.page = wsHere().id;   // the page it belongs to: on another page it closes (wsKeep)
  pane.append(m);
  m.classList.add("ws-inline");
  m.show();
  wsMark(true);
  pane.scrollIntoView({ block: "start" });
  return true;
}
// The window closed: back to <body>, the list shows again
function wsClosed() {
  const m = wsDialog();
  if (m.open || !(m.classList.contains("ws-inline") || m.classList.contains("ws-float"))) return;
  m.classList.remove("ws-inline", "ws-float");
  document.body.append(m);
  const tool = wsHere();
  WS.tab = "";
  wsMark(false);
  if (tool && tool.id === WS.page && view.tab && !WS.syncing) { history.replaceState(history.state, "", `/workshop/${tool.id}${location.search}`); view = parseHash(); }   // its tab is off the address
}
// The address of the window that is open: /workshop/<tool>/<its tab> (a window a page button opened has no tab: the tool's own address)
function wsWindowAddr() {
  const tool = wsHere(); if (!tool) return;
  const tab = tool.tabs?.find((x) => x.name === WS.tab), to = `/workshop/${tool.id}${tab ? "/" + wsSlug(tab.name) : ""}`;
  if (location.pathname !== to) history[location.pathname.startsWith("/workshop/" + tool.id) ? "pushState" : "replaceState"](history.state, "", to + location.search);
  view = parseHash();
}
// The address says which tab is open (Back, Forward, a reload, a saved link): make the page show that one, closing another window first
async function wsSyncTab() {
  if (WS.syncing || $("#modal") !== wsDialog() || !onToolPage() || view.ws !== wsHere().id) return;
  const t = wsHere(), m = wsDialog(), open = m.open && m.classList.contains("ws-inline"), want = view.tab || "", cur = open ? (t.tabs?.some((x) => x.name === WS.tab) ? wsSlug(WS.tab) : "") : "";
  const tab = wsTabOf(t, want);
  if (want === cur || (want && !tab) || WS.failed === location.pathname) return;
  WS.syncing = true;
  try {
    if (open) { await closeModal(); if (m.open) { WS.failed = location.pathname; wsWindowAddr(); return; } }
    if (tab) await openWorkshopTool(t.id, tab.name);
  } finally { WS.syncing = false; }
}
// The page was drawn again (or another page opened) while the window was in it: put it back in the new section, or, on another
// page, close it (asking first if something isn't saved; Keep editing goes back to the tool's page)
function wsKeep() {
  const m = wsDialog();
  if (!$("#ws-pane")) $("#main")?.classList.remove("ws-busy");   // no section on this page: nothing is hidden for a window
  if (!m || !m.classList.contains("ws-inline") || $("#ws-pane")?.contains(m)) return;
  const pane = $("#ws-pane");
  if (m.open && pane && onToolPage() && wsHere().id === WS.page) { pane.append(m); wsMark(true); return; }
  // Another window is open above it: settled when that one closes (OVER.after). Asked of the list of windows, not of $("#modal"): the new
  // page has just thrown this one out with the old, so $("#modal") finds none, and every tool's window stayed open on the next page (2026-12-30).
  if (m.open && OVER.stack.length) { if (!m.isConnected) document.body.append(m); return; }
  if (!m.isConnected || m.parentElement !== document.body) document.body.append(m);
  m.classList.remove("ws-inline");
  if (!m.open) return;
  m.classList.add("ws-float");
  if (!modalDirty()) { MODAL.dirty = false; m.close(); } else closeModal().then((a) => { if (a === "kept" && m.open) wsReturn(m); });
}
// Keep editing, after the page was left: back to the tool's page with the window in it, not floating over the other page (2026-12-30)
function wsReturn(m) {
  const t = workshopTool(WS.page), tab = t?.tabs?.find((x) => x.name === WS.tab); if (!t) return;
  m.classList.replace("ws-float", "ws-inline");
  wsGo(`/workshop/${t.id}${tab ? "/" + wsSlug(tab.name) : ""}`);
}
// The section the windows show in, with its way back, on every tool's page (once per drawing of the page; a page's own tabs stay first)
function workshopSections() {
  const main = $("#main");
  if (!main || !onToolPage()) { wsKeep(); return; }
  const tool = wsHere(), had = $(":scope > #ws-pane", main);
  if (had?.dataset.tool === tool.id) { wsKeep(); return; }
  // another tool's: this page waits before it draws (the cover maker loads its templates first), so the earlier page's row is still there
  if (had) { had.remove(); $(":scope > .ws-tabs[data-wstool]", main)?.remove(); }
  const pane = document.createElement("section");
  pane.dataset.tool = tool.id;
  pane.id = "ws-pane"; pane.className = "ws-pane"; pane.hidden = true; pane.setAttribute("aria-label", "Open window");
  pane.innerHTML = tool.tabs ? `<div class="row ws-ways" hidden></div>` : `<button type="button" class="ghost small ws-back">‹ Back to ${esc(tool.name)}</button>`;
  if (tool.tabs) {
    main.insertAdjacentHTML("afterbegin", tabBar([WS_OVERVIEW, ...tool.tabs.map((x) => x.name)].map((n) => [n, esc(n)]), WS_OVERVIEW,
      { attr: "wstab", cls: "ws-tabs sub-nav", label: tool.name, navAttrs: `data-wstool="${esc(tool.id)}"` }));
    main.firstElementChild.onclick = (e) => { const b = e.target.closest("[data-wstab]"); if (b) openWorkshopTool(tool.id, b.dataset.wstab); };
    const twice = tool.tabs.filter((x) => x.button && !wsMissing(tool, x)).map((x) => x.button);
    $$("button", main).forEach((b) => { if (!b.closest(".ws-tabs") && twice.includes(wsLabel(b))) b.classList.add("ws-tabbed"); });   // it is a tab: not shown twice
  } else $(".ws-back", pane).onclick = () => closeModal();   // asks first when something isn't saved
  const tabs = $(":scope > nav.sub-nav:first-child", main);
  tabs ? tabs.after(pane) : main.prepend(pane);
  main.classList.remove("ws-busy");   // drawn again: the list shows, unless the window is still open (wsKeep puts it back)
  wsKeep();
  wsTabMark();
}
wsDialog()?.addEventListener("close", wsClosed);
// and as soon as it closes (its "open" goes), not only when the "close" event comes, which can come later
if (wsDialog()) new MutationObserver(() => { if (!wsDialog().open) wsClosed(); }).observe(wsDialog(), { attributes: true, attributeFilter: ["open"] });
// Esc closes a window in the page as it closes a pop-up (a dialog opened with show() gets no "cancel" from the browser)
wsDialog()?.addEventListener("keydown", (e) => { const m = wsDialog(); if (e.key === "Escape" && m.open && m.classList.contains("ws-inline")) { e.preventDefault(); closeModal(); } });
AFTER_RENDER.add(workshopSections);
AFTER_RENDER.add(wsCanon);
AFTER_RENDER.add(wsSyncTab);
OVER.after.add(() => { wsKeep(); wsSyncTab(); });   // the page may have changed while a window above it was open
new MutationObserver(() => { const m = wsDialog(); if (m && !m.isConnected) wsKeep(); if (onToolPage() && !$("#ws-pane") && $("#main").firstElementChild) workshopSections(); }).observe(document.getElementById("main") || document.body, { childList: true });
// An older address of a tool (/addon/voice-studio?part=music, /ideas on the Workshop's tab bar…) is written as the tool's own: /workshop/<tool>
function wsCanon() {
  if (view.ws || view.page !== "addon" || !onToolPage()) return;
  const t = wsHere();
  if (view.reelId !== wsPageId(t)) return;   // an add-on that is one of its tabs (/addon/3d-characters): stays, and lights its tab
  const q = new URLSearchParams(location.search); q.delete("part");
  history.replaceState(history.state, "", `/workshop/${t.id}${q.toString() ? "?" + q : ""}`);
  view = parseHash();
}

// ------------------------------------------------------------ Workshop pages: windows open on the page, not as pop-ups (2026-12-18, owner)
// On a Workshop page (voice studio, drawing desk, film editor, 3D player… the TOOL_ADDONS of ui/rail-flyout.js) a row of tabs is pinned
// under the top bar (as on the Connections pages): the page's own list first, then (for a group of pages) each other page of the group.
// (2026-12-25, owner: the rows got cluttered, a "Build a …" tab for every feature) The page's buttons (Build a …, Make a …) are no longer
// tabs: they stay buttons at the top of the page, and the window one opens shows in the page with a tab of its own while it is open.
// A window the page opens (a tab's, or a list row's Edit) shows in a plain section of the page (#ws-pane) instead of
// a pop-up over it: the same window, the same buttons, just without the pop-up. Closing it (its ×, Cancel, Save, or the first tab)
// brings the list back, and asks first when something isn't saved, as a pop-up does.
// How: modal() (dialogs/modal.js) asks workshopInline() before it opens #modal; on a Workshop page the <dialog> is moved into the
// section and opened with show() (not showModal), and goes back to the end of <body> when it closes, so every other page keeps its
// pop-ups. Nothing in the add-ons changes: they still call modal(). A page that is drawn again while the window is open keeps it.
// What is not a window stays as it was: the film editor's full-screen editor opens over the page as before; windows opened from outside
// the page (top bar menus, the command palette, needAddOn's box: modal(..., { popup: true })) stay pop-ups.
const WS = { want: "", dlg: null, page: "", fromPage: false };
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
  let key = on ? WS.want || "win" : "list";
  const nav = $("#main > .ws-tabs");
  if (!nav) return;
  $(".ws-win", nav)?.remove();
  if (on && key === "win") {   // a window with no tab of its own (a list row's Edit…): a tab named after it, while it is open
    const h = $("#modal-body h2, #modal-body h3");
    const l = (h ? h.textContent : "Open window").replace(/\s+/g, " ").trim().replace(/^[^\p{L}\p{N}]+/u, "").slice(0, 48) || "Open window";
    nav.insertAdjacentHTML("beforeend", `<button type="button" role="tab" class="re-tab ws-win" data-wstab="win" aria-selected="true">${esc(l)}</button>`);
  }
  $$("[data-wstab]", nav).forEach((t) => { const me = t.dataset.wstab === key; t.classList.toggle("on", me); t.setAttribute("aria-selected", String(me)); });
}
// Only the page's own windows open in it: one opened from a click (or Enter / Space) inside the page. Site Settings, the command
// palette's actions and the top bar's menus still open as pop-ups.
const wsFrom = (e) => {
  if (e.metaKey || e.ctrlKey || e.altKey) WS.fromPage = false;   // a shortcut (⌘, Site Settings…) is not the page's own window
  else if (e.type === "pointerdown" || e.key === "Enter" || e.key === " ") WS.fromPage = !!e.target?.closest?.("#main") && !e.target.closest("dialog");
};
document.addEventListener("pointerdown", wsFrom, true);
document.addEventListener("keydown", wsFrom, true);
// modal() asks this first: true = it opened #modal in the page's section
function workshopInline(m, popup = false) {
  if (!m.open && (m.classList.contains("ws-inline") || m.classList.contains("ws-float"))) wsClosed();   // closed, but its "close" event hasn't come yet
  const pane = $("#ws-pane");
  if (popup || !pane || !onToolPage() || m.open || !(WS.fromPage || WS.want)) return false;
  WS.page = view.reelId;   // the page it belongs to: on another page it closes (wsKeep)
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
  WS.want = "";
  wsMark(false);
}
// The page was drawn again (or another page opened) while the window was in it: put it back in the new section, or, on another
// page, close it (asking first if something isn't saved: until then it stays open as a window over the page)
function wsKeep() {
  const m = wsDialog();
  if (!$("#ws-pane")) $("#main")?.classList.remove("ws-busy");   // no section on this page: nothing is hidden for a window
  if (!m || !m.classList.contains("ws-inline") || $("#ws-pane")?.contains(m)) return;
  const pane = $("#ws-pane");
  if (m.open && pane && onToolPage() && view.reelId === WS.page) { pane.append(m); wsMark(true); return; }
  if (!m.isConnected || m.parentElement !== document.body) document.body.append(m);
  m.classList.remove("ws-inline");
  if (!m.open) return;
  m.classList.add("ws-float");
  if (!modalDirty()) { MODAL.dirty = false; m.close(); } else closeModal();
}
// (2026-12-19, owner) a page that is a tab of another (WS_GROUPS, ui/rail-flyout.js). A tab whose add-on isn't installed stays
// and says who to ask (no disappearing features).
// (2026-12-20, owner: "make sure all top tabs appear at the same time and always in any workshop") the whole group has one row,
// the same on each of its pages: the main page (by its name), then each other page. (2026-12-25: a page's buttons are not tabs any
// more, so a group's row is one tab per page.)
const wsLinkTab = (id, label) => `<a role="tab" aria-selected="false" class="re-tab ws-link" href="${addr("addon", id)}" data-wslink="${esc(id)}">${esc(label)}</a>`;
const wsPageName = (id) => ((ADDON_INFO[id] || {}).name || id).replace(/^Pixel Studios /, "");
function wsGroupTabs(id) {
  const g = wsGroupOf(id);
  if (!g || !wsHostHere(g[0])) return { before: "", after: "", me: "" };
  const [host, ms] = g, pages = [[host, wsPageName(host)], ...ms];
  const tabsOf = ([p, l]) => wsLinkTab(p, l);
  const at = pages.findIndex(([p]) => p === id);
  return { before: pages.slice(0, at).map(tabsOf).join(""), after: pages.slice(at + 1).map(tabsOf).join(""), me: pages[at][1] };
}
function workshopSections() {
  const main = $("#main");
  if (!main || !onToolPage()) { wsKeep(); return; }
  // (2026-12-25, owner: "you go on one tab, the tab bar shows different options") the row belongs to ONE page and says which
  // (data-wspage); a row left from another page (a page drawn late wrote over this one) is dropped and drawn again for this page.
  // The row of every page of a group comes from the one list, WS_GROUPS, through wsGroupTabs: nothing else decides it.
  const have = $(":scope > .ws-tabs[data-wspage]", main);
  if (have && have.dataset.wspage === view.reelId) { wsKeep(); return; }
  if (have) { have.remove(); $(":scope > #ws-pane", main)?.remove(); }
  const btns = wsHeadButtons(main), grp = wsGroupTabs(view.reelId);
  if (!btns.length && !grp.before && !grp.after) { wsKeep(); return; }
  const name = ((ADDON_INFO[view.reelId] || {}).name || "this page").replace(/^Pixel Studios /, "");
  main.insertAdjacentHTML("afterbegin", tabBar([["list", grp.me ? esc(grp.me) : "Overview"]], "list",
    { attr: "wstab", cls: "ws-tabs sub-nav", label: `Sections of ${name}`, after: grp.after, navAttrs: `data-wspage="${esc(view.reelId)}"` }) + `<section id="ws-pane" class="ws-pane" hidden aria-label="Open window"></section>`);
  if (grp.before) $(":scope > .ws-tabs", main).insertAdjacentHTML("afterbegin", grp.before);
  $(":scope > .ws-tabs", main).onclick = async (e) => {
    const ln = e.target.closest("[data-wslink]");
    if (ln) {   // another page of this group: its add-on, or who to ask for it; on one of its sections, it opens there
      const id = ln.dataset.wslink;
      if (!installed(id) || !(ADDONS[id]?.page || ADDON_PAGE_ALIAS[id]?.())) { e.preventDefault(); e.stopPropagation(); needAddOn(id); }
      return;
    }
    const t = e.target.closest("[data-wstab]"); if (!t) return;
    const k = t.dataset.wstab, m = wsDialog();
    if (k === "win") return;
    if (m.open && m.classList.contains("ws-inline")) { await closeModal(); if (m.open) return; }   // "Keep editing": stay on the window
    if (k === "list") wsMark(false);
  };
  main.classList.remove("ws-busy");   // drawn again: the list shows, unless the window is still open (wsKeep puts it back)
  wsKeep();
}
wsDialog()?.addEventListener("close", wsClosed);
// and as soon as it closes (its "open" goes), not only when the "close" event comes, which can come later
if (wsDialog()) new MutationObserver(() => { if (!wsDialog().open) wsClosed(); }).observe(wsDialog(), { attributes: true, attributeFilter: ["open"] });
// Esc closes a window in the page as it closes a pop-up (a dialog opened with show() gets no "cancel" from the browser)
wsDialog()?.addEventListener("keydown", (e) => { const m = wsDialog(); if (e.key === "Escape" && m.open && m.classList.contains("ws-inline")) { e.preventDefault(); closeModal(); } });
AFTER_RENDER.add(workshopSections);
new MutationObserver(() => { const m = wsDialog(); if (m && !m.isConnected) wsKeep(); }).observe(document.getElementById("main") || document.body, { childList: true });

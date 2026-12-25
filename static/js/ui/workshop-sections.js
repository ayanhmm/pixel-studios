// ------------------------------------------------------------ Workshop pages: windows open on the page, not as pop-ups (2026-12-18, owner)
// On a Workshop page (voice studio, drawing desk, film editor, 3D player… the TOOL_ADDONS of ui/rail-flyout.js), the buttons at the
// top of the page become a row of section tabs pinned under the top bar (as on the Connections pages), with the page's own list as
// the first tab. A window the page opens (a tab's, or a list row's Edit) shows in a plain section of the page (#ws-pane) instead of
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
// the same on each of its pages: the main page (by its name) and its sections, then each other page and its sections. Another
// page's sections are the ones seen when it was last drawn (kept on this Mac, prefs.wsSecs); pressing one opens that page on it.
const wsLinkTab = (id, label, sec = "") => `<a role="tab" aria-selected="false" class="re-tab ws-link" href="${addr("addon", id)}" data-wslink="${esc(id)}"${sec ? ` data-wssec="${esc(sec)}"` : ""}>${esc(label)}</a>`;
const wsPageName = (id) => ((ADDON_INFO[id] || {}).name || id).replace(/^Pixel Studios /, "");
function wsGroupTabs(id, labels = []) {
  const g = wsGroupOf(id);
  if (!g || !wsHostHere(g[0])) return { before: "", after: "", me: "" };
  const [host, ms] = g, pages = [[host, wsPageName(host)], ...ms];
  const known = prefs.wsSecs || (prefs.wsSecs = {});
  // (an early run, before the page's own async part has drawn its buttons, has none yet: that keeps the last ones)
  if (labels.length && JSON.stringify(known[id] || []) !== JSON.stringify(labels)) { known[id] = labels; savePrefs(); }
  // (2026-12-21, owner: "the top level tabs for 3d character maker and watermark maker still only appear after we open their pages for
  // the first time") a page not seen yet on this Mac shows the sections its add-on names (ADDONS[id].sections: a list, or a function
  // that gives one), so the whole row is there from the start; once the page is drawn, what it really shows is kept instead.
  const named = (p) => { const s = ADDONS[p]?.sections; try { return (typeof s === "function" ? s() : s) || []; } catch { return []; } };
  // (2026-12-25) a page that names its sections (even none) is not overridden by what an older visit kept: a tab that no longer exists showed (and could not be opened)
  const secsOf = (p) => ADDONS[p]?.sections !== undefined ? named(p).map(wsText) : (known[p] || []);
  const tabsOf = ([p, l]) => wsLinkTab(p, l) + secsOf(p).map((s) => wsLinkTab(p, s, s)).join("");
  const at = pages.findIndex(([p]) => p === id);
  return { before: pages.slice(0, at).map(tabsOf).join(""), after: pages.slice(at + 1).map(tabsOf).join(""), me: pages[at][1] };
}
function workshopSections() {
  const main = $("#main");
  if (!main || !onToolPage() || $(":scope > .ws-tabs", main)) { wsKeep(); return; }
  const btns = wsHeadButtons(main), grp = wsGroupTabs(view.reelId, btns.map(wsLabel));
  if (!btns.length && !grp.before && !grp.after) { wsKeep(); return; }
  btns.forEach((b, n) => { b.dataset.wsBtn = String(n); b.classList.add("ws-moved"); });
  const name = ((ADDON_INFO[view.reelId] || {}).name || "this page").replace(/^Pixel Studios /, "");
  main.insertAdjacentHTML("afterbegin", tabBar([["list", grp.me ? esc(grp.me) : "Overview"], ...btns.map((b, n) => [String(n), esc(wsLabel(b))])], "list",
    { attr: "wstab", cls: "ws-tabs sub-nav", label: `Sections of ${name}`, after: grp.after }) + `<section id="ws-pane" class="ws-pane" hidden aria-label="Open window"></section>`);
  if (grp.before) $(":scope > .ws-tabs", main).insertAdjacentHTML("afterbegin", grp.before);
  $$("#main > .tb-toolbar").forEach((r) => { if (![...r.children].some((c) => !c.classList.contains("ws-moved") && !c.matches(".grow, .tb-count, :empty"))) r.classList.add("ws-moved"); });
  $(":scope > .ws-tabs", main).onclick = async (e) => {
    const ln = e.target.closest("[data-wslink]");
    if (ln) {   // another page of this group: its add-on, or who to ask for it; on one of its sections, it opens there
      const id = ln.dataset.wslink;
      if (!installed(id) || !(ADDONS[id]?.page || ADDON_PAGE_ALIAS[id]?.())) { e.preventDefault(); e.stopPropagation(); needAddOn(id); }
      else WS.goto = ln.dataset.wssec || "";
      return;
    }
    const t = e.target.closest("[data-wstab]"); if (!t) return;
    const k = t.dataset.wstab, m = wsDialog();
    if (k === "win") return;
    if (m.open && m.classList.contains("ws-inline")) { await closeModal(); if (m.open) return; }   // "Keep editing": stay on the window
    if (k === "list") { wsMark(false); return; }
    WS.want = k;
    $(`[data-ws-btn="${k}"]`, main)?.click();
    setTimeout(() => { if (!m.open) WS.want = ""; }, 3000);   // a button that opens no window (a full-screen editor): the list stays the tab
  };
  main.classList.remove("ws-busy");   // drawn again: the list shows, unless the window is still open (wsKeep puts it back)
  wsKeep();
  if (WS.goto && btns.length) { const n = btns.findIndex((b) => wsLabel(b) === WS.goto); WS.goto = ""; if (n >= 0) setTimeout(() => $(`#main > .ws-tabs [data-wstab="${n}"]`)?.click(), 0); }   // a section pressed on another page of the group
}
wsDialog()?.addEventListener("close", wsClosed);
// and as soon as it closes (its "open" goes), not only when the "close" event comes, which can come later
if (wsDialog()) new MutationObserver(() => { if (!wsDialog().open) wsClosed(); }).observe(wsDialog(), { attributes: true, attributeFilter: ["open"] });
// Esc closes a window in the page as it closes a pop-up (a dialog opened with show() gets no "cancel" from the browser)
wsDialog()?.addEventListener("keydown", (e) => { const m = wsDialog(); if (e.key === "Escape" && m.open && m.classList.contains("ws-inline")) { e.preventDefault(); closeModal(); } });
AFTER_RENDER.add(workshopSections);
new MutationObserver(() => { const m = wsDialog(); if (m && !m.isConnected) wsKeep(); }).observe(document.getElementById("main") || document.body, { childList: true });

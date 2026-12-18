// ------------------------------------------------------------ Workshop pages: windows open on the page, not as pop-ups (2026-12-18, owner)
// On a Workshop page (voice studio, drawing desk, film editor, 3D player… the TOOL_ADDONS of ui/rail-flyout.js), the buttons at the
// top of the page become a row of section tabs pinned under the top bar (as on the Connections pages), with the page's own list as
// the first tab. A window the page opens (a tab's, or a list row's Edit) shows in a plain section of the page (#ws-pane) instead of
// a pop-up over it: the same window, the same buttons, just without the pop-up. Closing it (its ×, Cancel, Save, or the first tab)
// brings the list back, and asks first when something isn't saved, as a pop-up does.
// How: modal() (dialogs/modal.js) asks workshopInline() before it opens #modal; on a Workshop page the <dialog> is moved into the
// section and opened with show() (not showModal), and goes back to the end of <body> when it closes, so every other page keeps its
// pop-ups. Nothing in the add-ons changes: they still call modal(). A page that is drawn again while the window is open keeps it.
// What is not a window stays as it was: the film editor's full-screen editor and the 3D stages open over the page as before.
const WS = { want: "", dlg: null, page: "" };
const wsDialog = () => WS.dlg || (WS.dlg = document.getElementById("modal"));
const wsLabel = (b) => (b.getAttribute("aria-label") || b.textContent || "").replace(/\s+/g, " ").trim().replace(/^[^\p{L}\p{N}]+/u, "").replace(/^Create:\s*/, "").replace(/[…:]+$/, "").trim() || "Open";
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
// modal() asks this first: true = it opened #modal in the page's section
function workshopInline(m) {
  const pane = $("#ws-pane");
  if (!pane || !onToolPage() || m.open) return false;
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
function workshopSections() {
  const main = $("#main");
  if (!main || !onToolPage() || $(":scope > .ws-tabs", main)) { wsKeep(); return; }
  const btns = wsHeadButtons(main);
  if (!btns.length) { wsKeep(); return; }
  WS.page = view.reelId;
  btns.forEach((b, n) => { b.dataset.wsBtn = String(n); b.classList.add("ws-moved"); });
  const name = ((ADDON_INFO[view.reelId] || {}).name || "this page").replace(/^Pixel Studios /, "");
  main.insertAdjacentHTML("afterbegin", tabBar([["list", "Overview"], ...btns.map((b, n) => [String(n), esc(wsLabel(b))])], "list",
    { attr: "wstab", cls: "ws-tabs sub-nav", label: `Sections of ${name}` }) + `<section id="ws-pane" class="ws-pane" hidden aria-label="Open window"></section>`);
  $$("#main > .tb-toolbar").forEach((r) => { if (![...r.children].some((c) => !c.classList.contains("ws-moved") && !c.matches(".grow, .tb-count, :empty"))) r.classList.add("ws-moved"); });
  $(":scope > .ws-tabs", main).onclick = async (e) => {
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
}
wsDialog()?.addEventListener("close", wsClosed);
AFTER_RENDER.add(workshopSections);
new MutationObserver(() => { const m = wsDialog(); if (m && !m.isConnected) wsKeep(); }).observe(document.getElementById("main") || document.body, { childList: true });

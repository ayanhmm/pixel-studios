// ------------------------------------------------------------ One window above another (2026-12-27, owner)
// The studio's windows share one frame, #modal. modal() called while a window is open fills that frame again, which is right for a
// window that draws itself again or goes on to its next step, and wrong for a window that has nothing to do with it: Site Settings,
// pressed while a maker was open on a Workshop page, took the maker's place and what was being made in it was gone.
// So a window that comes from outside the open one opens in a frame of its own above it; closing it shows the one below as it was.
// From outside means: modal(…, { popup: true }), or the last press was on the studio's own frame (the menus, the top bar, a notice,
// the command palette, or anything marked data-over-windows, which an add-on puts on a part of its own that floats over the page).
// The frame above has the same ids (#modal, #modal-body) and comes first in the page, so $("#modal") is always the window on top.
// A maker that looks its own window up again later uses windowWith(".something-of-its-own"), so it never writes in the one above.
const OVER = { pressed: 0, stack: [], shells: [], after: new Set() };   // stack: the frames above, each with what it covers; after: run when one is gone
const OVER_OUTSIDE = "#sidebar, #sub-rail, #topbar, #alerts, #errbox, #cmdk, #toast, #undo-note, #ff-reload, [data-over-windows]";
["pointerdown", "keydown", "click"].forEach((ev) => document.addEventListener(ev, (e) => {
  if (ev === "keydown" && e.key !== "Enter" && e.key !== " ") return;
  OVER.pressed = e.target?.closest?.(OVER_OUTSIDE) ? Date.now() : 0;
}, true));
/** What every window frame does (its ×, Esc, what stops when it closes): wired on the page's own frame now, on each one above when it is made. */
function windowShell(wire) { OVER.shells.push(wire); wire($("#modal")); }
/** The open window that holds sel (a class of its own), also when another one is open above it; else the window on top. */
const windowWith = (sel) => $(`#modal-body:has(${sel})`) || $("#modal-body");
/** modal() asks this first: makes a frame above the open window when the new one comes from outside it. */
function windowOver(popup) {
  const outside = Date.now() - OVER.pressed < 3000; OVER.pressed = 0;   // (one press opens one window: drawn again, it fills its own frame)
  const under = $("#modal");
  if (!under.open || !(popup || outside)) return;
  const m = document.createElement("dialog"); m.id = "modal"; m.dataset.over = "";
  m.innerHTML = `<button type="button" class="modal-x" aria-label="Close" data-tip="Close">×</button><form method="dialog" id="modal-body"></form>`;
  OVER.stack.push({ m, dirty: MODAL.dirty, tidy: MODAL.tidy });
  MODAL.dirty = false; MODAL.tidy = [];
  document.body.prepend(m);
  OVER.shells.forEach((wire) => wire(m));
  // Esc, by the key itself: once the page behind is drawn again, the browser gives Esc to the window below (put back in the page)
  m.addEventListener("keydown", (e) => { if (e.key === "Escape" && !e.defaultPrevented && m.open) { e.preventDefault(); closeModal(); } });
  new MutationObserver((_, mo) => { if (!m.open) { mo.disconnect(); windowGone(m); } }).observe(m, { attributes: true, attributeFilter: ["open"] });
}
/** A window above closed: the one it covered is the window again, with its unsaved changes and its tidy-ups. */
function windowGone(m) {
  const i = OVER.stack.findIndex((x) => x.m === m); if (i < 0) return;
  const [{ dirty, tidy }] = OVER.stack.splice(i, 1), above = OVER.stack[i];
  $$("audio, video", m).forEach((x) => { try { x.pause(); } catch { /* */ } });
  m.removeAttribute("id"); $("#modal-body", m)?.removeAttribute("id");   // it stays in the page until its "close" event has come
  m.addEventListener("close", () => m.remove(), { once: true }); setTimeout(() => m.remove(), 2000);
  if (above) { above.tidy.splice(0).forEach((f) => f(true)); Object.assign(above, { dirty, tidy }); return; }   // one between two others went
  MODAL.tidy.splice(0).forEach((f) => f(true));
  MODAL.dirty = $("#modal").open && dirty; MODAL.tidy = tidy;
  OVER.after.forEach((f) => f());
}

// ---- Back with a window open (2026-12-27, owner: "the page goes back but pop up remains open") closes that window, as Esc does (one with
// changes not saved asks first), and the page stays where it was. The browser has already gone back by the time it says so, so it is sent
// to where it was again; nothing is drawn in between. A maker shown inside a Workshop page is part of the page: Back leaves it as before.
const BACK = { step: 1, then: null };   // step: how far to go to be where it was again (0: not a Back or Forward at all); then: what to do once there
window.navigation?.addEventListener?.("currententrychange", (e) => { BACK.step = e.navigationType === "traverse" ? e.from.index - navigation.currentEntry.index : 0; });
/** The window on top that covers the page: a question over the shared one first; null when none is open. */
const windowOnTop = () => { const open = $$("dialog").filter((d) => d.matches(":modal")); return open.filter((d) => d.id !== "modal").at(-1) || open[0] || null; };
function backClosesWindow() {
  if (BACK.then) { BACK.then(); return true; }
  if (!windowOnTop() || !BACK.step) return false;
  const late = setTimeout(() => BACK.then?.(), 800);   // (nothing to go forward to: it closes all the same)
  BACK.then = () => {
    clearTimeout(late); BACK.then = null; closeSelPop();
    const d = windowOnTop();
    if (d && d.dispatchEvent(new Event("cancel", { cancelable: true }))) d.close();
  };
  history.go(BACK.step);
  return true;
}

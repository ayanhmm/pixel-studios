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

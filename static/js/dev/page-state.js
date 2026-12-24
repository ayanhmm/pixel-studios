// ---- Developer tools → Copy page state (2026-12-24, owner): one block of plain text with most of what a bug report needs, to
// paste into a prompt. It holds the address and page, the picked tabs, the open pop-up, what is selected, the studio's page
// version and how many changes wait to be saved, this page's Filters, Search, Sort and Contents, the last 10 requests the page
// made through call() (method, address and status only: no request bodies, no answers, and the address without its ?… values),
// and the last few errors. Nothing is kept on disk: the request list lives in memory, and only while this switch is on.
const DEVPS = { calls: [] };
const DEVPS_KEEP = 10;
// call() (core/dom.js) tells callWatch about each request it finished; it is set only while this switch is on
function devCallSeen(method, path, status) {
  const [p, q] = String(path || "").split("?");
  DEVPS.calls.push({ at: Date.now(), method, path: p + (q !== undefined ? "?…" : ""), status });
  if (DEVPS.calls.length > DEVPS_KEEP) DEVPS.calls.splice(0, DEVPS.calls.length - DEVPS_KEEP);
}
function devPageStateOn(on) {
  callWatch = on ? devCallSeen : null;
  if (!on) DEVPS.calls.length = 0;
}
const devTime = (t) => new Date(t).toLocaleTimeString();
// the picked tab of every tab row on screen, outside pop-ups unless asked
function devPickedTabs(root) {
  return [...root.querySelectorAll("[role=tablist]")].filter((n) => n.offsetParent !== null || n.getClientRects().length)
    .map((n) => n.querySelector("[aria-selected=true], [aria-current=page], .on")).filter(Boolean).map((t) => devClean(t.dataset.name || t.textContent)).filter(Boolean);
}
// the page's state as text. skipModal: leave out the open pop-up (when Site Settings itself asks, its own pop-up isn't the state)
function devPageStateText({ skipModal = typeof SS === "object" && SS.isOpen } = {}) {
  const m = $("#modal"), open = m?.open && !skipModal;
  const lines = [`Pixel Studios page state (copied ${new Date().toLocaleString()})`];
  lines.push(`Address: ${devAddress()}`);
  lines.push(`Page: ${devPageName()}`);
  const tabs = devPickedTabs($("#main") || document.body);
  if (tabs.length) lines.push(`Picked tabs: ${tabs.join(" > ")}`);
  if (open) {
    const h = m.querySelector("h1, h2, h3");
    lines.push(`Open pop-up: ${devClean(h?.textContent || "untitled")}${devPickedTabs(m).length ? " (tabs: " + devPickedTabs(m).join(" > ") + ")" : ""}`);
  } else lines.push("Open pop-up: none");
  const picked = [...document.querySelectorAll("#main [aria-selected=true]:not([role=tab]), #main .picked, #main .selected" + (open ? ", #modal [aria-selected=true]:not([role=tab]), #modal .picked, #modal .selected" : ""))].slice(0, 10).map((x) => devNameOf(x, { count: false }));
  const sel = typeof urlGet === "function" ? urlGet("select") : "";
  lines.push(`Selected: ${picked.length ? picked.join("; ") : "nothing marked as selected"}${sel ? ` (address select=${decodeURIComponent(sel)})` : ""}`);
  const f = document.activeElement;
  if (f && f !== document.body && f !== document.documentElement) lines.push(`Focus: ${devNameOf(f, { count: false })}`);
  lines.push(`Studio page version: ${S.config?.page_version || "unknown"}; changes waiting to be saved: ${Number(S.config?.unsaved || 0)}${S.offline ? "; the studio isn't answering" : ""}`);
  // this page's list choices: Filters and Search are in the address (ui/url-state.js), Sort is on its button, Contents in prefs
  const get = (k) => { const v = typeof urlGet === "function" ? urlGet(k) : ""; try { return decodeURIComponent(v); } catch { return v; } };
  const sortTip = $("#main summary[aria-label=Sort]")?.dataset.tip || "";
  const list = $("#main [data-ct-page]"), ctPage = list?.dataset.ctPage;
  const hidden = ctPage && typeof ctOff === "function" ? Object.entries(ctOff(ctPage)).filter(([, off]) => off).map(([k]) => k) : [];
  lines.push(`Filters: ${get("filters") || "none"}; Search: ${get("q") || "none"}; ${sortTip || "Sort: none on this page"}; Contents hidden: ${ctPage ? (hidden.join(", ") || "nothing") : "no Contents on this page"}`);
  lines.push(`Window: ${innerWidth}×${innerHeight}, theme ${document.documentElement.dataset.theme || "auto"}`);
  lines.push(DEVPS.calls.length ? `Last ${DEVPS.calls.length} requests (oldest first; method, address, status):` : "Requests: none since Copy page state was turned on");
  DEVPS.calls.forEach((c) => lines.push(`  ${devTime(c.at)}  ${c.method} /api/${c.path}  ${c.status}${Number(c.status) >= 200 && Number(c.status) < 400 ? "" : "  ✗ failed"}`));
  const errs = devErrorsForState();
  lines.push(errs.length ? "Recent errors (newest first):" : "Recent errors: none");
  errs.forEach((e) => lines.push(`  ${devTime(e.at)}  ${e.kind}: ${e.msg}${e.page && e.page !== devAddress() ? `  (on ${e.page})` : ""}`));
  return lines.join("\n");
}
// the errors to list: Show errors on screen's own list when it is on, else the studio's recent error messages (ui/alerts.js)
function devErrorsForState() {
  if (devToolOn("errors") && DEVERR.list.length) return DEVERR.list.slice(0, 5);
  return (typeof errorsList === "object" ? errorsList : []).slice(0, 5).map((e) => ({ at: e.at, kind: "Studio message", msg: e.msg, page: "" }));
}

// ---- Developer tools → Show errors on screen (2026-12-24, owner): page faults usually go only to the browser's console, where
// nobody looks. While this switch is on, a small bubble in the bottom right corner counts them, and pressing it lists them
// (newest first): the time, what kind, the message, the page it happened on and the first lines of its stack, each with a Copy
// button, and a Clear button for the list. It catches uncaught page errors, promises that failed with no one to catch them,
// and every message the studio shows with showError (which includes every request that failed). The console is left as it is.
// With the switch off nothing is listened to.
const DEVERR = { list: [], open: false };
const DEVERR_KEEP = 50;
const devStack = (s) => String(s || "").split("\n").map((l) => l.trim()).filter(Boolean).slice(0, 4).join("\n");
function devErrAdd(kind, msg, stack = "") {
  DEVERR.list.unshift({ at: Date.now(), kind, msg: devClean(msg, 300) || "(no message)", page: devAddress(), stack: devStack(stack) });
  if (DEVERR.list.length > DEVERR_KEEP) DEVERR.list.length = DEVERR_KEEP;
  devErrDraw();
}
const devOnError = (e) => { if (e instanceof ErrorEvent) devErrAdd("Page error", e.message || String(e.error), e.error?.stack || (e.filename ? `${e.filename}:${e.lineno}:${e.colno}` : "")); };
const devOnRejection = (e) => devErrAdd("Promise failed", e.reason?.message || String(e.reason), e.reason?.stack || "");
// showError (ui/alerts.js) tells showErrorWatch about each message; a request that failed says which one
const devOnShowError = (msg, d = {}) => devErrAdd(d.method && d.path ? `Request ${d.method} /api/${String(d.path).split("?")[0]} (${d.status})` : "Studio message", msg, d.method === "render" ? d.answer : "");
function devErrorsOn(on) {
  if (on) { window.addEventListener("error", devOnError); window.addEventListener("unhandledrejection", devOnRejection); showErrorWatch = devOnShowError; devErrDraw(); return; }
  window.removeEventListener("error", devOnError); window.removeEventListener("unhandledrejection", devOnRejection); showErrorWatch = null;
  DEVERR.list.length = 0; DEVERR.open = false;
  ["#dev-err-bubble", "#dev-err-list"].forEach((s) => { const el = $(s); if (el) { try { el.hidePopover(); } catch { /* */ } el.remove(); } });
}
const devErrText = (e) => `${new Date(e.at).toLocaleString()}  ${e.kind}: ${e.msg}\nPage: ${e.page}${e.stack ? "\n" + e.stack : ""}`;
function devErrListHtml() {
  const items = DEVERR.list.map((e, i) => `<li class="dev-err"><div><span class="muted">${esc(new Date(e.at).toLocaleTimeString())}</span> <b>${esc(e.kind)}</b></div>
    <div class="dev-err-msg">${esc(e.msg)}</div><div class="muted dev-meta">Page <code>${esc(e.page)}</code></div>
    ${e.stack ? `<pre class="dev-err-stack">${esc(e.stack)}</pre>` : ""}<button type="button" class="ghost small" data-dev-errcopy="${i}" data-tip="Copy this error">⧉ Copy</button></li>`).join("");
  return `<div class="dev-pop-head"><b>Page errors</b><span class="row" style="gap:4px"><button type="button" class="ghost small" data-dev-errclear ${DEVERR.list.length ? "" : "disabled"} data-tip="Empty the list">Clear</button>
    <button type="button" class="ghost small dev-x" aria-label="Close" data-tip="Close">×</button></span></div>
    ${items ? `<ul class="dev-err-items">${items}</ul>` : `<div class="muted" style="padding:6px 0">No errors since this was turned on.</div>`}`;
}
function devErrDraw() {
  if (!devToolOn("errors")) return;
  let b = $("#dev-err-bubble");
  if (!b) {
    b = document.createElement("button"); b.type = "button"; b.id = "dev-err-bubble"; b.className = "dev-err-bubble";
    b.onclick = () => { DEVERR.open = !DEVERR.open; devErrDraw(); };
    document.body.append(b);
  }
  const n = DEVERR.list.length;
  b.innerHTML = `<span aria-hidden="true">⚠</span> ${n}`;
  b.classList.toggle("has", n > 0);
  b.setAttribute("aria-label", `${n} page error${n === 1 ? "" : "s"}: show the list`); b.dataset.tip = `${n} page error${n === 1 ? "" : "s"} since this was turned on (Developer tools)`;
  onTop(b, { pressed: true, stays: true });   // (also above a window opened since)
  let l = $("#dev-err-list");
  if (!DEVERR.open) { if (l) { try { l.hidePopover(); } catch { /* */ } l.remove(); } return; }
  if (!l) {
    l = document.createElement("div"); l.id = "dev-err-list"; l.className = "dev-pop dev-err-pop"; l.setAttribute("role", "dialog"); l.setAttribute("aria-label", "Page errors");
    l.addEventListener("click", (e) => {
      if (e.target.closest(".dev-x")) { DEVERR.open = false; devErrDraw(); return; }
      if (e.target.closest("[data-dev-errclear]")) { DEVERR.list.length = 0; devErrDraw(); return; }
      const c = e.target.closest("[data-dev-errcopy]"); if (c) copyText(devErrText(DEVERR.list[Number(c.dataset.devErrcopy)]), c);
    });
    document.body.append(l);
  }
  l.innerHTML = devErrListHtml();
  onTop(l, { pressed: true, stays: true }); onTop(b, { pressed: true, stays: true });   // the bubble stays above its list
}

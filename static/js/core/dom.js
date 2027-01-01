// (2026-12-18) The Library's pages (audios, images, videos) live at /library/<page>. They used to be /catalog/<page>: that address is
// DEPRECATED: it still opens the same page and is rewritten to the new one, so old bookmarks and links keep working.
const LIB_ADDR = ["audios", "images", "videos"];
// Pixel Studios front end: plain JS, no build step.
const $ = (s, el = document) => el.querySelector(s);
const $$ = (s, el = document) => [...el.querySelectorAll(s)];
// A link's address for href: only web (http, https), mail and the studio's own (/…, #…) addresses; anything else
// (javascript:, data:…) becomes "#" (code review 2026-12-02 #9: addresses from Openverse and Commons went in as given)
const safeHref = (u) => { const t = String(u ?? "").trim(); return esc(/^(https?:\/\/|mailto:|\/(?!\/)|#)/i.test(t) ? t : "#"); };
// (code review 2026-12-08 #47) a link to an outside site whose address is in a config file (an add-on's, given in S.config): its host as the words
const outLink = (u) => { try { return `<a href="${safeHref(u)}" target="_blank" rel="noopener" class="small">${esc(new URL(u).host)} ↗</a>`; } catch { return ""; } };
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
// The choices of a drop-down: list holds [value, label] pairs or things with an id and a name; cur is the one picked.
const optionList = (list, cur) => list.map((x) => Array.isArray(x) ? x : [x.id, x.name]).map(([v, l]) => `<option value="${esc(v)}"${v === cur ? " selected" : ""}>${esc(l)}</option>`).join("");
let S = { sites: [], projects: [], reels: [], connections: {}, config: {} };
// Connections (2026-11-29): three groups along the top (Video based, Image based, Audio based), each with its sections as
// sub-tabs. [group, label, icon, [[page, address, label, kind of site, medium (scorers and removers), icon]]]. Addresses:
// /connections/<group>/<section>; the older one-part ones (/connections/video, /connections/scoring…) still open.
const CONN_GROUPS = [
  ["video", "Video based", "video-sites", [["sites", "generation", "Generation", "video", "", "video-sites"], ["clip-sites", "clipping", "Clipping", "clipping", "", "video-clipping"],
    ["render-sites", "renderers", "Renderers", "render", "", "video-sites"], ["score-video", "scoring", "Scoring", "scoring", "video", "scoring"], ["bg-video", "background-removal", "Background removal", "background-removal", "video", "background-removal"]]],
  ["image", "Image based", "images", [["images", "generation", "Generation", "images", "", "images"], ["score-sites", "scoring", "Scoring", "scoring", "image", "scoring"],
    ["bg-sites", "background-removal", "Background removal", "background-removal", "image", "background-removal"]]],
  ["audio", "Audio based", "audio", [["audio", "generation", "Generation", "audio", "", "audio"], ["cap-sites", "captions", "Captions", "captions", "", "captions"],
    ["score-audio", "scoring", "Scoring", "scoring", "audio", "scoring"]]],
  // (2026-12-13, the owner: no disappearing features) AI agents' two tabs are always there: without their add-on (agent autopilot,
  // semantic search) they say to ask the administrator (connections/agent-tabs.js).
  ["agents", "AI agents", "ai-agents", [["ai-agents", "providers", "Providers", "llm", "", "ai-agents",
    { render: () => renderProviders(), list: () => (agentsOn() && addOn("agent-autopilot")?.providers?.()) || [] }], ["semantic-index", "semantic-index", "Semantic index", "semantic-index", "", "semantic-index",
    { render: () => renderSemanticIndex(), list: () => (S.local_models || []).filter((x) => x.show_in === "semantic-index") }]]]];   // (add-ons add groups of their own: addOnConnGroup)
const CONN_PAGE = {};
CONN_GROUPS.forEach(([g, gl, gic, subs]) => subs.forEach(([pg, sub, l, kind, medium, ic, fns = {}]) => { CONN_PAGE[pg] = { group: g, groupLabel: gl, groupIcon: gic, sub, label: l, kind, medium, icon: ic, render: fns.render, list: fns.list }; }));
const CONN_ADDR = Object.fromEntries(Object.entries(CONN_PAGE).map(([pg, x]) => [pg, `${x.group}/${x.sub}`]));
const ADDR_CONN = { ...Object.fromEntries(Object.entries(CONN_ADDR).map(([k, v]) => [v, k])),
  video: "sites", clipping: "clip-sites", captions: "cap-sites", audio: "audio", images: "images", image: "images", scoring: "score-sites", "background-removal": "bg-sites", render: "render-sites" };   // older addresses
let view = parseHash();
// Page choices only (sorting, filters, folded groups, theme). Carried over from the app's old name once.
// (review 2026-12-23) Reading them can fail: Safari's private browsing and blocked site data throw, and a write cut
// short by a full store leaves text that isn't JSON. This is the first line of the first script, so an error here used
// to stop the whole studio loading — with the page then saying the studio wasn't answering. Losing page choices is a
// small thing; losing the studio is not. Every other place that touches localStorage already guards it this way.
const store = {
  get(k) { try { return localStorage.getItem(k); } catch { return null; } },
  set(k, v) { try { localStorage.setItem(k, v); return true; } catch { return false; } },
  drop(k) { try { localStorage.removeItem(k); } catch { /* nothing to do */ } },
};
const prefs = (() => {
  const raw = store.get("pixelstudios-prefs") || store.get("reelstudio-prefs") || "{}";
  try { const p = JSON.parse(raw); return p && typeof p === "object" && !Array.isArray(p) ? p : {}; }
  catch { store.drop("pixelstudios-prefs"); return {}; }   // damaged: start again rather than stop the studio
})();
const savePrefs = () => store.set("pixelstudios-prefs", JSON.stringify(prefs));
// Every collapsible section starts closed. What you open stays open only while you're on that page: changing page,
// closing or reloading closes them all again. So open/closed is kept in memory, never saved.
if ("folded" in prefs || "sideOpen" in prefs || "sideClosed" in prefs || "foldsVersion" in prefs) {
  delete prefs.folded; delete prefs.sideClosed; delete prefs.sideOpen; delete prefs.foldsVersion; savePrefs();
}
const FOLD_STATE = {};   // card or clip -> closed?, for the page on screen
const SIDE_OPEN = {};    // left-menu groups and folders you opened (until a reload)
const openDetails = new Set();   // which "Edit details" boxes are open, kept across re-renders

// Pages have plain addresses: /home, /inbox, /<project>/<video>. Old "#/…" links still work (they're turned into these).
if (location.hash.startsWith("#/")) { history.replaceState(null, "", "/" + location.hash.slice(2)); view = parseHash(); }
// Connections' sections and Catalog's tabs have addresses named as on screen: /connections/video, /catalog/images…
// (inside, the pages keep short ids: "sites", "templates"…). Older addresses (/sites, /templates/images) still open.
function addr(a, b = "") {   // a page (and its sub-page) → its address
  if (CONN_ADDR[a] && !b) return `/connections/${CONN_ADDR[a]}`;
  if (a === "templates" && LIB_ADDR.includes(b)) return `/library/${b}`;
  if (a === "templates") return `/catalog${b ? "/" + (b === "motion" ? "motion-instructions" : b.split("/").map(encodeURIComponent).join("/")) : ""}`;
  return `/${encodeURIComponent(a)}${b ? "/" + encodeURIComponent(b) : ""}`;
}
function parseHash() {
  const [, a = "", b = "", c = ""] = location.pathname.split("/").map((x) => decodeURIComponent(x));
  if (a === "workshop" && b && typeof wsRoute === "function") { const r = wsRoute(b, c); if (r) return r; }   // (2026-12-26) a Workshop tool: /workshop/<tool> and /workshop/<tool>/<tab> (ui/workshop-menu.js)
  if (a === "connections") return { page: ADDR_CONN[c ? `${b}/${c}` : b] || ADDR_CONN[b] || "sites", reelId: "" };
  if (a === "library" && LIB_ADDR.includes(b)) return { page: "templates", reelId: b };
  if (a === "catalog" && LIB_ADDR.includes(b)) { history.replaceState(null, "", addr("templates", b) + location.search); return parseHash(); }   // deprecated address → the new one
  if (a === "catalog") return { page: "templates", reelId: b === "motion-instructions" ? "motion" : b, sub: c };   // sub: one page of a tab that has several (ui/catalog-menu.js)
  if ((CONN_ADDR[a] && !b) || a === "templates") { history.replaceState(null, "", addr(a, b) + location.search); return parseHash(); }   // an older address (2026-12-21: keeps its ?filters=… and ?popup=…)
  return { page: a, reelId: b };
}
function go(a, b = "") {
  if (a === "catalog" && LIB_ADDR.includes(b)) a = "library";
  if (a === "connections" || a === "catalog") { history.pushState(null, "", `/${a}${b ? "/" + b.split("/").map(encodeURIComponent).join("/") : ""}`); view = parseHash(); window.scrollTo(0, 0); render(); return; }
  const to = addr(a, b);
  if (location.pathname !== to) history.pushState(null, "", to);
  view = parseHash();
  window.scrollTo(0, 0);
  render();
}
// Back with a window open closes the window and stays on the page (dialogs/window-over.js)
window.addEventListener("popstate", () => { if (backClosesWindow()) return; view = parseHash(); render(); });
// Links inside the app (href="/inbox") change the page without reloading it.
document.addEventListener("click", (e) => {
  const a = e.target.closest("a[href^='/']");
  if (!a || a.target || e.metaKey || e.ctrlKey || e.shiftKey || e.button !== 0) return;
  const href = a.getAttribute("href");
  if (/^\/(api|user-data|intro)\b/.test(href) || /\.[a-z0-9]{2,5}(\?|#|$)/i.test(href)) return;   // files and the intro page load normally
  e.preventDefault();
  if (a.closest("#modal")) $("#modal").close();
  const [, x = "", ...rest] = href.split("#")[0].split("/");
  go(decodeURIComponent(x), rest.map(decodeURIComponent).join("/"));
});

// (2026-12-24) Developer tools → Copy page state sets this while it is on, to keep the last few requests (method, address, status);
// null otherwise, so call() does nothing more than before
let callWatch = null;
// RULE (2026-12-26, owner: "the entire page starts glitching" on the template editor's Sound part): call() draws the page again, because it
// changed something. So code that runs while the page is being DRAWN (a wire…, mount… or draw function) must never use call() with a POST:
// drawn -> asked -> drawn again -> asked again, for ever (104 times in 4 seconds). A request that only asks something uses askStudio(), which draws nothing.
async function call(method, path, body, extraHeaders = {}) {
  const data = await sendToStudio(method, path, body, extraHeaders);
  if (method !== "GET") await refresh(true);   // (reading changes nothing, so there is nothing new to draw)
  return data;
}
/** A POST that only asks (nothing in the studio changes): its answer, without drawing the page again. Errors are shown as call() shows them. */
const askStudio = (path, body) => sendToStudio("POST", path, body);
async function sendToStudio(method, path, body, extraHeaders = {}) {
  const opts = { method, headers: { ...extraHeaders } };
  if (body instanceof Blob) opts.body = body;
  else if (body !== undefined) { opts.body = JSON.stringify(body); opts.headers["Content-Type"] = "application/json"; }
  let res, raw, data, declined = false;
  for (let asked = false; ; asked = true) {
    try { res = await fetch("/api/" + path, opts); }
    catch (e) { callWatch?.(method, path, "no answer"); S.offline = true; renderAlerts(); showError("Pixel Studios didn't answer, so that wasn't done. Is it still running?", { method, path, status: "no answer", answer: String(e?.message || e) }); throw new Error("offline"); }
    raw = await res.text().catch(() => ""); data = (() => { try { return JSON.parse(raw); } catch { return {}; } })();
    // (2026-12-24, owner) a request over the studio's usual size is asked about, not refused: a pop-up, and on a yes it is sent again
    if (res.status === 413 && data.ask === "big" && !asked) {
      if (await askBigRequest(data) === "send") { opts.headers["X-Allow-Big"] = "1"; continue; }
      declined = true;
    }
    break;
  }
  callWatch?.(method, path, res.status);
  if (declined) throw new Error(data.error);   // they said no: no error pop-up on top of that
  if (!res.ok) { showError(data.error || `Something went wrong (error ${res.status}).`, { method, path, status: res.status, answer: raw }); throw new Error(data.error); }
  return data;
}

// Floating labels, pop-ups and messages go on the browser's top layer, so they show over an open pop-up (a <dialog>) too.
// RULE: a popover starts with the browser's "inset: 0" (stuck to all four edges). Safari does not drop it for a plain `inset: auto`, so a
// pop-up the page places itself (left/top set in JS) needs `.its-class:popover-open { inset: auto; }` in its CSS (see #tip, .dev-pop, .fe-menu).
// RULE: while a window (a <dialog>) is open the browser lets nothing outside it be clicked, even what shows above it: a click goes
// through to what is under it. So a box with something to press in it says { pressed: true }, and is put inside the window (2026-12-30).
// stays: it doesn't belong to that window (an error, a notice), so when the window closes it goes back on the page, still showing.
function onTop(el, { pressed = false, stays = false } = {}) {
  const win = pressed && typeof windowOnTop === "function" ? windowOnTop() : null, at = win || document.body;
  if (pressed && el.parentElement !== at) { try { el.hidePopover(); } catch { /* not shown */ } at.append(el); }
  if (win && stays) new MutationObserver((_, mo) => { if (win.open) return; mo.disconnect(); if (el.parentElement === win) onTop(el, { pressed, stays }); })   // (its "close" event can come late)
    .observe(win, { attributes: true, attributeFilter: ["open"] });
  if (!el.popover) el.popover = "manual";
  try { if (el.matches(":popover-open")) el.hidePopover(); el.showPopover(); } catch { /* an older browser: z-index still works outside pop-ups */ }
}
// (2026-12-24, owner) a section under the video that folds (a <details>): fn draws what is in it once it is open: now if it is, else when
// it is first opened. sec._go() draws it at once (a button that opens the section and then needs its content).
function lazySection(sec, fn) {
  if (!sec) return;
  let done = false;
  const go = () => { if (done || !sec.open) return; done = true; fn(); };
  sec._go = go; sec.addEventListener("toggle", go); go();
}
function toast(msg) {
  const t = $("#toast");
  t.textContent = msg; onTop(t); t.classList.add("show");
  clearTimeout(toast.t); toast.t = setTimeout(() => t.classList.remove("show"), 3200);
}

// ---- shared: use these, don't copy. For the studio's page and its add-ons' pages alike. Sending a file: upload,
// onFiles. Dragging: pointerDrag. Letting a sound or video go: dropMedia. Elsewhere: copyText / copyToast (copying),
// openSite / okAtLimit (a connection's website and its limit), emptyBox / nothingFound (nothing to show), fmtWhen
// (a date with its time), edgeNum (a crop edge), catalogNav / importNav (those menus), tabBar (tabs).
// A file sent as it is, with its name.
const upload = (path, file, name = file.name) => call("POST", path, file, { "X-Filename": encodeURIComponent(name) });
// A file input: run(files) when files are picked in it; then it's emptied, so picking the same file again works.
function onFiles(input, run) {
  if (input) input.onchange = async () => { try { await run([...input.files]); } finally { input.value = ""; } };
}
// Dragging, from a pointerdown on el: the pointer is held there; onMove(event) as it moves, onEnd() when it's let go.
function pointerDrag(el, e, onMove, onEnd) {
  el.setPointerCapture(e.pointerId);
  const up = () => { onEnd?.(); el.removeEventListener("pointermove", onMove); el.removeEventListener("pointerup", up); el.removeEventListener("pointercancel", up); };
  el.addEventListener("pointermove", onMove);
  el.addEventListener("pointerup", up);
  el.addEventListener("pointercancel", up);
}
// Stops a sound or a video and lets its file go (memory too); remove: takes it off the page as well.
function dropMedia(el, remove = false) { if (!el) return; el.pause(); el.removeAttribute("src"); el.load(); if (remove) el.remove(); }

// (an unsaved crop on a project page counts too, so a background redraw never undoes the box you just dragged; 2026-12-20:
// so do the cursor in the Script card's writing desk and a playing preview in the template editor under the video)
// (2026-12-31) data-keep-page: any part of a page, an add-on's too, puts it on itself while something plays or is dragged in it.
const typing = () => ["INPUT", "TEXTAREA", "SELECT"].includes(document.activeElement?.tagName) || $("#modal").open
  || ($("#crop-save") && !$("#crop-save").disabled) || !!$(".clip-ed.editing") || !!$("#reel-look.dirty") || !!$("#snd-ed.dirty") || !!$("#proj-defaults.dirty") || !!$("#pj-thumbs.dirty") || !!$("#video-style.dirty") || !!$(".mark-ed.dirty") || !!$(".wm-page.dirty") || !!$(".tpl-page.dirty") || !!$(".stp-inline.dirty") || !!$(".stp-inline .tp-pv.on") || !!$(".vs-inline.dirty") || !!$(".cvm-inline.dirty") || !!$(".vs-inline .vs-rec:is(.on, .starting), .fe-inline.fe-playing") || !!$(".wd-inline.dirty") || !!document.activeElement?.closest?.(".wd-inline") || !!$("#modal[open] .bk-ed") || !!$("[data-keep-page]") || !!DRAG;
// The page keeps a light outline of everything (GET /api/outline) and asks only "what changed since <rev>?".
// Heavy parts (a video's clips, script and publish details; an idea's full notes) are fetched when shown: see reelFull / ideaFull.
let REV = 0;

// ---- The "?" button: the ONE source of every "?" on the site (2026-12-24, owner: "make sure the question mark buttons are picked
// from the same source"). Never write its markup by hand: a copy looked the same but didn't open (Site Settings' Text boxes).
//   help("clips-editor.timeline")       the "?" of a help text (ui/help-texts.js; static/help-texts/ and the add-ons' own)
//   help(id, { vals: { site } })        the same, with its named blanks filled ({site}); values are always escaped
//   help("words")                       the old way, plain words written in the page: still works (add-ons outside this repository)
//   help(id, { inside: true })          where a button can't go: inside a label, a summary or another button
//   { label: "What is …?", cls: "…" }   what a screen reader says; more classes
//   { link: ["/guides/…", "Read how"] } a link under the words (the entry's own link is used when there is none)
// link: [address, words] opens a new tab; ["go:name", words] does HELP_GO.name() on this page instead (2026-12-31)
// Hovering shows the words, a click keeps them open, Esc or a click elsewhere closes them (focus goes back to the "?").
// ⌘⇧K hides every "?". layout_guard checks no other file writes one, and that pages give ids, not words.
const HELP_GO = {};
function help(text, { inside = false, label = "", cls = "", link, vals } = {}) {
  const e = helpEntry(text), id = isHelpId(text) ? text : "";
  if (id && !e) console.warn(`Help text "${id}" is in no help-texts file`);
  const words = id ? (e ? helpPlain(e, vals) : HELP_MISSING) : String(text ?? "");
  const lk = link || (e?.link?.href ? [e.link.href, e.link.label || "Read the guide"] : null);
  const name = label || (e?.title ? `About ${helpPlainLine(e.title, vals)}` : "How this works");
  const at = `class="help-i${cls ? " " + cls : ""}" data-help="${esc(words)}"${id ? ` data-help-id="${esc(id)}"` : ""}${id && vals ? ` data-help-vals="${esc(JSON.stringify(vals))}"` : ""} aria-label="${esc(name)}" aria-haspopup="dialog" aria-expanded="false"${lk ? ` data-go="${esc(lk[0])}" data-go-label="${esc(lk[1])}"` : ""}`;
  return inside ? `<span role="button" tabindex="0" ${at}>?</span>` : `<button type="button" ${at}>?</button>`;
}
const helpMore = (text, o = {}) => help(text, { label: "Adding more", cls: "help-plus", ...o }).replace(">?<", ">+<");
const HELP_POP = document.createElement("div");
HELP_POP.id = "help-pop"; HELP_POP.hidden = true;
HELP_POP.setAttribute("role", "dialog"); HELP_POP.tabIndex = -1;
document.body.append(HELP_POP);
let HELP_FROM = null;   // the "?" the box is open for: focus goes back to it when the box closes
const helpKey = (b) => (b.dataset.helpId ? b.dataset.helpId + "|" + (b.dataset.helpVals || "") : b.dataset.help);
function closeHelp() {
  if (HELP_POP.hidden) return;
  const back = HELP_POP.contains(document.activeElement) || document.activeElement === HELP_POP;
  HELP_POP.hidden = true;
  if (HELP_FROM) { HELP_FROM.setAttribute("aria-expanded", "false"); if (back && HELP_FROM.isConnected) HELP_FROM.focus({ preventScroll: true }); }
}
const helpLink = (label, href, more) => { const a = document.createElement("a"); a.className = "help-go" + (more ? " help-go-more" : ""); a.textContent = label; if (href) a.href = href; a.addEventListener("click", () => closeHelp()); return a; };
// (2026-12-19, owner) hovering a "?" shows what it says too: after a moment the same pop-up opens, and it folds when the pointer
// leaves the "?" and the box. A click keeps it open until you click elsewhere; so does opening its More (2026-12-31).
function openHelp(b, hover) {
  if (HELP_FROM && HELP_FROM !== b) HELP_FROM.setAttribute("aria-expanded", "false");
  HELP_FROM = b;
  HELP_POP.dataset.hover = hover ? "1" : ""; HELP_POP.dataset.page = helpPage(); HELP_POP.dataset.for = helpKey(b);
  const e = helpEntry(b.dataset.helpId);
  let vals; try { vals = b.dataset.helpVals ? JSON.parse(b.dataset.helpVals) : undefined; } catch { vals = undefined; }
  HELP_POP.classList.toggle("help-shaped", !!e);
  if (e) {
    HELP_POP.innerHTML = helpShapeHtml(e, vals, { idp: "help-pop" });
    HELP_POP.removeAttribute("aria-label");
    HELP_POP.setAttribute("aria-labelledby", "help-pop-t"); HELP_POP.setAttribute("aria-describedby", "help-pop-d");
    $(".help-more", HELP_POP)?.addEventListener("toggle", () => { HELP_POP.dataset.hover = ""; place(b); });   // opened More: it stays
  } else {
    HELP_POP.textContent = b.dataset.help;
    HELP_POP.removeAttribute("aria-labelledby"); HELP_POP.removeAttribute("aria-describedby");
    HELP_POP.setAttribute("aria-label", b.getAttribute("aria-label") || "How this works");
  }
  const link = b.dataset.catalog !== undefined ? catalogLinkOf(b) : b.dataset.go ? [b.dataset.go, b.dataset.goLabel] : null;   // (a "from the Catalog" button: ui/catalog-button.js)
  if (link) {
    const a = helpLink(link[1] + " →", link[0]); a.target = "_blank";   // (a new tab: what is being made stays open)
    const here = HELP_GO[link[0].replace(/^go:/, "")]; if (here) { a.href = "#"; a.removeAttribute("target"); a.onclick = (ev) => { ev.preventDefault(); closeHelp(); here(); }; }
    HELP_POP.append(a);
  }
  const g = b.closest(".tb-title") ? guideFor() : "";
  if (g) HELP_POP.append(helpLink("Go to instructions →", "/" + g));
  if (b.closest(".tb-title")) pageLinks().forEach((l, i) => {
    const a = helpLink(l.label, l.href, g || i); if (!l.href) { a.href = "#"; a.onclick = (ev) => { ev.preventDefault(); l.run(); }; }
    HELP_POP.append(a);
  });
  HELP_POP.hidden = false; HELP_POP.dataset.at = Date.now(); onTop(HELP_POP, { pressed: true }); hideTip();
  b.setAttribute("aria-expanded", "true");
  place(b);
  if (!hover) HELP_POP.focus({ preventScroll: true });   // (by click or keyboard: a screen reader reads it, Tab reaches More and the links)
}
// (2026-12-31) the box always stays on screen: as wide as fits, below the "?" or above it, else as high as the window
// allows; a long text scrolls inside it (max-height in the style sheet).
function place(b) {
  const rr = b.getBoundingClientRect(), w = Math.min(340, innerWidth - 20);
  HELP_POP.style.width = w + "px";
  HELP_POP.style.left = Math.max(10, Math.min(innerWidth - w - 10, rr.left - w / 2)) + "px";
  const h = Math.min(HELP_POP.offsetHeight, innerHeight - 20);
  const top = rr.bottom + 8 + h <= innerHeight - 10 ? rr.bottom + 8 : rr.top - h - 8 >= 10 ? rr.top - h - 8 : Math.max(10, innerHeight - h - 10);
  HELP_POP.style.top = top + "px";
}
document.addEventListener("click", (e) => {
  const b = e.target.closest(".help-i");
  if (!b) { if (!e.target.closest("#help-pop")) closeHelp(); return; }
  e.preventDefault(); e.stopPropagation(); clearTimeout(HELP_POP.t);
  if (!HELP_POP.hidden && HELP_POP.dataset.for === helpKey(b) && HELP_FROM === b) {
    if (HELP_POP.dataset.hover) { HELP_POP.dataset.hover = ""; HELP_POP.focus({ preventScroll: true }); return; }   // opened by hovering: the click keeps it open
    closeHelp(); return;
  }
  openHelp(b, false);
}, true);
// Esc closes it and puts focus back on its "?"; Tab past its last link (or Shift+Tab before its first) does the same.
document.addEventListener("keydown", (e) => {
  if (HELP_POP.hidden) return;
  const inBox = HELP_POP.contains(document.activeElement) || document.activeElement === HELP_POP;
  if (e.key === "Escape") {
    if (!inBox && document.activeElement !== HELP_FROM && !HELP_POP.dataset.hover) return;
    e.preventDefault(); e.stopPropagation();
    const f = HELP_FROM; closeHelp(); if (f?.isConnected) f.focus({ preventScroll: true });
    return;
  }
  if (e.key !== "Tab" || !inBox) return;
  const all = [...HELP_POP.querySelectorAll("summary, a[href]")], first = all[0], last = all[all.length - 1];
  if (!all.length || (!e.shiftKey && document.activeElement === last) || (e.shiftKey && (document.activeElement === first || document.activeElement === HELP_POP))) { e.preventDefault(); closeHelp(); }
}, true);
document.addEventListener("mouseover", (e) => {
  const b = e.target.closest?.(".help-i");
  if (!b || DRAG || !b.dataset.help || prefs.hoverTipsOff) return;   // Hover labels off (Site Settings or ⌘⇧L): "?" opens on click only
  if (!HELP_POP.hidden && HELP_POP.dataset.for === helpKey(b)) { clearTimeout(HELP_POP.t); return; }
  if (!HELP_POP.hidden && !HELP_POP.dataset.hover) return;   // another "?" was clicked open: leave it
  clearTimeout(HELP_POP.t);
  HELP_POP.t = setTimeout(() => { if (b.isConnected && b.matches(":hover")) openHelp(b, true); }, 300);
});
// The pointer leaving the "?" or the box folds a box opened by hovering, unless it went onto the other one.
document.addEventListener("mouseout", (e) => {
  const b = e.target.closest?.(".help-i, #help-pop");
  if (!b || (e.relatedTarget && (b.contains(e.relatedTarget) || e.relatedTarget.closest?.("#help-pop, .help-i")))) return;
  clearTimeout(HELP_POP.t);
  if (HELP_POP.dataset.hover) HELP_POP.t = setTimeout(() => { if (HELP_POP.dataset.hover && !HELP_POP.matches(":hover") && !document.querySelector(".help-i:hover")) closeHelp(); }, 250);
});
// (2026-12-20) the pop-up doesn't outlive its "?": a redraw that took the hovered "?" away sends no mouseout, so its text stayed
// up (even on the next page); a new page folds any pop-up, and a hovered one folds once nothing holds the pointer
const helpPage = () => view.page + "/" + (view.reelId || "");
AFTER_RENDER.add(() => {
  if (HELP_POP.hidden) return;
  if (HELP_POP.dataset.page !== helpPage()) { closeHelp(); return; }
  if (HELP_POP.dataset.hover && !document.querySelector(".help-i:hover") && !HELP_POP.matches(":hover")) closeHelp();
});
// (2026-12-18) only the page itself scrolling folds the pop-up: a scroll somewhere inside it (a list loading pictures, a box scrolling itself)
// folded it the moment it opened, so the "?" seemed dead on busy pages
addEventListener("scroll", (e) => { const t = e.target; if (Date.now() - (Number(HELP_POP.dataset.at) || 0) < 600) return; if (t === document || t === document.documentElement || t === document.body || (t.id === "main") || t.matches?.("main, .content, #content")) closeHelp(); }, true);

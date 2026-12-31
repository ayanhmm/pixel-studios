// ---- The "?" button: the ONE source of every "?" on the site (2026-12-24, owner: "make sure the question mark buttons are picked
// from the same source"). Never write its markup by hand: a copy looked the same but didn't open (Site Settings' Text boxes).
//   help("words")                       a button beside a heading or a box
//   help("words", { inside: true })     where a button can't go: inside a label, a summary or another button
//   { label: "What is …?", cls: "…" }   what a screen reader says; more classes
//   { link: ["/guides/…", "Read how"] } a link under the words, to the page that explains it in full (2026-12-26)
// Hovering shows the words, a click keeps them open. ⌘⇧K hides every "?". layout_guard checks no other file writes one.
// link: [address, words] opens a new tab; ["go:name", words] does HELP_GO.name() on this page instead (2026-12-31)
const HELP_GO = {};
function help(text, { inside = false, label = "How this works", cls = "", link } = {}) {
  const at = `class="help-i${cls ? " " + cls : ""}" data-help="${esc(text)}" aria-label="${esc(label)}"${link ? ` data-go="${esc(link[0])}" data-go-label="${esc(link[1])}"` : ""}`;
  return inside ? `<span role="button" tabindex="0" ${at}>?</span>` : `<button type="button" ${at}>?</button>`;
}
const helpMore = (text) => help(text, { label: "Adding more", cls: "help-plus" }).replace(">?<", ">+<");
const HELP_POP = document.createElement("div");
HELP_POP.id = "help-pop"; HELP_POP.hidden = true;
document.body.append(HELP_POP);
// (2026-12-19, owner) hovering a "?" shows what it says too: after a moment the same pop-up opens, and it folds when the pointer
// leaves the "?" (unless it moved onto one of the pop-up's links). A click keeps it open until you click elsewhere.
function openHelp(b, hover) {
  HELP_POP.dataset.hover = hover ? "1" : ""; HELP_POP.dataset.page = helpPage();
  HELP_POP.textContent = b.dataset.help; HELP_POP.dataset.for = b.dataset.help;
  const link = b.dataset.catalog !== undefined ? catalogLinkOf(b) : b.dataset.go ? [b.dataset.go, b.dataset.goLabel] : null;   // (a "from the Catalog" button: ui/catalog-button.js)
  if (link) { const a = document.createElement("a"); a.className = "help-go"; a.href = link[0]; a.target = "_blank"; a.textContent = link[1] + " →"; a.onclick = () => { HELP_POP.hidden = true; };
    const here = HELP_GO[link[0].replace(/^go:/, "")]; if (here) { a.href = "#"; a.removeAttribute("target"); a.onclick = (e) => { e.preventDefault(); HELP_POP.hidden = true; here(); }; }
    HELP_POP.append(a); }   // (a new tab: what is being made stays open)
  const g = b.closest(".tb-title") ? guideFor() : "";
  if (g) { const a = document.createElement("a"); a.className = "help-go"; a.href = "/" + g; a.textContent = "Go to instructions →"; a.onclick = () => { HELP_POP.hidden = true; }; HELP_POP.append(a); }
  if (b.closest(".tb-title")) pageLinks().forEach((l, i) => {
    const a = document.createElement("a"); a.className = "help-go" + (g || i ? " help-go-more" : ""); a.textContent = l.label;
    if (l.href) a.href = l.href; else { a.href = "#"; a.onclick = (ev) => { ev.preventDefault(); l.run(); }; }
    a.addEventListener("click", () => { HELP_POP.hidden = true; }); HELP_POP.append(a);
  });
  HELP_POP.hidden = false; HELP_POP.dataset.at = Date.now(); onTop(HELP_POP, { pressed: true }); hideTip();
  const rr = b.getBoundingClientRect(), w = Math.min(340, innerWidth - 20);
  HELP_POP.style.width = w + "px";
  HELP_POP.style.left = Math.max(10, Math.min(innerWidth - w - 10, rr.left - w / 2)) + "px";
  const below = rr.bottom + 8 + HELP_POP.offsetHeight < innerHeight;
  HELP_POP.style.top = (below ? rr.bottom + 8 : rr.top - HELP_POP.offsetHeight - 8) + "px";
}
document.addEventListener("click", (e) => {
  const b = e.target.closest(".help-i");
  if (!b) { if (!e.target.closest("#help-pop")) HELP_POP.hidden = true; return; }
  e.preventDefault(); e.stopPropagation(); clearTimeout(HELP_POP.t);
  if (!HELP_POP.hidden && HELP_POP.dataset.for === b.dataset.help) {
    if (HELP_POP.dataset.hover) { HELP_POP.dataset.hover = ""; return; }   // opened by hovering: the click keeps it open
    HELP_POP.hidden = true; return;
  }
  openHelp(b, false);
}, true);
document.addEventListener("mouseover", (e) => {
  const b = e.target.closest?.(".help-i");
  if (!b || DRAG || !b.dataset.help || prefs.hoverTipsOff) return;   // Hover labels off (Site Settings or ⌘⇧L): "?" opens on click only
  if (!HELP_POP.hidden && HELP_POP.dataset.for === b.dataset.help) { clearTimeout(HELP_POP.t); return; }
  if (!HELP_POP.hidden && !HELP_POP.dataset.hover) return;   // another "?" was clicked open: leave it
  clearTimeout(HELP_POP.t);
  HELP_POP.t = setTimeout(() => { if (b.isConnected && b.matches(":hover")) openHelp(b, true); }, 300);
});
document.addEventListener("mouseout", (e) => {
  const b = e.target.closest?.(".help-i, #help-pop");
  if (!b || (e.relatedTarget && (b.contains(e.relatedTarget) || e.relatedTarget.closest?.("#help-pop, .help-i")))) return;
  clearTimeout(HELP_POP.t);
  if (HELP_POP.dataset.hover) HELP_POP.t = setTimeout(() => { if (HELP_POP.dataset.hover && !HELP_POP.matches(":hover")) HELP_POP.hidden = true; }, 250);
});
// (2026-12-20) the pop-up doesn't outlive its "?": a redraw that took the hovered "?" away sends no mouseout, so its text stayed
// up (even on the next page); a new page folds any pop-up, and a hovered one folds once nothing holds the pointer
const helpPage = () => view.page + "/" + (view.reelId || "");
AFTER_RENDER.add(() => {
  if (HELP_POP.hidden) return;
  if (HELP_POP.dataset.page !== helpPage()) { HELP_POP.hidden = true; return; }
  if (HELP_POP.dataset.hover && !document.querySelector(".help-i:hover") && !HELP_POP.matches(":hover")) HELP_POP.hidden = true;
});
// (2026-12-18) only the page itself scrolling folds the pop-up: a scroll somewhere inside it (a list loading pictures, a box scrolling itself)
// folded it the moment it opened, so the "?" seemed dead on busy pages
addEventListener("scroll", (e) => { const t = e.target; if (Date.now() - (Number(HELP_POP.dataset.at) || 0) < 600) return; if (t === document || t === document.documentElement || t === document.body || (t.id === "main") || t.matches?.("main, .content, #content")) HELP_POP.hidden = true; }, true);

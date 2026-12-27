// ---- reading the page without sight or a mouse (2026-12-17, from the UI review against Vercel's web interface rules)
// Three small things, all of them on every page and every add-on's pop-ups without each one doing it:
//   1. the skip link ("Skip to the page"): Tab's first stop, so the top bar and the whole left menu don't come first;
//   2. every open <dialog> is named by its first heading (aria-labelledby), whoever made it;
//   3. the tab's title says the page ("Images · Pixel Studios"), so each page announces itself.

// 1. the skip link goes to the page and puts the focus there (a plain #main link would change the address the router reads)
document.querySelector(".skip-link")?.addEventListener("click", (e) => {
  e.preventDefault();
  const main = document.getElementById("main");
  if (main) main.focus();
});

// 2. dialogs named by their headings. A dialog's content is replaced while it stays open (the shared modal), so the name is
// looked for again whenever something inside an open dialog changes.
let namePending = false;
function nameDialogs() {
  namePending = false;
  for (const d of document.querySelectorAll("dialog[open]")) {
    if (d.getAttribute("aria-label")) continue;
    const h = d.querySelector("h1, h2, h3");
    if (!h) { d.removeAttribute("aria-labelledby"); continue; }
    if (!h.id) h.id = "dlg-title-" + Math.random().toString(36).slice(2, 8);
    if (d.getAttribute("aria-labelledby") !== h.id) d.setAttribute("aria-labelledby", h.id);
  }
}
function nameSoon() { if (!namePending) { namePending = true; requestAnimationFrame(nameDialogs); } }
new MutationObserver((muts) => {
  for (const m of muts) {
    if (m.type === "attributes" || (m.target instanceof Element && m.target.closest("dialog[open]"))) { nameSoon(); return; }
  }
}).observe(document.body, { subtree: true, attributes: true, attributeFilter: ["open"], childList: true });

// 3. the tab's title follows the page: the first heading in the page, then the studio's name
const SITE_TITLE = document.title;
let titlePending = null;
function titleFromPage() {
  const main = document.getElementById("main");
  const h = main && main.querySelector("h2, h1");
  const own = ["workshop", "templates"].includes(view.page) && document.querySelector("#main .wk-head") ? document.querySelector("#topbar .tb-title")?.childNodes : null;   // Browse all and All tools: their name in the top bar, not their first heading
  let t = own ? [...own].filter((n) => n.nodeType === 3).map((n) => n.textContent).join(" ").trim() : h ? h.textContent.replace(/\s+/g, " ").replace(/\?$/, "").trim() : "";
  if (!t || t.length > 40) t = document.querySelector("#sidebar [aria-current='page']")?.textContent.replace(/\s+/g, " ").trim() || "";   // a long headline (the Home page's): the left menu's name for the page
  document.title = t ? t + " · " + SITE_TITLE : SITE_TITLE;
}
const mainEl = document.getElementById("main");
if (mainEl) {
  new MutationObserver(() => { clearTimeout(titlePending); titlePending = setTimeout(titleFromPage, 150); }).observe(mainEl, { childList: true });
  titleFromPage();
}

// 4. (2026-12-17 design review) Emoji that open a heading, button or label are decoration: a screen reader would say
// "bar chart Chart". Each leading emoji is wrapped once in an aria-hidden span (the visible text is unchanged).
const LEAD_EMOJI = /^(\s*)((?:\p{Extended_Pictographic}️?(?:‍\p{Extended_Pictographic}️?)*)+)(\s*\S)/u;
let emojiPending = false;
function hideEmoji() {
  emojiPending = false;
  const root = document.getElementById("main"); if (!root) return;
  const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT);
  const found = [];
  for (let n = walker.nextNode(); n; n = walker.nextNode()) {
    const p = n.parentElement;
    if (!p || p.closest("[aria-hidden='true'], textarea, script, style") || !/^(H[1-6]|BUTTON|LABEL|SUMMARY|SPAN|DIV|A)$/.test(p.tagName)) continue;
    if (n === p.firstChild && LEAD_EMOJI.test(n.nodeValue)) found.push(n);
  }
  for (const n of found) {
    const m = n.nodeValue.match(LEAD_EMOJI), span = document.createElement("span");
    span.setAttribute("aria-hidden", "true"); span.textContent = m[2];
    n.nodeValue = m[1] + n.nodeValue.slice(m[1].length + m[2].length);
    n.parentNode.insertBefore(span, n);
  }
}
if (mainEl) new MutationObserver(() => { if (!emojiPending) { emojiPending = true; setTimeout(hideEmoji, 200); } }).observe(mainEl, { childList: true, subtree: true });

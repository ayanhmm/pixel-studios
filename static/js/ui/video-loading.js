// ------------------------------------------------------------ The picture behind a video that isn't loaded yet
// Six versions (static/styles/, data-art 0–5). Each video gets one from a hash of what it shows, so cards next to each other
// differ and a card keeps its look when the page is drawn again.
const ART_SEL = ".video-slot, .tp-pv, .vcard-pic, .rb-thumb, video[preload=none]";
function artFor(el) {
  const key = el.dataset.video || el.dataset.src || el.getAttribute("src") || el.querySelector("video")?.dataset.src
    || el.closest("[data-tpl], [data-id], [data-rid], [data-cid], .card, .tp-card, .vcard")?.textContent.slice(0, 60) || "";
  let h = 7;
  for (const ch of key) h = (h * 31 + ch.charCodeAt(0)) >>> 0;
  el.dataset.art = String(h % 6);
}
// (2026-12-02 #25) for the keyboard and screen readers: a button that shows only a sign (↶, ⇆, a picture) is named by its
// tooltip; a label is tied to the control after it, so a screen reader says what a slider or menu is.
let A11Y_N = 0;
const A11Y_CTL = "input:not([type=hidden]):not([hidden]), select:not([hidden]), textarea:not([hidden])";
function a11y(n) {
  const btns = n.matches("button") ? [n] : [...n.querySelectorAll("button")];
  for (const b of btns) {
    if (b.hasAttribute("aria-label") || b.hasAttribute("aria-labelledby")) continue;
    const tip = b.dataset.tip || b.getAttribute("title");
    if (tip && !/[\p{L}\p{N}]/u.test(b.textContent)) b.setAttribute("aria-label", tip);
  }
  const labels = n.matches("label") ? [n] : [...n.querySelectorAll("label")];
  for (const l of labels) {
    if (l.htmlFor || l.querySelector("input, select, textarea")) continue;
    const nx = l.nextElementSibling;
    const c = nx && (nx.matches(A11Y_CTL) ? nx : nx.matches("span, div") ? nx.querySelector(A11Y_CTL) : null);
    if (!c || c.labels?.length) continue;
    if (!c.id) c.id = "a11y-" + (++A11Y_N);
    l.htmlFor = c.id;
  }
}
new MutationObserver((list) => {
  for (const m of list) for (const n of m.addedNodes) {
    if (n.nodeType !== 1) continue;
    if (n.matches(ART_SEL) && !n.dataset.art) artFor(n);
    n.querySelectorAll?.(ART_SEL).forEach((x) => { if (!x.dataset.art) artFor(x); });
    a11y(n);
  }
}).observe(document.documentElement, { childList: true, subtree: true });
// Enter or Space on something that acts as a button or link (a menu entry, a card) presses it, unless it handles keys itself
document.addEventListener("keydown", (e) => {
  if (e.defaultPrevented || (e.key !== "Enter" && e.key !== " ")) return;
  const t = e.target;
  if (!(t instanceof Element) || !t.matches('[role="button"][tabindex], [role="link"][tabindex]') || t.matches("button, a, input, select, textarea")) return;
  e.preventDefault();
  t.click();
});

// ------------------------------------------------------------ Videos load only when you ask
// Every video shows a "▶ Load" button first; nothing is downloaded until it's pressed (like pictures in Scriptorium).
// The last KEEP_VIDEOS you loaded stay loaded while you move around; older ones go back to the button.
const KEEP_VIDEOS = 6, LOADED_VIDEOS = [];
function videoBox(src, style, small = false) {
  if (LOADED_VIDEOS.includes(src)) return `<video src="${esc(src)}" controls playsinline preload="metadata" style="${style}"></video>`;
  return `<div class="video-slot ${small ? "small" : ""}" style="${style}" data-video="${esc(src)}" data-vstyle="${esc(style)}">
    <button type="button" class="ghost small" title="Load and show this video">▶ ${small ? "Load" : "Load video"}</button></div>`;
}
document.addEventListener("click", (e) => {
  const slot = e.target.closest("[data-video]");
  if (!slot) return;
  e.stopPropagation();
  const src = slot.dataset.video;
  const at = LOADED_VIDEOS.indexOf(src);
  if (at >= 0) LOADED_VIDEOS.splice(at, 1);
  LOADED_VIDEOS.push(src);
  if (LOADED_VIDEOS.length > KEEP_VIDEOS) LOADED_VIDEOS.shift();
  const v = document.createElement("video");
  Object.assign(v, { src, controls: true, playsInline: true, preload: "metadata" });
  v.setAttribute("style", slot.dataset.vstyle || "");
  v.className = slot.classList.contains("small") ? "small" : "";
  slot.replaceWith(v);
}, true);

function thumb(r, w = 90) {
  return r.final_file ? videoBox(`/${r.final_file}#t=0.5`, `width:${w}px;aspect-ratio:${r.final_format === "landscape" ? "16/9" : "9/16"}`, true)
    : `<div class="placeholder" style="width:${w}px">${r.phase === "script" ? "Script" : "Not built"}</div>`;
}

// ------------------------------------------------------------ Accounts and what was posted on them (shown with or without publishing)
const accountsOf = (pl) => (S.accounts || {})[pl] || [];
const accountOf = (pl, id) => accountsOf(pl).find((a) => a.id === id);
const recsOf = (r, pl) => Object.entries((r.publish || {})[pl] || {});   // [[account id, record]]
const accLabel = (pl, id) => accountOf(pl, id)?.label || "removed account";

// ---- Developer tools → Alt+Shift+click names what you click (2026-12-24, owner). Core, not an add-on: it only reads the page.
// devNameOf(el) gives a name a person can read and an agent can act on, built from the outside in:
//   page > section > … > element         e.g.  Auto-pilot > Pop-up "Site Settings" > Feature flags tab > "On" button
// The page is the top bar's title. Sections are, from the outside in: the left menu or the top level menu, an open pop-up (its
// title), the picked tab of a tab row beside the element, a fold's heading, a card's heading ("Card …"), a fieldset's legend, a
// region with an aria-label, and any container with a data-name. The element is its data-name, else its label, hover text,
// button text, field label or placeholder, with the kind of thing it is ("button", "field", "tab"…). The words follow
// docs/creation-context/owner-vocabulary.md (left menu, top level menu, pop-up, tab). Two elements with the same name get
// "(2 of 3)". An explicit data-name="…" on an element, or on a container, always beats the guess: add one where a name comes out weak.
// devSelectorOf(el) gives a CSS selector that finds the element (and its words can be searched for in the code).
const DEVN = { pop: null, at: null, closer: null };
const devClean = (t, max = 48) => {
  let s = String(t ?? "").replace(/\s+/g, " ").replace(/^[^\p{L}\p{N}"'(]+/u, "").trim();   // a leading icon or symbol goes (🚩 Feature flags → Feature flags)
  if (s.length > max) s = s.slice(0, max - 1).trimEnd() + "…";
  return s;
};
const devQuoted = (t) => (t ? `"${t.replace(/"/g, "'")}"` : "");
// what kind of thing an element is, in the owner's words
function devKindOf(el) {
  const role = el.getAttribute("role"), tag = el.tagName;
  if (role === "tab" || el.classList.contains("re-tab")) return "tab";
  if (role === "menuitem" || role === "menuitemradio" || role === "menuitemcheckbox") return "menu item";
  if (role === "checkbox" || role === "switch") return "switch";
  if (tag === "INPUT") return ({ checkbox: "checkbox", radio: "choice", range: "slider", color: "colour picker", file: "file picker", search: "search box", button: "button", submit: "button", reset: "button" })[el.type] || "field";
  if (tag === "BUTTON" || role === "button" || tag === "SUMMARY") return "button";
  if (tag === "A") return "link";
  if (tag === "SELECT") return "drop-down";
  if (tag === "TEXTAREA") return "text box";
  if (tag === "IMG" || tag === "svg" || tag === "PICTURE") return "picture";
  if (tag === "VIDEO") return "video";
  if (tag === "AUDIO") return "audio player";
  if (tag === "CANVAS") return "drawing area";
  if (tag === "LABEL") return "label";
  if (/^H[1-6]$/.test(tag)) return "heading";
  if (tag === "TH") return "column heading";
  if (tag === "TD") return "table cell";
  if (tag === "LI") return "list item";
  return "";
}
// an element's own words: its explicit name, else what a person reads on it or hovers over it
function devLabelOf(el) {
  const own = (x) => devClean(x?.getAttribute?.("aria-label") || "");
  if (el.dataset?.name) return { text: devClean(el.dataset.name, 80), explicit: true };
  let t = own(el);
  if (!t && el.getAttribute("aria-labelledby")) t = devClean(el.getAttribute("aria-labelledby").split(/\s+/).map((id) => document.getElementById(id)?.textContent || "").join(" "));
  const field = ["INPUT", "SELECT", "TEXTAREA"].includes(el.tagName);   // a button inside a label is named by its own words, not the label's
  const lab = field && (el.labels?.[0] || el.closest?.("label"));
  if (!t && lab) { const l = lab.cloneNode(true); l.querySelectorAll("input, select, textarea, button, .seg, .muted").forEach((x) => x.remove()); t = devClean(l.textContent) || devClean(lab.textContent); }
  if (!t && el.tagName === "SUMMARY") t = devClean(el.textContent);
  if (!t && ["BUTTON", "A", "LABEL", "TH", "TD", "LI", "OPTION"].includes(el.tagName) || !t && /^H[1-6]$/.test(el.tagName) || !t && ["tab", "button", "menuitem", "menuitemradio"].includes(el.getAttribute("role"))) t = devClean(el.textContent);
  if (!t) t = devClean(el.getAttribute?.("placeholder") || el.dataset?.tip || el.getAttribute?.("title") || el.getAttribute?.("alt") || "");
  if (!t && el.tagName === "INPUT" && ["button", "submit"].includes(el.type)) t = devClean(el.value);
  if (!t && !devKindOf(el)) t = devClean(el.textContent, 40);   // a plain box: the start of its text
  return { text: t, explicit: false };
}
// the element itself: the nearest thing one clicks, else the nearest thing that has a name or a kind
const DEV_ACTIVE = "[data-name], button, a[href], input, select, textarea, summary, label, [role=button], [role=tab], [role=menuitem], [role=menuitemradio], [role=checkbox], [role=switch]";
const DEV_SHOWN = "img, svg, picture, video, audio, canvas, h1, h2, h3, h4, h5, h6, th, td, li, [aria-label], [data-tip], [title]";
function devTargetOf(node) {
  const el = node?.nodeType === 1 ? node : node?.parentElement;
  if (!el) return null;
  const a = el.closest(DEV_ACTIVE);
  if (a && a.dataset.name === undefined && a.tagName === "LABEL") { const c = a.querySelector("input, select, textarea"); if (c && (c.contains(el) || el === a)) return c; }
  return a || el.closest(DEV_SHOWN) || el;
}
function devElementPart(el) {
  const { text, explicit } = devLabelOf(el);
  if (explicit) return text;
  const kind = devKindOf(el);
  return text ? (kind ? `${devQuoted(text)} ${kind}` : devQuoted(text)) : kind ? `unnamed ${kind}` : `unnamed ${el.tagName.toLowerCase()} box`;
}
// the picked tab of a tab row (or a menu of .on buttons) that sits beside the element inside this container, not around it
function devPickedTabIn(box, el) {
  for (const nav of box.querySelectorAll(":scope [role=tablist], :scope nav")) {
    if (nav.contains(el)) continue;
    let up = nav.parentElement; while (up && !up.contains(el)) up = up.parentElement;
    if (up !== box) continue;   // a tab row further in belongs to another part
    const on = nav.querySelector("[aria-selected=true], [aria-current=page], .on");
    if (on) { const t = devLabelOf(on); if (t.text) return t.explicit ? t.text : `${t.text} tab`; }
  }
  return "";
}
const devHeadOf = (box) => devClean((box.querySelector(":scope > h1, :scope > h2, :scope > h3, :scope > h4, :scope > header, :scope > .card-head, :scope > b, :scope > strong, :scope > summary, :scope > figcaption")
  || box.querySelector("h2, h3, h4, b, strong, figcaption"))?.textContent || "");
// the sections around an element, outermost first
function devSectionsOf(el) {
  const out = [];
  for (let box = el.parentElement; box && box !== document.body && box !== document.documentElement; box = box.parentElement) {
    const tab = devPickedTabIn(box, el); if (tab) out.push(tab);
    let s = "";
    if (box.dataset.name !== undefined && box.dataset.name !== "") s = devClean(box.dataset.name, 80);
    else if (box.id === "sidebar") s = "Left menu";
    else if (box.id === "topbar") s = "Top level menu";
    else if (box.tagName === "DIALOG") { const h = box.querySelector("h1, h2, h3"); s = h ? `Pop-up ${devQuoted(devClean(h.textContent))}` : "Pop-up"; }
    else if (box.tagName === "DETAILS") { const sm = box.querySelector(":scope > summary"); const t = sm && (devClean(sm.getAttribute("aria-label")) || devClean(sm.textContent)); if (t && !sm.contains(el)) s = `${devQuoted(t)} ${sm.getAttribute("aria-label") && !sm.textContent.trim() ? "menu" : "section"}`; }
    else if (box.tagName === "FIELDSET") { const lg = box.querySelector(":scope > legend"); if (lg) s = `${devQuoted(devClean(lg.textContent))} group`; }
    else if (box.matches(".card, figure, article, [data-card]") && box.parentElement && box.parentElement.children.length > 1) { const h = devHeadOf(box); if (h) s = `Card ${devQuoted(h)}`; }
    else if (box.getAttribute("role") === "region" || box.tagName === "SECTION" || box.getAttribute("role") === "menu" || box.getAttribute("role") === "group") { const t = devClean(box.getAttribute("aria-label")); if (t) s = t; }
    if (s && s !== out.at(-1)) out.push(s);
  }
  return out.reverse();
}
const devPageName = () => devClean($("#topbar .tb-title")?.textContent || "", 60) || devClean(document.title, 60) || "Pixel Studios";
// the whole name: page > sections > element, with "(2 of 3)" when other elements on screen have the same name
function devNameOf(node, { count = true } = {}) {
  const el = devTargetOf(node); if (!el) return "";
  const parts = [devPageName(), ...devSectionsOf(el).slice(-4), devElementPart(el)];
  const name = parts.filter((p, i) => p && p !== parts[i - 1]).join(" > ");
  if (!count) return name;
  const same = [...document.getElementsByTagName(el.tagName)].slice(0, 3000).filter((x) => x === el || (devElementPart(x) === devElementPart(el) && devNameOf(x, { count: false }) === name));
  return same.length > 1 ? `${name} (${same.indexOf(el) + 1} of ${same.length})` : name;
}
// a CSS selector that finds this one element: its id when it has one, else a short path of tags, classes and data attributes
const DEV_SKIP_ATTR = /^data-(tip|label|onoff-done|ready|sig|help)$/;
function devSelectorOf(node) {
  const el = devTargetOf(node); if (!el) return "";
  const one = (sel) => { try { return document.querySelectorAll(sel).length === 1; } catch { return false; } };
  const partOf = (x) => {
    if (x.id && one("#" + CSS.escape(x.id))) return "#" + CSS.escape(x.id);
    let p = x.tagName.toLowerCase();
    const attr = [...x.attributes].find((a) => a.name.startsWith("data-") && !DEV_SKIP_ATTR.test(a.name) && a.value.length <= 40);
    if (attr) p += `[${attr.name}${attr.value ? `="${CSS.escape(attr.value).replace(/\\ /g, " ")}"` : ""}]`;
    else p += [...x.classList].filter((c) => !/^(on|show|dirty|open|ss-onoff|tb-moved)$/.test(c)).slice(0, 2).map((c) => "." + CSS.escape(c)).join("");
    const sibs = x.parentElement ? [...x.parentElement.children].filter((y) => y.tagName === x.tagName) : [];
    if (sibs.length > 1 && !attr) p += `:nth-of-type(${sibs.indexOf(x) + 1})`;
    return p;
  };
  const parts = [];
  for (let x = el; x && x.nodeType === 1 && x !== document.documentElement; x = x.parentElement) {
    parts.unshift(partOf(x));
    const sel = parts.join(" > ");
    if (parts[0].startsWith("#") || (parts.length >= 2 && one(sel)) || parts.length >= 7) return sel;
  }
  return parts.join(" > ");
}
const devAddress = () => location.pathname + location.search;
// the sentence Copy as a prompt puts on the clipboard: where, what, how to find it, then room for what to change
function devPromptOf(node) {
  const el = devTargetOf(node), name = devNameOf(el), parts = name.split(" > "), what = parts.pop();
  return `On ${parts.join(" > ") || devPageName()}, the ${what} (selector ${devSelectorOf(el)}, address ${devAddress()}): <write what to change here>`;
}

// ---- the label at the click
function devNameClose() {
  if (!DEVN.pop) return;
  try { DEVN.pop.hidePopover(); } catch { /* not a popover */ }
  DEVN.pop.remove(); DEVN.pop = null; DEVN.at = null;
  if (DEVN.closer) { document.removeEventListener("pointerdown", DEVN.closer, true); document.removeEventListener("keydown", DEVN.closer, true); DEVN.closer = null; }
}
PAGE_LEFT.add(devNameClose);
function devNameShow(node, x, y) {
  devNameClose();
  const el = devTargetOf(node); if (!el) return;
  const name = devNameOf(el), sel = devSelectorOf(el);
  DEVN.at = el;
  const pop = document.createElement("div");
  pop.id = "dev-name-pop"; pop.className = "dev-pop"; pop.setAttribute("role", "dialog"); pop.setAttribute("aria-label", "The name of what you clicked");
  pop.innerHTML = `<div class="dev-pop-head"><b>Name</b><button type="button" class="ghost small dev-x" aria-label="Close" data-tip="Close (Esc)">×</button></div>
    <div class="dev-name" data-dev-name>${esc(name)}</div>
    <div class="dev-meta"><span class="muted">Selector</span> <code data-dev-sel>${esc(sel)}</code></div>
    <div class="dev-meta"><span class="muted">Address</span> <code>${esc(devAddress())}</code></div>
    <div class="row dev-pop-btns"><button type="button" class="small" data-dev-copy="name" data-tip="Copy the name">⧉ Copy name</button>
      <button type="button" class="small" data-dev-copy="prompt" data-tip="Copy a ready sentence with the name, the selector and the address, for a prompt to an agent">⧉ Copy as a prompt</button>
      ${devToolOn("pageState") ? `<button type="button" class="small ghost" data-dev-copy="state" data-tip="Copy the page's state: address, tabs, pop-up, recent requests and errors">⧉ Copy page state</button>` : ""}</div>
    <div class="muted dev-note" style="font-size:var(--size-tiny)">The name is copied. Alt+Shift+click something else to name it.</div>`;
  document.body.append(pop);
  onTop(pop, { pressed: true });
  const r = pop.getBoundingClientRect(), vw = innerWidth, vh = innerHeight;
  pop.style.left = Math.max(8, Math.min(x + 12, vw - r.width - 8)) + "px";
  pop.style.top = Math.max(8, Math.min(y + 12, vh - r.height - 8)) + "px";
  DEVN.pop = pop;
  copyText(name);   // so it can go straight into a prompt
  pop.addEventListener("click", (e) => {
    if (e.target.closest(".dev-x")) { devNameClose(); return; }
    const b = e.target.closest("[data-dev-copy]"); if (!b) return;
    const k = b.dataset.devCopy;
    copyText(k === "name" ? name : k === "prompt" ? devPromptOf(el) : devPageStateText(), b);
  });
  DEVN.closer = (e) => {
    if (e.type === "keydown") { if (e.key === "Escape") { e.preventDefault(); e.stopPropagation(); devNameClose(); } return; }
    if (!pop.contains(e.target) && !(e.shiftKey && e.altKey)) devNameClose();
  };
  document.addEventListener("pointerdown", DEVN.closer, true);
  document.addEventListener("keydown", DEVN.closer, true);
}
// while naming is on, Alt+Shift+click anywhere (pop-ups too; ⌥⇧+click on a Mac) names the thing and does nothing else: the
// press, the click and what Alt+click alone could do (a link's download) are all stopped here, before the page sees them.
// Plain Shift+click is left alone, so the workflow diagram's Shift+click multi-select works as before (the owner, 2026-12-24)
function devShiftClick(e) {
  if (!e.shiftKey || !e.altKey || e.button !== 0 || e.metaKey || e.ctrlKey) return;
  if (DEVN.pop && DEVN.pop.contains(e.target)) return;
  if (e.target.closest?.("#dev-err-list, #dev-err-bubble")) return;
  e.preventDefault(); e.stopImmediatePropagation();
  if (e.type === "click") devNameShow(e.target, e.clientX, e.clientY);
}
const DEV_SHIFT_EVENTS = ["pointerdown", "mousedown", "pointerup", "mouseup", "click", "dblclick", "auxclick"];
function devNamingOn(on) {
  DEV_SHIFT_EVENTS.forEach((t) => (on ? window.addEventListener(t, devShiftClick, true) : window.removeEventListener(t, devShiftClick, true)));
  if (!on) devNameClose();
}

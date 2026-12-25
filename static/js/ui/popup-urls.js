// ---- A pop-up has its own address (2026-12-18, owner): /catalog/audios becomes /library/audios?popup=add_audio while "＋ Add audio" is open.
// The name after popup= is the button that opened it (its words, lower case, with _ between them), or the pop-up's heading when it
// was not opened by a button. Closing the pop-up takes it off again. Opening an address that has ?popup=… presses that button for you
// once the page is drawn, but only when exactly one button on the page has that name (a name shared by many, like "edit", is not guessed).
// The pop-up code itself (dialogs/modal.js) is not touched: modal() is wrapped here.
const POPUP = { trigger: null, at: 0, want: (location.search.match(/[?&]popup=([^&]*)/) || [])[1] || "" };
const popupSlug = (t) => String(t || "").toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_+|_+$/g, "").slice(0, 48);
const popupName = (el) => popupSlug(el?.getAttribute?.("aria-label") || el?.textContent || "");
const popupTriggers = () => [...document.querySelectorAll("#main button, #main a, #main summary, #main [role=button], #rail-nav button, .rail-foot button, #topbar button")].filter((e) => !e.closest("dialog"));
document.addEventListener("click", (e) => { const t = e.target.closest?.("button, a, [role=button], summary"); if (t && !t.closest("dialog")) { POPUP.trigger = t; POPUP.at = Date.now(); } }, true);
function popupSet(slug) { urlPut("popup", slug); }   // url-state.js writes the address
// (2026-12-21, owner) a pop-up opened from an item's card (an image, an audio, a video, a project…) is named by the item's id, not
// its name: ?popup=edit~img-3f9a0c1b7e2d4a56 (what was pressed, then the id). A long name made a long address, and two items with
// the same name could not be told apart. Ids look like kind-hex (6 hex digits before 2026-12-21, 8 for some cards such as guides, 16 since).
const POPUP_ID = /^[a-z][a-z0-9]{0,11}-[0-9a-f]{6,16}$/;
function popupItemOf(el) {   // the id of the item card around el, or ""
  for (let n = el, i = 0; n && n.id !== "main" && i < 8; n = n.parentElement, i++)
    for (const v of Object.values(n.dataset || {})) if (POPUP_ID.test(v)) return v;
  return "";
}
const popupAction = (el) => popupSlug(el?.textContent || "").slice(0, 20) || popupSlug(el?.dataset?.tip || "").slice(0, 20) || "open";
const popupNameOf = (el) => { const id = popupItemOf(el); return id ? popupAction(el) + "~" + id : popupName(el); };
if (typeof modal === "function") {
  const openModal = modal;
  window.modal = function (...args) {
    const m = document.getElementById("modal"), was = m.open;
    const r = openModal.apply(this, args);
    if (!was && m.open) {
      if (m.classList.contains("ws-inline") && typeof wsWindowAddr === "function") { wsWindowAddr(); return r; }   // a Workshop window: /workshop/<tool>/<tab>
      const byButton = POPUP.trigger && Date.now() - POPUP.at < 2000 ? popupNameOf(POPUP.trigger) : "";
      const title = popupSlug(m.querySelector("#modal-body h1, #modal-body h2, #modal-body h3")?.textContent);
      popupSet(byButton || title || "popup");
    }
    return r;
  };
  document.getElementById("modal").addEventListener("close", () => { if (!document.getElementById("modal").open) { POPUP.want = ""; popupSet(""); } });
}
// An address with ?popup=…: press the button of that name, once, when the page is drawn.
function popupFromUrl(tries = 0) {
  if (!POPUP.want || document.getElementById("modal").open) return;
  // (2026-12-20) an address saved before a Create button's name was shortened carried its whole tip: it still opens
  const [act, item] = POPUP.want.includes("~") ? POPUP.want.split("~") : ["", ""];
  let same = item ? popupTriggers().filter((b) => popupItemOf(b) === item && popupAction(b) === act)
    : popupTriggers().filter((b) => popupName(b) === POPUP.want);
  if (!same.length) same = popupTriggers().filter((b) => b.dataset?.cr && popupSlug(b.dataset.tip) === POPUP.want);
  if (same.length === 1) { const b = same[0]; POPUP.want = ""; b.click(); return; }
  if (tries < 12 && same.length === 0) setTimeout(() => popupFromUrl(tries + 1), 400);   // the page may still be on its way
  else POPUP.want = "";
}
if (POPUP.want) setTimeout(popupFromUrl, 600);

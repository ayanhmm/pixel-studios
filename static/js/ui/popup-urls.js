// ---- A pop-up has its own address (2026-12-18, owner): /catalog/audios becomes /library/audios?popup=add_audio while "＋ Add audio" is open.
// The name after popup= is the button that opened it (its words, lower case, with _ between them), or the pop-up's heading when it
// was not opened by a button. Closing the pop-up takes it off again. Opening an address that has ?popup=… presses that button for you
// once the page is drawn, but only when exactly one button on the page has that name (a name shared by many, like "edit", is not guessed).
// The pop-up code itself (dialogs/modal.js) is not touched: modal() is wrapped here.
const POPUP = { trigger: null, at: 0, want: (location.search.match(/[?&]popup=([^&]*)/) || [])[1] || "" };
const popupSlug = (t) => String(t || "").toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_+|_+$/g, "").slice(0, 48);
const popupName = (el) => popupSlug(el?.getAttribute?.("aria-label") || el?.textContent || "");
const popupTriggers = () => [...document.querySelectorAll("#main button, #main a, #main summary, #rail-nav button, .rail-foot button, #topbar button")].filter((e) => !e.closest("dialog"));
document.addEventListener("click", (e) => { const t = e.target.closest?.("button, a, [role=button], summary"); if (t && !t.closest("dialog")) { POPUP.trigger = t; POPUP.at = Date.now(); } }, true);
function popupSet(slug) { urlPut("popup", slug); }   // url-state.js writes the address
if (typeof modal === "function") {
  const openModal = modal;
  window.modal = function (...args) {
    const m = document.getElementById("modal"), was = m.open;
    const r = openModal.apply(this, args);
    if (!was && m.open) {
      const byButton = POPUP.trigger && Date.now() - POPUP.at < 2000 ? popupName(POPUP.trigger) : "";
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
  let same = popupTriggers().filter((b) => popupName(b) === POPUP.want);
  if (!same.length) same = popupTriggers().filter((b) => b.dataset?.cr && popupSlug(b.dataset.tip) === POPUP.want);
  if (same.length === 1) { const b = same[0]; POPUP.want = ""; b.click(); return; }
  if (tries < 12 && same.length === 0) setTimeout(() => popupFromUrl(tries + 1), 400);   // the page may still be on its way
  else POPUP.want = "";
}
if (POPUP.want) setTimeout(popupFromUrl, 600);

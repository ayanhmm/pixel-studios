// ------------------------------------------------------------ Save (⌘S) and autosave
$("#btn-save").onclick = saveNow;
// ⊟ / ⊞ in the top bar: close every section on the page (or open them all, when all are closed). The left menu is left alone.
function pageFolds() {
  const cards = $$("#main .card.fold, #main .clip.fold");
  const dets = $$("#main details").filter((d) => !d.closest(".size-menu, .pp-menu"));
  return { cards, dets, anyOpen: cards.some((c) => !c.classList.contains("folded")) || dets.some((d) => d.open) };
}
function foldsButton() {
  const b = $("#btn-folds"), f = pageFolds();
  b.hidden = !f.cards.length && !f.dets.length;
  b.textContent = f.anyOpen ? "⊟" : "⊞";
  b.dataset.tip = f.anyOpen ? "Close every section on this page" : "Open every section on this page";
  b.setAttribute("aria-label", b.dataset.tip);
}
$("#btn-folds").onclick = () => {
  const { cards, dets, anyOpen } = pageFolds();
  cards.forEach((c) => { if (c.classList.contains("folded") === anyOpen) return; $(".fold-head", c)?.click(); });
  dets.forEach((d) => { d.open = !anyOpen; });
  foldsButton();
};
document.addEventListener("click", (e) => { if (e.target.closest("#main .fold-head, #main summary")) setTimeout(foldsButton, 0); });
$("#btn-undo").onclick = () => stepHistory("undo");
$("#btn-redo").onclick = () => stepHistory("redo");
undoButtons();
document.addEventListener("keydown", (e) => {   // ⌘Z / ⇧⌘Z: inside a text box they undo the typing there, as usual
  if (!(e.metaKey || e.ctrlKey) || e.key.toLowerCase() !== "z" || e.altKey) return;
  const t = document.activeElement;
  if (t && (["INPUT", "TEXTAREA"].includes(t.tagName) && !["checkbox", "radio", "button"].includes(t.type) || t.isContentEditable)) return;
  if ($("#modal").open) return;
  e.preventDefault();
  stepHistory(e.shiftKey ? "redo" : "undo");
});
document.addEventListener("keydown", (e) => {
  if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "s") {   // finish the field being typed in (it sends on change), then save
    e.preventDefault();
    document.activeElement?.blur?.();
    setTimeout(saveNow, 150);
  }
});
const tplacesNow = () => { const tp = $("#tplaces-now"); if (tp) tp.textContent = tstep() + " s"; $$("[data-tplaces]").forEach((b) => b.classList.toggle("on", Number(b.dataset.tplaces) === timePlaces())); };
$$("[data-tplaces]").forEach((b) => b.onclick = () => {
  setMenu(false);
  prefs.timePlaces = Number(b.dataset.tplaces); savePrefs();
  tplacesNow(); render();
  toast(`Times now to ${tstep()} s`);
});
tplacesNow();
$$("[data-autosave]").forEach((b) => b.onclick = async () => {
  setMenu(false);
  const sec = Number(b.dataset.autosave);
  await call("POST", "settings", { autosave: sec }).catch(() => null);
  toast(sec ? `Autosave after ${autosaveLabel(sec)}` : "Autosave is off: press Save (⌘S) to save");
});

// ------------------------------------------------------------ the left menu can be folded away (☰ or ⌘\)
// Wide windows remember whether the menu is shown. In narrow windows it floats over the page,
// so it always starts hidden there and closes again after you pick a page or tap outside it.
const narrow = () => window.innerWidth < 760;
let sideOpenNarrow = false;
function applySide() {
  const hidden = narrow() ? !sideOpenNarrow : !!prefs.sideHidden;
  document.body.classList.toggle("side-hidden", hidden);
  $("#side-toggle").setAttribute("aria-expanded", String(!hidden));
}
function toggleSide() {
  if (narrow()) sideOpenNarrow = !sideOpenNarrow;
  else { prefs.sideHidden = !document.body.classList.contains("side-hidden"); savePrefs(); }
  applySide();
}
$("#sidebar").addEventListener("click", (e) => {
  if (narrow() && e.target.closest("[data-nav], #new-project")) { sideOpenNarrow = false; applySide(); }
});
document.addEventListener("click", (e) => {
  if (narrow() && sideOpenNarrow && !e.target.closest("#sidebar, #side-toggle")) { sideOpenNarrow = false; applySide(); }
});
window.addEventListener("resize", applySide);
$("#side-toggle").onclick = toggleSide;
document.addEventListener("keydown", (e) => {
  if ((e.metaKey || e.ctrlKey) && e.key === "\\") { e.preventDefault(); toggleSide(); }
});
applySide();

refresh(true);

// (code review 2026-12-02 #37) ?selftest=1: the page checks its own parts (src/test/frontend/selftest/; src/test/run.sh page_checks)
if (new URLSearchParams(location.search).get("selftest") === "1") import("/selftest/index.js").then((m) => m.run()).catch((e) => { const o = document.createElement("pre"); o.id = "selftest-out"; o.textContent = JSON.stringify([{ name: "load", ok: false, got: String(e) }]); document.body.appendChild(o); });

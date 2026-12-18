// ------------------------------------------------------------ Save (⌘S) and autosave
$("#btn-save").onclick = saveNow;
// ⌘⇧E (was the ⊟ / ⊞ button in the top bar, 2026-12-17): close every section on the page, or open them all when all are closed. The left menu is left alone.
function pageFolds() {
  const cards = $$("#main .card.fold, #main .clip.fold");
  const dets = $$("#main details").filter((d) => !d.closest(".size-menu, .pp-menu"));
  return { cards, dets, anyOpen: cards.some((c) => !c.classList.contains("folded")) || dets.some((d) => d.open) };
}
function toggleFolds() {
  const { cards, dets, anyOpen } = pageFolds();
  if (!cards.length && !dets.length) { toast("No sections on this page"); return; }
  cards.forEach((c) => { if (c.classList.contains("folded") === anyOpen) return; $(".fold-head", c)?.click(); });
  dets.forEach((d) => { d.open = !anyOpen; });
  toast(anyOpen ? "Every section closed (⌘⇧E opens them)" : "Every section open (⌘⇧E closes them)");
}
defineShortcut({ id: "folds", area: "Everywhere", label: "Close every section on the page (or open them all, when all are closed)", keys: ["mod+shift+e"], run: toggleFolds });
undoButtons();
// ⌘Z / ⇧⌘Z: inside a text box they undo the typing there, as usual (so not while typing in one)
defineShortcut({ id: "undo", area: "Everywhere", label: "Undo the last change", keys: ["mod+z"], notInBox: true, run: () => stepHistory("undo") });
defineShortcut({ id: "redo", area: "Everywhere", label: "Redo", keys: ["mod+shift+z"], notInBox: true, run: () => stepHistory("redo") });
defineShortcut({ id: "save", area: "Everywhere", label: "Save now", keys: ["mod+s"], typing: true, inModal: true, run: () => {   // finish the field being typed in (it sends on change), then save
  document.activeElement?.blur?.();
  setTimeout(saveNow, 150);
} });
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

// (2026-12-17) The left menu is a narrow rail that is always shown: it can't be folded away any more (no ☰ button, no ⌘\).

refresh(true);

// (code review 2026-12-02 #37) ?selftest=1: the page checks its own parts (src/test/frontend/selftest/; src/test/run.sh page_checks)
if (new URLSearchParams(location.search).get("selftest") === "1") import("/selftest/index.js").then((m) => m.run()).catch((e) => { const o = document.createElement("pre"); o.id = "selftest-out"; o.textContent = JSON.stringify([{ name: "load", ok: false, got: String(e) }]); document.body.appendChild(o); });

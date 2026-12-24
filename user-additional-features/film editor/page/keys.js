// ---- keys (only while the editor is open, and not while typing in a box)
function feKey(e) {
  if (!FE.root) return;
  if (FE.inline && !FE.root.contains(document.activeElement)) return;   // (inside a page: only while its own part has the focus)
  const tag = document.activeElement?.tagName, typingIn = ["INPUT", "TEXTAREA", "SELECT"].includes(tag) && document.activeElement.type !== "range" && document.activeElement.type !== "checkbox";
  if (document.querySelector("#modal[open]")) return;
  const k = e.key, cmd = e.metaKey || e.ctrlKey;
  if (k === "Escape") { if (FE.menu) feMenuClose(); else if (typingIn) document.activeElement.blur(); else if (FE.sel.size) { FE.sel.clear(); feDraw(); } e.stopPropagation(); return; }
  if (typingIn) return;
  // (code review 2026-12-08 #43) a focused piece: Enter or Space selects it; a focused slider keeps its arrows, and a
  // focused button its Space and Enter
  const act = document.activeElement;
  if (!cmd && act?.classList?.contains("fe-item") && FE.root.contains(act) && (k === "Enter" || k === " ")) {
    const id = act.dataset.id, x = feItem(id);
    e.preventDefault(); e.stopPropagation();
    if (!x) return;
    if (feTrack(x.track).lock) { toast("That track is locked (🔒 on its left)"); return; }
    if (e.shiftKey) { if (FE.sel.has(id)) FE.sel.delete(id); else FE.sel.add(id); } else FE.sel = new Set([id]);
    feDraw();
    $(`.fe-item[data-id="${CSS.escape(id)}"]`, FE.root)?.focus();
    return;
  }
  if (!cmd && act && act !== document.body && !act.classList?.contains("fe-item")) {
    if (act.type === "range" && /^(Arrow|Home$|End$|Page)/.test(k)) return;
    if ((k === " " || k === "Enter") && (act.matches?.("button, a[href], summary, [role=button], input[type=checkbox], input[type=radio]"))) return;
  }
  const did = (() => {
    if (cmd && k.toLowerCase() === "z") { feUndo(e.shiftKey); return true; }
    if (cmd && k.toLowerCase() === "y") { feUndo(true); return true; }
    if (cmd && k.toLowerCase() === "b") { feSplit(); return true; }
    if (cmd && k.toLowerCase() === "d") { feDuplicate(); return true; }
    if (cmd && k.toLowerCase() === "c") { feCopy(); return true; }
    if (cmd && k.toLowerCase() === "v") { fePaste(); return true; }
    if (cmd && k.toLowerCase() === "a") { FE.sel = new Set(FE.doc.items.filter((x) => !feTrack(x.track).lock).map((x) => x.id)); feDraw(); return true; }
    if (cmd) return false;
    if (k === " " || k.toLowerCase() === "k") { if (k === " " || FE.playing) { FE.playing ? fePause() : fePlay(); } return true; }
    if (k.toLowerCase() === "l") { if (!FE.playing) fePlay(); return true; }
    if (k.toLowerCase() === "j") { fePause(); feSeek(FE.t - 1); return true; }
    if (k.toLowerCase() === "s") { feSplit(); return true; }
    if (k.toLowerCase() === "n") { FE.snap = !FE.snap; $(".fe-snap", FE.root).setAttribute("aria-pressed", FE.snap); toast(FE.snap ? "Snap on" : "Snap off"); return true; }
    if (k === "Delete" || k === "Backspace") { feDelete(e.shiftKey); return true; }
    if (k === "Home") { feSeek(0); return true; }
    if (k === "End") { feSeek(feTotal()); return true; }
    if (k === "ArrowUp") { feCut(-1); return true; }
    if (k === "ArrowDown") { feCut(1); return true; }
    if (k === "ArrowLeft" || k === "ArrowRight") {
      const step = (e.shiftKey ? 1 : FE_FRAME) * (k === "ArrowLeft" ? -1 : 1);
      if (e.altKey && FE.sel.size) {   // (2026-12-08) only into free room
        const xs = [...FE.sel].map(feItem).filter((x) => x && !feTrack(x.track).lock), sk = new Set(xs.map((x) => x.id));
        if (!xs.length) return true;
        if (xs.some((x) => x.at + step < -1e-6) || xs.some((x) => feClash(x.track, x.at + step, x.len, sk))) { toast("No room there: another piece is in the way"); return true; }
        feChange("Nudged pieces", () => xs.forEach((x) => { x.at = feRound(Math.max(0, x.at + step)); })); return true;
      }
      fePause(); feSeek(FE.t + step); return true;
    }
    if (k === "+" || k === "=") { feZoomBy(1.4); return true; }
    if (k === "-" || k === "_") { feZoomBy(1 / 1.4); return true; }
    if (k === "Z" && e.shiftKey) { feFit(); return true; }
    return false;
  })();
  if (did) { e.preventDefault(); e.stopPropagation(); }
}
function feKeysHelp() {
  const rows = [["Space / K", "Play or pause"], ["L", "Play"], ["J", "Back 1 s"], ["← →", "A frame back or on (⇧: a second)"], ["↑ ↓", "The previous or next cut"], ["Home / End", "The start or the end"],
    ["S or ⌘B", "Split at the playhead"], ["Delete", "Delete the selected pieces"], ["⇧Delete", "Delete and close the gap"], ["⌘D", "Duplicate"], ["⌘C / ⌘V", "Copy, paste at the playhead"],
    ["⌥ ← →", "Nudge the selected pieces a frame (⇧: a second)"], ["⌥-drag", "Move a copy"], ["⌘-drag", "Move without snapping"], ["N", "Snap on or off"], ["⌘A", "Select everything"],
    ["⌘Z / ⇧⌘Z", "Undo, redo"], ["+ / −", "Zoom in or out"], ["⌘ + scroll", "Zoom where the pointer is"], ["⇧Z", "Fit the whole video"], ["Esc", "Select nothing"]];
  modal(`<h2>⌨ Film editor keys</h2><table class="fe-keytable">${rows.map(([k, w]) => `<tr><td><kbd>${esc(k)}</kbd></td><td>${esc(w)}</td></tr>`).join("")}</table>
    <div class="row" style="margin-top:14px;justify-content:flex-end"><button value="cancel" formnovalidate>OK</button></div>`, () => {}, { nodirty: true });
}


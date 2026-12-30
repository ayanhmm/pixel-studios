// ---- opening and closing
async function feGet(path) {
  const r = await fetch("/api/" + path);
  const d = await r.json().catch(() => ({}));
  if (!r.ok) { showError(d.error || `Something went wrong (error ${r.status}).`, { method: "GET", path, status: r.status }); throw new Error(d.error); }
  return d;
}
async function feSend(method, path, body) {   // like call(), without redrawing the whole studio after each save
  let r;
  try { r = await fetch("/api/" + path, { method, headers: { "Content-Type": "application/json" }, body: body === undefined ? undefined : JSON.stringify(body) }); }
  catch (e) { showError("Pixel Studios didn't answer, so that wasn't done. Is it still running?", { method, path, status: "no answer", answer: String(e?.message || e) }); throw e; }
  const raw = await r.text().catch(() => ""), d = (() => { try { return JSON.parse(raw); } catch { return {}; } })();
  // (2026-12-08, owner: "cannot save") the bare "Not found" of a route the running studio doesn't have yet: it was started
  // before the update that added it (the page is read from disk, so it's already new)
  const why = r.status === 404 && d.error === "Not found" ? "The running Pixel Studios doesn't have this yet: it was started before the update that added it. Restart Pixel Studios, then try again." : d.error;
  if (!r.ok) { showError(why || `Something went wrong (error ${r.status}).`, { method, path, status: r.status, answer: raw }); throw new Error(why); }
  return d;
}
const fePath = () => FE.ctx.reel ? `film-editor/reel/${FE.ctx.reel}` : `film-editor/projects/${FE.ctx.project}`;
const feProgKey = () => FE.ctx.reel ? `reel:${FE.ctx.reel}` : `project:${FE.ctx.project}`;

// opts: {reel} (a studio video) or {project} (one of its own). host (2026-12-24, owner): an element to sit in, as a section of the
// video's page (the Final video's box) instead of over the whole window; filmEditorInline keeps it there across the page's redraws.
async function filmEditor(opts, host = null) {
  if (FE.root) { await feClose(); if (FE.root) return; }   // (still open: its unsaved changes were kept)
  FE.ctx = opts; FE.inline = !!host;
  if (FE.clipFrom !== feProgKey()) FE.clip = null;   // (code review 2026-12-08 #16) a copy from another editor's files can't be pasted here
  FE.root = Object.assign(document.createElement("div"), { className: "fe", id: "fe" });
  FE.root.setAttribute("role", "dialog");
  FE.root.setAttribute("aria-label", "Film editor");
  if (host) { FE.root.classList.add("fe-inline"); FE.root.tabIndex = -1; }   // (a click inside it takes the keys: feKey)
  FE.root.innerHTML = `<div class="fe-loading"><div>🎞 Opening the film editor…</div><div class="muted fe-load-now"></div><div class="fe-bar"><i style="width:0"></i></div></div>`;
  (host || document.body).append(FE.root);
  if (!host) document.documentElement.classList.add("fe-open");
  const poll = opts.reel ? setInterval(async () => { const p = await fetch(`/api/film-editor/progress/reel:${opts.reel}`).then((r) => r.json()).catch(() => null);
    if (p?.now && FE.root) { $(".fe-load-now", FE.root).textContent = p.now; $(".fe-bar i", FE.root).style.width = `${p.percent || 0}%`; } }, 500) : 0;
  let d;
  try { d = await feGet(fePath()); }
  catch { clearInterval(poll); feClose(); return; }
  clearInterval(poll);
  FE.doc = d.doc; FE.doc.media ||= []; FE.doc.items ||= [];
  FE.scenes = Object.fromEntries((d.scenes || []).map((s) => [s.id, s]));
  FE.urls = d.media_urls || {}; FE.catalog = d.catalog || {}; FE.space = d.space || ""; FE.notes = d.notes || [];
  FE.post = d.post || null; FE.compiled = d.final_compiled || null; FE.saved = !!d.saved;
  FE.voices = d.voices || []; FE.saves = d.saves || [];   // (2026-12-08) every voice of the video (the bin's 🎙 Voices); the saved versions
  FE.hist = []; FE.fut = []; FE.sel = new Set(); FE.t = 0; FE.playing = false; FE.dirty = false;
  FE.solo = new Set();   // (2026-12-08) 🎧 soloed tracks: only for listening here, not saved or exported
  FE.binTab = opts.reel ? "scenes" : "files";
  const w = Math.max(600, innerWidth - 120), tot = feTotal();
  FE.zoom = tot > 0 ? Math.max(8, Math.min(200, w / tot)) : 60;
  feLayout();
  addEventListener("keydown", feKey, true);
  addEventListener("beforeunload", feUnload);
}
function feUnload(e) { if (FE.dirty) { feSave(); e.preventDefault(); } }
async function feClose() {
  if (!FE.root) return;
  const root = FE.root;
  // (code review 2026-12-08 #14) wait for a save that's still sending, then send what changed meanwhile; if it still
  // couldn't be saved, ask before closing (closing used to drop those edits)
  for (let n = 0; n < 2 && (FE.saving || FE.dirty); n++) {
    while (FE.saving) await new Promise((r) => setTimeout(r, 100));
    if (FE.dirty) await feSave();
  }
  if (FE.root !== root) return;
  if (FE.dirty && !confirm("Your last changes couldn't be saved. Close anyway and lose them?")) return;
  FE.dirty = false; clearTimeout(FE.saveT);
  fePause();
  for (const el of FE.els.values()) feDropEl(el);
  FE.els.clear();
  FE.root.remove(); FE.root = null; FE.inline = false; FE_AT.focus = null; FE_AT.scrolls.clear();
  document.documentElement.classList.remove("fe-open");
  removeEventListener("keydown", feKey, true);
  removeEventListener("beforeunload", feUnload);
  feMenuClose(); feAddClose();
  refresh(true);
}

// ---- changes, undo, saving
function feChange(label, fn, { draw = true } = {}) {
  FE.hist.push({ label, doc: JSON.stringify(FE.doc) });
  if (FE.hist.length > 150) FE.hist.shift();
  FE.fut = [];
  fn();
  feDirty();
  if (draw) feDraw();
}
function feDirty() { FE.dirty = true; clearTimeout(FE.saveT); FE.saveT = setTimeout(feSave, 700); feSaveState(); }
function feUndo(redo = false) {
  const from = redo ? FE.fut : FE.hist, to = redo ? FE.hist : FE.fut;
  const s = from.pop();
  if (!s) return toast(redo ? "Nothing to redo" : "Nothing to undo");
  to.push({ label: s.label, doc: JSON.stringify(FE.doc) });
  FE.doc = JSON.parse(s.doc);
  FE.sel = new Set([...FE.sel].filter((id) => feItem(id)));
  feDirty(); feDraw();
  toast(`${redo ? "Redone" : "Undone"}: ${s.label}`);
}
async function feSave() {
  clearTimeout(FE.saveT);
  if (!FE.dirty || !FE.root) return;
  if (FE.saving) { FE.saveT = setTimeout(feSave, 400); return; }
  FE.saving = true; FE.dirty = false; feSaveState();
  try { await feSend("POST", fePath(), { doc: FE.doc }); FE.saved = true; if (FE.post?.use) FE.post.stale = true; }
  catch { FE.dirty = true; }
  finally { FE.saving = false; feSaveState(); }
}
function feSaveState() {
  const el = FE.root && $(".fe-saved", FE.root);
  if (el) el.textContent = FE.busyNow ? FE.busyNow : FE.saving ? "Saving…" : FE.dirty ? "Not saved yet" : "✓ Saved";
  const u = FE.root && $(".fe-undo", FE.root), r = FE.root && $(".fe-redo", FE.root);
  if (u) { u.disabled = !FE.hist.length; u.dataset.tip = FE.hist.length ? `Undo: ${FE.hist.at(-1).label} (⌘Z)` : "Nothing to undo (⌘Z)"; }
  if (r) { r.disabled = !FE.fut.length; r.dataset.tip = FE.fut.length ? `Redo: ${FE.fut.at(-1).label} (⇧⌘Z)` : "Nothing to redo (⇧⌘Z)"; }
}


// (2026-12-24, owner) The editor as a section of the video's page (the Final video's box): opened in host, or, when it is already
// open on this video, moved into the new host (the page draws itself again every few seconds and throws its old boxes away).
function filmEditorInline(host, opts) {
  if (FE.root && FE.inline && FE.ctx?.reel === opts.reel && FE.ctx?.project === opts.project) { if (FE.root.parentElement !== host) feMoveTo(host); return; }
  return filmEditor(opts, host);
}
// (2026-12-25) moved into the page's new box, the editor keeps what it lost before: where its timeline was scrolled to, and the keys
// (a browser takes the focus and the scrolling from anything taken off the page, so about 2 s after each save the keys stopped working)
const FE_AT = { focus: null, scrolls: new Map() };
addEventListener("focusin", (e) => { FE_AT.focus = FE.root?.contains(e.target) ? e.target : null; }, true);
addEventListener("pointerdown", (e) => { if (FE.root && !FE.root.contains(e.target) && !FE.menu?.contains(e.target) && !FE.addBox?.contains(e.target)) FE_AT.focus = null; }, true);
addEventListener("scroll", (e) => { if (e.target !== document && FE.root?.contains(e.target)) FE_AT.scrolls.set(e.target, [e.target.scrollLeft, e.target.scrollTop]); }, true);
function feMoveTo(host) {
  const at = FE_AT.focus, was = [...FE_AT.scrolls];
  host.append(FE.root);
  for (const [el, [x, y]] of was) if (FE.root.contains(el)) { el.scrollLeft = x; el.scrollTop = y; } else FE_AT.scrolls.delete(el);
  if (at && (!document.activeElement || document.activeElement === document.body)) (FE.root.contains(at) ? at : FE.root).focus({ preventScroll: true });
}
// …and closed (saved) once the page no longer shows it: another scene picked, or another page.
let feOrphan = 0;
PAGE_LEFT.add(() => { if (FE.root) { feMenuClose(); feAddClose(); fePause(); } });   // another page: at once, before the check below notices
setInterval(() => { if (FE.root && FE.inline && !FE.root.isConnected) { if (++feOrphan >= 2) { feOrphan = 0; feClose(); } } else feOrphan = 0; }, 1500);

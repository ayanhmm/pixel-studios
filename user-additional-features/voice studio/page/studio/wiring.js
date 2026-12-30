function wireVoiceStudio(root) {
  const st = () => VS.st;
  vsTakes(root); vsPolish(root); vsResultNote(root); vsUndoBtns(root);
  vsMics(root); vsBackingWire(root);
  // Enter in a field doesn't close or save the studio (its fields keep what you typed). Heard on the way down (2026-12-25): the
  // pop-up's own "Enter presses Save" is on this same element and came first, so Enter in a take's number saved and closed it
  root.addEventListener("keydown", (e) => {
    if (e.target.matches(".vs-mine-in") && (e.key === "Enter" || e.key === "Escape")) { e.preventDefault(); e.stopPropagation(); return vsMineDo(root, e.key === "Enter" ? "ok" : "no"); }
    if (e.key === "Enter" && e.target.matches("input:not(.tag-in)")) { e.preventDefault(); e.target.blur?.(); } }, true);
  root.addEventListener("click", async (e) => {
    const t = e.target;
    if (t.closest(".vs-recbtn")) return vsRecord(root);
    if (t.closest(".vs-pause") && VS_REC.rec) {
      if (VS_REC.rec.state === "recording") { VS_REC.rec.pause(); vsBackingPause(true); VS_REC.paused = true; VS_REC.pausedAt = performance.now(); t.textContent = "▶ Go on"; $(".vs-rec-state", root).textContent = "Paused."; }
      else { vsBackingPause(false).then(() => VS_REC.rec?.resume()); VS_REC.paused = false; VS_REC.pausedFor += performance.now() - VS_REC.pausedAt; t.textContent = "⏸ Pause"; $(".vs-rec-state", root).textContent = "Recording…"; }
      return;
    }
    if (t.closest(".vs-undo") && VS.hist.length) { VS.fut.push(JSON.stringify(VS.st)); VS.st = JSON.parse(VS.hist.pop()); return vsChanged(root); }
    if (t.closest(".vs-redo") && VS.fut.length) { VS.hist.push(JSON.stringify(VS.st)); VS.st = JSON.parse(VS.fut.pop()); return vsChanged(root); }
    const tk = t.closest(".vs-take"), i = tk ? Number(tk.dataset.i) : -1, p = tk ? st().pieces[i] : null;
    const box = $(".vs-takes", root);
    if (p && t.closest(".vs-tplay")) return vsPlay(p.url, VS.cursor[i] ?? p.from ?? 0, p.to || 0, t.closest(".vs-tplay"), (s0) => vsWave(box, i, s0));
    if (p && t.closest(".vs-split")) {   // (2026-12-02) one take into two: at its cut line, else in the middle of its kept part
      const a0 = p.from || 0, b0 = p.to > 0 ? p.to : p.duration, cut = VS.cursor[i] != null && VS.cursor[i] > a0 + 0.1 && VS.cursor[i] < b0 - 0.1 ? VS.cursor[i] : (a0 + b0) / 2;
      if (b0 - a0 < 0.3) return toast("It's too short to split.");
      vsSnap();
      const base = (p.name || `Take ${i + 1}`).replace(/ [ab]$/, "").slice(0, 37).trim(), second = { ...JSON.parse(JSON.stringify(p)), from: +cut.toFixed(2), name: `${base} b` };   // room for " a" / " b"
      Object.assign(p, { to: +cut.toFixed(2), gap: 0, name: `${base} a` });
      st().pieces.splice(i + 1, 0, second);
      delete VS.cursor[i];
      toast(`Split at ${secs(cut)} s: “${p.name}” and “${second.name}”`);
      return vsChanged(root);
    }
    if (p && t.closest(".vs-up, .vs-down")) { vsSnap(); const j = i + (t.closest(".vs-up") ? -1 : 1); [st().pieces[i], st().pieces[j]] = [st().pieces[j], st().pieces[i]]; if (st().sel === i) st().sel = j; else if (st().sel === j) st().sel = i; VS.cursor = {}; return vsChanged(root); }
    if (p && t.closest(".vs-del")) { vsSnap(); st().pieces.splice(i, 1); VS.cursor = {}; if (st().sel >= i && st().sel > 0) st().sel--; return vsChanged(root); }
    if (p && t.closest(".vs-wave")) {   // a click on its waveform: its cut line there (for ✂), and it plays from there
      const r = t.getBoundingClientRect(), at = Math.max(0, Math.min(p.duration, (e.clientX - r.left) / r.width * p.duration));
      VS.cursor = { [i]: at };
      if (st().sel !== i) { st().sel = i; vsTakes(root); vsPolish(root); }
      $$(".vs-wave", box).forEach((_, k) => k !== i && vsWave(box, k));
      return vsPlay(p.url, at, p.to || 0, $(`.vs-take[data-i="${i}"] .vs-tplay`, box), (s0) => vsWave(box, i, s0));
    }
    if (p && (t.closest(".vs-tset") || !t.closest("input, button, select, label, canvas"))) {   // a take picked: the settings below are its
      if (st().sel !== i) { st().sel = i; vsTakes(root); vsPolish(root); }
      if (t.closest(".vs-tset")) { VS.page = "polish"; if (!["clean", "voice"].includes(VS.tab)) VS.tab = "clean"; vsPolish(root); }
      return;
    }
    if (t.closest(".vs-same")) { const cur = st().pieces[st().sel]; vsSnap(); st().pieces.forEach((x) => { x.clean = { ...cur.clean }; x.voice = { ...cur.voice }; x.preset = cur.preset; }); toast("Every take has these settings now"); return vsChanged(root); }
    const tab = t.closest("[data-vst]"); if (tab) { VS.tab = tab.dataset.vst; VS.page = "polish"; return vsPolish(root); }
    const pg = t.closest("[data-vpage]"); if (pg) { VS.page = pg.dataset.vpage; return vsPolish(root); }
    const cur = st().pieces[st().sel];
    if (cur && t.closest(".vs-autoclean")) { vsSnap(); vsLeave(cur, true); Object.assign(cur.clean, { trim_silence: true, rumble: true, denoise: "light", deess: true, compress: true, normalize: true }); return vsChanged(root); }
    const dn = t.closest(".vs-dn"); if (cur && dn) { vsSnap(); vsLeave(cur, true); cur.clean.denoise = dn.dataset.dn; return vsChanged(root); }
    const at = t.closest(".vs-at"); if (cur && at) { vsSnap(); vsLeave(cur); cur.voice.autotune = at.dataset.at; cur.preset = ""; return vsChanged(root); }
    const mb = t.closest(".vs-mine-new, .vs-mine-upd, .vs-mine-ren, .vs-mine-del, .vs-mine-ok, .vs-mine-no"); if (cur && mb) return vsMineDo(root, mb.className.match(/vs-mine-(\w+)/)[1]);
    if (t.closest(".vs-sadd")) { vsSnap(); const a = sfxAudio().find((x) => x.kind === "effect") || sfxAudio()[0]; st().sfx.push({ audio: a.id, at: 0, volume: 70 }); return vsChanged(root, "polish"); }
    const sr = t.closest(".vs-sfx-row");
    if (sr && t.closest(".vs-sdel")) { vsSnap(); st().sfx.splice(Number(sr.dataset.i), 1); return vsChanged(root, "polish"); }
    if (sr && t.closest(".vs-splay")) { const a = audioOf(st().sfx[Number(sr.dataset.i)].audio); if (a) vsPlay(audUrl(a), 0, 0, t.closest(".vs-splay")); return; }
    if (t.closest(".vs-hear")) return vsHear(root, t.closest(".vs-hear"));
    const rw = t.closest(".vs-res-wave"); if (rw && VS.preview) { const r = rw.getBoundingClientRect(); return vsPlay(VS.preview.url, (e.clientX - r.left) / r.width * VS.preview.duration, 0, $(".vs-hear", root)); }
  });
  // numbers and switches: kept as they change (one undo step for each field you change)
  let snapFor = null;
  root.addEventListener("input", (e) => {
    const t = e.target, tk = t.closest(".vs-take"), p = tk ? st().pieces[Number(tk.dataset.i)] : null;
    if (!t.closest(".vs-takes, .vs-pbody")) return;
    e.stopPropagation();
    if (t.closest(".eq-ed")) return;   // (2026-12-18) the equaliser's own fields: it keeps them itself
    if (t.matches(".vs-eq")) { if (t.value === "custom") return; vsSnap(); if (t.value === "off") delete st().eq; else st().eq = t.value; return vsChanged(root, "polish"); }
    if (t.matches(".vs-fxeq")) { const c1 = st().pieces[st().sel]; if (c1) { if (t.value === "off") delete c1.eq; else c1.eq = t.value; } vsDirty(); return; }
    if (t.matches(".vs-forsel")) { st().sel = Number(t.value); vsTakes(root); vsPolish(root); return; }
    if (t.matches(".vs-mine-in")) return;   // a name being typed
    if (t.matches(".vs-preset")) {   // a voice picked: its settings copied onto the take (yours: its Clean ones too)
      const c0 = st().pieces[st().sel]; if (!c0 || !t.value) return;
      vsSnap(); snapFor = null;
      const pr = VS_PRESETS.find(([k]) => k === t.value), my = vsMineOf(t.value);
      if (pr) { c0.voice = { ...VS_VOICE0, ...pr[2] }; c0.preset = pr[0]; }
      else if (my) { c0.voice = { ...VS_VOICE0, ...(my.voice || {}) }; c0.clean = { ...VS_CLEAN0, ...(my.clean || {}) }; c0.preset = c0.mine = my.id; }
      return vsChanged(root);
    }
    if (snapFor !== t) { vsSnap(); snapFor = t; }
    const n = (min, max) => Math.min(max, Math.max(min, Number(t.value) || 0));
    if (p) {
      if (t.matches(".vs-tname")) p.name = t.value;
      if (t.matches(".vs-from")) p.from = n(0, p.duration - 0.1);
      if (t.matches(".vs-to")) p.to = t.value === "" ? 0 : n(0, p.duration);
      if (t.matches(".vs-gap")) p.gap = n(0, 10);
      if (t.matches(".vs-vol")) p.volume = n(0, 300);
      if (t.matches(".vs-from, .vs-to")) { const cv = $(".vs-wave", tk); vsPeaks(p.url).then((pk) => vsDraw(cv, pk, (p.from || 0) / p.duration, (p.to > 0 ? p.to : p.duration) / p.duration)); }
      vsDirty(); vsResultNote(root); vsUndoBtns(root); return;
    }
    const cur = st().pieces[st().sel], v = cur?.voice || {}, f = st().finish, show = () => { const o = t.parentElement.querySelector(".vs-v"); if (o) o.textContent = t.value + (o.textContent.match(/[^\d.-].*$/)?.[0] || ""); };
    if (cur && t.matches("[data-vc]")) { cur.clean[t.dataset.vc] = t.checked; snapFor = null; vsLeave(cur, true); }
    const vset = (k, val) => { if (!cur) return; vsLeave(cur); v[k] = val; cur.preset = ""; };
    if (t.matches(".vs-pitch")) vset("pitch", Number(t.value));
    if (t.matches(".vs-speed")) vset("speed", Number(t.value));
    if (t.matches(".vs-bass")) vset("bass", Number(t.value));
    if (t.matches(".vs-treble")) vset("treble", Number(t.value));
    if (t.matches(".vs-echo")) { vset("echo", t.value); snapFor = null; }
    if (t.matches(".vs-look")) { vset("look", t.value); snapFor = null; }
    if (t.matches(".vs-key")) { vset("key", t.value); snapFor = null; }
    if (t.matches(".vs-scale")) { vset("scale", t.value); snapFor = null; const k = $(".vs-key", root); if (k) k.disabled = t.value === "chromatic"; }
    if (t.matches(".vs-fin")) f.fade_in = Number(t.value);
    if (t.matches(".vs-fout")) f.fade_out = Number(t.value);
    if (t.matches(".vs-gain")) f.gain = Number(t.value);
    const sr = t.closest(".vs-sfx-row");
    if (sr) { const x = st().sfx[Number(sr.dataset.i)]; if (t.matches(".vs-sa")) x.audio = t.value; if (t.matches(".vs-sat")) x.at = n(0, 600); if (t.matches(".vs-svol")) x.volume = n(0, 300); }
    show();
    const ps = $(".vs-preset", root);
    if (ps && cur && ps.value !== (cur.preset || "")) { if (!cur.preset && !ps.querySelector('option[value=""]')) ps.insertAdjacentHTML("afterbegin", `<option value="">Your own settings (not saved as a voice)</option>`); ps.value = cur.preset || ""; }
    if (cur && t.closest(".vs-pbody") && !t.closest(".vs-sfx-row")) { const sb = $(`.vs-take[data-i="${st().sel}"] .vs-tset`, root); if (sb) sb.textContent = vsSummary(cur); }
    vsDirty(); vsResultNote(root); vsUndoBtns(root);
  });
  root.addEventListener("change", (e) => { 
    if (!e.target.closest(".vs-takes, .vs-pbody")) return;
    e.stopPropagation(); snapFor = null;
    // (2026-12-25) an end at or before the start leaves nothing to hear (▶ Hear failed on it): back to the take's own end, once the field is left
    const tk = e.target.matches(".vs-from, .vs-to") && e.target.closest(".vs-take"), p = tk && st().pieces[Number(tk.dataset.i)];
    if (p && p.to > 0 && p.to < p.from + 0.1) { p.to = 0; toast("It has to end after it starts: it plays to its own end now."); vsChanged(root); }
  });
  $(".vs-addaud", root)?.addEventListener("change", (e) => {
    const a = audioOf(e.target.value); e.target.value = ""; if (!a) return;
    vsSnap(); st().pieces.push({ audio: a.id, url: audUrl(a), duration: a.duration, name: a.name.slice(0, 40), from: 0, to: 0, gap: 0, volume: 100, ...vsNewSettings() }); st().sel = st().pieces.length - 1; vsChanged(root);
  });
  onFiles($(".vs-file", root), ([f]) => { if (f) vsAddPiece(root, f, f.name.replace(/\.[^.]*$/, "").slice(0, 40), f.name); });
  // drag a take up or down
  let dragI = -1;
  const takes = $(".vs-takes", root) || document.createElement("div");   // (none in the Effects pop-up)
  takes.addEventListener("dragstart", (e) => { const tk = e.target.closest?.(".vs-grip") && e.target.closest(".vs-take"); if (!tk) return; dragI = Number(tk.dataset.i); tk.classList.add("dragging"); e.dataTransfer.effectAllowed = "move"; try { e.dataTransfer.setData("text/plain", String(dragI)); } catch { /* fine */ } });
  takes.addEventListener("dragover", (e) => { const tk = e.target.closest?.(".vs-take"); if (dragI < 0 || !tk) return; e.preventDefault(); const below = e.clientY > tk.getBoundingClientRect().top + tk.offsetHeight / 2;
    $$(".vs-take", takes).forEach((x) => x.classList.remove("drop-above", "drop-below")); if (Number(tk.dataset.i) !== dragI) tk.classList.add(below ? "drop-below" : "drop-above"); });
  takes.addEventListener("dragend", () => { dragI = -1; $$(".vs-take", takes).forEach((x) => x.classList.remove("dragging", "drop-above", "drop-below")); });
  takes.addEventListener("drop", (e) => {
    const tk = e.target.closest?.(".vs-take"); if (dragI < 0 || !tk) return;
    e.preventDefault();
    const to = Number(tk.dataset.i) + (tk.classList.contains("drop-below") ? 1 : 0), from = dragI; dragI = -1;
    if (to === from || to === from + 1) return vsTakes(root);
    vsSnap(); const selP = st().pieces[st().sel], [p] = st().pieces.splice(from, 1); st().pieces.splice(to > from ? to - 1 : to, 0, p); st().sel = Math.max(0, st().pieces.indexOf(selP)); VS.cursor = {}; vsChanged(root);
  });
  // R records or stops; ⌘Z and ⇧⌘Z undo and redo in the studio (not the page's), while it's open
  if (VS.keys) document.removeEventListener("keydown", VS.keys, true);   // the one from an earlier opening
  if (VS.fxOnly) return;   // the Effects pop-up: no recording keys
  const keys = VS.keys = (e) => {
    if (!vsLive(root) || !root.isConnected || !$(".vs", root)) { VS.keys = null; return document.removeEventListener("keydown", keys, true); }
    if (VS.inline && !(root.matches(":hover") || root.contains(document.activeElement))) return;   // on the page: only while the pointer or the cursor is in the studio
    const typing = e.target.matches?.("input:not([type=range]):not([type=checkbox]), textarea, select");
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "z" && !typing) { e.preventDefault(); e.stopPropagation(); $(e.shiftKey ? ".vs-redo" : ".vs-undo", root).click(); return; }
    if (!typing && !e.metaKey && !e.ctrlKey && e.key.toLowerCase() === "r") { e.preventDefault(); vsRecord(root); }
  };
  document.addEventListener("keydown", keys, true);
}

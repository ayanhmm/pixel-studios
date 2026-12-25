// ---- playing: each piece's own video, picture or sound element, kept in step with the playhead
function feSeek(t) { FE.t = Math.max(0, Math.min(t, Math.max(feTotal(), 0))); feHead(); feSync(true); feFollow(); }
function feFollow() { const sc = $(".fe-scroll", FE.root), x = FE.t * FE.zoom; if (x < sc.scrollLeft + 20 || x > sc.scrollLeft + sc.clientWidth - 40) sc.scrollLeft = Math.max(0, x - sc.clientWidth * 0.3); }
function fePlay() {
  if (FE.t >= feTotal() - 0.02) FE.t = 0;
  FE.playing = true; FE.t0 = FE.t; FE.p0 = performance.now();
  $(".fe-play", FE.root).textContent = "⏸"; FE.root.classList.add("fe-playing");   // (typing() in core/dom.js: no page redraw while it plays)
  const tick = () => {
    if (!FE.playing || !FE.root) return;
    FE.t = FE.t0 + (performance.now() - FE.p0) / 1000;
    if (FE.t >= feTotal()) { FE.t = feTotal(); fePause(); feHead(); return; }
    feHead(); feSync(false); feFollow();
    FE.raf = requestAnimationFrame(tick);
  };
  feSync(true);
  FE.raf = requestAnimationFrame(tick);
}
function fePause() {
  FE.playing = false; cancelAnimationFrame(FE.raf); feHandles();
  const b = FE.root && $(".fe-play", FE.root);   // (none while it is still opening: closing it then used to fail and leave it there)
  if (b) { b.textContent = "▶"; FE.root.classList.remove("fe-playing"); }
  for (const el of FE.els.values()) if (el.pause) el.pause();
}
function feSync(seek) {
  if (!FE.root) return;
  const scr = $(".fe-screen", FE.root), t = FE.t, order = FE.doc.tracks.map((x) => x.id), live = new Set();
  for (const x of FE.doc.items) {
    const tr = feTrack(x.track);
    if (!tr || x.missing) continue;
    const on = t >= x.at && t < feEnd(x) && (tr.kind === "video" ? !tr.hide : !tr.mute);
    const near = t >= x.at - 2 && t < feEnd(x) + 0.5;   // made ready a little before it's needed
    const info = feSrcInfo(x.src), what = feWhat(x.src);
    if (!near || !info.url) continue;
    live.add(x.id);
    let el = FE.els.get(x.id);
    const kind = tr.kind === "audio" ? "audio" : what === "picture" ? "img" : "video";
    if (!el || el.tagName.toLowerCase() !== kind || el.dataset.src !== info.url) {
      if (el) feDropEl(el);
      el = document.createElement(kind);
      el.dataset.src = info.url;
      if (kind !== "img") { el.preload = "auto"; el.playsInline = true; }
      el.src = info.url;
      el.className = "fe-layer";
      if (kind !== "audio") {   // (2026-12-08) in a box of its own (its place on the frame) and a region (what shows of it, in its shape)
        const w = Object.assign(document.createElement("div"), { className: "fe-lw" }), rg = Object.assign(document.createElement("div"), { className: "fe-lr" });
        rg.append(el); w.append(rg); scr.append(w); el._w = w;
        el.addEventListener(kind === "img" ? "load" : "loadedmetadata", () => { if (FE.root) feSync(false); });
      } else el.hidden = true;
      FE.els.set(x.id, el);
    }
    const local = t - x.at, sp = feSpeed(x);
    const fin = Math.min(x.fade_in || 0, x.len / 2), fout = Math.min(x.fade_out || 0, x.len / 2);   // capped at half the piece, as the export does
    const fade = Math.min(1, fin > 0 ? local / fin : 1, fout > 0 ? (feEnd(x) - t) / fout : 1);
    if (kind !== "audio") {
      const w = el._w;
      w.style.display = on ? "" : "none";
      w.style.zIndex = String(100 - order.indexOf(x.track));
      w.style.opacity = on ? String(Math.max(0, fade) * (tr.opacity ?? 100) / 100) : "0";
      feLayerGeo(el, x);
    }
    if (kind === "img") continue;
    const sound = (kind === "audio" ? true : !x.mute && !tr.mute) && (!FE.solo.size || FE.solo.has(tr.id));   // (2026-12-08) 🎧 solo
    el.muted = !sound;
    if (sound) el.volume = Math.max(0, Math.min(1, (x.volume ?? 100) / 100 * (tr.volume ?? 100) / 100 * Math.max(0, fade)));
    let want = (x.in || 0) + local * sp;
    if (x.loop && el.duration > 0) want %= el.duration;
    el.playbackRate = sp;
    if (on && FE.playing) {
      if (seek || el.paused || Math.abs(el.currentTime - want) > 0.25) { try { el.currentTime = Math.max(0, want); } catch { /* not loaded yet */ } }
      if (el.paused) el.play().catch(() => {});
    } else {
      if (!el.paused) el.pause();
      if (on && seek) { try { el.currentTime = Math.max(0, want); } catch { /* not loaded yet */ } }
    }
  }
  for (const [id, el] of FE.els) if (!live.has(id)) { feDropEl(el); FE.els.delete(id); }
  feHandles();
}
function feDropEl(el) {   // (2026-12-08) a picture is only taken off; a sound or video also lets its file go
  if (el.tagName === "IMG") el.remove(); else dropMedia(el, true);
  el._w?.remove();
}


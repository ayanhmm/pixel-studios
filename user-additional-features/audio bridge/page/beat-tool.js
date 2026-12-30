// ---- Audio bridge: the beat tool. A song's wave with a line at each beat, to check them by ear and put them right:
// play with a moving line (and a click on each beat), drag a line, add or delete one, make one strong or not, double or
// halve them all, move them all a little, tap along, find them again; its own Undo and Redo. abBeatTool(host, {audio,
// beats (as kept), bar, findAgain(), changed(kept)}) → {get(), set(kept), stop()}.
const AB_HELP = "Each line is a beat. The taller lines are strong beats, the first beat of each bar. Press Play, with Click on each beat turned on, to hear whether they land in time. Drag a line to move it, double-click to add one, or choose one and press Delete. S makes the chosen beat strong or not. While it plays, press Tap along (or the T key) in time with the music at least four times, and the beats follow your taps.";
function abBeatTool(host, o) {
  const dur = Math.max(1, Number(o.audio.duration) || 1);
  const T = { beats: abFromKept(o.beats), bar: o.beats?.bar || o.bar || 4, from: 0, span: Math.min(dur, 12), sel: -1, at: null, wave: null };
  const past = [], next = [];
  let au = null, ctx = null, raf = 0, clicked = new Set(), taps = [], tapTimer = 0, saveTimer = 0;
  host.innerHTML = `<div class="ab-tool">
      <div class="row ab-head"><b>Beats</b>${help(AB_HELP)}<span class="grow"></span>
        <button type="button" class="ghost small ab-undo" data-tip="Undo the last change to the beats (⌘Z)" disabled>↶ Undo</button>
        <button type="button" class="ghost small ab-redo" data-tip="Redo (⇧⌘Z)" disabled>↷ Redo</button></div>
      <canvas class="ab-canvas" tabindex="0" role="application" aria-label="Beats of the song" data-tip="Drag a line to move a beat, double-click to add one"></canvas>
      <div class="row ab-view"><label class="grow">Where <input type="range" class="ab-where" min="0" max="1000" value="0" aria-label="Where in the song"></label>
        <label>Zoom <input type="range" class="ab-zoom" min="2" max="${Math.max(3, Math.ceil(Math.min(dur, 60)))}" value="${Math.round(T.span)}" aria-label="Seconds shown"></label></div>
      <div class="row ab-acts">
        <button type="button" class="small ab-play" data-tip="Play from the chosen beat (Space)">▶ Play</button>
        <label class="check" data-tip="A short click on each beat while it plays"><input type="checkbox" role="switch" class="ab-click" checked> Click on each beat</label>
        <button type="button" class="ghost small ab-tap" data-tip="While it plays, press in time with the music (or the T key)">Tap along</button>
        <button type="button" class="ghost small ab-add" data-tip="A new beat where it's playing, or where you clicked (A)">Add a beat</button>
        <button type="button" class="ghost small ab-del" data-tip="Delete the chosen beat (Delete)">Delete</button>
        <button type="button" class="ghost small ab-strong" data-tip="Make the chosen beat strong, or not (S)">Strong or not</button></div>
      <details class="ep-sec ab-more"><summary>More changes<span class="ep-hint">twice as fast, half as fast, move them all</span></summary><div class="ep-body row ab-acts">
        <button type="button" class="ghost small ab-double" data-tip="A beat between every two">Double</button>
        <button type="button" class="ghost small ab-halve" data-tip="Keep every other beat">Halve</button>
        <label>Move all by <input type="number" class="ab-ms" min="1" max="500" value="10" style="width:5em"> ms</label>
        <button type="button" class="ghost small ab-earlier" data-tip="All the beats a little earlier">Earlier</button>
        <button type="button" class="ghost small ab-later" data-tip="All the beats a little later">Later</button>
        <label>Beats in a bar <select class="ab-bar">${AB_BARS.map((b) => `<option ${b === T.bar ? "selected" : ""}>${b}</option>`).join("")}</select></label>
        ${o.findAgain ? `<button type="button" class="ghost small ab-again" data-tip="Listen to the song again and replace these beats (Undo brings them back)">Find again</button>` : ""}</div></details>
      <p class="muted ab-say" role="status" aria-live="polite"></p></div>`;
  const $t = (s) => host.querySelector(s), cv = $t(".ab-canvas");
  const draw = () => { abDraw(T, cv); $t(".ab-say").textContent = abSay(T); $t(".ab-undo").disabled = !past.length; $t(".ab-redo").disabled = !next.length; $t(".ab-where").value = String(Math.round((T.from / Math.max(0.001, dur - T.span)) * 1000)); };
  const snap = () => JSON.stringify({ b: T.beats, bar: T.bar });
  const restore = (s) => { const v = JSON.parse(s); T.beats = v.b; T.bar = v.bar; $t(".ab-bar").value = String(T.bar); T.sel = Math.min(T.sel, T.beats.length - 1); };
  const get = () => abToKept(T.beats, T.bar);
  const changed = () => { draw(); clearTimeout(saveTimer); saveTimer = setTimeout(() => o.changed?.(get()), 700); };
  const change = (fn) => { past.push(snap()); if (past.length > 100) past.shift(); next.length = 0; fn(); changed(); };
  const show = (t) => { if (t < T.from || t > T.from + T.span) T.from = Math.max(0, Math.min(dur - T.span, t - T.span / 3)); };
  const pick = (i) => { T.sel = i; if (i >= 0) show(T.beats[i].t); draw(); };
  const step = (from, to) => { if (!from.length) return; to.push(snap()); restore(from.pop()); changed(); };
  // ---- playing
  const stop = () => { cancelAnimationFrame(raf); if (au) { au.pause(); dropMedia?.(au); } au = null; clicked = new Set(); $t(".ab-play").textContent = "▶ Play"; };
  const click = (when) => {
    const osc = ctx.createOscillator(), g = ctx.createGain();
    osc.frequency.value = 1500; g.gain.setValueAtTime(0.3, when); g.gain.exponentialRampToValueAtTime(0.001, when + 0.04);
    osc.connect(g).connect(ctx.destination); osc.start(when); osc.stop(when + 0.05);
  };
  const tick = () => {
    if (!au) return;
    T.at = au.currentTime;
    if (T.at > T.from + T.span * 0.9) T.from = Math.min(dur - T.span, T.at - T.span * 0.1);
    if (ctx && $t(".ab-click").checked) T.beats.forEach((b, i) => { const ahead = b.t - T.at; if (ahead >= 0 && ahead < 0.15 && !clicked.has(i)) { clicked.add(i); click(ctx.currentTime + ahead); } });
    draw();
    raf = requestAnimationFrame(tick);
  };
  const play = () => {
    if (au) return stop();
    listenStop();
    ctx = ctx || new (window.AudioContext || window.webkitAudioContext)();
    au = new Audio(audUrl(o.audio));
    au.currentTime = T.at ?? (T.sel >= 0 ? Math.max(0, T.beats[T.sel].t - 1) : T.from);
    au.onended = stop;
    au.play().then(() => { $t(".ab-play").textContent = "⏸ Pause"; raf = requestAnimationFrame(tick); }, () => { stop(); toast("Couldn't play it"); });
  };
  const tap = () => {
    if (!au) return toast("Press Play first, then tap in time with the music");
    taps.push(au.currentTime - (ctx?.outputLatency || ctx?.baseLatency || 0));
    $t(".ab-say").textContent = `Tapped ${taps.length} time${taps.length === 1 ? "" : "s"}. Keep going in time with the music.`;
    clearTimeout(tapTimer);
    tapTimer = setTimeout(() => {
      const got = abFromTaps(taps, dur, T.bar);
      taps = [];
      if (!got) return toast("Tap at least four times, steadily, in time with the music");
      change(() => { T.beats = got; });
      toast(`The beats now follow your taps: ${abTempo(got.map((b) => b.t))} beats a minute`);
    }, 1800);
  };
  // ---- the buttons
  const sel = () => (T.sel >= 0 ? T.sel : (toast("Choose a beat first: click its line"), -1));
  const on = (cls, fn) => $t(cls)?.addEventListener("click", fn);
  on(".ab-undo", () => step(past, next));
  on(".ab-redo", () => step(next, past));
  on(".ab-play", play);
  on(".ab-tap", tap);
  on(".ab-add", () => { const t = T.at ?? T.from + T.span / 2; change(() => { const i = abAdd(T.beats, t, dur); T.sel = i; if (i < 0) toast("There's a beat right there already"); }); });
  on(".ab-del", () => { const i = sel(); if (i >= 0) change(() => { T.beats.splice(i, 1); T.sel = Math.min(i, T.beats.length - 1); }); });
  on(".ab-strong", () => { const i = sel(); if (i >= 0) change(() => { T.beats[i].s = !T.beats[i].s; }); });
  on(".ab-double", () => change(() => { T.beats = abDouble(T.beats, dur); T.sel = -1; }));
  on(".ab-halve", () => change(() => { T.beats = abHalve(T.beats); T.sel = -1; }));
  const ms = () => Math.max(1, Math.min(500, Number($t(".ab-ms").value) || 10)) / 1000;
  on(".ab-earlier", () => change(() => { T.beats = abShift(T.beats, -ms(), dur); }));
  on(".ab-later", () => change(() => { T.beats = abShift(T.beats, ms(), dur); }));
  $t(".ab-bar").addEventListener("change", (e) => change(() => { const first = Math.max(0, T.beats.findIndex((b) => b.s)); T.bar = Number(e.target.value); T.beats = abBarFrom(T.beats, first, T.bar); }));
  on(".ab-again", async () => { const was = snap(), got = await o.findAgain(T.bar); if (got) { past.push(was); next.length = 0; T.beats = abFromKept(got); T.bar = got.bar || T.bar; T.sel = -1; draw(); } });
  $t(".ab-where").addEventListener("input", (e) => { T.from = (Number(e.target.value) / 1000) * Math.max(0, dur - T.span); draw(); });
  $t(".ab-zoom").addEventListener("input", (e) => { const c = T.from + T.span / 2; T.span = Math.min(dur, Number(e.target.value)); T.from = Math.max(0, Math.min(dur - T.span, c - T.span / 2)); draw(); });
  abWireCanvas(cv, T, dur, { draw, change, changed, pick, play, tap, undo: () => step(past, next), redo: () => step(next, past), playing: () => !!au });
  abPeaks(o.audio.id).then((w) => { T.wave = w; draw(); }, () => { $t(".ab-say").textContent = "Couldn't draw the song's wave, but the beats can still be changed."; });
  requestAnimationFrame(draw);
  return { get, set: (k) => { T.beats = abFromKept(k); T.bar = k?.bar || T.bar; T.sel = -1; past.length = next.length = 0; draw(); }, stop: () => { stop(); clearTimeout(saveTimer); clearTimeout(tapTimer); }, flush: () => { if (saveTimer) { clearTimeout(saveTimer); saveTimer = 0; o.changed?.(get()); } } };
}

// ---- Basic editing before the clips are joined (applied at Build, nothing copied): where the clip starts and ends, its
// speed, its sound, and whether it's in the video at all. A site's start/end marks (Connections) are trimmed off new clips.
const SPEEDS = [0.5, 0.75, 1, 1.25, 1.5, 2];
const timePlaces = () => [1, 2, 3].includes(prefs.timePlaces) ? prefs.timePlaces : 2;
const tstep = () => (10 ** -timePlaces()).toFixed(timePlaces());   // the step of every time box
const secs = (x) => String(+Number(x || 0).toFixed(timePlaces()));
function editLength(c) {
  const e = c.edit || {}, full = Number(c.duration) || 0, st = Math.max(0, Number(e.start) || 0);
  const en = Number(e.end) > st ? Math.min(Number(e.end), full || Infinity) : full;
  const cut = (e.cuts || []).reduce((n, k) => n + Math.max(0, Math.min(en, k.to) - Math.max(st, k.from)), 0);
  return e.skip ? 0 : Math.max(0, (en - st - cut) / (Number(e.speed) || 1));
}
function editSummary(c) {
  const e = c.edit || {};
  if (e.skip) return "left out";
  const bits = [];
  if (Number(e.start) > 0 || (Number(e.end) > 0 && Number(e.end) < Number(c.duration) - 0.05)) bits.push(`${secs(e.start)}–${Number(e.end) > 0 ? secs(e.end) : secs(c.duration)} s`);
  if (e.speed && Number(e.speed) !== 1) bits.push(e.speed + "×");
  if (e.mute) bits.push("muted");
  if ((e.cuts || []).length) bits.push(`${e.cuts.length} cut${e.cuts.length === 1 ? "" : "s"}`);
  if (e.from_site) bits.push("site's marks cut");
  return bits.length ? bits.join(" · ") + ` → ${secs(editLength(c))} s` : `whole clip, ${secs(c.duration)} s`;
}
const cutRow = (a, b) => `<span class="cut-row"><span class="muted">✂</span><input type="number" class="k-from" min="0" step="${tstep()}" value="${secs(a)}"> to <input type="number" class="k-to" min="0" step="${tstep()}" value="${secs(b)}"> s
  <button type="button" class="mini-btn k-del" aria-label="Keep this part" data-tip="Keep this part again">${ICON.cross}</button></span>`;
// The parts of a clip with the site's watermark on the whole picture ([from, to] in seconds of this clip), from the
// project's timed marks (Defaults → Cuts), worked out the way the studio does when a video arrives.
function markWindows(p, c) {
  const d = Number(c.duration) || 0;
  if (!p || !d) return [];
  return projectTimes(p).map((t) => {
    const a = Math.max(0, Math.min(d, t.end ? d - t.from : t.from)), b = Math.max(0, Math.min(d, t.end ? d - t.to : t.to));
    return [Math.min(a, b), Math.max(a, b)];
  }).filter(([a, b]) => b - a >= 0.05);
}
function editFields(c, withPlayer) {
  const e = c.edit || {};
  return `<div class="edit-fields" data-cid="${esc(c.id)}">
    <label class="ef">Start <input type="number" class="e-start" min="0" step="${tstep()}" value="${secs(e.start)}"> s</label>
    <label class="ef">End <input type="number" class="e-end" min="0" step="${tstep()}" max="${secs(c.duration)}" value="${secs(Number(e.end) > 0 ? e.end : c.duration)}"> s <span class="muted" style="font-size:var(--size-tiny)">of ${secs(c.duration)}</span></label>
    ${withPlayer ? `<button type="button" class="ghost small icon-only e-from" data-k="start" data-tip="Start here: where the clip's player is now" aria-label="Start here">⇤</button>
      <button type="button" class="ghost small icon-only e-from" data-k="end" data-tip="End here: where the clip's player is now" aria-label="End here">⇥</button>
      <button type="button" class="ghost small e-copy" data-tip="Copy the player's time, to paste into Start or End">📋 <span class="e-now">${exactTime(0)}</span> s</button>` : ""}
    <label class="ef">Speed <select class="e-speed">${SPEEDS.map((x) => `<option value="${x}" ${Number(e.speed || 1) === x ? "selected" : ""}>${x}×</option>`).join("")}</select></label>
    <button type="button" class="tog e-mute" aria-pressed="${!!e.mute}" data-tip="${e.mute ? "Its sound is muted: press to hear it" : "Mute its sound"}" aria-label="Mute its sound">${e.mute ? "🔇" : "🔊"}</button>
    <button type="button" class="tog e-skip" aria-pressed="${!!e.skip}" data-tip="${e.skip ? "Left out of the video: press to put it back" : "Leave it out of the video"}" aria-label="Leave it out">${e.skip ? "🚫" : "🎬"}</button>
    ${Number(e.start) > 0 || (Number(e.end) > 0 && Number(e.end) < Number(c.duration) - 0.05) || (e.speed && Number(e.speed) !== 1) || e.mute || e.skip || (e.cuts || []).length ? `<button type="button" class="ghost small icon-only e-reset" data-tip="Reset: the whole clip, normal speed, with sound" aria-label="Reset">↺</button>` : ""}
    <div class="e-cuts">${(e.cuts || []).map((k) => cutRow(k.from, k.to)).join("")}
      <button type="button" class="ghost small e-cut" data-tip="Cut a part out: first the times the site's watermark shows (Defaults → Cuts), then${withPlayer ? " one where the clip's player is" : " one more"}">✂ Cut a part</button></div>
    <span class="muted e-len" style="font-size:var(--size-small)">${e.skip ? "not in the video" : `${secs(editLength(c))} s in the video`}</span>
  </div>`;
}
function wireEditFields(box, r, c, i) {
  if (!box) return;
  const base = `reels/${r.id}/clips/${c.id}`;
  const read = () => {
    const e = { start: Number($(".e-start", box).value) || 0, end: Number($(".e-end", box).value) || 0, speed: Number($(".e-speed", box).value) || 1,
      mute: $(".e-mute", box).getAttribute("aria-pressed") === "true", skip: $(".e-skip", box).getAttribute("aria-pressed") === "true",
      cuts: $$(".cut-row", box).map((k) => ({ from: Number($(".k-from", k).value) || 0, to: Number($(".k-to", k).value) || 0 })).filter((k) => k.to > k.from) };
    if (!e.cuts.length) delete e.cuts;
    if (!e.mute) delete e.mute;
    if (!e.skip) delete e.skip;
    return e;
  };
  const send = (body, label) => editStep(label, base, body, { edit: c.edit ?? null }, pagePath(), false).catch(() => {});
  $$(".tog", box).forEach((t) => t.addEventListener("click", () => {   // the toggles flip, then send like the other fields
    t.setAttribute("aria-pressed", String(t.getAttribute("aria-pressed") !== "true"));
    send({ edit: read() }, `${t.classList.contains("e-mute") ? "Muted or unmuted" : "Left out or put back"} clip ${i + 1} of “${short(r.title)}”`);
  }));
  $$("input, select", box).forEach((x) => x.addEventListener("change", () => send({ edit: read() }, `Edited clip ${i + 1} of “${short(r.title)}” (${x.closest(".ef")?.textContent.trim().split(/\s/)[0] || "trim"})`)));
  $(".e-cut", box).onclick = () => {   // the watermark's times not cut yet; when they all are, one second from where the player is
    const e = read(), missing = markWindows(reelProject(r), c).filter(([a, b]) => !(b <= e.start + 0.05 || a >= (e.end || Infinity) - 0.05
      || (e.cuts || []).some((k) => k.from <= a + 0.05 && k.to >= b - 0.05)));
    const v = $("video", box.closest(".clip, .re-clip") || document), at = v ? v.currentTime : (Number(c.duration) || 2) / 2;
    const add = missing.length ? missing : [[at, Math.min(Number(c.duration) || at + 1, at + 1)]];
    add.forEach(([a, b]) => $(".e-cut", box).insertAdjacentHTML("beforebegin", cutRow(a, b)));
    send({ edit: read() }, missing.length ? `Cut the watermark's times out of clip ${i + 1} of “${short(r.title)}”` : `Cut a part out of clip ${i + 1} of “${short(r.title)}”`);
  };
  box.addEventListener("click", (ev) => { if (ev.target.closest(".k-del")) { ev.target.closest(".cut-row").remove(); send({ edit: read() }, `Kept a part of clip ${i + 1} of “${short(r.title)}” again`); } });
  $(".e-reset", box)?.addEventListener("click", () => send({ edit: null }, `Reset clip ${i + 1}'s trim and speed in “${short(r.title)}”`));
  const player = () => $("video", box.closest(".clip, .re-clip") || document);
  const tick = () => { const v = player(); if ($(".e-now", box)) $(".e-now", box).textContent = exactTime(v ? v.currentTime : 0); };
  box.closest(".clip, .re-clip")?.addEventListener("timeupdate", tick, true);   // the clip's player, once loaded
  $(".e-copy", box)?.addEventListener("click", () => {
    const v = player();
    if (!v) return toast("Load the clip's video and play it to the moment first.");
    const t = exactTime(v.currentTime);   // to the millisecond
    copyToast(t, `Copied ${t} s: paste it into Start or End`);
  });
  $$(".e-from", box).forEach((b) => b.onclick = () => {
    const v = $("video", b.closest(".clip, .re-clip") || document);
    if (!v) return toast("Load the clip's video and play it to the moment first.");
    $(b.dataset.k === "start" ? ".e-start" : ".e-end", box).value = exactTime(v.currentTime);
    send({ edit: read() }, `Set clip ${i + 1}'s ${b.dataset.k} in “${short(r.title)}”`);
  });
}

// ------------------------------------------------------------ Reel: a video, laid out like an editor
// Top: title, phase and the main action. Left: the script, like a writing desk. Middle: the monitor (the picked clip
// with its crop, or the finished video). Right: the inspector, in tabs. Bottom: the scene board, one card per clip in
// order (drag to reorder, click to pick), then the finished video.
// The editor: the monitor and the picked clip's panel on top; below, the video's own things as tabs: Scenes (the board,
// to pick and reorder), Script, Setup (was Voice & style), Branding (crop & watermark, captions, thumbnail), Components
// (sound, story) and Publish. Their sections fold, closed at first; the ones you open stay open (KEEP_OPEN).
const RE = { reel: "", sel: "", btab: "scenes" };
const RE_TABS = [["scenes", "Clips editor"], ["script", "Script"], ["style", "Setup"], ["look", "Branding"], ["parts", "Components"], ["publish", "Publish"]];
const exactTime = (t) => Number(t || 0).toFixed(3);   // copied and shown to the millisecond
const clipLabel = (c, i) => c.name || `Clip ${i + 1}`;
function sceneCard(c, i, r) {
  const len = c.file ? editLength(c) : 0;
  return `<button type="button" class="rb-card st-${esc(c.status)} ${RE.sel === c.id ? "on" : ""} ${c.edit?.skip ? "skipped" : ""}" data-pick="${esc(c.id)}" draggable="true"
      data-tip="${esc(clipLabel(c, i) + (c.prompt ? ": " + c.prompt : ""))}">
    <span class="rb-thumb">${c.file && c.status !== "processing" ? `<video data-src="/${esc(c.file)}#t=0.5" muted preload="none" playsinline></video>` : `<span class="rb-empty">${c.status === "waiting" ? "⏳" : c.status === "processing" ? "…" : "＋"}</span>`}</span>
    <span class="rb-n">${i + 1}</span>${(() => { const rv = reviewsOf(r, c.id), o = rv.filter((x) => x.status === "open").length, k = rv.filter((x) => x.status === "picked").length;   // (2026-12-09) reviews waiting on this scene
      return o || k ? `<span class="rb-rv ${o ? "open" : "picked"}" data-tip="${o} to do, ${k} picked by the agent: see its Reviews tab">💬 ${o || k}</span>` : ""; })()}
    <span class="rb-name">${esc(clipLabel(c, i))}</span>
    <span class="rb-sub">${c.rendering ? "making on this Mac…" : c.edit?.skip ? "left out" : c.file ? `${secs(len)} s` : esc(c.status === "waiting" ? "waiting" : c.prompt ? short(c.prompt, 26) : "no idea yet")}</span>
  </button>`;
}

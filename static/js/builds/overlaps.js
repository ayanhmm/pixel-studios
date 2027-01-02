// ---- Overlaps (2026-12-01): characters (and things placed by hand) that cover each other by mistake. Compile draws
// each scene off screen, still at the moment everyone is in (its hold), measures where each one really is, and counts
// only what its picture really covers (its measured footprint: the drawing as it stands; a rigged one's reach, as far
// as a swung sword goes, isn't counted: a sword passing over someone in a fight isn't two people standing in each
// other, and counting it pushed fighters out of the frame, 2026-12-01). A cast member or layer marked overlap_ok is left out (a crowd in rows, a thing held). The import check
// estimates the same in the studio (Overlaps.java).
function picFootprint(r, url) {   // [x, y, w, h, ar] of what a scene's picture covers (parts of it)
  const u = typeof url === "object" ? url?.url : url;
  let im = fitImg(String(u || ""));
  if (!im) { const card = cardsOf(r).images.find((x) => picOf(r, x.id)?.url === u); if (card?.library) im = imageOf(card.library); }
  const f = im?.fit || (u && FIT[fitKey(u)] && !(FIT[fitKey(u)] instanceof Promise) ? FIT[fitKey(u)] : null);
  return f ? [f.x, f.y, f.w, f.h, f.ar] : [0, 0, 1, 1, 0];
}
// Where a character's picture really is in a drawn scene: {key, name, x0, y0, x1, y1} in the stage's pixels.
function charBox(r, c, parts, el, i, S0) {
  const R = el.getBoundingClientRect(), fp = picFootprint(r, parts.content.chars?.[i]), ar = fp[4] > 0 ? fp[4] : 0.5;
  const pic = el.querySelector(".rig, img"), flip = /scaleX\(-1\)/.test(pic?.getAttribute("style") || "");
  const dh = ar <= R.width / R.height ? R.height : R.width / ar, dw = ar <= R.width / R.height ? R.height * ar : R.width, left = R.left + (R.width - dw) / 2, top = R.bottom - dh;
  const fx = flip ? 1 - fp[0] - fp[2] : fp[0];
  return { key: `characters.${i}`, name: picOf(r, (c.images?.characters || [])[i])?.name || `character ${i + 1}`, x0: left + fx * dw - S0.left, y0: top + fp[1] * dh - S0.top, x1: left + (fx + fp[2]) * dw - S0.left, y1: top + (fp[1] + fp[3]) * dh - S0.top };
}
// look (optional): told the drawn stage and its box before it goes, to measure more of the same drawing
async function sceneOverlaps(r, c, look = null) {
  const parts = sceneParts(r, c);
  if (!parts) return [];
  const chars = await svgChars(parts.content.chars || []), things = await svgChars(parts.content.things || []);
  await fitsReady([...(parts.content.chars || []), ...(parts.content.things || [])]);
  const doc = sceneDoc(parts.slots, parts.settings, { ...parts.content, chars, things }, { duration: parts.duration });
  const stage = Object.assign(document.createElement("div"), { className: "tp-stage" });
  stage.style.cssText = "position:fixed;left:-9999px;top:0;width:360px;height:640px;visibility:hidden;pointer-events:none";
  stage.innerHTML = doc.html;
  document.body.appendChild(stage);
  try {
    const hold = doc.hold || parts.duration / 2;
    stage.querySelectorAll("*").forEach((el) => {   // every animation at the moment everyone is in
      const cs = getComputedStyle(el);
      if (!cs.animationName || cs.animationName === "none") return;
      el.style.animationDelay = cs.animationDelay.split(",").map((d) => `${parseFloat(d) - hold}s`).join(",");
      el.style.animationPlayState = "paused";
    });
    const S0 = stage.getBoundingClientRect(), W = S0.width, H = S0.height;
    const cast = parts.settings.cast || {}, LY = c.images?.layers || {}, boxes = [];
    stage.querySelectorAll(".c").forEach((el) => {
      const i = Number([...el.classList].find((k) => /^c\d+$/.test(k))?.slice(1)), key = `characters.${i}`;
      if (!Number.isInteger(i) || cast.characters?.[i]?.overlap_ok || LY[key]?.overlap_ok || LY[key]?.hide) return;
      boxes.push(charBox(r, c, parts, el, i, S0));
    });
    stage.querySelectorAll(".th").forEach((el) => {   // things placed by hand (the rest are spread by their block, which keeps them apart)
      const i = Number([...el.classList].find((k) => /^t\d+$/.test(k))?.slice(1)), key = `things.${i}`, it = cast.things?.items?.[i] || {};
      if (!Number.isInteger(i) || it.overlap_ok || LY[key]?.overlap_ok || LY[key]?.hide) return;
      if (!(Number.isFinite(LY[key]?.x) || Number.isFinite(it.x))) return;
      const R = el.getBoundingClientRect();
      boxes.push({ key, name: picOf(r, (c.images?.things || [])[i])?.name || `thing ${i + 1}`, x0: R.left - S0.left, y0: R.top - S0.top, x1: R.right - S0.left, y1: R.bottom - S0.top });
    });
    if (look) await look(stage, S0);   // (2026-12-14) the finished-video checks measure the same drawing (video-checks.js)
    const out = [];
    for (let a = 0; a < boxes.length; a++) for (let b = a + 1; b < boxes.length; b++) {
      const A = boxes[a], B = boxes[b], ox = Math.min(A.x1, B.x1) - Math.max(A.x0, B.x0), oy = Math.min(A.y1, B.y1) - Math.max(A.y0, B.y0);
      if (ox <= 0 || oy <= 0.15 * Math.min(A.y1 - A.y0, B.y1 - B.y0)) continue;
      const across = Math.round(ox / W * 1000) / 10;
      if (across >= warnLimit("overlapping", "min_across", 1.5)) out.push({ a: A.key, b: B.key, a_name: A.name, b_name: B.name, across });
    }
    return out;
  } finally { stage.remove(); }
}
// Stops a Compile while it's getting ready (cancelled, or a step failed): the studio and the page say so.
async function stopPreparing(state, error = "") {
  const rid = COMPILE.rid, stuck = COMPILE.stuck;
  COMPILE.local = ""; COMPILE.stuck = ""; clearInterval(COMPILE.beat);
  if (stuck) {   // failed by the studio as stuck: it already says why (no "cancelled" over it)
    COMPILE.p = { ...(COMPILE.p || {}), state: "failed", now: stuck, error: stuck };
    errorBox(stuck); render(); buildsPoll(); return;
  }
  COMPILE.p = { ...(COMPILE.p || {}), state, now: state === "cancelled" ? "Cancelled: the scenes made so far are kept" : error, error: error || undefined };
  await prepSay(rid, { state, error, steps: COMPILE.p?.steps || [] });
  if (state === "failed") errorBox(error);
  render(); buildsPoll();
}
// Asks before compiling when something would be missing; resolves true to go on.
// The video's warnings (2026-12-01; they used to be asked at Compile): scenes left out or made without something, a
// picture or BG element that isn't the video's or project's (not shown), characters and things covering each other, a
// camera moment that wasn't there. Measured as the scenes are drawn; kept per scene until it changes.
const WARN_CACHE = {};
// (2026-12-14) with the video's "Check the video" on (or force, for Auto-pilot), also words cut off, too small or over a
// face (video-checks.js), and what the studio measured in the compiled video
// (2026-12-29) sorted by what the owner turned off (builds/video-alerts.js): reelAlerts gives {on, off}, reelWarnings what is on.
const reelWarnings = async (r, opts) => (await reelAlerts(r, opts)).on;
// (2027-01-01) The warnings that need no drawing (left out, camera, voice, a missing file, missing pictures, pictures that aren't
// the video's…) are the studio's (videos/VideoWarnings.java, words in configs/lists/warnings/): taken from it and shown in
// the same places as before. The page measures only what needs the scenes drawn, with the words of the same list (warnText).
const SERVER_EARLY = ["left-out-site", "left-out-no-template", "camera", "voice-missing", "left-out-made-missing", "left-out-file-missing", "voice-stale"];
const SERVER_PICS = ["missing-pictures", "not-own-pictures"];
const SERVER_LATE = ["picture-warning", "movement-cant-play", "dialogue-delivery", "dragging-scene"];
async function reelAlerts(r, { force = false } = {}) {
  const site = siteOf(reelProject(r)?.site), out = [], checks = force || videoChecksOn(r);
  await sendSceneBeats(r);   // (2027-01-02) first, the scenes the studio hasn't measured as they are now (the Dragging scene alert)
  const whole = await fetch(`/api/reels/${encodeURIComponent(r.id)}/warnings`).then((x) => x.json()).catch(() => null);
  const mine = (w, off) => ({ scene: w.scene, kind: w.kind, text: w.text, clip: w.scene_id || "", ...(off ? { _off: true } : {}) });
  const server = (id, alerts) => [...(whole?.warnings || []).filter((w) => w.scene_id === id && alerts.includes(w.alert)).map((w) => mine(w, false)),
    ...(whole?.off || []).filter((w) => w.scene_id === id && alerts.includes(w.alert)).map((w) => mine(w, true))];
  for (const [i, c] of (r.clips || []).entries()) {
    if (c.edit?.skip) continue;
    const label = clipLabel(c, i);
    const W = (kind, text) => ({ scene: label, kind, text, clip: c.id });
    const early = server(c.id, SERVER_EARLY).map((w) => ({ ...w, scene: label }));
    if (!clipMaker(c, site).here) { out.push(...early); continue; }
    const parts = sceneParts(r, c);
    out.push(...early);
    if (!parts) continue;
    // (2026-12-30) moments timed to a named mark that the scene no longer has (an add-on's beats taken off): they fall back to the
    // scene's start, as the player and Compile do (time-marks.js), and each is named here
    sceneMissingMarks(parts, c.time_marks).forEach((m) => out.push(W(warnName("missing-mark"), warnText("missing-mark", { mark: m.label }))));
    out.push(...server(c.id, SERVER_PICS).map((w) => ({ ...w, scene: label })));
    const sig = sceneSig(parts) + (checks ? "+checks" : ""), hit = WARN_CACHE[c.id];
    if (hit?.sig === sig) { out.push(...hit.list); continue; }
    const list = [];
    const tpl = tplOf(c.template_effective), elsOff = (c.elements || []).filter((e) => !elementOk(r, tpl, e)).length;
    if (elsOff) list.push(W(warnName("not-own-elements"), warnText("not-own-elements", { count: elsOff }, elsOff === 1 ? "one" : "many")));
    const os = await sceneOverlaps(r, c, checks ? (stage, S0) => sceneTextChecks(r, c, parts, stage, S0).forEach(([k, t]) => list.push(W(k, t))) : null).catch(() => []);   // characters and things covering each other by mistake (drawn and measured)
    os.forEach((o) => list.push(W(warnName("overlapping"), warnText("overlapping", o))));
    if (checks) (await sceneFraming(r, c, parts).catch(() => [])).forEach((x) => list.push(W(warnName("cut-off-by-frame"), framingText(x))));   // (2026-12-24) framing.js
    WARN_CACHE[c.id] = { sig, list };
    out.push(...list);
  }
  out.push(...await finishedWarnings(r, { force }).catch(() => []));
  // (2026-12-15) the warnings about the whole video come from the studio (no cover, no covers: the cover maker's), and
  // (2026-12-18) the warnings of the pictures its scenes show (a rigged character with no eyes…), from the same place
  const said = (w, list) => {
    const i = w.scene_id ? (r.clips || []).findIndex((c) => c.id === w.scene_id) : -1;
    if (!w.scene_id || (i >= 0 && (w.own || SERVER_LATE.includes(w.alert)))) list.push({ scene: i >= 0 ? clipLabel(r.clips[i], i) : w.scene, kind: w.kind, text: w.text, clip: w.scene_id || "", ...(w.own ? { own: w.id } : {}), ...(w.fix ? { fix: w.fix } : {}) });
  };
  const own = [], muted = [], al = r.alerts || {}, isOff = (w) => w._off ?? (al.all_off || (al.off || []).includes(videoAlertKey(w)));
  (whole?.warnings || []).forEach((w) => said(w, w.own ? own : out));
  (whole?.off || []).forEach((w) => said(w, muted));
  const bare = ({ _off, ...w }) => w;
  return { on: [...out.filter((w) => !isOff(w)).map(bare), ...own], off: [...out.filter(isOff).map(bare), ...muted] };
}
const ordinal = (n) => `${n}${n % 100 >= 11 && n % 100 <= 13 ? "th" : ({ 1: "st", 2: "nd", 3: "rd" })[n % 10] || "th"}`;
// Follows a video's build until it's done, failed or cancelled, drawing its progress on the final video.
async function watchBuild(rid, once = false) {
  clearInterval(COMPILE.timer);
  COMPILE.rid = rid;
  const draw = () => { const box = $("#compile-box"); if (box) box.outerHTML = compileBox(COMPILE.p); else if (RE.reel === rid && RE.sel === "final") render(); };
  const poll = async () => {
    const p = await fetch(`/api/reels/${encodeURIComponent(rid)}/progress`).then((x) => x.json()).catch(() => null);
    if (!p || COMPILE.rid !== rid) return;
    if (p.state === "idle") { clearInterval(COMPILE.timer); return; }
    const was = COMPILE.p?.state;
    COMPILE.p = p; draw();
    if (was !== p.state && (p.state === "stalled" || was === "stalled") && RE.reel === rid) render();   // the editor's stalled notice comes and goes
    if (!BUSY_BUILD(p.state)) {
      clearInterval(COMPILE.timer);
      if (BUSY_BUILD(was)) { if (p.state === "failed") errorBox(`The video wasn't compiled: ${p.error || "its progress says where it stopped"}`); else toast(p.state === "done" ? (p.warning ? `Compiled. ⚠ ${p.warning}` : p.stale ? "Compiled, but the video changed meanwhile: compile again for the changes" : "The video is compiled") : "Cancelled: the video is as it was"); }
      if (BUSY_BUILD(was) || once) { refresh(true); render(); }
    }
  };
  await poll();
  if (!once && BUSY_BUILD(COMPILE.p?.state)) COMPILE.timer = setInterval(poll, 700);
}
function compileBox(p) {
  const steps = p.steps || [], icon = { done: "✓", now: "…", waiting: "○", "left out": "–", failed: "✕" };
  const doneN = steps.filter((x) => x.state === "done").length, all = steps.filter((x) => x.state !== "left out").length;
  const title = { preparing: COMPILE.local === COMPILE.rid ? "Getting ready: making scenes" : "Getting ready in another page", stalled: "Stalled: its page went away", queued: p.voices_waiting ? "Waiting for its voices" : "Waiting in the build queue", running: "Compiling", failed: "Compiling stopped", cancelled: "Cancelled", done: "Compiled" }[p.state] || "Compiled";
  return `<div class="re-sec cp-box" id="compile-box"><div class="row between"><h3 class="re-h">${title}${p.state === "queued" && p.position ? ` <span class="badge waiting">${ordinal(p.position)} in line</span>` : ""}</h3>
      <span class="row" style="gap:8px"><span class="muted">${["queued", "cancelled"].includes(p.state) ? "" : `${Math.round(p.percent || 0)}%`}</span>${p.state === "stalled" ? `<button type="button" class="small cp-resume" data-tip="Go on from where it stopped, in this page (the voices and scenes already made are kept)">Resume here</button>` : ""}${BUSY_BUILD(p.state) ? `<button type="button" class="ghost small cp-cancel" data-tip="${p.state === "preparing" ? "Stop after the voice or scene being made now (what's made is kept)" : p.state === "queued" ? "Take it out of the build queue" : "Stop building: the video stays as it was"}">Cancel</button>` : ""}</span></div>
    <div class="cp-bar ${p.state}" role="progressbar" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${Math.round(p.percent || 0)}"><i style="width:${Math.max(2, Math.min(100, p.percent || 0))}%"></i></div>
    <div class="${p.state === "failed" ? "err" : "muted"} cp-now" style="font-size:var(--size-small);margin-top:6px">${esc(p.error || p.now || "")}${all ? ` · ${doneN} of ${all} steps done` : ""}</div>
    ${p.warning ? `<div class="err cp-warn" style="font-size:var(--size-small);margin-top:4px">⚠ ${esc(p.warning)}</div>` : ""}
    ${steps.length ? `<details class="cp-details" ${COMPILE.open ? "open" : ""}><summary>Details</summary><ol class="cp-steps">${steps.map((x) => `<li class="cp-${esc(x.state.replace(" ", "-"))}"><span class="cp-ic">${icon[x.state] || "○"}</span><span><b>${esc(x.label)}</b>${x.detail ? `<span class="muted"> · ${esc(x.state === "left out" ? x.detail : x.state === "done" ? "done" : x.detail)}</span>` : ""}</span></li>`).join("")}</ol></details>` : ""}</div>`;
}
// (code review 2026-12-08 #46) Details open or shut is remembered however the box was drawn (every step draws it again)
document.addEventListener("toggle", (e) => { if (e.target.matches?.("#compile-box .cp-details")) COMPILE.open = e.target.open; }, true);
// Cancel on the final video's progress (however the box was drawn)
document.addEventListener("click", async (e) => {
  const b = e.target.closest("#compile-box .cp-cancel");
  if (!b) return;
  b.disabled = true; b.textContent = "Cancelling…";
  if (COMPILE.p?.state === "preparing" && COMPILE.local === COMPILE.rid) { COMPILE.stop = true; return; }   // this page is getting it ready: it stops after the voice or scene being made
  await call("DELETE", `builds/${COMPILE.rid}`).catch(() => null);   // the build queue, another page's, or a stalled one
  buildsPoll();
});
document.addEventListener("click", (e) => {   // Resume a stalled Compile in this page
  if (!e.target.closest("#compile-box .cp-resume")) return;
  const r = reelOf(COMPILE.rid);
  if (r) compileVideo(r, true);
});

// ---- The build queue in the top bar: ⏳ with how many are building and waiting, shown only while there are some;
// a click lists them (each with its place, how far it is, a link to it and Cancel).
const BUILDS = { jobs: [], timer: 0 };
async function buildsPoll() {
  const d = await fetch("/api/builds").then((x) => x.json()).catch(() => null);
  if (!d) return;
  const sceneJobs = (js) => js.filter((j) => j.kind === "scene" && j.video === view.reelId).map((j) => j.clip).sort().join();   // not sceneSig: that name is the scene signature (code review 2026-12-08 #51)
  const before = sceneJobs(BUILDS.jobs);
  BUILDS.jobs = d.jobs || [];
  BUILDS.failed = d.failed || [];
  if (view.reelId && sceneJobs(BUILDS.jobs) !== before && !document.activeElement?.matches?.("input, textarea, [contenteditable]")) refresh(true);   // (2026-12-08) its scenes' Cancel build shows and goes
  const b = $("#btn-builds"), n = BUILDS.jobs.length, building = BUILDS.jobs.filter((j) => j.state === "building" || j.state === "preparing").length;
  b.hidden = !n;
  $(".builds-n", b).innerHTML = [building && `Building ${building}`, n - building && `${n - building} waiting`].filter(Boolean).map((t) => `<span>${t}</span>`).join(" ");   // a line each: the left menu is narrow
  clearTimeout(BUILDS.timer);
  BUILDS.timer = setTimeout(buildsPoll, n || view.page === "compiling" ? 1500 : 8000);
  if ($("#modal").open && $("#modal-body .bq-list")) queueRedraw($("#modal-body .bq-list"), compilingList());
  if (view.page === "compiling" && $("#main .cq-list")) {
    queueRedraw($("#main .cq-list"), compilingPart());
  }
}
$("#btn-builds").addEventListener("click", () => {   // (2026-12-27) its rows are the Compiling page's (compilingList): one look, one Cancel
  modal(`<div class="row bq-head"><h2>Build queue</h2>${help("clips-editor.build-queue")}</div>
    <div class="cq-list bq-list">${compilingList()}</div><div class="row window-buttons"><button type="button" class="ghost bq-all">Open the Compiling page</button><button value="cancel" formnovalidate>Close</button></div>`, () => {}, { nodirty: true });
  $("#modal-body .bq-all").onclick = () => { $("#modal").close(); go("compiling"); };
  $("#modal-body .bq-list").addEventListener("click", (e) => { if (e.target.closest("a, .cq-resume")) $("#modal").close(); });   // it goes to that video's page
});
buildsPoll();


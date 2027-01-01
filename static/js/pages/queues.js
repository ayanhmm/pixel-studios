// ---- (2026-12-29) Waiting lines of work, one per connection (GET /api/queues). On the Compiling page's Ongoing tab, under
// the build queue: a box per connection, grouped by where it works ("On this Mac, one at a time": everything here takes
// its turn with voices, scenes and builds; "Online, can run at the same time"); each with its state and Pause or Resume,
// and its jobs (picture, video, state, rough time left once past runs say how long one takes) with a menu: Move to front,
// Skip, Open the video. On the Failed tab: each failed job's reason and Try again. A video's picture cards say where
// theirs stands (waiting, being made, ready for your OK, failed), and a ready one opens large with Use it and Paint again.
// The Videos icon in the left menu has a small mark while a line works.
let QUEUES = { queues: [], failed: [], busy: false };

async function queuesPoll() {
  const d = await fetch("/api/queues").then((x) => x.ok ? x.json() : null).catch(() => null);
  clearTimeout(queuesPoll.timer);
  queuesPoll.timer = setTimeout(queuesPoll, QUEUES.busy || view.page === "compiling" || view.reelId ? 1500 : 8000);
  if (!d) return;
  const mine = (q) => view.reelId ? JSON.stringify([...q.queues.flatMap((l) => l.jobs), ...q.failed].filter((j) => j.of === view.reelId || j.of === reelOf(view.reelId)?.project).map((j) => [j.id, j.state])) : "";
  const before = mine(QUEUES);
  QUEUES = { queues: d.queues || [], failed: d.failed || [], busy: !!d.busy };
  queueMark();
  if (view.page === "compiling" && $("#main .cq-list")) queueRedraw($("#main .cq-list"), compilingPart());
  if (view.reelId && mine(QUEUES) !== before && !document.activeElement?.matches?.("input, textarea, select, [contenteditable]")) refresh(true);   // its cards' states
}
/** The Videos icon's small mark while a line works (no number); the mark doesn't move when motion is reduced (CSS). */
function queueMark() {
  const a = $('#rail-nav [data-nav="all"]');
  if (!a) return;
  a.classList.toggle("q-working", QUEUES.busy);
  a.setAttribute("aria-label", QUEUES.busy ? "Videos (pictures are being got)" : "Videos");
}

/** What the Compiling page's open tab shows. */
function compilingPart() {
  if (COMPILING_TAB !== "failed") return ongoingList();
  return QUEUES.failed.length && !(BUILDS.failed || []).length ? queueFailedList() : failedList() + queueFailedList();
}
function ongoingList() {
  if (!QUEUES.queues.length) return compilingList();
  const mac = QUEUES.queues.filter((l) => l.where !== "online"), online = QUEUES.queues.filter((l) => l.where === "online");
  const group = (title, tip, ls) => ls.length ? `<div class="q-group"><div class="row" style="gap:6px"><h3 class="q-group-h">${title}</h3>${help(tip)}</div>${ls.map(queueBox).join("")}</div>` : "";
  return (BUILDS.jobs.length ? compilingList() : "")
    + group("On this Mac, one at a time", "pages.compiling.on-this-mac", mac)
    + group("Online, can run at the same time", "pages.compiling.online", online);
}
function queueBox(l) {
  const running = l.jobs.find((j) => j.state === "running"), waiting = l.jobs.find((j) => j.state === "waiting");
  const state = running ? "Working" : waiting ? (waiting.reason || "Waiting for its turn") : l.paused ? "Paused" : "Waiting";
  const avg = l.runs ? l.took_ms / l.runs : 0;
  return `<section class="q-box ${l.paused ? "paused" : ""}" aria-label="${esc(l.name || l.id)}"><div class="row between q-head"><div class="row" style="gap:8px;min-width:0"><b class="q-name">${esc(l.name || l.id)}</b>
      <span class="badge ${running ? "ready" : l.paused ? "" : "waiting"}">${esc(l.paused && running ? "Paused after this one" : state)}</span></div>
    <button type="button" class="ghost small q-pause" data-q="${esc(l.id)}" data-focus-key="pause-${esc(l.id)}" data-tip="${l.paused ? "Start this line again" : "Start nothing new in this line (the one working now finishes); it stays paused until you resume it, also after a restart"}">${l.paused ? "Resume" : "Pause"}</button></div>
    ${queueTimes(l)}${l.jobs.map((j, i) => queueJob(j, i, avg)).join("")}</section>`;
}
/** (2027-01-01) A line's count and times: how many it made since it was last empty, when the next one goes (the connection's
 * per-minute limit), and when it carries on after a daily limit, in his own time. */
function queueTimes(l) {
  const at = (ms) => new Date(ms).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
  const bits = [l.asked ? `${l.done || 0} of ${l.asked} done` : "",
    l.resume_ms ? `daily limit reached: carries on at ${at(l.resume_ms)}` : "",
    l.next_at_ms && !l.resume_ms && l.jobs.length ? `next at ${at(l.next_at_ms)}` : ""].filter(Boolean);
  return bits.length ? `<div class="muted q-times">${esc(bits.join(" · "))}</div>` : "";
}
function queueJob(j, i, avg) {
  const r = reelOf(j.of), p = projectOf(r?.project || j.of), on = j.state === "running";
  const left = avg ? Math.max(0, avg * (i + 1) - (on && j.started_ms ? Date.now() - j.started_ms : 0)) : 0;
  const leftText = !avg ? "" : left < 60000 ? "under a minute left" : `about ${Math.round(left / 60000)} min left`;
  return `<div class="cq-job q-job ${on ? "on" : ""}">${avatar(p, 28)}
    <div class="grow"><span class="cq-title">${esc(j.name || "A picture")}</span>
      <div class="row cq-about"><span class="badge ${on ? "ready" : "waiting"}">${on ? "being made" : j.state === "waiting" ? esc(j.reason || "waiting its turn") : i === 0 ? "next" : `${ordinal(i + 1)} in line`}</span><span class="cq-what">${esc(r?.title || p?.name || j.title || "")}</span>${leftText ? `<span class="cq-what">${leftText}</span>` : ""}</div></div>
    <details class="q-menu" data-job="${esc(j.id)}"><summary class="ghost-btn small icon-only" aria-label="More for ${esc(j.name || "this picture")}" data-tip="Move to front, skip or open its video">⋯</summary><div class="q-menu-list">
      ${on ? "" : `<button type="button" class="ghost small q-act" data-act="front" data-job="${esc(j.id)}">Move to front</button>`}
      <button type="button" class="ghost small q-act" data-act="skip" data-job="${esc(j.id)}" data-tip="${on ? "It finishes, and nothing of it is kept" : "Take it out of the line"}">Skip</button>
      ${j.link ? `<a class="ghost-btn small" href="${esc(j.link)}">Open the video</a>` : ""}</div></details></div>`;
}
function queueFailedList() {
  return QUEUES.failed.map((j) => { const r = reelOf(j.of), p = projectOf(r?.project || j.of); return `<div class="cq-job failed">${avatar(p, 32)}
    <div class="grow"><div class="row" style="gap:8px"><b>${esc(j.name || "A picture")}</b><span class="badge error">failed</span><span class="cq-what">${esc(r?.title || p?.name || j.title || "")}</span></div>
      <div class="muted err" style="font-size:var(--size-small);margin-top:2px">${esc(j.reason || "No reason was given.")}</div></div>
    <span class="row" style="gap:6px"><button type="button" class="small q-act" data-act="retry" data-job="${esc(j.id)}" data-focus-key="retry-${esc(j.id)}">Try again</button>${j.link ? `<a class="ghost-btn small" href="${esc(j.link)}">Open</a>` : ""}
      <button type="button" class="ghost small q-act" data-act="skip" data-job="${esc(j.id)}" data-tip="Take it off this list" aria-label="Take ${esc(j.name || "it")} off this list">✕</button></span></div>`; }).join("");
}
document.addEventListener("click", async (e) => {   // Pause / Resume, and a job's Move to front, Skip, Try again
  const pz = e.target.closest(".q-pause");
  if (pz) { pz.disabled = true; await call("POST", `queues/${encodeURIComponent(pz.dataset.q)}/${pz.textContent === "Resume" ? "resume" : "pause"}`).catch(() => null); return queuesPoll(); }
  const a = e.target.closest(".q-act");
  if (!a) return;
  a.disabled = true;
  await call("POST", `queues/jobs/${encodeURIComponent(a.dataset.job)}/${a.dataset.act}`).catch(() => null);
  queuesPoll();
});

// ---- A picture card's state in its line (cardsPanel, images only)
/** The card's job (waiting or failed), as the line has it. */
function cardJob(x, opts) {
  const id = opts.reelId ? `pic-r-${opts.reelId}-${x.id}` : opts.projectId ? `pic-p-${opts.projectId}-${x.id}` : "";
  return id && (QUEUES.queues.flatMap((l) => l.jobs).find((j) => j.id === id) || QUEUES.failed.find((j) => j.id === id));
}
function cardQueueBadge(x, opts) {
  if (!x.gen) return "";
  const j = cardJob(x, opts), ready = x.gen.pending;
  if (ready) return `<button type="button" class="badge ready sc-ready" data-tip="A picture was got for it: look at it, then use it or get another">ready for your OK</button>`;
  if (!j) return "";
  return j.state === "failed" ? `<span class="badge error sc-qstate" data-tip="${esc(j.reason || "")}">failed</span>`
    : `<span class="badge waiting sc-qstate" data-tip="${esc(j.reason || "In its connection's line: see Compiling")}">${j.state === "running" ? "being made" : "waiting"}</span>`;
}
/** The ready picture, large, with Use it and Paint again (Search again for an online library). path: reels/<rid>/images… */
function cardReady(path, x) {
  const pd = x.gen?.pending;
  if (!pd) return;
  const online = (S.generators || []).find((g) => g.id === x.gen.via)?.kind === "search";
  modal(`<h2>A picture for “${esc(x.name)}”</h2><div class="muted" style="font-size:var(--size-note)">From “${esc(short(x.gen.prompt, 80))}”${pd.passed === false ? ": none passed its score, so the last one was kept" : ""}. It's in your Catalog either way.</div>
    <img class="q-ready-pic" src="/user-data/${esc(pd.file)}" alt="The picture got for ${esc(x.name)}">
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="ghost q-again">${online ? "Search again" : "Paint again"}</button><button value="save">Use it</button></div>`,
  async () => {
    const d = await call("POST", `${path}/${x.id}/use-picture`).catch(() => null);
    if (!d) return false;
    toast(`“${x.name}” now has ${d.name}`);
  });
  $("#modal-body .q-again").onclick = async () => {
    const d = await call("POST", `${path}/${x.id}/get-again`).catch(() => null);
    if (!d) return;
    MODAL.dirty = false; $("#modal").close();
    toast(`“${x.name}” is back in line`);
    queuesPoll();
  };
}
/** Get missing pictures (a video's Images): each card due a picture goes in its connection's line. */
async function queueMissing(rid) {
  const d = await call("POST", `reels/${rid}/queue-missing`).catch(() => null);
  if (!d) return;
  const n = d.queued.length, bad = d.refused[0];
  toast(n ? `${n === 1 ? `“${d.queued[0].name}” is` : "The missing pictures are"} in line: the Compiling page shows how they're doing` : bad ? `“${bad.name}”: ${bad.error}` : "No picture is missing.");
  queuesPoll();
}
queuesPoll();

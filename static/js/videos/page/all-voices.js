// ---- (2027-01-01) Make all voices, on a video's Timeline tools. It makes only the voices that are missing or out of date
// (no voice yet, marked Needs remake, its recording gone, or its words changed), each scene a job in the line of the
// connection that speaks it (Compiling → Ongoing): different connections at the same time, this Mac's models one at a time,
// online ones at the connection's limits. First the plan (scenes, lines, rough time, and the cost where the service
// charges), then Start; then a box with how far it is, Pause, Resume and Cancel (what's made is kept). It never switches the
// voice or the model by itself: at a daily limit it offers "Pick another voice model", which opens Setup → Voice.
// Server: GET /reels/<id>/voices/plan|progress, POST /reels/<id>/voices/queue|pause|resume|cancel.
const ALLV = { rid: "", p: null, timer: 0 };
const allVoicesButton = (scriptOnly) => scriptOnly ? "" : `<button type="button" class="ghost small" id="all-voices" data-tip="Make the voices that are missing or out of date, each in its connection's line, while you keep working. You see the plan first">Make all voices</button>`;
const allvTime = (s) => s < 60 ? "under a minute" : s < 3600 ? `about ${Math.round(s / 60)} min` : `about ${Math.round(s / 360) / 10} h`;
const allvClock = (ms) => new Date(ms).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });

async function allVoicesPlan(r) {
  const d = await call("GET", `reels/${encodeURIComponent(r.id)}/voices/plan`).catch(() => null);
  if (!d) return;
  const ok = d.scenes.filter((s) => !s.error), bad = d.scenes.filter((s) => s.error);
  if (!d.scenes.length) return toast("Every scene's voice is up to date.");
  const conn = (k) => `<li><b>${esc(k.name)}:</b> ${k.scenes} scene${k.scenes === 1 ? "" : "s"}, ${k.lines} line${k.lines === 1 ? "" : "s"}, ${allvTime(k.seconds)}${k.online ? (k.per_minute ? ` at ${k.per_minute} a minute` : ", one at a time") : ", on this Mac"}${k.price ? `. Cost: ${esc(k.price)}` : k.free ? `. Free: ${esc(k.free)}` : ""}</li>`;
  modal(`<h2>Make all voices</h2>
    <p>${ok.length} scene${ok.length === 1 ? "" : "s"} need${ok.length === 1 ? "s" : ""} a voice: ${d.lines} line${d.lines === 1 ? "" : "s"} in all, ${allvTime(d.seconds)} if nothing else is waiting.</p>
    <ul class="allv-list">${d.connections.map(conn).join("")}</ul>
    <details class="allv-scenes"><summary>Which scenes</summary><ul>${ok.map((s) => `<li>${esc(s.name)}: ${esc(s.why)}</li>`).join("")}</ul></details>
    ${bad.length ? `<p class="err allv-bad">${bad.map((s) => `${esc(s.name)}: ${esc(s.error)}`).join("<br>")}</p>` : ""}
    <p class="muted allv-note">Voices already made and up to date stay. Each connection's line runs at its limits (Connections → its card → Settings → Limits); you can keep working, and Pause or Cancel keeps what's done.</p>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button>${ok.length ? `<button value="save">Start</button>` : ""}</div>`,
  async () => {
    const q = await call("POST", `reels/${encodeURIComponent(r.id)}/voices/queue`).catch(() => null);
    if (!q) return false;
    const bad2 = q.refused[0];
    toast(q.queued.length ? `${q.queued.length} voice${q.queued.length === 1 ? " is" : "s are"} in line: this page and Compiling show how they're doing` : bad2 ? `${bad2.name}: ${bad2.error}` : "No voice is missing.");
    allVoicesWatch(r.id);
    queuesPoll();
  }, { nodirty: true });
}
/** The box under the Timeline tools while its voices are in line (and after, once, with what failed). */
function allVoicesBox(p) {
  if (!p || !p.asked) return "";
  const daily = p.queues.find((q) => q.resume_ms || (q.paused && q.reason)), next = p.queues.map((q) => q.next_at_ms).filter(Boolean).sort()[0];
  const held = p.held > 0 && !p.working && !p.waiting;
  const state = !p.left ? (p.failed ? `${p.done} made, ${p.failed} failed (Compiling → Failed says why)` : `All ${p.done} voices are made`)
    : held ? `Paused: ${p.done} of ${p.asked} made` : `${p.done} of ${p.asked} made`;
  const when = daily ? (daily.resume_ms ? `${esc(daily.name)} reached its daily limit: it carries on at ${allvClock(daily.resume_ms)} your time.` : `${esc(daily.name)} reached its daily limit and stopped: ${esc(daily.reason)}`)
    : next && p.left ? `The next one goes at ${allvClock(next)}.` : p.working ? "One is being made now." : "";
  return `<div class="re-sec allv-box" id="allv-box" aria-live="polite"><div class="row between"><b>Voices</b><span class="row" style="gap:6px">
      ${p.left ? `<button type="button" class="ghost small allv-act" data-act="${held ? "resume" : "pause"}">${held ? "Resume" : "Pause"}</button><button type="button" class="ghost small allv-act" data-act="cancel" data-tip="Take the voices still waiting out of line; the ones made stay">Cancel</button>` : `<button type="button" class="ghost small allv-act" data-act="close" aria-label="Hide this box">✕</button>`}</span></div>
    <progress max="${p.asked}" value="${p.done}" aria-label="Voices made"></progress>
    <div class="muted allv-now">${esc(state)}${when ? ` · ${when}` : ""}</div>
    ${daily ? `<div class="row allv-switch"><button type="button" class="small allv-act" data-act="switch" data-tip="Opens Setup → Voice, where you can pick another voice model for this video. Nothing is switched by itself">Pick another voice model</button></div>` : ""}</div>`;
}
async function allVoicesWatch(rid) {
  clearTimeout(ALLV.timer);
  const p = await call("GET", `reels/${encodeURIComponent(rid)}/voices/progress`).catch(() => null);
  if (view.reelId !== rid) return;
  ALLV.rid = rid; ALLV.p = p;
  const host = $("#allv-host");
  if (host) host.innerHTML = allVoicesBox(p);
  if (p && p.left) ALLV.timer = setTimeout(() => allVoicesWatch(rid), 2000);
}
document.addEventListener("click", async (e) => {
  if (e.target.closest("#all-voices")) { const r = reelOf(view.reelId); if (r) allVoicesPlan(r); return; }
  const a = e.target.closest(".allv-act");
  if (!a) return;
  const rid = view.reelId;
  if (a.dataset.act === "close") { ALLV.p = null; $("#allv-host").innerHTML = ""; return; }
  if (a.dataset.act === "switch") { RE.btab = "style"; render(); setTimeout(() => { const s = $("#su-voice"); if (s) { s.open = true; s.scrollIntoView({ block: "center" }); } }, 50); return; }
  if (a.dataset.act === "cancel" && !confirm("Take the voices still waiting out of line? The ones made stay.")) return;
  a.disabled = true;
  await call("POST", `reels/${encodeURIComponent(rid)}/voices/${a.dataset.act}`).catch(() => null);
  allVoicesWatch(rid);
  queuesPoll();
});

// ---- Compile: the video joins the build queue (one video is built at a time, in the order asked, while you keep
// working), and the editor goes to the final video, which shows where it is: waiting in line (its place, with Cancel),
// then a progress bar with what it's doing, and under Details each step: every scene (being trimmed, cropped and
// watermarked, or done, or left out), the sound and finishing, and each other format. GET /reels/<id>/progress says.
const COMPILE = { rid: "", p: null, timer: 0, open: false };
const BUSY_BUILD = (st) => st === "queued" || st === "running" || st === "preparing" || st === "stalled";
// Getting a video ready happens in the page that pressed Compile (2026-12-01): its run (one per press) says so every
// 5 s (prep "beat"), so the studio can tell when that page went away (stalled after a minute: Resume or Cancel, in the
// editor or the Compiling page). Each word to the studio carries the run; when the answer says it was cancelled (from
// another page or the Compiling page), this page stops after the voice or scene it's making.
const prepSay = async (rid, body) => {
  const p = await fetch(`/api/reels/${encodeURIComponent(rid)}/progress`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ ...body, run: COMPILE.run }) }).then((x) => x.json()).catch(() => null);
  if (p?.state === "cancelled" && COMPILE.local === rid) COMPILE.stop = true;
  if (p?.state === "failed" && p.stuck && COMPILE.local === rid) { COMPILE.stop = true; COMPILE.stuck = p.error; }   // the studio failed it as stuck (2026-12-01)
  return p;
};
// asks the studio whether it's still this run's to make (cancelled elsewhere: stop), waiting for the answer
const prepCheck = async (rid) => { if (!COMPILE.stop) await prepSay(rid, { state: "beat" }); return COMPILE.stop; };
function prepBeat(rid) {
  clearInterval(COMPILE.beat);
  COMPILE.beat = setInterval(() => { if (COMPILE.local !== rid || COMPILE.p?.state !== "preparing") { clearInterval(COMPILE.beat); return; } prepSay(rid, { state: "beat" }); }, 5000);
}
window.addEventListener("beforeunload", (e) => {   // leaving while this page gets a video ready would stall it
  if (COMPILE.local && COMPILE.p?.state === "preparing") { e.preventDefault(); e.returnValue = "Compile is getting a video ready in this page: leaving stops it (you can resume it later)."; }
});
// Before it joins the queue, Compile makes what's missing or out of date, on this Mac, for the scenes the studio makes
// (made "from a template"): a voice for a scene with words and no voice, or one marked Needs remake, or whose recording is
// gone (changed words alone keep the voice: the scene's Voice tab says so; code review 2026-12-02 #35); then the scene,
// when it isn't made or what it's drawn from changed since (pictures, morphs, template, words, subtitles, length).
// It checks first and asks when something would be missing (no template, pictures missing, a scene from a site not
// downloaded yet). Its steps show on the final video and on the Compiling page.
// The cards a video needs that have no file yet (or whose generate settings changed), generated one by one, the
// studio waiting out a search site's "too many searches". onStep(n, total, card) before each; stops at the first that
// fails. Answers {done: [names], failed: {name, why} | null}. Project cards are read again after (the page's copy).
async function generateDue(rid, due, onStep = () => {}, stopped = () => false) {
  const out = { done: [], failed: null };
  const r = REELS_FULL.get(rid) || reelOf(rid);   // (2026-12-18) a Map: [rid] was always empty
  for (let n = 0; n < due.length; n++) {
    if (stopped()) break;
    const g = due[n], gp = g.owner === "project" ? `projects/${reelProject(r)?.id}` : `reels/${rid}`;
    onStep(n, due.length, g);
    let why = "";
    const d = await call("POST", `${gp}/${g.list}/${g.id}/generate`, {}).catch((e) => { why = e?.message || "it didn't work"; return null; });
    if (!d) { out.failed = { name: g.name, why, n }; break; }
    out.done.push(g.name);
  }
  if (out.done.length && due.some((g) => g.owner === "project")) await refresh(true).catch(() => {});
  return out;
}
// (code review 2026-12-02 #6) anything that fails part-way (the studio restarting, a request failing) ends the run as
// failed with the reason, so the page isn't left "getting it ready" with Compile disabled
async function compileVideo(r0, resume = false) {
  try { await compileSteps(r0, resume); }
  catch (err) {
    const why = `Not compiled: ${err?.message || "something went wrong"}. Press Compile to try again.`;
    if (COMPILE.local === r0.id) await stopPreparing("failed", why).catch(() => { COMPILE.local = ""; render(); });
    else { toast(why); render(); }
  }
}
async function compileSteps(r0, resume) {
  const rid = r0.id;
  if (COMPILE.local === rid) { toast("This page is already getting it ready."); return; }
  COMPILE.local = rid;   // (code review 2026-12-02 #17) claimed before the first request: a double press can't start two runs
  // another page may be getting it ready, or it's in the build queue: say so (a stalled one can be resumed here: its page went away)
  const now = await fetch(`/api/reels/${encodeURIComponent(rid)}/progress`).then((x) => x.json()).catch(() => null);
  const building = now?.state === "queued" || now?.state === "running";
  if (now?.state === "preparing" || building) {
    COMPILE.local = "";
    toast(building ? "It's in the build queue or building now: wait for it, or cancel it on the Compiling page." : "Another page is getting this video ready: wait for it, or cancel it there (or on the Compiling page).");
    render(); return;
  }
  RE.sel = "final";
  COMPILE.stop = false;
  Object.assign(COMPILE, { rid, local: rid, run: Math.random().toString(36).slice(2, 10), p: { state: "preparing", percent: 0, now: resume ? "Resuming: checking what's left…" : "Checking the scenes…", steps: [] } });
  const first = await prepSay(rid, { state: "preparing", now: COMPILE.p.now, percent: 0, steps: [] });
  if (first?.error) { COMPILE.local = ""; COMPILE.p = null; toast(first.error); render(); return; }   // the studio refused: another run has it
  prepBeat(rid);
  render();
  const fresh = async () => {
    const y = await fetch(`/api/reels/${encodeURIComponent(rid)}`);
    if (!y.ok) throw new Error(y.status === 404 ? "the video is gone" : `the studio answered ${y.status} when reading the video`);
    const x = await y.json(); keep(REELS_FULL, rid, x); return x;
  };
  let r = await fresh();
  const genDue = r.gen_due || [];   // cards it needs that have no file yet (or whose generate settings changed)
  if (genDue.length) {
    const gsteps = genDue.map((g) => ({ label: `Generate “${g.name}”`, state: "waiting", detail: `${g.owner === "project" ? "the project's" : "this video's"} ${g.list === "videos" ? "video" : "picture"}` }));
    const res = await generateDue(rid, genDue, (n) => {
      gsteps.forEach((x, m) => { if (x.state !== "failed") x.state = m < n ? "done" : m === n ? "now" : "waiting"; });
      COMPILE.p = { state: "preparing", percent: Math.round(n / (genDue.length + 1) * 30), now: `Generating “${genDue[n].name}” (${n + 1} of ${genDue.length})…`, steps: gsteps.map((x) => ({ ...x })) };
      const box = $("#compile-box"); if (box) box.outerHTML = compileBox(COMPILE.p);   // (its Details stay open or shut: COMPILE.open, kept by the listener below)
      prepSay(rid, { state: "preparing", now: COMPILE.p.now, percent: COMPILE.p.percent, steps: COMPILE.p.steps });
    }, () => COMPILE.stop);
    if (COMPILE.stop) { await stopPreparing("cancelled"); return; }
    if (res.failed) { const g = gsteps[res.failed.n]; g.state = "failed"; g.detail = res.failed.why; COMPILE.p = { ...COMPILE.p, steps: gsteps.map((x) => ({ ...x })) }; await stopPreparing("failed", `Not compiled: generating “${res.failed.name}” failed: ${res.failed.why}`); return; }
    r = await fresh();
  }
  const site = siteOf(reelProject(r)?.site), canSpeak = !scenesSilent(r) && (S.local_models || []).some((x) => x.role === "voice");
  const plan = [];   // (2026-12-01) what it would warn about is the video's ⚠ beside Import and Export, not a question here
  r.clips.forEach((c, i) => {
    if (c.edit?.skip) return;
    const label = clipLabel(c, i);
    if (!clipMaker(c, site).here) return;
    const parts = sceneParts(r, c);
    if (!parts) return;
    const voice = canSpeak && (String(c.narration || "").trim() || (c.lines || []).length) && (!c.voice || c.voice_remake || c.voice_missing);   // (2026-12-01) one it has is made again only when Needs remake is on, or its recording is gone
    const scene = voice || !sceneCurrent(r, c);
    if (voice || scene) plan.push({ id: c.id, i, label, voice, scene, why: !c.file ? "not made yet" : voice && c.voice_missing ? "its voice recording is missing" : c.file_missing ? "its video is missing" : voice && c.voice ? "its voice is marked Needs remake" : !c.rendered?.sig ? "made before the studio kept what it was made from" : "it changed since it was made" });
  });
  const steps = [];
  plan.forEach((x) => { if (x.voice) steps.push({ label: `${x.label}: voice`, state: "waiting", detail: x.why }); if (x.scene) steps.push({ label: `${x.label}: scene`, state: "waiting", detail: x.why }); });
  steps.push({ label: "Join the scenes (in the build queue)", state: "waiting", detail: `voices${installed("watermarks") ? ", music and watermarks" : " and music"}, then each other format` });
  const say = (k, now) => {
    steps.forEach((x, n) => { if (x.state === "failed") return; if (n < k) x.state = "done"; else if (n === k) x.state = "now"; });
    COMPILE.p = { state: "preparing", percent: Math.round(k / steps.length * 100), now, steps: steps.map((x) => ({ ...x })) };
    const box = $("#compile-box"); if (box) box.outerHTML = compileBox(COMPILE.p);
    prepSay(rid, { state: "preparing", now, percent: COMPILE.p.percent, steps });
  };
  let k = 0;
  const failed = [];
  for (const x of plan) {
    if (await prepCheck(rid)) { await stopPreparing("cancelled"); return; }
    if (x.voice) {
      say(k, `Making the voice of ${x.label} (${plan.indexOf(x) + 1} of ${plan.length})…`);
      const v = await call("POST", `reels/${rid}/clips/${x.id}/voice`, {}).catch(() => null);
      if (!v) { failed.push(`${x.label}: its voice`); steps[k].state = "failed"; }
      k++;
      r = await fresh();
    }
    if (await prepCheck(rid)) { await stopPreparing("cancelled"); return; }
    if (x.scene) {
      r = await fresh();   // (2026-12-24) as it is now: a change saved while earlier scenes were being made isn't left out
      const c = r.clips.find((y) => y.id === x.id);
      if (c && sceneCurrent(r, c)) { k++; continue; }   // its new voice didn't change it after all
      say(k, `Rendering ${x.label} (${plan.indexOf(x) + 1} of ${plan.length})…`);
      const d = c && await renderScene(r, c, x.i);
      if (!d) { failed.push(`${x.label}: rendering`); steps[k].state = "failed"; }
      k++;
    }
  }
  if (failed.length) { COMPILE.p = { ...COMPILE.p, steps: steps.map((x) => ({ ...x })) }; await stopPreparing("failed", `Not compiled: ${failed.join("; ")} didn't work. Try that scene's ▶ Build this scene for the reason, then Compile again.`); return; }
  say(k, "Waiting for the new scenes to be read…");
  for (let w = 0; w < 90; w++) {   // a just-made scene is still being read for a moment
    r = await fresh();
    if (!r.clips.some((x) => x.rendering || x.status === "processing")) break;
    await new Promise((ok) => setTimeout(ok, 1500));
  }
  if (await prepCheck(rid)) { await stopPreparing("cancelled"); return; }
  const run = COMPILE.run;
  COMPILE.p = { state: "queued", percent: 0, now: "Joining the build queue…", steps: [] };
  COMPILE.local = ""; clearInterval(COMPILE.beat);   // ready: the studio builds it from here (the page may go)
  render();
  await sendSfxTimes(await fresh());   // each scene's SFX, at their moments
  const q = await call("POST", `reels/${rid}/build`, { run }).catch(() => null);   // refused if this run was cancelled meanwhile
  if (!q) { await watchBuild(rid, true); return; }   // refused at once: its progress says why
  toast(q.already ? `Already in the build queue (${ordinal(q.position)})` : q.position > 1 ? `In the build queue: ${ordinal(q.position)} in line` : "Compiling");
  watchBuild(rid);
  buildsPoll();
}

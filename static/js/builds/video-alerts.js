// ---- The ⚠ of a video in the clips editor: its alerts, grouped by scene, each with a switch, and the owner's own (2026-12-29; it was
// "Warnings about this video" in overlaps.js, which still measures them). The rows and the box to add one are catalog/item-alerts.js; what is
// turned off is kept on the video as "scene id|kind", and is saved at once (this window has no Save).
const videoAlertKey = (w) => `${w.clip ?? w.scene_id ?? ""}|${w.kind}`;
// After a save the list holds a cut-down copy of the video (its scenes without their templates), which would read as "no template": the full copy is measured.
async function refreshWarnBtn(given) {
  const b = $("#re-warn"), r = REELS_FULL.get(given.id) || given;
  if (!b || r.light) return;
  const run = (refreshWarnBtn.run = (refreshWarnBtn.run || 0) + 1), got = await reelAlerts(r).catch(() => ({ on: [], off: [] })), n = got.on.length;
  if (run !== refreshWarnBtn.run || !b.isConnected) return;
  b.hidden = false;   // (2026-12-25, owner) always there: the Check-the-video switch lives in its pop-up
  $(".rw-n", b).textContent = n;
  b.dataset.tip = n ? `${n} alert${n === 1 ? "" : "s"} about this video: click to see them, turn some off or add your own` : "No alerts about this video: click to add your own, or to choose whether it is checked after each Compile";
  b.onclick = () => videoAlerts(r, got);
}
// (2026-12-25, owner: improve this pop-up) the switch for the checks in its own card, then a card per scene with a button that takes you there
function videoAlerts(r, got) {
  const al = alertsCopy(r.alerts), auto = [...got.on.filter((w) => !w.own), ...got.off];
  const trimRows = got.on.filter((w, i, all) => w.fix?.id === "trim-end" && w.clip && all.findIndex((x) => x.clip === w.clip && x.fix?.id === "trim-end") === i), trims = trimRows.map((w) => w.clip);   // (2027-01-02) the Dragging scene alert's Trim, for all at once
  const clips = r.clips || [], sceneName = (id) => { const i = clips.findIndex((c) => c.id === id); return i < 0 ? "Whole video" : clipLabel(clips[i], i); };
  const list = () => {
    const rows = [], isOn = (key) => !al.off.includes(key);
    auto.forEach((w) => { const key = videoAlertKey(w), had = rows.find((x) => x.key === key), fix = w.fix && w.clip ? { ...w.fix, clips: [w.clip] } : null;
      if (had) had.lines.push(w.text); else rows.push({ key, kind: w.kind, lines: [w.text], on: isOn(key), scene: w.scene, clip: w.clip || "", fix }); });
    al.own.forEach((o) => rows.push({ own: o.id, kind: "Your alert", lines: [o.text], on: !o.off, scene: sceneName(o.scene_id), clip: clips.some((c) => c.id === o.scene_id) ? o.scene_id : "" }));
    return rows;
  };
  const say = (rows) => { const n = al.all_off ? 0 : rows.filter((x) => x.on).length; return n ? "Compile still makes the video as it is: these are things to look at." : rows.length ? "Every alert here is turned off." : `This video has no alerts.${videoChecksOn(r) ? "" : " The sound, picture and words of the compiled video are only checked while the switch above is on."}`; };
  const draw = () => {
    const rows = list(), order = (x) => { const i = clips.findIndex((c) => c.id === x.clip); return i < 0 ? clips.length : i; }, scenes = [...new Set([...rows].sort((a, b) => order(a) - order(b)).map((x) => x.scene))];
    $(".rw-body", root).innerHTML = `<div class="${rows.length ? "muted rw-say" : "al-none"}">${say(rows)}</div>${rows.length || al.all_off ? alertAll(al, "video") : ""}
      <div class="rw-tree">${scenes.map((sc) => { const mine = rows.filter((x) => x.scene === sc), clip = mine.find((x) => x.clip)?.clip;
        return `<details class="rw-scene" ${shut.has(sc) ? "" : "open"} data-sc="${esc(sc)}"><summary><b>${esc(sc)}</b>${clip ? `<button type="button" class="ghost small rw-go" data-clip="${esc(clip)}" data-tip="Go to this scene">Go to scene</button>` : ""}</summary>
          <ul class="al-list">${mine.map((x) => alertRow(x, al.all_off)).join("")}</ul></details>`; }).join("")}</div>
      ${alertAdd("made", `<select class="al-scene" aria-label="About"><option value="">About the whole video</option>${clips.map((c, i) => `<option value="${esc(c.id)}">${esc(short(clipLabel(c, i), 40))}</option>`).join("")}</select>`)}`;
  };
  modal(`<h2>Alerts about this video</h2>
    <label class="rw-on" data-nodirty data-tip="After each Compile the studio measures the finished video with no model: how loud it is, the voice against the music, silence, black or still picture, and words cut off, too small or over a face. What it finds is listed here."><input type="checkbox" role="switch" id="rw-checks" ${videoChecksOn(r) ? "checked" : ""}>
      <span><b>Check this video after each Compile</b><span class="muted">Loudness, voice against music, silence, black or still picture, words cut off, too small or over a face.</span></span></label>
    <div class="rw-body" data-nodirty></div>
    <div class="row rw-foot">${trims.length > 1 ? `<button type="button" class="ghost rw-trim-all" data-tip="Trim the end of every scene that drags, keeping every word, movement, sound and ending (↶ puts them back)">Trim all (${trims.length} scenes)</button><span class="muted rw-trims" style="font-size:var(--size-small)">${trimRows.map((w) => esc(`${w.scene}: ${warnShow(w.fix.from)} → ${warnShow(w.fix.to)} s`)).join(" · ")}</span>` : ""}${r.final ? `<button type="button" class="ghost rw-check" data-tip="Measure the compiled video now: how loud it is, the voice against the music, silence, black or still picture">Check the compiled video</button>` : ""}<button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
  const root = $("#modal-body"), shut = new Set(list().length > 8 ? list().slice(0).map((x) => x.scene).slice(1) : []);
  let was = r.alerts || null, saving = Promise.resolve();
  const save = () => {   // one after another, so quick presses are kept in their order
    const to = alertsSaved(alertsCopy(al)), before = was; was = to;
    saving = saving.then(() => editStep(`Changed the alerts of “${short(r.title)}”`, `reels/${r.id}`, { alerts: to }, { alerts: before }, pagePath(), false)).then(() => { for (const x of [r, REELS_FULL.get(r.id)]) if (x) x.alerts = to || undefined; refreshWarnBtn(r); }).catch(() => {});
  };
  draw();
  wireAlerts($(".rw-body", root), al, (w) => { if (w === "list") draw(); else $(".rw-say", root).textContent = say(list()); save(); });
  $(".rw-body", root).addEventListener("toggle", (e) => { const d = e.target.closest?.(".rw-scene"); if (d) d.open ? shut.delete(d.dataset.sc) : shut.add(d.dataset.sc); }, true);
  $(".rw-body", root).addEventListener("click", (e) => { const g = e.target.closest(".rw-go"); if (!g) return; e.preventDefault(); e.stopPropagation(); closeModal(); RE.sel = g.dataset.clip; RE.btab = "scenes"; render(); });
  $(".rw-check", root)?.addEventListener("click", (e) => checkFinishedNow(r, e.currentTarget));
  const trimNow = async (ids) => { closeModal(); await trimSceneEnds(r, ids); refreshWarnBtn(r); };   // (2027-01-02) Trim and Trim all (scene-beats.js)
  $(".rw-body", root).addEventListener("click", (e) => { const f = e.target.closest(".al-fix"); if (!f) return; e.preventDefault(); e.stopPropagation(); trimNow(f.dataset.clips.split(",")); });
  $(".rw-trim-all", root)?.addEventListener("click", () => trimNow(trims));
  $("#rw-checks", root).addEventListener("change", (e) => {   // was Setup → Checks, then a timeline button
    const to = e.target.checked ? "on" : "off";
    editStep(`${to === "on" ? "Turned on" : "Turned off"} checking “${short(r.title)}” after each Compile`, `reels/${r.id}`, { video_checks: to }, { video_checks: r.video_checks ?? null }, pagePath(), false)
      .then(() => { toast(to === "on" ? "Checked after each Compile; what it finds is listed here" : "Not checked after each Compile"); refreshWarnBtn(r); }).catch(() => { e.target.checked = !e.target.checked; });
  });
}

// ---- The report of a finished video (2026-12-26, owner: "loudness, silent gaps, frozen frames and what was used, together"). The numbers and findings are the studio's own checks of the compiled
// file (GET/POST /api/reels/<id>/final-checks, FinishedChecks.java); what was used is read from the video itself. It is a tab of the Final video's panel (2026-12-31, owner; it was a pop-up): opening the tab measures the video when that hasn't been done since the last Compile; drawing the page never does.
const VR_CHECKS = [["Loudness", "Loudness"], ["Voice and music", "Music under the voice"], ["Dead air", "Silent gaps"], ["Black picture", "Black picture"], ["Picture not moving", "Frozen picture"]];
/** What a video is made with: [[what, [names]]], each name once; empty ones left out. */
function videoUsed(r) {
  const clips = r.clips || [], once = (l) => [...new Set(l.filter(Boolean))], model = (id) => (S.local_models || []).find((m) => m.id === id)?.name || siteOf(id)?.name || "", audio = (id) => audioOf(id)?.name || "";
  const cards = once(clips.flatMap((c) => [c.bg?.same ? "" : c.images?.place, ...(c.images?.characters || []), ...(c.images?.things || [])])).map((id) => picOf(r, id)).filter(Boolean), stage = (x) => !!x.image?.scene3d, set = { ...projectSS(projectOf(r.project)), ...Object.fromEntries(Object.entries(r.setup || r).filter(([, v]) => v != null && v !== "")) };
  const long = ((r.audio || r.audio_effective)?.tracks || []).filter((t) => t.voice), voices = scenesSilent(r) ? [] : clips.map((c) => c.voice).filter(Boolean), music = r.background_music, sounds = [set.equaliser && set.equaliser !== "off" ? `Equaliser: ${ADDONS["voice-studio"]?.eqName?.(set.equaliser) || set.equaliser}` : "", set.auto_ducking === "on" ? "Music drops under the voice" : "", set.loudness === "normal" ? "Levelled" : "As mixed"];
  return [["Voices", once([...long.map((t) => audio(t.id)), ...voices.map((v) => [v.voice_name || v.voice, model(v.model)].filter(Boolean).join(", "))])], ["Music", music?.id ? [`${audio(music.id) || "A sound that is gone from the library"}, at ${music.volume ?? 100}%`] : []],
    ["Sound effects", once(clips.flatMap((c) => (c.sfx ?? tplOf(c.template_effective)?.sfx ?? []).map((s) => audio(s.audio))))], ["Sound settings", sounds.filter(Boolean)], ["3D scenes", once(cards.filter(stage).map((x) => x.image.name))],
    ["Pictures", once(cards.filter((x) => !stage(x)).map((x) => x.name))], ["Videos", once(clips.map((c) => !c.bg?.same && c.bg?.video ? vidRefOf(r, c.bg.video)?.name : ""))], ["Templates", once(clips.map((c) => tplOf(c.template_effective)?.name))],
    ["Scenes made by", once(clips.map((c) => c.rendered ? c.rendered.by || model(c.rendered.renderer) : c.file ? c.source_name || "A video you added" : ""))]].filter(([, l]) => l.length);
}
const VR_DONE = {}, VR_BUSY = new Set();   // video id → what was measured of its last Compile; the ones being measured
const vrKnown = (r) => (VR_DONE[r.id]?.built === r.final_built ? VR_DONE[r.id] : null);
function reportPane(r) {
  if (!r.final) return `<div class="re-sec muted">Compile the video first: the report is about the finished video.</div>`;
  return `<div class="vr-body" data-report="${esc(r.id)}">${vrKnown(r) ? reportHtml(r, vrKnown(r)) : `<div class="muted" role="status">${VR_BUSY.has(r.id) ? "Measuring the finished video…" : ""}</div>`}</div>`;
}
// measure: the owner opened the tab (or asked); without it, only what the studio has already is shown, with a button to measure
async function showReport(r, measure) {
  if (!r.final) return;
  const put = (html) => { const b = $(`#main .vr-body[data-report="${r.id}"]`); if (b) { b.innerHTML = html; wireReport(r, b); } };
  if (vrKnown(r)) { put(reportHtml(r, vrKnown(r))); return; }
  if (VR_BUSY.has(r.id)) return;
  VR_BUSY.add(r.id); put(`<div class="muted" role="status">${measure ? "Measuring the finished video…" : "Looking for its report…"}</div>`);
  const path = `reels/${encodeURIComponent(r.id)}/final-checks`, fits = (d) => d?.state === "done" && d.built === r.final_built;
  let d = await call("GET", path).catch(() => null);
  if (!fits(d) && measure) d = await call("POST", `${path}?wait=1`).catch(() => null);
  VR_BUSY.delete(r.id);
  if (d?.state === "done" && (fits(d) || measure)) VR_DONE[r.id] = { ...d, built: r.final_built };
  put(vrKnown(r) || measure ? reportHtml(r, vrKnown(r) || d) + (vrKnown(r) ? "" : `<button type="button" class="small vr-measure">Try again</button>`)
    : `<div class="muted">This Compile hasn't been measured yet.</div><button type="button" class="small vr-measure">Measure it</button>`);
}
function reportHtml(r, d) {
  const m = d?.measured || {}, found = d?.findings || [], name = (id) => { const i = r.clips.findIndex((c) => c.id === id); return i >= 0 ? clipLabel(r.clips[i], i) : ""; }, under = (m.scenes_music_under || []).map((x) => x.music_under_db);
  const says = { Loudness: m.lufs == null ? "No sound" : `${m.lufs.toFixed(1)} LUFS (most reels: -14 to -16), loudest moment ${Number(m.peak_db).toFixed(1)} dB`, "Voice and music": under.length ? `${Math.min(...under).toFixed(0)} dB under it where it is closest (8 or more is clear)` : "No music under a voice", "Dead air": "None", "Black picture": "None", "Picture not moving": "None" };
  const rows = d?.state === "done" ? VR_CHECKS.map(([kind, label]) => { const bad = found.filter((f) => f.kind === kind); return `<div class="vr-row ${bad.length ? "bad" : ""}"><span class="vr-mark" aria-hidden="true">${bad.length ? "!" : "✓"}</span><b>${label}</b><span>${bad.length ? `<ul>${bad.map((f) => `<li>${name(f.clip) ? `<button type="button" class="vr-go" data-clip="${esc(f.clip)}">${esc(name(f.clip))}</button> ` : ""}${esc(f.text)}</li>`).join("")}</ul>` : esc(says[kind])}</span></div>`; }).join("") : `<div class="err">${esc(d?.error || "The finished video couldn't be measured.")}</div>`;
  const lens = (d?.scenes || []).map((s) => s.end - s.start);
  return `<p class="vr-sum"><b>${found.length ? `${found.length} ${found.length === 1 ? "thing" : "things"} to look at` : d?.state === "done" ? "Nothing wrong was measured" : "Not measured"}</b> <span class="muted">${secs(m.duration || r.final_duration)} s, ${r.clips.length} scenes${lens.length ? ` of ${Math.min(...lens).toFixed(1)} to ${Math.max(...lens).toFixed(1)} s` : ""}, compiled ${esc(fmtDate(r.final_built))}</span></p>
    ${d?.stale || r.final_stale ? `<div class="err vr-old">The video changed after this Compile: the report is about the finished file as it is. Compile again for the changes.</div>` : ""}
    <h3 class="re-h">Checks</h3><div class="vr-rows">${rows}</div><h3 class="re-h">What was used</h3><dl class="vr-used">${videoUsed(r).map(([k, l]) => `<dt>${k}</dt><dd>${l.map(esc).join("<br>")}</dd>`).join("")}</dl>
    <div class="muted vr-note">These are measurements. They can't tell whether the story works or how it feels: watch it once before posting.</div>`;
}
function wireReport(r, body) {
  $$(".vr-go", body).forEach((b) => { b.onclick = () => { RE.sel = b.dataset.clip; RE.btab = "scenes"; render(); }; });
  $(".vr-measure", body)?.addEventListener("click", () => showReport(r, true));
}

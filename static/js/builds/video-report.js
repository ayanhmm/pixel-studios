// ---- The report of a finished video (2026-12-26, owner: "loudness, silent gaps, frozen frames and what was used, together"). The numbers and findings are the studio's own checks of the compiled
// file (GET/POST /api/reels/<id>/final-checks, FinishedChecks.java); what was used is read from the video itself. Opening it measures the video when that hasn't been done since the last Compile.
const VR_CHECKS = [["Loudness", "Loudness"], ["Voice and music", "Music under the voice"], ["Dead air", "Silent gaps"], ["Black picture", "Black picture"], ["Picture not moving", "Frozen picture"]];
/** What a video is made with: [[what, [names]]], each name once; empty ones left out. */
function videoUsed(r) {
  const clips = r.clips || [], once = (l) => [...new Set(l.filter(Boolean))], model = (id) => (S.local_models || []).find((m) => m.id === id)?.name || siteOf(id)?.name || "", audio = (id) => audioOf(id)?.name || "";
  const cards = once(clips.flatMap((c) => [c.bg?.same ? "" : c.images?.place, ...(c.images?.characters || []), ...(c.images?.things || [])])).map((id) => picOf(r, id)).filter(Boolean), stage = (x) => !!x.image?.scene3d, set = { ...projectSS(projectOf(r.project)), ...Object.fromEntries(Object.entries(r.setup || r).filter(([, v]) => v != null && v !== "")) };
  const voices = clips.map((c) => c.voice).filter(Boolean), music = r.background_music, sounds = [set.equaliser && set.equaliser !== "off" ? `Equaliser: ${ADDONS["voice-studio"]?.eqName?.(set.equaliser) || set.equaliser}` : "", set.auto_ducking === "on" ? "Music drops under the voice" : "", set.loudness === "normal" ? "Levelled" : "As mixed"];
  return [["Voices", once(voices.map((v) => [v.voice_name || v.voice, model(v.model)].filter(Boolean).join(", ")))], ["Music", music?.id ? [`${audio(music.id) || "A sound that is gone from the library"}, at ${music.volume ?? 100}%`] : []],
    ["Sound effects", once(clips.flatMap((c) => (c.sfx ?? tplOf(c.template_effective)?.sfx ?? []).map((s) => audio(s.audio))))], ["Sound settings", sounds.filter(Boolean)], ["3D scenes", once(cards.filter(stage).map((x) => x.image.name))],
    ["Pictures", once(cards.filter((x) => !stage(x)).map((x) => x.name))], ["Videos", once(clips.map((c) => !c.bg?.same && c.bg?.video ? vidRefOf(r, c.bg.video)?.name : ""))], ["Templates", once(clips.map((c) => tplOf(c.template_effective)?.name))],
    ["Scenes made by", once(clips.map((c) => c.rendered ? c.rendered.by || model(c.rendered.renderer) : c.file ? c.source_name || "A video you added" : ""))]].filter(([, l]) => l.length);
}
async function videoReport(r) {
  if (!r.final) { toast("Compile the video first: the report is about the finished video."); return; }
  let live = true; modal(`<h2>Report</h2><div class="vr-body"><div class="muted" role="status">Measuring the finished video…</div></div>`, () => true, { cls: "wide", onClose: () => { live = false; } });
  const path = `reels/${encodeURIComponent(r.id)}/final-checks`, body = $("#modal-body .vr-body"); let d = await call("GET", path).catch(() => null);
  if (!d || d.state !== "done" || d.built !== r.final_built) d = await call("POST", `${path}?wait=1`).catch(() => null);
  if (!live || !body?.isConnected) return;
  const m = d?.measured || {}, found = d?.findings || [], name = (id) => { const i = r.clips.findIndex((c) => c.id === id); return i >= 0 ? clipLabel(r.clips[i], i) : ""; }, under = (m.scenes_music_under || []).map((x) => x.music_under_db);
  const says = { Loudness: m.lufs == null ? "No sound" : `${m.lufs.toFixed(1)} LUFS (most reels: -14 to -16), loudest moment ${Number(m.peak_db).toFixed(1)} dB`, "Voice and music": under.length ? `${Math.min(...under).toFixed(0)} dB under it where it is closest (8 or more is clear)` : "No music under a voice", "Dead air": "None", "Black picture": "None", "Picture not moving": "None" };
  const rows = d?.state === "done" ? VR_CHECKS.map(([kind, label]) => { const bad = found.filter((f) => f.kind === kind); return `<div class="vr-row ${bad.length ? "bad" : ""}"><span class="vr-mark" aria-hidden="true">${bad.length ? "!" : "✓"}</span><b>${label}</b><span>${bad.length ? `<ul>${bad.map((f) => `<li>${name(f.clip) ? `<button type="button" class="vr-go" data-clip="${esc(f.clip)}">${esc(name(f.clip))}</button> ` : ""}${esc(f.text)}</li>`).join("")}</ul>` : esc(says[kind])}</span></div>`; }).join("") : `<div class="err">${esc(d?.error || "The finished video couldn't be measured.")}</div>`;
  const lens = (d?.scenes || []).map((s) => s.end - s.start);
  body.innerHTML = `<p class="vr-sum"><b>${found.length ? `${found.length} ${found.length === 1 ? "thing" : "things"} to look at` : d?.state === "done" ? "Nothing wrong was measured" : "Not measured"}</b> <span class="muted">${secs(m.duration || r.final_duration)} s, ${r.clips.length} scenes${lens.length ? ` of ${Math.min(...lens).toFixed(1)} to ${Math.max(...lens).toFixed(1)} s` : ""}, compiled ${esc(fmtDate(r.final_built))}</span></p>
    ${d?.stale ? `<div class="err vr-old">The video changed after this Compile: the report is about the finished file as it is. Compile again for the changes.</div>` : ""}
    <h3 class="re-h">Checks</h3><div class="vr-rows">${rows}</div><h3 class="re-h">What was used</h3><dl class="vr-used">${videoUsed(r).map(([k, l]) => `<dt>${k}</dt><dd>${l.map(esc).join("<br>")}</dd>`).join("")}</dl>
    <div class="muted vr-note">These are measurements. They can't tell whether the story works or how it feels: watch it once before posting.</div>
    <div class="row osh-foot"><button type="button" class="ghost vr-sheet">Overview sheet</button><button value="cancel" class="ghost" formnovalidate>Close</button></div>`;
  $$(".vr-go", body).forEach((b) => { b.onclick = () => { closeModal(); RE.sel = b.dataset.clip; RE.btab = "scenes"; render(); }; });
  $(".vr-sheet", body).onclick = async () => { await closeModal(); overviewSheet(r); };
}

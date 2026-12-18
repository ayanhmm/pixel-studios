// ---- Music settings: the same fields in Default settings → Sound (prefix pd), a video's sounds (sn) and its background
// music (bgm): volume, fade in, fade out and, where it can loop, Loop, as rows of a two-column grid (.ss-grid, .sn-grid).
// Each keeps its own volume scale (max): they mean different things. v = what's saved; def = what an unset field shows.
function musicFields(prefix, v, { max, step = 5, def = {}, fadeMax = 10, loop = "" }) {
  const val = (k) => v?.[k] ?? def[k] ?? 0, vol = val("volume");
  const fade = (cls, k) => `<span class="row" style="gap:6px"><input type="number" class="${prefix}-${cls}" min="0" ${fadeMax ? `max="${fadeMax}" ` : ""}step="0.5" value="${secs(val(k))}" style="width:80px"><span class="muted" style="font-size:12px">s</span></span>`;
  return `<label>Volume</label><span class="row" style="gap:8px"><input type="range" class="${prefix}-vol" min="0" max="${max}" step="${step}" value="${vol}" style="flex:1"><span class="${prefix}-vol-v">${vol}%</span></span>
    <label>Fade in</label>${fade("fi", "fade_in")}<label>Fade out</label>${fade("fo", "fade_out")}
    ${loop ? `<label>Loop</label><span class="row" style="gap:6px"><button type="button" class="tog ${prefix}-loop" aria-pressed="${!!(v?.loop ?? def.loop)}" data-tip="${esc(loop)}" aria-label="Loop">🔁 Loop</button></span>` : ""}`;
}
function readMusic(box, prefix) {
  const loop = $(`.${prefix}-loop`, box);
  return { volume: Number($(`.${prefix}-vol`, box).value), fade_in: Number($(`.${prefix}-fi`, box).value) || 0, fade_out: Number($(`.${prefix}-fo`, box).value) || 0,
    ...(loop ? { loop: loop.getAttribute("aria-pressed") === "true" } : {}) };
}
function wireMusic(box, prefix, changed) {   // the volume's number follows its slider; Loop turns on and off
  box.addEventListener("input", (e) => { if (e.target.matches(`.${prefix}-vol`)) $(`.${prefix}-vol-v`, e.target.parentElement).textContent = e.target.value + "%"; });
  box.addEventListener("click", (e) => { const t = e.target.closest(`.${prefix}-loop`); if (t) { t.setAttribute("aria-pressed", String(t.getAttribute("aria-pressed") !== "true")); changed(); } });
}
// Save is on (and mark has .dirty) while read() differs from what was drawn; changing a thing back turns it off again.
// check.start() takes what's shown now as saved (when it's drawn, and after a save).
function savedCheck(read, btn, mark) {
  let base = null;
  const check = () => { if (base === null) return; const d = JSON.stringify(read()) !== base; btn.disabled = !d; mark.classList.toggle("dirty", d); };
  check.start = () => { base = JSON.stringify(read()); check(); };
  return check;
}
// A project's thumbnails for videos without their own (Default settings → Thumbnails decides; as the server's thumbMode):
// an older project that turned off "use the template for every video" while on the template reads as none.
const thumbModeOf = (p) => ["pool", "none"].includes(p?.thumb_mode) ? p.thumb_mode : String(p?.yt_thumb?.auto) === "false" ? "none" : "template";
const TMODE_NAMES = { template: "the template with each video's title", pool: "pictures from Catalog → Images, in turn", none: "none: YouTube picks one" };
// (2026-12-02) Default settings → Captions: which word-timing model (Whisper…, Connections → Audio based → Captions) times
// the voices, so the studio's own subtitles and the mouths follow the real words. A caption site is something else: a
// site that captions the finished video.
const timingModels = () => (S.local_models || []).filter((x) => x.role === "timing");
function timingName(p) {
  const ms = timingModels();
  if (p.timing_model === "none") return "no word timing";
  return (ms.find((x) => x.id === p.timing_model) || ms[0])?.name || "";
}
function timingPick(p) {
  const ms = timingModels(), v = p.timing_model || "";
  return `<label class="b-range" style="margin-top:8px">Word timing for subtitles ${help("The studio's own subtitles (Style → Subtitles) and the characters' mouths follow each word as the voice says it. A word-timing model on this Mac (Whisper, in Connections → Audio based → Captions) listens to each new voice and times its words; without one the words are spread evenly over the voice. It's used when a scene's voice is made: remake a voice to time it with another model.")}
    <select class="pd-timing" ${ms.length ? "" : "disabled"}>${ms.length ? `<option value="" ${v ? "" : "selected"}>The first one (${esc(ms[0].name)})</option>${ms.map((x) => `<option value="${esc(x.id)}" ${x.id === v ? "selected" : ""}>${esc(x.name)}</option>`).join("")}<option value="none" ${v === "none" ? "selected" : ""}>None: spread the words evenly</option>`
      : `<option>None on this Mac</option>`}</select></label>
    ${ms.length ? "" : `<div class="muted" style="font-size:12px;margin-top:4px">No word-timing model yet: add one (Whisper) in <a href="/cap-sites">Connections → Audio based → Captions</a>.</div>`}`;
}
function defaultsCard(p) {
  const site = siteOf(p.site), times = projectTimes(p);
  const a = p.audio || {}, mode = a.mode || "clips", mine = p.audios || [], aud = [...(S.audio || [])].sort((x, y) => (mine.includes(y.id) ? 1 : 0) - (mine.includes(x.id) ? 1 : 0)), imgs = S.images || [];   // Components → Audio first
  const tmode = thumbModeOf(p);
  const pdf = styleFields(p, SS_DEFAULTS, null, p.templates || [], true);   // its settings' rows, for the Voice and Style sections
  return `<div class="card" id="proj-defaults">
    <div class="row between"><h3>Default settings</h3>${help("Every new video in this project starts with these. Each video (and each clip) can still change its own on its page.")}</div>
    <details class="pd-sec" id="pd-trim"><summary>Cuts<span class="ep-hint">${esc(timesText(times))}</span></summary>
      <div class="row" style="gap:6px;margin-top:4px"><span class="muted" style="font-size:12px">Parts cut out of every new clip</span>
        ${help(`Parts of each clip with a mark on the whole picture, cut out when its video arrives: an intro, an end card, a flash in the middle. They start as ${site?.name || "the site"}'s timed marks in Connections (↺ goes back to them).`)}
        <button type="button" class="ghost small icon-only pd-trim-site" data-tip="Back to ${esc(site?.name || "the site")}'s timed marks from Connections" aria-label="Use the site's marks">↺</button></div>
      ${timesEditor(times, "pd-times")}</details>
    <details class="pd-sec" id="pd-sound"><summary>Sound<span class="ep-hint">${esc(mode === "clips" ? "the clips' own sound" : `${(a.pool || []).length} track${(a.pool || []).length === 1 ? "" : "s"} in turn`)}</span></summary>
      <div class="pd-modes">
        ${[["clips", "🎬", "The clips' own sound only"], ["music", "🎵", "Music instead (new clips start muted)"], ["mix", "🎶", "Music over the clips' sound"]].map(([k, ic, l]) =>
          `<label class="check" style="margin:0"><input type="radio" name="pd-mode" value="${k}" ${mode === k ? "checked" : ""}> ${ic} ${l}</label>`).join("")}</div>
      <div class="pd-music" ${mode === "clips" ? "hidden" : ""}>
        <div class="row" style="gap:6px"><span class="muted" style="font-size:12px">Tracks, in turn</span>${help("Tracks given out in turn to new videos (round robin): the 1st video gets the 1st, the 2nd the 2nd, and so on.")}</div>
        <div class="pd-pool">${aud.length ? aud.map((x) => `<label class="check" style="margin:0"><input type="checkbox" class="pd-aud" value="${esc(x.id)}" ${(a.pool || []).includes(x.id) ? "checked" : ""}> ${x.kind === "voice" ? "🎙" : x.kind === "effect" ? "🔊" : "🎵"} ${esc(x.name)} <span class="muted">${secs(x.duration)} s</span></label>`).join("")
          : `<span class="muted" style="font-size:12px">No audio yet: add some in <a href="/library/audios">Catalog → Audios</a>.</span>`}</div>
        <div class="ss-grid">${musicFields("pd", a, { max: 200, def: { volume: mode === "mix" ? 35 : 100, fade_in: 0, fade_out: 1, loop: true }, loop: "Loop music shorter than the video" })}</div>
        <label class="b-range">Or make one for each video on <select class="pd-asite"><option value="">—</option>${byPlace(pageSites("audio"), (x) => `<option value="${esc(x.id)}" ${x.id === a.site ? "selected" : ""}>${esc(x.name)}</option>`)}</select></label>
      </div></details>
    <details class="pd-sec" id="pd-cap"><summary>Captions<span class="ep-hint">${esc([p.caption_site === "none" ? "no caption site" : siteOf(p.caption_site)?.name || "", timingName(p)].filter(Boolean).join(" · ") || "none chosen")}</span></summary>
      <label class="b-range" style="margin-top:6px">Caption site for this project's videos <select class="pd-capsite"><option value="">—</option><option value="none" ${p.caption_site === "none" ? "selected" : ""}>No captions</option>${byPlace(pageSites("captions"), (x) => `<option value="${esc(x.id)}" ${x.id === p.caption_site ? "selected" : ""}>${esc(x.name)}</option>`)}</select></label>
      ${timingPick(p)}</details>
    <details class="pd-sec" id="pd-voice"><summary>Voice<span class="ep-hint">${esc([langName(p.language), p.voice, p.voice_style === "expressive" ? "expressive" : ""].filter(Boolean).join(" · ") || "the studio's")}</span></summary>
      <div class="row" style="gap:6px;margin-top:6px"><span class="muted" style="font-size:12px">Every video starts with these; each video (and each scene's maker and camera) can change its own.</span>
        ${help("For videos the studio makes itself: the language and voice of the narration, words on the video, the template, the music's mood, and how scenes are made (on the video site, from a template, or a custom scene by Claude) with their camera move. The camera also goes into prompts copied to video sites.")}</div>
      <div class="ss-grid">${pdf.language}${pdf.voice}${pdf.voice_style}${pdf.voice_model}${pdf.voice_volume}${pdf.loudness}${pdf.equaliser}${pdf.auto_ducking}</div>
      ${projectVoices(p)}
      ${emotionTable(p)}</details>
    <details class="pd-sec" id="pd-style"><summary>Style<span class="ep-hint">${esc([tplOf(p.template)?.name, p.music_mood].filter(Boolean).join(" · ") || "how its scenes look")}</span></summary>
      <div class="ss-grid">${pdf.subtitles}${pdf.template}${pdf.camera}${pdf.maker}${pdf.music_mood}${pdf.video_checks}</div>
      <div class="row" style="gap:6px;margin-top:10px"><b style="font-size:13px">Templates this project uses</b>${help("They're offered first in its videos and scenes, so the project keeps one look; the default (above) is always one of them. All templates are in Resources → Templates.")}</div>
      ${tplChosen("data-ptpl", p.templates || [])}</details>
    <details class="pd-sec" id="pd-thumb"><summary>Thumbnails<span class="ep-hint">${tmode === "pool" ? `${(p.thumb_pool || []).length} pictures in turn` : tmode === "none" ? "YouTube picks" : "the project's template"}</span></summary>
      <div class="pd-modes">${[["template", "The template with each video's title (Edit project → YouTube)"], ["pool", "Pictures from Catalog → Images, in turn"], ["none", "None: YouTube picks one"]].map(([k, l]) =>
        `<label class="check" style="margin:0"><input type="radio" name="pd-tmode" value="${k}" ${tmode === k ? "checked" : ""}> ${l}</label>`).join("")}</div>
      <div class="img-pick pd-tpool" ${tmode === "pool" ? "" : "hidden"}>${imgs.length ? imgs.map((x) => `<button type="button" class="img-pick-b pd-img ${(p.thumb_pool || []).includes(x.id) ? "on" : ""}" data-img="${esc(x.id)}" data-tip="${esc(x.name)}"><img data-src="/${esc(x.url)}" alt=""></button>`).join("")
        : `<span class="muted" style="font-size:12px">No pictures yet: add or make some in <a href="/library/images">Catalog → Images</a>.</span>`}</div></details>
    <div class="row" style="margin-top:10px"><button type="button" id="pd-save" data-save disabled>Save defaults</button><span class="muted" style="font-size:12px">New videos use them; videos already made keep what they have unless they follow the project (sound does).</span></div>
  </div>`;
}
function wireDefaults(p) {
  const card = $("#proj-defaults");
  if (!card) return;
  wireProjectVoices(p);
  const site = siteOf(p.site);
  const dirty = savedCheck(() => read(), $("#pd-save"), card);
  card.addEventListener("input", dirty);
  wireMusic(card, "pd", dirty);
  card.addEventListener("change", (e) => {
    if (e.target.name === "pd-mode") {
      $(".pd-music", card).hidden = e.target.value === "clips";
      if (e.target.value === "mix" && !p.audio?.volume) { $(".pd-vol", card).value = 35; $(".pd-vol-v", card).textContent = "35%"; }
      if (e.target.value === "music" && !p.audio?.volume) { $(".pd-vol", card).value = 100; $(".pd-vol-v", card).textContent = "100%"; }
    }
    if (e.target.name === "pd-tmode") $(".pd-tpool", card).hidden = e.target.value !== "pool";
    dirty();
  });
  wireTimes($(".pd-times", card), dirty);
  $(".pd-trim-site", card).onclick = () => { $$(".pd-times .t-row", card).forEach((x) => x.remove()); (site?.times || []).forEach((t) => $(".pd-times .t-add", card).insertAdjacentHTML("beforebegin", timeRow(t))); dirty(); };
  $$(".pd-img", card).forEach((b) => b.onclick = () => { b.classList.toggle("on"); dirty(); });
  const read = () => ({
    times: readTimes($(".pd-times", card)),
    audio: { mode: $("input[name=pd-mode]:checked", card).value, pool: $$(".pd-aud:checked", card).map((x) => x.value), ...readMusic(card, "pd"), site: $(".pd-asite", card)?.value || "" },
    caption_site: $(".pd-capsite", card).value,
    ...($(".pd-timing", card) && !$(".pd-timing", card).disabled ? { timing_model: $(".pd-timing", card).value } : {}),
    thumb_mode: $("input[name=pd-tmode]:checked", card).value,
    thumb_pool: $$(".pd-img.on", card).map((x) => x.dataset.img),
    ...readStyle(card),
    ...(EMO_EDITED.has(p.id) ? { emotions: readEmotions($("#pd-voice", card)) } : {}),
    templates: $$("[data-ptpl]:checked", card).map((x) => x.value),
  });
  wireEmotionTable($("#pd-voice", card), p, dirty);
  wireTplChosen(card);
  $("#pd-save").onclick = () => {
    card.classList.remove("dirty");
    const was = { times: projectTimes(p), audio: p.audio ?? null, caption_site: p.caption_site ?? "", ...(timingModels().length ? { timing_model: p.timing_model ?? "" } : {}), thumb_mode: thumbModeOf(p), thumb_pool: p.thumb_pool ?? [],
      ...Object.fromEntries(SS_KEYS.map((k) => [k, p[k] ?? null])), ...(EMO_EDITED.has(p.id) ? { emotions: p.emotions || null } : {}), templates: p.templates || [] };
    const body = { id: p.id, ...read() };
    editStep(`Changed the defaults of “${p.name}”`, "projects", body, { id: p.id, ...was }, pagePath(), false).then(() => { EMO_EDITED.delete(p.id); dirty.start(); toast("Defaults saved"); }).catch(() => dirty());   // (code review 2026-12-08 #46) a failed save keeps the emotion table's changes
  };
  dirty.start();
}

// ---- Sound: music and voiceovers from Catalog → Audios mixed in at Build, and how loud the clips' own sound is.
function soundSection(r) {
  if (!r.clips.some((c) => c.file)) return "";
  const own = !!r.audio, a = r.audio || r.audio_effective || {}, tracks = a.tracks || [], lib = S.audio || [];
  const pa = reelProject(r)?.audio, asite = siteOf(pa?.site);
  const name = (id) => lib.find((x) => x.id === id)?.name || "(deleted)";
  return `<details class="join-ed" id="snd-ed"><summary>Audio<span class="ep-hint">${own ? "" : "the project's: "}${tracks.length ? tracks.map((t) => esc(name(t.id))).join(", ") : "only the clips' own sound"}${a.clip_volume != null && a.clip_volume !== 100 ? ` · clips at ${a.clip_volume}%` : ""}</span></summary>
    <div class="snd-body">
      <div class="row" style="gap:10px"><span class="badge">${own ? "Its own sound" : "Same as the project"}</span>
        ${own ? `<button type="button" class="ghost small icon-only sn-proj" data-tip="Go back to the project's sound" aria-label="Use the project's sound">↺</button>` : `<span class="muted" style="font-size:12px">Change anything below to give this video its own.</span>`}
        ${asite ? `<a href="${safeHref(asite.url)}" target="_blank" rel="noopener" class="small">Make one on ${esc(asite.name)} ↗</a>` : ""}</div>
      <label class="b-range">The clips' own sound <input type="range" class="sn-cv" min="0" max="200" step="5" value="${a.clip_volume ?? 100}"><span class="sn-cv-v">${a.clip_volume ?? 100}%</span></label>
      <div class="sn-tracks card-grid au-grid">${tracks.map((t, i) => trackRow(t, i)).join("")}</div>
      ${lib.length ? `<button type="button" class="ghost small sn-add" ${tracks.length >= 8 ? "hidden" : ""}>+ Add a sound</button>`
        : `<div class="muted" style="font-size:12px">Add music or voiceovers in <a href="/library/audios">Catalog → Audios</a> first.</div>`}
      <div class="row" style="gap:8px"><button type="button" class="small sn-save" disabled>Save</button>${help("Mixed in at the next Build; the whole sound fades out over the last second. Each sound plays from its start to its end time (empty = to the end of the video), with its own fades.")}</div>
    </div></details>`;
}
function trackRow(t, i) {
  const a = audioOf(t.id), [ic, kn] = a ? audKind(a) : ["🎵", "missing"];
  return `<div class="au-card sn-track" data-i="${i}"><input type="hidden" class="sn-id" value="${esc(t.id)}">
    <div class="au-top"><button type="button" class="au-play sn-play" aria-label="Listen">▶</button>
      <div class="grow" style="min-width:0"><div class="au-title" data-tip="${esc(a?.name || "")}">${esc(a?.name || "(deleted)")}</div><div class="muted au-sub">${ic} ${kn} · ${secs(a?.duration || 0)} s</div></div>
      <button type="button" class="ghost small sn-change" data-tip="Choose another sound">Change</button>
      <button type="button" class="mini-btn sn-del" aria-label="Remove this sound" data-tip="Remove this sound">${ICON.cross}</button></div>
    <div class="au-bar"><i></i></div>
    <div class="sn-grid">
      ${musicFields("sn", t, { max: 300, fadeMax: 0, def: { volume: 100, fade_in: 0, fade_out: 0, loop: false }, loop: "Loop it (for music shorter than its time)" })}
      <label data-tip="When it starts and stops in the video (empty = to the end)">Plays</label><span class="row" style="gap:4px">from <input type="number" class="sn-start" min="0" step="${tstep()}" value="${secs(t.start)}" style="width:62px"> to <input type="number" class="sn-end" min="0" step="${tstep()}" value="${t.end ? secs(t.end) : ""}" placeholder="end" style="width:62px"> s</span>
      <label>Starts from</label><span class="row" style="gap:6px"><input type="number" class="sn-off" min="0" step="${tstep()}" value="${secs(t.offset)}" style="width:62px"> s into it</span>
    </div></div>`;
}
function wireSound(r) {
  const box = $("#snd-ed");
  if (!box || !$(".sn-save", box)) return;   // none yet (the clips have no videos): just its note
  const read = () => ({ clip_volume: Number($(".sn-cv", box).value), tracks: $$(".sn-track", box).map((row) => ({ id: $(".sn-id", row).value, ...readMusic(row, "sn"),
    start: Number($(".sn-start", row).value) || 0, end: Number($(".sn-end", row).value) || 0, offset: Number($(".sn-off", row).value) || 0 })) });
  const dirty = savedCheck(read, $(".sn-save", box), box);
  box.addEventListener("input", (e) => {
    if (e.target.matches(".sn-cv")) $(".sn-cv-v", box).textContent = e.target.value + "%";
    dirty();
  });
  box.addEventListener("change", dirty);
  wireMusic(box, "sn", dirty);
  $(".sn-proj", box)?.addEventListener("click", () => editStep(`Gave “${short(r.title)}” the project's sound again`, `reels/${r.id}`, { audio: null }, { audio: r.audio }, pagePath(), false).catch(() => {}));
  box.addEventListener("click", (e) => { if (e.target.closest(".sn-del")) { e.target.closest(".sn-track").remove(); $(".sn-add", box)?.removeAttribute("hidden"); dirty(); } });
  box.addEventListener("click", async (e) => {   // listen to a sound, or choose another one
    const play = e.target.closest(".sn-play"), change = e.target.closest(".sn-change");
    if (play) {
      const row = play.closest(".sn-track"), a = audioOf($(".sn-id", row).value);
      if (!a) return;
      const bar = $(".au-bar i", row);
      playToggle(a.id, audUrl(a), { btn: play, group: $$(".sn-play", box), time: (au) => { bar.style.width = (au.currentTime / (au.duration || a.duration || 1) * 100) + "%"; } });
    }
    if (change) {
      const row = change.closest(".sn-track"), id = await pickAudio({ title: "Choose another sound" });
      if (!id) return;
      const t = { ...read().tracks[$$(".sn-track", box).indexOf(row)], id };
      row.outerHTML = trackRow(t, Number(row.dataset.i));
      dirty();
    }
  });
  $(".sn-add", box)?.addEventListener("click", async () => {
    const pickedId = await pickAudio({ title: "Add a sound" });
    if (!pickedId) return;
    const first = audioOf(pickedId);
    $(".sn-tracks", box).insertAdjacentHTML("beforeend", trackRow({ id: first.id, volume: first.kind === "voice" ? 100 : 35, start: 0, offset: 0, fade_in: 0, fade_out: first.kind === "voice" ? 0 : 1, loop: first.kind !== "voice" }, $$(".sn-track", box).length));
    if ($$(".sn-track", box).length >= 8) $(".sn-add", box).hidden = true;
    dirty();
  });
  $(".sn-save", box).onclick = () => { box.classList.remove("dirty");
    editStep(`Changed the sound of “${short(r.title)}”`, `reels/${r.id}`, { audio: read() }, { audio: r.audio ?? null }, pagePath(), false).then(() => { dirty.start(); toast("Saved. Rebuild to hear it."); }).catch(() => dirty()); };
  dirty.start();
}


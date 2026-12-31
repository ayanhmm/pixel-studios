// ---- The video's other audio, in its Video music card (2026-12-31, owner: "allow adding multiple audios … a single long voice can also accomodate
// both voice and bg music"). Each is one of the video's sounds (reel.audio.tracks: {id, volume, start, end, offset, fade_in, fade_out, loop,
// voice, sfx}), the same list Components → Audio edits, mixed in at Compile beside the music. What it counts as matters: a voice is what
// Auto-ducking lowers the music under. Each change is saved at once, as one step ↶ takes back. A video without a list of its own plays its
// project's; the first change here gives it its own.
const VS_KINDS = [["voice", "Voice"], ["music", "Music"], ["sfx", "Sound effect"]], VS_MOST = 8;   // (AudioMix.audioError: at most 8)
const soundCounts = (t) => (t.voice ? "voice" : t.sfx ? "sfx" : "music");
const asSound = (t, k) => { const { voice, sfx, ...x } = t; return k === "music" ? x : { ...x, [k]: true }; };
// (a song the video was cut to before 2026-12-31 is one of these too: the card shows it as the video's music, not here)
const bridgeSong = (r) => (r.background_music?.id ? "" : r.audio_bridge?.audio || "");
const videoSounds = (r) => ((r.audio || r.audio_effective)?.tracks || []).map((t, n) => ({ ...t, n })).filter((t) => t.id !== bridgeSong(r));
// (2026-12-31, owner: "a switch could keep the scenes' own voices silent while their words stay for the script and subtitles") their voices are
// neither made at Compile nor heard, in the player and the finished video; the ones they have are kept
const scenesSilent = (r) => !!r?.scenes_silent;
function setVideoSounds(r, label, change) {   // change(tracks) → the new list
  const now = r.audio || r.audio_effective || {}, next = change((now.tracks || []).map((t) => ({ ...t })));
  const { from_project, ...own } = now;
  KEEP_OPEN.add("re-music");
  return editStep(label, `reels/${encodeURIComponent(r.id)}`, { audio: { clip_volume: 100, ...own, tracks: next } }, { audio: r.audio ?? null }, pagePath(), false).catch(() => {});
}
// a new one, as loud and as repeated as its kind usually is
const newVideoSound = (a) => asSound({ id: a.id, volume: a.kind === "voice" || a.kind === "effect" ? 100 : 35, start: 0, end: 0, offset: 0, fade_in: 0, fade_out: a.kind === "voice" || a.kind === "effect" ? 0 : 1, loop: false },
  a.kind === "voice" ? "voice" : a.kind === "effect" ? "sfx" : "music");

function soundsList(r, music) {
  const list = videoSounds(r), voices = list.some((t) => t.voice), silent = scenesSilent(r), own = r.clips.some((c) => c.voice?.audio || (c.narration || "").trim() || (c.lines || []).length);
  return `<section class="vm-more-audio" aria-label="Other audio"><div class="row vm-more-h"><b>Other audio</b>${help("Anything else heard over the whole video: one long voice that tells the story, more music, or a sound. Each has its own volume, times and fades. It is the same list as Components → Audio.")}</div>
    ${!r.audio && list.length ? `<div class="vm-note">From this video's project. Changing anything here gives this video audio of its own.</div>` : ""}
    ${list.map((t) => soundItem(t, r)).join("")}
    ${voices || silent ? `<div class="vm-item vs-silent"><div class="row"><label class="check" style="margin:0"><input type="checkbox" role="switch" data-vs-silent ${silent ? "checked" : ""}> Keep the scenes' own voices silent</label>${help("For a video told by one long voice. Compile doesn't make voices for the scenes, and any they have are not heard. Their words stay for the script and the subtitles, and their voices are kept for when you turn this off.")}</div>
      ${silent && !voices ? `<span class="vs-warn">There is no long voice here, so nobody speaks in this video.</span>` : !silent && own ? `<span class="muted">The scenes are spoken too, so both would be heard at once.</span>` : ""}</div>` : ""}
    ${list.length < VS_MOST ? `<div class="row vm-row"><button type="button" class="ghost" data-vs-add>＋ Add audio</button>${list.length ? "" : `<span class="muted">Such as one long voice for the whole video.</span>`}</div>` : `<div class="muted">A video can have ${VS_MOST} of these.</div>`}</section>`;
}
function soundItem(t, r) {
  const a = audioOf(t.id), key = `re-snd-${t.n}`, range = (k, lo, hi, step, val, says) => `<input type="range" data-vs-f="${k}" min="${lo}" max="${hi}" step="${step}" value="${val}"><output>${says}</output>`;
  const secs1 = (k, val, ph = "") => `<span class="row vs-sec"><input type="number" data-vs-n="${k}" min="0" step="0.1" value="${val}" placeholder="${ph}"><span class="muted">s</span></span>`, name = esc(a?.name || "This audio isn't in the Library any more");
  const when = `${t.start ? `from ${vmSecs(t.start)}` : "from the start"}${t.end ? ` to ${vmSecs(t.end)}` : t.loop ? ", repeated to the end" : ""}`;
  return `<div class="vm-item" data-vs="${t.n}" role="group" aria-label="${name}"><div class="vm-kind">${VS_KINDS.find(([k]) => k === soundCounts(t))[1]}</div>
    <div class="row vm-row"><button type="button" class="ghost small icon-only" data-vs-do="listen" ${a ? "" : "disabled"} data-tip="Listen to it alone, at this volume" aria-label="Listen">▶</button>
      <div class="vm-name"><b>${name}</b><span class="muted">${a ? `${vmSecs(a.duration || 0)} long · ` : ""}${when}</span></div><span class="grow"></span>
      <button type="button" class="ghost small" data-vs-do="change">Change</button><button type="button" class="ghost small" data-vs-do="remove">Remove</button></div>
    ${a ? `<label class="vm-f"><span>Volume</span>${range("volume", 0, 300, 5, t.volume ?? 100, `${t.volume ?? 100}%`)}</label>
    <details class="pd-sec vm-more" id="${key}"><summary>When it plays, fades and repeat</summary><div class="vm-fields">
      <div class="vm-f"><span>Counts as ${help("What the studio treats it as. With Auto-ducking on (Setup → Voice), the music drops while a Voice speaks and comes back in its pauses. A Sound effect is left as loud as it is.")}</span><select data-vs-kind aria-label="Counts as">${VS_KINDS.map(([k, l]) => `<option value="${k}" ${soundCounts(t) === k ? "selected" : ""}>${l}</option>`).join("")}</select></div>
      <div class="vm-f"><span>Starts at ${help("When it begins in the video.")}</span>${secs1("start", t.start || 0)}</div>
      <div class="vm-f"><span>Stops at ${help("When it stops in the video. Empty: when it ends, or with the video.")}</span>${secs1("end", t.end || "", "end")}</div>
      <div class="vm-f"><span>Skip first ${help("How much of the audio's own beginning to leave out.")}</span>${secs1("offset", t.offset || 0)}</div>
      <div class="vm-f"><span>Fade in</span>${secs1("fade_in", t.fade_in || 0)}</div><div class="vm-f"><span>Fade out</span>${secs1("fade_out", t.fade_out || 0)}</div>
      <div class="vm-f"><span>Repeat ${help("Play it again from its beginning until it should stop.")}</span><input type="checkbox" role="switch" data-vs-loop aria-label="Repeat it" ${t.loop ? "checked" : ""}></div></div></details>` : ""}</div>`;
}
function wireSounds(r, box) {
  $("[data-vs-silent]", box)?.addEventListener("change", (e) => { KEEP_OPEN.add("re-music");
    editStep(e.target.checked ? "Kept the scenes' own voices silent" : "The scenes speak with their own voices again", `reels/${encodeURIComponent(r.id)}`, { scenes_silent: e.target.checked }, { scenes_silent: scenesSilent(r) }, pagePath(), false).catch(() => {}); });
  const taken = (id) => id === videoMusic(r)?.id && (toast("That is already the video's background music."), true);
  $("[data-vs-add]", box)?.addEventListener("click", async () => {
    const a = audioOf(await pickAudio({ title: "Add audio to the video" }));
    if (a && !taken(a.id)) setVideoSounds(r, `Added “${short(a.name, 30)}” to the video's audio`, (ts) => [...ts, newVideoSound(a)]);
  });
  $$("[data-vs]", box).forEach((row) => {
    const n = Number(row.dataset.vs), t = videoSounds(r).find((x) => x.n === n), a = audioOf(t.id), name = `“${short(a?.name || "audio", 30)}”`;
    const save = (label, more) => setVideoSounds(r, label, (ts) => ts.map((x, i) => (i === n ? { ...x, ...more } : x)));
    row.addEventListener("click", async (e) => {
      const b = e.target.closest("[data-vs-do]"), what = b?.dataset.vsDo;
      if (what === "listen") {
        const au = playToggle(`vs${n}`, audUrl(a), { btn: b, drop: true, volume: Math.min(100, Number($("[data-vs-f=volume]", row).value)) });
        if (au && t.offset) au.addEventListener("loadedmetadata", () => { au.currentTime = t.offset; }, { once: true });
      }
      if (what === "remove") setVideoSounds(r, `Took ${name} out of the video's audio`, (ts) => ts.filter((x, i) => i !== n));
      if (what === "change") { const id = await pickAudio({ title: "Choose another audio" }); if (id && id !== t.id && !taken(id)) save(`Changed ${name} to “${short(audioOf(id)?.name || "another", 30)}”`, { id, offset: 0 }); }
    });
    $$("[data-vs-f]", row).forEach((el) => { el.oninput = () => { el.nextElementSibling.textContent = `${el.value}%`; }; el.onchange = () => save(`Volume of ${name} ${el.value}%`, { volume: Number(el.value) }); });
    $$("[data-vs-n]", row).forEach((el) => el.onchange = () => {
      const k = el.dataset.vsN, v = Math.max(0, Number(el.value) || 0), now = { ...t, [k]: v };
      if (now.end && now.end < (now.start || 0) + 0.2) { el.value = t[k] || (k === "end" ? "" : 0); return toast("It must stop after it starts."); }
      save(`Changed when ${name} plays`, { [k]: v });
    });
    const kind = $("[data-vs-kind]", row), loop = $("[data-vs-loop]", row);
    if (kind) kind.onchange = () => setVideoSounds(r, `${name} counts as ${kind.selectedOptions[0].textContent.toLowerCase()}`, (ts) => ts.map((x, i) => (i === n ? asSound(x, kind.value) : x)));
    if (loop) loop.onchange = () => save(loop.checked ? `${name} repeats` : `${name} plays once`, { loop: loop.checked });
  });
}

// ---- Video music: the one song under a whole video, chosen in its card under the video (2026-12-31, owner: "remove … Background
// music tab … allow background music to be chosen via video music and then give option if one wants to use audio bridge for cuts").
// Stored as before (reel.background_music = {id, volume, fade_in, fade_out} and, since then, from and to (seconds into the song) and
// loop: false), mixed in at Compile. Each change is saved at once, as one step ↶ takes back. The core's own: it works without the
// Audio bridge, whose section (addon-strips.js) is a folded part of the card. Other audio of the video (one long voice, more music, an effect)
// is listed under it: video-sounds.js.
const VM_SOFT = { volume: 12, fade_in: 1, fade_out: 2 };   // what an unset field means (AudioMix.withBackground)
const vmSecs = (n) => `${(Math.round(n * 10) / 10).toFixed(1)} s`;
// The video's music now. A video cut to a song before 2026-12-31 has the song as one of its sounds instead (old: true): it is shown
// here too, and moves to background_music the first time something about it changes.
function videoMusic(r) {
  const b = r?.background_music;
  if (b?.id) return b;
  const t = r?.audio_bridge && (r.audio?.tracks || []).find((x) => x.id === r.audio_bridge.audio);
  return t ? { id: t.id, volume: Math.min(100, t.volume ?? 100), fade_in: Math.min(10, t.fade_in || 0), fade_out: Math.min(10, t.fade_out || 0), from: t.offset || 0, to: t.end ? (t.offset || 0) + t.end - (t.start || 0) : 0, loop: !!t.loop, old: true } : null;
}
// Saves the video's music (null: none).
function setVideoMusic(rid, label, next) {
  const r = reelFull(rid) || reelOf(rid), old = videoMusic(r)?.old, clean = next && Object.fromEntries(Object.entries(next).filter(([k]) => k !== "old"));
  const body = { background_music: clean }, before = { background_music: r.background_music ?? null };
  if (old) { body.audio = { ...r.audio, tracks: r.audio.tracks.filter((t) => t.id !== r.audio_bridge.audio) }; before.audio = r.audio; }
  return editStep(label, `reels/${encodeURIComponent(rid)}`, body, before, pagePath(), false).catch(() => {});
}
// A song in place of the one before: its volume and fades stay, its part doesn't.
function useVideoMusic(rid, id) {
  const m = videoMusic(reelFull(rid) || reelOf(rid)), { volume, fade_in, fade_out } = { ...VM_SOFT, ...(m || {}) };
  KEEP_OPEN.add("re-music");
  return setVideoMusic(rid, `Chose “${short(audioOf(id)?.name || "a song", 30)}” as the video's music`, { id, volume, fade_in, fade_out });
}
function videoMusicTool(r, scriptOnly) {
  if (scriptOnly) return null;
  const m = videoMusic(r), song = m && audioOf(m.id), others = videoSounds(r).length;
  return { id: "re-music", cls: "re-music", icon: "music", name: "Video music", todo: !!m && !song,
    state: m && !song ? "Its song is gone" : [m && `${song.name}${r.audio_bridge?.audio === m.id ? " · scenes on its beat" : ""}`, others && (m ? "and more audio" : r.audio ? "Other audio, no music" : "The project's audio")].filter(Boolean).join(" · ") || "No music yet",
    help: help("The audio over this whole video: one song or tune under every scene, and any other audio you add, such as one long voice that tells the whole story. All of it is mixed in when you compile the video. The scenes can also be made to change on the song's beat."),
    body: `<div class="vm-box" data-nodirty>
      <section class="vm-item" aria-label="Background music"><div class="vm-kind">Background music</div>${m ? vmSong(m, song) : `<div class="row vm-row"><button type="button" class="ghost" data-vm="pick">Choose music</button><span class="muted">One song or tune, quietly under the whole video.</span></div>`}
      ${m && song ? reelAddOnStrips(r) : ""}</section>
      ${soundsList(r, m)}${m && song ? "" : reelAddOnStrips(r)}</div>` };
}
function vmSong(m, song) {
  const v = { ...VM_SOFT, from: 0, to: 0, loop: true, ...m }, max = song ? Math.max(2, Math.floor(song.duration * 10) / 10) : 0;
  const range = (k, lo, hi, step, val, says) => `<input type="range" data-vm-f="${k}" min="${lo}" max="${hi}" step="${step}" value="${val}"><output>${says}</output>`;
  return `<div class="row vm-row"><button type="button" class="ghost small icon-only" data-vm="listen" data-tip="Listen to it alone: the part the video plays, at this volume" aria-label="Listen">▶</button>
      <div class="vm-name"><b>${esc(song?.name || "This song isn't in the Library any more")}</b>${song ? `<span class="muted">${vmSecs(song.duration)}</span>` : ""}</div><span class="grow"></span>
      <button type="button" class="ghost small" data-vm="pick">Change</button><button type="button" class="ghost small" data-vm="none">Remove</button></div>
    ${song ? `<label class="vm-f"><span>Volume</span>${range("volume", 0, 100, 1, v.volume, `${v.volume}%`)}</label>
    <details class="pd-sec vm-more" id="re-music-more"><summary>Part of the song, fades and repeat</summary><div class="vm-fields">
      <div class="vm-f"><span>Starts at ${help("Where in the song the video begins. Move it to skip a slow beginning and use the song's best part.")}</span>${range("from", 0, max - 1, 0.1, v.from, vmSecs(v.from))}</div>
      <div class="vm-f"><span>Stops at ${help("Where in the song the music ends. After that the video has no music. Leave it at the far right to play to the song's end.")}</span>${range("to", 1, max, 0.1, v.to || max, v.to ? vmSecs(v.to) : "its end")}</div>
      <div class="vm-f"><span>Fade in ${help("How many seconds the music takes to rise from silence at the start of the video.")}</span>${range("fade_in", 0, 10, 0.5, v.fade_in, vmSecs(v.fade_in))}</div>
      <div class="vm-f"><span>Fade out ${help("How many seconds the music takes to sink to silence at the end.")}</span>${range("fade_out", 0, 10, 0.5, v.fade_out, vmSecs(v.fade_out))}</div>
      <div class="vm-f"><span>Repeat ${help("When the video is longer than the song, the song plays again from its beginning. It does not repeat when Stops at is set. While the scenes follow the song's beat it plays once.")}</span><input type="checkbox" role="switch" data-vm-loop aria-label="Repeat the song" ${v.loop !== false && !v.to ? "checked" : ""} ${v.to ? "disabled" : ""}></div></div></details>` : ""}`;
}
function wireVideoMusic(r) {
  const box = $("#re-music .vm-box");
  if (!box) return;
  const m = videoMusic(r), song = m && audioOf(m.id), save = (what, more) => setVideoMusic(r.id, what, { ...VM_SOFT, ...m, ...more });
  box.addEventListener("click", async (e) => {
    const b = e.target.closest("[data-vm]"), what = b?.dataset.vm;
    if (what === "listen" && song) {
      const au = playToggle("vm", audUrl(song), { btn: b, drop: true, volume: Number($("[data-vm-f=volume]", box).value), time: (a) => { if (m.to && a.currentTime >= m.to) listenStop(); } });
      if (au && m.from) au.addEventListener("loadedmetadata", () => { au.currentTime = m.from; }, { once: true });
    }
    if (what === "none") setVideoMusic(r.id, "Took the video's music off", null);
    if (what === "pick") { const id = await pickAudio({ title: "Choose the video's music" }); if (!id || id === m?.id) return; if (videoSounds(r).some((t) => t.id === id)) toast("That audio is already in this video, under Other audio."); else useVideoMusic(r.id, id); }
  });
  wireSounds(r, box);
  $$("[data-vm-f]", box).forEach((el) => {
    const k = el.dataset.vmF, say = () => { const n = Number(el.value); return k === "volume" ? `${n}%` : k === "to" && n >= Number(el.max) ? "its end" : vmSecs(n); };
    el.oninput = () => { el.nextElementSibling.textContent = say(); };
    el.onchange = () => {
      const n = Number(el.value), to = m.to || 0;
      if (k === "from") return save(`The music starts ${vmSecs(n)} into the song`, { from: n, to: to && to < n + 1 ? 0 : to });
      if (k === "to") return save(`The music stops at ${say()}`, { to: n >= Number(el.max) ? 0 : Math.max((m.from || 0) + 1, n) });
      save(`${{ volume: "Music volume", fade_in: "Music fade in", fade_out: "Music fade out" }[k]} ${say()}`, { [k]: n });
    };
  });
  const loop = $("[data-vm-loop]", box);
  if (loop) loop.onchange = () => save(loop.checked ? "The music repeats" : "The music plays once", { loop: loop.checked });
}

// ---- Audio bridge: the strip under the Clips editor's timeline. Pick a song, find its beats, choose the part of the song
// to use, and press "Use these beats": each scene's Length moves to a beat, the song becomes the video's music, and every
// scene gets the song's beats as moments of its own. Scene edges can then be dragged along the song. Each change is one
// step that ↶ takes back. Turning the strip off keeps the cuts. What it saves is ordinary, so a studio without the add-on
// plays and builds the video the same.
const ABS_HELP = "Cut this video's scenes to a song. Pick a song (music from your Library), find its beats once, choose the part of the song to use, and press Use these beats. Each scene then ends on a beat, the song plays as the video's music (lowered under the voices when auto-ducking is on), and each scene can start its pictures and words on the song's beats. Drag a scene's end along the song to move it: it snaps to the nearest beat. With the strip focused, [ and ] choose a scene's end and the arrow keys move it a beat. Turning it off keeps the scene lengths and the music.";
const ABS_SNAPS = [["all", "Every beat"], ["strong", "Strong beats"], ["off", "No snapping"]];
const ABS = { sig: {}, wait: {}, setup: {} };   // last seen scene order and lengths (for the moments), and the setup being chosen, per video
const absUrl = (rid, what = "") => `audio-bridge/videos/${encodeURIComponent(rid)}${what ? `/${what}` : ""}`;
const absName = (n) => esc(short(n || "this scene", 40));
// The moments follow the scenes: after a reorder or a length change elsewhere, the scenes' beat marks are written again
// from where each scene now starts (a moment later, so many changes make one).
function absWatch(r) {
  if (!r?.audio_bridge || !r.clips) return;
  const sig = r.clips.filter((c) => !c.edit?.skip).map((c) => `${c.id}:${sceneSecs(c)}`).join("|");
  if (ABS.sig[r.id] === sig) return;
  ABS.sig[r.id] = sig;
  clearTimeout(ABS.wait[r.id]);
  ABS.wait[r.id] = setTimeout(() => sendToStudio("POST", absUrl(r.id, "marks")).then((o) => o?.changed && refresh(true)).catch(() => {}), 800);
}
// One change to the video, as one step ↶ takes back: the server answers what was there before, and Undo puts that back.
async function absChange(label, rid, what, body) {
  let before = null;
  return act(label, async () => { const o = await call("POST", absUrl(rid, what), body); before = o.before; return o; },
    async () => { if (before) await call("POST", absUrl(rid, "restore"), { before }); });
}
async function absShow(host, rid) {
  host.innerHTML = `<p class="muted">Loading…</p>`;
  const st = await sendToStudio("GET", absUrl(rid)).catch(() => null);
  if (!st) { host.innerHTML = `<div class="err">Couldn't read this video's cuts.</div>`; return; }
  if (!st.audio_bridge || ABS.setup[rid]) return absSetup(host, rid, st);
  return absOn(host, rid, st);
}
// Choosing the song, its part, and how to snap.
async function absSetup(host, rid, st) {
  const was = st.audio_bridge || {}, s = (ABS.setup[rid] ||= { audio: was.audio || "", from: was.from || 0, to: was.to || 0, bar: was.bar || 4, snap: was.snap || "all" });
  const song = s.audio ? audioOf(s.audio) : null, beats = song ? await abBeats(song.id).catch(() => null) : null;
  host.innerHTML = `<div class="abs-box"><div class="row abs-top"><b>Cut the scenes to a song</b>${help(ABS_HELP)}</div>
    <div class="abs-line"><span>Song:</span> ${song ? `<b>${esc(song.name)}</b> <span class="muted">· ${secs(song.duration)} s</span>` : `<span class="muted">none chosen</span>`}
      <button type="button" class="ghost small" data-abs="pick">${song ? "Choose another" : "Choose a song"}</button></div>
    ${song ? `<div class="abs-line abs-beats">${beats ? `<span>${esc(beats.say || "Check these by ear")} · ${beats.tempo ? `about ${Math.round(beats.tempo)} beats a minute` : `${beats.beats.length} beats`}</span>` : `<span class="muted">Its beats haven't been found yet.</span>`}
      <button type="button" class="ghost small" data-abs="find">${beats ? "Find again" : "Find beats"}</button></div>` : ""}
    ${song && beats ? `<details class="abs-more"><summary>Part of the song, bar and snapping</summary><div class="abs-grid">
      <label>Start at <input type="number" min="0" step="0.1" value="${s.from}" data-abs-in="from" aria-label="Where the part starts, in seconds"> s</label>
      <label data-tip="Leave at 0 to use the song to its end">End at <input type="number" min="0" step="0.1" value="${s.to}" data-abs-in="to" aria-label="Where the part ends, in seconds (0: the end)"> s</label>
      <label>Beats in a bar <select data-abs-in="bar">${AB_BARS.map((b) => `<option ${b === s.bar ? "selected" : ""}>${b}</option>`).join("")}</select></label>
      <label>Scene ends snap to <select data-abs-in="snap">${ABS_SNAPS.map(([k, l]) => `<option value="${k}" ${k === s.snap ? "selected" : ""}>${l}</option>`).join("")}</select></label></div></details>
      <div class="row abs-acts"><button type="button" class="small" data-abs="use">Use these beats</button>${st.audio_bridge ? `<button type="button" class="ghost small" data-abs="back">Back</button>` : ""}</div>` : ""}
    <p class="abs-say muted" aria-live="polite"></p></div>`;
  const say = (t) => { host.querySelector(".abs-say").textContent = t; };
  host.querySelectorAll("[data-abs-in]").forEach((el) => el.addEventListener("change", () => { const k = el.dataset.absIn; s[k] = k === "snap" ? el.value : Number(el.value) || 0; }));
  host.onclick = async (e) => {
    const b = e.target.closest("[data-abs]");
    if (!b) return;
    const what = b.dataset.abs;
    if (what === "pick") { const id = await pickAudio({ title: "Choose the song" }); if (id) { s.audio = id; absSetup(host, rid, st); } return; }
    if (what === "back") { delete ABS.setup[rid]; return absShow(host, rid); }
    if (what === "find") {
      say("Listening for the beat…");
      b.disabled = true;
      try { const got = await abFind(song.id, s.bar, (p) => say(`Listening for the beat… ${Math.round(p * 100)} %`)); say(got === "cancelled" ? "Stopped." : got ? "" : "No steady beat found. You can tap the beats in Library → Audio → Edit → Beats."); }
      catch (err) { say(String(err.message || err)); }
      return absSetup(host, rid, st);
    }
    if (what === "use") {
      if (s.to && s.to < s.from + 1) return say("The part needs to end at least a second after it starts.");
      const now = await sendToStudio("GET", absUrl(rid)).catch(() => st);
      const others = (now.other_music || []).filter(Boolean);
      const own = now.audio_bridge?.audio === s.audio ? [] : others;
      let replace = false;
      if (own.length) {
        const a = await askLimit({ title: "Use the song in place of this video's music?", text: `This video has music already: ${own.join(", ")}. The song takes its place. ↶ puts it back.`, choices: [{ value: "no", label: "Keep the music" }, { value: "yes", label: "Use the song", primary: true }] });
        if (a !== "yes") return;
        replace = true;
      }
      b.disabled = true;
      try { await absChange(`Cut “${short(song.name, 30)}” into the scenes`, rid, "cut", { ...s, replace }); delete ABS.setup[rid]; }
      catch { b.disabled = false; }
    }
  };
}
// The strip once a song is in use: the picture, warnings, Suggest cuts, and turning it off.
async function absOn(host, rid, st) {
  const s = st.audio_bridge, song = st.song, wave = song ? await abPeaks(song.id).catch(() => null) : null;
  const P = { rid, from: s.from || 0, snap: s.snap || "all", beats: st.beats || [], strong: st.strong || [], scenes: st.scenes, lengths: st.scenes.map((x) => x.length), wave,
    partEnd: song ? (s.to || song.duration) - (s.from || 0) : 0 };
  const warns = [];
  if (!song) warns.push(`<li class="warn">The song isn't in this studio any more. The scenes keep their lengths.</li>`);
  if (st.no_beats) warns.push(`<li class="warn">The song's beats aren't kept any more. Find them again in Library → Audio → Edit → Beats.</li>`);
  st.scenes.forEach((x) => {
    if (x.off_beat) warns.push(`<li>${absName(x.name)} ends off the beat.</li>`);
    if (x.voice_too_long) warns.push(`<li class="warn">${absName(x.name)}'s voice needs ${secs(x.voice)} s, but the scene is now ${secs(x.length)} s. Its end needs moving later, or the voice will be cut short.</li>`);
    if (x.make_again) warns.push(`<li>${absName(x.name)} was made at another length. Making it again matches it to the cut.</li>`);
    if (x.fixed) warns.push(`<li class="muted">${absName(x.name)} keeps its length (${esc(x.why)}).</li>`);
  });
  host.innerHTML = `<div class="abs-box"><div class="row abs-top"><b>${song ? esc(song.name) : "A song that's gone"}</b><span class="muted">${s.from ? `from ${secs(s.from)} s` : "from the start"}${s.to ? ` to ${secs(s.to)} s` : ""}</span>
      <label class="abs-snap">Snap to <select data-abs-snap aria-label="What a dragged scene end snaps to">${ABS_SNAPS.map(([k, l]) => `<option value="${k}" ${k === P.snap ? "selected" : ""}>${l}</option>`).join("")}</select></label>${help(ABS_HELP)}</div>
    ${st.changed ? `<div class="abs-changed"><span>This song's beats have changed.</span> <button type="button" class="small" data-abs="again">Cut to the new beats</button></div>` : ""}
    <canvas class="abs-canvas" tabindex="0" role="img" aria-label="The song with the scenes along it. [ and ] choose a scene's end, the arrow keys move it a beat."></canvas>
    ${warns.length ? `<ul class="abs-warns">${warns.join("")}</ul>` : ""}
    <details class="abs-more abs-suggest"><summary>Suggest cuts</summary><div class="abs-suggest-host"></div></details>
    <div class="row abs-acts"><button type="button" class="ghost small" data-abs="setup">Change the song or part</button><button type="button" class="ghost small" data-abs="off" data-tip="The scenes keep their lengths and the music stays">Turn off</button></div></div>`;
  const cv = host.querySelector(".abs-canvas");
  if (song && P.beats.length) absWire(P, cv, (lengths) => absSave(P, s, lengths));
  else cv.hidden = true;
  host.querySelector("[data-abs-snap]").onchange = (e) => { P.snap = e.target.value; absChange("Changed what scene ends snap to", rid, "cut", { ...s, snap: P.snap, lengths: absLengths(P, P.lengths) }).catch(() => {}); };
  lazySection(host.querySelector(".abs-suggest"), () => absSuggest(host.querySelector(".abs-suggest-host"), P, cv, (lengths) => absSave(P, s, lengths, "Applied suggested cuts")));
  host.onclick = (e) => {
    const b = e.target.closest("[data-abs]");
    if (!b) return;
    if (b.dataset.abs === "setup") { ABS.setup[rid] = { ...s }; return absShow(host, rid); }
    if (b.dataset.abs === "off") return absChange("Turned the Audio bridge off for this video", rid, "off").catch(() => {});
    if (b.dataset.abs === "again") return absChange("Cut the scenes to the song's new beats", rid, "cut", { ...s, replace: true }).catch(() => {});
  };
}
const absLengths = (P, lengths) => Object.fromEntries(P.scenes.map((x, i) => [x.id, Math.round(lengths[i] * 10000) / 10000]));
function absSave(P, s, lengths, label = "Moved a scene's end to a beat") {
  return absChange(label, P.rid, "cut", { ...s, snap: P.snap, lengths: absLengths(P, lengths), replace: true }).catch(() => {});
}

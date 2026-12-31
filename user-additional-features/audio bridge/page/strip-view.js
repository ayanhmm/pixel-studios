// ---- Audio bridge: the section's layout. Without music: that it is chosen above. Before its beats: Find beats. Then the
// board: the song's beat, the picture with its key, the chosen scene, what needs a look, how often scenes change, and Apply.
const absSteps = (on) => `<ol class="abs-steps">${["Find the song's beats", "Pick how often scenes change", "Apply"].map((t, i) => `<li class="${i === on ? "on" : i < on ? "done" : ""}"><b>${i + 1}</b> ${t}</li>`).join("")}</ol>`;
// No music yet (it is chosen above, in the same card), or its song is gone.
function absNoSong(host, rid, st, D) {
  const ready = (S.audio || []).filter((a) => abHasBeats(a.id) && !a.hidden).slice(0, 6), on = st.audio_bridge;
  host.innerHTML = `<div class="abs-box">${on ? `<div class="abs-note warn"><span>The scenes still have the lengths they got from a song that isn't the video's music any more.</span><button type="button" class="small" data-abs="off">Stop following it</button></div>` : ""}
    <p class="abs-lead">Choose the video's music above first. Then the scenes can change on its beat. ${help(ABS_HELP)}</p>
    ${ready.length ? `<div class="abs-ready"><span class="muted">Or take a song with its beats already found</span><div class="abs-songs">${ready.map((a) => `<button type="button" class="ghost small" data-abs-song="${esc(a.id)}">${esc(short(a.name, 44))} <span class="muted">${absSecs(a.duration)}</span></button>`).join("")}</div></div>` : ""}</div>`;
  host.onclick = (e) => {
    const song = e.target.closest("[data-abs-song]");
    if (song) return useVideoMusic(rid, song.dataset.absSong);
    if (e.target.closest('[data-abs="off"]')) absOff({ rid, st, D });
  };
}
// The song's beat: its speed, how clear it is, and checking it by ear.
function absSongRow(beats) {
  const clear = beats.confidence !== "check";
  return `<div class="abs-song"><b>${beats.tempo ? `About ${Math.round(beats.tempo)} beats a minute` : "Its beats are found"}</b>
    <span class="badge ${clear ? "ready" : "waiting"}">${clear ? "Clear beat" : "Soft beat"}</span>${help(clear ? "Clear beat: the song has a strong, regular beat, so the studio is sure where its beats are." : "Soft beat: the song has no strong drum, so some beats may be in the wrong place. Press Check the beats and listen.")}
    <span class="grow"></span><button type="button" class="ghost small" data-abs="beats">Check the beats</button>${help("Opens the song and plays it with a click on every beat the studio found. If a click sounds wrong, you can move, add or take away beats there.")}</div>`;
}
function absFindFirst(host, rid, st, D, song) {
  host.innerHTML = `<div class="abs-box">${st.audio_bridge ? `<div class="abs-note"><span>The scenes still follow ${absSongWas(st)}. Find this song's beats to make them follow it, or stop.</span><button type="button" class="ghost small" data-abs="off">Stop following it</button></div>` : ""}${absSteps(0)}
    <p class="abs-lead">The studio listens to the song once and marks each beat. It works best with drums or a steady rhythm. ${help(ABS_HELP)}</p>
    <div class="row abs-acts"><button type="button" data-abs="find">Find beats</button><button type="button" class="ghost" data-abs="beats">Tap them yourself</button>${help("Play the song and tap a key or the button each time you feel the beat. Use it when the studio can't hear a beat.")}</div>
    <p class="abs-say muted" aria-live="polite"></p></div>`;
  const say = (h) => { const p = host.querySelector(".abs-say"); if (p) p.innerHTML = h; };
  host.onclick = async (e) => {
    const b = e.target.closest("[data-abs]"), what = b?.dataset.abs;
    if (what === "beats") return mediaEdit("audio", song.id, "beats");
    if (what === "cancel") return abCancel();
    if (what === "off") return absOff({ rid, st, D });
    if (what !== "find") return;
    b.disabled = true;
    say(`Listening for the beat… <progress max="1" value="0" class="ab-progress" aria-label="How far it has listened"></progress> <button type="button" class="ghost small" data-abs="cancel">Cancel</button>`);
    try {
      const got = await abFind(song.id, 4, (p) => { const bar = host.querySelector(".ab-progress"); if (bar) bar.value = p; });
      if (got && got !== "cancelled") return host.isConnected && absShow(host, rid);
      say(got ? "Stopped." : "This song has no steady beat. Choose another one above, or press “Tap them yourself” and tap along.");
    } catch (err) { say(esc(String(err.message || err))); }
    b.disabled = false;
  };
}
const ABS_KEY = [["cut", "Scene ends here (drag it)"], ["beat", "Beat"], ["strong", "Strong beat"], ["voice", "Voice"], ["short", "Voice doesn't fit"]];
function absBoardHtml(P) {
  const { D, kept, saved } = P, open = (k) => (D.open.has(k) ? "open" : "");
  return `<div class="abs-box">${saved ? "" : absSteps(1)}${absSongRow(kept)}
    <h4 class="abs-h">Your scenes along the song ${help("The boxes are your scenes, as wide as they are long. The dots under them are the song's beats, and the big dots are the strong ones (the first beat of each bar). A blue line is where one scene ends and the next begins: it feels right when it stands on a dot. Click a box to choose a scene. Drag a blue handle to end a scene on another beat.")}</h4>
    <div class="abs-stage"><div class="abs-screen" hidden><video muted playsinline></video><video muted playsinline></video><span class="abs-screen-n"></span></div>
      <div class="abs-pic"><div class="row abs-bar"><button type="button" class="abs-play" data-abs="play">▶ Play</button>${help("Plays the song, the voices and the scenes with the cuts shown in the picture, before anything is saved. It is a quick listen, not the finished sound.")}
        <label class="check"><input type="checkbox" role="switch" data-abs-on="voices" ${D.voices ? "checked" : ""}> Hear the voices</label>${help("Off: Play leaves the scenes' voices out, so you can hear the music and the cuts alone. The video itself doesn't change.")}
        <label class="check"><input type="checkbox" role="switch" data-abs-on="click" ${D.click ? "checked" : ""}> Click when the scene changes</label>${help("On: Play makes a short click each time a scene changes, so you can hear whether it falls on the beat. The click is never in the video.")}
        <span class="abs-time muted"></span><span class="grow"></span>
        <button type="button" class="ghost small icon-only" data-abs="out" data-tip="See more of the video" aria-label="Zoom out">−</button>
        <button type="button" class="ghost small" data-abs="fit" data-tip="See the whole video">Whole video</button>
        <button type="button" class="ghost small icon-only" data-abs="in" data-tip="Look closer" aria-label="Zoom in">＋</button></div>
      <canvas class="abs-canvas" tabindex="0" role="application" aria-label="The scenes along the song. [ and ] choose a scene, the arrow keys move its end a beat, Space plays."></canvas>
      <input type="range" class="abs-where" min="0" max="1000" value="0" aria-label="Which part of the video is shown">
      <div class="abs-key">${ABS_KEY.map(([k, t]) => `<span><i class="abs-k ${k}"></i>${t}</span>`).join("")}</div></div></div>
    <div class="abs-chosen" aria-live="polite"></div>
    <div class="abs-problems"></div>
    <h4 class="abs-h">How often should the scenes change? ${help("Close to now: every scene keeps about its length and only moves to the nearest beat. Strong beats: the same, but only on the first beat of a bar, which feels heavier. Fastest, Fast, Steady and Slow: a new scene every 1, 2, 4 or 8 beats, whatever the lengths are now. A scene is never made shorter than its voice, so a long line can hold a scene for more beats. Nothing is saved until you press Apply.")}</h4>
    <div class="abs-paces" role="group" aria-label="How often the scenes change">${absPaces(P)}</div>
    <div class="abs-apply" aria-live="polite"></div>
    <details class="abs-more" data-abs-fold="part" ${open("part")}><summary>More choices</summary>${absPartHtml(P)}</details>
    ${P.st.audio_bridge ? `<div class="row abs-foot"><span class="grow"></span><button type="button" class="ghost small" data-abs="off">Stop following the beat</button>${help("The scenes no longer follow the song. The music stays. You can keep the scenes' lengths as they are now, or put back the ones from before.")}</div>` : ""}</div>`;
}
// Everything the board needs, then its parts wired together. P.lengths: as saved; P.preview: a choice being looked at, not saved.
async function absBoard(host, rid, st, D, song, kept) {
  const saved = st.audio_bridge?.audio === song.id, wave = await abPeaks(song.id).catch(() => null);
  const moved = saved && ((st.audio_bridge.from || 0) !== D.from || (st.audio_bridge.to || 0) !== D.to);   // the music starts or stops elsewhere since
  if ((!saved || moved) && !D.pace && !D.quiet) D.pace = "near";
  const inPart = (ts) => (ts || []).filter((b) => b >= D.from - 1e-6 && (!D.to || b <= D.to)).map((b) => Math.max(0, b - D.from));
  const P = { host, rid, st, D, song, kept, saved, moved, wave, from: D.from, beats: inPart(kept.beats), strong: inPart(kept.strong), scenes: st.scenes, lengths: st.scenes.map((x) => x.length), preview: null,
    clips: new Map((absReel(rid)?.clips || []).map((c) => [c.id, c])), partEnd: (D.to || song.duration) - D.from };
  if (D.pace) P.preview = await absSuggested(P);
  host.innerHTML = absBoardHtml(P);
  P.cv = host.querySelector(".abs-canvas");
  P.say = () => { absChosen(P); absProblems(P); absApplyRow(P); absDraw(P); };
  absWire(P); absWirePlay(P); absWirePace(P);
  host.onclick = (e) => {
    const b = e.target.closest("[data-abs]"), what = b?.dataset.abs;
    if (!what) return;
    if (what === "beats") { absStop(); return mediaEdit("audio", song.id, "beats"); }
    if (what === "off") return absOff(P);
    if (what === "fit") { D.view = null; return absDraw(P); }
    if (what === "in" || what === "out") return absZoom(P, what === "in" ? 0.6 : 1 / 0.6);
    P.press?.[what]?.(b);
  };
  host.querySelectorAll("[data-abs-fold]").forEach((d) => d.addEventListener("toggle", () => D.open[d.open ? "add" : "delete"](d.dataset.absFold)));
  P.say();
}

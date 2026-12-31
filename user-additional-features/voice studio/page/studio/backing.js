// ---- (2026-12-30, owner) Backing music: a song that plays while you record, so you can sing or rap in time. One audio clock
// (the page's AudioContext) plays the music and times the take: a take keeps backing_at, where in the song it started, worked
// out from when the recorder really started, less the time the sound takes to reach the speakers (outputLatency) and the
// microphone's own delay where the browser says it. Pausing pauses both. With Save with the voice on, the server mixes the one
// take and the music into one song on the beat (BackingMix). From a scene the music is only to sing along to. With no backing
// music chosen, nothing here runs and the studio records exactly as before.
const VS_BK = { url: "", buf: null, src: null, gain: null, t0: 0, from: 0, clicks: [] };
const VS_BK0 = { audio: "", from: 0, listen: 60, count_in: 1, nudge: 0, save: false, volume: 70 };
const vsBkMusic = () => [...(S.audio || [])].filter((a) => a.kind === "music").sort((a, b) => String(a.name).localeCompare(String(b.name)));
const vsBkBeat = (a) => { const r = a?.rhythm; return { beat: r?.tempo ? 60 / r.tempo : 0.5, bar: r?.bar || 4, first: r?.first || 0 }; };

function vsBackingHtml(opts) {
  const songs = vsBkMusic();
  return `<details class="vs-backing"><summary>Backing music <span class="vs-bk-say muted">None</span></summary>
    <div class="ss-grid" style="margin-top:6px">
      <label>Music ${help("Music that plays while you record, so you can sing or rap in time. Wear headphones, or the microphone will pick it up too. Turn on Save with the voice to keep both as one song.")}</label>
      <select class="vs-bk-audio" aria-label="Backing music"><option value="">None</option>${songs.map((a) => `<option value="${esc(a.id)}">${esc(a.name)}</option>`).join("")}</select>
      <label>Start from</label><span class="row" style="gap:6px"><input type="number" class="vs-bk-from" min="0" max="600" step="0.1" style="width:6em" aria-label="Start the music from, in seconds" data-tip="Where in the music to start (seconds)"><button type="button" class="ghost small vs-bk-hear" data-tip="Plays the music from there">▶ Hear it</button></span>
      <label>Loudness while recording</label><input type="range" class="vs-bk-listen" min="0" max="100" step="5" aria-label="Loudness of the music while recording" data-tip="How loud the music is in your headphones while you record">
      <label>Count in</label><select class="vs-bk-count" aria-label="Count in" data-tip="Clicks on the beat, and the music before your start, so you come in on time"><option value="0">None</option><option value="1">1 bar</option><option value="2">2 bars</option></select>
      <label>Move my voice</label><span class="row" style="gap:6px"><span class="muted">earlier</span><input type="range" class="vs-bk-nudge" min="-300" max="300" step="10" aria-label="Move my voice earlier or later, in milliseconds" data-tip="If your voice sounds a little early or late against the music, move it here"><span class="muted">later</span><span class="vs-bk-nudge-v muted"></span></span>
      ${opts.target ? `<span></span><span class="muted" style="font-size:var(--size-note)">For a scene the music is only to sing along to: the scene's voice is saved without it.</span>`
        : `<label>Save with the voice</label><label class="check" style="margin:0"><input type="checkbox" role="switch" class="vs-bk-save"> One song: your take and the music</label>
      <label class="vs-bk-vol-l">Music loudness</label><input type="range" class="vs-bk-vol" min="0" max="200" step="5" aria-label="Loudness of the music in the song" data-tip="How loud the music is under your voice in the saved song">`}
    </div><div class="vs-bk-note muted" style="font-size:var(--size-note)"></div></details>`;
}

// what the section shows, from VS.st.backing (after a change, Undo or Redo)
function vsBackingPaint(root) {
  const box = $(".vs-backing", root); if (!box) return;
  const b = VS.st.backing, on = !!b?.audio, x = { ...VS_BK0, ...(b || {}) }, a = on ? audioOf(x.audio) : null;
  $(".vs-bk-say", box).textContent = on ? (a?.name || "a missing audio") : "None";
  $(".vs-bk-audio", box).value = on ? x.audio : "";
  $(".vs-bk-from", box).value = x.from; $(".vs-bk-listen", box).value = x.listen; $(".vs-bk-count", box).value = String(x.count_in); $(".vs-bk-nudge", box).value = x.nudge;
  $(".vs-bk-nudge-v", box).textContent = x.nudge ? `${x.nudge > 0 ? "+" : ""}${x.nudge} ms` : "";
  if ($(".vs-bk-save", box)) { $(".vs-bk-save", box).checked = !!x.save; $(".vs-bk-vol", box).value = x.volume; $(".vs-bk-vol", box).hidden = $(".vs-bk-vol-l", box).hidden = !x.save; }
  $$("input:not(.vs-bk-audio), select:not(.vs-bk-audio), button", box).forEach((el) => { if (!el.closest("summary")) el.disabled = !on; });
  const steady = on && x.save;
  $(".vs-bk-note", box).textContent = !on ? "" : !a ? "That music isn't in the library any more." : steady
    ? (VS.st.pieces.length === 1 && VS.st.pieces[0].backing_at != null ? "Saved as one song with its words timed. The take keeps its place on the beat, so its speed stays at 1× and silence at its start isn't cut."
      : "Keep one take recorded with this music to save them as one song.") : "Wear headphones, or the microphone will pick up the music too.";
  $$(".vs-speed, .vs-speed input, [data-vc='trim_silence']", root).forEach((el) => { if (el.matches("input")) { el.disabled = steady; el.title = steady ? "Kept as recorded so the voice stays on the beat" : ""; } });
}

function vsBackingWire(root) {
  const box = $(".vs-backing", root); if (!box) return;
  const set = (k, v) => { vsSnap(); VS.st.backing = { ...VS_BK0, ...(VS.st.backing || {}), [k]: v }; if (!VS.st.backing.audio) VS.st.backing = null; vsChanged(root, "takes"); };
  $(".vs-bk-audio", box).onchange = (e) => set("audio", e.target.value);
  $(".vs-bk-from", box).onchange = (e) => set("from", Math.max(0, Math.min(600, Number(e.target.value) || 0)));
  $(".vs-bk-listen", box).onchange = (e) => set("listen", Number(e.target.value));
  $(".vs-bk-count", box).onchange = (e) => set("count_in", Number(e.target.value));
  $(".vs-bk-nudge", box).oninput = (e) => { $(".vs-bk-nudge-v", box).textContent = `${e.target.value > 0 ? "+" : ""}${e.target.value} ms`; };
  $(".vs-bk-nudge", box).onchange = (e) => set("nudge", Number(e.target.value));
  if ($(".vs-bk-save", box)) { $(".vs-bk-save", box).onchange = (e) => set("save", e.target.checked); $(".vs-bk-vol", box).onchange = (e) => set("volume", Number(e.target.value)); }
  $(".vs-bk-hear", box).onclick = async (e) => { if (VS_BK.src) return vsBackingStop(); const t = e.currentTarget; t.textContent = "⏸ Stop"; await vsBackingPlay(VS.st.backing.from, 0); VS_BK.onEnd = () => { t.textContent = "▶ Hear it"; }; };
  vsBackingPaint(root);
}

async function vsBackingBuffer(a) {
  const url = audUrl(a);
  if (VS_BK.url !== url) { const ab = await fetch(url).then((r) => r.arrayBuffer()); VS_BK.buf = await vsAc().decodeAudioData(ab); VS_BK.url = url; }
  return VS_BK.buf;
}
// plays the music from `at` seconds of it, at ctx time `when` (0: now); returns the ctx time it starts
async function vsBackingPlay(at, when = 0, clicks = []) {
  vsBackingStop();
  const b = { ...VS_BK0, ...(VS.st.backing || {}) }, a = audioOf(b.audio); if (!a) return 0;
  const ac = vsAc(); await ac.resume?.();
  const buf = await vsBackingBuffer(a);
  const g = ac.createGain(); g.gain.value = b.listen / 100; g.connect(ac.destination);
  const src = ac.createBufferSource(); src.buffer = buf; src.connect(g);
  const t0 = Math.max(when, ac.currentTime + 0.05);
  src.start(t0, Math.min(at, buf.duration)); src.onended = () => { if (VS_BK.src === src) { VS_BK.src = null; VS_BK.onEnd?.(); VS_BK.onEnd = null; } };
  VS_BK.clicks = clicks.map((t, n) => { const o = ac.createOscillator(), cg = ac.createGain(); o.frequency.value = n % 4 ? 1000 : 1500; cg.gain.setValueAtTime(0.0001, t); cg.gain.exponentialRampToValueAtTime(0.4, t + 0.005); cg.gain.exponentialRampToValueAtTime(0.0001, t + 0.06); o.connect(cg); cg.connect(ac.destination); o.start(t); o.stop(t + 0.08); return o; });
  Object.assign(VS_BK, { src, gain: g, t0, from: at });
  return t0;
}
const vsBackingPos = () => VS_BK.src ? VS_BK.from + Math.max(0, vsAc().currentTime - VS_BK.t0) : VS_BK.from;
function vsBackingStop() { const s = VS_BK.src; VS_BK.src = null; VS_BK.clicks.forEach((o) => { try { o.stop(); } catch { /* done */ } }); VS_BK.clicks = []; try { s?.stop(); } catch { /* done */ } if (s) { VS_BK.onEnd?.(); VS_BK.onEnd = null; } }
// the sound's delay on its way out of the speakers and in from the microphone (seconds), where the browser says them
const vsBackingLatency = () => { const ac = vsAc(), tr = VS_REC.stream?.getAudioTracks?.()[0]; return (ac.outputLatency || ac.baseLatency || 0) + (tr?.getSettings?.().latency || 0); };

// a take with backing music: the music (with its count-in) starts, then the recorder at the chosen place; returns when it records
async function vsBackingRecord(rec) {
  const b = { ...VS_BK0, ...VS.st.backing }, a = audioOf(b.audio), { beat, bar } = vsBkBeat(a), lead = b.count_in * bar * beat;
  const start = Math.max(0, b.from - lead), ac = vsAc();
  const t0 = ac.currentTime + 0.15, at = t0 + (b.from - start), clicks = [];
  for (let t = at - lead; t < at - 0.001; t += beat) clicks.push(t);
  await vsBackingPlay(start, t0, clicks);
  await new Promise((r) => setTimeout(r, Math.max(0, (at - ac.currentTime) * 1000)));
  rec.onstart = () => { VS_REC.backingAt = +(start + (ac.currentTime - VS_BK.t0) - vsBackingLatency()).toFixed(3); };
}
// Pause and Go on: the music stops and starts again where it was, with the recorder
async function vsBackingPause(on) {
  if (!VS.st.backing?.audio) return;
  if (on) { const p = vsBackingPos(); vsBackingStop(); VS_BK.from = p; return; }
  await vsBackingPlay(VS_BK.from, vsAc().currentTime + 0.05);
}

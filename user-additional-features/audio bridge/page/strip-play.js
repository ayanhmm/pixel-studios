// ---- Audio bridge: hearing (and seeing) the cuts before they are saved. The song from its part's start, each scene's voice where
// it starts, the song lower while someone speaks, the scenes' own videos changing on the screen beside the picture, and a
// click at each change if asked. A quick listen, not the finished sound.
const ABS_PLAY = { stop: null };
const absStop = () => { const f = ABS_PLAY.stop; ABS_PLAY.stop = null; f?.(); };
// A scene's sounds: its voice a moment in, and the pieces after it.
function absVoices(c) {
  const out = [];
  let at = 0.15;
  if (c?.voice?.file) { out.push({ at, file: c.voice.file, secs: Number(c.voice.duration) || 0 }); at += Number(c.voice.duration) || 0; }
  for (const x of c?.voice_more || []) { at += Math.max(0, Number(x.offset) || 0); if (x.file) out.push({ at, file: x.file, secs: Number(x.duration) || 0 }); at += Number(x.duration) || 0; }
  return out;
}
function absWirePlay(P) {
  const { D, host, song } = P, $h = (s) => host.querySelector(s), btn = $h(".abs-play"), time = $h(".abs-time"), screen = $h(".abs-screen"), [va, vb] = screen.querySelectorAll("video");
  const level = Math.max(0.05, Math.min(1, (videoMusic(absReel(P.rid))?.volume ?? 60) / 100)), clock = () => absTotal(absNow(P));
  let front = va, back = vb, shown = -1;
  const says = () => { time.textContent = `${absSecs(P.at ?? D.at)} of ${absSecs(clock())}`; };
  // The scene on the screen: the next one waits loaded behind it, so the change lands on time.
  const src = (i) => { const f = P.clips.get(P.scenes[i]?.id)?.file; return f ? `/${f}` : ""; };
  const load = (v, i) => { const u = src(i); if (v.dataset.i === String(i)) return; v.dataset.i = String(i); if (u) { v.src = encodeURI(u).replace(/#/g, "%23").replace(/\?/g, "%3F"); v.preload = "auto"; } else v.removeAttribute("src"); };
  const show = (i, into, playing) => {
    if (i < 0) return;
    if (shown !== i) {
      if (back.dataset.i === String(i)) [front, back] = [back, front]; else load(front, i);
      front.classList.add("on"); back.classList.remove("on"); back.pause(); shown = i;
      $h(".abs-screen-n").textContent = `Scene ${i + 1}`;
      try { front.currentTime = into; } catch { /* not loaded yet: it starts from its beginning */ }
    } else if (!playing) try { front.currentTime = into; } catch { /* the same */ }
    if (playing && !front.ended) front.play().catch(() => {});   // a video shorter than its scene holds its last frame
    if (i + 1 < P.scenes.length) load(back, i + 1);
  };
  if (P.scenes.some((x, i) => src(i))) screen.hidden = false;
  const sceneOf = (t) => { const l = absNow(P), s = absStarts(l); let i = s.findIndex((a, k) => t >= a - 1e-6 && t < a + absFrames(l[k]) / 30); if (i < 0) i = l.length - 1; return [i, Math.max(0, t - (s[i] || 0))]; };
  P.seek = (t) => { const was = !!ABS_PLAY.stop; absStop(); D.at = Math.min(t, Math.max(0, clock() - 0.05)); const [i, into] = sceneOf(D.at); show(i, into, false); says(); absDraw(P); if (was) play(); };
  function play() {
    listenStop(); absStop();
    if (D.at >= clock() - 0.1) D.at = 0;
    const ctx = new (window.AudioContext || window.webkitAudioContext)(), au = new Audio(audUrl(song)), voices = new Map(), clicked = new Set(), t0 = D.at, p0 = { at: 0 };
    let raf = 0, sung = t0 < P.partEnd, on = true;
    au.volume = level;
    const stop = () => {
      if (!on) return;
      on = false; cancelAnimationFrame(raf); delete host.dataset.keepPage; dropMedia(au); voices.forEach((a) => dropMedia(a)); va.pause(); vb.pause(); ctx.close().catch(() => {});
      D.at = P.at ?? D.at; P.at = null;
      if (btn.isConnected) { btn.textContent = "▶ Play"; says(); absDraw(P); }
    };
    ABS_PLAY.stop = stop; host.dataset.keepPage = "";   // the page isn't drawn again under it (typing(), core/dom.js)
    btn.textContent = "⏸ Pause";
    const click = (when) => { const o = ctx.createOscillator(), g = ctx.createGain(); o.frequency.value = 1500; g.gain.setValueAtTime(0.3, when); g.gain.exponentialRampToValueAtTime(0.001, when + 0.04); o.connect(g).connect(ctx.destination); o.start(when); o.stop(when + 0.05); };
    const tick = () => {
      if (!on) return;
      if (!btn.isConnected) return absStop();   // the page was drawn again
      // the song is the clock; after it ends, the time passed since
      let t = sung && !au.ended ? au.currentTime - P.from : p0.t + (performance.now() - p0.at) / 1000;
      if (sung && (au.ended || t >= P.partEnd)) { sung = false; au.pause(); t = Math.max(t, P.at ?? 0); }
      if (sung) { p0.t = t; p0.at = performance.now(); }
      if (t >= clock()) { P.at = 0; return absStop(); }
      P.at = t;
      const lengths = absNow(P), starts = absStarts(lengths), [i, into] = sceneOf(t);
      show(i, into, true);
      let speaking = false;
      if (D.voices && !scenesSilent(absReel(P.rid))) absVoices(P.clips.get(P.scenes[i]?.id)).forEach((x, k) => {
        const key = `${i}.${k}`, inside = into >= x.at && into < x.at + x.secs;
        if (inside) speaking = true;
        if (inside && !voices.has(key)) { const a = new Audio(imgUrl(x.file)); voices.set(key, a); if (into - x.at > 0.1) a.currentTime = into - x.at; a.play().catch(() => {}); }
      });
      voices.forEach((a, key) => { if (!D.voices || !key.startsWith(`${i}.`)) { dropMedia(a); voices.delete(key); } });   // a scene's voice ends with it, as in the video
      au.volume = level * (speaking ? 0.35 : 1);
      if (D.click) starts.forEach((s, k) => { const ahead = s - t; if (k && ahead >= 0 && ahead < 0.15 && !clicked.has(k)) { clicked.add(k); click(ctx.currentTime + ahead); } });
      const v = absView(P);
      if (D.view && (t > v.from + v.span * 0.92 || t < v.from)) D.view = { span: v.span, from: Math.max(0, t - v.span * 0.1) };
      says(); absDraw(P);
      raf = requestAnimationFrame(tick);
    };
    p0.t = t0; p0.at = performance.now();
    const go = () => { if (on) raf = requestAnimationFrame(tick); };
    if (!sung) return go();
    au.currentTime = P.from + t0;
    au.play().then(go, () => { if (on) { absStop(); toast("Couldn't play the song"); } });
  }
  P.press = { play: () => (ABS_PLAY.stop ? absStop() : play()) };
  host.querySelectorAll("[data-abs-on]").forEach((el) => { el.onchange = () => { D[el.dataset.absOn] = el.checked; }; });
  const [i, into] = sceneOf(D.at); show(i, into, false); says();
}
